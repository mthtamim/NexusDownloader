package com.mthtamim.nexusdownloader.services

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mthtamim.nexusdownloader.R

/**
 * Foreground download service (`dataSync` type, Phase 1 decision).
 *
 * Used ONLY while the user is looking at a download. Long downloads use
 * the UIDT WorkManager path (DownloadWorker) instead, because Android 15
 * caps `dataSync` foreground services at 6 hours per 24 hours and calls
 * [onTimeout] when the budget is exhausted.
 *
 * [onTimeout] only stops the service: no extra Room write is needed
 * there, because the repository already persists progress continuously.
 */
class DownloadForegroundService : Service() {

    companion object {
        const val NOTIFICATION_ID = 1001
        const val CHANNEL_ID = "nexus_downloads"

        fun start(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, DownloadForegroundService::class.java),
            )
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, DownloadForegroundService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = buildNotification()
        startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        return START_NOT_STICKY
    }

    /**
     * Android 15 calls this when the 6h/24h dataSync budget is spent.
     * Stop within seconds or the system kills the app — so just stop.
     * Downloads resume via WorkManager/UIDT; Room already has the
     * latest progress and the `.part` file is on disk.
     */
    // Service.onTimeout takes the startId (no-arg form does not exist).
    override fun onTimeout(startId: Int) {
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_download_active))
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setOngoing(true)
            .build()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_downloads),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }
}
