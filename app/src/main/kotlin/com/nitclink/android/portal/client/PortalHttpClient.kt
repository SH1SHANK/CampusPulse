package com.nitclink.android.portal.client

import android.net.Network
import com.nitclink.android.data.model.UserCredentials
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.regex.Pattern

sealed class PortalSessionState {
    data class LoginForm(val actionUrl: String, val hiddenFields: Map<String, String>) : PortalSessionState()
    data object AlreadyConnected : PortalSessionState()
    data class Wedged(val logoutId: String, val zone: String, val actionUrl: String) : PortalSessionState()
    data class Error(val message: String) : PortalSessionState()
}

sealed class PortalSubmitResult {
    data object Success : PortalSubmitResult()
    data class Rejected(val reason: String) : PortalSubmitResult()
    data object ConcurrentLimit : PortalSubmitResult()
    data class RequiresManualAction(val challenge: String) : PortalSubmitResult()
    data class Failed(val error: String) : PortalSubmitResult()
}

class PortalHttpClient(
    private val timeoutMs: Int = 5000
) {
    companion object {
        private val HARD_REJECT_PATTERN = Pattern.compile(
            "incorrect|invalid|wrong|bad\\s+(user|pass)|disabled|" +
            "not\\s+authori[sz]ed|authentication\\s+failed|access\\s+denied|credentials\\s+specified",
            Pattern.CASE_INSENSITIVE
        )
        private val CONCURRENT_PATTERN = Pattern.compile(
            "concurrent|too\\s+many\\s+sessions|maximum\\s+login",
            Pattern.CASE_INSENSITIVE
        )
        private val LOGOUT_ID_PATTERN = Pattern.compile(
            "name=[\"']logout_id[\"']\\s+type=[\"']hidden[\"']\\s+value=[\"']([^\"']+)[\"']|" +
            "value=[\"']([^\"']+)[\"']\\s+name=[\"']logout_id[\"']",
            Pattern.CASE_INSENSITIVE
        )
        private val ZONE_PATTERN = Pattern.compile(
            "name=[\"']zone[\"']\\s+type=[\"']hidden[\"']\\s+value=[\"']([^\"']+)[\"']|" +
            "value=[\"']([^\"']+)[\"']\\s+name=[\"']zone[\"']",
            Pattern.CASE_INSENSITIVE
        )
        private val FORM_ACTION_PATTERN = Pattern.compile(
            "<form[^>]*action=[\"']([^\"']*)[\"']",
            Pattern.CASE_INSENSITIVE
        )
        private val INPUT_PATTERN = Pattern.compile(
            "<input[^>]+>",
            Pattern.CASE_INSENSITIVE
        )
        private val ATTR_NAME_PATTERN = Pattern.compile(
            "name=[\"']([^\"']+)[\"']",
            Pattern.CASE_INSENSITIVE
        )
        private val ATTR_VALUE_PATTERN = Pattern.compile(
            "value=[\"']([^\"']*)[\"']",
            Pattern.CASE_INSENSITIVE
        )
        private val ATTR_TYPE_PATTERN = Pattern.compile(
            "type=[\"']([^\"']+)[\"']",
            Pattern.CASE_INSENSITIVE
        )
        private val ADMIN_PAGE_PATTERN = Pattern.compile(
            "usernamefld|passwordfld|__csrf_magic",
            Pattern.CASE_INSENSITIVE
        )
        private const val MAX_RESPONSE_CHARS = 1024 * 1024 // 1 MB cap
    }

    private fun readCapped(reader: BufferedReader, maxChars: Int = MAX_RESPONSE_CHARS): String {
        val sb = StringBuilder()
        val buf = CharArray(4096)
        var total = 0
        var read: Int
        while (reader.read(buf).also { read = it } != -1) {
            val toAppend = Math.min(read, maxChars - total)
            sb.append(buf, 0, toAppend)
            total += toAppend
            if (total >= maxChars) break
        }
        return sb.toString()
    }

    /**
     * Enforces strict origin pinning via [PortalEndpointResolver]:
     * permits the configured portal host/port or a valid NITC 172.20.0.0/16 gateway on portal ports.
     */
    fun isAllowedOrigin(urlString: String, expectedPortalUrl: String = ""): Boolean {
        return PortalEndpointResolver.isAllowedOrigin(urlString, expectedPortalUrl)
    }

    suspend fun fetchPortalPage(network: Network, portalUrl: String): PortalSessionState = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val url = URL(portalUrl)
            conn = network.openConnection(url) as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "GET"
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")
            conn.setRequestProperty("Cache-Control", "no-cache")

            val code = conn.responseCode
            val finalUrl = conn.url.toString()
            val body = (if (code in 200..399) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { readCapped(it) } ?: ""

            // 0. Safety check: reject pfSense admin WebGUI interface to protect credentials
            if (ADMIN_PAGE_PATTERN.matcher(body).find()) {
                return@withContext PortalSessionState.Error("Refusing to handle portal page: matches pfSense WebGUI admin interface")
            }

            // 1. Check for active connected state
            val bodyLower = body.lowercase()
            if (bodyLower.contains("portal session is connected") || bodyLower.contains("name=\"logout\"")) {
                val logoutId = extractLogoutId(body)
                val zone = extractZone(body) ?: "hostelzone"
                val actionUrl = extractFormAction(body, finalUrl)
                return@withContext if (!logoutId.isNullOrEmpty()) {
                    PortalSessionState.Wedged(logoutId, zone, actionUrl)
                } else {
                    PortalSessionState.AlreadyConnected
                }
            }

            // 2. Check for login form
            val hasAuthFields = bodyLower.contains("auth_user") || bodyLower.contains("auth_pass")
            if (hasAuthFields) {
                val actionUrl = extractFormAction(body, finalUrl)
                val hiddenFields = extractHiddenFields(body)
                return@withContext PortalSessionState.LoginForm(actionUrl, hiddenFields)
            }

            PortalSessionState.Error("No valid captive portal form or session indicator found (HTTP $code)")
        } catch (e: Exception) {
            PortalSessionState.Error("Failed to reach portal: ${e.message ?: "Connection error"}")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun submitLogin(
        network: Network,
        actionUrl: String,
        portalUrl: String,
        hiddenFields: Map<String, String>,
        credentials: UserCredentials
    ): PortalSubmitResult = withContext(Dispatchers.IO) {
        if (!isAllowedOrigin(actionUrl, portalUrl)) {
            return@withContext PortalSubmitResult.Failed("Origin pinning violation: target $actionUrl is outside allowed portal origin")
        }

        // Safety check: ensure hidden fields or actionUrl do not target pfSense WebGUI admin interface
        if (hiddenFields.keys.any { it.equals("__csrf_magic", ignoreCase = true) || it.equals("usernamefld", ignoreCase = true) } ||
            actionUrl.contains("system_usermanager", ignoreCase = true)) {
            return@withContext PortalSubmitResult.Failed("Security check failed: Refusing submission to admin interface")
        }

        var conn: HttpURLConnection? = null
        try {
            val url = URL(actionUrl)
            conn = network.openConnection(url) as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("Referer", portalUrl)
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")
            conn.setRequestProperty("Cache-Control", "no-cache")

            // Build form payload
            val postParams = mutableMapOf<String, String>()
            postParams.putAll(hiddenFields)
            postParams["auth_user"] = credentials.username
            postParams["auth_pass"] = credentials.password
            if (!postParams.containsKey("accept")) {
                postParams["accept"] = "Login"
            }

            val postBody = postParams.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }

            conn.outputStream.bufferedWriter().use { writer ->
                writer.write(postBody)
                writer.flush()
            }

            val code = conn.responseCode
            val responseBody = (if (code in 200..399) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.use { readCapped(it) } ?: ""

            // Classify response
            if (CONCURRENT_PATTERN.matcher(responseBody).find()) {
                return@withContext PortalSubmitResult.ConcurrentLimit
            }

            val errorMsg = extractErrorMessage(responseBody)
            if (errorMsg != null || HARD_REJECT_PATTERN.matcher(responseBody).find()) {
                return@withContext PortalSubmitResult.Rejected(errorMsg ?: "Credentials rejected by campus portal")
            }

            if (responseBody.lowercase().contains("captcha") || responseBody.lowercase().contains("otp")) {
                return@withContext PortalSubmitResult.RequiresManualAction("Interactive challenge (CAPTCHA/OTP) required")
            }

            PortalSubmitResult.Success
        } catch (e: Exception) {
            PortalSubmitResult.Failed("Submission error: ${e.message ?: "Network error"}")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun disconnectWedgedSession(
        network: Network,
        actionUrl: String,
        portalUrl: String,
        logoutId: String,
        zone: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isAllowedOrigin(actionUrl, portalUrl)) return@withContext false

        var conn: HttpURLConnection? = null
        try {
            val url = URL(actionUrl)
            conn = network.openConnection(url) as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            conn.setRequestProperty("Referer", portalUrl)
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Android; Mobile)")

            val params = mapOf(
                "logout_id" to logoutId,
                "zone" to zone,
                "logout" to "Disconnect"
            )
            val body = params.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
            }

            conn.outputStream.bufferedWriter().use { it.write(body); it.flush() }
            conn.responseCode in 200..399
        } catch (_: Exception) {
            false
        } finally {
            conn?.disconnect()
        }
    }

    internal fun extractFormAction(html: String, pageUrl: String): String {
        val matcher = FORM_ACTION_PATTERN.matcher(html)
        if (matcher.find()) {
            val action = matcher.group(1)?.trim() ?: ""
            if (action.isNotEmpty()) {
                return try {
                    val base = URL(pageUrl)
                    if (action.startsWith(":")) {
                        "${base.protocol}://${base.host}$action"
                    } else {
                        URL(base, action).toString()
                    }
                } catch (_: Exception) {
                    pageUrl
                }
            }
        }
        return pageUrl
    }

    internal fun extractHiddenFields(html: String): Map<String, String> {
        val fields = mutableMapOf<String, String>()
        val inputMatcher = INPUT_PATTERN.matcher(html)
        while (inputMatcher.find()) {
            val tag = inputMatcher.group(0) ?: continue
            val typeMatcher = ATTR_TYPE_PATTERN.matcher(tag)
            val type = if (typeMatcher.find()) typeMatcher.group(1)?.lowercase() else "text"
            if (type == "hidden") {
                val nameMatcher = ATTR_NAME_PATTERN.matcher(tag)
                val valMatcher = ATTR_VALUE_PATTERN.matcher(tag)
                if (nameMatcher.find()) {
                    val name = nameMatcher.group(1) ?: continue
                    val value = if (valMatcher.find()) valMatcher.group(1) ?: "" else ""
                    fields[name] = value
                }
            }
        }
        return fields
    }

    internal fun extractLogoutId(html: String): String? {
        val fields = extractHiddenFields(html)
        if (fields.containsKey("logout_id")) return fields["logout_id"]
        val matcher = Pattern.compile("<input[^>]*name=[\"']logout_id[\"'][^>]*value=[\"']([^\"']+)[\"']|<input[^>]*value=[\"']([^\"']+)[\"'][^>]*name=[\"']logout_id[\"']", Pattern.CASE_INSENSITIVE).matcher(html)
        return if (matcher.find()) matcher.group(1) ?: matcher.group(2) else null
    }

    internal fun extractZone(html: String): String? {
        val fields = extractHiddenFields(html)
        if (fields.containsKey("zone")) return fields["zone"]
        val matcher = Pattern.compile("<input[^>]*name=[\"']zone[\"'][^>]*value=[\"']([^\"']+)[\"']|<input[^>]*value=[\"']([^\"']+)[\"'][^>]*name=[\"']zone[\"']", Pattern.CASE_INSENSITIVE).matcher(html)
        return if (matcher.find()) matcher.group(1) ?: matcher.group(2) else null
    }

    internal fun extractErrorMessage(html: String): String? {
        val matcher = Pattern.compile("<div[^>]*id=[\"']error-message[\"'][^>]*>(.*?)</div>", Pattern.CASE_INSENSITIVE or Pattern.DOTALL).matcher(html)
        if (matcher.find()) {
            val text = matcher.group(1)?.replace(Regex("<[^>]*>"), "")?.trim()
            if (!text.isNullOrEmpty()) return text
        }
        return null
    }
}
