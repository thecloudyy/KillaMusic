package com.killa.music.data

import com.killa.music.model.LibraryState
import com.killa.music.model.MusicAppException
import com.killa.music.model.Playlist
import com.killa.music.model.Track
import com.killa.music.util.AppPaths
import com.killa.music.util.writeTextAtomically
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Liked songs, playlists and history, persisted to library.json.
 * The JSON shape matches the previous (.NET) version of the app.
 */
class LibraryService(private val paths: AppPaths) {
    private val stateMutex = Mutex()
    private val loadMutex = Mutex()
    private var loaded = false

    private val _state = MutableStateFlow(LibraryState())
    val state: StateFlow<LibraryState> = _state.asStateFlow()

    suspend fun initialize() {
        loadMutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) { load() }
            loaded = true
        }
    }

    fun isLiked(videoId: String): Boolean = _state.value.liked.any { it.id == videoId }

    fun getPlaylist(playlistId: String): Playlist? = _state.value.playlists.firstOrNull { it.id == playlistId }

    suspend fun toggleLike(track: Track): Boolean {
        initialize()
        var nowLiked = false
        commit { current ->
            val existing = current.liked.indexOfFirst { it.id == track.id }
            if (existing >= 0) {
                nowLiked = false
                current.copy(liked = current.liked.toMutableList().also { it.removeAt(existing) })
            } else {
                nowLiked = true
                current.copy(liked = listOf(track) + current.liked)
            }
        }
        return nowLiked
    }

    suspend fun createPlaylist(name: String): Playlist {
        initialize()
        lateinit var created: Playlist
        commit { current ->
            val trimmed = validateName(current, name, null)
            created = Playlist(name = trimmed)
            current.copy(playlists = current.playlists + created)
        }
        return created
    }

    suspend fun renamePlaylist(playlistId: String, newName: String) {
        initialize()
        commit { current ->
            if (current.playlists.none { it.id == playlistId }) {
                throw MusicAppException("Playlist not found.")
            }
            val trimmed = validateName(current, newName, playlistId)
            current.copy(
                playlists = current.playlists.map { if (it.id == playlistId) it.copy(name = trimmed) else it },
            )
        }
    }

    suspend fun deletePlaylist(playlistId: String) {
        initialize()
        commit { current ->
            if (current.playlists.none { it.id == playlistId }) current
            else current.copy(playlists = current.playlists.filterNot { it.id == playlistId })
        }
    }

    suspend fun addToPlaylist(playlistId: String, track: Track): Boolean {
        initialize()
        var added = false
        commit { current ->
            val playlist = current.playlists.firstOrNull { it.id == playlistId }
                ?: throw MusicAppException("Playlist not found.")
            if (playlist.tracks.any { it.id == track.id }) {
                current
            } else {
                added = true
                current.copy(
                    playlists = current.playlists.map {
                        if (it.id == playlistId) it.copy(tracks = it.tracks + track) else it
                    },
                )
            }
        }
        return added
    }

    suspend fun removeFromPlaylist(playlistId: String, videoId: String) {
        initialize()
        commit { current ->
            val playlist = current.playlists.firstOrNull { it.id == playlistId }
            if (playlist == null || playlist.tracks.none { it.id == videoId }) {
                current
            } else {
                current.copy(
                    playlists = current.playlists.map {
                        if (it.id == playlistId) it.copy(tracks = it.tracks.filterNot { t -> t.id == videoId }) else it
                    },
                )
            }
        }
    }

    suspend fun addToHistory(track: Track) {
        initialize()
        commit { current ->
            val updated = (listOf(track) + current.history.filterNot { it.id == track.id }).take(MAX_HISTORY)
            current.copy(history = updated)
        }
    }

    suspend fun clearHistory() {
        initialize()
        commit { current -> if (current.history.isEmpty()) current else current.copy(history = emptyList()) }
    }

    suspend fun addLocal(tracks: List<Track>) {
        initialize()
        commit { current -> current.copy(local = (current.local + tracks).distinctBy { it.id }) }
    }

    suspend fun removeLocal(id: String) {
        initialize()
        commit { current -> current.copy(local = current.local.filterNot { it.id == id }) }
    }

    private fun validateName(state: LibraryState, name: String, ignorePlaylistId: String?): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            throw MusicAppException("Please enter a playlist name.")
        }
        val duplicate = state.playlists.any {
            it.id != ignorePlaylistId && it.name.equals(trimmed, ignoreCase = true)
        }
        if (duplicate) {
            throw MusicAppException("You already have a playlist with that name.")
        }
        return trimmed
    }

    /** Applies [transform] to the current state, publishes it and writes it to disk (serialized). */
    private suspend fun commit(transform: (LibraryState) -> LibraryState) {
        stateMutex.withLock {
            val next = transform(_state.value)
            if (next !== _state.value) {
                _state.value = next
                withContext(Dispatchers.IO) { save(next) }
            }
        }
    }

    private fun load() {
        val file = paths.libraryFile
        if (!file.exists()) return
        try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val liked = readTracks(root.optJSONArray("Liked"))
            val history = readTracks(root.optJSONArray("History"))
            val playlists = buildList {
                val array = root.optJSONArray("Playlists") ?: JSONArray()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val id = item.optString("Id").ifBlank { Playlist().id }
                    add(Playlist(id = id, name = item.optString("Name"), tracks = readTracks(item.optJSONArray("Tracks"))))
                }
            }
            _state.value = LibraryState(liked = liked, playlists = playlists, history = history, local = readTracks(root.optJSONArray("Local")))
        } catch (e: JSONException) {
            quarantine(file)
        } catch (e: IOException) {
            quarantine(file)
        }
    }

    /** Keeps an unreadable file around for inspection, then starts fresh instead of crashing. */
    private fun quarantine(file: File) {
        val backup = File(file.parentFile, file.name + ".bak")
        backup.delete()
        file.renameTo(backup)
    }

    private fun readTracks(array: JSONArray?): List<Track> {
        if (array == null) return emptyList()
        val tracks = ArrayList<Track>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optString("Id")
            if (id.isBlank()) continue
            tracks.add(
                Track(
                    id = id,
                    title = item.optString("Title"),
                    author = item.optString("Author"),
                    durationSeconds = item.optDouble("DurationSeconds", 0.0).let { if (it.isNaN()) 0.0 else it },
                    sourceUri = item.optString("SourceUri").takeIf { it.startsWith("content://") },
                ),
            )
        }
        return tracks
    }

    private fun trackJson(track: Track): JSONObject = JSONObject()
        .put("Id", track.id)
        .put("Title", track.title)
        .put("Author", track.author)
        .put("DurationSeconds", track.durationSeconds)
        .put("SourceUri", track.sourceUri ?: "")

    private fun tracksJson(tracks: List<Track>): JSONArray = JSONArray().also { array ->
        tracks.forEach { array.put(trackJson(it)) }
    }

    private fun save(state: LibraryState) {
        try {
            val root = JSONObject()
                .put("Liked", tracksJson(state.liked))
                .put("Playlists", JSONArray().also { array ->
                    state.playlists.forEach { playlist ->
                        array.put(
                            JSONObject()
                                .put("Id", playlist.id)
                                .put("Name", playlist.name)
                                .put("Tracks", tracksJson(playlist.tracks)),
                        )
                    }
                })
                .put("History", tracksJson(state.history))
                .put("Local", tracksJson(state.local))
            paths.libraryFile.writeTextAtomically(root.toString())
        } catch (e: IOException) {
            // The in-memory state stays correct; the next successful commit rewrites the file.
        } catch (e: JSONException) {
            // Only non-finite numbers can trigger this; they are sanitized on load.
        }
    }

    private companion object {
        const val MAX_HISTORY = 100
    }
}
