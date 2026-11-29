package com.killa.music.youtube

import com.metrolist.innertubex.extraction.ExtractedStream
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Downloads a resolved audio stream to a file, honouring the stream's request headers and range rules. */
internal class StreamDownloader(private val http: OkHttpClient) {

    suspend fun download(stream: ExtractedStream, destination: File, onProgress: (Double) -> Unit) {
        val total = stream.contentLengthBytes?.takeIf { it > 0 }
        val chunked = total != null && (stream.useRangeChunks || stream.requireBoundedRange)
        var downloaded = 0L
        var lastReported = 0.0

        fun report(expected: Long?) {
            if (expected == null || expected <= 0) return
            val fraction = (downloaded.toDouble() / expected).coerceIn(0.0, 1.0)
            if (fraction - lastReported >= 0.01 || fraction >= 1.0) {
                lastReported = fraction
                onProgress(fraction)
            }
        }

        FileOutputStream(destination).use { out ->
            if (chunked && total != null) {
                val chunkSize = stream.rangeChunkSizeBytes.coerceAtLeast(MIN_CHUNK_BYTES)
                var position = 0L
                while (position < total) {
                    coroutineContext.ensureActive()
                    val end = minOf(position + chunkSize, total) - 1
                    var copied = 0L
                    openRequest(stream, position, end).use { response ->
                        val ok = response.code == 206 || (response.code == 200 && position == 0L)
                        if (!ok) throw IOException("Unexpected HTTP ${response.code}")
                        val body = response.body ?: throw IOException("Empty response body")
                        copied = copyBody(body.byteStream(), out) { read ->
                            downloaded += read
                            report(total)
                        }
                    }
                    if (copied <= 0L) throw IOException("The server stopped sending data")
                    position += copied
                }
            } else {
                openRequest(stream, 0L, null).use { response ->
                    if (!response.isSuccessful) throw IOException("Unexpected HTTP ${response.code}")
                    val body = response.body ?: throw IOException("Empty response body")
                    val expected = total ?: body.contentLength().takeIf { it > 0 }
                    copyBody(body.byteStream(), out) { read ->
                        downloaded += read
                        report(expected)
                    }
                }
            }
            out.flush()
        }
        onProgress(1.0)
    }

    private suspend fun openRequest(stream: ExtractedStream, start: Long, end: Long?): Response {
        val builder = Request.Builder().url(stream.audioUrl)
        stream.headers.forEach { (name, value) -> builder.header(name, value) }
        if (end != null) {
            builder.header("Range", "bytes=$start-$end")
        }
        return http.newCall(builder.build()).await()
    }

    private suspend fun copyBody(input: InputStream, out: OutputStream, onBytes: (Int) -> Unit): Long {
        val buffer = ByteArray(BUFFER_BYTES)
        var total = 0L
        input.use {
            while (true) {
                coroutineContext.ensureActive()
                val read = it.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                total += read
                onBytes(read)
            }
        }
        return total
    }

    private suspend fun Call.await(): Response = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { this@await.cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    if (continuation.isActive) continuation.resume(response) else response.close()
                }
            },
        )
    }

    private companion object {
        const val BUFFER_BYTES = 64 * 1024
        const val MIN_CHUNK_BYTES = 512L * 1024
    }
}
