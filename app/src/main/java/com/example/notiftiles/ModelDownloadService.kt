package com.example.notiftiles

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.content.pm.ServiceInfo

/**
 * Downloads the language model in the background, with a notification that shows the progress and a Cancel button.
 * It keeps going when you leave the app. A download that stops (no internet, phone off) carries on from where it stopped.
 */
class ModelDownloadService : Service() {

    companion object {
        private const val CHANNEL = "model_download"
        private const val NOTE_ID = 77
        private const val ACTION_CANCEL = "cancel"

        fun start(c: Context) {
            // v1.1.145: if the phone refuses the background service, the download still runs (the Settings screen shows its progress)
            try {
                c.startForegroundService(Intent(c, ModelDownloadService::class.java))
            } catch (_: Throwable) {
                LocalModel.download(c, { }) { }
            }
        }

        /** Stops the download from the Settings screen (the notification's Cancel button does the same). */
        fun cancel() { LocalModel.cancel() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            LocalModel.cancel()
            return START_NOT_STICKY
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Language model download", NotificationManager.IMPORTANCE_LOW))

        val cancelIntent = PendingIntent.getService(
            this, 0,
            Intent(this, ModelDownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE
        )

        fun note(text: String, pct: Int, ongoing: Boolean): Notification {
            val b = Notification.Builder(this, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle("NotifTiles language model")
                .setContentText(text)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
            if (ongoing) {
                b.setProgress(100, pct, pct == 0)
                @Suppress("DEPRECATION")
                b.addAction(Notification.Action.Builder(0, "Cancel", cancelIntent).build())
            }
            return b.build()
        }

        val first = note("Starting...", 0, true)
        startForeground(NOTE_ID, first, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (!LocalModel.isDownloading() || LocalModel.isStalled()) {
            LocalModel.download(this, { p -> nm.notify(NOTE_ID, note("$p% downloaded", p, true)) }) { err ->
                @Suppress("DEPRECATION")
                stopForeground(false)
                nm.notify(NOTE_ID, note(err ?: "Ready. The helper can use it now.", 100, false))
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }
}
