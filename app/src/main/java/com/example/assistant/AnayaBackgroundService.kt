package com.example.assistant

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User-enabled foreground service that keeps Anaya ready in the background with a
 * persistent notification offering one-tap Open, Floating Bubble toggle, and Stop.
 */
class AnayaBackgroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                _isRunning.value = false
                setBackgroundPref(this, false)
                HubAccessibilityService.setFloatingBubbleEnabled(this, false)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_BUBBLE -> {
                val next = !HubAccessibilityService.isFloatingBubbleEnabled(this)
                HubAccessibilityService.setFloatingBubbleEnabled(this, next)
                refreshNotification()
                return START_STICKY
            }
            else -> {
                val notification = buildNotification()
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                    _isRunning.value = true
                    setBackgroundPref(this, true)
                }.onFailure {
                    _isRunning.value = false
                    stopSelf()
                    return START_NOT_STICKY
                }
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        _isRunning.value = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Anaya AI Background Assistant",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps Anaya AI ready in the background for voice and screen control"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun refreshNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            101,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleBubbleIntent = Intent(this, AnayaBackgroundService::class.java).apply {
            action = ACTION_TOGGLE_BUBBLE
        }
        val toggleBubblePending = PendingIntent.getService(
            this,
            102,
            toggleBubbleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, AnayaBackgroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            103,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bubbleOn = HubAccessibilityService.isFloatingBubbleEnabled(this)
        val screenReady = HubAccessibilityService.isEnabled(this)
        val contentText = when {
            screenReady && bubbleOn -> "Ready • Screen control & floating bubble active"
            screenReady -> "Ready • Screen control active in background"
            else -> "Ready in background • Tap to ask Anaya AI"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_anaya_notif)
            .setContentTitle("Anaya AI is active")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, "Open", openPending)
            .addAction(0, if (bubbleOn) "Hide Bubble" else "Bubble", toggleBubblePending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "anaya_bg_assistant"
        private const val NOTIFICATION_ID = 4027
        private const val PREFS_NAME = "anaya_bg_prefs"
        private const val KEY_BG_ENABLED = "bg_enabled"

        const val ACTION_START = "com.example.assistant.ACTION_START"
        const val ACTION_STOP = "com.example.assistant.ACTION_STOP"
        const val ACTION_TOGGLE_BUBBLE = "com.example.assistant.ACTION_TOGGLE_BUBBLE"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun isPrefEnabled(context: Context): Boolean =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_BG_ENABLED, false)

        private fun setBackgroundPref(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_BG_ENABLED, enabled)
                .apply()
        }

        fun start(context: Context) {
            setBackgroundPref(context, true)
            val intent = Intent(context, AnayaBackgroundService::class.java).apply {
                action = ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            setBackgroundPref(context, false)
            _isRunning.value = false
            val intent = Intent(context, AnayaBackgroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }
        }
    }
}
