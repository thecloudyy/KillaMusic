package com.killa.music.data

import com.killa.music.model.DownloadItem
import com.killa.music.model.DownloadState
import com.killa.music.model.DownloadedTrack
import com.killa.music.model.MusicAppException
import com.killa.music.model.MusicErrorKind
import com.killa.music.model.Track
import com.killa.music.util.AppPaths
import com.killa.music.util.ConnectivityMonitor
import com.killa.music.util.writeTextAtomically
import com.killa.music.youtube.YouTubeService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

/** Offline copies of tracks: queueing, progress, cancellation and the downloads.json index. */
class DownloadService(
    private val scope: CoroutineScope,
    private val youTube: YouTubeService,
    private val settings: SettingsService,
    private val paths: AppPaths,
    private val connectivity: ConnectivityMonitor,
) {
    private val slots = Semaphore(MAX_PARALLEL_DOWNLOADS)
    private val indexMutex = Mutex()
    private val loadMutex = Mutex()
    private var loaded = false
    private val jobs = ConcurrentHashMap<String, Job>()

    private val _active = MutableStateFlow<List<DownloadItem>>(emptyList())
    val activeDownloads: StateFlow<List<DownloadItem>> = _active.asStateFlow()

    private val _downloaded = MutableStateFlow<List<DownloadedTrack>>(emptyList())
    val downloaded: StateFlow<List<DownloadedTrack>> = _downloaded.asStateFlow()

    val downloadDirectory: String get() = paths.downloadsDirectory.absolutePath

    init {
        scope.launch { connectivity.changes.collect { onConnectivityChanged() } }
    }

    suspend fun initialize() {
        loadMutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) { load() }
            loaded = true
        }
    }

    fun isDownloaded(videoId: String): Boolean = getLocalPath(videoId) != null

    fun isDownloading(videoId: String): Boolean = _active.value.any {
        it.track.id == videoId && (it.state == DownloadState.Queued || it.state == DownloadState.Downloading)
    }

    fun getLocalPath(videoId: String): String? {
        val entry = _downloaded.value.firstOrNull { it.track.id == videoId } ?: return null
        val file = File(paths.downloadsDirectory, entry.fileName)
        return if (file.exists()) file.absolutePath else null
    }

    suspend fun enqueue(track: Track) {
        initialize()
        if (isDownloaded(track.id)) {
            throw MusicAppException("This track is already downloaded.")
        }
        if (isDownloading(track.id)) {
            throw MusicAppException("This track is already downloading.")
        }
        ensureNetworkAllowed()

        // A previous failed/cancelled attempt may still be listed; replace it.
        _active.update { list -> list.filterNot { it.track.id == track.id } + DownloadItem(track) }
        jobs[track.id] = scope.launch { runDownload(track) }
    }

    fun cancel(videoId: String) {
        for (item in _active.value.filter { it.track.id == videoId }) {
            if (item.state == DownloadState.Queued || item.state == DownloadState.Downloading) {
                jobs[videoId]?.cancel()
            } else {
                _active.update { list -> list.filterNot { it === item } } // dismiss a failed/cancelled entry
            }
        }
    }

    suspend fun delete(videoId: String) {
        initialize()
        val entry = _downloaded.value.firstOrNull { it.track.id == videoId } ?: return
        withContext(Dispatchers.IO) { tryDelete(File(paths.downloadsDirectory, entry.fileName)) }
        _downloaded.update { list -> list.filterNot { it.track.id == videoId } }
        saveIndex()
    }

    suspend fun clearAll() {
        initialize()
        jobs.values.forEach { it.cancel() }
        val entries = _downloaded.value
        withContext(Dispatchers.IO) {
            entries.forEach { tryDelete(File(paths.downloadsDirectory, it.fileName)) }
        }
        _downloaded.value = emptyList()
        saveIndex()
    }

    suspend fun getTotalSizeBytes(): Long {
        initialize()
        return _downloaded.value.sumOf { it.sizeBytes }
    }

    private suspend fun runDownload(track: Track) {
        val trackId = track.id
        var tempFile: File? = null
        var slotAcquired = false
        try {
            slots.acquire()
            slotAcquired = true
            updateItem(trackId) { it.copy(state = DownloadState.Downloading) }

            val descriptor = youTube.getAudioStream(trackId, settings.downloadQuality)
            val fileName = trackId + descriptor.fileExtension
            val directory = paths.downloadsDirectory
            val finalFile = File(directory, fileName)
            val temp = File(directory, "$fileName.part")
            tempFile = temp

            youTube.download(descriptor, temp) { progress ->
                updateItem(trackId) { it.copy(progress = progress) }
            }
            withContext(Dispatchers.IO) {
                if (!temp.renameTo(finalFile)) {
                    finalFile.delete()
                    if (!temp.renameTo(finalFile)) throw IOException("Couldn't save the file.")
                }
            }
            tempFile = null

            val size = finalFile.length()
            _downloaded.update { list ->
                list.filterNot { it.track.id == trackId } + DownloadedTrack(track, fileName, size)
            }
            _active.update { list -> list.filterNot { it.track.id == trackId } }
            saveIndex()
        } catch (e: CancellationException) {
            val current = _active.value.firstOrNull { it.track.id == trackId }
            if (current != null) {
                if (current.errorMessage == null) {
                    // User cancelled: just remove the entry.
                    _active.update { list -> list.filterNot { it.track.id == trackId } }
                } else {
                    // Cancelled by the connectivity guard: keep the message visible.
                    updateItem(trackId) { it.copy(state = DownloadState.Failed) }
                }
            }
            throw e
        } catch (e: MusicAppException) {
            updateItem(trackId) { it.copy(state = DownloadState.Failed, errorMessage = e.message) }
        } catch (e: IOException) {
            updateItem(trackId) {
                it.copy(state = DownloadState.Failed, errorMessage = "Couldn't save the file. Check your free storage.")
            }
        } catch (e: Exception) {
            updateItem(trackId) {
                it.copy(state = DownloadState.Failed, errorMessage = "${e::class.simpleName}: ${e.message}")
            }
        } finally {
            if (slotAcquired) slots.release()
            tempFile?.let { tryDelete(it) }
            jobs.remove(trackId)
        }
    }

    private fun updateItem(videoId: String, transform: (DownloadItem) -> DownloadItem) {
        _active.update { list -> list.map { if (it.track.id == videoId) transform(it) else it } }
    }

    private fun ensureNetworkAllowed() {
        if (!connectivity.isOnline) {
            throw MusicAppException(
                "No internet connection. Connect to a network and try again.",
                MusicErrorKind.Network,
            )
        }
        if (settings.downloadOverWifiOnly && !connectivity.isUnmetered) {
            throw MusicAppException(
                "Downloads are limited to Wi-Fi. You can change this in Settings.",
                MusicErrorKind.Network,
            )
        }
    }

    private fun onConnectivityChanged() {
        if (!settings.downloadOverWifiOnly || connectivity.isUnmetered) return
        val running = _active.value.filter {
            it.state == DownloadState.Queued || it.state == DownloadState.Downloading
        }
        for (item in running) {
            updateItem(item.track.id) {
                it.copy(errorMessage = "Paused: waiting for Wi-Fi. Start it again when connected.")
            }
            jobs[item.track.id]?.cancel()
        }
    }

    private fun load() {
        try {
            paths.downloadsDirectory.listFiles { file -> file.name.endsWith(".part") }
                ?.forEach { tryDelete(it) }
            val indexFile = paths.downloadsIndexFile
            if (!indexFile.exists()) return
            val array = JSONArray(indexFile.readText(Charsets.UTF_8))
            val entries = ArrayList<DownloadedTrack>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val trackJson = item.optJSONObject("Track") ?: continue
                val id = trackJson.optString("Id")
                val fileName = item.optString("FileName")
                if (id.isBlank() || fileName.isBlank()) continue
                if (!File(paths.downloadsDirectory, fileName).exists()) continue
                entries.add(
                    DownloadedTrack(
                        track = Track(
                            id = id,
                            title = trackJson.optString("Title"),
                            author = trackJson.optString("Author"),
                            durationSeconds = trackJson.optDouble("DurationSeconds", 0.0)
                                .let { if (it.isNaN()) 0.0 else it },
                        ),
                        fileName = fileName,
                        sizeBytes = item.optLong("SizeBytes", 0L),
                    ),
                )
            }
            _downloaded.value = entries
        } catch (e: JSONException) {
            // Unreadable index: start with an empty list; files stay on disk.
        } catch (e: IOException) {
            // Same: the index is rebuilt as downloads are made.
        }
    }

    private suspend fun saveIndex() {
        val snapshot = _downloaded.value
        indexMutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val array = JSONArray()
                    snapshot.forEach { entry ->
                        array.put(
                            JSONObject()
                                .put(
                                    "Track",
                                    JSONObject()
                                        .put("Id", entry.track.id)
                                        .put("Title", entry.track.title)
                                        .put("Author", entry.track.author)
                                        .put("DurationSeconds", entry.track.durationSeconds),
                                )
                                .put("FileName", entry.fileName)
                                .put("SizeBytes", entry.sizeBytes),
                        )
                    }
                    paths.downloadsIndexFile.writeTextAtomically(array.toString())
                } catch (e: IOException) {
                    // The in-memory list stays correct; the next save rewrites the file.
                } catch (e: JSONException) {
                    // Only non-finite numbers can trigger this.
                }
            }
        }
    }

    private fun tryDelete(file: File) {
        try {
            if (file.exists()) file.delete()
        } catch (e: SecurityException) {
            // The file is simply kept.
        }
    }

    private companion object {
        const val MAX_PARALLEL_DOWNLOADS = 2
    }
}
