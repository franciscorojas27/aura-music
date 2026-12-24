package com.auramusic.player.download

import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

data class CleanedTrackQuery(
    val artist: String,
    val title: String
)

data class DownloadedLyricsBundle(
    val primaryLrc: String? = null,
    val spanishLrc: String? = null,
    val englishLrc: String? = null,
    val isSynced: Boolean = false
) {
    val hasAny: Boolean
        get() = !primaryLrc.isNullOrBlank() || !spanishLrc.isNullOrBlank() || !englishLrc.isNullOrBlank()

    val badgeLabel: String?
        get() = when {
            !spanishLrc.isNullOrBlank() && !englishLrc.isNullOrBlank() -> "LRC ES/EN"
            !spanishLrc.isNullOrBlank() -> "LRC ES"
            !englishLrc.isNullOrBlank() -> "LRC EN"
            !primaryLrc.isNullOrBlank() -> "LRC"
            else -> null
        }
}

object LyricsFetcher {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val noiseParenRegex = Regex(
        """[\(\[](?:[^)\]]*(?:official|oficial|video|audio|lyric|letra|visualizer|hd|4k|hq|mv|m/v|live|en vivo|remaster|explicit|clean|prod\.?|topic)[^)\]]*)[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val featRegex = Regex(
        """[\(\[]?\b(?:feat\.?|ft\.?|featuring|con)\b[^)\]]*[\)\]]?""",
        RegexOption.IGNORE_CASE
    )
    private val trailingPipeRegex = Regex("""\s*[\|•].*$""")
    private val artistSuffixRegex = Regex("""\s*(?:-\s*topic|vevo|official|oficial)\s*$""", RegexOption.IGNORE_CASE)

    private val timestampRangeRegex = Regex(
        """(?:(\d{1,2}):)?(\d{2}):(\d{2})[.,](\d{2,3})\s*-->\s*(?:(\d{1,2}):)?(\d{2}):(\d{2})[.,](\d{2,3})"""
    )
    private val htmlTagRegex = Regex("""<[^>]+>|\{\\[^}]+\}""")

    private val spanishWords = setOf(
        "que", "para", "como", "pero", "todo", "cuando", "quiero", "siempre", "noche",
        "amor", "vida", "corazon", "corazón", "porque", "donde", "estoy", "contigo",
        "nada", "solo", "tengo", "puedo", "eres", "mientras", "aquí", "aqui", "sin"
    )
    private val englishWords = setOf(
        "the", "and", "you", "that", "with", "your", "love", "this", "from", "when",
        "never", "know", "just", "like", "what", "don't", "can't", "into", "night",
        "heart", "time", "want", "feel", "back", "down", "away", "yeah", "baby"
    )

    fun cleanTrackMetadata(rawTitle: String, rawArtist: String): CleanedTrackQuery {
        var artist = rawArtist.replace(artistSuffixRegex, "").trim()
        var title = rawTitle
            .replace(trailingPipeRegex, "")
            .replace(noiseParenRegex, " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        // Many YouTube titles follow "Artist - Song Title"
        val dashSeparator = listOf(" - ", " – ", " — ").firstOrNull { title.contains(it) }
        if (dashSeparator != null) {
            val left = title.substringBefore(dashSeparator).trim()
            val right = title.substringAfter(dashSeparator).trim()
            if (left.length in 2..45 && right.length >= 2) {
                artist = left.replace(artistSuffixRegex, "").trim()
                title = right
            }
        }

        title = title.replace(Regex("""\s+"""), " ").trim(' ', '-', '–', '—')
        artist = artist.replace(Regex("""\s+"""), " ").trim(' ', '-', '–', '—')
        if (artist.equals("YouTube", ignoreCase = true) ||
            artist.equals("Artista desconocido", ignoreCase = true)
        ) {
            artist = ""
        }

        return CleanedTrackQuery(
            artist = artist,
            title = title.ifEmpty { rawTitle.trim() }
        )
    }

    fun detectLanguage(lrcText: String): String {
        val plain = lrcText.replace(Regex("""\[\d{1,2}:\d{2}(?:[.:]\d{1,3})?]"""), " ")
            .lowercase(Locale.ROOT)
        if (plain.any { it in "ñ¿¡áéíóúü" }) {
            // Confirm it's predominantly Spanish (not just one accented loanword)
            val esHits = countWordHits(plain, spanishWords)
            val enHits = countWordHits(plain, englishWords)
            if (esHits + 2 >= enHits) return "ES"
        }
        val esCount = countWordHits(plain, spanishWords)
        val enCount = countWordHits(plain, englishWords)
        return when {
            esCount > enCount && esCount >= 2 -> "ES"
            enCount > esCount && enCount >= 2 -> "EN"
            else -> "DEFAULT"
        }
    }

    private fun countWordHits(text: String, vocab: Set<String>): Int {
        var hits = 0
        Regex("""[a-záéíóúñü']+""").findAll(text).forEach { m ->
            if (m.value in vocab) hits++
        }
        return hits
    }

    fun convertVttOrSrtToLrc(rawSub: String): String? {
        if (rawSub.isBlank()) return null
        val lines = rawSub.replace("\r\n", "\n").replace('\r', '\n').lines()
        val lrcEntries = mutableListOf<Pair<Long, String>>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            val match = timestampRangeRegex.find(line)
            if (match != null) {
                val hours = match.groupValues[1].toLongOrNull() ?: 0L
                val minutes = match.groupValues[2].toLongOrNull() ?: 0L
                val seconds = match.groupValues[3].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[4]
                val millis = when (fracRaw.length) {
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    3 -> fracRaw.toLongOrNull() ?: 0L
                    else -> 0L
                }
                val startMs = hours * 3_600_000L + minutes * 60_000L + seconds * 1_000L + millis

                i++
                val textBuilder = mutableListOf<String>()
                while (i < lines.size) {
                    val cueLine = lines[i].trim()
                    if (cueLine.isEmpty()) break
                    if (timestampRangeRegex.containsMatchIn(cueLine)) {
                        i--
                        break
                    }
                    val cleaned = cueLine
                        .replace(htmlTagRegex, "")
                        .replace("&amp;", "&")
                        .replace("&quot;", "\"")
                        .replace("&#39;", "'")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace("&nbsp;", " ")
                        .replace(Regex("""\s+"""), " ")
                        .trim()
                    if (cleaned.isNotEmpty() && !cleaned.startsWith("NOTE", ignoreCase = true)) {
                        textBuilder += cleaned
                    }
                    i++
                }

                val mergedText = textBuilder.joinToString(" ").trim()
                if (mergedText.isNotEmpty()) {
                    val prev = lrcEntries.lastOrNull()
                    if (prev == null || !prev.second.equals(mergedText, ignoreCase = true)) {
                        lrcEntries += startMs to mergedText
                    }
                }
            }
            i++
        }

        if (lrcEntries.size < 2) return null

        return lrcEntries
            .sortedBy { it.first }
            .joinToString("\n") { (ms, text) ->
                val totalSec = ms / 1000L
                val mins = totalSec / 60L
                val secs = totalSec % 60L
                val centis = (ms % 1000L) / 10L
                String.format(Locale.US, "[%02d:%02d.%02d]%s", mins, secs, centis, text)
            }
    }

    fun extractSubtitleFilesFromDir(dir: File): Pair<String?, String?> {
        if (!dir.exists()) return null to null
        val subFiles = dir.listFiles()
            ?.filter {
                it.isFile && (it.extension.equals("vtt", true) || it.extension.equals("srt", true))
            }
            .orEmpty()

        var spanishLrc: String? = null
        var englishLrc: String? = null

        for (file in subFiles) {
            val lower = file.name.lowercase(Locale.ROOT)
            val content = runCatching { file.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            val converted = convertVttOrSrtToLrc(content) ?: continue

            when {
                lower.contains(".es.") || lower.contains(".es-") || lower.contains(".es_") -> {
                    if (spanishLrc == null) spanishLrc = converted
                }
                lower.contains(".en.") || lower.contains(".en-") || lower.contains(".en_") -> {
                    if (englishLrc == null) englishLrc = converted
                }
            }
        }
        return spanishLrc to englishLrc
    }

    suspend fun fetchLyricsBundle(
        rawTitle: String,
        rawArtist: String,
        durationSec: Long = 0L,
        youtubeSpanishLrc: String? = null,
        youtubeEnglishLrc: String? = null
    ): DownloadedLyricsBundle = withContext(Dispatchers.IO) {
        val cleaned = cleanTrackMetadata(rawTitle, rawArtist)
        val lrcLibResult = queryLrcLib(cleaned, durationSec)

        var spanish = youtubeSpanishLrc
        var english = youtubeEnglishLrc
        var primary: String? = null
        var synced = false

        if (lrcLibResult != null) {
            val (lrcContent, isLrcSynced) = lrcLibResult
            primary = lrcContent
            synced = isLrcSynced
            when (detectLanguage(lrcContent)) {
                "ES" -> if (spanish == null || isLrcSynced) spanish = lrcContent
                "EN" -> if (english == null || isLrcSynced) english = lrcContent
            }
        }

        // Choose best primary if LRCLIB didn't return synced lyrics
        if (primary == null || (!synced && (!spanish.isNullOrBlank() || !english.isNullOrBlank()))) {
            when {
                !spanish.isNullOrBlank() -> {
                    primary = spanish
                    synced = true
                }
                !english.isNullOrBlank() -> {
                    primary = english
                    synced = true
                }
            }
        }

        DownloadedLyricsBundle(
            primaryLrc = primary,
            spanishLrc = spanish,
            englishLrc = english,
            isSynced = synced
        )
    }

    private fun queryLrcLib(query: CleanedTrackQuery, durationSec: Long): Pair<String, Boolean>? {
        val titleNoFeat = query.title.replace(featRegex, "").replace(Regex("""\s+"""), " ").trim()
        val effectiveTitle = titleNoFeat.ifEmpty { query.title }

        // 1) Exact /api/get when artist and duration are known
        if (query.artist.isNotBlank() && effectiveTitle.isNotBlank()) {
            val getUrl = buildString {
                append("https://lrclib.net/api/get?track_name=")
                append(URLEncoder.encode(effectiveTitle, "UTF-8"))
                append("&artist_name=")
                append(URLEncoder.encode(query.artist, "UTF-8"))
                if (durationSec > 10L) {
                    append("&duration=")
                    append(durationSec)
                }
            }
            val body = httpGet(getUrl)
            if (body != null) {
                parseSingleLrcLibObject(body)?.let { return it }
            }
        }

        // 2) Fuzzy /api/search with "artist title"
        val searchQueries = buildList {
            if (query.artist.isNotBlank()) add("${query.artist} $effectiveTitle")
            add(effectiveTitle)
        }.distinct()

        for (q in searchQueries) {
            if (q.isBlank()) continue
            val url = "https://lrclib.net/api/search?q=${URLEncoder.encode(q, "UTF-8")}"
            val body = httpGet(url) ?: continue
            val best = pickBestSearchCandidate(body, effectiveTitle, query.artist, durationSec)
            if (best != null) return best
        }

        return null
    }

    internal fun parseSingleLrcLibObject(rawJson: String): Pair<String, Boolean>? {
        val obj = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        if (obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true) return null
        val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.trim()
        if (!synced.isNullOrBlank()) return synced to true
        val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.trim()
        if (!plain.isNullOrBlank()) return plain to false
        return null
    }

    internal fun pickBestSearchCandidate(
        rawJson: String,
        targetTitle: String,
        targetArtist: String,
        durationSec: Long
    ): Pair<String, Boolean>? {
        val arr = runCatching { json.parseToJsonElement(rawJson).jsonArray }.getOrNull() ?: return null
        val normTargetTitle = stripAccents(targetTitle)
        val allTitleTokens = normalizeTokens(targetTitle, dropStopWords = false)
        val targetTitleNorm = normalizeTokens(targetTitle, dropStopWords = true).ifEmpty { allTitleTokens }
        val targetArtistNorm = normalizeTokens(targetArtist, dropStopWords = true)
            .ifEmpty { normalizeTokens(targetArtist, dropStopWords = false) }

        var bestScore = Int.MIN_VALUE
        var bestResult: Pair<String, Boolean>? = null

        for (elem in arr) {
            val obj = (elem as? JsonObject) ?: continue
            if (obj["instrumental"]?.jsonPrimitive?.booleanOrNull == true) continue
            val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull?.trim()
            val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull?.trim()
            val text = synced?.takeIf { it.isNotBlank() } ?: plain?.takeIf { it.isNotBlank() } ?: continue
            val isSynced = !synced.isNullOrBlank()

            val candTitle = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val candArtist = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val candDuration = obj["duration"]?.jsonPrimitive?.doubleOrNull?.toLong() ?: 0L

            val candTitleTokens = normalizeTokens(candTitle, dropStopWords = false)
            val titleOverlap = tokenOverlap(targetTitleNorm, candTitleTokens)
            val titleCoverage = if (targetTitleNorm.isEmpty()) 1f else titleOverlap.toFloat() / targetTitleNorm.size.toFloat()
            val exactTitleMatch = normTargetTitle.length >= 3 && stripAccents(candTitle) == normTargetTitle

            // Require real title match so another track's synced lyrics are NEVER attached
            if (!exactTitleMatch && (titleOverlap == 0 || titleCoverage < 0.6f)) continue

            var score = (titleCoverage * 80f).toInt()
            if (exactTitleMatch) score += 45
            if (isSynced) score += 35

            if (targetArtistNorm.isNotEmpty()) {
                val candArtistTokens = normalizeTokens(candArtist, dropStopWords = false)
                val artistOverlap = tokenOverlap(targetArtistNorm, candArtistTokens)
                if (artistOverlap == 0) {
                    score -= 65
                } else {
                    val artistCoverage = artistOverlap.toFloat() / targetArtistNorm.size.toFloat()
                    score += (artistCoverage * 50f).toInt()
                }
            }

            if (durationSec > 10L && candDuration > 10L) {
                val diff = abs(durationSec - candDuration)
                score += when {
                    diff <= 3L -> 40
                    diff <= 8L -> 20
                    diff <= 15L -> 0
                    else -> -55
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestResult = text to isSynced
            }
        }

        return if (bestScore >= 65) bestResult else null
    }

    private val lyricStopWords = setOf(
        "el", "la", "los", "las", "un", "una", "de", "del", "en", "con", "por", "para", "mi", "tu", "su", "te", "me", "se", "al", "lo", "no", "si",
        "the", "a", "an", "of", "in", "on", "to", "for", "at", "by", "my", "is", "it", "be", "and", "or"
    )

    private fun stripAccents(raw: String): String {
        val nfd = Normalizer.normalize(raw.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return Regex("""\p{InCombiningDiacriticalMarks}+""").replace(nfd, "").trim()
    }

    private fun normalizeTokens(raw: String, dropStopWords: Boolean = false): Set<String> {
        val ascii = stripAccents(raw)
        val tokens = Regex("""[a-z0-9]+""")
            .findAll(ascii)
            .map { it.value }
            .filter { it.length >= 2 }
            .toSet()
        if (!dropStopWords) return tokens
        val filtered = tokens.filterNot { it in lyricStopWords }.toSet()
        return filtered.ifEmpty { tokens }
    }

    private fun tokenOverlap(a: Set<String>, b: Set<String>): Int {
        if (a.isEmpty() || b.isEmpty()) return 0
        return a.count { it in b }
    }

    fun saveLyricsForSong(
        context: Context,
        songId: Long,
        baseFileName: String,
        bundle: DownloadedLyricsBundle
    ) {
        if (!bundle.hasAny) return

        // 1) App-internal lyrics folder (100% reliable on Android 15 Scoped Storage)
        val internalDir = File(context.filesDir, "lyrics").apply { mkdirs() }
        bundle.primaryLrc?.takeIf { it.isNotBlank() }?.let { lrc ->
            runCatching { File(internalDir, "song_$songId.lrc").writeText(lrc, Charsets.UTF_8) }
        }
        bundle.spanishLrc?.takeIf { it.isNotBlank() }?.let { lrc ->
            runCatching { File(internalDir, "song_$songId.es.lrc").writeText(lrc, Charsets.UTF_8) }
        }
        bundle.englishLrc?.takeIf { it.isNotBlank() }?.let { lrc ->
            runCatching { File(internalDir, "song_$songId.en.lrc").writeText(lrc, Charsets.UTF_8) }
        }

        // 2) Public export copy in Download/AuraMusic/Lyrics/ (best-effort)
        val safeBase = YouTubeUrlParser.sanitizeFileName(baseFileName, maxLength = 80)
        bundle.primaryLrc?.takeIf { it.isNotBlank() }?.let { lrc ->
            savePublicLrcBestEffort(context, "$safeBase.lrc", lrc)
        }
        if (!bundle.spanishLrc.isNullOrBlank() && !bundle.englishLrc.isNullOrBlank()) {
            savePublicLrcBestEffort(context, "$safeBase.es.lrc", bundle.spanishLrc)
            savePublicLrcBestEffort(context, "$safeBase.en.lrc", bundle.englishLrc)
        }
    }

    private fun savePublicLrcBestEffort(context: Context, displayName: String, content: String) {
        runCatching {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/AuraMusic/Lyrics/")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null
                )
            } catch (_: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
            }
        }
    }

    private fun httpGet(targetUrl: String): String? {
        val conn = (URL(targetUrl).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 4_000
            conn.readTimeout = 5_000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "AuraMusic/4.2.0 (Android)")
            conn.setRequestProperty("Accept", "application/json")
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }
}
