package com.nitclink.android.network.probe

import android.net.Network
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL

data class ProbeResult(
    val isOnline: Boolean = false,
    val isCaptive: Boolean = false,
    val isReachable: Boolean = false,
    val responseCode: Int = 0,
    val redirectedUrl: String? = null,
    val responseBody: String? = null
)

class NetworkProbe(
    private val timeoutMs: Int = 4000
) {
    companion object {
        const val APPLE_CAPTIVE_URL = "http://captive.apple.com/hotspot-detect.html"
        const val GOOGLE_204_URL = "https://connectivitycheck.gstatic.com/generate_204"
    }

    suspend fun probeAppleCaptive(network: Network?): ProbeResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(APPLE_CAPTIVE_URL)
            conn = if (network != null) {
                network.openConnection(url) as HttpURLConnection
            } else {
                url.openConnection() as HttpURLConnection
            }

            conn.instanceFollowRedirects = false
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")

            val code = conn.responseCode
            val location = conn.getHeaderField("Location")

            if (code == 200) {
                val body = conn.inputStream.bufferedReader().use(BufferedReader::readText)
                val isSuccess = body.contains("Success", ignoreCase = true)
                ProbeResult(
                    isOnline = isSuccess,
                    isCaptive = !isSuccess,
                    isReachable = true,
                    responseCode = code,
                    redirectedUrl = location,
                    responseBody = body
                )
            } else if (code in 300..399) {
                // Intercepted redirect indicating captive portal
                ProbeResult(
                    isOnline = false,
                    isCaptive = true,
                    isReachable = true,
                    responseCode = code,
                    redirectedUrl = location
                )
            } else {
                ProbeResult(
                    isOnline = false,
                    isCaptive = true,
                    isReachable = true,
                    responseCode = code
                )
            }
        } catch (_: Exception) {
            ProbeResult(isOnline = false, isCaptive = false, isReachable = false)
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun probeGoogle204(network: Network?): Boolean = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(GOOGLE_204_URL)
            conn = if (network != null) {
                network.openConnection(url) as HttpURLConnection
            } else {
                url.openConnection() as HttpURLConnection
            }

            conn.instanceFollowRedirects = false
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"

            conn.responseCode == 204
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun probePortal(network: Network?, portalUrl: String): ProbeResult = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(portalUrl)
            conn = if (network != null) {
                network.openConnection(url) as HttpURLConnection
            } else {
                url.openConnection() as HttpURLConnection
            }

            conn.instanceFollowRedirects = true
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"

            val code = conn.responseCode
            ProbeResult(
                isReachable = code in 200..499,
                responseCode = code
            )
        } catch (_: Exception) {
            ProbeResult(isReachable = false)
        } finally {
            conn?.disconnect()
        }
    }
}
