package com.auramusic.player.data.repository

import android.content.ContentUris
import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.auramusic.player.data.metadata.AudioFileTagTools
import com.auramusic.player.data.model.AudioTechInfo
import com.auramusic.player.data.model.LyricLine
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.TrackLyrics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class MusicRepository(private val context: Context) {

    suspend fun scanDeviceMusic(): List<Song> = withContext(Dispatchers.IO) {
        val songs = mutableListOf<Song>()
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.ARTIST_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.IS_MUSIC,
            MediaStore.Audio.Media.DISPLAY_NAME
        )

        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf("4000")
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        runCatching {
            context.contentResolver.query(
                collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val artistIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST_ID)
                val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val relPathCol = cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
                val bucketCol = cursor.getColumnIndex(MediaStore.Audio.Media.BUCKET_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
                val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
                val isMusicCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.IS_MUSIC)
                val displayNameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val durationMs = cursor.getLong(durationCol)
                    val isMusic = cursor.getInt(isMusicCol) != 0
                    val rawPath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val combinedPathLower = "$rawPath/$relPath".lowercase(Locale.ROOT)

                    if (isExcludedSystemFolder(combinedPathLower)) continue
                    if (!isMusic && durationMs < 15_000L) continue

                    val displayName = if (displayNameCol >= 0) cursor.getString(displayNameCol).orEmpty() else ""
                    val rawTitle = cursor.getString(titleCol)?.trim().orEmpty()
                    val title = rawTitle.ifEmpty {
                        displayName.substringBeforeLast('.').ifEmpty { "Pista $id" }
                    }

                    val rawArtist = cursor.getString(artistCol)?.trim().orEmpty()
                    val artist = if (rawArtist.isEmpty() || rawArtist.equals("<unknown>", ignoreCase = true)) {
                        "Artista desconocido"
                    } else {
                        rawArtist
                    }

                    val rawAlbum = cursor.getString(albumCol)?.trim().orEmpty()
                    val album = if (rawAlbum.isEmpty() || rawAlbum.equals("<unknown>", ignoreCase = true)) {
                        "Álbum desconocido"
                    } else {
                        rawAlbum
                    }

                    val albumId = cursor.getLong(albumIdCol)
                    val artistId = cursor.getLong(artistIdCol)
                    val mimeType = cursor.getString(mimeCol).orEmpty()
                    val sizeBytes = cursor.getLong(sizeCol)
                    val dateAdded = cursor.getLong(dateAddedCol)
                    val year = cursor.getInt(yearCol)
                    val trackNumber = cursor.getInt(trackCol) % 1000

                    val contentUri = ContentUris.withAppendedId(collection, id)
                    val scopedArtUri = contentUri.buildUpon().appendPath("albumart").build().toString()

                    val bucketName = if (bucketCol >= 0) cursor.getString(bucketCol)?.trim().orEmpty() else ""
                    val derivedFolderPath = when {
                        rawPath.contains('/') -> rawPath.substringBeforeLast('/')
                        relPath.isNotBlank() -> relPath.trimEnd('/')
                        else -> "Música"
                    }
                    val folderName = bucketName.ifEmpty {
                        derivedFolderPath.substringAfterLast('/').ifEmpty { "Música" }
                    }

                    songs += Song(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = albumId,
                        artistId = artistId,
                        durationMs = durationMs,
                        contentUri = contentUri.toString(),
                        albumArtUri = scopedArtUri,
                        folderName = folderName,
                        folderPath = derivedFolderPath,
                        filePath = rawPath.ifEmpty { "$relPath$displayName" },
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        dateAddedSec = dateAdded,
                        year = year,
                        trackNumber = trackNumber
                    )
                }
            }
        }

        songs
    }

    suspend fun extractAudioTechInfo(song: Song): AudioTechInfo = withContext(Dispatchers.IO) {
        val fallbackFormat = song.shortFormatLabel
        if (song.contentUri.isBlank()) return@withContext AudioTechInfo(formatLabel = fallbackFormat)

        var sampleRate = 0
        var bitrateBps = 0
        var channels = 2
        var bitDepth = 0

        runCatching {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, Uri.parse(song.contentUri), null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("audio/")) {
                        if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (format.containsKey(MediaFormat.KEY_BIT_RATE)) {
                            bitrateBps = format.getInteger(MediaFormat.KEY_BIT_RATE)
                        }
                        if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            val enc = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
                            bitDepth = when {
                                enc == AudioFormat.ENCODING_PCM_16BIT -> 16
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    enc == AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                    enc == AudioFormat.ENCODING_PCM_32BIT -> 32
                                enc == AudioFormat.ENCODING_PCM_FLOAT -> 32
                                else -> 0
                            }
                        }
                        break
                    }
                }
            } finally {
                runCatching { extractor.release() }
            }
        }

        // Fallback bitrate estimate from file size & duration if container omitted KEY_BIT_RATE (common on FLAC/WAV)
        val bitrateKbps = when {
            bitrateBps > 0 -> (bitrateBps / 1000)
            song.sizeBytes > 0L && song.durationMs > 1000L -> {
                ((song.sizeBytes * 8L) / song.durationMs).toInt()
            }
            else -> 0
        }

        AudioTechInfo(
            formatLabel = fallbackFormat,
            sampleRateHz = sampleRate,
            bitrateKbps = bitrateKbps,
            channelCount = channels,
            bitDepth = bitDepth
        )
    }

    suspend fun resolveExternalUri(uri: Uri): Song? = withContext(Dispatchers.IO) {
        runCatching {
            var displayName = ""
            var sizeBytes = 0L
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx).orEmpty()
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            var title = displayName.substringBeforeLast('.').ifEmpty { "Audio externo" }
            var artist = "Archivo local"
            var album = "Reproducción directa"
            var durationMs = 0L
            val mimeType = context.contentResolver.getType(uri).orEmpty()

            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it.trim() }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it.trim() }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it.trim() }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.let { durationMs = it }
            } finally {
                runCatching { retriever.release() }
            }

            val syntheticId = -(uri.toString().hashCode().toLong().let { if (it == 0L) 1L else kotlin.math.abs(it) })
            Song(
                id = syntheticId,
                title = title,
                artist = artist,
                album = album,
                albumId = -1L,
                artistId = -1L,
                durationMs = durationMs,
                contentUri = uri.toString(),
                albumArtUri = "",
                folderName = "Archivos",
                folderPath = "Externo",
                filePath = displayName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                dateAddedSec = System.currentTimeMillis() / 1000L,
                year = 0,
                trackNumber = 0
            )
        }.getOrNull()
    }

    suspend fun loadLyricsForSong(song: Song): TrackLyrics? = withContext(Dispatchers.IO) {
        val internalDir = File(context.filesDir, "lyrics")
        val langTracks = linkedMapOf<String, TrackLyrics>()

        // 1) Check language-specific .lrc files (internal app lyrics store + sibling folder)
        val esCandidates = buildList {
            add(File(internalDir, "song_${song.id}.es.lrc"))
            if (song.filePath.isNotBlank()) {
                val audioFile = File(song.filePath)
                add(File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.es.lrc"))
            }
        }
        val enCandidates = buildList {
            add(File(internalDir, "song_${song.id}.en.lrc"))
            if (song.filePath.isNotBlank()) {
                val audioFile = File(song.filePath)
                add(File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.en.lrc"))
            }
        }
        val primaryCandidates = buildList {
            if (song.filePath.isNotBlank()) {
                val audioFile = File(song.filePath)
                add(File(audioFile.parentFile, "${audioFile.nameWithoutExtension}.lrc"))
            }
            add(File(internalDir, "song_${song.id}.lrc"))
        }

        readFirstParsedLrc(esCandidates)?.let { langTracks["ES"] = it }
        readFirstParsedLrc(enCandidates)?.let { langTracks["EN"] = it }
        val primary = readFirstParsedLrc(primaryCandidates)

        val selectedLang: String
        val baseTrack: TrackLyrics = when {
            primary != null -> {
                selectedLang = when {
                    langTracks.size >= 2 && langTracks["ES"]?.lines == primary.lines -> "ES"
                    langTracks.size >= 2 && langTracks["EN"]?.lines == primary.lines -> "EN"
                    langTracks.containsKey("ES") -> "ES"
                    langTracks.containsKey("EN") -> "EN"
                    else -> "DEFAULT"
                }
                primary
            }
            langTracks.containsKey("ES") -> {
                selectedLang = "ES"
                langTracks.getValue("ES")
            }
            langTracks.containsKey("EN") -> {
                selectedLang = "EN"
                langTracks.getValue("EN")
            }
            else -> {
                // 2) Fallback: read embedded lyrics directly inside MP3 (ID3 USLT) or FLAC (Vorbis LYRICS)
                val embeddedRaw = AudioFileTagTools.extractEmbeddedLyrics(
                    context = context,
                    contentUri = song.contentUri,
                    filePath = song.filePath
                )
                val embeddedParsed = embeddedRaw?.let { parseLrcContent(it) } ?: return@withContext null
                selectedLang = "DEFAULT"
                embeddedParsed
            }
        }

        baseTrack.copy(
            languageTracks = langTracks,
            activeLanguage = selectedLang
        )
    }

    suspend fun saveManualLyricsForSong(
        song: Song,
        rawText: String,
        languageCode: String = "DEFAULT"
    ): TrackLyrics? = withContext(Dispatchers.IO) {
        val internalDir = File(context.filesDir, "lyrics").apply { mkdirs() }
        val clean = rawText.trim()
        if (clean.isEmpty()) {
            when (languageCode.uppercase(Locale.ROOT)) {
                "ES" -> File(internalDir, "song_${song.id}.es.lrc").delete()
                "EN" -> File(internalDir, "song_${song.id}.en.lrc").delete()
                else -> {
                    File(internalDir, "song_${song.id}.lrc").delete()
                    File(internalDir, "song_${song.id}.es.lrc").delete()
                    File(internalDir, "song_${song.id}.en.lrc").delete()
                }
            }
            return@withContext loadLyricsForSong(song)
        }

        val targetFile = when (languageCode.uppercase(Locale.ROOT)) {
            "ES" -> File(internalDir, "song_${song.id}.es.lrc")
            "EN" -> File(internalDir, "song_${song.id}.en.lrc")
            else -> File(internalDir, "song_${song.id}.lrc")
        }
        targetFile.writeText(clean, Charsets.UTF_8)
        if (languageCode.equals("ES", ignoreCase = true) || languageCode.equals("EN", ignoreCase = true)) {
            val primary = File(internalDir, "song_${song.id}.lrc")
            if (!primary.exists()) {
                primary.writeText(clean, Charsets.UTF_8)
            }
        }
        loadLyricsForSong(song)
    }

    private fun readFirstParsedLrc(files: List<File>): TrackLyrics? {
        for (f in files) {
            val parsed = runCatching {
                if (f.exists() && f.canRead()) parseLrcContent(f.readText(Charsets.UTF_8)) else null
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun isExcludedSystemFolder(pathLower: String): Boolean {
        return pathLower.contains("/ringtones/") ||
            pathLower.contains("/notifications/") ||
            pathLower.contains("/alarms/") ||
            pathLower.contains("/system/media/") ||
            pathLower.contains("/whatsapp/media/whatsapp voice notes")
    }

    companion object {
        private val lrcRegex = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

        fun parseLrcContent(raw: String): TrackLyrics? {
            if (raw.isBlank()) return null
            val syncedLines = mutableListOf<LyricLine>()
            val plainLines = mutableListOf<LyricLine>()

            raw.lineSequence().forEach { line ->
                val trimmed = line.trim()
                if (trimmed.isEmpty()) return@forEach
                val matches = lrcRegex.findAll(trimmed).toList()
                if (matches.isNotEmpty()) {
                    val lyricText = trimmed.substring(matches.last().range.last + 1).trim()
                    for (match in matches) {
                        val min = match.groupValues[1].toLongOrNull() ?: 0L
                        val sec = match.groupValues[2].toLongOrNull() ?: 0L
                        val fracStr = match.groupValues[3]
                        val millis = when (fracStr.length) {
                            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                            3 -> fracStr.toLongOrNull() ?: 0L
                            else -> 0L
                        }
                        val totalMs = min * 60_000L + sec * 1_000L + millis
                        if (lyricText.isNotEmpty()) {
                            syncedLines += LyricLine(timeMs = totalMs, text = lyricText)
                        }
                    }
                } else if (!trimmed.startsWith("[")) {
                    plainLines += LyricLine(timeMs = 0L, text = trimmed)
                }
            }

            return when {
                syncedLines.isNotEmpty() -> TrackLyrics(
                    isSynced = true,
                    lines = syncedLines.sortedBy { it.timeMs }
                )
                plainLines.isNotEmpty() -> TrackLyrics(
                    isSynced = false,
                    lines = plainLines
                )
                else -> null
            }
        }
    }
}
