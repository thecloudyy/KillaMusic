package com.killa.music.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.killa.music.AppContainer
import com.killa.music.model.MusicAppException
import com.killa.music.model.Playlist
import com.killa.music.model.Track
import com.killa.music.ui.components.KTopBar
import com.killa.music.ui.components.MutedText
import com.killa.music.ui.components.PillButton
import com.killa.music.ui.components.PillKind
import com.killa.music.ui.components.TopBarTextAction
import com.killa.music.ui.components.TrackRow
import com.killa.music.ui.containerViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlaylistDetailViewModel(
    private val container: AppContainer,
    private val playlistId: String,
) : ViewModel() {
    private val library = container.library
    private val playback = container.playback
    private val dialogs = container.dialogs

    val playlist: StateFlow<Playlist?> = library.state
        .map { state -> state.playlists.firstOrNull { it.id == playlistId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), library.getPlaylist(playlistId))

    init {
        viewModelScope.launch { library.initialize() }
    }

    fun playTrack(track: Track, tracks: List<Track>) = playback.play(track, tracks)

    fun playAll(tracks: List<Track>) {
        if (tracks.isNotEmpty()) playback.play(tracks[0], tracks)
    }

    fun shuffle(tracks: List<Track>) {
        if (tracks.isNotEmpty()) playback.playShuffled(tracks)
    }

    fun showTrackActions(track: Track) {
        viewModelScope.launch { container.trackActions.show(track, playlistId) }
    }

    fun rename() {
        val current = playlist.value ?: return
        viewModelScope.launch {
            val newName = dialogs.prompt("Rename playlist", "New name", "Save", initialValue = current.name)
            if (newName.isNullOrBlank()) return@launch
            try {
                library.renamePlaylist(playlistId, newName)
            } catch (e: MusicAppException) {
                dialogs.showToast(e.message ?: "Something went wrong.")
            }
        }
    }

    fun delete(onDeleted: () -> Unit) {
        val current = playlist.value ?: return
        viewModelScope.launch {
            if (!dialogs.confirm("Delete playlist", "Delete “${current.name}”?", "Delete")) return@launch
            library.deletePlaylist(playlistId)
            onDeleted()
        }
    }
}

@Composable
fun PlaylistDetailScreen(playlistId: String, onBack: () -> Unit) {
    val vm = containerViewModel(key = "playlist-$playlistId") { PlaylistDetailViewModel(it, playlistId) }
    val playlist by vm.playlist.collectAsStateWithLifecycle()
    val tracks = playlist?.tracks.orEmpty()

    Column(Modifier.fillMaxSize()) {
        KTopBar(
            title = playlist?.name ?: "Playlist",
            onBack = onBack,
            actions = {
                TopBarTextAction("Rename", vm::rename)
                TopBarTextAction("Delete") { vm.delete(onBack) }
            },
        )
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(
                    Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    MutedText(playlist?.subtitle ?: "This playlist no longer exists.")
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PillButton("Play", { vm.playAll(tracks) })
                        PillButton("Shuffle", { vm.shuffle(tracks) }, kind = PillKind.Outline)
                    }
                }
            }
            if (tracks.isEmpty()) {
                item { EmptyHint("This playlist is empty. Add tracks from any ⋮ menu.") }
            } else {
                items(tracks, key = { it.id }) { track ->
                    TrackRow(
                        track,
                        onClick = { vm.playTrack(track, tracks) },
                        onMore = { vm.showTrackActions(track) },
                    )
                }
            }
        }
    }
}
