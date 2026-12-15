package com.nitclink.android.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nitclink.android.NitcLinkApp
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.model.NetworkState
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

class PeriodicConnectivityWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        private const val UNIQUE_WORK_NAME = "nitc_connectivity_periodic_worker"

        fun schedule(context: Context) {
            val workRequest = PeriodicWorkRequestBuilder<PeriodicConnectivityWorker>(
                15, TimeUnit.MINUTES,
                5, TimeUnit.MINUTES // Flex interval
            ).build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }

    override suspend fun doWork(): Result {
        val app = applicationContext as? NitcLinkApp ?: return Result.failure()
        val settings = app.settingsDataStore.appSettings.first()
        val currentState = app.networkMonitor.connectionState.value.state

        if (settings.autoPauseOffCampus &&
            (currentState == NetworkState.NO_WIFI || currentState == NetworkState.NON_TARGET_WIFI)) {
            return Result.success()
        }

        app.logRepository.log(LogLevel.INFO, "WorkManager Triggered", "Executing periodic recovery check via LoginController")
        app.loginController.onPeriodicCheck()
        return Result.success()
    }
}
