package com.auramusic.player.data.model

import kotlinx.serialization.Serializable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sin

data class AudioArtworkRequest(
    val songId: Long,
    val contentUri: String,
    val albumArtUri: String,
    val albumId: Long,
    val customCoverPath: String? = null
)

data class AudioTechInfo(
    val formatLabel: String,
    val sampleRateHz: Int = 0,
    val bitrateKbps: Int = 0,
    val channelCount: Int = 2,
    val bitDepth: Int = 0
) {
    val summaryBadge: String
        get() = buildList {
            add(formatLabel)
            if (bitDepth >= 24) add("${bitDepth}-bit")
            if (sampleRateHz > 0) {
                val khz = sampleRateHz / 1000.0
                val formatted = if (sampleRateHz % 1000 == 0) {
                    "${sampleRateHz / 1000} kHz"
                } else {
                    String.format(Locale.US, "%.1f kHz", khz)
                }
                add(formatted)
            }
            if (bitrateKbps > 0) add("$bitrateKbps kbps")
        }.joinToString(" • ")
}

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val artistId: Long,
    val durationMs: Long,
    val contentUri: String,
    val albumArtUri: String,
    val folderName: String,
    val folderPath: String,
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val dateAddedSec: Long,
    val year: Int,
    val trackNumber: Int,
    val customCoverPath: String? = null
) {
    val artworkRequest: AudioArtworkRequest
        get() = AudioArtworkRequest(
            songId = id,
            contentUri = contentUri,
            albumArtUri = albumArtUri,
            albumId = albumId,
            customCoverPath = customCoverPath
        )

    val audioBadge: String
        get() {
            val lowerMime = mimeType.lowercase(Locale.ROOT)
            val lowerPath = filePath.lowercase(Locale.ROOT)
            return when {
                lowerMime.contains("flac") || lowerPath.endsWith(".flac") -> "FLAC • HI-RES"
                lowerMime.contains("wav") || lowerPath.endsWith(".wav") -> "WAV • LOSSLESS"
                lowerMime.contains("alac") || lowerPath.endsWith(".alac") -> "ALAC • LOSSLESS"
                lowerMime.contains("aiff") || lowerPath.endsWith(".aiff") -> "AIFF • HI-RES"
                lowerMime.contains("opus") || lowerPath.endsWith(".opus") -> "OPUS"
                lowerMime.contains("vorbis") || lowerMime.contains("ogg") || lowerPath.endsWith(".ogg") -> "OGG"
                lowerMime.contains("mp4") || lowerMime.contains("aac") || lowerPath.endsWith(".m4a") || lowerPath.endsWith(".aac") -> "AAC"
                lowerMime.contains("mpeg") || lowerPath.endsWith(".mp3") -> "MP3"
                else -> "AUDIO"
            }
        }

    val isLosslessOrHiRes: Boolean
        get() {
            val badge = audioBadge
            return badge.contains("HI-RES") || badge.contains("LOSSLESS")
        }

    val isMp3: Boolean
        get() = mimeType.contains("mpeg", ignoreCase = true) ||
            filePath.endsWith(".mp3", ignoreCase = true)

    val shortFormatLabel: String
        get() = audioBadge.substringBefore(" ")

    val formattedDuration: String
        get() = formatDurationMs(durationMs)

    val formattedSize: String
        get() {
            if (sizeBytes <= 0L) return ""
            val mb = sizeBytes.toDouble() / (1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f MB", mb)
        }

    val waveformBars: List<Float> by lazy {
        generateWaveformSilhouette(seed = id xor title.hashCode().toLong(), count = 52)
    }
}

data class Album(
    val id: Long,
    val title: String,
    val artist: String,
    val year: Int,
    val songs: List<Song>
) {
    val representativeArtwork: AudioArtworkRequest?
        get() = songs.firstOrNull()?.artworkRequest

    val totalDurationMs: Long
        get() = songs.sumOf { it.durationMs }
}

data class Artist(
    val name: String,
    val songs: List<Song>,
    val albumCount: Int
) {
    val representativeArtwork: AudioArtworkRequest?
        get() = songs.firstOrNull()?.artworkRequest
}

data class MusicFolder(
    val name: String,
    val path: String,
    val songs: List<Song>
) {
    val representativeArtwork: AudioArtworkRequest?
        get() = songs.firstOrNull()?.artworkRequest
}

@Serializable
data class UserPlaylist(
    val id: String,
    val name: String,
    val createdAtMs: Long,
    val songIds: List<Long> = emptyList(),
    val customCoverPath: String? = null
)

@Serializable
data class DeviceEqProfile(
    val deviceKey: String,
    val deviceName: String,
    val enabled: Boolean = true,
    val bandGainsDb: List<Float> = List(10) { 0f },
    val preampDb: Float = 0f,
    val bassShelfDb: Float = 0f,
    val trebleShelfDb: Float = 0f,
    val compressorModeName: String = "OFF",
    val stereoWidth: Float = 0f,
    val activePresetId: String = "FLAT"
)

@Serializable
data class SyncedYouTubePlaylist(
    val id: String,
    val title: String,
    val sourceUrl: String,
    val linkedAuraPlaylistId: String? = null,
    val lastSyncedAtMs: Long = 0L,
    val lastKnownTrackCount: Int = 0
)

@Serializable
data class SongBookmark(
    val id: String,
    val positionMs: Long,
    val label: String,
    val createdAtMs: Long = 0L
)

@Serializable
data class CustomEqPreset(
    val id: String,
    val name: String,
    val bandGainsDb: List<Float>,
    val preampDb: Float = 0f,
    val bassShelfDb: Float = 0f,
    val trebleShelfDb: Float = 0f,
    val stereoWidth: Float = 0f
)

@Serializable
data class PersistedEqSettings(
    val enabled: Boolean = false,
    val bandGainsDb: List<Float> = List(10) { 0f },
    val preampDb: Float = 0f,
    val limiterEnabled: Boolean = true,
    val compressorModeName: String = "OFF",
    val bassShelfDb: Float = 0f,
    val trebleShelfDb: Float = 0f,
    val stereoWidth: Float = 0f,
    val balanceLr: Float = 0f,
    val monoEnabled: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val activePresetId: String = "FLAT",
    val skipSilence: Boolean = false,
    val customPresets: List<CustomEqPreset> = emptyList()
)

@Serializable
data class SongMetadataOverride(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val year: Int? = null,
    val customCoverPath: String? = null
)

@Serializable
data class PersistedDownloadRecord(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String = "",
    val qualityName: String = "HIGH_320",
    val savedSongId: Long? = null,
    val savedRelativeFolder: String? = null,
    val lyricsBadge: String? = null,
    val downloadedAtMs: Long = 0L
)

@Serializable
data class AppSettings(
    val defaultMp3QualityName: String = "HIGH_320",
    val autoDownloadLyrics: Boolean = true,
    val preferredLyricsLanguage: String = "ES",
    val volumeNormalizationEnabled: Boolean = false,
    val keepScreenOnWhilePlaying: Boolean = false,
    val autoSwitchDeviceEq: Boolean = true,
    val resumeOnHeadsetConnect: Boolean = false,
    val smoothSleepFadeOut: Boolean = true,
    val swipeRowGesturesEnabled: Boolean = true,
    val lyricsFontScale: Float = 1.0f,
    val highContrastText: Boolean = false,
    val nightUltraDimEnabled: Boolean = false,
    val nightUltraDimLevel: Float = 0.42f,
    val reduceVisualEffects: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val excludedFolderPaths: Set<String> = emptySet()
)

fun shouldKeepScreenOn(
    isViewingLyrics: Boolean,
    keepScreenOnWhilePlaying: Boolean,
    isPlaying: Boolean,
    isDrivingMode: Boolean = false
): Boolean = isViewingLyrics || isDrivingMode || (keepScreenOnWhilePlaying && isPlaying)

@Serializable
data class PersistedUserData(
    val favoriteSongIds: Set<Long> = emptySet(),
    val playCounts: Map<Long, Int> = emptyMap(),
    val recentSongIds: List<Long> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val lastQueueSongIds: List<Long> = emptyList(),
    val lastPlayingSongId: Long? = null,
    val lastPositionMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = 0,
    val sortOptionName: String = SortOption.DATE_ADDED.name,
    val eqSettings: PersistedEqSettings = PersistedEqSettings(),
    val appSettings: AppSettings = AppSettings(),
    val downloadHistory: List<PersistedDownloadRecord> = emptyList(),
    val lyricsOffsetsMs: Map<Long, Long> = emptyMap(),
    val songMetadataOverrides: Map<Long, SongMetadataOverride> = emptyMap(),
    val deviceEqProfiles: Map<String, DeviceEqProfile> = emptyMap(),
    val syncedYouTubePlaylists: List<SyncedYouTubePlaylist> = emptyList(),
    val songBookmarks: Map<Long, List<SongBookmark>> = emptyMap(),
    val totalListeningMs: Long = 0L,
    val dailyListeningMs: Map<String, Long> = emptyMap(),
    val artistListeningMs: Map<String, Long> = emptyMap()
)

enum class SortOption(val label: String) {
    DATE_ADDED("Recientes"),
    TITLE("Título A–Z"),
    ARTIST("Artista"),
    DURATION("Duración")
}

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class TrackLyrics(
    val isSynced: Boolean,
    val lines: List<LyricLine>,
    val languageTracks: Map<String, TrackLyrics> = emptyMap(),
    val activeLanguage: String = "DEFAULT"
)

fun formatDurationMs(durationMs: Long): String {
    val totalSeconds = (durationMs.coerceAtLeast(0L)) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun generateWaveformSilhouette(seed: Long, count: Int = 52): List<Float> {
    var state = if (seed == 0L) 0x5DEECE66DL else seed
    return List(count) { index ->
        state = state * 6364136223846793005L + 1442695040888963407L
        val pseudo = ((state ushr 33).toInt() and 0x7FFF) / 32767f
        val progress = index.toFloat() / (count - 1).coerceAtLeast(1)
        val envelope = sin(progress * Math.PI).toFloat().coerceIn(0.32f, 1.0f)
        val harmonic = (abs(sin((index * 0.43 + (seed and 15)).toDouble())).toFloat() * 0.35f)
        val value = (0.22f + pseudo * 0.52f + harmonic) * (0.45f + 0.55f * envelope)
        value.coerceIn(0.18f, 1.0f)
    }
}
