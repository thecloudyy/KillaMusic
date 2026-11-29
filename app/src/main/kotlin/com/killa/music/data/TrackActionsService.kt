package com.killa.music.data

import com.killa.music.model.MusicAppException
import com.killa.music.model.Playlist
import com.killa.music.model.Track
import com.killa.music.playback.PlaybackManager
import com.killa.music.ui.DialogService
import java.io.IOException

/** The per-track context menu (⋮). */
class TrackActionsService(
    private val playback: PlaybackManager,
    private val library: LibraryService,
    private val downloads: DownloadService,
    private val dialogs: DialogService,
) {
    /** Shows the menu. Pass a playlist id to offer "Remove from this playlist". */
    suspend fun show(track: Track, playlistId: String? = null) {
        try {
            library.initialize()
            downloads.initialize()

            val options = mutableListOf(
                PLAY_NEXT,
                ADD_TO_QUEUE,
                if (library.isLiked(track.id)) UNLIKE else LIKE,
                ADD_TO_PLAYLIST,
                when {
                    downloads.isDownloaded(track.id) -> REMOVE_DOWNLOAD
                    downloads.isDownloading(track.id) -> CANCEL_DOWNLOAD
                    else -> DOWNLOAD
                },
            )
            if (track.isLocal) {
                options.remove(DOWNLOAD)
                options.add(REMOVE_LOCAL)
            }
            if (playlistId != null) {
                options.add(REMOVE_FROM_PLAYLIST)
            }

            when (dialogs.showActionSheet(track.title, options)) {
                PLAY_NEXT -> {
                    playback.playNext(track)
                    dialogs.showToast("Will play next")
                }
                ADD_TO_QUEUE -> {
                    playback.addToQueue(track)
                    dialogs.showToast("Added to queue")
                }
                LIKE, UNLIKE -> {
                    val liked = library.toggleLike(track)
                    dialogs.showToast(if (liked) "Added to liked songs" else "Removed from liked songs")
                }
                ADD_TO_PLAYLIST -> addToPlaylist(track)
                REMOVE_LOCAL -> {
                    library.removeLocal(track.id)
                    dialogs.showToast("Removed from local library. The original file is unchanged.")
                }
                DOWNLOAD -> {
                    downloads.enqueue(track)
                    dialogs.showToast("Download started")
                }
                CANCEL_DOWNLOAD -> downloads.cancel(track.id)
                REMOVE_DOWNLOAD -> {
                    downloads.delete(track.id)
                    dialogs.showToast("Download removed")
                }
                REMOVE_FROM_PLAYLIST -> if (playlistId != null) {
                    library.removeFromPlaylist(playlistId, track.id)
                }
            }
        } catch (e: MusicAppException) {
            dialogs.showToast(e.message ?: "Something went wrong.")
        } catch (e: IOException) {
            dialogs.showToast("Something went wrong while saving. Please try again.")
        }
    }

    private suspend fun addToPlaylist(track: Track) {
        val playlists = library.state.value.playlists
        val options = playlists.map { it.name } + NEW_PLAYLIST
        val choice = dialogs.showActionSheet("Add to playlist", options) ?: return

        val playlist: Playlist = if (choice == NEW_PLAYLIST) {
            val name = dialogs.prompt("New playlist", "Playlist name")
            if (name.isNullOrBlank()) return
            library.createPlaylist(name)
        } else {
            playlists.firstOrNull { it.name == choice } ?: throw MusicAppException("Playlist not found.")
        }
        val added = library.addToPlaylist(playlist.id, track)
        dialogs.showToast(if (added) "Added to ${playlist.name}" else "Already in this playlist")
    }

    private companion object {
        const val PLAY_NEXT = "Play next"
        const val ADD_TO_QUEUE = "Add to queue"
        const val LIKE = "Add to liked songs"
        const val UNLIKE = "Remove from liked songs"
        const val ADD_TO_PLAYLIST = "Add to playlist…"
        const val DOWNLOAD = "Download"
        const val CANCEL_DOWNLOAD = "Cancel download"
        const val REMOVE_DOWNLOAD = "Remove download"
        const val REMOVE_FROM_PLAYLIST = "Remove from this playlist"
        const val NEW_PLAYLIST = "＋ New playlist"
        const val REMOVE_LOCAL = "Remove from local library"
    }
}
