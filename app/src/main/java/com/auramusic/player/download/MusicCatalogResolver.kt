package com.auramusic.player.download

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.abs

enum class DownloadSearchMode(val label: String) {
    SONGS("Canciones"),
    ALBUMS("Álbumes"),
    ARTISTS("Artistas")
}

data class CatalogAlbumItem(
    val collectionId: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val trackCount: Int,
    val artworkUrl: String
)

data class CatalogArtistItem(
    val artistId: Long,
    val name: String,
    val genre: String,
    val artworkUrl: String = ""
)

data class CatalogArtistProfile(
    val artist: CatalogArtistItem,
    val topSongs: List<YouTubeTrackCandidate>,
    val albums: List<CatalogAlbumItem>
)

data class CatalogTrackMatch(
    val title: String,
    val artist: String,
    val album: String,
    val year: Int,
    val trackNumber: Int,
    val durationSec: Long,
    val artworkUrl: String
)

/**
 * Queries official music catalog metadata (Songs, Full Albums, Artist Discographies,
 * crisp 600x600 1:1 album artwork, track numbers, and release years) so downloads
 * behave like a real music store rather than raw YouTube videos.
 */
object MusicCatalogResolver {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun searchCatalogSongs(
        query: String,
        limit: Int = 18
    ): List<YouTubeTrackCandidate> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=$limit"
        val raw = httpGetText(url) ?: return@withContext emptyList()
        parseCatalogSongsJson(raw)
    }

    suspend fun searchCatalogAlbums(
        query: String,
        limit: Int = 18
    ): List<CatalogAlbumItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=album&limit=$limit"
        val raw = httpGetText(url) ?: return@withContext emptyList()
        parseCatalogAlbumsJson(raw)
    }

    suspend fun lookupAlbumTracks(album: CatalogAlbumItem): YouTubePreview? = withContext(Dispatchers.IO) {
        val url = "https://itunes.apple.com/lookup?id=${album.collectionId}&entity=song&limit=200"
        val raw = httpGetText(url) ?: return@withContext null
        parseAlbumLookupJson(raw, fallbackAlbum = album)
    }

    suspend fun searchCatalogArtists(
        query: String,
        limit: Int = 14
    ): List<CatalogArtistItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val artistsUrl = "https://itunes.apple.com/search?term=$encoded&media=music&entity=musicArtist&limit=$limit"
        val songsUrl = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=10"

        coroutineScope {
            val artistsDeferred = async { httpGetText(artistsUrl) }
            val songsDeferred = async { httpGetText(songsUrl) }
            val rawArtists = artistsDeferred.await() ?: return@coroutineScope emptyList()
            val artByArtistId = songsDeferred.await()?.let { extractArtistArtworkMap(it) }.orEmpty()
            parseCatalogArtistsJson(rawArtists, artByArtistId)
        }
    }

    suspend fun lookupArtistProfile(artist: CatalogArtistItem): CatalogArtistProfile? = withContext(Dispatchers.IO) {
        val songsUrl = "https://itunes.apple.com/lookup?id=${artist.artistId}&entity=song&limit=25"
        val albumsUrl = "https://itunes.apple.com/lookup?id=${artist.artistId}&entity=album&limit=30"

        coroutineScope {
            val songsDef = async { httpGetText(songsUrl) }
            val albumsDef = async { httpGetText(albumsUrl) }

            val topSongs = songsDef.await()?.let { parseCatalogSongsJson(it) }.orEmpty()
            val albums = albumsDef.await()?.let { parseCatalogAlbumsJson(it) }.orEmpty()

            if (topSongs.isEmpty() && albums.isEmpty()) return@coroutineScope null

            val resolvedArtwork = artist.artworkUrl.ifBlank {
                albums.firstOrNull()?.artworkUrl
                    ?: topSongs.firstOrNull()?.thumbnailUrl
                    ?: ""
            }
            CatalogArtistProfile(
                artist = artist.copy(artworkUrl = resolvedArtwork),
                topSongs = topSongs,
                albums = albums
            )
        }
    }

    suspend fun matchSingleTrackMetadata(
        cleanTitle: String,
        cleanArtist: String,
        durationSec: Long
    ): CatalogTrackMatch? = withContext(Dispatchers.IO) {
        if (cleanTitle.isBlank()) return@withContext null
        val term = if (cleanArtist.isNotBlank() && !cleanArtist.equals("YouTube", ignoreCase = true)) {
            "$cleanArtist $cleanTitle"
        } else {
            cleanTitle
        }
        val encoded = URLEncoder.encode(term, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=8"
        val raw = httpGetText(url, connectTimeoutMs = 2_800, readTimeoutMs = 3_200) ?: return@withContext null
        pickBestTrackMatch(raw, cleanTitle, cleanArtist, durationSec)
    }

    suspend fun downloadCoverBytes(artworkUrl: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!artworkUrl.startsWith("http", ignoreCase = true)) return@withContext null
        val conn = (URL(artworkUrl).openConnection() as? HttpURLConnection) ?: return@withContext null
        try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 4_000
            conn.readTimeout = 5_000
            conn.instanceFollowRedirects = true
            if (conn.responseCode !in 200..299) return@withContext null
            val bytes = conn.inputStream.use { it.readBytes() }
            bytes.takeIf { it.size in 512..(8 * 1024 * 1024) }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    internal fun parseCatalogSongsJson(rawJson: String): List<YouTubeTrackCandidate> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        val seenKeys = mutableSetOf<String>()
        val out = mutableListOf<YouTubeTrackCandidate>()

        for (el in results) {
            val obj = el as? JsonObject ?: continue
            val wrapper = obj.stringOrNull("wrapperType")
            val kind = obj.stringOrNull("kind")
            if (wrapper != "track" && kind != "song") continue

            val trackId = obj.longOrNull("trackId") ?: continue
            val title = obj.stringOrNull("trackName")?.trim().orEmpty()
            val artist = obj.stringOrNull("artistName")?.trim().orEmpty()
            if (title.isEmpty() || artist.isEmpty()) continue

            val album = obj.stringOrNull("collectionName")?.trim()
                ?.replace(Regex("""\s*-\s*Single$""", RegexOption.IGNORE_CASE), "")
                .orEmpty()
                .ifEmpty { title }
            val durationSec = (obj.longOrNull("trackTimeMillis") ?: 0L) / 1000L
            val trackNumber = obj.intOrNull("trackNumber") ?: 0
            val year = obj.stringOrNull("releaseDate")?.take(4)?.toIntOrNull() ?: 0
            val artwork = upgradeItunesArtworkUrl(obj.stringOrNull("artworkUrl100").orEmpty())

            val dedupKey = "${artist.lowercase(Locale.ROOT)}|${title.lowercase(Locale.ROOT)}|${album.lowercase(Locale.ROOT)}"
            if (!seenKeys.add(dedupKey)) continue

            out += YouTubeTrackCandidate(
                id = "cat_$trackId",
                title = title,
                artist = artist,
                albumName = album,
                year = year,
                trackNumber = trackNumber,
                durationSec = durationSec,
                thumbnailUrl = artwork,
                videoUrl = "", // Resolved to pure studio audio stream on download
                selected = true
            )
        }
        return out
    }

    internal fun parseCatalogAlbumsJson(rawJson: String): List<CatalogAlbumItem> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        val seenIds = mutableSetOf<Long>()
        val out = mutableListOf<CatalogAlbumItem>()

        for (el in results) {
            val obj = el as? JsonObject ?: continue
            if (obj.stringOrNull("wrapperType") != "collection") continue
            val collectionId = obj.longOrNull("collectionId") ?: continue
            if (!seenIds.add(collectionId)) continue

            val title = obj.stringOrNull("collectionName")?.trim().orEmpty()
            val artist = obj.stringOrNull("artistName")?.trim().orEmpty()
            if (title.isEmpty() || artist.isEmpty()) continue

            val trackCount = obj.intOrNull("trackCount") ?: 0
            if (trackCount <= 0) continue
            val year = obj.stringOrNull("releaseDate")?.take(4)?.toIntOrNull() ?: 0
            val artwork = upgradeItunesArtworkUrl(obj.stringOrNull("artworkUrl100").orEmpty())

            out += CatalogAlbumItem(
                collectionId = collectionId,
                title = title,
                artist = artist,
                year = year,
                trackCount = trackCount,
                artworkUrl = artwork
            )
        }
        return out
    }

    internal fun parseAlbumLookupJson(rawJson: String, fallbackAlbum: CatalogAlbumItem): YouTubePreview? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val results = root["results"] as? JsonArray ?: return null

        var albumTitle = fallbackAlbum.title
        var albumArtist = fallbackAlbum.artist
        var albumYear = fallbackAlbum.year
        var albumArt = fallbackAlbum.artworkUrl

        val tracks = mutableListOf<Pair<Int, YouTubeTrackCandidate>>()

        for (el in results) {
            val obj = el as? JsonObject ?: continue
            when (obj.stringOrNull("wrapperType")) {
                "collection" -> {
                    obj.stringOrNull("collectionName")?.trim()?.takeIf { it.isNotEmpty() }?.let { albumTitle = it }
                    obj.stringOrNull("artistName")?.trim()?.takeIf { it.isNotEmpty() }?.let { albumArtist = it }
                    obj.stringOrNull("releaseDate")?.take(4)?.toIntOrNull()?.let { if (it > 0) albumYear = it }
                    obj.stringOrNull("artworkUrl100")?.takeIf { it.isNotBlank() }?.let {
                        albumArt = upgradeItunesArtworkUrl(it)
                    }
                }
                "track" -> {
                    val trackId = obj.longOrNull("trackId") ?: continue
                    val title = obj.stringOrNull("trackName")?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val artist = obj.stringOrNull("artistName")?.trim().orEmpty().ifEmpty { albumArtist }
                    val durationSec = (obj.longOrNull("trackTimeMillis") ?: 0L) / 1000L
                    val discNumber = (obj.intOrNull("discNumber") ?: 1).coerceAtLeast(1)
                    val trackNumber = (obj.intOrNull("trackNumber") ?: (tracks.size + 1)).coerceAtLeast(1)
                    val sortKey = discNumber * 1000 + trackNumber
                    val art = obj.stringOrNull("artworkUrl100")
                        ?.takeIf { it.isNotBlank() }
                        ?.let { upgradeItunesArtworkUrl(it) }
                        ?: albumArt

                    tracks += sortKey to YouTubeTrackCandidate(
                        id = "cat_$trackId",
                        title = title,
                        artist = artist,
                        albumName = albumTitle,
                        year = albumYear,
                        trackNumber = trackNumber,
                        durationSec = durationSec,
                        thumbnailUrl = art,
                        videoUrl = "",
                        selected = true
                    )
                }
            }
        }

        if (tracks.isEmpty()) return null

        return YouTubePreview(
            sourceUrl = "catalog://album/${fallbackAlbum.collectionId}",
            isPlaylist = true,
            playlistTitle = albumTitle,
            albumArtist = albumArtist,
            albumYear = albumYear,
            albumArtworkUrl = albumArt,
            isOfficialAlbum = true,
            tracks = tracks.sortedBy { it.first }.map { it.second }
        )
    }

    internal fun parseCatalogArtistsJson(
        rawJson: String,
        artworkByArtistId: Map<Long, String>
    ): List<CatalogArtistItem> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"] as? JsonArray ?: return emptyList()
        val out = mutableListOf<CatalogArtistItem>()
        val seen = mutableSetOf<Long>()

        for (el in results) {
            val obj = el as? JsonObject ?: continue
            if (obj.stringOrNull("wrapperType") != "artist") continue
            val id = obj.longOrNull("artistId") ?: continue
            if (!seen.add(id)) continue
            val name = obj.stringOrNull("artistName")?.trim().orEmpty()
            if (name.isEmpty()) continue
            val genre = obj.stringOrNull("primaryGenreName")?.trim().orEmpty().ifEmpty { "Artista" }
            out += CatalogArtistItem(
                artistId = id,
                name = name,
                genre = genre,
                artworkUrl = artworkByArtistId[id].orEmpty()
            )
        }
        return out
    }

    private fun extractArtistArtworkMap(rawSongsJson: String): Map<Long, String> {
        val root = runCatching { json.parseToJsonElement(rawSongsJson).jsonObject }.getOrNull() ?: return emptyMap()
        val results = root["results"] as? JsonArray ?: return emptyMap()
        val map = mutableMapOf<Long, String>()
        for (el in results) {
            val obj = el as? JsonObject ?: continue
            val artistId = obj.longOrNull("artistId") ?: continue
            if (artistId in map) continue
            val art = obj.stringOrNull("artworkUrl100")?.takeIf { it.isNotBlank() } ?: continue
            map[artistId] = upgradeItunesArtworkUrl(art)
        }
        return map
    }

    internal fun pickBestTrackMatch(
        rawJson: String,
        cleanTitle: String,
        cleanArtist: String,
        durationSec: Long
    ): CatalogTrackMatch? {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
        val results = root["results"] as? JsonArray ?: return null
        val targetTitleTokens = tokenize(cleanTitle)
        if (targetTitleTokens.isEmpty()) return null
        val targetArtistTokens = tokenize(cleanArtist)

        var bestScore = Int.MIN_VALUE
        var bestMatch: CatalogTrackMatch? = null

        for (el in results) {
            val obj = el as? JsonObject ?: continue
            if (obj.stringOrNull("wrapperType") != "track") continue
            val candTitle = obj.stringOrNull("trackName")?.trim().orEmpty()
            val candArtist = obj.stringOrNull("artistName")?.trim().orEmpty()
            if (candTitle.isEmpty() || candArtist.isEmpty()) continue

            val candTitleTokens = tokenize(candTitle)
            val titleHits = targetTitleTokens.count { it in candTitleTokens }
            if (titleHits == 0) continue

            var score = titleHits * 30
            if (candTitle.equals(cleanTitle, ignoreCase = true)) score += 35

            if (targetArtistTokens.isNotEmpty()) {
                val candArtistTokens = tokenize(candArtist)
                val artistHits = targetArtistTokens.count { it in candArtistTokens }
                if (artistHits == 0) score -= 25 else score += artistHits * 25
            }

            val candDurSec = (obj.longOrNull("trackTimeMillis") ?: 0L) / 1000L
            if (durationSec > 15L && candDurSec > 15L) {
                val diff = abs(durationSec - candDurSec)
                score += when {
                    diff <= 4L -> 40
                    diff <= 10L -> 18
                    diff <= 20L -> 0
                    else -> -55
                }
            }

            if (score > bestScore) {
                bestScore = score
                val rawAlbum = obj.stringOrNull("collectionName")?.trim()
                    ?.replace(Regex("""\s*-\s*Single$""", RegexOption.IGNORE_CASE), "")
                    .orEmpty()
                    .ifEmpty { candTitle }
                bestMatch = CatalogTrackMatch(
                    title = candTitle,
                    artist = candArtist,
                    album = rawAlbum,
                    year = obj.stringOrNull("releaseDate")?.take(4)?.toIntOrNull() ?: 0,
                    trackNumber = obj.intOrNull("trackNumber") ?: 0,
                    durationSec = candDurSec,
                    artworkUrl = upgradeItunesArtworkUrl(obj.stringOrNull("artworkUrl100").orEmpty())
                )
            }
        }

        return if (bestScore >= 45) bestMatch else null
    }

    fun upgradeItunesArtworkUrl(rawUrl: String): String {
        if (rawUrl.isBlank()) return ""
        return rawUrl
            .replace("100x100bb", "600x600bb")
            .replace("60x60bb", "600x600bb")
    }

    private fun tokenize(raw: String): Set<String> {
        return Regex("""[a-z0-9áéíóúñü]+""")
            .findAll(raw.lowercase(Locale.ROOT))
            .map { it.value }
            .filter { it.length >= 2 }
            .toSet()
    }

    private fun JsonObject.stringOrNull(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun JsonObject.intOrNull(key: String): Int? =
        runCatching { this[key]?.jsonPrimitive?.intOrNull }.getOrNull()

    private fun JsonObject.longOrNull(key: String): Long? =
        runCatching { this[key]?.jsonPrimitive?.longOrNull }.getOrNull()

    private fun httpGetText(
        targetUrl: String,
        connectTimeoutMs: Int = 4_500,
        readTimeoutMs: Int = 5_500
    ): String? {
        val conn = (URL(targetUrl).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "AuraMusic/6.0.0 (Android)")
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
