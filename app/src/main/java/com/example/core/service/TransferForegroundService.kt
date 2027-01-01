package com.example.core.service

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
import com.example.MainActivity
import com.example.R

/**
 * Play-Policy-compliant dataSync foreground service keeping active LAN transfers alive
 * with live progress, Pause/Resume, and Cancel actions inside the notification.
 */
class TransferForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> {
                TransferController.pauseAll()
                val title = lastTitle.ifBlank { "kiraDrop transfer paused" }
                showForeground(buildNotification(title, "Paused — tap Resume to continue", lastProgress, paused = true))
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                TransferController.resumeAll()
                val title = lastTitle.ifBlank { "kiraDrop transfer resumed" }
                showForeground(buildNotification(title, "Resuming transfer…", lastProgress, paused = false))
                return START_NOT_STICKY
            }
            ACTION_CANCEL -> {
                TransferController.cancelAll()
                running = false
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                running = false
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE, null -> {
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "kiraDrop transfer in progress"
                val detail = intent?.getStringExtra(EXTRA_DETAIL) ?: "Keeping transfer active in background…"
                val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
                val paused = intent?.getBooleanExtra(EXTRA_PAUSED, false) ?: false
                lastTitle = title
                lastProgress = progress
                showForeground(buildNotification(title, detail, progress, paused = paused))
            }
        }
        return START_NOT_STICKY
    }

    private fun showForeground(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            }.onFailure {
                startForeground(NOTIFICATION_ID, notification)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
    }

    private fun buildNotification(
        title: String,
        detail: String,
        progress: Int,
        paused: Boolean,
    ): Notification {
        val piFlags = PendingIntent.FLAG_UPDATE_CURRENT or
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(this, 100, openIntent, piFlags)

        val toggleActionIntent = Intent(this, TransferForegroundService::class.java).apply {
            action = if (paused) ACTION_RESUME else ACTION_PAUSE
        }
        val togglePending = PendingIntent.getService(this, 101, toggleActionIntent, piFlags)

        val cancelIntent = Intent(this, TransferForegroundService::class.java).apply {
            action = ACTION_CANCEL
        }
        val cancelPending = PendingIntent.getService(this, 102, cancelIntent, piFlags)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kiradrop)
            .setContentTitle(title)
            .setContentText(detail)
            .setContentIntent(contentPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(
                if (paused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (paused) "Resume" else "Pause",
                togglePending,
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                cancelPending,
            )
            .apply {
                if (progress in 0..100) {
                    setProgress(100, progress, false)
                } else {
                    setProgress(0, 0, true)
                }
            }
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "kiradrop_transfers"
        private const val NOTIFICATION_ID = 53317
        private const val ACTION_UPDATE = "com.emptysol.kiradrop.action.TRANSFER_UPDATE"
        private const val ACTION_PAUSE = "com.emptysol.kiradrop.action.TRANSFER_PAUSE"
        private const val ACTION_RESUME = "com.emptysol.kiradrop.action.TRANSFER_RESUME"
        private const val ACTION_CANCEL = "com.emptysol.kiradrop.action.TRANSFER_CANCEL"
        private const val ACTION_STOP = "com.emptysol.kiradrop.action.TRANSFER_STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_DETAIL = "extra_detail"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val EXTRA_PAUSED = "extra_paused"

        @Volatile
        private var lastUpdateMs = 0L

        @Volatile
        private var running = false

        @Volatile
        private var lastTitle = ""

        @Volatile
        private var lastProgress = -1

        fun update(
            context: Context,
            title: String,
            detail: String,
            progressPercent: Int,
            paused: Boolean = false,
        ) {
            val now = System.currentTimeMillis()
            if (running && !paused && progressPercent in 1..99 && now - lastUpdateMs < 350L) return
            lastUpdateMs = now
            running = true
            runCatching {
                ensureChannel(context)
                val intent = Intent(context, TransferForegroundService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_DETAIL, detail)
                    putExtra(EXTRA_PROGRESS, progressPercent)
                    putExtra(EXTRA_PAUSED, paused)
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            if (!running) return
            running = false
            runCatching {
                val intent = Intent(context, TransferForegroundService::class.java).apply {
                    action = ACTION_STOP
                }
                context.startService(intent)
            }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val mgr = context.getSystemService(NotificationManager::class.java) ?: return
                if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                    mgr.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            "Active Transfers",
                            NotificationManager.IMPORTANCE_LOW,
                        ).apply {
                            description = "Shows progress with Pause and Cancel controls during active transfers."
                            setShowBadge(false)
                        },
                    )
                }
            }
        }
    }
}
