package com.killa.music.youtube

import com.killa.music.model.AudioQuality
import com.killa.music.model.MusicAppException
import com.killa.music.model.MusicErrorKind
import com.killa.music.model.Track
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeHttpException
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.ExtractedStream
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.StreamResolveException
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import com.metrolist.innertubex.extraction.AudioQuality as InnerAudioQuality

/** A resolved audio-only stream for one video. Never log it: it carries signed URLs. */
class AudioStreamDescriptor(
    val videoId: String,
    val stream: ExtractedStream,
) {
    val fileExtension: String
        get() = if (stream.mimeType?.contains("webm", ignoreCase = true) == true) ".webm" else ".m4a"
}

interface YouTubeService {
    suspend fun search(query: String, maxResults: Int): List<Track>

    suspend fun getAudioStream(videoId: String, quality: AudioQuality): AudioStreamDescriptor

    suspend fun download(
        descriptor: AudioStreamDescriptor,
        destination: File,
        onProgress: (Double) -> Unit,
    )
}

/** [YouTubeService] backed by InnerTubeX. */
class InnerTubeXYouTubeService(private val mediaHttpClient: OkHttpClient) : YouTubeService {

    private class Stack {
        val innerTube = InnerTube(
            httpClient = HttpClient(OkHttp) {
                install(ContentNegotiation) {
                    json(Json {
                        ignoreUnknownKeys = true
                        encodeDefaults = true
                        explicitNulls = false
                    })
                }
                install(HttpTimeout) {
                    requestTimeoutMillis = 60_000
                    connectTimeoutMillis = 10_000
                    socketTimeoutMillis = 15_000
                }
            },
        )
        val extractor: InnerTubeExtractor

        init {
            val configStore = RemotePlayerConfigStore(
                httpClient = innerTube.httpClient,
                repository = PlayerConfigRepository.disabled(),
            )
            val cipher = YouTubeCipherService(innerTube.httpClient, configStore)
            extractor = InnerTubeExtractor(
                configParser = YtConfigParserImpl(
                    innerTube.httpClient,
                    innerTube,
                    configStore,
                    cipherService = cipher,
                ),
                cipherService = cipher,
                innerTube = innerTube,
            )
        }
    }

    private val stack: Stack by lazy { Stack() }

    override suspend fun search(query: String, maxResults: Int): List<Track> {
        val text = query.trim()
        if (text.isEmpty()) return emptyList()

        val primary = attempt { SearchResultParser.parse(fetchSearch(YouTubeClient.WEB, text), maxResults) }
        primary.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }

        // Fallback: the YouTube Music catalogue, in case the web response layout changed.
        val secondary = attempt { SearchResultParser.parse(fetchSearch(YouTubeClient.WEB_REMIX, text), maxResults) }
        secondary.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return it }

        val failure = primary.exceptionOrNull() ?: secondary.exceptionOrNull()
        if (failure != null) throw translate(failure)
        return emptyList()
    }

    override suspend fun getAudioStream(videoId: String, quality: AudioQuality): AudioStreamDescriptor =
        withContext(Dispatchers.IO) {
            try {
                val stream = stack.extractor.extract(
                    videoId = videoId,
                    hints = STREAM_HINTS,
                    audioQuality = quality.toInnerTube(),
                ) ?: throw MusicAppException(
                    "No audio stream is available for this video.",
                    MusicErrorKind.Unavailable,
                )
                AudioStreamDescriptor(videoId, stream)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                throw translate(e)
            }
        }

    override suspend fun download(
        descriptor: AudioStreamDescriptor,
        destination: File,
        onProgress: (Double) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            try {
                StreamDownloader(mediaHttpClient).download(descriptor.stream, destination, onProgress)
            } catch (e: CancellationException) {
                throw e
            } catch (e: MusicAppException) {
                throw e
            } catch (e: IOException) {
                val storage = e.message?.contains("space", ignoreCase = true) == true
                throw MusicAppException(
                    if (storage) {
                        "Couldn't save the file. Check your free storage."
                    } else {
                        "Network problem (${e.message}). Check your connection and try again."
                    },
                    if (storage) MusicErrorKind.Storage else MusicErrorKind.Network,
                    e,
                )
            }
        }
    }

    private suspend fun fetchSearch(client: YouTubeClient, query: String): String =
        withContext(Dispatchers.IO) {
            stack.innerTube.search(client, query = query).bodyAsText()
        }

    private suspend fun <T> attempt(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }

    private fun translate(error: Throwable): MusicAppException = when (error) {
        is MusicAppException -> error
        is StreamResolveException -> when (error.reason) {
            StreamResolveException.Reason.NETWORK -> MusicAppException(
                "Network problem. Check your connection and try again.", MusicErrorKind.Network, error,
            )
            StreamResolveException.Reason.UNAVAILABLE -> MusicAppException(
                "This video is unavailable.", MusicErrorKind.Unavailable, error,
            )
            StreamResolveException.Reason.NO_PLAYABLE_STREAM -> MusicAppException(
                "No audio stream is available for this video.", MusicErrorKind.Unavailable, error,
            )
            StreamResolveException.Reason.AGE_RESTRICTED,
            StreamResolveException.Reason.EXPLICIT_UNSUPPORTED,
            StreamResolveException.Reason.NO_MUSIC_VIDEO,
            -> MusicAppException(
                "This video can't be played (private, age-restricted, region-locked or paid).",
                MusicErrorKind.Unavailable,
                error,
            )
            StreamResolveException.Reason.UNKNOWN -> MusicAppException(
                error.message ?: "Couldn't load this video.", MusicErrorKind.Unknown, error,
            )
        }
        is InnerTubeHttpException -> if (error.status.value == 429) {
            MusicAppException(
                "YouTube is rate-limiting requests. Please wait a minute and try again.",
                MusicErrorKind.Network,
                error,
            )
        } else {
            MusicAppException(
                "YouTube returned an error (HTTP ${error.status.value}). Please try again.",
                MusicErrorKind.Network,
                error,
            )
        }
        is IOException -> MusicAppException(
            "Network problem (${error.message}). Check your connection and try again.",
            MusicErrorKind.Network,
            error,
        )
        else -> MusicAppException(
            "Couldn't load music. Please try again.", MusicErrorKind.Unknown, error,
        )
    }

    private fun AudioQuality.toInnerTube(): InnerAudioQuality = when (this) {
        AudioQuality.Low -> InnerAudioQuality.LOW
        AudioQuality.Medium -> InnerAudioQuality.AUTO
        AudioQuality.High -> InnerAudioQuality.HIGH
    }

    private companion object {
        /**
         * The player consumes plain HTTP audio through Media3, so HLS and SABR transports are
         * switched off; bounded-range clients stay enabled and are served by a chunked data source.
         */
        val STREAM_HINTS: ContentHints = ContentHints(wantVideo = false).withStreamCapabilities(
            allowHls = false,
            allowSabr = false,
            allowBoundedRange = true,
            allowProgressive = false,
        )
    }
}
