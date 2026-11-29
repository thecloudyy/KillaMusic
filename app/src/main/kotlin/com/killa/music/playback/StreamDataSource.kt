package com.killa.music.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.metrolist.innertubex.extraction.ExtractedStream
import okhttp3.OkHttpClient
import java.io.EOFException

/**
 * Wraps another [DataSource] and serves every read through bounded `Range` requests of at most
 * [chunkSize] bytes, as required by some YouTube clients (they reject open-ended ranges).
 */
@androidx.annotation.OptIn(UnstableApi::class)
class ChunkedRangeDataSource(
    private val upstream: DataSource,
    private val totalLength: Long,
    private val chunkSize: Long,
) : DataSource {

    private var baseSpec: DataSpec? = null
    private var position = 0L
    private var end = 0L
    private var chunkRemaining = 0L
    private var chunkOpen = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        if (dataSpec.position >= totalLength) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }
        baseSpec = dataSpec
        position = dataSpec.position
        end = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            minOf(position + dataSpec.length, totalLength)
        } else {
            totalLength
        }
        openChunk()
        return end - position
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        while (true) {
            if (position >= end) return C.RESULT_END_OF_INPUT
            if (!chunkOpen || chunkRemaining <= 0L) {
                closeChunk()
                openChunk()
            }
            val toRead = minOf(length.toLong(), chunkRemaining).toInt()
            val read = upstream.read(buffer, offset, toRead)
            if (read == C.RESULT_END_OF_INPUT) {
                val unfinished = chunkRemaining > 0L
                closeChunk()
                if (unfinished) throw EOFException("Chunk ended before its expected length")
                continue
            }
            position += read
            chunkRemaining -= read
            return read
        }
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        closeChunk()
        baseSpec = null
    }

    private fun openChunk() {
        val spec = checkNotNull(baseSpec)
        val chunkEnd = minOf(position + chunkSize, end)
        val length = chunkEnd - position
        upstream.open(spec.buildUpon().setPosition(position).setLength(length).build())
        chunkRemaining = length
        chunkOpen = true
    }

    private fun closeChunk() {
        if (chunkOpen) {
            try {
                upstream.close()
            } finally {
                chunkOpen = false
                chunkRemaining = 0L
            }
        }
    }
}

private const val MIN_CHUNK_BYTES = 512L * 1024

/** Builds the HTTP data source for a resolved YouTube audio stream (request headers + range rules). */
@androidx.annotation.OptIn(UnstableApi::class)
fun createStreamDataSourceFactory(client: OkHttpClient, stream: ExtractedStream): DataSource.Factory {
    val http = OkHttpDataSource.Factory(client).setDefaultRequestProperties(stream.headers)
    val total = stream.contentLengthBytes
    return if (total != null && total > 0 && (stream.useRangeChunks || stream.requireBoundedRange)) {
        val chunk = stream.rangeChunkSizeBytes.coerceAtLeast(MIN_CHUNK_BYTES)
        DataSource.Factory { ChunkedRangeDataSource(http.createDataSource(), total, chunk) }
    } else {
        http
    }
}
