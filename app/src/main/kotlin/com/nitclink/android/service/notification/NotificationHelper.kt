package com.nitclink.android.service.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.nitclink.android.MainActivity

class NotificationHelper(private val context: Context) {

    companion object {
        const val CHANNEL_PORTAL_ALERT = "nitc_portal_alert_channel"
        const val CHANNEL_STATUS = "nitc_status_channel"
        const val CHANNEL_MONITOR = "nitc_monitor_service_channel"

        const val NOTIFICATION_ID_PORTAL = 1001
        const val NOTIFICATION_ID_STATUS = 1002
        const val NOTIFICATION_ID_FOREGROUND = 1003
    }

    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val portalChannel = NotificationChannel(
                CHANNEL_PORTAL_ALERT,
                "Captive Portal Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Notifies when campus Wi-Fi authentication is required"
                enableVibration(true)
            }

            val statusChannel = NotificationChannel(
                CHANNEL_STATUS,
                "Connection Status",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Reports Wi-Fi authentication outcomes"
            }

            val monitorChannel = NotificationChannel(
                CHANNEL_MONITOR,
                "Background Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows active background Wi-Fi monitoring service status"
            }

            notificationManager.createNotificationChannel(portalChannel)
            notificationManager.createNotificationChannel(statusChannel)
            notificationManager.createNotificationChannel(monitorChannel)
        }
    }

    fun showLoginRequiredNotification(ssid: String?) {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("EXTRA_ACTION", "LOGIN")
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_PORTAL_ALERT)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("NITC Wi-Fi Login Required")
            .setContentText("Connected to ${ssid ?: "Campus Wi-Fi"}. Tap to authenticate.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(android.R.drawable.ic_menu_send, "Sign In Now", pendingIntent)
            .build()

        notificationManager.notify(NOTIFICATION_ID_PORTAL, notification)
    }

    fun showAuthSuccessNotification(ssid: String?) {
        val notification = NotificationCompat.Builder(context, CHANNEL_STATUS)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Connected to Internet")
            .setContentText("Authenticated on ${ssid ?: "NITC Wi-Fi"}.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()

        notificationManager.cancel(NOTIFICATION_ID_PORTAL)
        notificationManager.notify(NOTIFICATION_ID_STATUS, notification)
    }

    fun buildForegroundServiceNotification(): Notification {
        val intent = Intent(context, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("CampusPulse Active")
            .setContentText("Monitoring campus Wi-Fi connectivity")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }
}
