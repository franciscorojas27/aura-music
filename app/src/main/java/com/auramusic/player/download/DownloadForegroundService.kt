package com.auramusic.player.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.auramusic.player.AuraApplication
import com.auramusic.player.MainActivity
import com.auramusic.player.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps MP3 downloads running reliably in the background (screen off or switched apps)
 * with a clean live progress notification and Cancel action.
 */
class DownloadForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var sessionCompletedCount = 0
    private var lastCompletedSnapshot = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as AuraApplication

        if (intent?.action == ACTION_CANCEL_ALL) {
            app.downloadManager.cancelAllActive()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val initialState = app.downloadManager.state.value
        lastCompletedSnapshot = initialState.completedCount
        startAsForeground(buildProgressNotification(initialState))

        if (observerJob?.isActive != true) {
            observerJob = scope.launch {
                var lastNotifWallMs = 0L
                var lastNotifiedTaskKey = ""
                app.downloadManager.state.collectLatest { state ->
                    if (state.completedCount > lastCompletedSnapshot) {
                        sessionCompletedCount += (state.completedCount - lastCompletedSnapshot)
                    }
                    lastCompletedSnapshot = state.completedCount

                    if (state.activeCount > 0) {
                        val running = state.tasks.firstOrNull { it.isActive }
                        val taskKey = "${running?.taskId}_${running?.status}_${state.activeCount}"
                        val now = System.currentTimeMillis()
                        // Throttle progress Binder IPC to SystemUI (max ~1.5 updates/sec unless stage changed)
                        if (taskKey != lastNotifiedTaskKey || now - lastNotifWallMs >= 650L) {
                            lastNotifiedTaskKey = taskKey
                            lastNotifWallMs = now
                            val nm = getSystemService(NotificationManager::class.java)
                            nm?.notify(NOTIFICATION_ID, buildProgressNotification(state))
                        }
                    } else {
                        val finishedCount = sessionCompletedCount
                        sessionCompletedCount = 0
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        if (finishedCount > 0) {
                            postCompletionNotification(finishedCount)
                        }
                        stopSelf()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        observerJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    private fun startAsForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildProgressNotification(state: DownloadsUiState): Notification {
        val runningTask = state.tasks.firstOrNull {
            it.status == DownloadStatus.DOWNLOADING ||
                it.status == DownloadStatus.CONVERTING ||
                it.status == DownloadStatus.SAVING
        } ?: state.tasks.firstOrNull { it.isActive }

        val title = runningTask?.title ?: "Descargando música"
        val progressInt = ((runningTask?.progress ?: 0f) * 100f).toInt().coerceIn(0, 100)
        val remainingText = if (state.activeCount > 1) " (${state.activeCount} pendientes)" else ""
        val subtitle = "${runningTask?.statusText ?: "Preparando..."}$remainingText"

        val openPending = PendingIntent.getActivity(
            this,
            201,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val cancelPending = PendingIntent.getService(
            this,
            202,
            Intent(this, DownloadForegroundService::class.java).apply {
                action = ACTION_CANCEL_ALL
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progressInt, runningTask == null || progressInt <= 2)
            .addAction(0, "Cancelar todo", cancelPending)
            .build()
    }

    private fun postCompletionNotification(count: Int) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val openPending = PendingIntent.getActivity(
            this,
            203,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val text = if (count == 1) {
            "1 canción guardada en tu biblioteca"
        } else {
            "$count canciones guardadas en tu biblioteca"
        }
        val notif = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle("Descarga completada")
            .setContentText(text)
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .build()
        nm.notify(SUMMARY_NOTIFICATION_ID, notif)
    }

    private fun ensureNotificationChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Descargas de música",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Progreso de descargas MP3 en segundo plano"
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "aura_downloads_channel"
        private const val NOTIFICATION_ID = 4201
        private const val SUMMARY_NOTIFICATION_ID = 4202
        private const val ACTION_CANCEL_ALL = "com.auramusic.player.ACTION_CANCEL_DOWNLOADS"

        fun start(context: Context) {
            runCatching {
                val intent = Intent(context, DownloadForegroundService::class.java)
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }
}
