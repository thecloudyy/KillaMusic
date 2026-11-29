package com.killa.music.youtube

import com.killa.music.model.Track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Extracts playable tracks from a raw InnerTube search response. Both the web layout
 * (`videoRenderer`) and the YouTube Music layout (`musicResponsiveListItemRenderer`) are understood.
 * Live streams (no duration) are skipped because they cannot be seeked or downloaded.
 */
internal object SearchResultParser {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val musicLabels = setOf("•", "Song", "Video")

    fun parse(raw: String, maxResults: Int): List<Track> {
        if (raw.isBlank() || maxResults <= 0) return emptyList()
        val root = json.parseToJsonElement(raw)
        val found = LinkedHashMap<String, Track>()
        collect(root, found, maxResults)
        return found.values.toList()
    }

    private fun collect(element: JsonElement, out: LinkedHashMap<String, Track>, max: Int) {
        if (out.size >= max) return
        when (element) {
            is JsonObject -> {
                val video = (element["videoRenderer"] ?: element["playlistVideoRenderer"] ?: element["playlistPanelVideoRenderer"] ?: element["compactVideoRenderer"]).asObject()
                if (video != null) {
                    parseVideo(video)?.let { if (!out.containsKey(it.id)) out[it.id] = it }
                    return
                }
                val music = element["musicResponsiveListItemRenderer"].asObject()
                if (music != null) {
                    parseMusicItem(music)?.let { if (!out.containsKey(it.id)) out[it.id] = it }
                    return
                }
                for (child in element.values) {
                    collect(child, out, max)
                    if (out.size >= max) return
                }
            }
            is JsonArray -> {
                for (child in element) {
                    collect(child, out, max)
                    if (out.size >= max) return
                }
            }
            else -> Unit
        }
    }

    private fun parseVideo(renderer: JsonObject): Track? {
        val id = renderer["videoId"].asString() ?: return null
        val title = textOf(renderer["title"]) ?: return null
        val duration = parseDuration(textOf(renderer["lengthText"]))
            ?: renderer["lengthSeconds"]?.let { (it as? JsonPrimitive)?.content?.toDoubleOrNull() }
            ?: return null
        val author = textOf(renderer["ownerText"])
            ?: textOf(renderer["longBylineText"])
            ?: textOf(renderer["shortBylineText"])
            ?: ""
        return Track(id = id, title = title, author = author, durationSeconds = duration)
    }

    private fun parseMusicItem(renderer: JsonObject): Track? {
        val id = renderer["playlistItemData"].asObject()?.get("videoId").asString() ?: return null
        val columns = renderer["flexColumns"].asArray() ?: return null

        fun columnRuns(index: Int): List<String> =
            columns.getOrNull(index).asObject()
                ?.get("musicResponsiveListItemFlexColumnRenderer").asObject()
                ?.get("text").asObject()
                ?.get("runs").asArray()
                ?.mapNotNull { it.asObject()?.get("text").asString() }
                ?: emptyList()

        val title = columnRuns(0).firstOrNull()?.takeIf { it.isNotBlank() } ?: return null
        val details = columnRuns(1)
        val fixedDuration = renderer["fixedColumns"].asArray()?.firstNotNullOfOrNull { column ->
            val text = column.asObject()?.get("musicResponsiveListItemFixedColumnRenderer").asObject()?.get("text")
            parseDuration(textOf(text))
        }
        val duration = details.asReversed().firstNotNullOfOrNull { parseDuration(it.trim()) } ?: fixedDuration ?: return null
        val author = details.firstOrNull {
            val trimmed = it.trim()
            trimmed.isNotEmpty() && trimmed !in musicLabels && parseDuration(trimmed) == null
        }?.trim() ?: ""
        return Track(id = id, title = title, author = author, durationSeconds = duration)
    }

    private fun textOf(element: JsonElement?): String? {
        val obj = element.asObject() ?: return null
        obj["simpleText"].asString()?.let { return it }
        val runs = obj["runs"].asArray() ?: return null
        val text = runs.joinToString("") { it.asObject()?.get("text").asString().orEmpty() }
        return text.takeIf { it.isNotBlank() }
    }

    /** "3:45" -> 225.0, "1:02:03" -> 3723.0, anything else -> null. */
    private fun parseDuration(text: String?): Double? {
        if (text.isNullOrBlank()) return null
        val parts = text.trim().split(':')
        if (parts.size !in 2..3) return null
        var seconds = 0L
        for (part in parts) {
            val value = part.toLongOrNull() ?: return null
            if (value < 0) return null
            seconds = seconds * 60 + value
        }
        return seconds.toDouble()
    }

    private fun JsonElement?.asObject(): JsonObject? = this as? JsonObject

    private fun JsonElement?.asArray(): JsonArray? = this as? JsonArray

    private fun JsonElement?.asString(): String? =
        (this as? JsonPrimitive)?.takeIf { it.isString }?.content
}
