package com.nitclink.android.data.model

/**
 * 18 Formal States of the NITC Link Cross-Component State Machine
 */
enum class NetworkState(val userMessage: String) {
    IDLE("Idle"),
    NO_WIFI("No Wi-Fi connection"),
    NON_TARGET_WIFI("Connected to non-NITC Wi-Fi"),
    TARGET_WIFI_CONNECTED("Connected to NITC campus Wi-Fi"),
    CHECKING_CONNECTIVITY("Testing internet access and captive status…"),
    ONLINE("Internet access active"),
    CAPTIVE_PORTAL_DETECTED("Captive portal detected: Authentication required"),
    PORTAL_OPENING("Opening captive portal…"),
    WAITING_FOR_FORM("Locating portal login form…"),
    SUBMITTING_CREDENTIALS("Submitting login credentials…"),
    VERIFYING_AUTHENTICATION("Verifying authentication with network…"),
    LOGIN_SUCCESS("Successfully authenticated on campus Wi-Fi"),
    LOGIN_REJECTED("Portal rejected login credentials"),
    PORTAL_UNREACHABLE("Campus captive portal is unreachable"),
    NETWORK_OFFLINE("Network is offline"),
    REQUIRES_USER_ACTION("Manual action required (CAPTCHA / 2FA challenge)"),
    RETRY_WAIT("Waiting before retry attempt"),
    MONITORING_PAUSED("Background monitoring paused")
}

data class ConnectionDetails(
    val state: NetworkState = NetworkState.IDLE,
    val ssid: String? = null,
    val bssid: String? = null,
    val gateway: String? = null,
    val ipAddress: String? = null,
    val isTargetNetwork: Boolean = false,
    val lastCheckedTimestamp: Long = System.currentTimeMillis(),
    val errorMessage: String? = null
)
