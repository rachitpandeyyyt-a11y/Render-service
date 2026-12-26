package com.example

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.tim.basevpn.vpn.api.VpnLibraryConfig
import com.tim.basevpn.vpn.api.VpnLogger
import com.tim.basevpn.vpn.api.VpnNotificationFactory
import com.tim.basevpn.vpn.api.VpnNotificationManager
import com.tim.basevpn.vpn.api.VpnNotificationState
import com.tim.basevpn.vpn.api.VpnStopCommand
import com.tim.basevpn.vpn.api.VpnWarmBindingPolicy
import com.tim.basevpn.vpn.api.initializeVpnLibrary
import com.tim.openvpn.OpenVpnProtocol

class RojKitApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) return
        try {
            initializeVpnLibrary(
                VpnLibraryConfig.fromDescriptor(
                    descriptor = OpenVpnProtocol.descriptor,
                    vpnLogger = VpnLogger.androidLogcat("RojKitVPN"),
                    notificationFactory = RojKitVpnNotificationFactory(),
                    warmBindingPolicy = VpnWarmBindingPolicy.Disabled
                )
            )
        } catch (_: Throwable) {
            // Ignored during non-native JVM unit test harnesses
        }
    }
}

private class RojKitVpnNotificationFactory : VpnNotificationFactory {
    override fun create(service: Service, stopCommand: VpnStopCommand): VpnNotificationManager {
        return RojKitVpnNotificationManager(service)
    }
}

private class RojKitVpnNotificationManager(
    private val service: Service
) : VpnNotificationManager {

    private val systemManager = service.getSystemService(NotificationManager::class.java)

    @Volatile
    private var channelCreated = false
    private val channelId = "rojkit_vpn_channel"
    private val notificationId = 1042

    override fun startNotification() {
        ensureChannelExists()
        service.startForeground(notificationId, buildNotification("Preparing secure shield..."))
    }

    override fun updateNotification(notification: Notification) {
        ensureChannelExists()
        systemManager?.notify(notificationId, notification)
    }

    override fun updateNotificationForState(state: VpnNotificationState) {
        ensureChannelExists()
        val text = when (state) {
            VpnNotificationState.IDLE -> "RojKit Shield ready"
            VpnNotificationState.CONNECTING -> "Establishing encrypted connection..."
            VpnNotificationState.CONNECTED -> "Protected • Traffic encrypted"
            VpnNotificationState.DISCONNECTING -> "Disconnecting shield..."
        }
        systemManager?.notify(notificationId, buildNotification(text))
    }

    override fun stopNotification() {
        ServiceCompat.stopForeground(service, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun ensureChannelExists() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || channelCreated) return
        synchronized(this) {
            if (channelCreated) return
            val channel = NotificationChannel(
                channelId,
                "RojKit Shield",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active encrypted connection status"
                setShowBadge(false)
                setSound(null, null)
                enableVibration(false)
                enableLights(false)
            }
            systemManager?.createNotificationChannel(channel)
            channelCreated = true
        }
    }

    private fun buildNotification(statusText: String): Notification {
        val openIntent = Intent(service, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingOpen = PendingIntent.getActivity(
            service,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(service, channelId)
            .setContentTitle("RojKit VPN")
            .setContentText(statusText)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(pendingOpen)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(false)
            .build()
    }
}
