package com.nitclink.android.portal.coordinator

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.preferences.DiagnosticLogRepository
import com.nitclink.android.data.preferences.SettingsDataStore
import com.nitclink.android.data.security.CredentialStore
import com.nitclink.android.network.probe.NetworkProbe
import com.nitclink.android.portal.client.PortalHttpClient
import com.nitclink.android.portal.client.PortalSessionState
import com.nitclink.android.portal.client.PortalSubmitResult
import com.nitclink.android.portal.controller.ControllerConfig
import com.nitclink.android.portal.controller.LoginController
import com.nitclink.android.service.notification.NotificationHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class LoginCoordinator(
    private val context: Context,
    private val credentialStore: CredentialStore,
    private val settingsDataStore: SettingsDataStore,
    private val networkProbe: NetworkProbe,
    private val logRepository: DiagnosticLogRepository,
    private val notificationHelper: NotificationHelper? = null,
    private val portalHttpClient: PortalHttpClient = PortalHttpClient(),
    private val coordinatorScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val mutex = Mutex()
    private var activeJob: Job? = null
    private var activeNetwork: Network? = null

    private val _loginState = MutableStateFlow<LoginResult?>(null)
    val loginState: StateFlow<LoginResult?> = _loginState.asStateFlow()

    var onLoginSuccessListener: (() -> Unit)? = null

    fun onNetworkLost(lostNetwork: Network) {
        if (activeNetwork == lostNetwork) {
            logRepository.log(LogLevel.WARNING, "Login Cancelled", "Active network lost during authentication")
            activeJob?.cancel()
            activeJob = null
            activeNetwork = null
            _loginState.value = LoginResult.Failed("Network lost during authentication")
        }
    }

    suspend fun executeLogin(network: Network?, isManual: Boolean): LoginResult {
        val deferred = CompletableDeferred<LoginResult>()

        mutex.withLock {
            if (activeJob?.isActive == true) {
                if (isManual) {
                    logRepository.log(LogLevel.INFO, "Preempting Background Login", "Manual request takes precedence")
                    activeJob?.cancel()
                } else {
                    logRepository.log(LogLevel.WARNING, "Login Suppressed", "A login attempt is already in progress")
                    return LoginResult.Failed("Login already in progress")
                }
            }

            activeNetwork = network
            activeJob = coordinatorScope.launch {
                try {
                    val result = runPipeline(network, isManual)
                    _loginState.value = result
                    deferred.complete(result)
                } catch (ce: CancellationException) {
                    val cancelResult = LoginResult.Failed("Login cancelled: network changed or preempted")
                    _loginState.value = cancelResult
                    deferred.complete(cancelResult)
                } catch (e: Exception) {
                    val errResult = LoginResult.Failed("Unexpected error: ${e.message ?: "Unknown"}")
                    _loginState.value = errResult
                    deferred.complete(errResult)
                } finally {
                    mutex.withLock {
                        if (activeJob == coroutineContext[Job]) {
                            activeJob = null
                            activeNetwork = null
                        }
                    }
                }
            }
        }

        return deferred.await()
    }

    private suspend fun runPipeline(targetNetwork: Network?, isManual: Boolean): LoginResult {
        val cm = connectivityManager
        val resolvedNetwork = targetNetwork
            ?: cm.activeNetwork?.takeIf {
                cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            ?: cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            }

        if (resolvedNetwork == null) {
            logRepository.log(LogLevel.ERROR, "Login Aborted", "No active Wi-Fi network available")
            return LoginResult.Failed("No Wi-Fi network available")
        }

        val credentials = credentialStore.getCredentials()
        if (credentials == null || !credentials.isValid()) {
            logRepository.log(LogLevel.WARNING, "Login Aborted", "Credentials missing or invalid")
            return LoginResult.Failed("Credentials not configured in Settings")
        }

        val settings = settingsDataStore.appSettings.first()

        logRepository.log(LogLevel.INFO, "Login Pipeline Initiated", "Manual: $isManual on network $resolvedNetwork")

        // 1. Never disrupt a working connection: verify first
        val initialProbe = networkProbe.probeAppleCaptive(resolvedNetwork)
        if (initialProbe.isOnline) {
            logRepository.log(LogLevel.INFO, "Connection Active", "Internet is already working; skipping login")
            notifySuccess(resolvedNetwork, "Already authenticated and online")
            return LoginResult.Success("Already authenticated and online")
        }

        // Resolve best reachable campus/hostel portal endpoint
        val cachedDiscovered = settingsDataStore.discoveredPortalUrl.first()
        val gatewayIp = cm.getLinkProperties(resolvedNetwork)?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway != null && it.gateway?.hostAddress?.contains(":") == false }
            ?.gateway?.hostAddress

        val candidates = com.nitclink.android.portal.client.PortalEndpointResolver.candidateUrls(
            configuredUrl = settings.portalUrl,
            discoveredRedirectUrl = initialProbe.redirectedUrl ?: cachedDiscovered,
            gatewayIp = gatewayIp,
            autoDiscover = settings.autoDiscoverEndpoint
        )

        var portalUrl = settings.portalUrl
        var sessionState: PortalSessionState = PortalSessionState.Error("No portal reached")
        for (candidate in candidates) {
            val fetched = portalHttpClient.fetchPortalPage(resolvedNetwork, candidate)
            if (fetched !is PortalSessionState.Error) {
                portalUrl = candidate
                sessionState = fetched
                if (settings.autoDiscoverEndpoint && candidate != settings.portalUrl) {
                    settingsDataStore.setDiscoveredPortalUrl(candidate)
                    logRepository.log(LogLevel.INFO, "Endpoint Discovered", "Using campus portal $candidate")
                }
                break
            }
            sessionState = fetched
        }

        settingsDataStore.recordLoginAttempt()

        if (sessionState is PortalSessionState.AlreadyConnected) {
            val appleProbe = networkProbe.probeAppleCaptive(resolvedNetwork)
            if (appleProbe.isOnline) {
                notifySuccess(resolvedNetwork, "Already authenticated on NITC Wi-Fi")
                return LoginResult.Success("Already authenticated on NITC Wi-Fi")
            }
            logRepository.log(LogLevel.WARNING, "Session Wedged", "Portal reports connected but probe failed; no logout id available")
            return LoginResult.Failed("Portal reports connected but internet probe failed")
        }

        if (sessionState is PortalSessionState.Wedged) {
            val persisted = settingsDataStore.persistedState.first()
            val config = ControllerConfig(
                maxLoginsPerHour = 10,
                maxDisconnectsPerHour = 3,
                autoLoginEnabled = settings.autoLoginEnabled
            )

            if (LoginController.canDisconnectWedged(persisted, config)) {
                logRepository.log(LogLevel.INFO, "Disconnecting Wedged Session", "logout_id=${sessionState.logoutId}, zone=${sessionState.zone}")
                settingsDataStore.recordDisconnectAttempt()
                portalHttpClient.disconnectWedgedSession(
                    resolvedNetwork,
                    sessionState.actionUrl,
                    portalUrl,
                    sessionState.logoutId,
                    sessionState.zone
                )
                delay(1000)
                // Refetch portal page
                sessionState = portalHttpClient.fetchPortalPage(resolvedNetwork, portalUrl)
            } else {
                logRepository.log(LogLevel.WARNING, "Wedged Disconnect Blocked", "Disconnect budget exceeded or cooldown active")
                return LoginResult.Failed("Wedged session disconnect limit reached")
            }
        }

        val loginForm = when (sessionState) {
            is PortalSessionState.LoginForm -> sessionState
            is PortalSessionState.Error -> {
                logRepository.log(LogLevel.ERROR, "Portal Unreachable", sessionState.message)
                return LoginResult.Unreachable(sessionState.message)
            }
            is PortalSessionState.AlreadyConnected -> {
                notifySuccess(resolvedNetwork, "Already authenticated on NITC Wi-Fi")
                return LoginResult.Success("Already authenticated on NITC Wi-Fi")
            }
            is PortalSessionState.Wedged -> {
                return LoginResult.Failed("Unable to clear wedged portal session")
            }
        }

        // 3. Submit credentials
        logRepository.log(LogLevel.INFO, "Submitting Credentials", "POST to ${loginForm.actionUrl}")
        val submitResult = portalHttpClient.submitLogin(
            resolvedNetwork,
            loginForm.actionUrl,
            portalUrl,
            loginForm.hiddenFields,
            credentials
        )

        when (submitResult) {
            is PortalSubmitResult.Rejected -> {
                logRepository.log(LogLevel.ERROR, "Login Rejected", submitResult.reason)
                return LoginResult.Rejected(submitResult.reason)
            }

            is PortalSubmitResult.ConcurrentLimit -> {
                val msg = "Maximum concurrent login limit reached for account"
                logRepository.log(LogLevel.ERROR, "Concurrent Limit", msg)
                return LoginResult.ConcurrentLimit
            }

            is PortalSubmitResult.RequiresManualAction -> {
                logRepository.log(LogLevel.WARNING, "Manual Action Required", submitResult.challenge)
                return LoginResult.RequiresManualAction(submitResult.challenge)
            }

            is PortalSubmitResult.Failed -> {
                logRepository.log(LogLevel.ERROR, "Submission Failed", submitResult.error)
                return LoginResult.Failed(submitResult.error)
            }

            is PortalSubmitResult.Success -> {
                logRepository.log(LogLevel.INFO, "Form Submitted", "Verifying internet connectivity…")
            }
        }

        // 4. Progressive verification (500ms, 1000ms, 1500ms)
        val delays = listOf(500L, 1000L, 1500L)
        var verified = false
        for (d in delays) {
            delay(d)
            val verifyProbe = networkProbe.probeAppleCaptive(resolvedNetwork)
            if (verifyProbe.isOnline) {
                verified = true
                break
            }
        }

        return if (verified) {
            notifySuccess(resolvedNetwork, "Successfully authenticated on NITC Wi-Fi")
            LoginResult.Success("Successfully authenticated on NITC Wi-Fi")
        } else {
            logRepository.log(LogLevel.WARNING, "Authentication Pending", "Internet probe did not return success after login")
            LoginResult.Failed("Authentication submitted but internet verification timed out")
        }
    }

    private suspend fun notifySuccess(targetNetwork: Network, message: String) {
        settingsDataStore.recordVerificationSuccess()
        logRepository.log(LogLevel.SUCCESS, "Authentication Verified", message)

        try {
            connectivityManager.reportNetworkConnectivity(targetNetwork, true)
        } catch (_: Exception) {}

        notificationHelper?.showAuthSuccessNotification("NITC Wi-Fi")
        onLoginSuccessListener?.invoke()
    }

    fun resetState() {
        activeJob?.cancel()
        activeJob = null
        activeNetwork = null
        _loginState.value = null
    }
}
