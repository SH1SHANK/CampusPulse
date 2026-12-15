package com.nitclink.android.service.monitoring

import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import com.nitclink.android.NitcLinkApp
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.service.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NetworkMonitoringService : Service() {

    companion object {
        fun start(context: Context) {
            val intent = Intent(context, NetworkMonitoringService::class.java)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, NetworkMonitoringService::class.java)
            context.stopService(intent)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as NitcLinkApp
        val notification = app.notificationHelper.buildForegroundServiceNotification()
        startForeground(NotificationHelper.NOTIFICATION_ID_FOREGROUND, notification)

        app.logRepository.log(LogLevel.INFO, "Service Started", "Foreground monitoring service active")
        app.networkMonitor.startMonitoring()
    }

    override fun onDestroy() {
        super.onDestroy()
        val app = application as NitcLinkApp
        app.logRepository.log(LogLevel.INFO, "Service Stopped", "Foreground monitoring service stopped")
    }
}
