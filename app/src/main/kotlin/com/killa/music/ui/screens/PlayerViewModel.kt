package com.killa.music.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.killa.music.AppContainer
import com.killa.music.model.MusicAppException
import com.killa.music.model.RepeatMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.IOException
import java.util.Locale

fun formatSpeed(speed: Double): String {
    if (speed % 1.0 == 0.0) return "${speed.toInt()}x"
    val text = "%.2f".format(Locale.ROOT, speed).trimEnd('0').trimEnd('.')
    return "${text}x"
}

/** Shared by the mini player and the full-screen player. */
class PlayerViewModel(private val container: AppContainer) : ViewModel() {
    private val playback = container.playback
    private val library = container.library
    private val downloads = container.downloads
    private val dialogs = container.dialogs
    private val sleepTimer = container.sleepTimer

    val playbackState = playback.state
    val positionMs = playback.positionMs
    val sleepTimerState = sleepTimer.state

    val isLiked: StateFlow<Boolean> = combine(playback.state, library.state) { player, lib ->
        val track = player.currentTrack
        track != null && lib.liked.any { it.id == track.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val isDownloaded: StateFlow<Boolean> = combine(playback.state, downloads.downloaded) { player, saved ->
        val track = player.currentTrack
        track != null && saved.any { it.track.id == track.id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    init {
        viewModelScope.launch {
            try {
                library.initialize()
                downloads.initialize()
            } catch (e: IOException) {
                // The player still works without the library; liked/offline state just stays empty.
            }
        }
        viewModelScope.launch { playback.errors.collect { dialogs.showToast(it) } }
        viewModelScope.launch {
            sleepTimer.elapsed.collect { dialogs.showToast("Sleep timer ended — playback paused") }
        }
    }

    fun togglePlayPause() = playback.togglePlayPause()

    fun next() = playback.next()

    fun previous() = playback.previous()

    fun seek(positionMs: Long) = playback.seek(positionMs)

    fun toggleShuffle() = playback.setShuffle(!playback.state.value.shuffle)

    fun cycleRepeat() = playback.setRepeat(
        when (playback.state.value.repeat) {
            RepeatMode.Off -> RepeatMode.All
            RepeatMode.All -> RepeatMode.One
            RepeatMode.One -> RepeatMode.Off
        },
    )

    fun toggleLike() {
        val track = playback.currentTrack ?: return
        viewModelScope.launch {
            try {
                val liked = library.toggleLike(track)
                dialogs.showToast(if (liked) "Added to liked songs" else "Removed from liked songs")
            } catch (e: MusicAppException) {
                dialogs.showToast(e.message ?: "Something went wrong.")
            }
        }
    }

    fun download() {
        val track = playback.currentTrack ?: return
        if (track.isLocal) {
            dialogs.showToast("This track is already on your device")
            return
        }
        viewModelScope.launch {
            try {
                if (downloads.isDownloaded(track.id)) {
                    dialogs.showToast("Already downloaded")
                    return@launch
                }
                downloads.enqueue(track)
                dialogs.showToast("Download started")
            } catch (e: MusicAppException) {
                dialogs.showToast(e.message ?: "Something went wrong.")
            }
        }
    }

    fun showMore() {
        val track = playback.currentTrack ?: return
        viewModelScope.launch { container.trackActions.show(track) }
    }

    fun showSpeedOptions() {
        viewModelScope.launch {
            val labels = SPEED_OPTIONS.map { formatSpeed(it) }
            val choice = dialogs.showActionSheet("Playback speed", labels)
            val index = if (choice == null) -1 else labels.indexOf(choice)
            if (index >= 0) playback.setSpeed(SPEED_OPTIONS[index])
        }
    }

    fun showSleepTimerOptions() {
        viewModelScope.launch {
            val endOfTrack = "End of current track"
            val cancel = "Turn off timer"
            val options = mutableListOf("15 minutes", "30 minutes", "60 minutes", endOfTrack)
            if (sleepTimer.isActive) options.add(cancel)
            when (dialogs.showActionSheet("Sleep timer", options)) {
                "15 minutes" -> sleepTimer.start(15 * 60_000L)
                "30 minutes" -> sleepTimer.start(30 * 60_000L)
                "60 minutes" -> sleepTimer.start(60 * 60_000L)
                endOfTrack -> sleepTimer.startEndOfTrack()
                cancel -> sleepTimer.cancel()
            }
        }
    }

    private companion object {
        val SPEED_OPTIONS = listOf(0.75, 0.9, 1.0, 1.1, 1.25)
    }
}
