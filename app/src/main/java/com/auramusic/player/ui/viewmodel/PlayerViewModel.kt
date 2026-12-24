package com.auramusic.player.ui.viewmodel

import android.app.Application
import android.app.PendingIntent
import android.content.ComponentName
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.auramusic.player.AuraApplication
import com.auramusic.player.data.artwork.loadArtworkBitmap
import com.auramusic.player.data.metadata.AudioFileTagTools
import com.auramusic.player.data.metadata.EmbeddedTagUpdate
import com.auramusic.player.data.model.Album
import com.auramusic.player.data.model.AppSettings
import com.auramusic.player.data.model.Artist
import com.auramusic.player.data.model.AudioTechInfo
import com.auramusic.player.data.model.CustomEqPreset
import com.auramusic.player.data.model.DeviceEqProfile
import com.auramusic.player.data.model.MusicFolder
import com.auramusic.player.data.model.PersistedUserData
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.SongBookmark
import com.auramusic.player.data.model.SongMetadataOverride
import com.auramusic.player.data.model.SortOption
import com.auramusic.player.data.model.SyncedYouTubePlaylist
import com.auramusic.player.data.model.TrackLyrics
import com.auramusic.player.data.model.UserPlaylist
import com.auramusic.player.data.model.formatDurationMs
import com.auramusic.player.download.CatalogAlbumItem
import com.auramusic.player.download.CatalogArtistItem
import com.auramusic.player.download.DownloadSearchMode
import com.auramusic.player.download.DownloadsUiState
import com.auramusic.player.download.LyricsFetcher
import com.auramusic.player.download.Mp3Quality
import com.auramusic.player.download.YouTubeTrackCandidate
import com.auramusic.player.download.YouTubeUrlParser
import com.auramusic.player.playback.AudioOutputDevice
import com.auramusic.player.playback.CompressorMode
import com.auramusic.player.playback.EqualizerUiState
import com.auramusic.player.playback.MusicPlaybackService
import com.auramusic.player.playback.StudioEqPreset
import com.auramusic.player.ui.screens.ListeningStatsSummary
import com.auramusic.player.ui.screens.PlaylistSortMode
import com.auramusic.player.ui.screens.buildListeningStatsSummary
import com.auramusic.player.ui.theme.AuraPalette
import com.auramusic.player.ui.theme.extractAuraPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class LibraryFilter(val label: String) {
    ALL("Todas"),
    FAVORITES("Favoritas"),
    RECENT("Recientes")
}

data class SleepTimerState(
    val active: Boolean = false,
    val endOfTrack: Boolean = false,
    val remainingMs: Long = 0L
)

data class PlaybackUiState(
    val currentSong: Song? = null,
    val queue: List<Song> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val palette: AuraPalette = AuraPalette(),
    val lyrics: TrackLyrics? = null,
    val lyricsOffsetMs: Long = 0L,
    val isFetchingLyrics: Boolean = false,
    val bookmarks: List<SongBookmark> = emptyList(),
    val techInfo: AudioTechInfo? = null,
    val sleepTimer: SleepTimerState = SleepTimerState()
)

data class LibraryUiState(
    val isScanning: Boolean = false,
    val hasLoadedOnce: Boolean = false,
    val allSongs: List<Song> = emptyList(),
    val filteredSongs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val folders: List<MusicFolder> = emptyList(),
    val favoriteIds: Set<Long> = emptySet(),
    val playlists: List<UserPlaylist> = emptyList(),
    val recentSongs: List<Song> = emptyList(),
    val mostPlayedSongs: List<Song> = emptyList(),
    val searchQuery: String = "",
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val sortOption: SortOption = SortOption.DATE_ADDED
)

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as AuraApplication
    private val repository = app.musicRepository
    private val userStore = app.userLibraryStore
    private val audioFx = app.audioFxController
    private val outputMonitor = app.audioOutputMonitor
    private val spectrumAnalyzer = app.spectrumAnalyzer
    private val downloadManager = app.downloadManager

    private var mediaController: MediaController? = null
    private var controllerReady = false
    private var pendingRestored = false
    private var lastRecordedSongId: Long? = null
    private var sleepTimerJob: Job? = null
    private var paletteJob: Job? = null
    private var lyricsJob: Job? = null
    private var techInfoJob: Job? = null
    private var eqPersistJob: Job? = null
    @Volatile private var sleepTimerFadingOut = false
    @Volatile private var uiInForeground = true
    @Volatile private var highPrecisionProgressNeeded = false
    private var pendingTagWritePayload: Pair<Uri, EmbeddedTagUpdate>? = null

    private val _pendingWritePermissionIntent = MutableStateFlow<PendingIntent?>(null)
    val pendingWritePermissionIntent: StateFlow<PendingIntent?> = _pendingWritePermissionIntent.asStateFlow()

    private val _allSongs = MutableStateFlow<List<Song>>(emptyList())
    private val _isScanning = MutableStateFlow(false)
    private val _hasLoadedOnce = MutableStateFlow(false)
    private val _searchQuery = MutableStateFlow("")
    private val _activeFilter = MutableStateFlow(LibraryFilter.ALL)

    private val _playback = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playback.asStateFlow()

    val equalizerState: StateFlow<EqualizerUiState> = audioFx.state
    val outputDevice: StateFlow<AudioOutputDevice> = outputMonitor.outputDevice
    val spectrumBars: StateFlow<List<Float>> = spectrumAnalyzer.bars
    val rtaRunning: StateFlow<Boolean> = spectrumAnalyzer.isRunning
    val downloadsState: StateFlow<DownloadsUiState> = downloadManager.state

    private val _downloadUrlInput = MutableStateFlow("")
    val downloadUrlInput: StateFlow<String> = _downloadUrlInput.asStateFlow()

    private val _openDownloadsTabSignal = MutableStateFlow(0L)
    val openDownloadsTabSignal: StateFlow<Long> = _openDownloadsTabSignal.asStateFlow()

    private val _openDrivingModeSignal = MutableStateFlow(0L)
    val openDrivingModeSignal: StateFlow<Long> = _openDrivingModeSignal.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val userDataFlow: StateFlow<PersistedUserData> = userStore.userDataFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, PersistedUserData())

    val appSettings: StateFlow<AppSettings> = userDataFlow
        .map { it.appSettings }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    val downloadHistoryCount: StateFlow<Int> = userDataFlow
        .map { it.downloadHistory.size }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val deviceEqProfiles: StateFlow<Map<String, DeviceEqProfile>> = userDataFlow
        .map { it.deviceEqProfiles }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val syncedYouTubePlaylists: StateFlow<List<SyncedYouTubePlaylist>> = userDataFlow
        .map { it.syncedYouTubePlaylists }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val playCounts: StateFlow<Map<Long, Int>> = userDataFlow
        .map { it.playCounts }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val allDeviceFolders: StateFlow<List<MusicFolder>> = _allSongs
        .map { rawSongs ->
            rawSongs.groupBy { it.folderPath }
                .entries
                .map { (path, group) ->
                    MusicFolder(
                        name = group.first().folderName,
                        path = path,
                        songs = group.sortedBy { it.title.lowercase() }
                    )
                }
                .sortedBy { it.name.lowercase() }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val libraryState: StateFlow<LibraryUiState> = combine(
        _allSongs,
        userDataFlow,
        _searchQuery,
        _activeFilter,
        combine(_isScanning, _hasLoadedOnce) { s, h -> s to h }
    ) { rawSongs, userData, query, filter, (scanning, loaded) ->
        val excludedPaths = userData.appSettings.excludedFolderPaths
        val overrides = userData.songMetadataOverrides

        val songs = rawSongs
            .filterNot { it.folderPath in excludedPaths }
            .map { song ->
                val ov = overrides[song.id]
                if (ov == null) {
                    song
                } else {
                    song.copy(
                        title = ov.title?.takeIf { it.isNotBlank() } ?: song.title,
                        artist = ov.artist?.takeIf { it.isNotBlank() } ?: song.artist,
                        album = ov.album?.takeIf { it.isNotBlank() } ?: song.album,
                        year = ov.year ?: song.year,
                        customCoverPath = ov.customCoverPath ?: song.customCoverPath
                    )
                }
            }

        val sortOption = runCatching { SortOption.valueOf(userData.sortOptionName) }
            .getOrDefault(SortOption.DATE_ADDED)

        val songById = songs.associateBy { it.id }

        val recentSongs = userData.recentSongIds.mapNotNull { songById[it] }
        val mostPlayedSongs = userData.playCounts.entries
            .sortedByDescending { it.value }
            .mapNotNull { songById[it.key] }
            .take(50)

        val baseFiltered = when (filter) {
            LibraryFilter.ALL -> songs
            LibraryFilter.FAVORITES -> songs.filter { it.id in userData.favoriteSongIds }
            LibraryFilter.RECENT -> recentSongs.ifEmpty { songs.sortedByDescending { it.dateAddedSec }.take(40) }
        }

        val queryTrimmed = query.trim()
        val searched = if (queryTrimmed.isEmpty()) {
            baseFiltered
        } else {
            baseFiltered.filter { s ->
                s.title.contains(queryTrimmed, ignoreCase = true) ||
                    s.artist.contains(queryTrimmed, ignoreCase = true) ||
                    s.album.contains(queryTrimmed, ignoreCase = true) ||
                    s.folderName.contains(queryTrimmed, ignoreCase = true)
            }
        }

        val sorted = if (filter == LibraryFilter.RECENT && queryTrimmed.isEmpty()) {
            searched
        } else {
            when (sortOption) {
                SortOption.DATE_ADDED -> searched.sortedByDescending { it.dateAddedSec }
                SortOption.TITLE -> searched.sortedBy { it.title.lowercase() }
                SortOption.ARTIST -> searched.sortedWith(
                    compareBy<Song> { it.artist.lowercase() }.thenBy { it.album.lowercase() }.thenBy { it.trackNumber }
                )
                SortOption.DURATION -> searched.sortedByDescending { it.durationMs }
            }
        }

        val albums = songs
            .groupBy { it.albumId to it.album }
            .values
            .map { group ->
                val ordered = group.sortedWith(
                    compareBy<Song> { if (it.trackNumber > 0) it.trackNumber else Int.MAX_VALUE }
                        .thenBy { it.title.lowercase() }
                )
                val first = ordered.first()
                Album(
                    id = first.albumId,
                    title = first.album,
                    artist = first.artist,
                    year = ordered.maxOfOrNull { it.year } ?: 0,
                    songs = ordered
                )
            }
            .sortedBy { it.title.lowercase() }

        val artists = songs
            .groupBy { it.artist }
            .entries
            .map { (name, group) ->
                Artist(
                    name = name,
                    songs = group.sortedBy { it.title.lowercase() },
                    albumCount = group.map { it.albumId }.distinct().size
                )
            }
            .sortedBy { it.name.lowercase() }

        val folders = songs
            .groupBy { it.folderPath }
            .entries
            .map { (path, group) ->
                MusicFolder(
                    name = group.first().folderName,
                    path = path,
                    songs = group.sortedBy { it.title.lowercase() }
                )
            }
            .sortedBy { it.name.lowercase() }

        LibraryUiState(
            isScanning = scanning,
            hasLoadedOnce = loaded,
            allSongs = songs,
            filteredSongs = sorted,
            albums = albums,
            artists = artists,
            folders = folders,
            favoriteIds = userData.favoriteSongIds,
            playlists = userData.playlists,
            recentSongs = recentSongs,
            mostPlayedSongs = mostPlayedSongs,
            searchQuery = query,
            activeFilter = filter,
            sortOption = sortOption
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LibraryUiState())

    val listeningStatsSummary: StateFlow<ListeningStatsSummary> = combine(
        libraryState,
        userDataFlow
    ) { lib, userData ->
        buildListeningStatsSummary(
            allSongs = lib.allSongs,
            playCounts = userData.playCounts,
            totalListeningMs = userData.totalListeningMs,
            dailyListeningMs = userData.dailyListeningMs,
            artistListeningMs = userData.artistListeningMs
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ListeningStatsSummary())

    private val externalSongsMap = mutableMapOf<String, Song>()

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncFromController()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            clearAbLoop(silent = true)
            if (_playback.value.sleepTimer.active &&
                _playback.value.sleepTimer.endOfTrack &&
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
            ) {
                mediaController?.pause()
                cancelSleepTimer()
                showToast("Temporizador finalizado")
            }
            syncFromController()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncFromController()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            syncFromController()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            syncFromController()
        }

        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
            syncFromController()
        }

        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            syncFromController()
        }
    }

    init {
        restoreSavedEq()
        observeUserSettingsAndHistory()
        observeAudioOutputDeviceChanges()
        connectController()
        startProgressTicker()
        setupDownloadImportBridge()
    }

    private fun observeAudioOutputDeviceChanges() {
        viewModelScope.launch {
            var previousDevice: AudioOutputDevice? = null
            outputMonitor.outputDevice.collect { device ->
                val prev = previousDevice
                previousDevice = device
                val userData = userDataFlow.value

                if (userData.appSettings.autoSwitchDeviceEq) {
                    val linkedProfile = userData.deviceEqProfiles[device.deviceKey]
                    if (linkedProfile != null) {
                        audioFx.applyDeviceEqProfile(linkedProfile)
                        schedulePersistEq()
                        if (prev != null && prev.deviceKey != device.deviceKey) {
                            showToast("Perfil EQ aplicado: ${device.name}")
                        }
                    }
                }

                if (prev != null &&
                    !prev.isExternalHeadsetOrDevice &&
                    device.isExternalHeadsetOrDevice &&
                    userData.appSettings.resumeOnHeadsetConnect
                ) {
                    val controller = mediaController
                    if (controller != null && !controller.isPlaying && controller.mediaItemCount > 0) {
                        controller.volume = 1.0f
                        controller.play()
                        showToast("Reanudando en ${device.name}")
                    }
                }
            }
        }
    }

    private fun observeUserSettingsAndHistory() {
        viewModelScope.launch {
            var hydratedOnce = false
            userStore.userDataFlow.collect { data ->
                app.volumeNormalizerProcessor.enabled = data.appSettings.volumeNormalizationEnabled
                downloadManager.syncAppSettings(data.appSettings)
                if (!hydratedOnce && data.downloadHistory.isNotEmpty()) {
                    hydratedOnce = true
                    downloadManager.hydrateHistory(data.downloadHistory)
                }
                val currentId = _playback.value.currentSong?.id
                if (currentId != null) {
                    val savedOffset = data.lyricsOffsetsMs[currentId] ?: 0L
                    val savedBookmarks = data.songBookmarks[currentId].orEmpty()
                    if (_playback.value.lyricsOffsetMs != savedOffset ||
                        _playback.value.bookmarks != savedBookmarks
                    ) {
                        _playback.update {
                            it.copy(lyricsOffsetMs = savedOffset, bookmarks = savedBookmarks)
                        }
                    }
                }
            }
        }
    }

    private fun setupDownloadImportBridge() {
        downloadManager.onDownloadPersisted = { record ->
            viewModelScope.launch {
                userStore.addDownloadRecord(record)
            }
        }
        downloadManager.onSongImported = { songId, autoPlaylistId, title ->
            viewModelScope.launch {
                if (!autoPlaylistId.isNullOrBlank()) {
                    userStore.addSongToPlaylist(autoPlaylistId, songId)
                }
                val scanned = repository.scanDeviceMusic()
                _allSongs.value = scanned
                downloadManager.updateLibraryTitleKeys(scanned.map { it.title })
                _hasLoadedOnce.value = true
                syncFromController()
                showToast("Guardado en MP3: $title")
            }
        }
    }

    private fun restoreSavedEq() {
        viewModelScope.launch {
            val saved = userStore.userDataFlow.first()
            audioFx.restoreFromPersisted(saved.eqSettings)
        }
    }

    private fun schedulePersistEq() {
        eqPersistJob?.cancel()
        eqPersistJob = viewModelScope.launch {
            delay(280L)
            userStore.saveEqSettings(audioFx.state.value.toPersistedSettings())
        }
    }

    private fun connectController() {
        viewModelScope.launch {
            runCatching {
                val token = SessionToken(
                    app,
                    ComponentName(app, MusicPlaybackService::class.java)
                )
                val controller = MediaController.Builder(app, token).buildAsync().await()
                mediaController = controller
                controllerReady = true
                controller.addListener(playerListener)
                syncFromController()
                maybeRestoreLastSession()
            }
        }
    }

    fun setUiForeground(inForeground: Boolean) {
        val becameVisible = !uiInForeground && inForeground
        uiInForeground = inForeground
        if (!inForeground) {
            // Ensure FFT Visualizer never runs with screen off or app in background
            spectrumAnalyzer.stop()
        } else if (becameVisible) {
            syncFromController()
        }
    }

    fun setHighPrecisionProgressNeeded(needed: Boolean) {
        highPrecisionProgressNeeded = needed
        if (needed && uiInForeground) {
            syncFromController()
        }
    }

    private fun startProgressTicker() {
        viewModelScope.launch {
            var lastTickWallMs = System.currentTimeMillis()
            var accumulatedListeningMs = 0L
            val dayFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

            while (isActive) {
                // Suspend completely (0 CPU wakeups) whenever music is paused or queue is empty
                if (!_playback.value.isPlaying) {
                    if (accumulatedListeningMs >= 2_000L) {
                        val chunk = accumulatedListeningMs
                        accumulatedListeningMs = 0L
                        val dayKey = dayFmt.format(Date())
                        val artist = _playback.value.currentSong?.artist
                        viewModelScope.launch {
                            userStore.recordListeningProgress(chunk, dayKey, artist)
                        }
                    }
                    _playback.map { it.isPlaying }.first { it }
                    lastTickWallMs = System.currentTimeMillis()
                }

                val nowWallMs = System.currentTimeMillis()
                val elapsedWallMs = (nowWallMs - lastTickWallMs).coerceIn(0L, 6_500L)
                lastTickWallMs = nowWallMs

                val controller = mediaController
                val hasAbLoop = _playback.value.abLoopStartMs != null && _playback.value.abLoopEndMs != null
                val cfSec = audioFx.state.value.crossfadeSeconds
                val needsBackgroundAudioTick = hasAbLoop || cfSec > 0

                if (controller != null && controller.mediaItemCount > 0 && controller.isPlaying) {
                    // Track real listening duration for "Tu Resumen Musical"
                    if (_playback.value.currentSong != null) {
                        accumulatedListeningMs += elapsedWallMs
                        if (accumulatedListeningMs >= 15_000L) {
                            val chunk = accumulatedListeningMs
                            accumulatedListeningMs = 0L
                            val dayKey = dayFmt.format(Date(nowWallMs))
                            val artist = _playback.value.currentSong?.artist
                            viewModelScope.launch {
                                userStore.recordListeningProgress(chunk, dayKey, artist)
                            }
                        }
                    }

                    // Only query MediaController Binder IPC when UI is visible OR A-B loop / Crossfade is active
                    if (uiInForeground || needsBackgroundAudioTick) {
                        val pos = controller.currentPosition.coerceAtLeast(0L)
                        val dur = controller.duration.takeIf { it > 0L }
                            ?: _playback.value.currentSong?.durationMs
                            ?: 0L

                        val loopA = _playback.value.abLoopStartMs
                        val loopB = _playback.value.abLoopEndMs
                        if (loopA != null && loopB != null && pos >= loopB) {
                            controller.seekTo(loopA)
                        }

                        if (!sleepTimerFadingOut) {
                            if (cfSec > 0 && dur > 20_000L && loopA == null && controller.repeatMode != Player.REPEAT_MODE_ONE) {
                                val cfMs = cfSec * 1000L
                                val remaining = dur - pos
                                val targetVol = when {
                                    remaining in 1L..cfMs -> (remaining.toFloat() / cfMs.toFloat()).coerceIn(0.06f, 1f)
                                    pos in 0L..(cfMs / 2L) -> (0.2f + 0.8f * (pos.toFloat() / (cfMs / 2f))).coerceIn(0.2f, 1f)
                                    else -> 1.0f
                                }
                                if (kotlin.math.abs(controller.volume - targetVol) > 0.02f) {
                                    controller.volume = targetVol
                                }
                            } else if (controller.volume < 0.99f) {
                                controller.volume = 1.0f
                            }
                        }

                        if (uiInForeground) {
                            _playback.update { state ->
                                if (state.positionMs != pos || state.durationMs != dur) {
                                    state.copy(positionMs = pos, durationMs = dur)
                                } else {
                                    state
                                }
                            }
                        }
                    }
                }

                val nextDelayMs = when {
                    !uiInForeground && !needsBackgroundAudioTick -> 5_000L
                    !uiInForeground -> 350L
                    highPrecisionProgressNeeded -> 150L
                    else -> 380L
                }
                delay(nextDelayMs)
            }
        }
    }

    fun scanLibrary() {
        if (_isScanning.value) return
        viewModelScope.launch {
            _isScanning.value = true
            val scanned = repository.scanDeviceMusic()
            _allSongs.value = scanned
            downloadManager.updateLibraryTitleKeys(scanned.map { it.title })
            _isScanning.value = false
            _hasLoadedOnce.value = true
            syncFromController()
            maybeRestoreLastSession()
        }
    }

    private fun maybeRestoreLastSession() {
        if (pendingRestored) return
        val controller = mediaController ?: return
        if (!controllerReady || _allSongs.value.isEmpty()) return
        pendingRestored = true

        if (controller.mediaItemCount > 0) {
            syncFromController()
            return
        }

        viewModelScope.launch {
            val saved = userStore.userDataFlow.first()
            val byId = _allSongs.value.associateBy { it.id }
            val restoredQueue = saved.lastQueueSongIds.mapNotNull { byId[it] }
            if (restoredQueue.isEmpty()) return@launch

            val targetIndex = restoredQueue.indexOfFirst { it.id == saved.lastPlayingSongId }
                .takeIf { it >= 0 } ?: 0

            controller.shuffleModeEnabled = saved.shuffleEnabled
            controller.repeatMode = saved.repeatMode.coerceIn(Player.REPEAT_MODE_OFF, Player.REPEAT_MODE_ALL)
            controller.setMediaItems(
                restoredQueue.map { it.toMediaItem() },
                targetIndex,
                saved.lastPositionMs.coerceAtLeast(0L)
            )
            controller.prepare()
            syncFromController()
        }
    }

    fun playSongList(songs: List<Song>, startIndex: Int = 0, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val controller = mediaController ?: return
        val safeIndex = startIndex.coerceIn(0, songs.lastIndex)

        controller.volume = 1.0f
        controller.shuffleModeEnabled = shuffle
        val items = songs.map { it.toMediaItem() }
        val actualIndex = if (shuffle) songs.indices.random() else safeIndex
        controller.setMediaItems(items, actualIndex, 0L)
        controller.prepare()
        controller.play()
        syncFromController()
        persistCurrentSnapshot()
    }

    fun playExternalUri(uri: Uri) {
        viewModelScope.launch {
            val song = repository.resolveExternalUri(uri) ?: return@launch
            externalSongsMap[song.id.toString()] = song
            val controller = mediaController ?: return@launch
            controller.volume = 1.0f
            controller.setMediaItem(song.toMediaItem())
            controller.prepare()
            controller.play()
            syncFromController()
        }
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            val songs = libraryState.value.filteredSongs.ifEmpty { libraryState.value.allSongs }
            if (songs.isNotEmpty()) {
                playSongList(songs, 0)
            }
            return
        }
        if (controller.isPlaying) {
            controller.pause()
            persistCurrentSnapshot()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.play()
        }
    }

    fun skipToNext() {
        val controller = mediaController ?: return
        controller.volume = 1.0f
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
        } else if (controller.mediaItemCount > 0) {
            controller.seekTo(0, 0L)
        }
        if (!controller.isPlaying) controller.play()
    }

    fun skipToPrevious() {
        val controller = mediaController ?: return
        controller.volume = 1.0f
        if (controller.currentPosition > 3_500L) {
            controller.seekTo(0L)
        } else if (controller.hasPreviousMediaItem()) {
            controller.seekToPreviousMediaItem()
        } else {
            controller.seekTo(0L)
        }
    }

    fun seekByDelta(deltaMs: Long) {
        val controller = mediaController ?: return
        val dur = controller.duration.takeIf { it > 0L } ?: _playback.value.durationMs
        val target = (controller.currentPosition + deltaMs).coerceIn(0L, dur.coerceAtLeast(0L))
        seekTo(target)
    }

    fun seekTo(positionMs: Long) {
        val controller = mediaController ?: return
        val clamped = positionMs.coerceAtLeast(0L)
        controller.seekTo(clamped)
        _playback.update { it.copy(positionMs = clamped) }
    }

    fun toggleShuffle() {
        val controller = mediaController ?: return
        controller.shuffleModeEnabled = !controller.shuffleModeEnabled
        persistCurrentSnapshot()
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        persistCurrentSnapshot()
    }

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        val controller = mediaController ?: return
        val safeSpeed = speed.coerceIn(0.5f, 2.0f)
        val safePitch = pitch.coerceIn(0.75f, 1.25f)
        controller.playbackParameters = PlaybackParameters(safeSpeed, safePitch)
        _playback.update { it.copy(playbackSpeed = safeSpeed, playbackPitch = safePitch) }
    }

    // A-B Repeat Loop
    fun toggleAbLoop() {
        val state = _playback.value
        val pos = state.positionMs
        when {
            state.abLoopStartMs == null -> {
                _playback.update { it.copy(abLoopStartMs = pos, abLoopEndMs = null) }
                showToast("Punto A fijado (${formatDurationMs(pos)})")
            }
            state.abLoopEndMs == null -> {
                val start = state.abLoopStartMs
                if (pos > start + 1_000L) {
                    _playback.update { it.copy(abLoopEndMs = pos) }
                    showToast("Bucle A–B activo (${formatDurationMs(start)} → ${formatDurationMs(pos)})")
                } else {
                    showToast("Avanza al menos 1 s para fijar el punto B")
                }
            }
            else -> clearAbLoop(silent = false)
        }
    }

    fun clearAbLoop(silent: Boolean = false) {
        if (_playback.value.abLoopStartMs == null && _playback.value.abLoopEndMs == null) return
        _playback.update { it.copy(abLoopStartMs = null, abLoopEndMs = null) }
        if (!silent) showToast("Bucle A–B desactivado")
    }

    // Real-time FFT RTA
    fun startRta(): Boolean {
        val sessionId = audioFx.state.value.audioSessionId
        if (sessionId <= 0) {
            showToast("Reproduce una canción para activar el analizador RTA")
            return false
        }
        val ok = spectrumAnalyzer.start(sessionId)
        if (!ok) showToast("No se pudo iniciar el analizador RTA en esta sesión")
        return ok
    }

    fun stopRta() {
        spectrumAnalyzer.stop()
    }

    fun playNext(song: Song) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            playSongList(listOf(song), 0)
            return
        }
        val insertIndex = (controller.currentMediaItemIndex + 1).coerceAtMost(controller.mediaItemCount)
        controller.addMediaItem(insertIndex, song.toMediaItem())
        showToast("A continuación: ${song.title}")
        syncFromController()
        persistCurrentSnapshot()
    }

    fun addToQueue(song: Song) {
        val controller = mediaController ?: return
        if (controller.mediaItemCount == 0) {
            playSongList(listOf(song), 0)
            return
        }
        controller.addMediaItem(song.toMediaItem())
        showToast("Añadida a la cola: ${song.title}")
        syncFromController()
        persistCurrentSnapshot()
    }

    fun jumpToQueueIndex(index: Int) {
        val controller = mediaController ?: return
        if (index in 0 until controller.mediaItemCount) {
            controller.volume = 1.0f
            controller.seekTo(index, 0L)
            controller.play()
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val controller = mediaController ?: return
        val count = controller.mediaItemCount
        if (fromIndex in 0 until count && toIndex in 0 until count && fromIndex != toIndex) {
            controller.moveMediaItem(fromIndex, toIndex)
            syncFromController()
            persistCurrentSnapshot()
        }
    }

    fun removeFromQueue(index: Int) {
        val controller = mediaController ?: return
        if (index in 0 until controller.mediaItemCount) {
            controller.removeMediaItem(index)
            syncFromController()
            persistCurrentSnapshot()
        }
    }

    fun clearQueueExceptCurrent() {
        val controller = mediaController ?: return
        val currentIdx = controller.currentMediaItemIndex
        val count = controller.mediaItemCount
        if (count <= 1 || currentIdx !in 0 until count) return
        if (currentIdx + 1 < count) {
            controller.removeMediaItems(currentIdx + 1, count)
        }
        if (currentIdx > 0) {
            controller.removeMediaItems(0, currentIdx)
        }
        syncFromController()
        persistCurrentSnapshot()
    }

    // Library controls
    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setLibraryFilter(filter: LibraryFilter) {
        _activeFilter.value = filter
    }

    fun setSortOption(option: SortOption) {
        viewModelScope.launch { userStore.setSortOption(option) }
    }

    fun toggleFavorite(songId: Long) {
        viewModelScope.launch { userStore.toggleFavorite(songId) }
    }

    fun createPlaylist(name: String, initialSongId: Long? = null) {
        viewModelScope.launch {
            userStore.createPlaylist(name, initialSongId)
            showToast("Lista \"$name\" creada")
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch {
            userStore.renamePlaylist(playlistId, newName)
            showToast("Lista renombrada")
        }
    }

    fun deletePlaylist(playlistId: String) {
        viewModelScope.launch {
            userStore.deletePlaylist(playlistId)
            showToast("Lista eliminada")
        }
    }

    fun addSongToPlaylist(playlistId: String, song: Song) {
        viewModelScope.launch {
            userStore.addSongToPlaylist(playlistId, song.id)
            showToast("Añadida a la lista")
        }
    }

    fun removeSongFromPlaylist(playlistId: String, songId: Long) {
        viewModelScope.launch {
            userStore.removeSongFromPlaylist(playlistId, songId)
            showToast("Quitada de la lista")
        }
    }

    fun moveSongInPlaylist(playlistId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch {
            userStore.moveSongInPlaylist(playlistId, fromIndex, toIndex)
        }
    }

    fun addBatchSongsToPlaylist(playlistId: String, songIds: List<Long>) {
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            userStore.addSongsToPlaylist(playlistId, songIds)
            showToast(
                if (songIds.size == 1) "1 canción añadida a la lista"
                else "${songIds.size} canciones añadidas a la lista"
            )
        }
    }

    fun sortPlaylist(playlistId: String, mode: PlaylistSortMode) {
        val pl = userDataFlow.value.playlists.firstOrNull { it.id == playlistId } ?: return
        val songById = libraryState.value.allSongs.associateBy { it.id }
        val resolved = pl.songIds.mapNotNull { songById[it] }
        if (resolved.size < 2) return
        val sortedIds = when (mode) {
            PlaylistSortMode.TITLE -> resolved.sortedBy { it.title.lowercase() }.map { it.id }
            PlaylistSortMode.ARTIST -> resolved.sortedWith(
                compareBy<Song> { it.artist.lowercase() }.thenBy { it.title.lowercase() }
            ).map { it.id }
            PlaylistSortMode.RECENT -> resolved.sortedByDescending { it.dateAddedSec }.map { it.id }
            PlaylistSortMode.REVERSE -> pl.songIds.reversed()
        }
        viewModelScope.launch {
            userStore.replacePlaylistSongs(playlistId, sortedIds)
            showToast("Lista ordenada (${mode.label})")
        }
    }

    fun duplicatePlaylist(playlistId: String) {
        viewModelScope.launch {
            val id = userStore.duplicatePlaylist(playlistId)
            if (id != null) showToast("Lista duplicada")
        }
    }

    fun mergePlaylists(targetId: String, sourceId: String) {
        viewModelScope.launch {
            userStore.mergePlaylists(targetId, sourceId)
            showToast("Listas combinadas sin duplicados")
        }
    }

    fun saveCurrentQueueAsPlaylist(name: String) {
        val songIds = _playback.value.queue.map { it.id }.filter { it > 0L }
        if (songIds.isEmpty()) return
        viewModelScope.launch {
            userStore.createPlaylistWithSongs(name, songIds)
            showToast("Cola guardada como \"$name\"")
        }
    }

    fun savePlaylistCustomCover(playlistId: String, imageUri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                cropAndSaveSquareCover(imageUri, "playlist_$playlistId.jpg")
            }
            if (savedPath != null) {
                userStore.setPlaylistCustomCover(playlistId, savedPath)
                showToast("Portada de lista actualizada")
            } else {
                showToast("No se pudo cargar la imagen")
            }
        }
    }

    // Per-Device Auto-EQ Profiles
    fun saveDeviceEqProfileForCurrentOutput() {
        val device = outputDevice.value
        val profile = audioFx.state.value.toDeviceEqProfile(
            deviceKey = device.deviceKey,
            deviceName = device.name
        )
        viewModelScope.launch {
            userStore.saveDeviceEqProfile(profile)
            showToast("Perfil EQ vinculado a ${device.name}")
        }
    }

    fun removeDeviceEqProfileForCurrentOutput() {
        val device = outputDevice.value
        viewModelScope.launch {
            userStore.removeDeviceEqProfile(device.deviceKey)
            showToast("Perfil EQ desvinculado de ${device.name}")
        }
    }

    // Studio Pro Equalizer controls
    fun setEqualizerEnabled(enabled: Boolean) {
        audioFx.setEnabled(enabled)
        schedulePersistEq()
    }

    fun switchEqAbSlot(slot: Char) {
        audioFx.switchAbSlot(slot)
        schedulePersistEq()
    }

    fun copyEqAbSlot() {
        audioFx.copyActiveSlotToOther()
        val other = if (audioFx.state.value.activeSlot == 'A') 'B' else 'A'
        showToast("Curva copiada al banco $other")
    }

    fun setBandGainDb(bandIndex: Int, gainDb: Float) {
        audioFx.setBandGainDb(bandIndex, gainDb)
        schedulePersistEq()
    }

    fun setPreampDb(preampDb: Float) {
        audioFx.setPreampDb(preampDb)
        schedulePersistEq()
    }

    fun setLimiterEnabled(enabled: Boolean) {
        audioFx.setLimiterEnabled(enabled)
        schedulePersistEq()
    }

    fun setCompressorMode(mode: CompressorMode) {
        audioFx.setCompressorMode(mode)
        schedulePersistEq()
    }

    fun setBassShelfDb(bassDb: Float) {
        audioFx.setBassShelfDb(bassDb)
        schedulePersistEq()
    }

    fun setTrebleShelfDb(trebleDb: Float) {
        audioFx.setTrebleShelfDb(trebleDb)
        schedulePersistEq()
    }

    fun setStereoWidth(width: Float) {
        audioFx.setStereoWidth(width)
        schedulePersistEq()
    }

    fun setBalanceLr(balance: Float) {
        audioFx.setBalanceLr(balance)
        schedulePersistEq()
    }

    fun setMonoEnabled(mono: Boolean) {
        audioFx.setMonoEnabled(mono)
        schedulePersistEq()
        showToast(if (mono) "Audio Mono activado" else "Audio Estéreo restaurado")
    }

    fun setCrossfadeSeconds(seconds: Int) {
        audioFx.setCrossfadeSeconds(seconds)
        schedulePersistEq()
    }

    fun setSkipSilence(skip: Boolean) {
        audioFx.setSkipSilence(skip)
        schedulePersistEq()
        showToast(if (skip) "Saltar silencios activado" else "Saltar silencios desactivado")
    }

    fun applyStudioPreset(preset: StudioEqPreset) {
        audioFx.applyStudioPreset(preset)
        schedulePersistEq()
    }

    fun applyCustomPreset(preset: CustomEqPreset) {
        audioFx.applyCustomPreset(preset)
        schedulePersistEq()
    }

    fun saveCustomPreset(name: String) {
        val preset = audioFx.createCustomPresetFromCurrent(name)
        viewModelScope.launch {
            userStore.saveCustomEqPreset(preset)
            userStore.saveEqSettings(audioFx.state.value.toPersistedSettings())
            showToast("Preset \"${preset.name}\" guardado")
        }
    }

    fun deleteCustomPreset(presetId: String) {
        audioFx.removeCustomPreset(presetId)
        viewModelScope.launch {
            userStore.deleteCustomEqPreset(presetId)
            showToast("Preset eliminado")
        }
    }

    fun resetEqFlat() {
        audioFx.resetFlat()
        schedulePersistEq()
        showToast("Ecualizador reiniciado a plano")
    }

    // Sleep timer
    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerFadingOut = false
        mediaController?.volume = 1.0f
        val totalMs = minutes * 60_000L
        val endTime = System.currentTimeMillis() + totalMs
        _playback.update {
            it.copy(sleepTimer = SleepTimerState(active = true, endOfTrack = false, remainingMs = totalMs))
        }
        showToast("Temporizador: $minutes min")
        sleepTimerJob = viewModelScope.launch {
            while (isActive) {
                val left = (endTime - System.currentTimeMillis()).coerceAtLeast(0L)
                _playback.update {
                    it.copy(sleepTimer = SleepTimerState(active = left > 0L, endOfTrack = false, remainingMs = left))
                }
                if (appSettings.value.smoothSleepFadeOut && left in 1L..8_000L) {
                    sleepTimerFadingOut = true
                    mediaController?.volume = (left.toFloat() / 8_000f).coerceIn(0.05f, 1.0f)
                }
                if (left <= 0L) {
                    sleepTimerFadingOut = false
                    mediaController?.pause()
                    mediaController?.volume = 1.0f
                    showToast("Reproducción pausada por temporizador")
                    break
                }
                delay(250L)
            }
        }
    }

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        sleepTimerFadingOut = false
        mediaController?.volume = 1.0f
        _playback.update {
            it.copy(sleepTimer = SleepTimerState(active = true, endOfTrack = true, remainingMs = 0L))
        }
        showToast("Se pausará al terminar esta canción")
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerFadingOut = false
        mediaController?.volume = 1.0f
        _playback.update { it.copy(sleepTimer = SleepTimerState()) }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    // YouTube MP3 Downloads
    fun setDownloadUrlInput(input: String) {
        _downloadUrlInput.value = input
    }

    fun handleSharedYouTubeText(rawText: String) {
        val extracted = YouTubeUrlParser.extractFirstUrl(rawText) ?: rawText.trim()
        _downloadUrlInput.value = extracted
        _openDownloadsTabSignal.value = System.currentTimeMillis()
        if (YouTubeUrlParser.parseYouTubeLink(extracted) != null) {
            downloadManager.analyzeOrSearch(extracted)
        } else {
            showToast("Pega un enlace de YouTube o YouTube Music")
        }
    }

    fun analyzeYouTubeUrl(rawUrl: String, forcePlaylist: Boolean? = null) {
        downloadManager.analyzeOrSearch(rawUrl, forcePlaylist)
    }

    fun setDownloadSearchMode(mode: DownloadSearchMode) {
        downloadManager.setSearchMode(mode)
        val query = _downloadUrlInput.value.trim()
        if (query.isNotEmpty() && YouTubeUrlParser.parseYouTubeLink(query) == null) {
            downloadManager.analyzeOrSearch(query)
        }
    }

    fun openCatalogAlbumForDownload(album: CatalogAlbumItem) {
        downloadManager.openCatalogAlbum(album)
    }

    fun openCatalogArtistForDownload(artist: CatalogArtistItem) {
        downloadManager.openCatalogArtist(artist)
    }

    fun closeCatalogArtistProfile() {
        downloadManager.closeArtistProfile()
    }

    fun downloadBatchCatalogTracks(tracks: List<YouTubeTrackCandidate>, groupLabel: String?) {
        val selected = tracks.map { it.copy(selected = true) }
        val count = downloadManager.enqueueCandidates(
            tracks = selected,
            quality = downloadManager.state.value.selectedQuality,
            playlistName = groupLabel,
            autoPlaylistId = null,
            clearPreviewAfter = false
        )
        if (count > 0) {
            showToast("Descargando $count canciones de estudio en MP3...")
        }
    }

    fun searchInYouTubeDownloads(query: String) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        _downloadUrlInput.value = clean
        _openDownloadsTabSignal.value = System.currentTimeMillis()
        downloadManager.analyzeOrSearch(clean)
    }

    fun saveCurrentPreviewForSync() {
        val preview = downloadManager.state.value.preview ?: return
        if (!preview.isPlaylist) return
        val title = preview.playlistTitle?.takeIf { it.isNotBlank() } ?: "Playlist sincronizada"
        viewModelScope.launch {
            val existingAuraPl = userDataFlow.value.playlists.firstOrNull {
                it.name.equals(title, ignoreCase = true)
            }
            val linkedId = existingAuraPl?.id ?: userStore.createPlaylist(title)
            val saved = SyncedYouTubePlaylist(
                id = UUID.randomUUID().toString(),
                title = title,
                sourceUrl = preview.sourceUrl,
                linkedAuraPlaylistId = linkedId,
                lastSyncedAtMs = System.currentTimeMillis(),
                lastKnownTrackCount = preview.tracks.size
            )
            userStore.upsertSyncedYouTubePlaylist(saved)
            showToast("Playlist guardada para sincronizar nuevas canciones")
        }
    }

    fun syncSavedYouTubePlaylist(savedPlaylist: SyncedYouTubePlaylist) {
        downloadManager.syncSavedPlaylist(savedPlaylist) { queued, totalCount, resolvedTitle, err ->
            viewModelScope.launch {
                if (err != null) {
                    showToast(err)
                } else {
                    userStore.upsertSyncedYouTubePlaylist(
                        savedPlaylist.copy(
                            title = resolvedTitle,
                            lastSyncedAtMs = System.currentTimeMillis(),
                            lastKnownTrackCount = if (totalCount > 0) totalCount else savedPlaylist.lastKnownTrackCount
                        )
                    )
                    if (queued > 0) {
                        showToast("Descargando $queued canciones nuevas de \"$resolvedTitle\"")
                    } else {
                        showToast("\"$resolvedTitle\" ya está al día (sin canciones nuevas)")
                    }
                }
            }
        }
    }

    fun removeSyncedYouTubePlaylist(id: String) {
        viewModelScope.launch {
            userStore.removeSyncedYouTubePlaylist(id)
            showToast("Playlist quitada de sincronización")
        }
    }

    fun downloadSearchTrack(track: YouTubeTrackCandidate) {
        val count = downloadManager.enqueueSingleSearchTrack(track)
        if (count > 0) {
            showToast("Descargando: ${track.title}")
        }
    }

    fun onYouTubeSessionSaved() {
        val active = downloadManager.refreshYouTubeSessionStatus()
        showToast(if (active) "Cuenta de YouTube conectada" else "No se detectó sesión activa")
    }

    fun disconnectYouTubeSession() {
        downloadManager.disconnectYouTubeSession()
        showToast("Sesión de YouTube desconectada")
    }

    fun setDownloadQuality(quality: Mp3Quality) {
        downloadManager.setQuality(quality)
    }

    fun setCreatePlaylistForBatch(enabled: Boolean) {
        downloadManager.setCreatePlaylistForBatch(enabled)
    }

    fun toggleDownloadCandidate(trackId: String) {
        downloadManager.toggleCandidateSelection(trackId)
    }

    fun setAllDownloadCandidatesSelected(selected: Boolean) {
        downloadManager.setAllCandidatesSelected(selected)
    }

    fun clearDownloadPreview() {
        downloadManager.clearPreviewAndSearch()
    }

    fun startDownloadFromPreview() {
        val st = downloadManager.state.value
        val preview = st.preview ?: return
        val selectedTracks = preview.tracks.filter { it.selected }
        if (selectedTracks.isEmpty()) {
            showToast("Selecciona al menos una canción")
            return
        }

        viewModelScope.launch {
            val playlistTitle = preview.playlistTitle?.takeIf { preview.isPlaylist && it.isNotBlank() }
            val autoPlaylistId = if (playlistTitle != null && st.createPlaylistForBatch) {
                userStore.createPlaylist(playlistTitle)
            } else {
                null
            }
            val count = downloadManager.enqueueCandidates(
                tracks = selectedTracks,
                quality = st.selectedQuality,
                playlistName = playlistTitle,
                autoPlaylistId = autoPlaylistId
            )
            if (count > 0) {
                _downloadUrlInput.value = ""
                showToast(
                    if (count == 1) "Descargando canción en MP3..."
                    else "Descargando $count canciones en MP3..."
                )
            }
        }
    }

    fun cancelDownloadTask(taskId: String) {
        downloadManager.cancelTask(taskId)
    }

    fun cancelAllDownloads() {
        downloadManager.cancelAllActive()
        showToast("Descargas canceladas")
    }

    fun retryDownloadTask(taskId: String) {
        downloadManager.retryTask(taskId)
    }

    fun clearFinishedDownloads() {
        downloadManager.clearFinishedTasks()
    }

    fun updateDownloadEngine() {
        downloadManager.updateEngine { message ->
            showToast(message)
        }
    }

    fun warmUpDownloadEngine() {
        downloadManager.warmUpAsync()
    }

    // Settings & Backup
    fun setVolumeNormalization(enabled: Boolean) {
        app.volumeNormalizerProcessor.enabled = enabled
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(volumeNormalizationEnabled = enabled) }
            showToast(if (enabled) "Normalización de volumen activada" else "Normalización desactivada")
        }
    }

    fun setKeepScreenOnWhilePlaying(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(keepScreenOnWhilePlaying = enabled) }
            showToast(
                if (enabled) "Pantalla encendida al reproducir activada"
                else "Pantalla encendida al reproducir desactivada"
            )
        }
    }

    fun setAutoSwitchDeviceEq(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(autoSwitchDeviceEq = enabled) }
            showToast(
                if (enabled) "EQ automático por dispositivo activado"
                else "EQ automático por dispositivo desactivado"
            )
        }
    }

    fun setResumeOnHeadsetConnect(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(resumeOnHeadsetConnect = enabled) }
        }
    }

    fun setSmoothSleepFadeOut(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(smoothSleepFadeOut = enabled) }
        }
    }

    fun setSwipeRowGestures(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(swipeRowGesturesEnabled = enabled) }
        }
    }

    fun setLyricsFontScale(scale: Float) {
        val clamped = scale.coerceIn(0.9f, 1.6f)
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(lyricsFontScale = clamped) }
        }
    }

    fun cycleLyricsFontScale() {
        val cur = appSettings.value.lyricsFontScale
        val next = when {
            cur < 1.12f -> 1.22f
            cur < 1.35f -> 1.45f
            else -> 1.0f
        }
        setLyricsFontScale(next)
    }

    fun setHighContrastText(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(highContrastText = enabled) }
        }
    }

    fun setNightUltraDim(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(nightUltraDimEnabled = enabled) }
        }
    }

    fun setNightUltraDimLevel(level: Float) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(nightUltraDimLevel = level.coerceIn(0.20f, 0.72f)) }
        }
    }

    fun setReduceVisualEffects(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(reduceVisualEffects = enabled) }
        }
    }

    fun setHapticsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(hapticsEnabled = enabled) }
        }
    }

    fun toggleVocalClarityBoost(enabled: Boolean) {
        if (enabled) {
            audioFx.applyStudioPreset(StudioEqPreset.VOCAL)
            showToast("Claridad de voz activada")
        } else {
            audioFx.applyStudioPreset(StudioEqPreset.FLAT)
            showToast("Claridad de voz desactivada")
        }
        schedulePersistEq()
    }

    fun setDefaultMp3Quality(quality: Mp3Quality) {
        downloadManager.setQuality(quality)
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(defaultMp3QualityName = quality.name) }
        }
    }

    fun setAutoDownloadLyrics(enabled: Boolean) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(autoDownloadLyrics = enabled) }
        }
    }

    fun setPreferredLyricsLanguage(lang: String) {
        viewModelScope.launch {
            userStore.updateAppSettings { it.copy(preferredLyricsLanguage = lang) }
        }
    }

    fun toggleExcludedFolder(folderPath: String) {
        viewModelScope.launch {
            userStore.updateAppSettings { current ->
                val next = if (folderPath in current.excludedFolderPaths) {
                    current.excludedFolderPaths - folderPath
                } else {
                    current.excludedFolderPaths + folderPath
                }
                current.copy(excludedFolderPaths = next)
            }
        }
    }

    fun clearDownloadHistory() {
        downloadManager.clearFinishedTasks()
        viewModelScope.launch {
            userStore.clearDownloadHistory()
            showToast("Historial de descargas limpiado")
        }
    }

    fun exportBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = userStore.exportBackupJson()
                    app.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } != null
                }.getOrDefault(false)
            }
            showToast(if (ok) "Respaldo exportado correctamente" else "No se pudo exportar el respaldo")
        }
    }

    fun importBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = app.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: return@runCatching false
                    userStore.importBackupJson(raw)
                }.getOrDefault(false)
            }
            if (ok) {
                val restored = userStore.userDataFlow.first()
                audioFx.restoreFromPersisted(restored.eqSettings)
                downloadManager.hydrateHistory(restored.downloadHistory)
                showToast("Respaldo restaurado correctamente")
            } else {
                showToast("Archivo de respaldo inválido")
            }
        }
    }

    // Lyrics Offset & On-Demand Search
    fun adjustCurrentLyricsOffset(deltaMs: Long) {
        val song = _playback.value.currentSong ?: return
        val next = (_playback.value.lyricsOffsetMs + deltaMs).coerceIn(-10_000L, 10_000L)
        _playback.update { it.copy(lyricsOffsetMs = next) }
        viewModelScope.launch {
            userStore.setLyricsOffsetMs(song.id, next)
        }
    }

    fun resetCurrentLyricsOffset() {
        val song = _playback.value.currentSong ?: return
        _playback.update { it.copy(lyricsOffsetMs = 0L) }
        viewModelScope.launch {
            userStore.setLyricsOffsetMs(song.id, 0L)
        }
    }

    // Bookmarks (Song Moments)
    fun addBookmarkForCurrentSong(positionMs: Long, label: String) {
        val song = _playback.value.currentSong ?: return
        if (song.id <= 0L) return
        viewModelScope.launch {
            userStore.addSongBookmark(song.id, positionMs, label)
            showToast("Momento guardado en ${formatDurationMs(positionMs)}")
        }
    }

    fun removeBookmarkForCurrentSong(bookmarkId: String) {
        val song = _playback.value.currentSong ?: return
        if (song.id <= 0L) return
        viewModelScope.launch {
            userStore.removeSongBookmark(song.id, bookmarkId)
        }
    }

    // Tag Editor & Delete Song (writes both app state + real ID3v2.3 MP3 tags)
    fun saveSongTagEdits(song: Song, title: String, artist: String, album: String, year: Int?) {
        viewModelScope.launch {
            val existingOverride = userDataFlow.value.songMetadataOverrides[song.id]
            userStore.setSongMetadataOverride(
                song.id,
                SongMetadataOverride(
                    title = title,
                    artist = artist,
                    album = album,
                    year = year,
                    customCoverPath = existingOverride?.customCoverPath
                )
            )
            val embeddedUpdate = EmbeddedTagUpdate(
                title = title,
                artist = artist,
                album = album,
                year = year
            )
            val wroteToFile = withContext(Dispatchers.IO) {
                runCatching {
                    if (song.contentUri.isNotBlank()) {
                        val values = ContentValues().apply {
                            put(MediaStore.Audio.Media.TITLE, title)
                            put(MediaStore.Audio.Media.ARTIST, artist)
                            put(MediaStore.Audio.Media.ALBUM, album)
                            if (year != null && year > 0) put(MediaStore.Audio.Media.YEAR, year)
                        }
                        app.contentResolver.update(Uri.parse(song.contentUri), values, null, null)
                    }
                }
                if (song.isMp3 && song.contentUri.isNotBlank()) {
                    tryWriteEmbeddedMp3Tags(Uri.parse(song.contentUri), embeddedUpdate)
                } else {
                    false
                }
            }
            delay(80L)
            syncFromController()
            showToast(if (wroteToFile) "Etiquetas ID3 del archivo actualizadas" else "Información actualizada")
        }
    }

    fun saveSongCustomCover(song: Song, imageUri: Uri) {
        viewModelScope.launch {
            val savedPath = withContext(Dispatchers.IO) {
                cropAndSaveSquareCover(imageUri, "song_${song.id}.jpg")
            }

            if (savedPath != null) {
                val existing = userDataFlow.value.songMetadataOverrides[song.id]
                userStore.setSongMetadataOverride(
                    song.id,
                    (existing ?: SongMetadataOverride()).copy(customCoverPath = savedPath)
                )
                if (song.isMp3 && song.contentUri.isNotBlank()) {
                    withContext(Dispatchers.IO) {
                        val jpegBytes = runCatching { File(savedPath).readBytes() }.getOrNull()
                        if (jpegBytes != null && jpegBytes.isNotEmpty()) {
                            tryWriteEmbeddedMp3Tags(
                                Uri.parse(song.contentUri),
                                EmbeddedTagUpdate(coverJpegBytes = jpegBytes)
                            )
                        }
                    }
                }
                delay(80L)
                syncFromController()
                showToast("Portada actualizada")
            } else {
                showToast("No se pudo cargar la imagen")
            }
        }
    }

    private fun cropAndSaveSquareCover(imageUri: Uri, destFileName: String): String? {
        return runCatching {
            val coversDir = File(app.filesDir, "covers").apply { mkdirs() }
            val destFile = File(coversDir, destFileName)
            val decoded = app.contentResolver.openInputStream(imageUri)?.use { input ->
                BitmapFactory.decodeStream(input)
            } ?: return@runCatching null

            val side = minOf(decoded.width, decoded.height)
            val x = (decoded.width - side) / 2
            val y = (decoded.height - side) / 2
            val square = Bitmap.createBitmap(decoded, x, y, side, side)
            val finalBmp = if (side > 720) {
                Bitmap.createScaledBitmap(square, 720, 720, true)
            } else {
                square
            }
            FileOutputStream(destFile).use { out ->
                finalBmp.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            if (finalBmp !== square) finalBmp.recycle()
            if (square !== decoded) square.recycle()
            decoded.recycle()
            destFile.absolutePath
        }.getOrNull()
    }

    private fun tryWriteEmbeddedMp3Tags(uri: Uri, update: EmbeddedTagUpdate): Boolean {
        return try {
            AudioFileTagTools.writeMp3TagsToUri(app, uri, update)
        } catch (_: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val pi = MediaStore.createWriteRequest(app.contentResolver, listOf(uri))
                    pendingTagWritePayload = uri to update
                    _pendingWritePermissionIntent.value = pi
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    fun onWritePermissionResult(granted: Boolean) {
        val pending = pendingTagWritePayload
        pendingTagWritePayload = null
        _pendingWritePermissionIntent.value = null
        if (!granted || pending == null) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    AudioFileTagTools.writeMp3TagsToUri(app, pending.first, pending.second)
                }.getOrDefault(false)
            }
            if (ok) {
                showToast("Etiquetas ID3 guardadas en el archivo MP3")
            }
        }
    }

    fun resetSongTagOverrides(song: Song) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                runCatching { File(app.filesDir, "covers/song_${song.id}.jpg").delete() }
            }
            userStore.setSongMetadataOverride(song.id, null)
            delay(80L)
            syncFromController()
            showToast("Información original restaurada")
        }
    }

    fun onSongDeletedFromDevice(songId: Long) {
        viewModelScope.launch {
            val controller = mediaController
            if (controller != null) {
                val idx = (0 until controller.mediaItemCount).firstOrNull {
                    controller.getMediaItemAt(it).mediaId == songId.toString()
                }
                if (idx != null) {
                    controller.removeMediaItem(idx)
                }
            }
            withContext(Dispatchers.IO) {
                val lyricsDir = File(app.filesDir, "lyrics")
                listOf("song_$songId.lrc", "song_$songId.es.lrc", "song_$songId.en.lrc").forEach { name ->
                    runCatching { File(lyricsDir, name).delete() }
                }
                runCatching { File(app.filesDir, "covers/song_$songId.jpg").delete() }
            }
            userStore.removeSongReferences(songId)
            val scanned = repository.scanDeviceMusic()
            _allSongs.value = scanned
            downloadManager.updateLibraryTitleKeys(scanned.map { it.title })
            syncFromController()
            showToast("Canción eliminada")
        }
    }

    fun selectLyricsLanguage(languageCode: String) {
        _playback.update { state ->
            val current = state.lyrics ?: return@update state
            val target = current.languageTracks[languageCode] ?: return@update state
            state.copy(
                lyrics = target.copy(
                    languageTracks = current.languageTracks,
                    activeLanguage = languageCode
                )
            )
        }
    }

    fun fetchLyricsForCurrentSong() {
        val song = _playback.value.currentSong ?: return
        if (_playback.value.isFetchingLyrics) return
        viewModelScope.launch {
            _playback.update { it.copy(isFetchingLyrics = true) }
            val bundle = runCatching {
                LyricsFetcher.fetchLyricsBundle(
                    rawTitle = song.title,
                    rawArtist = song.artist,
                    durationSec = song.durationMs / 1000L
                )
            }.getOrNull()

            if (bundle != null && bundle.hasAny) {
                LyricsFetcher.saveLyricsForSong(
                    context = app,
                    songId = song.id,
                    baseFileName = song.title,
                    bundle = bundle
                )
                val reloaded = repository.loadLyricsForSong(song)
                _playback.update { it.copy(lyrics = reloaded, isFetchingLyrics = false) }
                showToast("Letra .lrc descargada")
            } else {
                _playback.update { it.copy(isFetchingLyrics = false) }
                showToast("No se encontró letra .lrc para esta canción")
            }
        }
    }

    fun playDownloadedSong(songId: Long) {
        viewModelScope.launch {
            var currentSongs = _allSongs.value
            var idx = currentSongs.indexOfFirst { it.id == songId }
            if (idx < 0) {
                currentSongs = repository.scanDeviceMusic()
                _allSongs.value = currentSongs
                _hasLoadedOnce.value = true
                idx = currentSongs.indexOfFirst { it.id == songId }
            }
            if (idx >= 0) {
                playSongList(currentSongs, idx, shuffle = false)
            } else {
                showToast("Escaneando biblioteca, intenta de nuevo en un segundo")
            }
        }
    }

    private fun showToast(message: String) {
        _toastMessage.value = message
    }

    private fun syncFromController() {
        val controller = mediaController ?: return
        val effectiveSongs = libraryState.value.allSongs.ifEmpty { _allSongs.value }
        val byId = effectiveSongs.associateBy { it.id.toString() }

        val queueSongs = (0 until controller.mediaItemCount).mapNotNull { idx ->
            val item = controller.getMediaItemAt(idx)
            resolveSongFromMediaItem(item, byId)
        }

        val currentIdx = controller.currentMediaItemIndex
        val currentSong = controller.currentMediaItem?.let { resolveSongFromMediaItem(it, byId) }
        val prevSongId = _playback.value.currentSong?.id

        val duration = controller.duration.takeIf { it > 0L } ?: currentSong?.durationMs ?: 0L
        val position = controller.currentPosition.coerceAtLeast(0L)

        _playback.update { state ->
            state.copy(
                currentSong = currentSong,
                queue = queueSongs,
                currentIndex = currentIdx,
                isPlaying = controller.isPlaying,
                positionMs = position,
                durationMs = duration,
                shuffleEnabled = controller.shuffleModeEnabled,
                repeatMode = controller.repeatMode,
                playbackSpeed = controller.playbackParameters.speed,
                playbackPitch = controller.playbackParameters.pitch
            )
        }

        if (currentSong != null && currentSong.id != prevSongId) {
            val savedOffset = userDataFlow.value.lyricsOffsetsMs[currentSong.id] ?: 0L
            val savedBookmarks = userDataFlow.value.songBookmarks[currentSong.id].orEmpty()
            _playback.update { it.copy(lyricsOffsetMs = savedOffset, bookmarks = savedBookmarks) }
            updatePaletteForSong(currentSong)
            loadLyricsForSong(currentSong)
            loadTechInfoForSong(currentSong)
            persistCurrentSnapshot()
        }

        if (currentSong != null && controller.isPlaying && currentSong.id > 0L && currentSong.id != lastRecordedSongId) {
            lastRecordedSongId = currentSong.id
            viewModelScope.launch { userStore.recordSongPlayed(currentSong.id) }
        }
    }

    private fun updatePaletteForSong(song: Song) {
        paletteJob?.cancel()
        paletteJob = viewModelScope.launch {
            val bitmap = loadArtworkBitmap(app, song.artworkRequest, maxDimension = 256)
            val palette = extractAuraPalette(bitmap, fallbackSeed = song.id)
            _playback.update { it.copy(palette = palette) }
        }
    }

    private fun loadLyricsForSong(song: Song) {
        lyricsJob?.cancel()
        _playback.update { it.copy(lyrics = null) }
        lyricsJob = viewModelScope.launch {
            val lyrics = repository.loadLyricsForSong(song)
            _playback.update { it.copy(lyrics = lyrics) }
        }
    }

    private fun loadTechInfoForSong(song: Song) {
        techInfoJob?.cancel()
        _playback.update { it.copy(techInfo = AudioTechInfo(formatLabel = song.shortFormatLabel)) }
        techInfoJob = viewModelScope.launch {
            val info = repository.extractAudioTechInfo(song)
            _playback.update { it.copy(techInfo = info) }
        }
    }

    private fun persistCurrentSnapshot() {
        val state = _playback.value
        val validQueueIds = state.queue.map { it.id }.filter { it > 0L }
        val currentId = state.currentSong?.id?.takeIf { it > 0L }
        if (validQueueIds.isEmpty()) return

        viewModelScope.launch {
            userStore.savePlaybackSnapshot(
                queueSongIds = validQueueIds,
                currentSongId = currentId,
                positionMs = state.positionMs,
                shuffleEnabled = state.shuffleEnabled,
                repeatMode = state.repeatMode
            )
        }
    }

    private fun resolveSongFromMediaItem(item: MediaItem, byId: Map<String, Song>): Song? {
        byId[item.mediaId]?.let { return it }
        externalSongsMap[item.mediaId]?.let { return it }
        val uriStr = item.localConfiguration?.uri?.toString().orEmpty()
        if (uriStr.isEmpty()) return null
        return Song(
            id = item.mediaId.toLongOrNull() ?: uriStr.hashCode().toLong(),
            title = item.mediaMetadata.title?.toString().orEmpty().ifEmpty { "Pista" },
            artist = item.mediaMetadata.artist?.toString().orEmpty().ifEmpty { "Artista desconocido" },
            album = item.mediaMetadata.albumTitle?.toString().orEmpty().ifEmpty { "Álbum desconocido" },
            albumId = -1L,
            artistId = -1L,
            durationMs = 0L,
            contentUri = uriStr,
            albumArtUri = item.mediaMetadata.artworkUri?.toString().orEmpty(),
            folderName = "Música",
            folderPath = "",
            filePath = "",
            mimeType = "",
            sizeBytes = 0L,
            dateAddedSec = 0L,
            year = 0,
            trackNumber = 0
        )
    }

    private fun Song.toMediaItem(): MediaItem {
        val metadataBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setIsPlayable(true)

        if (albumArtUri.isNotBlank()) {
            metadataBuilder.setArtworkUri(Uri.parse(albumArtUri))
        }

        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(metadataBuilder.build())
            .build()
    }

    override fun onCleared() {
        spectrumAnalyzer.stop()
        persistCurrentSnapshot()
        sleepTimerJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        mediaController = null
        super.onCleared()
    }

    fun showUserMessage(message: String) {
        _toastMessage.value = message
    }

    fun handleShortcutOpenDownloads() {
        _openDownloadsTabSignal.value = System.currentTimeMillis()
    }

    fun handleShortcutPlayFavorites() {
        viewModelScope.launch {
            _hasLoadedOnce.first { it }
            val state = libraryState.value
            val favSongs = state.allSongs.filter { it.id in state.favoriteIds }
            when {
                favSongs.isNotEmpty() -> {
                    playSongList(favSongs, 0, shuffle = false)
                    _toastMessage.value = "Reproduciendo tus Favoritas"
                }
                state.allSongs.isNotEmpty() -> {
                    playSongList(state.allSongs, 0, shuffle = true)
                    _toastMessage.value = "Aún sin favoritas • Reproduciendo biblioteca"
                }
            }
        }
    }

    fun handleShortcutDrivingMode() {
        viewModelScope.launch {
            _hasLoadedOnce.first { it }
            val current = _playback.value.currentSong
            if (current == null) {
                val songs = libraryState.value.allSongs
                if (songs.isNotEmpty()) {
                    playSongList(songs, 0, shuffle = false)
                }
            } else if (!_playback.value.isPlaying) {
                togglePlayPause()
            }
            _openDrivingModeSignal.value = System.currentTimeMillis()
        }
    }

    fun handleShortcutPlayResume() {
        viewModelScope.launch {
            _hasLoadedOnce.first { it }
            val controller = mediaController
            if (controller != null && controller.mediaItemCount > 0) {
                if (!controller.isPlaying) controller.play()
            } else {
                val songs = libraryState.value.allSongs
                if (songs.isNotEmpty()) {
                    playSongList(songs, 0, shuffle = false)
                }
            }
        }
    }
}
