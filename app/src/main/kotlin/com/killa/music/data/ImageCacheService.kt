package com.killa.music.data

import com.killa.music.util.AppPaths
import com.killa.music.util.ConnectivityMonitor
import com.killa.music.util.sha256Hex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Downloads cover images once and serves them from disk afterwards (LRU-trimmed). */
class ImageCacheService(
    private val paths: AppPaths,
    httpClient: OkHttpClient,
    private val connectivity: ConnectivityMonitor,
    private val scope: CoroutineScope,
) {
    private val http: OkHttpClient = httpClient.newBuilder()
        .callTimeout(15, TimeUnit.SECONDS)
        .build()
    private val inFlight = ConcurrentHashMap<String, Deferred<String?>>()
    private val trimming = AtomicBoolean(false)

    suspend fun getImagePath(url: String, fallbackUrl: String?): String? {
        if (url.isBlank()) return null
        var path = getOrDownload(url)
        if (path == null && !fallbackUrl.isNullOrBlank()) {
            path = getOrDownload(fallbackUrl)
        }
        return path
    }

    suspend fun getSizeBytes(): Long = withContext(Dispatchers.IO) {
        paths.imageCacheDirectory.listFiles()?.sumOf { it.length() } ?: 0L
    }

    suspend fun clear() = withContext(Dispatchers.IO) {
        paths.imageCacheDirectory.listFiles()?.forEach { tryDelete(it) }
        Unit
    }

    private suspend fun getOrDownload(url: String): String? {
        val file = File(paths.imageCacheDirectory, sha256Hex(url) + ".img")
        val cached = withContext(Dispatchers.IO) {
            if (file.exists() && file.length() > 0) {
                file.setLastModified(System.currentTimeMillis()) // LRU hint for eviction
                true
            } else {
                false
            }
        }
        if (cached) return file.absolutePath
        if (!connectivity.isOnline) return null

        val key = file.absolutePath
        val deferred = inFlight.computeIfAbsent(key) {
            scope.async(Dispatchers.IO, start = CoroutineStart.LAZY) { download(url, file) }
        }
        return deferred.await()
    }

    private fun download(url: String, file: File): String? {
        val temp = File(file.parentFile, file.name + ".tmp")
        try {
            val request = Request.Builder().url(url).build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val bytes = response.body?.bytes() ?: return null
                if (bytes.isEmpty()) return null
                temp.writeBytes(bytes)
            }
            if (!temp.renameTo(file)) {
                file.delete()
                if (!temp.renameTo(file)) return null
            }
            scope.launch(Dispatchers.IO) { trim() }
            return file.absolutePath
        } catch (e: IOException) {
            temp.delete()
            return null
        } catch (e: IllegalArgumentException) {
            temp.delete()
            return null
        } finally {
            inFlight.remove(file.absolutePath)
        }
    }

    private fun trim() {
        if (!trimming.compareAndSet(false, true)) return
        try {
            val files = paths.imageCacheDirectory.listFiles()?.toList() ?: return
            var total = files.sumOf { it.length() }
            for (file in files.sortedBy { it.lastModified() }) {
                if (total <= MAX_CACHE_BYTES) break
                total -= file.length()
                tryDelete(file)
            }
        } finally {
            trimming.set(false)
        }
    }

    private fun tryDelete(file: File) {
        try {
            if (file.exists()) file.delete()
        } catch (e: SecurityException) {
            // Ignore: the file is simply kept.
        }
    }

    private companion object {
        const val MAX_CACHE_BYTES = 150L * 1024 * 1024
    }
}
