package com.auramusic.player.download

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import android.provider.MediaStore
import com.auramusic.player.data.metadata.AudioFileTagTools
import com.auramusic.player.data.metadata.EmbeddedTagUpdate
import com.auramusic.player.data.model.AppSettings
import com.auramusic.player.data.model.PersistedDownloadRecord
import com.auramusic.player.data.model.SyncedYouTubePlaylist
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class YouTubeDownloadManager(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val initMutex = Mutex()
    private val workerMutex = Mutex()
    private val claimMutex = Mutex()
    private val cancelledTaskIds = ConcurrentHashMap.newKeySet<String>()
    private val ytCacheDir: File by lazy {
        File(context.cacheDir, "yt_dlp_cache").apply { mkdirs() }
    }

    @Volatile private var engineReady = false
    @Volatile private var lastInitError: String? = null
    @Volatile private var currentSettings: AppSettings = AppSettings()
    @Volatile private var libraryTitleKeys: Set<String> = emptySet()

    private val workerJobs = mutableListOf<Job>()
    private var analyzeJob: Job? = null

    @Volatile
    var onSongImported: ((songId: Long, autoPlaylistId: String?, title: String) -> Unit)? = null

    @Volatile
    var onDownloadPersisted: ((PersistedDownloadRecord) -> Unit)? = null

    private val _state = MutableStateFlow(
        DownloadsUiState(hasYouTubeSession = YouTubeCookieStore.hasActiveSession(context))
    )
    val state: StateFlow<DownloadsUiState> = _state.asStateFlow()

    fun syncAppSettings(settings: AppSettings) {
        currentSettings = settings
        val preferredQuality = runCatching { Mp3Quality.valueOf(settings.defaultMp3QualityName) }
            .getOrDefault(Mp3Quality.HIGH_320)
        _state.update { it.copy(selectedQuality = preferredQuality) }
    }

    fun updateLibraryTitleKeys(titles: Collection<String>) {
        libraryTitleKeys = titles.map { normalizeTitleKey(it) }.filter { it.isNotEmpty() }.toSet()
    }

    fun hydrateHistory(records: List<PersistedDownloadRecord>) {
        val ids = records.map { it.videoId }.toSet()
        _state.update { st ->
            val activeTasks = st.tasks.filter { it.isActive }
            val existingIds = st.tasks.map { it.videoId }.toSet()
            val historyTasks = records
                .filterNot { it.videoId in existingIds }
                .map { rec ->
                    DownloadTask(
                        taskId = "hist_${rec.videoId}_${rec.downloadedAtMs}",
                        videoId = rec.videoId,
                        title = rec.title,
                        artist = rec.artist,
                        thumbnailUrl = rec.thumbnailUrl,
                        videoUrl = "https://www.youtube.com/watch?v=${rec.videoId}",
                        quality = runCatching { Mp3Quality.valueOf(rec.qualityName) }
                            .getOrDefault(Mp3Quality.HIGH_320),
                        status = DownloadStatus.COMPLETED,
                        progress = 1f,
                        statusText = if (!rec.lyricsBadge.isNullOrBlank()) {
                            "Listo con letra .lrc • ${rec.savedRelativeFolder ?: "Música/AuraMusic"}"
                        } else {
                            "Listo en ${rec.savedRelativeFolder ?: "Música/AuraMusic"}"
                        },
                        savedSongId = rec.savedSongId,
                        savedRelativeFolder = rec.savedRelativeFolder,
                        lyricsBadge = rec.lyricsBadge,
                        createdAtMs = rec.downloadedAtMs
                    )
                }
            st.copy(
                downloadedVideoIds = ids + st.downloadedVideoIds,
                tasks = activeTasks + st.tasks.filter { !it.isActive } + historyTasks
            )
        }
    }

    fun refreshYouTubeSessionStatus(): Boolean {
        val active = YouTubeCookieStore.hasActiveSession(context)
        _state.update { it.copy(hasYouTubeSession = active) }
        return active
    }

    fun disconnectYouTubeSession() {
        YouTubeCookieStore.clearSession(context)
        _state.update { it.copy(hasYouTubeSession = false) }
    }

    fun warmUpAsync() {
        if (engineReady || _state.value.engineStatus == EngineStatus.INITIALIZING) return
        scope.launch { ensureInitialized() }
    }

    suspend fun ensureInitialized(): Boolean = initMutex.withLock {
        if (engineReady) return true
        lastInitError = null
        _state.update {
            it.copy(
                engineStatus = EngineStatus.INITIALIZING,
                engineMessage = "Preparando descargas..."
            )
        }
        return withContext(Dispatchers.IO) {
            try {
                YoutubeDL.getInstance().init(context)
                FFmpeg.getInstance().init(context)
                val ver = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
                engineReady = true
                lastInitError = null
                _state.update {
                    it.copy(
                        engineStatus = EngineStatus.READY,
                        engineVersion = ver,
                        engineMessage = null
                    )
                }
                true
            } catch (err: Throwable) {
                val rootCause = generateSequence(err) { it.cause }.lastOrNull() ?: err
                val detail = "${rootCause.javaClass.simpleName}: ${rootCause.localizedMessage ?: "error interno"}"
                lastInitError = detail
                _state.update {
                    it.copy(
                        engineStatus = EngineStatus.ERROR,
                        engineMessage = "No se pudo preparar la descarga ($detail)"
                    )
                }
                false
            }
        }
    }

    fun updateEngine(onResult: (String) -> Unit) {
        scope.launch {
            if (!ensureInitialized()) {
                withContext(Dispatchers.Main) { onResult("No se pudo preparar las descargas") }
                return@launch
            }
            _state.update {
                it.copy(
                    engineStatus = EngineStatus.UPDATING,
                    engineMessage = "Actualizando..."
                )
            }
            val msg = runCatching {
                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    context,
                    YoutubeDL.UpdateChannel.STABLE
                )
                val ver = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
                _state.update {
                    it.copy(
                        engineStatus = EngineStatus.READY,
                        engineVersion = ver,
                        engineMessage = null
                    )
                }
                when (status) {
                    YoutubeDL.UpdateStatus.DONE -> "Descargas actualizadas"
                    YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Ya está al día"
                    else -> "Listo para descargar"
                }
            }.getOrElse { err ->
                _state.update {
                    it.copy(engineStatus = EngineStatus.READY, engineMessage = null)
                }
                "No se pudo actualizar: ${err.localizedMessage?.take(60) ?: "sin conexión"}"
            }
            withContext(Dispatchers.Main) { onResult(msg) }
        }
    }

    fun setQuality(quality: Mp3Quality) {
        _state.update { it.copy(selectedQuality = quality) }
    }

    fun setCreatePlaylistForBatch(enabled: Boolean) {
        _state.update { it.copy(createPlaylistForBatch = enabled) }
    }

    fun setSearchMode(mode: DownloadSearchMode) {
        _state.update {
            it.copy(
                searchMode = mode,
                analyzeError = null,
                preview = null,
                searchResults = emptyList(),
                albumResults = emptyList(),
                artistResults = emptyList(),
                selectedArtistProfile = null
            )
        }
    }

    fun closeArtistProfile() {
        _state.update { it.copy(selectedArtistProfile = null) }
    }

    fun clearPreviewAndSearch() {
        analyzeJob?.cancel()
        runCatching { YoutubeDL.getInstance().destroyProcessById(ANALYZE_PROCESS_ID) }
        _state.update {
            it.copy(
                isAnalyzing = false,
                isSearching = false,
                analyzeError = null,
                preview = null,
                searchResults = emptyList(),
                albumResults = emptyList(),
                artistResults = emptyList(),
                selectedArtistProfile = null
            )
        }
    }

    fun toggleCandidateSelection(trackId: String) {
        _state.update { st ->
            val prev = st.preview ?: return@update st
            st.copy(
                preview = prev.copy(
                    tracks = prev.tracks.map { t ->
                        if (t.id == trackId) t.copy(selected = !t.selected) else t
                    }
                )
            )
        }
    }

    fun setAllCandidatesSelected(selected: Boolean) {
        _state.update { st ->
            val prev = st.preview ?: return@update st
            st.copy(
                preview = prev.copy(
                    tracks = prev.tracks.map { it.copy(selected = selected) }
                )
            )
        }
    }

    /**
     * Accepts either a YouTube/YT Music URL or a search query (Songs, Official Albums, or Artists).
     */
    fun analyzeOrSearch(rawInput: String, forcePlaylist: Boolean? = null) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        val parsed = YouTubeUrlParser.parseYouTubeLink(trimmed)
        if (parsed != null) {
            analyzeParsedUrl(parsed, forcePlaylist)
        } else {
            when (_state.value.searchMode) {
                DownloadSearchMode.SONGS -> searchStudioSongs(trimmed)
                DownloadSearchMode.ALBUMS -> searchOfficialAlbums(trimmed)
                DownloadSearchMode.ARTISTS -> searchOfficialArtists(trimmed)
            }
        }
    }

    private fun searchStudioSongs(query: String) {
        analyzeJob?.cancel()
        runCatching { YoutubeDL.getInstance().destroyProcessById(ANALYZE_PROCESS_ID) }

        analyzeJob = scope.launch {
            _state.update {
                it.copy(
                    isSearching = true,
                    isAnalyzing = false,
                    analyzeError = null,
                    preview = null,
                    searchResults = emptyList(),
                    albumResults = emptyList(),
                    artistResults = emptyList(),
                    selectedArtistProfile = null
                )
            }
            warmUpAsync()

            val merged = coroutineScope {
                val catalogDef = async {
                    runCatching { MusicCatalogResolver.searchCatalogSongs(query, limit = 14) }
                        .getOrDefault(emptyList())
                }
                val ytAudioDef = async {
                    runCatching {
                        YouTubeSearchFetcher.searchSongs(query, limit = 10, preferStudioAudio = true)
                    }.getOrDefault(emptyList())
                }
                val catalogTracks = catalogDef.await()
                val ytTracks = ytAudioDef.await()

                val seenKeys = catalogTracks
                    .map { "${normalizeTitleKey(it.artist)}_${normalizeTitleKey(it.title)}" }
                    .toMutableSet()

                val uniqueYt = ytTracks.filter { yt ->
                    val key = "${normalizeTitleKey(yt.artist)}_${normalizeTitleKey(yt.title)}"
                    seenKeys.add(key)
                }
                (catalogTracks + uniqueYt).take(20)
            }.map { markDuplicateStatus(it, unselectIfDuplicate = false) }

            _state.update { st ->
                st.copy(
                    isSearching = false,
                    searchResults = merged,
                    analyzeError = if (merged.isEmpty()) "No se encontraron canciones para \"$query\"" else null
                )
            }
        }
    }

    private fun searchOfficialAlbums(query: String) {
        analyzeJob?.cancel()
        analyzeJob = scope.launch {
            _state.update {
                it.copy(
                    isSearching = true,
                    isAnalyzing = false,
                    analyzeError = null,
                    preview = null,
                    searchResults = emptyList(),
                    albumResults = emptyList(),
                    artistResults = emptyList(),
                    selectedArtistProfile = null
                )
            }
            warmUpAsync()
            val albums = runCatching { MusicCatalogResolver.searchCatalogAlbums(query, limit = 18) }
                .getOrDefault(emptyList())
            _state.update {
                it.copy(
                    isSearching = false,
                    albumResults = albums,
                    analyzeError = if (albums.isEmpty()) "No se encontraron álbumes para \"$query\"" else null
                )
            }
        }
    }

    private fun searchOfficialArtists(query: String) {
        analyzeJob?.cancel()
        analyzeJob = scope.launch {
            _state.update {
                it.copy(
                    isSearching = true,
                    isAnalyzing = false,
                    analyzeError = null,
                    preview = null,
                    searchResults = emptyList(),
                    albumResults = emptyList(),
                    artistResults = emptyList(),
                    selectedArtistProfile = null
                )
            }
            warmUpAsync()
            val artists = runCatching { MusicCatalogResolver.searchCatalogArtists(query, limit = 14) }
                .getOrDefault(emptyList())
            _state.update {
                it.copy(
                    isSearching = false,
                    artistResults = artists,
                    analyzeError = if (artists.isEmpty()) "No se encontraron artistas para \"$query\"" else null
                )
            }
        }
    }

    fun openCatalogAlbum(album: CatalogAlbumItem) {
        analyzeJob?.cancel()
        analyzeJob = scope.launch {
            _state.update {
                it.copy(
                    isAnalyzing = true,
                    analyzeError = null,
                    preview = null
                )
            }
            warmUpAsync()
            val albumPreview = runCatching { MusicCatalogResolver.lookupAlbumTracks(album) }.getOrNull()
            if (albumPreview != null && albumPreview.tracks.isNotEmpty()) {
                val annotated = annotatePreviewDuplicates(albumPreview)
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        createPlaylistForBatch = false, // Native album already groups cleanly in Álbumes tab
                        preview = annotated
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        analyzeError = "No se pudo cargar la lista de canciones del álbum"
                    )
                }
            }
        }
    }

    fun openCatalogArtist(artist: CatalogArtistItem) {
        analyzeJob?.cancel()
        analyzeJob = scope.launch {
            _state.update {
                it.copy(
                    isSearching = true,
                    analyzeError = null,
                    preview = null
                )
            }
            warmUpAsync()
            val profile = runCatching { MusicCatalogResolver.lookupArtistProfile(artist) }.getOrNull()
            if (profile != null) {
                val annotatedProfile = profile.copy(
                    topSongs = profile.topSongs.map { markDuplicateStatus(it, unselectIfDuplicate = false) }
                )
                _state.update {
                    it.copy(isSearching = false, selectedArtistProfile = annotatedProfile)
                }
            } else {
                _state.update {
                    it.copy(isSearching = false, analyzeError = "No se pudo cargar la discografía de ${artist.name}")
                }
            }
        }
    }

    private fun analyzeParsedUrl(parsed: ParsedYouTubeLink, forcePlaylist: Boolean?) {
        analyzeJob?.cancel()
        runCatching { YoutubeDL.getInstance().destroyProcessById(ANALYZE_PROCESS_ID) }

        val requestedPlaylist = forcePlaylist ?: parsed.isPurePlaylist

        analyzeJob = scope.launch {
            _state.update {
                it.copy(
                    isAnalyzing = true,
                    isSearching = false,
                    analyzeError = null,
                    preview = null,
                    searchResults = emptyList(),
                    albumResults = emptyList(),
                    artistResults = emptyList(),
                    selectedArtistProfile = null
                )
            }

            warmUpAsync()

            // 1) Fast native HTTP path (< 0.5s)
            val fastPreview = runCatching {
                fetchFastNativePreview(parsed, requestedPlaylist)
            }.getOrNull()

            if (fastPreview != null && fastPreview.tracks.isNotEmpty()) {
                val annotated = annotatePreviewDuplicates(fastPreview)
                _state.update {
                    it.copy(isAnalyzing = false, analyzeError = null, preview = annotated)
                }
                return@launch
            }

            // 2) Fallback for dynamic mixes / special URLs
            if (!ensureInitialized()) {
                _state.update {
                    it.copy(
                        isAnalyzing = false,
                        analyzeError = "No se pudo preparar la descarga: ${lastInitError ?: "error desconocido"}"
                    )
                }
                return@launch
            }

            runCatching {
                val request = YoutubeDLRequest(parsed.normalizedUrl).apply {
                    addOption("--force-ipv4")
                    addOption("--cache-dir", ytCacheDir.absolutePath)
                    addOption("--socket-timeout", "15")
                    addOption("--dump-single-json")
                    addOption("--flat-playlist")
                    addOption("--skip-download")
                    addOption("--no-warnings")
                    addOption("--ignore-errors")
                    YouTubeCookieStore.getCookiesFileIfValid(context)?.let { cookieFile ->
                        addOption("--cookies", cookieFile.absolutePath)
                    }
                    if (requestedPlaylist) addOption("--yes-playlist") else addOption("--no-playlist")
                }

                val response = YoutubeDL.getInstance().execute(request, ANALYZE_PROCESS_ID)
                val out = response.out.orEmpty()
                val jsonStart = out.indexOf('{')
                if (jsonStart < 0) error("YouTube no devolvió información del enlace")
                val preview = YouTubeUrlParser.parseFlatJsonPreview(
                    rawJson = out.substring(jsonStart),
                    sourceUrl = parsed.normalizedUrl,
                    parsedLink = parsed,
                    requestedPlaylistMode = requestedPlaylist
                )
                if (preview.tracks.isEmpty()) error("No se encontraron canciones disponibles en este enlace")
                annotatePreviewDuplicates(preview)
            }.onSuccess { preview ->
                _state.update { it.copy(isAnalyzing = false, analyzeError = null, preview = preview) }
            }.onFailure { err ->
                if (err is CancellationException) return@onFailure
                _state.update {
                    it.copy(isAnalyzing = false, analyzeError = simplifyErrorMessage(err.localizedMessage))
                }
            }
        }
    }

    private fun annotatePreviewDuplicates(preview: YouTubePreview): YouTubePreview {
        val annotatedTracks = preview.tracks.map { candidate ->
            markDuplicateStatus(candidate, unselectIfDuplicate = preview.isPlaylist)
        }
        return preview.copy(tracks = annotatedTracks)
    }

    private fun markDuplicateStatus(
        candidate: YouTubeTrackCandidate,
        unselectIfDuplicate: Boolean
    ): YouTubeTrackCandidate {
        val knownIds = _state.value.downloadedVideoIds
        val normTitle = normalizeTitleKey(candidate.title)
        val isDup = candidate.id in knownIds || (normTitle.length >= 4 && normTitle in libraryTitleKeys)
        return candidate.copy(
            alreadyDownloaded = isDup,
            selected = if (unselectIfDuplicate && isDup) false else candidate.selected
        )
    }

    fun enqueueCandidates(
        tracks: List<YouTubeTrackCandidate>,
        quality: Mp3Quality,
        playlistName: String? = null,
        autoPlaylistId: String? = null,
        clearPreviewAfter: Boolean = true
    ): Int {
        val selected = tracks.filter { it.selected }
        if (selected.isEmpty()) return 0

        val baseTime = System.currentTimeMillis()
        val newTasks = selected.mapIndexed { index, track ->
            DownloadTask(
                taskId = UUID.randomUUID().toString(),
                videoId = track.id,
                title = track.title,
                artist = track.artist,
                thumbnailUrl = track.thumbnailUrl,
                videoUrl = track.videoUrl,
                quality = quality,
                albumName = track.albumName,
                year = track.year,
                trackNumber = track.trackNumber,
                durationSec = track.durationSec,
                playlistName = playlistName,
                autoPlaylistId = autoPlaylistId,
                status = DownloadStatus.QUEUED,
                progress = 0f,
                statusText = "En cola",
                createdAtMs = baseTime + index
            )
        }

        _state.update { st ->
            st.copy(
                preview = if (clearPreviewAfter) null else st.preview,
                analyzeError = null,
                tasks = newTasks + st.tasks
            )
        }

        DownloadForegroundService.start(context)
        ensureWorkerRunning()
        return newTasks.size
    }

    fun enqueueSingleSearchTrack(track: YouTubeTrackCandidate): Int {
        return enqueueCandidates(
            tracks = listOf(track.copy(selected = true)),
            quality = _state.value.selectedQuality,
            playlistName = null,
            autoPlaylistId = null,
            clearPreviewAfter = false
        )
    }

    /**
     * Fetches a saved YouTube playlist and enqueues ONLY tracks not yet downloaded.
     */
    fun syncSavedPlaylist(
        savedPlaylist: SyncedYouTubePlaylist,
        onResult: (newQueued: Int, totalInPlaylist: Int, resolvedTitle: String, errorMsg: String?) -> Unit
    ) {
        if (_state.value.syncingPlaylistId != null) return
        val parsed = YouTubeUrlParser.parseYouTubeLink(savedPlaylist.sourceUrl)
        if (parsed == null) {
            onResult(0, 0, savedPlaylist.title, "Enlace de playlist inválido")
            return
        }

        scope.launch {
            _state.update { it.copy(syncingPlaylistId = savedPlaylist.id) }
            try {
                warmUpAsync()
                var preview = runCatching {
                    fetchFastNativePreview(parsed, requestedPlaylist = true)
                }.getOrNull()

                if (preview == null || preview.tracks.isEmpty()) {
                    if (!ensureInitialized()) {
                        withContext(Dispatchers.Main) {
                            onResult(0, 0, savedPlaylist.title, "No se pudo conectar para sincronizar")
                        }
                        return@launch
                    }
                    val request = YoutubeDLRequest(parsed.normalizedUrl).apply {
                        addOption("--force-ipv4")
                        addOption("--cache-dir", ytCacheDir.absolutePath)
                        addOption("--socket-timeout", "15")
                        addOption("--dump-single-json")
                        addOption("--flat-playlist")
                        addOption("--skip-download")
                        addOption("--no-warnings")
                        addOption("--ignore-errors")
                        addOption("--yes-playlist")
                        YouTubeCookieStore.getCookiesFileIfValid(context)?.let { cookieFile ->
                            addOption("--cookies", cookieFile.absolutePath)
                        }
                    }
                    val response = YoutubeDL.getInstance().execute(request, "sync_${savedPlaylist.id}")
                    val out = response.out.orEmpty()
                    val jsonStart = out.indexOf('{')
                    if (jsonStart >= 0) {
                        preview = YouTubeUrlParser.parseFlatJsonPreview(
                            rawJson = out.substring(jsonStart),
                            sourceUrl = parsed.normalizedUrl,
                            parsedLink = parsed,
                            requestedPlaylistMode = true
                        )
                    }
                }

                val resolvedPreview = preview
                if (resolvedPreview == null || resolvedPreview.tracks.isEmpty()) {
                    withContext(Dispatchers.Main) {
                        onResult(0, 0, savedPlaylist.title, "No se encontraron canciones en la playlist")
                    }
                    return@launch
                }

                val annotated = annotatePreviewDuplicates(resolvedPreview)
                val newTracks = annotated.tracks
                    .filter { !it.alreadyDownloaded }
                    .map { it.copy(selected = true) }

                val resolvedTitle = annotated.playlistTitle?.takeIf { it.isNotBlank() } ?: savedPlaylist.title
                val queued = if (newTracks.isNotEmpty()) {
                    enqueueCandidates(
                        tracks = newTracks,
                        quality = _state.value.selectedQuality,
                        playlistName = resolvedTitle,
                        autoPlaylistId = savedPlaylist.linkedAuraPlaylistId,
                        clearPreviewAfter = false
                    )
                } else {
                    0
                }

                withContext(Dispatchers.Main) {
                    onResult(queued, annotated.tracks.size, resolvedTitle, null)
                }
            } catch (err: Throwable) {
                withContext(Dispatchers.Main) {
                    onResult(0, 0, savedPlaylist.title, simplifyErrorMessage(err.localizedMessage))
                }
            } finally {
                _state.update { it.copy(syncingPlaylistId = null) }
            }
        }
    }

    fun cancelTask(taskId: String) {
        cancelledTaskIds.add(taskId)
        runCatching { YoutubeDL.getInstance().destroyProcessById(taskId) }
        updateTask(taskId) { task ->
            if (task.isActive) {
                task.copy(status = DownloadStatus.CANCELLED, statusText = "Cancelada", errorMessage = null)
            } else {
                task
            }
        }
    }

    fun cancelAllActive() {
        val activeIds = _state.value.tasks.filter { it.isActive }.map { it.taskId }
        activeIds.forEach { id ->
            cancelledTaskIds.add(id)
            runCatching { YoutubeDL.getInstance().destroyProcessById(id) }
        }
        _state.update { st ->
            st.copy(
                tasks = st.tasks.map { task ->
                    if (task.isActive) task.copy(status = DownloadStatus.CANCELLED, statusText = "Cancelada")
                    else task
                }
            )
        }
    }

    fun retryTask(taskId: String) {
        cancelledTaskIds.remove(taskId)
        updateTask(taskId) { task ->
            task.copy(
                status = DownloadStatus.QUEUED,
                progress = 0f,
                statusText = "En cola",
                errorMessage = null
            )
        }
        DownloadForegroundService.start(context)
        ensureWorkerRunning()
    }

    fun clearFinishedTasks() {
        _state.update { st ->
            st.copy(tasks = st.tasks.filter { it.isActive })
        }
    }

    private fun ensureWorkerRunning() {
        scope.launch {
            workerMutex.withLock {
                workerJobs.removeAll { !it.isActive }
                val queuedCount = _state.value.tasks.count { it.status == DownloadStatus.QUEUED }
                val desired = queuedCount.coerceAtMost(MAX_CONCURRENT_DOWNLOADS)
                while (workerJobs.size < desired) {
                    workerJobs += scope.launch { processQueueLoop() }
                }
            }
        }
    }

    private suspend fun claimNextQueuedTask(): DownloadTask? = claimMutex.withLock {
        val nextTask = _state.value.tasks
            .filter { it.status == DownloadStatus.QUEUED }
            .minByOrNull { it.createdAtMs }
            ?: return@withLock null

        if (cancelledTaskIds.remove(nextTask.taskId)) {
            updateTask(nextTask.taskId) {
                it.copy(status = DownloadStatus.CANCELLED, statusText = "Cancelada")
            }
            return@withLock null
        }

        updateTask(nextTask.taskId) {
            it.copy(status = DownloadStatus.DOWNLOADING, progress = 0.03f, statusText = "Conectando...")
        }
        nextTask
    }

    private suspend fun processQueueLoop() {
        while (true) {
            val nextTask = claimNextQueuedTask()
                ?: if (_state.value.tasks.any { it.status == DownloadStatus.QUEUED }) continue else break

            if (!ensureInitialized()) {
                updateTask(nextTask.taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        statusText = "Error de descarga",
                        errorMessage = lastInitError ?: "No se pudo iniciar la descarga"
                    )
                }
                continue
            }

            executeSingleDownload(nextTask)
        }
    }

    private suspend fun executeSingleDownload(task: DownloadTask) {
        val stagingDir = File(context.cacheDir, "yt_staging/${task.taskId}")
        if (stagingDir.exists()) stagingDir.deleteRecursively()
        stagingDir.mkdirs()

        try {
            val outputTemplate = File(stagingDir, "%(title).85B.%(ext)s").absolutePath
            val settings = currentSettings
            val cookieFile = YouTubeCookieStore.getCookiesFileIfValid(context)

            // If this task came from Official Catalog (Songs / Albums / Artists), resolve pure studio-audio stream now
            val activeTask = if (task.videoUrl.isBlank()) {
                updateTask(task.taskId) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        progress = 0.04f,
                        statusText = "Localizando pista de estudio..."
                    )
                }
                val resolved = YouTubeSearchFetcher.resolveBestStudioAudioVideo(
                    title = task.title,
                    artist = task.artist,
                    album = task.albumName,
                    targetDurationSec = task.durationSec
                )
                if (resolved != null) {
                    task.copy(videoId = resolved.first, videoUrl = resolved.second)
                } else {
                    val queryFallback = "ytsearch1:${task.artist} - ${task.title} official audio"
                    task.copy(videoUrl = queryFallback)
                }
            } else {
                task
            }

            val primaryRequest = buildDownloadRequest(
                task = activeTask,
                outputTemplate = outputTemplate,
                cookieFile = cookieFile,
                includeSquareCrop = true,
                fallbackPlayerClients = false,
                fetchSubtitles = settings.autoDownloadLyrics
            )

            try {
                runYtDlpWithProgress(primaryRequest, activeTask)
            } catch (firstErr: Throwable) {
                if (cancelledTaskIds.contains(task.taskId) || firstErr is CancellationException) {
                    throw firstErr
                }
                val msg = firstErr.localizedMessage.orEmpty().lowercase(Locale.ROOT)
                val shouldRetryFallback = msg.contains("sign in") ||
                    msg.contains("not a bot") ||
                    msg.contains("403") ||
                    msg.contains("age") ||
                    msg.contains("crop") ||
                    msg.contains("postprocessing")

                if (!shouldRetryFallback) throw firstErr

                // Clean staging and retry automatically with alternative YouTube clients
                stagingDir.listFiles()?.forEach { runCatching { it.deleteRecursively() } }
                updateTask(task.taskId) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        progress = 0.05f,
                        statusText = "Reintentando conexión alternativa..."
                    )
                }
                val fallbackRequest = buildDownloadRequest(
                    task = activeTask,
                    outputTemplate = outputTemplate,
                    cookieFile = cookieFile,
                    includeSquareCrop = false,
                    fallbackPlayerClients = true,
                    fetchSubtitles = settings.autoDownloadLyrics
                )
                runYtDlpWithProgress(fallbackRequest, activeTask)
            }

            if (cancelledTaskIds.remove(task.taskId)) {
                updateTask(task.taskId) {
                    it.copy(status = DownloadStatus.CANCELLED, statusText = "Cancelada")
                }
                return
            }

            val rawMp3File = stagingDir.listFiles()
                ?.filter { it.isFile && it.extension.equals("mp3", ignoreCase = true) && it.length() > 1024L }
                ?.maxByOrNull { it.length() }
                ?: error("No se generó el archivo MP3")

            updateTask(task.taskId) {
                it.copy(
                    status = DownloadStatus.SAVING,
                    progress = 0.94f,
                    statusText = if (settings.autoDownloadLyrics) {
                        "Organizando álbum, artista y letra .lrc..."
                    } else {
                        "Organizando álbum y artista..."
                    }
                )
            }

            val isOfficialCatalogTrack = !task.albumName.isNullOrBlank()
            val finalMp3File = enrichMp3WithCleanCatalogTags(rawMp3File, stagingDir, activeTask)
            val savedMeta = saveMp3ToMediaStore(finalMp3File.first, finalMp3File.second)

            var lyricsBadge: String? = null
            if (settings.autoDownloadLyrics) {
                // Only trust YouTube subtitles if track duration is close to expected (avoids mismatched subs)
                val durationMatchesExpected = task.durationSec <= 15L ||
                    kotlin.math.abs((savedMeta.durationMs / 1000L) - task.durationSec) <= 18L
                val (ytEsLrc, ytEnLrc) = if (durationMatchesExpected) {
                    LyricsFetcher.extractSubtitleFilesFromDir(stagingDir)
                } else {
                    null to null
                }
                val bundle = runCatching {
                    LyricsFetcher.fetchLyricsBundle(
                        rawTitle = savedMeta.title,
                        rawArtist = savedMeta.artist,
                        durationSec = if (isOfficialCatalogTrack && task.durationSec > 15L) {
                            task.durationSec
                        } else {
                            savedMeta.durationMs / 1000L
                        },
                        youtubeSpanishLrc = ytEsLrc,
                        youtubeEnglishLrc = ytEnLrc
                    )
                }.getOrNull()

                if (bundle != null && bundle.hasAny) {
                    val orderedBundle = applyPreferredLyricsOrder(bundle, settings.preferredLyricsLanguage)
                    LyricsFetcher.saveLyricsForSong(
                        context = context,
                        songId = savedMeta.mediaId,
                        baseFileName = savedMeta.title,
                        bundle = orderedBundle
                    )
                    lyricsBadge = orderedBundle.badgeLabel
                }
            }

            delay(200L)

            val completedRecord = PersistedDownloadRecord(
                videoId = task.videoId,
                title = savedMeta.title,
                artist = savedMeta.artist,
                thumbnailUrl = task.thumbnailUrl,
                qualityName = task.quality.name,
                savedSongId = savedMeta.mediaId,
                savedRelativeFolder = savedMeta.prettyFolder,
                lyricsBadge = lyricsBadge,
                downloadedAtMs = System.currentTimeMillis()
            )

            _state.update { st ->
                st.copy(
                    downloadedVideoIds = st.downloadedVideoIds + task.videoId,
                    searchResults = st.searchResults.map { cand ->
                        if (cand.id == task.videoId) cand.copy(alreadyDownloaded = true) else cand
                    },
                    selectedArtistProfile = st.selectedArtistProfile?.let { prof ->
                        prof.copy(
                            topSongs = prof.topSongs.map { cand ->
                                if (cand.id == task.videoId) cand.copy(alreadyDownloaded = true) else cand
                            }
                        )
                    },
                    tasks = st.tasks.map { t ->
                        if (t.taskId == task.taskId) {
                            t.copy(
                                title = savedMeta.title,
                                artist = savedMeta.artist,
                                albumName = savedMeta.album,
                                status = DownloadStatus.COMPLETED,
                                progress = 1f,
                                statusText = if (lyricsBadge != null) {
                                    "Listo con letra .lrc • ${savedMeta.prettyFolder}"
                                } else {
                                    "Listo en ${savedMeta.prettyFolder}"
                                },
                                savedSongId = savedMeta.mediaId,
                                savedRelativeFolder = savedMeta.prettyFolder,
                                lyricsBadge = lyricsBadge,
                                errorMessage = null
                            )
                        } else {
                            t
                        }
                    }
                )
            }

            onDownloadPersisted?.invoke(completedRecord)
            onSongImported?.invoke(savedMeta.mediaId, task.autoPlaylistId, savedMeta.title)
        } catch (e: Throwable) {
            if (cancelledTaskIds.remove(task.taskId) || e is CancellationException) {
                updateTask(task.taskId) {
                    it.copy(status = DownloadStatus.CANCELLED, statusText = "Cancelada")
                }
            } else {
                updateTask(task.taskId) {
                    it.copy(
                        status = DownloadStatus.FAILED,
                        statusText = "Error al descargar",
                        errorMessage = simplifyErrorMessage(e.localizedMessage)
                    )
                }
            }
        } finally {
            runCatching { stagingDir.deleteRecursively() }
        }
    }

    private fun buildDownloadRequest(
        task: DownloadTask,
        outputTemplate: String,
        cookieFile: File?,
        includeSquareCrop: Boolean,
        fallbackPlayerClients: Boolean,
        fetchSubtitles: Boolean
    ): YoutubeDLRequest {
        return YoutubeDLRequest(task.videoUrl).apply {
            addOption("--force-ipv4")
            addOption("--cache-dir", ytCacheDir.absolutePath)
            addOption("-f", "bestaudio[ext=m4a]/bestaudio/best")
            addOption("--no-check-formats")
            addOption("--concurrent-fragments", "4")
            addOption("--socket-timeout", "15")
            addOption("--retries", "3")
            addOption("--fragment-retries", "3")
            if (fallbackPlayerClients) {
                addOption("--extractor-args", "youtube:player_client=tv,android,mweb")
            }
            if (cookieFile != null) {
                addOption("--cookies", cookieFile.absolutePath)
            }
            addOption("-x")
            addOption("--audio-format", "mp3")
            addOption("--audio-quality", task.quality.ffmpegBitrate)
            addOption("--embed-thumbnail")
            addOption("--convert-thumbnails", "jpg")
            if (includeSquareCrop) {
                addOption("--ppa", "ThumbnailsConvertor+ffmpeg_o:-vf crop=min(iw\\,ih):min(iw\\,ih)")
            }
            addOption("--add-metadata")
            if (fetchSubtitles) {
                addOption("--write-subs")
                addOption("--sub-langs", "es.*,es,en.*,en")
                addOption("--sub-format", "vtt/srt")
            }
            addOption("--no-playlist")
            addOption("--no-mtime")
            addOption("--newline")
            addOption("--no-warnings")
            addOption("--force-overwrites")
            addOption("-o", outputTemplate)
        }
    }

    private fun runYtDlpWithProgress(request: YoutubeDLRequest, task: DownloadTask) {
        YoutubeDL.getInstance().execute(request, task.taskId) { progress, etaSec, line ->
            if (cancelledTaskIds.contains(task.taskId)) return@execute
            val lowerLine = line.orEmpty().lowercase(Locale.ROOT)
            when {
                lowerLine.contains("embedthumbnail") || lowerLine.contains("metadata") -> {
                    updateTask(task.taskId) {
                        it.copy(
                            status = DownloadStatus.CONVERTING,
                            progress = 0.92f,
                            statusText = "Incrustando portada cuadrada y metadatos..."
                        )
                    }
                }
                lowerLine.contains("extractaudio") || lowerLine.contains("ffmpeg") -> {
                    updateTask(task.taskId) {
                        it.copy(
                            status = DownloadStatus.CONVERTING,
                            progress = 0.86f,
                            statusText = "Convirtiendo a MP3 ${task.quality.label}..."
                        )
                    }
                }
                progress >= 0f -> {
                    val visual = ((progress / 100f).coerceIn(0f, 1f) * 0.84f).coerceIn(0.03f, 0.84f)
                    val pct = progress.toInt().coerceIn(0, 100)
                    val eta = if (etaSec in 1L..3599L) " • ${etaSec}s" else ""
                    updateTask(task.taskId) {
                        it.copy(
                            status = DownloadStatus.DOWNLOADING,
                            progress = visual,
                            statusText = "Descargando $pct%$eta"
                        )
                    }
                }
            }
        }
    }

    private fun applyPreferredLyricsOrder(
        bundle: DownloadedLyricsBundle,
        preferredLang: String
    ): DownloadedLyricsBundle {
        val preferred = when (preferredLang.uppercase(Locale.ROOT)) {
            "EN" -> bundle.englishLrc
            else -> bundle.spanishLrc
        }
        return if (!preferred.isNullOrBlank()) {
            bundle.copy(primaryLrc = preferred)
        } else {
            bundle
        }
    }

    private suspend fun fetchFastNativePreview(
        parsed: ParsedYouTubeLink,
        requestedPlaylist: Boolean
    ): YouTubePreview? = withContext(Dispatchers.IO) {
        if (!requestedPlaylist && !parsed.videoId.isNullOrBlank()) {
            val watchUrl = "https://www.youtube.com/watch?v=${parsed.videoId}"
            val encoded = URLEncoder.encode(watchUrl, "UTF-8")
            val body = httpGetText(
                "https://www.youtube.com/oembed?url=$encoded&format=json",
                connectTimeoutMs = 4_000,
                readTimeoutMs = 5_000
            ) ?: return@withContext null
            return@withContext YouTubeUrlParser.parseOEmbedPreview(
                rawJson = body,
                videoId = parsed.videoId,
                sourceUrl = parsed.normalizedUrl,
                parsedLink = parsed
            )
        }

        if (requestedPlaylist && !parsed.playlistId.isNullOrBlank()) {
            if (parsed.playlistId.startsWith("RD", ignoreCase = true)) return@withContext null
            val html = httpGetText(
                "https://www.youtube.com/playlist?list=${parsed.playlistId}&hl=es",
                connectTimeoutMs = 5_000,
                readTimeoutMs = 8_000
            ) ?: return@withContext null
            return@withContext YouTubeUrlParser.parsePlaylistHtmlPreview(
                html = html,
                sourceUrl = parsed.normalizedUrl,
                parsedLink = parsed
            )
        }
        null
    }

    private fun httpGetText(targetUrl: String, connectTimeoutMs: Int, readTimeoutMs: Int): String? {
        val conn = (URL(targetUrl).openConnection() as? HttpURLConnection) ?: return null
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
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

    private data class SavedMp3Meta(
        val mediaId: Long,
        val prettyFolder: String,
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long
    )

    private data class EnrichedTrackMeta(
        val title: String,
        val artist: String,
        val album: String,
        val year: Int,
        val trackNumber: Int,
        val durationMs: Long
    )

    /**
     * Strips "(Official Video)" / "- Topic" / "VEVO" noise, resolves official Album, Artist, Year,
     * TrackNumber & 600x600 1:1 Album Artwork when available, and writes real ID3v2.3 frames into the MP3.
     */
    private suspend fun enrichMp3WithCleanCatalogTags(
        rawMp3File: File,
        stagingDir: File,
        task: DownloadTask
    ): Pair<File, EnrichedTrackMeta> {
        var extractedDurationMs = task.durationSec * 1000L
        runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(rawMp3File.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()?.let { if (it > 0L) extractedDurationMs = it }
            } finally {
                runCatching { retriever.release() }
            }
        }

        val isOfficialCatalogTrack = !task.albumName.isNullOrBlank()
        var cleanTitle: String
        var cleanArtist: String
        if (isOfficialCatalogTrack) {
            // Preserve exact official catalog title & artist (never split titles containing " - ")
            cleanTitle = task.title.trim().ifBlank { "Sin título" }
            cleanArtist = task.artist.trim().ifBlank { "Artista desconocido" }
        } else {
            val cleaned = LyricsFetcher.cleanTrackMetadata(task.title, task.artist)
            cleanTitle = cleaned.title.ifBlank { task.title }
            cleanArtist = cleaned.artist.ifBlank {
                task.artist.replace(Regex("""\s*-\s*Topic$""", RegexOption.IGNORE_CASE), "").trim()
                    .ifBlank { "Artista desconocido" }
            }
        }
        var cleanAlbum = task.albumName?.takeIf { it.isNotBlank() }
        var cleanYear = task.year
        var cleanTrackNum = task.trackNumber
        var coverUrlToFetch: String? = if (!task.albumName.isNullOrBlank() && task.thumbnailUrl.contains("600x600")) {
            task.thumbnailUrl
        } else {
            null
        }

        // If track came from a raw YouTube URL or search without official album info, match it in catalog
        if (cleanAlbum.isNullOrBlank()) {
            val catalogMatch = runCatching {
                MusicCatalogResolver.matchSingleTrackMetadata(
                    cleanTitle = cleanTitle,
                    cleanArtist = cleanArtist,
                    durationSec = extractedDurationMs / 1000L
                )
            }.getOrNull()

            if (catalogMatch != null) {
                cleanTitle = catalogMatch.title
                cleanArtist = catalogMatch.artist
                cleanAlbum = catalogMatch.album
                if (catalogMatch.year > 0) cleanYear = catalogMatch.year
                if (catalogMatch.trackNumber > 0) cleanTrackNum = catalogMatch.trackNumber
                if (catalogMatch.artworkUrl.isNotBlank()) coverUrlToFetch = catalogMatch.artworkUrl
            }
        }

        val resolvedAlbum = cleanAlbum
            ?: task.playlistName?.takeIf { it.isNotBlank() }
            ?: cleanTitle

        val coverBytes = coverUrlToFetch?.let { url ->
            runCatching { MusicCatalogResolver.downloadCoverBytes(url) }.getOrNull()
        }

        val taggedFile = File(stagingDir, "aura_tagged_final.mp3")
        val wroteId3 = runCatching {
            AudioFileTagTools.writeMp3TagsToFile(
                sourceMp3 = rawMp3File,
                destMp3 = taggedFile,
                update = EmbeddedTagUpdate(
                    title = cleanTitle,
                    artist = cleanArtist,
                    album = resolvedAlbum,
                    year = cleanYear.takeIf { it > 0 },
                    trackNumber = cleanTrackNum.takeIf { it > 0 },
                    coverJpegBytes = coverBytes
                )
            )
        }.getOrDefault(false)

        val effectiveFile = if (wroteId3 && taggedFile.exists() && taggedFile.length() > 1024L) {
            taggedFile
        } else {
            rawMp3File
        }

        return effectiveFile to EnrichedTrackMeta(
            title = cleanTitle,
            artist = cleanArtist,
            album = resolvedAlbum,
            year = cleanYear,
            trackNumber = cleanTrackNum,
            durationMs = extractedDurationMs
        )
    }

    private fun saveMp3ToMediaStore(mp3File: File, meta: EnrichedTrackMeta): SavedMp3Meta {
        val resolver = context.contentResolver
        val safeArtistFolder = meta.artist
            .takeIf { it.isNotBlank() && !it.equals("Artista desconocido", ignoreCase = true) }
            ?.let { YouTubeUrlParser.sanitizeFileName(it, maxLength = 38) }
        val safeAlbumFolder = meta.album
            .takeIf { it.isNotBlank() }
            ?.let { YouTubeUrlParser.sanitizeFileName(it, maxLength = 42) }

        val subPath = when {
            safeArtistFolder != null && safeAlbumFolder != null &&
                !safeAlbumFolder.equals(meta.title, ignoreCase = true) -> "$safeArtistFolder/$safeAlbumFolder"
            safeArtistFolder != null -> safeArtistFolder
            safeAlbumFolder != null -> safeAlbumFolder
            else -> null
        }

        val relativePath = if (subPath != null) {
            "${Environment.DIRECTORY_MUSIC}/AuraMusic/$subPath/"
        } else {
            "${Environment.DIRECTORY_MUSIC}/AuraMusic/"
        }

        val trackPrefix = if (meta.trackNumber in 1..99 && !meta.album.equals(meta.title, ignoreCase = true)) {
            String.format(Locale.US, "%02d - ", meta.trackNumber)
        } else {
            ""
        }
        val safeBaseName = YouTubeUrlParser.sanitizeFileName("$trackPrefix${meta.title}", maxLength = 85)
        val displayName = "$safeBaseName.mp3"

        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
            put(MediaStore.Audio.Media.TITLE, meta.title)
            put(MediaStore.Audio.Media.ARTIST, meta.artist)
            put(MediaStore.Audio.Media.ALBUM, meta.album)
            if (meta.year > 0) {
                put(MediaStore.Audio.Media.YEAR, meta.year)
            }
            if (meta.trackNumber > 0) {
                put(MediaStore.Audio.Media.TRACK, meta.trackNumber)
            }
            if (meta.durationMs > 0L) {
                put(MediaStore.Audio.Media.DURATION, meta.durationMs)
            }
            put(MediaStore.Audio.Media.IS_MUSIC, 1)
            put(MediaStore.Audio.Media.RELATIVE_PATH, relativePath)
            put(MediaStore.Audio.Media.IS_PENDING, 1)
        }

        val insertedUri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("No se pudo guardar el MP3 en MediaStore")

        try {
            resolver.openOutputStream(insertedUri)?.use { output ->
                mp3File.inputStream().use { input ->
                    input.copyTo(output, bufferSize = 64 * 1024)
                }
            } ?: error("No se pudo escribir el archivo MP3")

            resolver.update(
                insertedUri,
                ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                null,
                null
            )
        } catch (e: Throwable) {
            runCatching { resolver.delete(insertedUri, null, null) }
            throw e
        }

        val mediaId = ContentUris.parseId(insertedUri)
        val prettyFolder = if (subPath != null) "Música/AuraMusic/$subPath" else "Música/AuraMusic"
        return SavedMp3Meta(
            mediaId = mediaId,
            prettyFolder = prettyFolder,
            title = meta.title,
            artist = meta.artist,
            album = meta.album,
            durationMs = meta.durationMs
        )
    }

    private fun updateTask(taskId: String, transform: (DownloadTask) -> DownloadTask) {
        _state.update { st ->
            st.copy(tasks = st.tasks.map { t -> if (t.taskId == taskId) transform(t) else t })
        }
    }

    private fun normalizeTitleKey(raw: String): String {
        val cleaned = LyricsFetcher.cleanTrackMetadata(raw, "").title
        return cleaned.lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9áéíóúñ]+"""), "")
    }

    private fun simplifyErrorMessage(raw: String?): String {
        val text = raw.orEmpty().trim()
        if (text.isEmpty()) return "Error inesperado. Toca Actualizar e inténtalo de nuevo."
        val lower = text.lowercase(Locale.ROOT)
        return when {
            lower.contains("private video") -> "El video es privado y no se puede descargar"
            lower.contains("unavailable") || lower.contains("removed") -> "Video no disponible en YouTube"
            lower.contains("unable to resolve") || lower.contains("network") || lower.contains("timed out") ->
                "Sin conexión o tiempo de espera agotado"
            lower.contains("sign in") || lower.contains("age") || lower.contains("not a bot") ->
                "Requiere iniciar sesión en YouTube. Toca el ícono de cuenta arriba para conectar tu sesión."
            lower.contains("403") ->
                "YouTube rechazó la descarga. Toca Actualizar o conecta tu cuenta arriba."
            else -> text.lineSequence()
                .lastOrNull { it.contains("ERROR:", ignoreCase = true) }
                ?.substringAfter("ERROR:", text)
                ?.trim()
                ?.take(140)
                ?: text.take(140)
        }
    }

    companion object {
        private const val ANALYZE_PROCESS_ID = "aura_analyze_preview"
        private const val MAX_CONCURRENT_DOWNLOADS = 2
    }
}
