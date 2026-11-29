package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

private const val TAG = "GenForegroundService"

class GenerationForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val activeCount = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 1) ?: 1
                val threadTitle = intent?.getStringExtra(EXTRA_THREAD_TITLE).orEmpty()
                val statusLabel = intent?.getStringExtra(EXTRA_STATUS_LABEL) ?: "Generating response…"
                val notification = buildProgressNotification(
                    activeCount = activeCount,
                    threadTitle = threadTitle,
                    statusLabel = statusLabel
                )
                try {
                    startForeground(
                        NOTIFICATION_ID_PROGRESS,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Unable to promote foreground service", e)
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun buildProgressNotification(
        activeCount: Int,
        threadTitle: String,
        statusLabel: String
    ): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (activeCount > 1) {
            "Onyx • $activeCount active generations"
        } else if (threadTitle.isNotBlank()) {
            "Onyx • $threadTitle"
        } else {
            "Onyx • Processing"
        }

        return NotificationCompat.Builder(this, CHANNEL_GENERATION)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(statusLabel)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(0, 0, true)
            .setContentIntent(pendingIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val CHANNEL_GENERATION = "onyx_bg_generation"
        const val CHANNEL_COMPLETE = "onyx_bg_complete"
        private const val NOTIFICATION_ID_PROGRESS = 4101
        private const val ACTION_UPDATE = "com.example.action.UPDATE_GENERATION"
        private const val ACTION_STOP = "com.example.action.STOP_GENERATION"
        private const val EXTRA_ACTIVE_COUNT = "extra_active_count"
        private const val EXTRA_THREAD_TITLE = "extra_thread_title"
        private const val EXTRA_STATUS_LABEL = "extra_status_label"

        fun ensureNotificationChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val progressChannel = NotificationChannel(
                CHANNEL_GENERATION,
                context.getString(R.string.notif_channel_generation_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_generation_desc)
                setShowBadge(false)
            }

            val completeChannel = NotificationChannel(
                CHANNEL_COMPLETE,
                context.getString(R.string.notif_channel_complete_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_channel_complete_desc)
            }

            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(completeChannel)
        }

        @Volatile
        private var isServiceRunning: Boolean = false

        fun startOrUpdate(
            context: Context,
            activeCount: Int,
            threadTitle: String,
            statusLabel: String
        ) {
            ensureNotificationChannels(context)
            val intent = Intent(context, GenerationForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_ACTIVE_COUNT, activeCount)
                putExtra(EXTRA_THREAD_TITLE, threadTitle)
                putExtra(EXTRA_STATUS_LABEL, statusLabel)
            }
            try {
                context.startForegroundService(intent)
                isServiceRunning = true
            } catch (e: Exception) {
                Log.w(TAG, "Foreground service start deferred: ${e.message}")
            }
        }

        fun stop(context: Context) {
            if (!isServiceRunning) return
            isServiceRunning = false
            try {
                context.stopService(Intent(context, GenerationForegroundService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Foreground service stop ignored: ${e.message}")
            }
        }

        fun notifyCompleted(context: Context, threadId: String, threadTitle: String, preview: String) {
            ensureNotificationChannels(context)
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra("open_thread_id", threadId)
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                threadId.hashCode(),
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETE)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(threadTitle.ifBlank { "Onyx response ready" })
                .setContentText(preview.take(140))
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()

            try {
                nm.notify(threadId.hashCode(), notification)
            } catch (e: SecurityException) {
                Log.d(TAG, "Notification permission not granted; skipping completion alert.")
            }
        }
    }
}
