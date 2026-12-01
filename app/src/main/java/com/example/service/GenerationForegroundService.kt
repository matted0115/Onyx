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
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "OnyxGenService"
private const val CHANNEL_ID = "onyx_active_generation"
private const val NOTIFICATION_ID = 4102
private const val EXTRA_STATUS_TEXT = "extra_status_text"
private const val ACTION_STOP = "com.example.action.STOP_GEN_SERVICE"

/**
 * Battery-conscious dataSync foreground service that runs ONLY while an active AI network
 * request is in flight so switching apps does not interrupt generation.
 *
 * Crash-safe lifecycle contract:
 * - Android 12–16 throws ForegroundServiceDidNotStartInTimeException if startForegroundService()
 *   is followed by stopService() before onStartCommand() invokes startForeground().
 * - Therefore onStartCommand() ALWAYS enters foreground state first, then immediately stops
 *   itself cleanly if [shouldStayRunning] has already been cleared while the start intent was queued.
 */
class GenerationForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val status = intent?.getStringExtra(EXTRA_STATUS_TEXT)
            ?.takeIf { it.isNotBlank() }
            ?: "Finishing response in background…"

        // Always satisfy Android's startForegroundService() contract before checking stop flags.
        val enteredForeground = runCatching {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(status),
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

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active AI responses",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps active Onyx responses running smoothly if you switch apps."
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_onyx)
            .setContentTitle("Onyx")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(contentIntent)
            .build()
    }

    companion object {
        private val shouldStayRunning = AtomicBoolean(false)
        private val isServiceActive = AtomicBoolean(false)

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
            // Only call stopService() once startForeground() has already executed.
            // If startForegroundService() is still queued, onStartCommand() will fulfill
            // startForeground() and immediately stopSelf() without triggering a system crash.
            if (isServiceActive.get()) {
                runCatching {
                    context.applicationContext.stopService(
                        Intent(context.applicationContext, GenerationForegroundService::class.java)
                    )
                }
            }
        }
    }
}
