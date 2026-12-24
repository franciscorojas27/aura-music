package com.auramusic.player.download

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

enum class Mp3Quality(
    val label: String,
    val shortLabel: String,
    val ffmpegBitrate: String
) {
    HIGH_320("320 kbps", "320K", "320K"),
    VERY_GOOD_256("256 kbps", "256K", "256K"),
    STANDARD_192("192 kbps", "192K", "192K"),
    LIGHT_128("128 kbps", "128K", "128K")
}

enum class EngineStatus {
    IDLE,
    INITIALIZING,
    READY,
    UPDATING,
    ERROR
}

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    CONVERTING,
    SAVING,
    COMPLETED,
    FAILED,
    CANCELLED
}

data class YouTubeTrackCandidate(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnailUrl: String,
    val videoUrl: String,
    val albumName: String? = null,
    val year: Int = 0,
    val trackNumber: Int = 0,
    val selected: Boolean = true,
    val alreadyDownloaded: Boolean = false
) {
    val formattedDuration: String
        get() {
            if (durationSec <= 0L) return ""
            val h = durationSec / 3600L
            val m = (durationSec % 3600L) / 60L
            val s = durationSec % 60L
            return if (h > 0L) {
                String.format(Locale.US, "%d:%02d:%02d", h, m, s)
            } else {
                String.format(Locale.US, "%d:%02d", m, s)
            }
        }
}

data class YouTubePreview(
    val sourceUrl: String,
    val isPlaylist: Boolean,
    val playlistTitle: String?,
    val tracks: List<YouTubeTrackCandidate>,
    val albumArtist: String? = null,
    val albumYear: Int = 0,
    val albumArtworkUrl: String? = null,
    val isOfficialAlbum: Boolean = false,
    val canSwitchToPlaylist: Boolean = false,
    val canSwitchToSingle: Boolean = false
)

data class DownloadTask(
    val taskId: String,
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String,
    val videoUrl: String,
    val quality: Mp3Quality,
    val albumName: String? = null,
    val year: Int = 0,
    val trackNumber: Int = 0,
    val durationSec: Long = 0L,
    val playlistName: String? = null,
    val autoPlaylistId: String? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val progress: Float = 0f,
    val statusText: String = "En cola",
    val errorMessage: String? = null,
    val savedSongId: Long? = null,
    val savedRelativeFolder: String? = null,
    val lyricsBadge: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    val isActive: Boolean
        get() = status == DownloadStatus.QUEUED ||
            status == DownloadStatus.DOWNLOADING ||
            status == DownloadStatus.CONVERTING ||
            status == DownloadStatus.SAVING
}

data class DownloadsUiState(
    val engineStatus: EngineStatus = EngineStatus.IDLE,
    val engineVersion: String? = null,
    val engineMessage: String? = null,
    val searchMode: DownloadSearchMode = DownloadSearchMode.SONGS,
    val isAnalyzing: Boolean = false,
    val isSearching: Boolean = false,
    val analyzeError: String? = null,
    val preview: YouTubePreview? = null,
    val searchResults: List<YouTubeTrackCandidate> = emptyList(),
    val albumResults: List<CatalogAlbumItem> = emptyList(),
    val artistResults: List<CatalogArtistItem> = emptyList(),
    val selectedArtistProfile: CatalogArtistProfile? = null,
    val selectedQuality: Mp3Quality = Mp3Quality.HIGH_320,
    val createPlaylistForBatch: Boolean = true,
    val hasYouTubeSession: Boolean = false,
    val syncingPlaylistId: String? = null,
    val downloadedVideoIds: Set<String> = emptySet(),
    val tasks: List<DownloadTask> = emptyList()
) {
    val activeCount: Int
        get() = tasks.count { it.isActive }

    val completedCount: Int
        get() = tasks.count { it.status == DownloadStatus.COMPLETED }
}

data class ParsedYouTubeLink(
    val normalizedUrl: String,
    val videoId: String?,
    val playlistId: String?,
    val isPurePlaylist: Boolean,
    val hasPlaylistParam: Boolean,
    val hasVideoParam: Boolean
)

object YouTubeUrlParser {

    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val allowedHosts = setOf(
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
        "youtu.be",
        "www.youtu.be"
    )

    fun extractFirstUrl(rawText: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null
        val match = urlRegex.find(trimmed)?.value?.trimEnd('.', ',', ';', ')', ']')
        if (match != null) return match
        if (trimmed.contains("youtube.com", ignoreCase = true) ||
            trimmed.contains("youtu.be", ignoreCase = true)
        ) {
            return "https://$trimmed"
        }
        return null
    }

    fun parseYouTubeLink(rawInput: String): ParsedYouTubeLink? {
        val extracted = extractFirstUrl(rawInput) ?: return null
        val host = extractHost(extracted)?.lowercase(Locale.ROOT) ?: return null
        if (host !in allowedHosts) return null

        val lower = extracted.lowercase(Locale.ROOT)
        val videoId = extractVideoId(extracted)
        val playlistId = extractQueryParam(extracted, "list")
        val hasList = !playlistId.isNullOrBlank()
        val isPlaylistPath = lower.contains("/playlist")
        val isShortOrWatch = !videoId.isNullOrBlank()

        val isPurePlaylist = isPlaylistPath || (hasList && !isShortOrWatch)

        return ParsedYouTubeLink(
            normalizedUrl = extracted,
            videoId = videoId,
            playlistId = playlistId,
            isPurePlaylist = isPurePlaylist,
            hasPlaylistParam = hasList,
            hasVideoParam = isShortOrWatch
        )
    }

    fun extractVideoId(url: String): String? {
        extractQueryParam(url, "v")?.takeIf { it.length in 8..16 }?.let { return it }
        val withoutQuery = url.substringBefore('?').substringBefore('#')
        val host = extractHost(url)?.lowercase(Locale.ROOT).orEmpty()
        if (host == "youtu.be" || host == "www.youtu.be") {
            return withoutQuery.substringAfterLast('/').takeIf { it.length in 8..16 }
        }
        val shortsMatch = Regex("""/(?:shorts|live|embed)/([a-zA-Z0-9_-]{8,16})""").find(withoutQuery)
        return shortsMatch?.groupValues?.getOrNull(1)
    }

    fun extractQueryParam(url: String, paramName: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return null
        return query.split('&')
            .firstOrNull { it.startsWith("$paramName=", ignoreCase = true) }
            ?.substringAfter('=')
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    fun parseOEmbedPreview(
        rawJson: String,
        videoId: String,
        sourceUrl: String,
        parsedLink: ParsedYouTubeLink
    ): YouTubePreview? {
        val root = runCatching { json.parseToJsonElement(rawJson.trim()).jsonObject }.getOrNull()
            ?: return null
        val title = root.stringOrNull("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val artist = root.stringOrNull("author_name")?.trim()?.ifEmpty { "YouTube" } ?: "YouTube"
        val thumb = root.stringOrNull("thumbnail_url")
            ?.takeIf { it.startsWith("http") }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"

        return YouTubePreview(
            sourceUrl = sourceUrl,
            isPlaylist = false,
            playlistTitle = null,
            tracks = listOf(
                YouTubeTrackCandidate(
                    id = videoId,
                    title = title,
                    artist = artist,
                    durationSec = 0L,
                    thumbnailUrl = thumb,
                    videoUrl = "https://www.youtube.com/watch?v=$videoId",
                    selected = true
                )
            ),
            canSwitchToPlaylist = parsedLink.hasPlaylistParam,
            canSwitchToSingle = false
        )
    }

    fun parsePlaylistHtmlPreview(
        html: String,
        sourceUrl: String,
        parsedLink: ParsedYouTubeLink
    ): YouTubePreview? {
        val jsonPayload = extractYtInitialDataJson(html) ?: return null
        val root = runCatching { json.parseToJsonElement(jsonPayload).jsonObject }.getOrNull()
            ?: return null

        val playlistTitle = runCatching {
            root["metadata"]?.jsonObject
                ?.get("playlistMetadataRenderer")?.jsonObject
                ?.stringOrNull("title")
        }.getOrNull()
            ?: runCatching {
                root["header"]?.jsonObject
                    ?.get("playlistHeaderRenderer")?.jsonObject
                    ?.get("title")?.jsonObject
                    ?.stringOrNull("simpleText")
            }.getOrNull()
            ?: "Playlist de YouTube"

        val tracks = mutableListOf<YouTubeTrackCandidate>()
        val seenIds = mutableSetOf<String>()
        collectPlaylistRenderers(root, tracks, seenIds)

        if (tracks.isEmpty()) return null

        return YouTubePreview(
            sourceUrl = sourceUrl,
            isPlaylist = true,
            playlistTitle = playlistTitle.trim().ifEmpty { "Playlist de YouTube" },
            tracks = tracks,
            canSwitchToPlaylist = false,
            canSwitchToSingle = parsedLink.hasVideoParam
        )
    }

    internal fun extractYtInitialDataJson(html: String): String? {
        val markers = listOf("var ytInitialData = ", "window[\"ytInitialData\"] = ", "ytInitialData = ")
        var startIdx = -1
        for (marker in markers) {
            val idx = html.indexOf(marker)
            if (idx >= 0) {
                startIdx = idx + marker.length
                break
            }
        }
        if (startIdx < 0) return null
        val braceStart = html.indexOf('{', startIdx)
        if (braceStart < 0) return null

        var depth = 0
        var inString = false
        var escaped = false
        for (i in braceStart until html.length) {
            val ch = html[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (ch == '\\') {
                    escaped = true
                } else if (ch == '"') {
                    inString = false
                }
            } else {
                when (ch) {
                    '"' -> inString = true
                    '{' -> depth++
                    '}' -> {
                        depth--
                        if (depth == 0) {
                            return html.substring(braceStart, i + 1)
                        }
                    }
                }
            }
        }
        return null
    }

    private fun collectPlaylistRenderers(
        element: kotlinx.serialization.json.JsonElement,
        out: MutableList<YouTubeTrackCandidate>,
        seenIds: MutableSet<String>
    ) {
        when (element) {
            is JsonObject -> {
                val renderer = element["playlistVideoRenderer"] as? JsonObject
                    ?: element["playlistPanelVideoRenderer"] as? JsonObject
                if (renderer != null) {
                    val videoId = renderer.stringOrNull("videoId")
                    if (!videoId.isNullOrBlank() && seenIds.add(videoId)) {
                        val title = extractYoutubeText(renderer["title"])?.trim().orEmpty()
                        if (title.isNotEmpty() &&
                            !title.equals("[Deleted video]", ignoreCase = true) &&
                            !title.equals("[Private video]", ignoreCase = true)
                        ) {
                            val artist = extractYoutubeText(renderer["shortBylineText"])
                                ?: extractYoutubeText(renderer["longBylineText"])
                                ?: "YouTube"
                            val durationSec = renderer.stringOrNull("lengthSeconds")?.toLongOrNull()
                                ?: parseDurationText(extractYoutubeText(renderer["lengthText"]))
                                ?: 0L
                            val thumb = extractBestThumbnail(
                                renderer["thumbnail"] as? JsonObject ?: renderer,
                                videoId
                            )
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
                    collectPlaylistRenderers(child, out, seenIds)
                }
            }
            is JsonArray -> {
                element.forEach { child ->
                    collectPlaylistRenderers(child, out, seenIds)
                }
            }
            else -> Unit
        }
    }

    private fun extractYoutubeText(element: kotlinx.serialization.json.JsonElement?): String? {
        val obj = element as? JsonObject ?: return null
        obj.stringOrNull("simpleText")?.takeIf { it.isNotBlank() }?.let { return it }
        val runs = obj["runs"] as? JsonArray ?: return null
        return runs.mapNotNull { (it as? JsonObject)?.stringOrNull("text") }
            .joinToString("")
            .takeIf { it.isNotBlank() }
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

    private fun extractHost(url: String): String? {
        val withoutScheme = url.substringAfter("://", "")
        if (withoutScheme.isEmpty()) return null
        return withoutScheme.substringBefore('/').substringBefore('?').substringBefore(':')
    }

    fun parseFlatJsonPreview(
        rawJson: String,
        sourceUrl: String,
        parsedLink: ParsedYouTubeLink,
        requestedPlaylistMode: Boolean
    ): YouTubePreview {
        val root = json.parseToJsonElement(rawJson.trim()).jsonObject
        val type = root.stringOrNull("_type")
        val entries = root["entries"] as? JsonArray

        if (type == "playlist" || entries != null) {
            val playlistTitle = root.stringOrNull("title")
                ?.takeIf { it.isNotBlank() }
                ?: "Playlist de YouTube"

            val tracks = entries.orEmpty().mapIndexedNotNull { idx, elem ->
                val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapIndexedNotNull null
                val title = obj.stringOrNull("title")?.trim().orEmpty()
                if (title.isEmpty() ||
                    title.equals("[Deleted video]", ignoreCase = true) ||
                    title.equals("[Private video]", ignoreCase = true)
                ) {
                    return@mapIndexedNotNull null
                }

                val id = obj.stringOrNull("id")?.takeIf { it.isNotBlank() } ?: "track_$idx"
                val rawUrl = obj.stringOrNull("webpage_url")
                    ?: obj.stringOrNull("url")
                    ?: "https://www.youtube.com/watch?v=$id"
                val videoUrl = if (rawUrl.startsWith("http", ignoreCase = true)) {
                    rawUrl
                } else {
                    "https://www.youtube.com/watch?v=$rawUrl"
                }

                val artist = obj.stringOrNull("artist")
                    ?: obj.stringOrNull("uploader")
                    ?: obj.stringOrNull("channel")
                    ?: "YouTube"

                val duration = obj.longOrNull("duration") ?: 0L
                val thumb = extractBestThumbnail(obj, id)

                YouTubeTrackCandidate(
                    id = id,
                    title = title,
                    artist = artist.trim().ifEmpty { "YouTube" },
                    durationSec = duration,
                    thumbnailUrl = thumb,
                    videoUrl = videoUrl,
                    selected = true
                )
            }

            return YouTubePreview(
                sourceUrl = sourceUrl,
                isPlaylist = true,
                playlistTitle = playlistTitle,
                tracks = tracks,
                canSwitchToPlaylist = false,
                canSwitchToSingle = parsedLink.hasVideoParam
            )
        }

        // Single track JSON
        val id = root.stringOrNull("id")?.takeIf { it.isNotBlank() }
            ?: sourceUrl.hashCode().toString()
        val title = root.stringOrNull("track")
            ?: root.stringOrNull("title")
            ?: "Canción de YouTube"
        val artist = root.stringOrNull("artist")
            ?: root.stringOrNull("uploader")
            ?: root.stringOrNull("channel")
            ?: "YouTube"
        val duration = root.longOrNull("duration") ?: 0L
        val videoUrl = root.stringOrNull("webpage_url")
            ?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: sourceUrl
        val thumb = extractBestThumbnail(root, id)

        return YouTubePreview(
            sourceUrl = sourceUrl,
            isPlaylist = false,
            playlistTitle = null,
            tracks = listOf(
                YouTubeTrackCandidate(
                    id = id,
                    title = title.trim(),
                    artist = artist.trim().ifEmpty { "YouTube" },
                    durationSec = duration,
                    thumbnailUrl = thumb,
                    videoUrl = videoUrl,
                    selected = true
                )
            ),
            canSwitchToPlaylist = !requestedPlaylistMode && parsedLink.hasPlaylistParam,
            canSwitchToSingle = false
        )
    }

    private fun extractBestThumbnail(obj: JsonObject, videoId: String): String {
        val direct = obj.stringOrNull("thumbnail")
        if (!direct.isNullOrBlank() && direct.startsWith("http")) {
            return direct
        }
        val thumbs = obj["thumbnails"] as? JsonArray
        val bestFromList = thumbs?.mapNotNull { el ->
            runCatching { el.jsonObject }.getOrNull()
        }?.maxByOrNull { it["width"]?.jsonPrimitive?.intOrNull ?: 0 }
            ?.stringOrNull("url")

        if (!bestFromList.isNullOrBlank() && bestFromList.startsWith("http")) {
            return bestFromList
        }
        return if (videoId.length in 8..16 && !videoId.startsWith("track_")) {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        } else {
            ""
        }
    }

    fun sanitizeFileName(raw: String, maxLength: Int = 90): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\r\n\t]+"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        return if (cleaned.isEmpty()) "AuraTrack" else cleaned.take(maxLength).trim()
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.longOrNull(key: String): Long? =
        runCatching { this[key]?.jsonPrimitive?.doubleOrNull?.toLong() }.getOrNull()
}
