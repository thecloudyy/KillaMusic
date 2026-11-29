package com.killa.music.ui.screens

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import com.killa.music.data.LocalAudioImporter
import com.killa.music.ui.components.TopBarTextAction

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.killa.music.AppContainer
import com.killa.music.model.DownloadItem
import com.killa.music.model.MusicAppException
import com.killa.music.model.Playlist
import com.killa.music.model.Track
import com.killa.music.ui.components.CachedImage
import com.killa.music.ui.components.CaptionText
import com.killa.music.ui.components.IconTone
import com.killa.music.ui.components.KIcon
import com.killa.music.ui.components.KIconButton
import com.killa.music.ui.components.KProgressBar
import com.killa.music.ui.components.KText
import com.killa.music.ui.components.KTopBar
import com.killa.music.ui.components.MutedText
import com.killa.music.ui.components.PillButton
import com.killa.music.ui.components.PillKind
import com.killa.music.ui.components.TrackRow
import com.killa.music.ui.components.card
import com.killa.music.ui.containerViewModel
import com.killa.music.ui.theme.LocalKillaColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.IOException

enum class LibrarySection(val label: String) {
    Liked("Liked"),
    Playlists("Playlists"),
    Recent("Recent"),
    Downloads("Offline"),
    Local("Local"),
}

class LibraryViewModel(private val container: AppContainer) : ViewModel() {
    private val library = container.library
    private val downloads = container.downloads
    private val playback = container.playback
    private val dialogs = container.dialogs

    private val _section = MutableStateFlow(LibrarySection.Liked)
    val section: StateFlow<LibrarySection> = _section.asStateFlow()

    val libraryState = library.state
    val downloaded = downloads.downloaded
    val activeDownloads = downloads.activeDownloads

    init {
        viewModelScope.launch {
            try {
                library.initialize()
                downloads.initialize()
            } catch (e: IOException) {
                dialogs.showToast("Couldn't load your library.")
            }
        }
    }

    fun select(section: LibrarySection) {
        _section.value = section
    }

    fun playTrack(track: Track, list: List<Track>) = playback.play(track, list)

    fun playAll(list: List<Track>) {
        if (list.isNotEmpty()) playback.play(list[0], list)
    }

    fun shuffle(list: List<Track>) {
        if (list.isNotEmpty()) playback.playShuffled(list)
    }

    fun showTrackActions(track: Track) {
        viewModelScope.launch { container.trackActions.show(track) }
    }

    fun createPlaylist() {
        viewModelScope.launch {
            val name = dialogs.prompt("New playlist", "Playlist name")
            if (name.isNullOrBlank()) return@launch
            try {
                library.createPlaylist(name)
            } catch (e: MusicAppException) {
                dialogs.showToast(e.message ?: "Something went wrong.")
            }
        }
    }

    fun showPlaylistActions(playlist: Playlist) {
        viewModelScope.launch {
            val choice = dialogs.showActionSheet(playlist.name, listOf("Rename", "Delete"))
            try {
                if (choice == "Rename") {
                    val name = dialogs.prompt("Rename playlist", "New name", "Save", initialValue = playlist.name)
                    if (!name.isNullOrBlank()) library.renamePlaylist(playlist.id, name)
                } else if (choice == "Delete" &&
                    dialogs.confirm("Delete playlist", "Delete “${playlist.name}”?", "Delete")
                ) {
                    library.deletePlaylist(playlist.id)
                }
            } catch (e: MusicAppException) {
                dialogs.showToast(e.message ?: "Something went wrong.")
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            if (library.state.value.history.isNotEmpty() &&
                dialogs.confirm("Clear history", "Remove all recently played tracks?", "Clear")
            ) {
                library.clearHistory()
            }
        }
    }

    fun cancelDownload(item: DownloadItem) = downloads.cancel(item.track.id)

    fun importLocal(context: Context, uris: List<Uri>) {
        viewModelScope.launch {
            val tracks = LocalAudioImporter.read(context.applicationContext, uris)
            library.addLocal(tracks)
            _section.value = LibrarySection.Local
            dialogs.showToast("${tracks.size} of ${uris.size} audio files imported")
        }
    }
}

@Composable
fun LibraryScreen(onOpenPlaylist: (String) -> Unit) {
    val vm = containerViewModel { LibraryViewModel(it) }
    val section by vm.section.collectAsStateWithLifecycle()
    val library by vm.libraryState.collectAsStateWithLifecycle()
    val downloaded by vm.downloaded.collectAsStateWithLifecycle()
    val active by vm.activeDownloads.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) {
        if (it.isNotEmpty()) vm.importLocal(context, it)
    }

    Column(Modifier.fillMaxSize()) {
        KTopBar("Library", actions = { TopBarTextAction("Add music") { picker.launch(arrayOf("audio/*")) } })
        SectionSwitcher(section, vm::select)
        Box(Modifier.weight(1f)) {
            when (section) {
                LibrarySection.Local -> TrackSectionList(
                    tracks = library.local,
                    emptyText = "Add audio files using Add music above. Local tracks work offline and stay on your device.",
                    onTrack = { vm.playTrack(it, library.local) },
                    onMore = vm::showTrackActions,
                    header = { ButtonRow {
                        PillButton("Play", { vm.playAll(library.local) })
                        PillButton("Shuffle", { vm.shuffle(library.local) }, kind = PillKind.Outline)
                    } },
                )
                LibrarySection.Liked -> TrackSectionList(
                    tracks = library.liked,
                    emptyText = "Songs you like will appear here.",
                    onTrack = { vm.playTrack(it, library.liked) },
                    onMore = vm::showTrackActions,
                    header = {
                        ButtonRow {
                            PillButton("Play", { vm.playAll(library.liked) })
                            PillButton("Shuffle", { vm.shuffle(library.liked) }, kind = PillKind.Outline)
                        }
                    },
                )

                LibrarySection.Playlists -> PlaylistList(
                    playlists = library.playlists,
                    onCreate = vm::createPlaylist,
                    onOpen = { onOpenPlaylist(it.id) },
                    onMore = vm::showPlaylistActions,
                )

                LibrarySection.Recent -> TrackSectionList(
                    tracks = library.history,
                    emptyText = "Tracks you play will show up here.",
                    onTrack = { vm.playTrack(it, library.history) },
                    onMore = vm::showTrackActions,
                    header = {
                        ButtonRow {
                            PillButton("Play", { vm.playAll(library.history) })
                            PillButton("Clear history", vm::clearHistory, kind = PillKind.Outline)
                        }
                    },
                )

                LibrarySection.Downloads -> {
                    val offline = downloaded.map { it.track }
                    TrackSectionList(
                        tracks = offline,
                        emptyText = "Download a track from its ⋮ menu to listen offline.",
                        onTrack = { vm.playTrack(it, offline) },
                        onMore = vm::showTrackActions,
                        header = {
                            Column {
                                ButtonRow {
                                    PillButton("Play", { vm.playAll(offline) })
                                    PillButton("Shuffle", { vm.shuffle(offline) }, kind = PillKind.Outline)
                                }
                                Column(
                                    Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    active.forEach { item ->
                                        DownloadCard(item, onCancel = { vm.cancelDownload(item) })
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionSwitcher(selected: LibrarySection, onSelect: (LibrarySection) -> Unit) {
    val colors = LocalKillaColors.current
    Box(
        Modifier
            .padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceAlt)
            .padding(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            LibrarySection.entries.forEach { section ->
                val isSelected = section == selected
                Box(
                    Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) colors.accent else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onSelect(section) }
                        .padding(horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    KText(
                        section.label,
                        size = 11.sp,
                        semibold = true,
                        color = if (isSelected) colors.onAccent else colors.textMuted,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ButtonRow(content: @Composable () -> Unit) {
    Row(
        Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        content()
    }
}

@Composable
private fun TrackSectionList(
    tracks: List<Track>,
    emptyText: String,
    onTrack: (Track) -> Unit,
    onMore: (Track) -> Unit,
    header: @Composable () -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        item { header() }
        if (tracks.isEmpty()) {
            item { EmptyHint(emptyText) }
        } else {
            items(tracks, key = { it.id }) { track ->
                TrackRow(track, onClick = { onTrack(track) }, onMore = { onMore(track) })
            }
        }
    }
}

@Composable
fun EmptyHint(text: String, vertical: androidx.compose.ui.unit.Dp = 48.dp) {
    MutedText(
        text,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = vertical),
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun PlaylistList(
    playlists: List<Playlist>,
    onCreate: () -> Unit,
    onOpen: (Playlist) -> Unit,
    onMore: (Playlist) -> Unit,
) {
    val colors = LocalKillaColors.current
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Box(Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 12.dp)) {
                PillButton("New playlist", onCreate)
            }
        }
        if (playlists.isEmpty()) {
            item { EmptyHint("Create a playlist, then add tracks from any ⋮ menu.") }
        } else {
            items(playlists, key = { it.id }) { playlist ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(playlist) }
                        .padding(start = 16.dp, top = 9.dp, end = 6.dp, bottom = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(colors.surfaceAlt),
                    ) {
                        CachedImage(playlist.coverUrl, Modifier.matchParentSize(), maxPixels = 300)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        KText(playlist.name, semibold = true, maxLines = 1)
                        CaptionText(playlist.subtitle)
                    }
                    KIconButton(KIcon.More, onClick = { onMore(playlist) }, tone = IconTone.Muted, description = "Playlist options")
                }
            }
        }
    }
}

@Composable
private fun DownloadCard(item: DownloadItem, onCancel: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .card()
            .padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            KText(item.title, semibold = true, maxLines = 1)
            KProgressBar(item.progress.toFloat(), height = 4.dp)
            CaptionText(item.statusText)
        }
        KIconButton(KIcon.Close, onClick = onCancel, tone = IconTone.Muted, description = "Cancel download")
    }
}
