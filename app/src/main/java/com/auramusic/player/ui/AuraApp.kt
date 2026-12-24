package com.auramusic.player.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.auramusic.player.data.model.Song
import com.auramusic.player.data.model.shouldKeepScreenOn
import com.auramusic.player.ui.components.MiniPlayerBar
import com.auramusic.player.ui.components.SongOptionsBottomSheet
import com.auramusic.player.ui.screens.AlbumsTab
import com.auramusic.player.ui.screens.ArtistsTab
import com.auramusic.player.ui.screens.BookmarksBottomSheet
import com.auramusic.player.ui.screens.CollectionDetail
import com.auramusic.player.ui.screens.CollectionDetailScreen
import com.auramusic.player.ui.screens.CreatePlaylistDialog
import com.auramusic.player.ui.screens.DownloadsTab
import com.auramusic.player.ui.screens.DrivingModeOverlay
import com.auramusic.player.ui.screens.EmptyLibraryScreen
import com.auramusic.player.ui.screens.FullScreenLyricsOverlay
import com.auramusic.player.ui.screens.LibraryCollectionsTab
import com.auramusic.player.ui.screens.ListeningStatsScreen
import com.auramusic.player.ui.screens.MultiSongPickerBottomSheet
import com.auramusic.player.ui.screens.NowPlayingScreen
import com.auramusic.player.ui.screens.PermissionOnboardingScreen
import com.auramusic.player.ui.screens.PlaylistManagerScreen
import com.auramusic.player.ui.screens.PlaylistPickerDialog
import com.auramusic.player.ui.screens.QueueBottomSheet
import com.auramusic.player.ui.screens.SettingsScreen
import com.auramusic.player.ui.screens.SignalPathBottomSheet
import com.auramusic.player.ui.screens.SleepTimerBottomSheet
import com.auramusic.player.ui.screens.SongsTab
import com.auramusic.player.ui.screens.SpeedAndPitchBottomSheet
import com.auramusic.player.ui.screens.StudioEqualizerScreen
import com.auramusic.player.ui.screens.TagEditorDialog
import com.auramusic.player.ui.screens.WifiTransferOverlay
import com.auramusic.player.ui.screens.YouTubeLoginOverlay
import com.auramusic.player.ui.screens.resolvePlaylistArtwork
import com.auramusic.player.ui.theme.AuraAccent
import com.auramusic.player.ui.theme.AuraIvory
import com.auramusic.player.ui.theme.AuraMusicTheme
import com.auramusic.player.ui.theme.AuraPalette
import com.auramusic.player.ui.theme.DividerSubtle
import com.auramusic.player.ui.theme.ObsidianBase
import com.auramusic.player.ui.theme.TextMuted
import com.auramusic.player.ui.theme.TextPrimary
import com.auramusic.player.ui.viewmodel.PlayerViewModel
import kotlinx.coroutines.delay

private enum class MainTab(val label: String, val icon: ImageVector) {
    SONGS("Música", Icons.Rounded.MusicNote),
    ALBUMS("Álbumes", Icons.Rounded.Album),
    ARTISTS("Artistas", Icons.Rounded.Person),
    DOWNLOADS("Descargas", Icons.Rounded.Download),
    LIBRARY("Biblioteca", Icons.Rounded.LibraryMusic)
}

@Composable
fun AuraApp(viewModel: PlayerViewModel) {
    val context = LocalContext.current
    val library by viewModel.libraryState.collectAsStateWithLifecycle()
    val playback by viewModel.playbackState.collectAsStateWithLifecycle()
    val eqState by viewModel.equalizerState.collectAsStateWithLifecycle()
    val outputDevice by viewModel.outputDevice.collectAsStateWithLifecycle()
    val spectrumBars by viewModel.spectrumBars.collectAsStateWithLifecycle()
    val rtaRunning by viewModel.rtaRunning.collectAsStateWithLifecycle()
    val downloadsState by viewModel.downloadsState.collectAsStateWithLifecycle()
    val downloadUrlInput by viewModel.downloadUrlInput.collectAsStateWithLifecycle()
    val openDownloadsTabSignal by viewModel.openDownloadsTabSignal.collectAsStateWithLifecycle()
    val openDrivingModeSignal by viewModel.openDrivingModeSignal.collectAsStateWithLifecycle()
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    val allDeviceFolders by viewModel.allDeviceFolders.collectAsStateWithLifecycle()
    val downloadHistoryCount by viewModel.downloadHistoryCount.collectAsStateWithLifecycle()
    val deviceEqProfiles by viewModel.deviceEqProfiles.collectAsStateWithLifecycle()
    val syncedYouTubePlaylists by viewModel.syncedYouTubePlaylists.collectAsStateWithLifecycle()
    val playCounts by viewModel.playCounts.collectAsStateWithLifecycle()
    val listeningStatsSummary by viewModel.listeningStatsSummary.collectAsStateWithLifecycle()
    val pendingWritePermissionIntent by viewModel.pendingWritePermissionIntent.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    val audioPermission = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permanentlyDenied by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted
        if (granted) {
            viewModel.scanLibrary()
        } else {
            permanentlyDenied = true
        }
    }

    LaunchedEffect(hasPermission) {
        if (hasPermission && !library.hasLoadedOnce) {
            viewModel.scanLibrary()
        }
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2200L)
            viewModel.clearToast()
        }
    }

    val targetAccent = if (playback.currentSong != null) {
        playback.palette.primaryAccent
    } else {
        AuraIvory
    }
    val animatedAccent by animateColorAsState(
        targetValue = targetAccent,
        animationSpec = tween(650),
        label = "palette_accent"
    )
    val animatedAmbient by animateColorAsState(
        targetValue = playback.palette.ambientGlow,
        animationSpec = tween(700),
        label = "palette_ambient"
    )
    val animatedSecondaryAmbient by animateColorAsState(
        targetValue = playback.palette.secondaryAmbientGlow,
        animationSpec = tween(700),
        label = "palette_ambient_sec"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = playback.palette.secondaryGlow,
        animationSpec = tween(650),
        label = "palette_secondary"
    )
    val animatedBackdrop by animateColorAsState(
        targetValue = playback.palette.deepBackdrop,
        animationSpec = tween(650),
        label = "palette_backdrop"
    )
    val dynamicPalette = AuraPalette(
        primaryAccent = animatedAccent,
        ambientGlow = animatedAmbient,
        secondaryAmbientGlow = animatedSecondaryAmbient,
        secondaryGlow = animatedSecondary,
        deepBackdrop = animatedBackdrop
    )

    var selectedTab by remember { mutableStateOf(MainTab.SONGS) }
    var activeDetail by remember { mutableStateOf<CollectionDetail?>(null) }
    var nowPlayingExpanded by remember { mutableStateOf(false) }
    var nowPlayingLyricsVisible by remember { mutableStateOf(false) }
    var equalizerScreenOpen by remember { mutableStateOf(false) }
    var settingsScreenOpen by remember { mutableStateOf(false) }
    var statsScreenOpen by remember { mutableStateOf(false) }
    var playlistManagerOpen by remember { mutableStateOf(false) }
    var drivingModeOpen by remember { mutableStateOf(false) }
    var fullScreenLyricsOpen by remember { mutableStateOf(false) }
    var youTubeLoginOpen by remember { mutableStateOf(false) }
    var wifiTransferOpen by remember { mutableStateOf(false) }
    var detailBatchAddPlaylistId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(nowPlayingExpanded, playback.currentSong?.id) {
        if (!nowPlayingExpanded || playback.currentSong == null) {
            nowPlayingLyricsVisible = false
        }
        if (playback.currentSong == null) {
            drivingModeOpen = false
        }
    }

    val isViewingLyrics = playback.currentSong != null && (
        fullScreenLyricsOpen ||
            (nowPlayingExpanded && nowPlayingLyricsVisible &&
                !equalizerScreenOpen && !settingsScreenOpen && !statsScreenOpen &&
                !playlistManagerOpen && !drivingModeOpen && !youTubeLoginOpen && !wifiTransferOpen)
        )
    val keepScreenOn = shouldKeepScreenOn(
        isViewingLyrics = isViewingLyrics,
        keepScreenOnWhilePlaying = appSettings.keepScreenOnWhilePlaying,
        isPlaying = playback.isPlaying,
        isDrivingMode = drivingModeOpen && playback.currentSong != null
    )
    val activityWindow = remember(context) { context.findActivity()?.window }
    DisposableEffect(activityWindow, keepScreenOn) {
        if (keepScreenOn) {
            activityWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activityWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Inform ViewModel about UI visibility & active full-screen player so background/screen-off uses ~0% CPU
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> viewModel.setUiForeground(true)
                Lifecycle.Event.ON_STOP -> viewModel.setUiForeground(false)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val needsHighPrecisionTicker = nowPlayingExpanded || fullScreenLyricsOpen || drivingModeOpen
    LaunchedEffect(needsHighPrecisionTicker) {
        viewModel.setHighPrecisionProgressNeeded(needsHighPrecisionTicker)
    }

    var pendingDeleteSongId by remember { mutableStateOf<Long?>(null) }
    var tagEditorSong by remember { mutableStateOf<Song?>(null) }
    var coverPickerSong by remember { mutableStateOf<Song?>(null) }
    var coverPickerPlaylistId by remember { mutableStateOf<String?>(null) }

    // Android 13+ notification permission launcher (for background download progress)
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun ensureNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Android 11+ MediaStore safe delete confirmation launcher
    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val songId = pendingDeleteSongId
        pendingDeleteSongId = null
        if (result.resultCode == Activity.RESULT_OK && songId != null) {
            viewModel.onSongDeletedFromDevice(songId)
        }
    }

    fun requestDeleteSong(song: Song) {
        if (song.id <= 0L || song.contentUri.isBlank()) return
        val uri = Uri.parse(song.contentUri)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, listOf(uri))
                pendingDeleteSongId = song.id
                deleteRequestLauncher.launch(IntentSenderRequest.Builder(pendingIntent.intentSender).build())
            }
        } else {
            runCatching {
                if (context.contentResolver.delete(uri, null, null) > 0) {
                    viewModel.onSongDeletedFromDevice(song.id)
                }
            }
        }
    }

    // Cover image picker for Tag Editor
    val coverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val target = coverPickerSong
        coverPickerSong = null
        if (uri != null && target != null) {
            viewModel.saveSongCustomCover(target, uri)
        }
    }

    // Cover image picker for User Playlists
    val playlistCoverPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        val targetPlId = coverPickerPlaylistId
        coverPickerPlaylistId = null
        if (uri != null && targetPlId != null) {
            viewModel.savePlaylistCustomCover(targetPlId, uri)
        }
    }

    // Android 11+ MediaStore write confirmation launcher for real MP3 ID3 tag edits
    val writeTagPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onWritePermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    LaunchedEffect(pendingWritePermissionIntent) {
        val pi = pendingWritePermissionIntent ?: return@LaunchedEffect
        runCatching {
            writeTagPermissionLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        }.onFailure {
            viewModel.onWritePermissionResult(false)
        }
    }

    // JSON Backup Export & Import launchers
    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.exportBackupToUri(uri)
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importBackupFromUri(uri)
    }

    LaunchedEffect(openDownloadsTabSignal) {
        if (openDownloadsTabSignal > 0L) {
            selectedTab = MainTab.DOWNLOADS
            activeDetail = null
            nowPlayingExpanded = false
            equalizerScreenOpen = false
            settingsScreenOpen = false
            statsScreenOpen = false
            playlistManagerOpen = false
            drivingModeOpen = false
            fullScreenLyricsOpen = false
            wifiTransferOpen = false
        }
    }

    LaunchedEffect(openDrivingModeSignal) {
        if (openDrivingModeSignal > 0L) {
            settingsScreenOpen = false
            equalizerScreenOpen = false
            statsScreenOpen = false
            playlistManagerOpen = false
            fullScreenLyricsOpen = false
            wifiTransferOpen = false
            drivingModeOpen = true
        }
    }

    var optionsSong by remember { mutableStateOf<Song?>(null) }
    var playlistPickerSong by remember { mutableStateOf<Song?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var showSignalPathSheet by remember { mutableStateOf(false) }
    var showSpeedPitchSheet by remember { mutableStateOf(false) }
    var showBookmarksSheet by remember { mutableStateOf(false) }

    fun openArtistForSong(artistName: String) {
        val artist = library.artists.firstOrNull { it.name.equals(artistName, ignoreCase = true) } ?: return
        activeDetail = CollectionDetail(
            title = artist.name,
            subtitle = "${artist.songs.size} canciones • ${artist.albumCount} álbumes",
            songs = artist.songs,
            artwork = artist.representativeArtwork,
            seed = artist.name.hashCode().toLong()
        )
        nowPlayingExpanded = false
        statsScreenOpen = false
    }

    fun openAlbumForSong(song: Song) {
        val album = library.albums.firstOrNull {
            (it.id == song.albumId && song.albumId > 0L) || it.title.equals(song.album, ignoreCase = true)
        } ?: return
        activeDetail = CollectionDetail(
            title = album.title,
            subtitle = buildString {
                append(album.artist)
                if (album.year > 0) append(" • ${album.year}")
            },
            songs = album.songs,
            artwork = album.representativeArtwork,
            seed = album.id,
            showTrackNumbers = true
        )
        nowPlayingExpanded = false
        statsScreenOpen = false
    }

    BackHandler(
        enabled = wifiTransferOpen || youTubeLoginOpen || drivingModeOpen || fullScreenLyricsOpen ||
            playlistManagerOpen || statsScreenOpen || settingsScreenOpen ||
            equalizerScreenOpen || nowPlayingExpanded || activeDetail != null
    ) {
        when {
            wifiTransferOpen -> wifiTransferOpen = false
            youTubeLoginOpen -> youTubeLoginOpen = false
            drivingModeOpen -> drivingModeOpen = false
            fullScreenLyricsOpen -> fullScreenLyricsOpen = false
            playlistManagerOpen -> playlistManagerOpen = false
            statsScreenOpen -> statsScreenOpen = false
            settingsScreenOpen -> settingsScreenOpen = false
            equalizerScreenOpen -> equalizerScreenOpen = false
            nowPlayingExpanded -> nowPlayingExpanded = false
            activeDetail != null -> activeDetail = null
        }
    }

    AuraMusicTheme(
        auraPalette = dynamicPalette,
        hapticsEnabled = appSettings.hapticsEnabled,
        highContrastText = appSettings.highContrastText
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBase)
        ) {
            if (!hasPermission) {
                PermissionOnboardingScreen(
                    permanentlyDenied = permanentlyDenied,
                    onRequestPermission = { permissionLauncher.launch(audioPermission) },
                    onOpenSettings = {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.fromParts("package", context.packageName, null)
                        }
                        context.startActivity(intent)
                    }
                )
            } else {
                val hasMiniPlayer = playback.currentSong != null
                val listBottomPadding = if (hasMiniPlayer) 156 else 92

                // Main Content Area
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    if (activeDetail != null) {
                        val detail = activeDetail!!
                        val refreshedDetail = remember(detail, library.playlists, library.allSongs) {
                            if (detail.userPlaylistId != null) {
                                val pl = library.playlists.firstOrNull { it.id == detail.userPlaylistId }
                                if (pl != null) {
                                    val byId = library.allSongs.associateBy { it.id }
                                    val songs = pl.songIds.mapNotNull { byId[it] }
                                    detail.copy(
                                        title = pl.name,
                                        subtitle = "${songs.size} canciones",
                                        songs = songs,
                                        artwork = resolvePlaylistArtwork(pl, songs)
                                    )
                                } else detail
                            } else detail
                        }
                        CollectionDetailScreen(
                            detail = refreshedDetail,
                            currentSongId = playback.currentSong?.id,
                            isPlaying = playback.isPlaying,
                            favoriteIds = library.favoriteIds,
                            swipeGesturesEnabled = appSettings.swipeRowGesturesEnabled,
                            bottomPaddingDp = listBottomPadding,
                            onBack = { activeDetail = null },
                            onPlaySongs = { songs, idx, shuffle ->
                                viewModel.playSongList(songs, idx, shuffle)
                            },
                            onSongMoreClick = { optionsSong = it },
                            onSwipeQueueNext = viewModel::playNext,
                            onSwipeToggleFavorite = { viewModel.toggleFavorite(it.id) },
                            onRenamePlaylist = { plId, newName ->
                                viewModel.renamePlaylist(plId, newName)
                            },
                            onAddSongsToPlaylist = { plId ->
                                detailBatchAddPlaylistId = plId
                            },
                            onPickPlaylistCover = { plId ->
                                coverPickerPlaylistId = plId
                                playlistCoverPickerLauncher.launch("image/*")
                            },
                            onMovePlaylistSong = viewModel::moveSongInPlaylist,
                            onRemovePlaylistSong = viewModel::removeSongFromPlaylist
                        )
                    } else if (library.allSongs.isEmpty() && selectedTab != MainTab.DOWNLOADS) {
                        EmptyLibraryScreen(
                            isScanning = library.isScanning,
                            onRescan = { viewModel.scanLibrary() },
                            onOpenDownloads = { selectedTab = MainTab.DOWNLOADS }
                        )
                    } else {
                        when (selectedTab) {
                            MainTab.SONGS -> SongsTab(
                                library = library,
                                currentSongId = playback.currentSong?.id,
                                isPlaying = playback.isPlaying,
                                eqEnabled = eqState.enabled,
                                swipeGesturesEnabled = appSettings.swipeRowGesturesEnabled,
                                bottomPaddingDp = listBottomPadding,
                                onSearchChange = viewModel::setSearchQuery,
                                onFilterSelect = viewModel::setLibraryFilter,
                                onSortSelect = viewModel::setSortOption,
                                onRescan = viewModel::scanLibrary,
                                onOpenEqualizer = { equalizerScreenOpen = true },
                                onOpenStats = { statsScreenOpen = true },
                                onOpenSettings = { settingsScreenOpen = true },
                                onOpenDetail = { activeDetail = it },
                                onSearchInYouTubeDownloads = viewModel::searchInYouTubeDownloads,
                                onPlaySongs = { songs, idx, shuffle ->
                                    viewModel.playSongList(songs, idx, shuffle)
                                },
                                onSwipeQueueNext = viewModel::playNext,
                                onSwipeToggleFavorite = { viewModel.toggleFavorite(it.id) },
                                onSongMoreClick = { optionsSong = it }
                            )

                            MainTab.ALBUMS -> AlbumsTab(
                                albums = library.albums,
                                bottomPaddingDp = listBottomPadding,
                                onAlbumClick = { album ->
                                    activeDetail = CollectionDetail(
                                        title = album.title,
                                        subtitle = buildString {
                                            append(album.artist)
                                            if (album.year > 0) append(" • ${album.year}")
                                        },
                                        songs = album.songs,
                                        artwork = album.representativeArtwork,
                                        seed = album.id,
                                        showTrackNumbers = true
                                    )
                                }
                            )

                            MainTab.ARTISTS -> ArtistsTab(
                                artists = library.artists,
                                bottomPaddingDp = listBottomPadding,
                                onArtistClick = { artist ->
                                    activeDetail = CollectionDetail(
                                        title = artist.name,
                                        subtitle = "${artist.songs.size} canciones • ${artist.albumCount} álbumes",
                                        songs = artist.songs,
                                        artwork = artist.representativeArtwork,
                                        seed = artist.name.hashCode().toLong()
                                    )
                                }
                            )

                            MainTab.DOWNLOADS -> {
                                LaunchedEffect(Unit) {
                                    viewModel.warmUpDownloadEngine()
                                }
                                DownloadsTab(
                                    state = downloadsState,
                                    urlInput = downloadUrlInput,
                                    syncedPlaylists = syncedYouTubePlaylists,
                                    bottomPaddingDp = listBottomPadding,
                                    onUrlChange = viewModel::setDownloadUrlInput,
                                    onSelectSearchMode = viewModel::setDownloadSearchMode,
                                    onAnalyze = viewModel::analyzeYouTubeUrl,
                                    onOpenCatalogAlbum = viewModel::openCatalogAlbumForDownload,
                                    onOpenCatalogArtist = viewModel::openCatalogArtistForDownload,
                                    onCloseArtistProfile = viewModel::closeCatalogArtistProfile,
                                    onDownloadBatchTracks = { tracks, label ->
                                        ensureNotificationPermissionIfNeeded()
                                        viewModel.downloadBatchCatalogTracks(tracks, label)
                                    },
                                    onSelectQuality = viewModel::setDownloadQuality,
                                    onToggleCreatePlaylist = viewModel::setCreatePlaylistForBatch,
                                    onToggleCandidate = viewModel::toggleDownloadCandidate,
                                    onSelectAllCandidates = viewModel::setAllDownloadCandidatesSelected,
                                    onClearPreview = viewModel::clearDownloadPreview,
                                    onStartDownloadPreview = {
                                        ensureNotificationPermissionIfNeeded()
                                        viewModel.startDownloadFromPreview()
                                    },
                                    onSavePreviewForSync = viewModel::saveCurrentPreviewForSync,
                                    onSyncSavedPlaylist = { savedPl ->
                                        ensureNotificationPermissionIfNeeded()
                                        viewModel.syncSavedYouTubePlaylist(savedPl)
                                    },
                                    onRemoveSyncedPlaylist = viewModel::removeSyncedYouTubePlaylist,
                                    onDownloadSearchTrack = { track ->
                                        ensureNotificationPermissionIfNeeded()
                                        viewModel.downloadSearchTrack(track)
                                    },
                                    onOpenYouTubeAccount = { youTubeLoginOpen = true },
                                    onCancelTask = viewModel::cancelDownloadTask,
                                    onCancelAll = viewModel::cancelAllDownloads,
                                    onRetryTask = viewModel::retryDownloadTask,
                                    onClearFinished = viewModel::clearFinishedDownloads,
                                    onPlayDownloadedSong = viewModel::playDownloadedSong,
                                    onUpdateEngine = viewModel::updateDownloadEngine
                                )
                            }

                            MainTab.LIBRARY -> LibraryCollectionsTab(
                                library = library,
                                playCounts = playCounts,
                                bottomPaddingDp = listBottomPadding,
                                onOpenDetail = { activeDetail = it },
                                onOpenStats = { statsScreenOpen = true },
                                onOpenPlaylistManager = { playlistManagerOpen = true },
                                onCreatePlaylistClick = { showCreatePlaylist = true }
                            )
                        }
                    }
                }

                // 100% Opaque Bottom Dock
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(ObsidianBase)
                        .navigationBarsPadding()
                ) {
                    playback.currentSong?.let { current ->
                        val progress = if (playback.durationMs > 0L) {
                            playback.positionMs.toFloat() / playback.durationMs.toFloat()
                        } else 0f

                        MiniPlayerBar(
                            song = current,
                            isPlaying = playback.isPlaying,
                            progress = progress,
                            onExpand = { nowPlayingExpanded = true },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onNext = viewModel::skipToNext,
                            onPrevious = viewModel::skipToPrevious
                        )
                    }

                    HorizontalDivider(color = DividerSubtle)

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MainTab.entries.forEach { tab ->
                            val selected = selectedTab == tab && activeDetail == null
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        selectedTab = tab
                                        activeDetail = null
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box {
                                    Icon(
                                        imageVector = tab.icon,
                                        contentDescription = tab.label,
                                        tint = if (selected) AuraAccent else TextMuted,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    if (tab == MainTab.DOWNLOADS && downloadsState.activeCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(AuraAccent)
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) TextPrimary else TextMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // 100% Opaque Full-Screen Now Playing Overlay
                AnimatedVisibility(
                    visible = nowPlayingExpanded && playback.currentSong != null,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    val current = playback.currentSong
                    if (current != null) {
                        NowPlayingScreen(
                            playback = playback,
                            outputDevice = outputDevice,
                            isFavorite = current.id in library.favoriteIds,
                            eqEnabled = eqState.enabled,
                            eqPresetLabel = eqState.activePresetDisplayName(),
                            showLyrics = nowPlayingLyricsVisible,
                            lyricsFontScale = appSettings.lyricsFontScale,
                            highContrastText = appSettings.highContrastText,
                            reduceVisualEffects = appSettings.reduceVisualEffects ||
                                fullScreenLyricsOpen || equalizerScreenOpen ||
                                settingsScreenOpen || drivingModeOpen || wifiTransferOpen,
                            onToggleShowLyrics = { nowPlayingLyricsVisible = !nowPlayingLyricsVisible },
                            onCollapse = { nowPlayingExpanded = false },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipNext = viewModel::skipToNext,
                            onSkipPrevious = viewModel::skipToPrevious,
                            onSeekTo = viewModel::seekTo,
                            onSeekByDeltaMs = viewModel::seekByDelta,
                            onOpenDrivingMode = { drivingModeOpen = true },
                            onToggleShuffle = viewModel::toggleShuffle,
                            onCycleRepeat = viewModel::cycleRepeatMode,
                            onToggleFavorite = { viewModel.toggleFavorite(current.id) },
                            onToggleAbLoop = viewModel::toggleAbLoop,
                            onOpenSpeedPitch = { showSpeedPitchSheet = true },
                            onOpenSignalPath = { showSignalPathSheet = true },
                            onOpenQueue = { showQueueSheet = true },
                            onOpenEqualizer = { equalizerScreenOpen = true },
                            onOpenSleepTimer = { showSleepTimerSheet = true },
                            onOpenMoreOptions = { optionsSong = current },
                            onOpenBookmarks = { showBookmarksSheet = true },
                            onJumpToBookmarkMs = viewModel::seekTo,
                            onOpenAlbum = { openAlbumForSong(current) },
                            onOpenArtist = { openArtistForSong(current.artist) },
                            onFetchLyrics = viewModel::fetchLyricsForCurrentSong,
                            onSelectLyricsLanguage = viewModel::selectLyricsLanguage,
                            onOpenFullScreenLyrics = { fullScreenLyricsOpen = true }
                        )
                    }
                }

                // 100% Opaque Full-Screen Lyrics Overlay
                AnimatedVisibility(
                    visible = fullScreenLyricsOpen && playback.currentSong != null,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    FullScreenLyricsOverlay(
                        playback = playback,
                        lyricsFontScale = appSettings.lyricsFontScale,
                        highContrastText = appSettings.highContrastText,
                        onCycleFontScale = viewModel::cycleLyricsFontScale,
                        onClose = { fullScreenLyricsOpen = false },
                        onTogglePlayPause = viewModel::togglePlayPause,
                        onSeekTo = viewModel::seekTo,
                        onFetchLyrics = viewModel::fetchLyricsForCurrentSong,
                        onSelectLanguage = viewModel::selectLyricsLanguage,
                        onAdjustOffsetMs = viewModel::adjustCurrentLyricsOffset,
                        onResetOffset = viewModel::resetCurrentLyricsOffset,
                        onShowMessage = viewModel::showUserMessage
                    )
                }

                // 100% Opaque Full-Screen Listening Stats ("Tu Resumen Musical")
                AnimatedVisibility(
                    visible = statsScreenOpen,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    ListeningStatsScreen(
                        summary = listeningStatsSummary,
                        artists = library.artists,
                        onClose = { statsScreenOpen = false },
                        onPlaySongs = { songs, idx ->
                            viewModel.playSongList(songs, idx, false)
                        },
                        onOpenArtistName = { artistName ->
                            openArtistForSong(artistName)
                        }
                    )
                }

                // 100% Opaque Full-Screen Playlist Studio Manager
                AnimatedVisibility(
                    visible = playlistManagerOpen,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    PlaylistManagerScreen(
                        playlists = library.playlists,
                        allSongs = library.allSongs,
                        favoriteIds = library.favoriteIds,
                        onClose = { playlistManagerOpen = false },
                        onOpenPlaylistDetail = { activeDetail = it },
                        onPlayPlaylist = { songs ->
                            if (songs.isNotEmpty()) viewModel.playSongList(songs, 0, false)
                        },
                        onCreatePlaylist = { name -> viewModel.createPlaylist(name) },
                        onRenamePlaylist = viewModel::renamePlaylist,
                        onPickCover = { plId ->
                            coverPickerPlaylistId = plId
                            playlistCoverPickerLauncher.launch("image/*")
                        },
                        onAddBatchSongs = viewModel::addBatchSongsToPlaylist,
                        onSortPlaylist = viewModel::sortPlaylist,
                        onDuplicatePlaylist = viewModel::duplicatePlaylist,
                        onMergePlaylists = viewModel::mergePlaylists,
                        onDeletePlaylist = viewModel::deletePlaylist
                    )
                }

                // 100% Opaque Full-Screen Large Controls / Driving Accessibility Mode
                AnimatedVisibility(
                    visible = drivingModeOpen && playback.currentSong != null,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    val current = playback.currentSong
                    if (current != null) {
                        DrivingModeOverlay(
                            playback = playback,
                            isFavorite = current.id in library.favoriteIds,
                            onClose = { drivingModeOpen = false },
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onSkipPrevious = viewModel::skipToPrevious,
                            onSkipNext = viewModel::skipToNext,
                            onSeekByDeltaMs = viewModel::seekByDelta,
                            onSeekTo = viewModel::seekTo,
                            onToggleFavorite = { viewModel.toggleFavorite(current.id) }
                        )
                    }
                }

                // 100% Opaque Full-Screen Settings Overlay
                AnimatedVisibility(
                    visible = settingsScreenOpen,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    SettingsScreen(
                        settings = appSettings,
                        allFolders = allDeviceFolders,
                        hasYouTubeSession = downloadsState.hasYouTubeSession,
                        downloadHistoryCount = downloadHistoryCount,
                        deviceProfilesCount = deviceEqProfiles.size,
                        monoEnabled = eqState.monoEnabled,
                        vocalClarityEnabled = eqState.enabled && eqState.activePresetId == "VOCAL",
                        balanceLr = eqState.balanceLr,
                        hasActiveSong = playback.currentSong != null,
                        onClose = { settingsScreenOpen = false },
                        onToggleVolumeNormalization = viewModel::setVolumeNormalization,
                        onToggleKeepScreenOnWhilePlaying = viewModel::setKeepScreenOnWhilePlaying,
                        onToggleAutoSwitchDeviceEq = viewModel::setAutoSwitchDeviceEq,
                        onToggleResumeOnHeadsetConnect = viewModel::setResumeOnHeadsetConnect,
                        onToggleSmoothSleepFadeOut = viewModel::setSmoothSleepFadeOut,
                        onToggleSwipeRowGestures = viewModel::setSwipeRowGestures,
                        onSelectLyricsFontScale = viewModel::setLyricsFontScale,
                        onToggleHighContrastText = viewModel::setHighContrastText,
                        onToggleNightUltraDim = viewModel::setNightUltraDim,
                        onChangeNightUltraDimLevel = viewModel::setNightUltraDimLevel,
                        onToggleReduceVisualEffects = viewModel::setReduceVisualEffects,
                        onToggleHaptics = viewModel::setHapticsEnabled,
                        onToggleMonoAudio = viewModel::setMonoEnabled,
                        onToggleVocalClarity = viewModel::toggleVocalClarityBoost,
                        onChangeBalanceLr = viewModel::setBalanceLr,
                        onOpenDrivingMode = { drivingModeOpen = true },
                        onOpenEqualizer = { equalizerScreenOpen = true },
                        onSelectDefaultQuality = viewModel::setDefaultMp3Quality,
                        onToggleAutoLyrics = viewModel::setAutoDownloadLyrics,
                        onSelectPreferredLyricsLang = viewModel::setPreferredLyricsLanguage,
                        onOpenYouTubeLogin = { youTubeLoginOpen = true },
                        onDisconnectYouTube = viewModel::disconnectYouTubeSession,
                        onClearDownloadHistory = viewModel::clearDownloadHistory,
                        onToggleExcludedFolder = viewModel::toggleExcludedFolder,
                        onOpenWifiTransfer = { wifiTransferOpen = true },
                        onExportBackup = { exportBackupLauncher.launch("aura_music_backup.json") },
                        onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
                    )
                }

                // 100% Opaque Full-Screen Local Wi-Fi PC Transfer Overlay
                AnimatedVisibility(
                    visible = wifiTransferOpen,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    WifiTransferOverlay(
                        onClose = { wifiTransferOpen = false },
                        onLibraryUpdated = { viewModel.scanLibrary() },
                        onStatusMessage = viewModel::showUserMessage
                    )
                }

                // 100% Opaque Embedded YouTube Login WebView (optional for restricted songs)
                AnimatedVisibility(
                    visible = youTubeLoginOpen,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    YouTubeLoginOverlay(
                        onSessionSaved = {
                            viewModel.onYouTubeSessionSaved()
                            youTubeLoginOpen = false
                        },
                        onClose = { youTubeLoginOpen = false }
                    )
                }

                // 100% Opaque Full-Screen Studio Pro Audio Console
                AnimatedVisibility(
                    visible = equalizerScreenOpen,
                    enter = slideInVertically(initialOffsetY = { it }),
                    exit = slideOutVertically(targetOffsetY = { it })
                ) {
                    StudioEqualizerScreen(
                        eqState = eqState,
                        outputDevice = outputDevice,
                        hasLinkedDeviceProfile = outputDevice.deviceKey in deviceEqProfiles,
                        autoSwitchDeviceEq = appSettings.autoSwitchDeviceEq,
                        spectrumBars = spectrumBars,
                        rtaRunning = rtaRunning,
                        onClose = { equalizerScreenOpen = false },
                        onToggleEnabled = viewModel::setEqualizerEnabled,
                        onSaveDeviceProfile = viewModel::saveDeviceEqProfileForCurrentOutput,
                        onRemoveDeviceProfile = viewModel::removeDeviceEqProfileForCurrentOutput,
                        onSwitchAbSlot = viewModel::switchEqAbSlot,
                        onCopyAbSlot = viewModel::copyEqAbSlot,
                        onBandChanged = viewModel::setBandGainDb,
                        onPreampChanged = viewModel::setPreampDb,
                        onLimiterChanged = viewModel::setLimiterEnabled,
                        onCompressorChanged = viewModel::setCompressorMode,
                        onBassShelfChanged = viewModel::setBassShelfDb,
                        onTrebleShelfChanged = viewModel::setTrebleShelfDb,
                        onStereoWidthChanged = viewModel::setStereoWidth,
                        onBalanceChanged = viewModel::setBalanceLr,
                        onMonoChanged = viewModel::setMonoEnabled,
                        onCrossfadeChanged = viewModel::setCrossfadeSeconds,
                        onSkipSilenceChanged = viewModel::setSkipSilence,
                        onSelectStudioPreset = viewModel::applyStudioPreset,
                        onSelectCustomPreset = viewModel::applyCustomPreset,
                        onSaveCustomPreset = viewModel::saveCustomPreset,
                        onDeleteCustomPreset = viewModel::deleteCustomPreset,
                        onResetFlat = viewModel::resetEqFlat,
                        onStartRta = { viewModel.startRta() },
                        onStopRta = viewModel::stopRta
                    )
                }
            }

            // Subtle Opaque Toast Pill
            AnimatedVisibility(
                visible = toastMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White)
                        .padding(horizontal = 18.dp, vertical = 9.dp)
                ) {
                    Text(
                        text = toastMessage.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        color = Color(0xFF121212)
                    )
                }
            }

            // Modals & Bottom Sheets
            optionsSong?.let { song ->
                SongOptionsBottomSheet(
                    song = song,
                    isFavorite = song.id in library.favoriteIds,
                    onDismiss = { optionsSong = null },
                    onPlayNext = { viewModel.playNext(song) },
                    onAddToQueue = { viewModel.addToQueue(song) },
                    onToggleFavorite = { viewModel.toggleFavorite(song.id) },
                    onAddToPlaylist = { playlistPickerSong = song },
                    onEditTags = { tagEditorSong = song },
                    onGoToArtist = if (library.artists.any { it.name.equals(song.artist, ignoreCase = true) }) {
                        { openArtistForSong(song.artist) }
                    } else null,
                    onGoToAlbum = if (library.albums.any { it.id == song.albumId || it.title.equals(song.album, ignoreCase = true) }) {
                        { openAlbumForSong(song) }
                    } else null,
                    onDeleteSong = if (song.id > 0L) {
                        { requestDeleteSong(song) }
                    } else null,
                    onRemoveFromCurrentPlaylist = activeDetail?.userPlaylistId?.let { plId ->
                        { viewModel.removeSongFromPlaylist(plId, song.id) }
                    },
                    onShare = {
                        runCatching {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = song.mimeType.ifEmpty { "audio/*" }
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(song.contentUri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Compartir canción"))
                        }
                    }
                )
            }

            playlistPickerSong?.let { song ->
                PlaylistPickerDialog(
                    song = song,
                    playlists = library.playlists,
                    onSelectPlaylist = { plId -> viewModel.addSongToPlaylist(plId, song) },
                    onCreateNewWithSong = { name -> viewModel.createPlaylist(name, initialSongId = song.id) },
                    onDismiss = { playlistPickerSong = null }
                )
            }

            if (showCreatePlaylist) {
                CreatePlaylistDialog(
                    onCreate = { name -> viewModel.createPlaylist(name) },
                    onDismiss = { showCreatePlaylist = false }
                )
            }

            if (showQueueSheet) {
                QueueBottomSheet(
                    queue = playback.queue,
                    currentIndex = playback.currentIndex,
                    isPlaying = playback.isPlaying,
                    onJumpToIndex = viewModel::jumpToQueueIndex,
                    onMoveItem = viewModel::moveQueueItem,
                    onRemoveIndex = viewModel::removeFromQueue,
                    onClearQueue = viewModel::clearQueueExceptCurrent,
                    onSaveQueueAsPlaylist = viewModel::saveCurrentQueueAsPlaylist,
                    onDismiss = { showQueueSheet = false }
                )
            }

            if (showSleepTimerSheet) {
                SleepTimerBottomSheet(
                    timerState = playback.sleepTimer,
                    smoothFadeEnabled = appSettings.smoothSleepFadeOut,
                    onSelectMinutes = viewModel::setSleepTimerMinutes,
                    onSelectEndOfTrack = viewModel::setSleepTimerEndOfTrack,
                    onCancel = viewModel::cancelSleepTimer,
                    onDismiss = { showSleepTimerSheet = false }
                )
            }

            if (showBookmarksSheet) {
                playback.currentSong?.let { current ->
                    BookmarksBottomSheet(
                        song = current,
                        currentPositionMs = playback.positionMs,
                        bookmarks = playback.bookmarks,
                        onAddBookmark = viewModel::addBookmarkForCurrentSong,
                        onJumpToBookmark = viewModel::seekTo,
                        onRemoveBookmark = viewModel::removeBookmarkForCurrentSong,
                        onDismiss = { showBookmarksSheet = false }
                    )
                }
            }

            if (showSignalPathSheet) {
                playback.currentSong?.let { current ->
                    SignalPathBottomSheet(
                        song = current,
                        techInfo = playback.techInfo,
                        eqState = eqState,
                        outputDevice = outputDevice,
                        playbackSpeed = playback.playbackSpeed,
                        playbackPitch = playback.playbackPitch,
                        onOpenEqualizer = { equalizerScreenOpen = true },
                        onDismiss = { showSignalPathSheet = false }
                    )
                }
            }

            if (showSpeedPitchSheet) {
                SpeedAndPitchBottomSheet(
                    speed = playback.playbackSpeed,
                    pitch = playback.playbackPitch,
                    onApply = viewModel::setPlaybackSpeedAndPitch,
                    onDismiss = { showSpeedPitchSheet = false }
                )
            }

            tagEditorSong?.let { song ->
                val latestSong = library.allSongs.firstOrNull { it.id == song.id } ?: song
                TagEditorDialog(
                    song = latestSong,
                    onPickCoverImage = {
                        coverPickerSong = latestSong
                        coverPickerLauncher.launch("image/*")
                    },
                    onSave = { title, artist, album, year ->
                        viewModel.saveSongTagEdits(latestSong, title, artist, album, year)
                    },
                    onResetToOriginal = {
                        viewModel.resetSongTagOverrides(latestSong)
                    },
                    onDismiss = { tagEditorSong = null }
                )
            }

            detailBatchAddPlaylistId?.let { plId ->
                val targetPl = library.playlists.firstOrNull { it.id == plId }
                if (targetPl != null) {
                    MultiSongPickerBottomSheet(
                        playlistName = targetPl.name,
                        allSongs = library.allSongs,
                        existingSongIds = targetPl.songIds.toSet(),
                        favoriteIds = library.favoriteIds,
                        onConfirmAdd = { selectedIds ->
                            viewModel.addBatchSongsToPlaylist(targetPl.id, selectedIds)
                            detailBatchAddPlaylistId = null
                        },
                        onDismiss = { detailBatchAddPlaylistId = null }
                    )
                } else {
                    detailBatchAddPlaylistId = null
                }
            }

            // Non-interactive Night Ultra-Dim AMOLED Accessibility Filter
            if (appSettings.nightUltraDimEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = appSettings.nightUltraDimLevel.coerceIn(0.15f, 0.75f)))
                )
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
