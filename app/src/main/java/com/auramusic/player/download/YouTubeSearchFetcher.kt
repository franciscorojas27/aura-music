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
import java.util.Locale
import kotlin.math.abs

/**
 * Fast native HTTP YouTube audio search & studio-stream resolver (< 0.5s).
 * Prioritizes Topic / Official Audio tracks and filters out video clutter, skits, and clickbait.
 */
object YouTubeSearchFetcher {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val hardJunkVideoRegex = Regex(
        """\b(?:reaction|reacci[oó]n|review|tutorial|interview|entrevista|behind the scenes|detr[aá]s de c[aá]maras|teaser|trailer|tr[aá]iler|making of|karaoke|ringtone|parody|parodia|unboxing|gameplay)\b""",
        RegexOption.IGNORE_CASE
    )

    private val videoNoiseIndicatorRegex = Regex(
        """\b(?:official\s+music\s+video|official\s+video|video\s+oficial|videoclip|m/v|\bmv\b)\b""",
        RegexOption.IGNORE_CASE
    )

    private val audioQualityIndicatorRegex = Regex(
        """\b(?:official\s+audio|audio\s+oficial|lyric\s+video|letra|visualizer)\b""",
        RegexOption.IGNORE_CASE
    )

    suspend fun searchSongs(
        query: String,
        limit: Int = 15,
        preferStudioAudio: Boolean = true
    ): List<YouTubeTrackCandidate> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        // Bias query toward clean audio tracks unless user explicitly typed "video"
        val userAskedForVideo = cleanQuery.contains("video", ignoreCase = true)
        val effectiveQuery = if (preferStudioAudio && !userAskedForVideo) {
            "$cleanQuery audio"
        } else {
            cleanQuery
        }

        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        // sp=EgIQAQ%3D%3D restricts results to playable items (excludes channels/ads)
        val searchUrl = "https://www.youtube.com/results?search_query=$encoded&sp=EgIQAQ%3D%3D&hl=es"
        val html = httpGet(searchUrl) ?: return@withContext emptyList()

        parseSearchHtml(
            html = html,
            limit = limit,
            filterVideoJunk = preferStudioAudio && !userAskedForVideo
        )
    }

    /**
     * Resolves a clean catalog track (Title + Artist + Album + exact studio duration)
     * into the single best studio-audio YouTube videoId & URL, avoiding music videos with intros/skits.
     */
    suspend fun resolveBestStudioAudioVideo(
        title: String,
        artist: String,
        album: String? = null,
        targetDurationSec: Long = 0L
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        val cleanTitle = title.trim()
        val cleanArtist = artist.trim()
        if (cleanTitle.isEmpty()) return@withContext null

        val queries = buildList {
            if (cleanArtist.isNotEmpty()) {
                add("$cleanArtist - $cleanTitle topic")
                add("$cleanArtist - $cleanTitle official audio")
            } else {
                add("$cleanTitle official audio")
            }
        }

        val titleLower = cleanTitle.lowercase(Locale.ROOT)
        val wantsLive = titleLower.contains("live") || titleLower.contains("vivo")
        val wantsSlowed = titleLower.contains("slowed") || titleLower.contains("sped")
        val wantsRemix = titleLower.contains("remix")
        val titleTokens = tokenize(cleanTitle)
        val artistTokens = tokenize(cleanArtist)

        for (q in queries) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val html = httpGet("https://www.youtube.com/results?search_query=$encoded&sp=EgIQAQ%3D%3D&hl=es")
                ?: continue
            val rawItems = parseRawRenderers(html, maxScan = 16)
            if (rawItems.isEmpty()) continue

            var bestScore = Int.MIN_VALUE
            var bestId: String? = null

            for (item in rawItems) {
                val rawLow = item.rawTitle.lowercase(Locale.ROOT)
                val ownerLow = item.rawOwner.lowercase(Locale.ROOT)

                if (hardJunkVideoRegex.containsMatchIn(rawLow)) continue
                if (item.durationSec !in 20L..2400L) continue

                val candTokens = tokenize("${item.rawTitle} ${item.rawOwner}")
                val titleHits = titleTokens.count { it in candTokens }
                if (titleTokens.isNotEmpty() && titleHits == 0) continue

                var score = titleHits * 24
                if (artistTokens.isNotEmpty()) {
                    score += artistTokens.count { it in candTokens } * 18
                }

                // Strongly prefer official "- Topic" auto-generated album audio uploads
                if (ownerLow.contains("- topic") || ownerLow.endsWith("topic")) {
                    score += 75
                }
                if (audioQualityIndicatorRegex.containsMatchIn(rawLow)) {
                    score += 32
                }

                // Penalize music videos with skits/intros and non-studio variants
                if (videoNoiseIndicatorRegex.containsMatchIn(rawLow)) {
                    score -= 50
                }
                if (!wantsLive && (rawLow.contains(" live") || rawLow.contains("en vivo") || rawLow.contains("(live"))) {
                    score -= 65
                }
                if (!wantsSlowed && (rawLow.contains("slowed") || rawLow.contains("sped up") || rawLow.contains("nightcore"))) {
                    score -= 80
                }
                if (!wantsRemix && rawLow.contains("remix")) {
                    score -= 45
                }
                if (rawLow.contains("cover") && !titleLower.contains("cover")) {
                    score -= 65
                }

                // Exact studio duration matching eliminates music videos with long acting intros/outros
                if (targetDurationSec > 15L) {
                    val diff = abs(item.durationSec - targetDurationSec)
                    score += when {
                        diff <= 3L -> 65
                        diff <= 8L -> 40
                        diff <= 16L -> 10
                        diff <= 30L -> -25
                        else -> -85
                    }
                }

                if (!album.isNullOrBlank() && rawLow.contains(album.lowercase(Locale.ROOT))) {
                    score += 15
                }

                if (score > bestScore) {
                    bestScore = score
                    bestId = item.videoId
                }
            }

            if (bestId != null && bestScore >= 25) {
                return@withContext bestId to "https://www.youtube.com/watch?v=$bestId"
            }
        }
        null
    }

    internal fun parseSearchHtml(
        html: String,
        limit: Int = 15,
        filterVideoJunk: Boolean = false
    ): List<YouTubeTrackCandidate> {
        val rawRenderers = parseRawRenderers(html, maxScan = limit * 3)
        if (rawRenderers.isEmpty()) return emptyList()

        val scored = rawRenderers.mapNotNull { item ->
            if (filterVideoJunk && hardJunkVideoRegex.containsMatchIn(item.rawTitle)) {
                return@mapNotNull null
            }

            val cleaned = LyricsFetcher.cleanTrackMetadata(item.rawTitle, item.rawOwner)
            val displayTitle = if (filterVideoJunk) cleaned.title else item.rawTitle
            val displayArtist = cleaned.artist.ifEmpty {
                item.rawOwner.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
                    .ifEmpty { "YouTube" }
            }

            var rankBoost = 0
            if (filterVideoJunk) {
                if (item.rawOwner.contains("- Topic", ignoreCase = true)) rankBoost += 40
                if (audioQualityIndicatorRegex.containsMatchIn(item.rawTitle)) rankBoost += 20
                if (videoNoiseIndicatorRegex.containsMatchIn(item.rawTitle)) rankBoost -= 30
            }

            rankBoost to YouTubeTrackCandidate(
                id = item.videoId,
                title = displayTitle,
                artist = displayArtist,
                durationSec = item.durationSec,
                thumbnailUrl = item.thumbnailUrl,
                videoUrl = "https://www.youtube.com/watch?v=${item.videoId}",
                selected = true
            )
        }

        val ordered = if (filterVideoJunk) {
            scored.sortedByDescending { it.first }.map { it.second }
        } else {
            scored.map { it.second }
        }
        return ordered.take(limit)
    }

    private data class RawVideoItem(
        val videoId: String,
        val rawTitle: String,
        val rawOwner: String,
        val durationSec: Long,
        val thumbnailUrl: String
    )

    private fun parseRawRenderers(html: String, maxScan: Int): List<RawVideoItem> {
        val payload = YouTubeUrlParser.extractYtInitialDataJson(html) ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(payload).jsonObject }.getOrNull()
            ?: return emptyList()

        val results = mutableListOf<RawVideoItem>()
        val seenIds = mutableSetOf<String>()
        collectVideoRenderers(root, results, seenIds, maxScan)
        return results
    }

    private fun collectVideoRenderers(
        element: JsonElement,
        out: MutableList<RawVideoItem>,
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
                        val owner = extractText(renderer["ownerText"])
                            ?: extractText(renderer["longBylineText"])
                            ?: extractText(renderer["shortBylineText"])
                            ?: "YouTube"
                        val durationText = extractText(renderer["lengthText"])
                        val durationSec = parseDurationText(durationText) ?: 0L

                        // Skip live streams (durationSec == 0 when lengthText is null)
                        if (title.isNotEmpty() && durationSec in 15L..7200L) {
                            val thumb = extractThumb(renderer["thumbnail"] as? JsonObject, videoId)
                            out += RawVideoItem(
                                videoId = videoId,
                                rawTitle = title,
                                rawOwner = owner.trim(),
                                durationSec = durationSec,
                                thumbnailUrl = thumb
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

    private fun tokenize(raw: String): Set<String> {
        return Regex("""[a-z0-9áéíóúñü]+""")
            .findAll(raw.lowercase(Locale.ROOT))
            .map { it.value }
            .filter { it.length >= 2 }
            .toSet()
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
