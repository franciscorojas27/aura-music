package com.auramusic.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import com.auramusic.player.MainActivity
import com.auramusic.player.R
import com.auramusic.player.playback.MusicPlaybackService

class AuraMusicWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val views = buildRemoteViews(
            context = context,
            title = lastTitle,
            artist = lastArtist,
            isPlaying = lastIsPlaying,
            artwork = lastArtwork
        )
        appWidgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        @Volatile private var lastTitle: String = "Aura Music"
        @Volatile private var lastArtist: String = "Toca para abrir tu biblioteca"
        @Volatile private var lastIsPlaying: Boolean = false
        @Volatile private var lastArtwork: Bitmap? = null

        fun updateWidgetState(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean,
            artwork: Bitmap?
        ) {
            lastTitle = title.ifBlank { "Aura Music" }
            lastArtist = artist.ifBlank { "Toca para abrir tu biblioteca" }
            lastIsPlaying = isPlaying
            lastArtwork = artwork

            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, AuraMusicWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            val views = buildRemoteViews(context, lastTitle, lastArtist, lastIsPlaying, lastArtwork)
            ids.forEach { manager.updateAppWidget(it, views) }
        }

        private fun buildRemoteViews(
            context: Context,
            title: String,
            artist: String,
            isPlaying: Boolean,
            artwork: Bitmap?
        ): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_aura_player)
            views.setTextViewText(R.id.widget_title, title)
            views.setTextViewText(R.id.widget_artist, artist)
            views.setImageViewResource(
                R.id.widget_btn_play_pause,
                if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            )
            if (artwork != null) {
                views.setImageViewBitmap(R.id.widget_artwork, artwork)
            } else {
                views.setImageViewResource(R.id.widget_artwork, R.mipmap.ic_launcher_round)
            }

            val openAppIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openAppPending = PendingIntent.getActivity(
                context,
                100,
                openAppIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_artwork, openAppPending)
            views.setOnClickPendingIntent(R.id.widget_text_area, openAppPending)

            views.setOnClickPendingIntent(
                R.id.widget_btn_prev,
                serviceActionPendingIntent(context, MusicPlaybackService.ACTION_WIDGET_PREV, 101)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_play_pause,
                serviceActionPendingIntent(context, MusicPlaybackService.ACTION_WIDGET_PLAY_PAUSE, 102)
            )
            views.setOnClickPendingIntent(
                R.id.widget_btn_next,
                serviceActionPendingIntent(context, MusicPlaybackService.ACTION_WIDGET_NEXT, 103)
            )
            return views
        }

        private fun serviceActionPendingIntent(
            context: Context,
            action: String,
            requestCode: Int
        ): PendingIntent {
            val intent = Intent(context, MusicPlaybackService::class.java).apply {
                this.action = action
            }
            return PendingIntent.getService(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }
    }
}
