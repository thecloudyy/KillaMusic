package com.killa.music.model

import com.killa.music.util.TimeFormatter
import java.util.UUID

enum class RepeatMode { Off, All, One }

enum class AudioQuality { Low, Medium, High }

enum class ThemeMode { System, Light, Dark }

enum class DownloadState { Queued, Downloading, Completed, Failed, Cancelled }

enum class PlayerState { Idle, Loading, Playing, Paused }

enum class MusicErrorKind { Unknown, Network, Unavailable, Storage, Playback }

/** An error whose [message] is safe to show to the user. */
class MusicAppException(
    message: String,
    val kind: MusicErrorKind = MusicErrorKind.Unknown,
    cause: Throwable? = null,
) : Exception(message, cause)

data class Track(
    val id: String,
    val title: String,
    val author: String,
    val durationSeconds: Double,
    val sourceUri: String? = null,
) {
    val isLocal: Boolean get() = sourceUri != null
    val durationMs: Long get() = (durationSeconds.coerceAtLeast(0.0) * 1000.0).toLong()

    val durationText: String get() = TimeFormatter.format(durationMs)

    /** 16:9 medium thumbnail (always available) for list rows. */
    val thumbnailUrl: String get() = if (isLocal) "" else "https://i.ytimg.com/vi/$id/mqdefault.jpg"

    /** High-resolution artwork for the full-screen player; may 404 for older videos. */
    val artworkUrl: String get() = if (isLocal) "" else "https://i.ytimg.com/vi/$id/maxresdefault.jpg"

    val artworkFallbackUrl: String get() = if (isLocal) "" else "https://i.ytimg.com/vi/$id/hqdefault.jpg"
}

data class Playlist(
    val id: String = UUID.randomUUID().toString().replace("-", ""),
    val name: String = "",
    val tracks: List<Track> = emptyList(),
) {
    val trackCount: Int get() = tracks.size
    val subtitle: String get() = if (tracks.size == 1) "1 track" else "${tracks.size} tracks"
    val coverUrl: String get() = tracks.firstOrNull()?.thumbnailUrl.orEmpty()
}

/** An entry of downloads.json. */
data class DownloadedTrack(
    val track: Track,
    val fileName: String,
    val sizeBytes: Long,
)

/** Observable state of one in-flight (or failed) download. */
data class DownloadItem(
    val track: Track,
    val state: DownloadState = DownloadState.Queued,
    val progress: Double = 0.0,
    val errorMessage: String? = null,
) {
    val title: String get() = track.title

    val statusText: String
        get() = when (state) {
            DownloadState.Queued -> "Waiting…"
            DownloadState.Downloading -> "Downloading ${(progress * 100).toInt()}%"
            DownloadState.Failed -> errorMessage ?: "Download failed"
            DownloadState.Cancelled -> "Cancelled"
            DownloadState.Completed -> "Done"
        }
}

data class LibraryState(
    val liked: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val history: List<Track> = emptyList(),
    val local: List<Track> = emptyList(),
)
