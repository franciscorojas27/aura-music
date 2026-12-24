package com.auramusic.player.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.auramusic.player.MainActivity

/**
 * One UI 7 / Android 15 Quick Settings Tile ("Aura").
 * - Zero background CPU/battery when not listening.
 * - If a queue is active in MusicPlaybackService, toggles Play/Pause instantly without opening UI.
 * - If cold/idle, opens Aura and resumes or starts playback cleanly.
 */
class AuraQuickSettingsTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTileVisual()
    }

    override fun onClick() {
        super.onClick()
        if (MusicPlaybackService.hasActiveQueue) {
            val toggleIntent = Intent(this, MusicPlaybackService::class.java).apply {
                action = MusicPlaybackService.ACTION_WIDGET_PLAY_PAUSE
            }
            runCatching {
                startService(toggleIntent)
            }.onFailure {
                launchAppToResume()
            }
            refreshTileVisual(optimisticFlip = true)
        } else {
            launchAppToResume()
        }
    }

    private fun launchAppToResume() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = MainActivity.ACTION_SHORTCUT_PLAY_RESUME
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pi = PendingIntent.getActivity(
                this,
                4001,
                intent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refreshTileVisual(optimisticFlip: Boolean = false) {
        val tile = qsTile ?: return
        val isPlaying = if (optimisticFlip) {
            !MusicPlaybackService.lastKnownIsPlaying
        } else {
            MusicPlaybackService.lastKnownIsPlaying
        }
        val trackTitle = MusicPlaybackService.lastKnownTitle

        tile.state = if (isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = "Aura"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isPlaying && !trackTitle.isNullOrBlank() -> trackTitle
                isPlaying -> "Reproduciendo"
                !trackTitle.isNullOrBlank() -> trackTitle
                else -> "Reanudar música"
            }
        }
        tile.updateTile()
    }
}
