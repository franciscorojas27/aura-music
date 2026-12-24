package com.auramusic.player.playback

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.auramusic.player.AuraApplication
import com.auramusic.player.MainActivity
import com.auramusic.player.data.artwork.loadArtworkBitmap
import com.auramusic.player.data.model.AudioArtworkRequest
import com.auramusic.player.data.model.Song
import com.auramusic.player.widget.AuraLargeWidgetProvider
import com.auramusic.player.widget.AuraMusicWidgetProvider
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaLibraryService() {

    private var mediaLibrarySession: MediaLibrarySession? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var cachedWidgetSongKey: String? = null
    @Volatile private var cachedWidgetBitmap: Bitmap? = null

    override fun onCreate() {
        super.onCreate()

        val app = application as AuraApplication
        val audioAttributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(
                        arrayOf(
                            app.volumeNormalizerProcessor,
                            app.monoMixProcessor
                        )
                    )
                    .build()
            }
        }

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()

        if (player.audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
            app.audioFxController.attachToSession(player.audioSessionId)
        }

        app.audioFxController.bindServiceCallbacks(
            skipSilenceCallback = { skip ->
                mainHandler.post {
                    runCatching { player.skipSilenceEnabled = skip }
                }
            },
            monoCallback = { mono ->
                app.monoMixProcessor.monoEnabled = mono
            }
        )

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    app.audioFxController.attachToSession(audioSessionId)
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncQuickTileSnapshot(player)
                pushWidgetUpdate(player)
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncQuickTileSnapshot(player)
                pushWidgetUpdate(player)
            }
        })

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaLibrarySession = MediaLibrarySession.Builder(this, player, buildLibraryCallback(app))
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = mediaLibrarySession?.player
        when (intent?.action) {
            ACTION_WIDGET_PLAY_PAUSE -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.isPlaying) player.pause() else player.play()
                }
            }
            ACTION_WIDGET_NEXT -> {
                if (player != null && player.hasNextMediaItem()) {
                    player.seekToNextMediaItem()
                    player.play()
                }
            }
            ACTION_WIDGET_PREV -> {
                if (player != null && player.mediaItemCount > 0) {
                    if (player.currentPosition > 3_500L) {
                        player.seekTo(0L)
                    } else if (player.hasPreviousMediaItem()) {
                        player.seekToPreviousMediaItem()
                    }
                }
            }
            ACTION_WIDGET_TOGGLE_FAVORITE -> {
                val songId = player?.currentMediaItem?.mediaId?.toLongOrNull() ?: 0L
                val app = application as? AuraApplication
                if (songId > 0L && app != null && player != null) {
                    serviceScope.launch {
                        app.userLibraryStore.toggleFavorite(songId)
                        pushWidgetUpdate(player)
                    }
                }
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        val app = application as? AuraApplication
        app?.spectrumAnalyzer?.stop()
        app?.audioFxController?.apply {
            bindServiceCallbacks(null, null)
            release()
        }
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        hasActiveQueue = false
        lastKnownIsPlaying = false
        runCatching {
            TileService.requestListeningState(
                applicationContext,
                ComponentName(applicationContext, AuraQuickSettingsTileService::class.java)
            )
        }
        super.onDestroy()
    }

    private fun syncQuickTileSnapshot(player: Player) {
        hasActiveQueue = player.mediaItemCount > 0
        lastKnownIsPlaying = player.isPlaying
        lastKnownTitle = player.currentMediaItem?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() }
        runCatching {
            TileService.requestListeningState(
                applicationContext,
                ComponentName(applicationContext, AuraQuickSettingsTileService::class.java)
            )
        }
    }

    private fun hasAnyPlacedWidgets(): Boolean {
        return runCatching {
            val mgr = AppWidgetManager.getInstance(applicationContext)
            mgr.getAppWidgetIds(ComponentName(applicationContext, AuraMusicWidgetProvider::class.java)).isNotEmpty() ||
                mgr.getAppWidgetIds(ComponentName(applicationContext, AuraLargeWidgetProvider::class.java)).isNotEmpty()
        }.getOrDefault(false)
    }

    private fun pushWidgetUpdate(player: Player) {
        // Zero background work & zero disk JPEG decode if the user has no widgets placed on their home screen
        if (!hasAnyPlacedWidgets()) return

        val item = player.currentMediaItem
        val title = item?.mediaMetadata?.title?.toString().orEmpty().ifBlank { "Aura Music" }
        val artist = item?.mediaMetadata?.artist?.toString().orEmpty().ifBlank { "Toca para abrir tu biblioteca" }
        val album = item?.mediaMetadata?.albumTitle?.toString().orEmpty()
        val isPlaying = player.isPlaying
        val contentUri = item?.localConfiguration?.uri?.toString().orEmpty()
        val artUri = item?.mediaMetadata?.artworkUri?.toString().orEmpty()
        val songId = item?.mediaId?.toLongOrNull() ?: 0L
        val cacheKey = "${songId}_${contentUri}_$artUri"

        serviceScope.launch {
            val app = application as? AuraApplication
            val isFavorite = if (songId > 0L && app != null) {
                runCatching { songId in app.userLibraryStore.userDataFlow.first().favoriteSongIds }
                    .getOrDefault(false)
            } else {
                false
            }
            val bitmap = if (cacheKey == cachedWidgetSongKey && cachedWidgetBitmap != null) {
                cachedWidgetBitmap
            } else if (contentUri.isNotBlank() || artUri.isNotBlank()) {
                loadArtworkBitmap(
                    context = applicationContext,
                    request = AudioArtworkRequest(
                        songId = songId,
                        contentUri = contentUri,
                        albumArtUri = artUri,
                        albumId = -1L
                    ),
                    maxDimension = 256
                ).also {
                    cachedWidgetSongKey = cacheKey
                    cachedWidgetBitmap = it
                }
            } else {
                cachedWidgetSongKey = cacheKey
                cachedWidgetBitmap = null
                null
            }
            AuraMusicWidgetProvider.updateWidgetState(
                context = applicationContext,
                title = title,
                artist = artist,
                isPlaying = isPlaying,
                artwork = bitmap
            )
            AuraLargeWidgetProvider.updateWidgetState(
                context = applicationContext,
                title = title,
                artist = artist,
                album = album,
                isPlaying = isPlaying,
                isFavorite = isFavorite,
                artwork = bitmap
            )
        }
    }

    /**
     * MediaLibrarySession callback exposing clean browse trees for Android Auto.
     */
    private fun buildLibraryCallback(app: AuraApplication): MediaLibrarySession.Callback {
        return object : MediaLibrarySession.Callback {
            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val root = MediaItem.Builder()
                    .setMediaId(ROOT_ID)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("Aura Music")
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .build()
                    )
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(root, params))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch {
                    val result = runCatching {
                        val items = when {
                            parentId == ROOT_ID -> listOf(
                                browsableFolder(NODE_ALL_SONGS, "Todas las canciones"),
                                browsableFolder(NODE_FAVORITES, "Favoritas"),
                                browsableFolder(NODE_PLAYLISTS, "Listas")
                            )
                            parentId == NODE_ALL_SONGS -> {
                                app.musicRepository.scanDeviceMusic().take(200).map { it.toAutoMediaItem() }
                            }
                            parentId == NODE_FAVORITES -> {
                                val data = app.userLibraryStore.userDataFlow.first()
                                app.musicRepository.scanDeviceMusic()
                                    .filter { it.id in data.favoriteSongIds }
                                    .map { it.toAutoMediaItem() }
                            }
                            parentId == NODE_PLAYLISTS -> {
                                val data = app.userLibraryStore.userDataFlow.first()
                                data.playlists.map { pl ->
                                    browsableFolder("$NODE_PLAYLIST_PREFIX${pl.id}", pl.name)
                                }
                            }
                            parentId.startsWith(NODE_PLAYLIST_PREFIX) -> {
                                val plId = parentId.removePrefix(NODE_PLAYLIST_PREFIX)
                                val data = app.userLibraryStore.userDataFlow.first()
                                val playlist = data.playlists.firstOrNull { it.id == plId }
                                val byId = app.musicRepository.scanDeviceMusic().associateBy { it.id }
                                playlist?.songIds.orEmpty().mapNotNull { byId[it]?.toAutoMediaItem() }
                            }
                            else -> emptyList()
                        }
                        LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
                    }.getOrElse {
                        LibraryResult.ofItemList(ImmutableList.of(), params)
                    }
                    future.set(result)
                }
                return future
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                val future = SettableFuture.create<MutableList<MediaItem>>()
                serviceScope.launch {
                    val resolved = runCatching {
                        val allById = app.musicRepository.scanDeviceMusic().associateBy { it.id.toString() }
                        mediaItems.map { item ->
                            if (item.localConfiguration != null) {
                                item
                            } else {
                                allById[item.mediaId]?.toAutoMediaItem() ?: item
                            }
                        }.toMutableList()
                    }.getOrElse { mediaItems }
                    future.set(resolved)
                }
                return future
            }
        }
    }

    private fun browsableFolder(id: String, title: String): MediaItem {
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .build()
            )
            .build()
    }

    private fun Song.toAutoMediaItem(): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setIsBrowsable(false)
            .setIsPlayable(true)
        if (albumArtUri.isNotBlank()) {
            meta.setArtworkUri(Uri.parse(albumArtUri))
        }
        return MediaItem.Builder()
            .setMediaId(id.toString())
            .setUri(Uri.parse(contentUri))
            .setMediaMetadata(meta.build())
            .build()
    }

    companion object {
        const val ACTION_WIDGET_PLAY_PAUSE = "com.auramusic.player.ACTION_WIDGET_PLAY_PAUSE"
        const val ACTION_WIDGET_NEXT = "com.auramusic.player.ACTION_WIDGET_NEXT"
        const val ACTION_WIDGET_PREV = "com.auramusic.player.ACTION_WIDGET_PREV"
        const val ACTION_WIDGET_TOGGLE_FAVORITE = "com.auramusic.player.ACTION_WIDGET_TOGGLE_FAVORITE"

        @Volatile var hasActiveQueue: Boolean = false
        @Volatile var lastKnownIsPlaying: Boolean = false
        @Volatile var lastKnownTitle: String? = null

        private const val ROOT_ID = "aura_auto_root"
        private const val NODE_ALL_SONGS = "aura_auto_all"
        private const val NODE_FAVORITES = "aura_auto_favorites"
        private const val NODE_PLAYLISTS = "aura_auto_playlists"
        private const val NODE_PLAYLIST_PREFIX = "aura_auto_pl_"
    }
}
