package com.auramusic.player.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Fast native HTTP search for YouTube songs/videos (< 0.5s, no Python subprocess).
 */
object YouTubeSearchFetcher {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun searchSongs(
        query: String,
        limit: Int = 15
    ): List<YouTubeTrackCandidate> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        // sp=EgIQAQ%3D%3D restricts results to videos (excludes channels/playlists/ads)
        val searchUrl = "https://www.youtube.com/results?search_query=$encoded&sp=EgIQAQ%3D%3D&hl=es"
        val html = httpGet(searchUrl) ?: return@withContext emptyList()

        parseSearchHtml(html, limit = limit)
    }

    internal fun parseSearchHtml(
        html: String,
        limit: Int = 15
    ): List<YouTubeTrackCandidate> {
        val payload = YouTubeUrlParser.extractYtInitialDataJson(html) ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
            ?: return emptyList()

        val results = mutableListOf<YouTubeTrackCandidate>()
        val seenIds = mutableSetOf<String>()
        collectVideoRenderers(root, results, seenIds, limit)
        return results
    }

    private fun collectVideoRenderers(
        element: JsonElement,
        out: MutableList<YouTubeTrackCandidate>,
        seenIds: MutableSet<String>,
        limit: Int
    ) {
        if (out.size >= limit) return
        when (element) {
            is JsonObject -> {
                val renderer = element["videoRenderer"] as? JsonObject
                if (renderer != null) {
                    val videoId = renderer.stringOrNull("videoId")
                    if (!videoId.isNullOrBlank() && seenIds.add(videoId)) {
                        val title = extractText(renderer["title"])?.trim().orEmpty()
                        val artist = extractText(renderer["ownerText"])
                            ?: extractText(renderer["longBylineText"])
                            ?: extractText(renderer["shortBylineText"])
                            ?: "YouTube"
                        val durationText = extractText(renderer["lengthText"])
                        val durationSec = parseDurationText(durationText) ?: 0L

                        // Skip live streams (durationSec == 0 when lengthText is null)
                        if (title.isNotEmpty() && durationSec in 15L..7200L) {
                            val thumb = extractThumb(renderer["thumbnail"] as? JsonObject, videoId)
                            out += YouTubeTrackCandidate(
                                id = videoId,
                                title = title,
                                artist = artist.trim().ifEmpty { "YouTube" },
                                durationSec = durationSec,
                                thumbnailUrl = thumb,
                                videoUrl = "https://www.youtube.com/watch?v=$videoId",
                                selected = true
                            )
                        }
                    }
                }
                element.values.forEach { child ->
                    if (out.size < limit) collectVideoRenderers(child, out, seenIds, limit)
                }
            }
            is JsonArray -> {
                element.forEach { child ->
                    if (out.size < limit) collectVideoRenderers(child, out, seenIds, limit)
                }
            }
            else -> Unit
        }
    }

    private fun extractText(element: JsonElement?): String? {
        val obj = element as? JsonObject ?: return null
        obj.stringOrNull("simpleText")?.takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return null
        return runs.mapNotNull { (it as? JsonObject)?.stringOrNull("text") }
            .joinToString("")
            .takeIf { it.isNotBlank() }
    }

    private fun extractThumb(thumbObj: JsonObject?, videoId: String): String {
        val list = thumbObj?.get("thumbnails") as? JsonArray
        val best = list?.mapNotNull { it as? JsonObject }
            ?.lastOrNull()
            ?.stringOrNull("url")
        return if (!best.isNullOrBlank() && best.startsWith("http")) {
            best
        } else {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }
    }

    private fun parseDurationText(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.trim().split(':').mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> parts[0] * 60L + parts[1]
            3 -> parts[0] * 3600L + parts[1] * 60L + parts[2]
            else -> null
        }
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun httpGet(targetUrl: String): String? {
        val conn = (URL(targetUrl).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 4_500
            conn.readTimeout = 6_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            )
            conn.setRequestProperty("Accept-Language", "es-ES,es;q=0.9,en;q=0.8")
            conn.setRequestProperty("Cookie", "SOCS=CAI; CONSENT=YES+cb")
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
