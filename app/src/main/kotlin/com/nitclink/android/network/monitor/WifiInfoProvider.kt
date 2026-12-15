package com.nitclink.android.network.monitor

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build

data class DiscoveredWifi(
    val ssid: String? = null,
    val bssid: String? = null,
    val gateway: String? = null,
    val isRedacted: Boolean = false,
    val isTargetSsid: Boolean = false
)

class WifiInfoProvider(
    private val context: Context? = null
) {
    /**
     * Inspects active Wi-Fi connection, extracting SSID, gateway, and determining if it matches NITC network.
     */
    fun resolveWifi(
        capabilities: NetworkCapabilities?,
        linkProperties: LinkProperties?,
        targetSsids: List<String>
    ): DiscoveredWifi {
        val rawSsid = extractSsid(capabilities)
        val cleanSsid = cleanSsid(rawSsid)
        val isRedacted = cleanSsid == null || cleanSsid == "<unknown ssid>" || cleanSsid.isEmpty()

        val gateway = extractGateway(linkProperties)
        val localIp = extractLocalIp(linkProperties)

        val isTarget = isNitcCampusNetwork(cleanSsid, isRedacted, gateway, targetSsids, localIp)

        return DiscoveredWifi(
            ssid = if (isRedacted) "<unknown ssid>" else cleanSsid,
            gateway = gateway,
            isRedacted = isRedacted,
            isTargetSsid = isTarget
        )
    }

    private fun extractSsid(capabilities: NetworkCapabilities?): String? {
        if (capabilities == null) return null

        // Android 10+ (API 29+): TransportInfo
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val wifiInfo = capabilities.transportInfo as? WifiInfo
            if (wifiInfo != null) {
                return wifiInfo.ssid
            }
        }

        // Legacy WifiManager fallback
        return try {
            val wifiManager = context?.applicationContext?.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            wifiManager?.connectionInfo?.ssid
        } catch (_: Exception) {
            null
        }
    }

    internal fun cleanSsid(raw: String?): String? {
        if (raw == null) return null
        var trimmed = raw.trim()
        if (trimmed.startsWith("\"") && trimmed.endsWith("\"") && trimmed.length >= 2) {
            trimmed = trimmed.substring(1, trimmed.length - 1)
        }
        return trimmed
    }

    private fun extractGateway(linkProperties: LinkProperties?): String? {
        if (linkProperties == null) return null
        // Prioritize IPv4 default route over IPv6 link-local
        for (route in linkProperties.routes) {
            val gw = route.gateway?.hostAddress
            if (route.isDefaultRoute && gw != null && !gw.contains(":")) {
                return gw
            }
        }
        // Fallback to any default route (e.g. IPv6)
        for (route in linkProperties.routes) {
            if (route.isDefaultRoute && route.gateway != null) {
                return route.gateway?.hostAddress
            }
        }
        return null
    }

    private fun extractLocalIp(linkProperties: LinkProperties?): String? {
        if (linkProperties == null) return null
        for (addr in linkProperties.linkAddresses) {
            val host = addr.address?.hostAddress
            if (host != null && !host.contains(":")) {
                return host
            }
        }
        return null
    }

    /**
     * Multi-tier network match:
     * 1. Target SSIDs list (case-insensitive).
     * 2. Common campus SSID keywords (NITC, MBH, Hostel, WLAN, Academic).
     * 3. Gateway subnet for NITC private RFC1918 range (172.16.0.0/12).
     * 4. Assigned local IP match for NITC private RFC1918 range (172.16.0.0/12).
     */
    fun isNitcCampusNetwork(
        cleanSsid: String?,
        isRedacted: Boolean,
        gateway: String?,
        targetSsids: List<String>,
        localIp: String? = null
    ): Boolean {
        // Strategy 1: Explicit target SSIDs (case-insensitive)
        if (!isRedacted && cleanSsid != null) {
            if (targetSsids.any { it.equals(cleanSsid, ignoreCase = true) }) {
                return true
            }
            val lower = cleanSsid.lowercase()
            if (lower.contains("nitc") || lower.contains("mbh") || lower.contains("hostel") ||
                lower.contains("wlan") || lower.contains("academic") || lower.contains("lh_wifi") ||
                lower.contains("mega_hostel")) {
                return true
            }
        }

        // Tightened to NITC's 172.20.0.0/16 campus subnet to avoid home router / Docker 172.16-17 collisions
        val nitcIpRegex = Regex("^172\\.20\\.")

        // Strategy 2: Gateway match for NITC subnet (172.20.0.0/16)
        if (gateway != null && nitcIpRegex.containsMatchIn(gateway)) {
            return true
        }

        // Strategy 3: Assigned local IP match for NITC subnet (172.20.0.0/16)
        if (localIp != null && nitcIpRegex.containsMatchIn(localIp)) {
            return true
        }

        return false
    }
}
