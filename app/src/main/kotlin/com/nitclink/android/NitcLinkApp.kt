package com.nitclink.android

import android.app.Application
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.preferences.DiagnosticLogRepository
import com.nitclink.android.data.preferences.SettingsDataStore
import com.nitclink.android.data.repository.NitcLinkRepository
import com.nitclink.android.data.security.KeystoreManager
import com.nitclink.android.data.security.SecureCredentialStore
import com.nitclink.android.network.classifier.NetworkClassifier
import com.nitclink.android.network.monitor.NetworkMonitor
import com.nitclink.android.network.monitor.WifiInfoProvider
import com.nitclink.android.network.probe.NetworkProbe
import com.nitclink.android.portal.coordinator.LoginCoordinator
import com.nitclink.android.service.notification.NotificationHelper
import com.nitclink.android.worker.PeriodicConnectivityWorker

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class NitcLinkApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settingsDataStore: SettingsDataStore
        private set
    lateinit var logRepository: DiagnosticLogRepository
        private set
    lateinit var keystoreManager: KeystoreManager
        private set
    lateinit var credentialStore: SecureCredentialStore
        private set
    lateinit var networkProbe: NetworkProbe
        private set
    lateinit var wifiInfoProvider: WifiInfoProvider
        private set
    lateinit var networkClassifier: NetworkClassifier
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var loginCoordinator: LoginCoordinator
        private set
    lateinit var loginController: com.nitclink.android.portal.controller.LoginController
        private set
    lateinit var notificationHelper: NotificationHelper
        private set
    lateinit var repository: NitcLinkRepository
        private set

    override fun onCreate() {
        super.onCreate()

        // 1. Storage & Preferences
        settingsDataStore = SettingsDataStore(this)
        logRepository = DiagnosticLogRepository()

        // 2. Security
        keystoreManager = KeystoreManager()
        credentialStore = SecureCredentialStore(keystoreManager, settingsDataStore)

        // 3. Network Domain
        networkProbe = NetworkProbe()
        wifiInfoProvider = WifiInfoProvider(this)
        networkClassifier = NetworkClassifier()
        networkMonitor = NetworkMonitor(
            context = this,
            settingsDataStore = settingsDataStore,
            networkProbe = networkProbe,
            wifiInfoProvider = wifiInfoProvider,
            networkClassifier = networkClassifier,
            logRepository = logRepository
        )

        // 4. Portal Coordinator & Notifications
        notificationHelper = NotificationHelper(this).apply {
            createNotificationChannels()
        }

        loginCoordinator = LoginCoordinator(
            context = this,
            credentialStore = credentialStore,
            settingsDataStore = settingsDataStore,
            networkProbe = networkProbe,
            logRepository = logRepository,
            notificationHelper = notificationHelper
        )

        networkMonitor.onNetworkLostListener = { network ->
            loginCoordinator.onNetworkLost(network)
        }

        loginCoordinator.onLoginSuccessListener = {
            networkMonitor.refreshState()
        }

        // 5. Central App-Scoped Login Controller
        loginController = com.nitclink.android.portal.controller.LoginController(
            context = this,
            settingsDataStore = settingsDataStore,
            credentialStore = credentialStore,
            networkMonitor = networkMonitor,
            loginCoordinator = loginCoordinator,
            logRepository = logRepository,
            notificationHelper = notificationHelper
        )

        // 6. Unified Repository
        repository = NitcLinkRepository(
            settingsDataStore = settingsDataStore,
            credentialStore = credentialStore,
            networkMonitor = networkMonitor,
            loginCoordinator = loginCoordinator,
            loginController = loginController,
            logRepository = logRepository
        )

        // 7. Start Observability & Background Systems
        loginController.start()
        networkMonitor.startMonitoring()
        PeriodicConnectivityWorker.schedule(this)

        appScope.launch {
            val settings = settingsDataStore.appSettings.first()
            if (settings.foregroundMonitoringEnabled) {
                com.nitclink.android.service.monitoring.NetworkMonitoringService.start(this@NitcLinkApp)
            }
        }
    }
}
