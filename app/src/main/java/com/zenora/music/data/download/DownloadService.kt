/*
 * ZENORA — GPL-3.0
 * Foreground wrapper around the download queue. It does not move bytes; it
 * posts the progress notification and keeps the process from being frozen
 * while the manager works.
 */
package com.zenora.music.data.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.zenora.music.MainActivity
import com.zenora.music.R
import com.zenora.music.data.local.entity.DownloadEntity
import com.zenora.music.domain.download.DownloadState
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@AndroidEntryPoint
class DownloadService : Service() {

    @Inject
    lateinit var manager: DownloadManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForeground(buildNotification(active = null, count = 0))
        scope.launch {
            // The service starts right after the row is queued, but the state
            // flow can lag. If no row becomes active shortly (a one-byte track
            // or a failed resolve), stop instead of leaving a stuck
            // "Preparing…" notification on screen until the app is killed.
            val hasWork = withTimeoutOrNull(START_GRACE_MS) {
                manager.downloads
                    .map { rows -> rows.any { it.state.isActive } }
                    .first { it }
            } ?: false
            if (!hasWork) {
                stopSelf()
                return@launch
            }
            manager.downloads
                .map { rows -> rows.filter { it.state.isActive } }
                .collect { active ->
                    if (active.isEmpty()) {
                        ServiceCompat.stopForeground(
                            this@DownloadService,
                            ServiceCompat.STOP_FOREGROUND_REMOVE
                        )
                        stopSelf()
                    } else {
                        notify(buildNotification(active.first(), active.size))
                    }
                }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun startInForeground(notification: Notification) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        )
    }

    private fun notify(notification: Notification) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildNotification(active: DownloadEntity?, count: Int): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentTitle(if (count > 1) "Downloading $count tracks" else "Downloading track")

        if (active == null || active.state != DownloadState.RUNNING) {
            builder.setContentText("Preparing…").setProgress(0, 0, true)
        } else if (active.totalBytes > 0L) {
            val percent = ((active.bytes * 100) / active.totalBytes).toInt().coerceIn(0, 100)
            builder.setContentText("$percent%").setProgress(100, percent, false)
        } else {
            builder.setContentText("Downloading…").setProgress(0, 0, true)
        }
        return builder.build()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Offline downloads"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private companion object {
        const val START_GRACE_MS = 5_000L
        const val CHANNEL_ID = "zenora_downloads"
        const val NOTIFICATION_ID = 4102
    }
}
