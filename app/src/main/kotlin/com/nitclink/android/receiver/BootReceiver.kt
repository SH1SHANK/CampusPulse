package com.nitclink.android.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nitclink.android.NitcLinkApp
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.service.monitoring.NetworkMonitoringService
import com.nitclink.android.worker.PeriodicConnectivityWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val app = context.applicationContext as? NitcLinkApp ?: return
        app.logRepository.log(LogLevel.INFO, "Boot Completed", "Received action: $action, restoring background monitors")

        // Reschedule WorkManager periodic worker
        PeriodicConnectivityWorker.schedule(context)

        // If user enabled foreground monitoring, restore the service
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                val settings = app.settingsDataStore.appSettings.first()
                if (settings.foregroundMonitoringEnabled) {
                    NetworkMonitoringService.start(context)
                }
            } catch (e: Exception) {
                app.logRepository.log(LogLevel.ERROR, "Boot Restore Failed", e.message ?: "Unknown error")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
