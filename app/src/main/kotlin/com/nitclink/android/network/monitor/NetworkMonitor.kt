package com.nitclink.android.network.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import com.nitclink.android.data.model.ConnectionDetails
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.model.NetworkState
import com.nitclink.android.data.preferences.DiagnosticLogRepository
import com.nitclink.android.data.preferences.SettingsDataStore
import com.nitclink.android.network.classifier.NetworkClassifier
import com.nitclink.android.network.probe.NetworkProbe
import com.nitclink.android.portal.controller.NetworkFacts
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
import java.util.concurrent.atomic.AtomicBoolean

class NetworkMonitor(
    private val context: Context,
    private val settingsDataStore: SettingsDataStore,
    private val networkProbe: NetworkProbe,
    private val wifiInfoProvider: WifiInfoProvider,
    private val networkClassifier: NetworkClassifier,
    private val logRepository: DiagnosticLogRepository,
    private val monitorScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private var callback: ConnectivityManager.NetworkCallback? = null
    private val isMonitoring = AtomicBoolean(false)
    private var debounceJob: Job? = null

    private var lastCapabilities: NetworkCapabilities? = null
    private var lastLinkProperties: LinkProperties? = null
    private var lastEvaluatedNetwork: Network? = null
    private var lastEvaluatedValidated: Boolean? = null
    private var lastEvaluatedCaptive: Boolean? = null
    private var lastStateLogged: NetworkState? = null

    private val _connectionState = MutableStateFlow(ConnectionDetails(state = NetworkState.IDLE))
    val connectionState: StateFlow<ConnectionDetails> = _connectionState.asStateFlow()

    private val _networkFacts = MutableStateFlow(NetworkFacts())
    val networkFacts: StateFlow<NetworkFacts> = _networkFacts.asStateFlow()

    var activeNetwork: Network? = null
        private set

    var onNetworkLostListener: ((Network) -> Unit)? = null

    fun startMonitoring() {
        if (!isMonitoring.compareAndSet(false, true)) return

        logRepository.log(LogLevel.INFO, "Monitor Started", "Listening for Wi-Fi network state changes")

        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()

        val cb = createNetworkCallback()

        callback = cb
        try {
            connectivityManager.registerNetworkCallback(request, cb)
        } catch (e: Exception) {
            logRepository.log(LogLevel.ERROR, "Callback Registration Failed", e.message ?: "Unknown error")
        }
    }

    private fun createNetworkCallback(): ConnectivityManager.NetworkCallback {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO
        } else {
            0
        }
        return object : ConnectivityManager.NetworkCallback(flags) {
            override fun onAvailable(network: Network) = handleNetworkAvailable(network)
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
                handleCapabilitiesChanged(network, caps)
            override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) =
                handleLinkPropertiesChanged(network, lp)
            override fun onLost(network: Network) = handleNetworkLost(network)
        }
    }

    private fun handleNetworkAvailable(network: Network) {
        activeNetwork = network
        logRepository.log(LogLevel.INFO, "Wi-Fi Available", "Network handle: $network")
        lastCapabilities = connectivityManager.getNetworkCapabilities(network)
        lastLinkProperties = connectivityManager.getLinkProperties(network)
        scheduleEvaluation(network, delayMs = 400L)
    }

    private fun handleCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
        activeNetwork = network
        val hasCaptive = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL)
        val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        // Filter redundant capability updates to prevent probe storming
        if (network == lastEvaluatedNetwork && hasCaptive == lastEvaluatedCaptive && isValidated == lastEvaluatedValidated) {
            return
        }

        lastCapabilities = capabilities
        scheduleEvaluation(network, delayMs = 300L)
    }

    private fun handleLinkPropertiesChanged(network: Network, linkProperties: LinkProperties) {
        activeNetwork = network
        lastLinkProperties = linkProperties
        scheduleEvaluation(network, delayMs = 400L)
    }

    private fun handleNetworkLost(network: Network) {
        if (activeNetwork == network) {
            activeNetwork = null
            lastCapabilities = null
            lastLinkProperties = null
            lastEvaluatedNetwork = null
            lastEvaluatedValidated = null
            lastEvaluatedCaptive = null
            debounceJob?.cancel()

            _connectionState.value = ConnectionDetails(
                state = NetworkState.NO_WIFI,
                lastCheckedTimestamp = System.currentTimeMillis()
            )
            _networkFacts.value = NetworkFacts(
                hasWifi = false,
                timestamp = System.currentTimeMillis()
            )

            if (lastStateLogged != NetworkState.NO_WIFI) {
                lastStateLogged = NetworkState.NO_WIFI
                logRepository.log(LogLevel.INFO, "Wi-Fi Disconnected", "Active network lost")
            }

            onNetworkLostListener?.invoke(network)
        }
    }

    fun stopMonitoring() {
        if (!isMonitoring.compareAndSet(true, false)) return
        callback?.let {
            try {
                connectivityManager.unregisterNetworkCallback(it)
            } catch (_: Exception) {}
        }
        callback = null
        debounceJob?.cancel()
        lastCapabilities = null
        lastLinkProperties = null
        lastEvaluatedNetwork = null
        logRepository.log(LogLevel.INFO, "Monitor Stopped", "Unregistered network callbacks")
    }

    fun refreshState() {
        activeNetwork?.let { scheduleEvaluation(it, delayMs = 0L) } ?: run {
            _connectionState.value = ConnectionDetails(state = NetworkState.NO_WIFI)
            _networkFacts.value = NetworkFacts(hasWifi = false)
        }
    }

    private fun scheduleEvaluation(network: Network, delayMs: Long = 400L) {
        debounceJob?.cancel()
        debounceJob = monitorScope.launch {
            if (delayMs > 0) {
                delay(delayMs)
            }
            performEvaluation(network)
        }
    }

    private suspend fun performEvaluation(network: Network) {
        val settings = settingsDataStore.appSettings.first()
        val caps = lastCapabilities ?: connectivityManager.getNetworkCapabilities(network)
        val links = lastLinkProperties ?: connectivityManager.getLinkProperties(network)

        val wifiInfo = wifiInfoProvider.resolveWifi(caps, links, settings.targetSsids)
        val hasCaptive = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true
        val isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

        lastEvaluatedNetwork = network
        lastEvaluatedCaptive = hasCaptive
        lastEvaluatedValidated = isValidated

        if (!wifiInfo.isTargetSsid) {
            _connectionState.value = ConnectionDetails(
                state = NetworkState.NON_TARGET_WIFI,
                ssid = wifiInfo.ssid,
                gateway = wifiInfo.gateway,
                isTargetNetwork = false,
                lastCheckedTimestamp = System.currentTimeMillis()
            )
            _networkFacts.value = NetworkFacts(
                network = network,
                hasWifi = true,
                isTargetNetwork = false,
                ssid = wifiInfo.ssid,
                gateway = wifiInfo.gateway,
                timestamp = System.currentTimeMillis()
            )
            if (lastStateLogged != NetworkState.NON_TARGET_WIFI) {
                lastStateLogged = NetworkState.NON_TARGET_WIFI
                logRepository.log(LogLevel.INFO, "Network Non-Target", "SSID: ${wifiInfo.ssid} is not campus Wi-Fi")
            }
            return
        }

        // Fast path: if Android OS already validated internet, do NOT execute redundant HTTP probes
        if (isValidated) {
            _connectionState.value = ConnectionDetails(
                state = NetworkState.ONLINE,
                ssid = wifiInfo.ssid,
                gateway = wifiInfo.gateway,
                isTargetNetwork = true,
                lastCheckedTimestamp = System.currentTimeMillis()
            )
            _networkFacts.value = NetworkFacts(
                network = network,
                hasWifi = true,
                isTargetNetwork = true,
                ssid = wifiInfo.ssid,
                gateway = wifiInfo.gateway,
                hasCaptivePortalCapability = false,
                isValidatedCapability = true,
                appleProbeSuccess = true,
                isPortalReachable = null,
                isDnsWorking = true,
                isUpstreamOutage = false,
                timestamp = System.currentTimeMillis()
            )
            if (lastStateLogged != NetworkState.ONLINE) {
                lastStateLogged = NetworkState.ONLINE
                logRepository.log(LogLevel.SUCCESS, "State Transition", "Internet access active on SSID: ${wifiInfo.ssid}")
            }
            return
        }

        _connectionState.value = ConnectionDetails(
            state = NetworkState.CHECKING_CONNECTIVITY,
            ssid = wifiInfo.ssid,
            gateway = wifiInfo.gateway,
            isTargetNetwork = true
        )

        // Probe Apple Captive endpoint first; use any campus redirect URL for portal discovery
        val appleProbe = networkProbe.probeAppleCaptive(network)
        val portalProbe = if (appleProbe.isOnline) {
            null
        } else {
            val candidates = com.nitclink.android.portal.client.PortalEndpointResolver.candidateUrls(
                configuredUrl = settings.portalUrl,
                discoveredRedirectUrl = appleProbe.redirectedUrl,
                gatewayIp = wifiInfo.gateway,
                autoDiscover = settings.autoDiscoverEndpoint
            )
            var matchedProbe: com.nitclink.android.network.probe.ProbeResult? = null
            for (candidate in candidates) {
                val res = networkProbe.probePortal(network, candidate)
                if (res.isReachable) {
                    matchedProbe = res
                    if (settings.autoDiscoverEndpoint && candidate != settings.portalUrl) {
                        settingsDataStore.setDiscoveredPortalUrl(candidate)
                    }
                    break
                }
            }
            matchedProbe
        }

        val classifiedState = networkClassifier.classify(
            hasWifi = true,
            isTargetNetwork = true,
            hasCaptivePortalCapability = hasCaptive,
            isValidatedCapability = isValidated,
            appleProbeSuccess = appleProbe.isOnline,
            isPortalReachable = portalProbe?.isReachable ?: false,
            isProbing = false
        )

        val updatedDetails = ConnectionDetails(
            state = classifiedState,
            ssid = wifiInfo.ssid,
            gateway = wifiInfo.gateway,
            isTargetNetwork = true,
            lastCheckedTimestamp = System.currentTimeMillis()
        )
        _connectionState.value = updatedDetails

        _networkFacts.value = NetworkFacts(
            network = network,
            hasWifi = true,
            isTargetNetwork = true,
            ssid = wifiInfo.ssid,
            gateway = wifiInfo.gateway,
            hasCaptivePortalCapability = hasCaptive,
            isValidatedCapability = isValidated,
            appleProbeSuccess = appleProbe.isOnline,
            isPortalReachable = portalProbe?.isReachable,
            isDnsWorking = true,
            isUpstreamOutage = false,
            timestamp = System.currentTimeMillis()
        )

        if (classifiedState != lastStateLogged) {
            lastStateLogged = classifiedState
            logRepository.log(
                if (classifiedState == NetworkState.ONLINE) LogLevel.SUCCESS else LogLevel.INFO,
                "State Transition",
                "New state: $classifiedState on SSID: ${wifiInfo.ssid}"
            )
        }
    }
}
