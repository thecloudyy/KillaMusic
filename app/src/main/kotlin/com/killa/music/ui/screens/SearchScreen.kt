package com.killa.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.killa.music.AppContainer
import com.killa.music.model.MusicAppException
import com.killa.music.model.Track
import com.killa.music.ui.components.IconTone
import com.killa.music.ui.components.KIcon
import com.killa.music.ui.components.KIconButton
import com.killa.music.ui.components.KText
import com.killa.music.ui.components.KTopBar
import com.killa.music.ui.components.MutedText
import com.killa.music.ui.components.PillButton
import com.killa.music.ui.components.TrackRow
import com.killa.music.ui.containerViewModel
import com.killa.music.ui.theme.LocalKillaColors
import com.killa.music.ui.theme.OpenSans
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

data class SearchUiState(
    val query: String = "",
    val results: List<Track> = emptyList(),
    val isBusy: Boolean = false,
    val errorMessage: String? = null,
) {
    val hasResults: Boolean get() = results.isNotEmpty()
    val showRecent: Boolean get() = !hasResults && !isBusy && errorMessage == null
}

class SearchViewModel(private val container: AppContainer) : ViewModel() {
    private val youTube = container.youTube
    private val playback = container.playback
    private val library = container.library

    val genres = listOf(
        "Top hits", "Lo-fi beats", "Chill", "Rock classics", "Workout", "Türkçe pop", "Jazz", "Podcasts",
    )

    private val _ui = MutableStateFlow(SearchUiState())
    val ui: StateFlow<SearchUiState> = _ui.asStateFlow()

    val recent: StateFlow<List<Track>> = library.state
        .map { it.history.take(MAX_RECENT) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var searchJob: Job? = null
    private var searchCounter = 0

    init {
        viewModelScope.launch {
            try {
                library.initialize()
            } catch (e: IOException) {
                // Recent tracks are optional.
            }
        }
    }

    fun onQueryChange(query: String) = _ui.update { it.copy(query = query) }

    fun search() {
        val text = _ui.value.query.trim()
        if (text.isEmpty()) return
        searchJob?.cancel()
        val id = ++searchCounter
        _ui.update { it.copy(isBusy = true, errorMessage = null) }
        searchJob = viewModelScope.launch {
            try {
                val tracks = youTube.search(text, MAX_RESULTS)
                _ui.update {
                    it.copy(
                        results = tracks,
                        errorMessage = if (tracks.isEmpty()) "No results for “$text”." else null,
                    )
                }
            } catch (e: CancellationException) {
                throw e // replaced by a newer search
            } catch (e: MusicAppException) {
                _ui.update { it.copy(results = emptyList(), errorMessage = e.message ?: "Search failed.") }
            } finally {
                if (id == searchCounter) _ui.update { it.copy(isBusy = false) }
            }
        }
    }

    fun searchGenre(genre: String) {
        if (genre.isBlank()) return
        onQueryChange(genre)
        search()
    }

    fun playResult(track: Track) = playback.play(track, _ui.value.results)

    fun playRecent(track: Track) = playback.play(track, recent.value)

    fun showActions(track: Track) {
        viewModelScope.launch { container.trackActions.show(track) }
    }

    private companion object {
        const val MAX_RESULTS = 40
        const val MAX_RECENT = 15
    }
}

@Composable
fun SearchScreen() {
    val vm = containerViewModel { SearchViewModel(it) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val colors = LocalKillaColors.current
    val focusManager = LocalFocusManager.current

    Column(Modifier.fillMaxSize()) {
        KTopBar("KillaMusic")
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 6.dp)) {
            KText("Find your listening space.", size = 25.sp, semibold = true)
            MutedText("Search YouTube, or add your own audio in Library.", modifier = Modifier.padding(top = 6.dp), size = 12.sp)
        }
        SearchBox(
            query = ui.query,
            onQueryChange = vm::onQueryChange,
            onSearch = {
                focusManager.clearFocus()
                vm.search()
            },
        )
        LazyRow(
            Modifier.padding(start = 16.dp, bottom = 6.dp).height(46.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(vm.genres) { genre ->
                val shape = RoundedCornerShape(18.dp)
                Box(
                    Modifier
                        .height(36.dp)
                        .clip(shape)
                        .background(colors.surfaceAlt)
                        .border(1.dp, colors.outline, shape)
                        .clickable {
                            focusManager.clearFocus()
                            vm.searchGenre(genre)
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    KText(genre, size = 13.sp, semibold = true, maxLines = 1)
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (ui.hasResults) {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(ui.results, key = { it.id }) { track ->
                        TrackRow(track, onClick = { vm.playResult(track) }, onMore = { vm.showActions(track) })
                    }
                }
            }
            if (ui.showRecent) {
                LazyColumn(Modifier.fillMaxSize()) {
                    item {
                        KText(
                            "Recently played".uppercase(Locale.getDefault()),
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 4.dp),
                            size = 12.sp,
                            semibold = true,
                            color = colors.textMuted,
                        )
                    }
                    if (recent.isEmpty()) {
                        item { EmptyHint("Search for a song or pick a genre above to start listening.", vertical = 56.dp) }
                    } else {
                        items(recent, key = { it.id }) { track ->
                            TrackRow(track, onClick = { vm.playRecent(track) }, onMore = { vm.showActions(track) })
                        }
                    }
                }
            }
            if (ui.isBusy) {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = colors.accent)
            }
            val error = ui.errorMessage
            if (error != null) {
                Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    MutedText(error, textAlign = TextAlign.Center)
                    PillButton("Try again", onClick = vm::search)
                }
            }
        }
    }
}

@Composable
private fun SearchBox(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit) {
    val colors = LocalKillaColors.current
    val shape = RoundedCornerShape(25.dp)
    var focused by remember { mutableStateOf(false) }

    Row(
        Modifier
            .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 10.dp)
            .fillMaxWidth()
            .height(50.dp)
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.outline, shape)
            .padding(start = 18.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(KIcon.Search.vector, contentDescription = null, modifier = Modifier.size(20.dp), tint = colors.textMuted)
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .padding(start = 10.dp)
                .onFocusChanged { focused = it.isFocused },
            singleLine = true,
            textStyle = TextStyle(fontFamily = OpenSans, fontSize = 15.sp, color = colors.text),
            cursorBrush = SolidColor(colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        KText("Songs, artists, videos", color = colors.textMuted, maxLines = 1)
                    }
                    inner()
                }
            },
        )
        if (focused && query.isNotEmpty()) {
            KIconButton(
                KIcon.Close,
                onClick = { onQueryChange("") },
                tone = IconTone.Muted,
                iconSize = 18.dp,
                description = "Clear",
            )
        }
        KIconButton(KIcon.Search, onClick = onSearch, description = "Search music")
    }
}
