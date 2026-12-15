package com.nitclink.android.portal.client

import com.nitclink.android.data.model.AppSettings
import java.net.URL

/**
 * Deep module responsible for resolving and validating NITC campus/hostel portal endpoints.
 * Supports hostelzone (172.20.28.1:8002), academic/campus gateways (172.20.24.1:8002),
 * dynamic captive redirect URLs, and user-configured custom URLs.
 */
object PortalEndpointResolver {
    private val ALLOWED_PORTAL_PORTS = setOf(80, 443, 8000, 8002, 8003, 8080)
    private val CAMPUS_SUBNET_REGEX = Regex("^172\\.20\\.\\d{1,3}\\.\\d{1,3}$")

    /**
     * Checks whether [urlString] is a permitted campus portal origin:
     * either matching [expectedPortalUrl]'s host/port OR a valid NITC 172.20.0.0/16 gateway on a portal port.
     */
    fun isAllowedOrigin(urlString: String, expectedPortalUrl: String = AppSettings.defaultPortalUrlIfEmpty()): Boolean {
        return try {
            val target = URL(urlString)
            val protocol = target.protocol.lowercase()
            if (protocol != "http" && protocol != "https") return false

            val port = if (target.port != -1) target.port else target.defaultPort
            val host = target.host.lowercase()

            if (expectedPortalUrl.isNotBlank()) {
                val expected = URL(expectedPortalUrl)
                val expectedPort = if (expected.port != -1) expected.port else expected.defaultPort
                if (host == expected.host.lowercase() && port == expectedPort) {
                    return true
                }
            }

            CAMPUS_SUBNET_REGEX.matches(host) && port in ALLOWED_PORTAL_PORTS
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Builds an ordered list of candidate portal URLs to try for the current Wi-Fi network:
     * 1. Dynamic captive redirect URL (if on campus subnet)
     * 2. User-configured portal URL
     * 3. Current Wi-Fi gateway on :8002 (when autoDiscover is enabled)
     * 4. Known NITC hostel & academic endpoints
     */
    fun candidateUrls(
        configuredUrl: String,
        discoveredRedirectUrl: String? = null,
        gatewayIp: String? = null,
        autoDiscover: Boolean = true
    ): List<String> {
        val candidates = LinkedHashSet<String>()

        if (autoDiscover && !discoveredRedirectUrl.isNullOrBlank() && isAllowedOrigin(discoveredRedirectUrl, configuredUrl)) {
            candidates.add(discoveredRedirectUrl)
        }

        if (configuredUrl.isNotBlank()) {
            candidates.add(configuredUrl)
        }

        if (autoDiscover) {
            if (!gatewayIp.isNullOrBlank() && CAMPUS_SUBNET_REGEX.matches(gatewayIp)) {
                candidates.add("http://$gatewayIp:8002/")
            }
            AppSettings.KNOWN_PORTAL_ENDPOINTS.forEach { candidates.add(it) }
        }

        return candidates.toList()
    }

    private fun AppSettings.Companion.defaultPortalUrlIfEmpty(): String = DEFAULT_PORTAL_URL
}
