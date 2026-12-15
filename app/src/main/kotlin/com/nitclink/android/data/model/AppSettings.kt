package com.nitclink.android.data.model

data class AppSettings(
    val autoLoginEnabled: Boolean = false,
    val targetSsids: List<String> = DEFAULT_TARGET_SSIDS,
    val portalUrl: String = DEFAULT_PORTAL_URL,
    val foregroundMonitoringEnabled: Boolean = false,
    val maxRetries: Int = 3,
    val autoDiscoverEndpoint: Boolean = true,
    val autoPauseOffCampus: Boolean = true,
    val onboardingCompleted: Boolean = false
) {
    companion object {
        const val DEFAULT_PORTAL_URL = "http://172.20.28.1:8002/index.php?zone=hostelzone"
        const val ACADEMIC_PORTAL_URL = "http://172.20.24.1:8002/"
        val KNOWN_PORTAL_ENDPOINTS = listOf(
            DEFAULT_PORTAL_URL,
            ACADEMIC_PORTAL_URL
        )
        val DEFAULT_TARGET_SSIDS = listOf(
            "MBH2_WiFi",
            "MBH_2_WiFi",
            "MBH2_WiFi.",
            "MBH_1_WiFi",
            "LH_WiFi",
            "Mega_Hostel",
            "NITC-WIFI-Academic",
            "NITC_WLAN",
            "NITC_STUDENTS",
            "NITC_HOSTEL"
        )
    }
}
