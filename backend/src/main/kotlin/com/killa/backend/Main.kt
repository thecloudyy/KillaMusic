package com.killa.backend

import com.killa.music.youtube.InnerTubeXYouTubeService
import com.killa.music.model.AudioQuality
import com.killa.music.model.Track
import com.killa.music.youtube.SearchResultParser
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeClient
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

private val json = Json { ignoreUnknownKeys = true }
private fun Track.toJson() = buildJsonObject {
    put("id", id); put("title", title); put("author", author)
    put("duration", durationSeconds); put("source", "youtube")
    put("url", "killa-stream://audio/$id"); put("artwork", thumbnailUrl)
}
private fun JsonObject.str(key: String) = get(key)?.jsonPrimitive?.contentOrNull.orEmpty()

/** The parent owns transport. No listener, shell command, or remote code execution. */
fun main() = runBlocking {
    val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(40, TimeUnit.SECONDS).build()
    val service = InnerTubeXYouTubeService(http)
    val catalog = InnerTube(HttpClient(OkHttp) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys=true;encodeDefaults=true;explicitNulls=false }) } })
    val output = Any()
    fun reply(value: JsonObject) { synchronized(output) { println(value.toString()); System.out.flush() } }
    generateSequence(::readlnOrNull).forEach { line ->
        if (line.length > 100_000) return@forEach
        launch(Dispatchers.IO) {
            var id = ""
            try {
                val request = json.parseToJsonElement(line).jsonObject
                id = request.str("id")
                val result: JsonElement = when (request.str("method")) {
                    "search" -> JsonArray(service.search(request.str("query").take(240), 60).map { it.toJson() })
                    "playlist" -> {
                        val playlistId=request.str("playlistId")
                        require(playlistId.matches(Regex("[A-Za-z0-9_-]{10,100}"))) { "Invalid playlist ID" }
                        val raw=catalog.browse(YouTubeClient.WEB,browseId="VL$playlistId").bodyAsText()
                        System.getenv("KILLA_CATALOG_DEBUG")?.let { File(it).writeText(raw) }
                        val tracks=SearchResultParser.parse(raw,500)
                        val root=json.parseToJsonElement(raw).jsonObject
                        val title=root["metadata"]?.jsonObject?.get("playlistMetadataRenderer")?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull ?: "YouTube playlist"
                        buildJsonObject { put("title",title);put("tracks",JsonArray(tracks.map{it.toJson()}));put("limit",500);put("mayHaveMore",raw.contains("continuationItemRenderer")) }
                    }
                    "resolve" -> {
                        val videoId = request.str("videoId")
                        require(videoId.matches(Regex("[A-Za-z0-9_-]{11}"))) { "Invalid video" }
                        val quality = when(request.str("quality")) { "low" -> AudioQuality.Low; "medium" -> AudioQuality.Medium; else -> AudioQuality.High }
                        val stream = service.getAudioStream(videoId, quality).stream
                        buildJsonObject {
                            put("url", stream.audioUrl)
                            put("headers", buildJsonObject { stream.headers.forEach { (k,v) -> put(k,v) } })
                            put("contentLength", stream.contentLengthBytes ?: -1)
                            put("mimeType", stream.mimeType ?: "audio/mp4")
                            put("bounded", stream.useRangeChunks || stream.requireBoundedRange)
                            put("chunkSize", stream.rangeChunkSizeBytes.coerceAtLeast(512 * 1024))
                        }
                    }
                    "ping" -> buildJsonObject { put("ready", true); put("version", "1.2.0") }
                    else -> error("Unsupported music operation")
                }
                reply(buildJsonObject { put("id", id); put("result", result) })
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                reply(buildJsonObject { put("id", id); put("error", e.message?.take(500) ?: "Music service request failed") })
            }
        }
    }
}
