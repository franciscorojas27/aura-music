package com.auramusic.player.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.auramusic.player.data.model.AppSettings
import com.auramusic.player.data.model.CustomEqPreset
import com.auramusic.player.data.model.PersistedDownloadRecord
import com.auramusic.player.data.model.PersistedEqSettings
import com.auramusic.player.data.model.PersistedUserData
import com.auramusic.player.data.model.SongMetadataOverride
import com.auramusic.player.data.model.SortOption
import com.auramusic.player.data.model.UserPlaylist
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.userDataStore: DataStore<Preferences> by preferencesDataStore(name = "aura_music_store")

class UserLibraryStore(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val payloadKey = stringPreferencesKey("persisted_user_data_v1")

    val userDataFlow: Flow<PersistedUserData> = context.userDataStore.data.map { prefs ->
        val raw = prefs[payloadKey]
        if (raw.isNullOrBlank()) {
            PersistedUserData()
        } else {
            runCatching { json.decodeFromString<PersistedUserData>(raw) }
                .getOrDefault(PersistedUserData())
        }
    }

    private suspend fun update(transform: (PersistedUserData) -> PersistedUserData) {
        context.userDataStore.edit { prefs ->
            val current = prefs[payloadKey]?.let { raw ->
                runCatching { json.decodeFromString<PersistedUserData>(raw) }.getOrNull()
            } ?: PersistedUserData()
            val updated = transform(current)
            prefs[payloadKey] = json.encodeToString(updated)
        }
    }

    suspend fun toggleFavorite(songId: Long) {
        update { state ->
            val next = if (songId in state.favoriteSongIds) {
                state.favoriteSongIds - songId
            } else {
                state.favoriteSongIds + songId
            }
            state.copy(favoriteSongIds = next)
        }
    }

    suspend fun recordSongPlayed(songId: Long) {
        update { state ->
            val nextCount = (state.playCounts[songId] ?: 0) + 1
            val nextCounts = state.playCounts + (songId to nextCount)
            val nextRecents = (listOf(songId) + state.recentSongIds.filterNot { it == songId })
                .take(80)
            state.copy(
                playCounts = nextCounts,
                recentSongIds = nextRecents
            )
        }
    }

    suspend fun createPlaylist(name: String, initialSongId: Long? = null): String {
        val cleanName = name.trim().ifEmpty { "Nueva lista" }
        val newId = UUID.randomUUID().toString()
        update { state ->
            val playlist = UserPlaylist(
                id = newId,
                name = cleanName,
                createdAtMs = System.currentTimeMillis(),
                songIds = if (initialSongId != null) listOf(initialSongId) else emptyList()
            )
            state.copy(playlists = listOf(playlist) + state.playlists)
        }
        return newId
    }

    suspend fun renamePlaylist(playlistId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        update { state ->
            state.copy(
                playlists = state.playlists.map {
                    if (it.id == playlistId) it.copy(name = clean) else it
                }
            )
        }
    }

    suspend fun deletePlaylist(playlistId: String) {
        update { state ->
            state.copy(playlists = state.playlists.filterNot { it.id == playlistId })
        }
    }

    suspend fun addSongToPlaylist(playlistId: String, songId: Long) {
        update { state ->
            state.copy(
                playlists = state.playlists.map { playlist ->
                    if (playlist.id == playlistId && songId !in playlist.songIds) {
                        playlist.copy(songIds = playlist.songIds + songId)
                    } else {
                        playlist
                    }
                }
            )
        }
    }

    suspend fun removeSongFromPlaylist(playlistId: String, songId: Long) {
        update { state ->
            state.copy(
                playlists = state.playlists.map { playlist ->
                    if (playlist.id == playlistId) {
                        playlist.copy(songIds = playlist.songIds.filterNot { it == songId })
                    } else {
                        playlist
                    }
                }
            )
        }
    }

    suspend fun setSortOption(option: SortOption) {
        update { state -> state.copy(sortOptionName = option.name) }
    }

    suspend fun saveEqSettings(eqSettings: PersistedEqSettings) {
        update { state -> state.copy(eqSettings = eqSettings) }
    }

    suspend fun saveCustomEqPreset(preset: CustomEqPreset) {
        update { state ->
            val filtered = state.eqSettings.customPresets.filterNot { it.id == preset.id }
            state.copy(
                eqSettings = state.eqSettings.copy(
                    customPresets = listOf(preset) + filtered,
                    activePresetId = preset.id
                )
            )
        }
    }

    suspend fun deleteCustomEqPreset(presetId: String) {
        update { state ->
            val nextCustom = state.eqSettings.customPresets.filterNot { it.id == presetId }
            val nextActive = if (state.eqSettings.activePresetId == presetId) "CUSTOM" else state.eqSettings.activePresetId
            state.copy(
                eqSettings = state.eqSettings.copy(
                    customPresets = nextCustom,
                    activePresetId = nextActive
                )
            )
        }
    }

    suspend fun savePlaybackSnapshot(
        queueSongIds: List<Long>,
        currentSongId: Long?,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ) {
        update { state ->
            state.copy(
                lastQueueSongIds = queueSongIds.take(500),
                lastPlayingSongId = currentSongId,
                lastPositionMs = positionMs.coerceAtLeast(0L),
                shuffleEnabled = shuffleEnabled,
                repeatMode = repeatMode
            )
        }
    }

    suspend fun updateAppSettings(transform: (AppSettings) -> AppSettings) {
        update { state -> state.copy(appSettings = transform(state.appSettings)) }
    }

    suspend fun addDownloadRecord(record: PersistedDownloadRecord) {
        update { state ->
            val filtered = state.downloadHistory.filterNot { it.videoId == record.videoId }
            state.copy(downloadHistory = (listOf(record) + filtered).take(300))
        }
    }

    suspend fun clearDownloadHistory() {
        update { state -> state.copy(downloadHistory = emptyList()) }
    }

    suspend fun setLyricsOffsetMs(songId: Long, offsetMs: Long) {
        val clamped = offsetMs.coerceIn(-10_000L, 10_000L)
        update { state ->
            val next = if (clamped == 0L) {
                state.lyricsOffsetsMs - songId
            } else {
                state.lyricsOffsetsMs + (songId to clamped)
            }
            state.copy(lyricsOffsetsMs = next)
        }
    }

    suspend fun setSongMetadataOverride(songId: Long, override: SongMetadataOverride?) {
        update { state ->
            val next = if (override == null) {
                state.songMetadataOverrides - songId
            } else {
                state.songMetadataOverrides + (songId to override)
            }
            state.copy(songMetadataOverrides = next)
        }
    }

    suspend fun removeSongReferences(songId: Long) {
        update { state ->
            state.copy(
                favoriteSongIds = state.favoriteSongIds - songId,
                playCounts = state.playCounts - songId,
                recentSongIds = state.recentSongIds.filterNot { it == songId },
                playlists = state.playlists.map { pl ->
                    pl.copy(songIds = pl.songIds.filterNot { it == songId })
                },
                lyricsOffsetsMs = state.lyricsOffsetsMs - songId,
                songMetadataOverrides = state.songMetadataOverrides - songId
            )
        }
    }

    suspend fun exportBackupJson(): String {
        val data = userDataFlow.first()
        return json.encodeToString(data)
    }

    suspend fun importBackupJson(rawJson: String): Boolean {
        val parsed = runCatching { json.decodeFromString<PersistedUserData>(rawJson) }.getOrNull()
            ?: return false
        update { parsed }
        return true
    }
}
