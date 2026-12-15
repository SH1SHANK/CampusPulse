package com.nitclink.android.portal.controller

import android.content.Context
import android.net.Network
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.model.UserCredentials
import com.nitclink.android.data.preferences.DiagnosticLogRepository
import com.nitclink.android.data.preferences.PersistedControllerState
import com.nitclink.android.data.preferences.SettingsDataStore
import com.nitclink.android.data.security.CredentialStore
import com.nitclink.android.network.monitor.NetworkMonitor
import com.nitclink.android.portal.coordinator.LoginCoordinator
import com.nitclink.android.portal.coordinator.LoginResult
import com.nitclink.android.service.notification.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.security.MessageDigest

data class NetworkFacts(
    val network: Network? = null,
    val hasWifi: Boolean = false,
    val isTargetNetwork: Boolean = false,
    val ssid: String? = null,
    val gateway: String? = null,
    val hasCaptivePortalCapability: Boolean = false,
    val isValidatedCapability: Boolean = false,
    val appleProbeSuccess: Boolean? = null,
    val isPortalReachable: Boolean? = null,
    val isDnsWorking: Boolean = true,
    val isUpstreamOutage: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class ControllerConfig(
    val maxLoginsPerHour: Int = 10,
    val maxDisconnectsPerHour: Int = 3,
    val autoLoginEnabled: Boolean = false,
    val minDisconnectCooldownMs: Long = 60_000L
)

sealed class ControllerDecision {
    data class DoNothing(val reason: String) : ControllerDecision()
    data class Healthy(val reason: String = "Internet access verified") : ControllerDecision()
    data class AttemptLogin(val reason: String) : ControllerDecision()
    data class DisconnectWedgedSession(val logoutId: String, val zone: String, val actionUrl: String) : ControllerDecision()
    data class WaitUpstreamOutage(val reason: String = "Campus upstream internet outage") : ControllerDecision()
    data class WaitDnsIssue(val reason: String = "Campus DNS resolution failing") : ControllerDecision()
    data class Blocked(val reason: String) : ControllerDecision()
    data class RequiresManualAction(val challenge: String) : ControllerDecision()
}

class LoginController(
    private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val credentialStore: CredentialStore,
    private val networkMonitor: NetworkMonitor,
    private val loginCoordinator: LoginCoordinator,
    private val logRepository: DiagnosticLogRepository,
    private val notificationHelper: NotificationHelper? = null,
    private val controllerScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private var observationJob: Job? = null

    companion object {
        fun hashCredentials(creds: UserCredentials?): String? {
            if (creds == null || !creds.isValid()) return null
            val raw = "${creds.username}:${creds.password}"
            val md = MessageDigest.getInstance("SHA-256")
            val digest = md.digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        fun decide(
            facts: NetworkFacts,
            persisted: PersistedControllerState,
            config: ControllerConfig,
            currentCredHash: String?,
            isManual: Boolean = false
        ): ControllerDecision {
            // 1. Manual user override: always permits login if on target Wi-Fi
            if (isManual) {
                if (!facts.hasWifi) return ControllerDecision.DoNothing("No Wi-Fi connected")
                if (!facts.isTargetNetwork) return ControllerDecision.DoNothing("Not a target campus network")
                return ControllerDecision.AttemptLogin("Manual user connect request")
            }

            // 2. Base connectivity prerequisites
            if (!facts.hasWifi) {
                return ControllerDecision.DoNothing("No Wi-Fi connection")
            }

            if (!facts.isTargetNetwork) {
                return ControllerDecision.DoNothing("Connected to non-campus network")
            }

            // 3. Never disrupt a working connection
            if (facts.isValidatedCapability || facts.appleProbeSuccess == true) {
                return ControllerDecision.Healthy("Internet access active and verified")
            }

            // 4. Account lockout prevention: Block repeated retries of rejected credentials
            if (persisted.isBlockedDueToRejection) {
                if (currentCredHash != null && currentCredHash == persisted.blockedCredentialHash) {
                    return ControllerDecision.Blocked(
                        "Portal rejected login credentials. Please update credentials in Settings or tap Connect Now."
                    )
                }
            }

            // 5. Action budget cap: Maximum 10 logins per hour
            if (persisted.hourlyLoginCount >= config.maxLoginsPerHour) {
                return ControllerDecision.Blocked(
                    "Hourly login limit reached (${persisted.hourlyLoginCount}/${config.maxLoginsPerHour}). Manual override available."
                )
            }

            // 6. Upstream outage handling
            if (facts.isUpstreamOutage) {
                return ControllerDecision.WaitUpstreamOutage("Campus upstream outage detected")
            }

            if (!facts.isDnsWorking) {
                return ControllerDecision.WaitDnsIssue("Campus DNS resolution failed")
            }

            // 7. Auto-login toggle check
            if (!config.autoLoginEnabled) {
                return ControllerDecision.DoNothing("Auto-login is disabled in Settings")
            }

            // 8. Confirmed captive portal state -> attempt login
            // Captive portal is accessed directly via IP (http://172.20.28.1:8002), so DNS is not required for login
            if (facts.hasCaptivePortalCapability || facts.appleProbeSuccess == false || facts.isPortalReachable == true) {
                return ControllerDecision.AttemptLogin("Captive portal detected and auto-login enabled")
            }

            return ControllerDecision.DoNothing("No action required")
        }

        fun canDisconnectWedged(
            persisted: PersistedControllerState,
            config: ControllerConfig,
            now: Long = System.currentTimeMillis()
        ): Boolean {
            if (persisted.hourlyDisconnectCount >= config.maxDisconnectsPerHour) return false
            if (now - persisted.lastWedgedDisconnectTimestamp < config.minDisconnectCooldownMs) return false
            return true
        }
    }

    fun start() {
        if (observationJob != null) return

        observationJob = controllerScope.launch {
            combine(
                networkMonitor.networkFacts,
                settingsDataStore.appSettings.map { it.autoLoginEnabled }.distinctUntilChanged()
            ) { facts, _ ->
                facts
            }.collectLatest { facts ->
                val settings = settingsDataStore.appSettings.first()
                val persisted = settingsDataStore.persistedState.first()
                handleNetworkFacts(facts, settings, persisted)
            }
        }
    }

    fun stop() {
        observationJob?.cancel()
        observationJob = null
    }

    private suspend fun handleNetworkFacts(
        facts: NetworkFacts,
        settings: com.nitclink.android.data.model.AppSettings,
        persisted: PersistedControllerState
    ) {
        val creds = credentialStore.getCredentials()
        val credHash = hashCredentials(creds)
        val config = ControllerConfig(
            maxLoginsPerHour = 10,
            maxDisconnectsPerHour = 3,
            autoLoginEnabled = settings.autoLoginEnabled
        )

        val decision = decide(facts, persisted, config, credHash, isManual = false)

        when (decision) {
            is ControllerDecision.Healthy -> {
                // Connection is good, nothing to do
            }

            is ControllerDecision.AttemptLogin -> {
                logRepository.log(
                    LogLevel.INFO,
                    "Controller Action: Login",
                    "Reason: ${decision.reason} on SSID: ${facts.ssid}"
                )
                executePipeline(facts.network, isManual = false)
            }

            is ControllerDecision.Blocked -> {
                logRepository.log(
                    LogLevel.WARNING,
                    "Controller Action: Blocked",
                    decision.reason
                )
                if (settings.autoLoginEnabled) {
                    notificationHelper?.showLoginRequiredNotification(facts.ssid ?: "NITC Wi-Fi")
                }
            }

            is ControllerDecision.WaitUpstreamOutage -> {
                logRepository.log(
                    LogLevel.WARNING,
                    "Controller Action: Upstream Outage",
                    decision.reason
                )
            }

            is ControllerDecision.WaitDnsIssue -> {
                logRepository.log(
                    LogLevel.WARNING,
                    "Controller Action: DNS Issue",
                    decision.reason
                )
            }

            is ControllerDecision.DoNothing -> {
                // If auto-login is disabled and captive portal is present, show notification
                if (!settings.autoLoginEnabled && facts.hasCaptivePortalCapability && facts.isTargetNetwork) {
                    notificationHelper?.showLoginRequiredNotification(facts.ssid ?: "NITC Wi-Fi")
                }
            }

            else -> {}
        }
    }

    fun triggerManualLogin() {
        controllerScope.launch {
            val facts = networkMonitor.networkFacts.value
            logRepository.log(LogLevel.INFO, "Manual Login Triggered", "User initiated connect action")
            executePipeline(facts.network, isManual = true)
        }
    }

    suspend fun onPeriodicCheck() {
        val facts = networkMonitor.networkFacts.value
        val settings = settingsDataStore.appSettings.first()
        val persisted = settingsDataStore.persistedState.first()
        val creds = credentialStore.getCredentials()
        val credHash = hashCredentials(creds)
        val config = ControllerConfig(
            maxLoginsPerHour = 10,
            maxDisconnectsPerHour = 3,
            autoLoginEnabled = settings.autoLoginEnabled
        )

        val decision = decide(facts, persisted, config, credHash, isManual = false)
        if (decision is ControllerDecision.AttemptLogin) {
            logRepository.log(LogLevel.INFO, "Periodic Check Action", "Executing scheduled login: ${decision.reason}")
            executePipeline(facts.network, isManual = false)
        }
    }

    private suspend fun executePipeline(network: Network?, isManual: Boolean) {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
        val targetNetwork = network
            ?: networkMonitor.activeNetwork
            ?: cm.activeNetwork?.takeIf {
                cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            ?: cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            }
        val result = loginCoordinator.executeLogin(targetNetwork, isManual)

        when (result) {
            is LoginResult.Success -> {
                settingsDataStore.clearRejectionBlock()
            }
            is LoginResult.Rejected -> {
                val creds = credentialStore.getCredentials()
                val hash = hashCredentials(creds)
                if (hash != null) {
                    settingsDataStore.recordRejection(hash)
                }
            }
            else -> {}
        }
    }
}
