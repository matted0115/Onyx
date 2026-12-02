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
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.ai.GenerationCoordinator
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "OnyxGenService"
private const val CHANNEL_ACTIVE_ID = "onyx_active_generation"
private const val CHANNEL_DONE_ID = "onyx_completed_generation"
private const val NOTIFICATION_ACTIVE_ID = 4102
private const val NOTIFICATION_DONE_ID = 4103
private const val EXTRA_STATUS_TEXT = "extra_status_text"
private const val ACTION_STOP = "com.example.action.STOP_GEN_SERVICE"
private const val ACTION_CANCEL_ALL = "com.example.action.CANCEL_ALL_GENERATIONS"

/**
 * Battery-smart `dataSync` foreground service activated ONLY when the user leaves Onyx
 * while an AI request is actively streaming — never started while Onyx is in the foreground,
 * and torn down immediately the moment the request finishes or the user returns to Onyx.
 */
class GenerationForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannels(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL_ALL) {
            GenerationCoordinator.getInstance(applicationContext).cancelAllGenerations()
            shouldStayRunning.set(false)
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            isServiceActive.set(false)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        val status = intent?.getStringExtra(EXTRA_STATUS_TEXT)
            ?.takeIf { it.isNotBlank() }
            ?: "Finishing response in background…"

        // Always satisfy Android's startForegroundService() contract before checking stop flags.
        val enteredForeground = runCatching {
            startForeground(
                NOTIFICATION_ACTIVE_ID,
                buildActiveNotification(status),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
            true
        }.onFailure { e ->
            Log.w(TAG, "Unable to enter foreground service state: ${e.message}")
        }.getOrDefault(false)

        if (!enteredForeground) {
            isServiceActive.set(false)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        isServiceActive.set(true)

        if (intent?.action == ACTION_STOP || !shouldStayRunning.get()) {
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            isServiceActive.set(false)
            stopSelf(startId)
            return START_NOT_STICKY
        }

        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isServiceActive.set(false)
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    private fun buildActiveNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, GenerationForegroundService::class.java).apply {
            action = ACTION_CANCEL_ALL
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ACTIVE_ID)
            .setSmallIcon(R.drawable.ic_stat_onyx)
            .setContentTitle("Onyx · Running in background")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .build()
    }

    companion object {
        private val shouldStayRunning = AtomicBoolean(false)
        private val isServiceActive = AtomicBoolean(false)

        private fun ensureChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ACTIVE_ID) == null) {
                val activeChannel = NotificationChannel(
                    CHANNEL_ACTIVE_ID,
                    "Active background responses",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps in-flight Onyx responses alive only when you switch apps."
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                manager.createNotificationChannel(activeChannel)
            }
            if (manager.getNotificationChannel(CHANNEL_DONE_ID) == null) {
                val doneChannel = NotificationChannel(
                    CHANNEL_DONE_ID,
                    "Completed responses",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifies you once when a background response finishes."
                    setShowBadge(true)
                }
                manager.createNotificationChannel(doneChannel)
            }
        }

        fun startOrUpdate(context: Context, statusText: String) {
            shouldStayRunning.set(true)
            runCatching {
                val intent = Intent(context.applicationContext, GenerationForegroundService::class.java)
                    .putExtra(EXTRA_STATUS_TEXT, statusText)
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }.onFailure { e ->
                Log.w(TAG, "Could not start foreground service: ${e.message}")
            }
        }

        fun stop(context: Context) {
            shouldStayRunning.set(false)
            if (isServiceActive.get()) {
                runCatching {
                    context.applicationContext.stopService(
                        Intent(context.applicationContext, GenerationForegroundService::class.java)
                    )
                }
            }
        }

        fun postCompletionNotification(context: Context, title: String, preview: String) {
            runCatching {
                val appCtx = context.applicationContext
                ensureChannels(appCtx)
                val manager = appCtx.getSystemService(NotificationManager::class.java) ?: return
                val openIntent = Intent(appCtx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val contentIntent = PendingIntent.getActivity(
                    appCtx,
                    2,
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val notification = NotificationCompat.Builder(appCtx, CHANNEL_DONE_ID)
                    .setSmallIcon(R.drawable.ic_stat_onyx)
                    .setContentTitle(title.ifBlank { "Onyx · Response ready" })
                    .setContentText(preview.ifBlank { "Tap to view your completed reply." })
                    .setStyle(NotificationCompat.BigTextStyle().bigText(preview.take(260)))
                    .setAutoCancel(true)
                    .setContentIntent(contentIntent)
                    .build()
                manager.notify(NOTIFICATION_DONE_ID, notification)
            }
        }

        fun clearCompletionNotification(context: Context) {
            runCatching {
                val manager = context.applicationContext.getSystemService(NotificationManager::class.java)
                manager?.cancel(NOTIFICATION_DONE_ID)
            }
        }
    }
}
