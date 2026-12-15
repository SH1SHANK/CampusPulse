package com.nitclink.android.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.nitclink.android.data.model.AppSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "nitc_link_settings")

data class PersistedControllerState(
    val isBlockedDueToRejection: Boolean = false,
    val blockedCredentialHash: String? = null,
    val hourlyLoginCount: Int = 0,
    val hourlyDisconnectCount: Int = 0,
    val windowStartTimestamp: Long = 0L,
    val lastWedgedDisconnectTimestamp: Long = 0L
)

class SettingsDataStore(private val context: Context) {

    companion object {
        val KEY_AUTO_LOGIN = booleanPreferencesKey("auto_login")
        val KEY_TARGET_SSIDS = stringSetPreferencesKey("target_ssids")
        val KEY_PORTAL_URL = stringPreferencesKey("portal_url")
        val KEY_FOREGROUND_MONITORING = booleanPreferencesKey("foreground_monitoring")
        val KEY_AUTO_DISCOVER_ENDPOINT = booleanPreferencesKey("auto_discover_endpoint")
        val KEY_AUTO_PAUSE_OFF_CAMPUS = booleanPreferencesKey("auto_pause_off_campus")
        val KEY_MAX_RETRIES = intPreferencesKey("max_retries")
        val KEY_DISCOVERED_PORTAL_URL = stringPreferencesKey("discovered_portal_url")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_ENCRYPTED_USER = stringPreferencesKey("enc_user")
        val KEY_ENCRYPTED_PASS = stringPreferencesKey("enc_pass")
        val KEY_LAST_LOGIN = longPreferencesKey("last_login_time")
        val KEY_LAST_VERIFIED = longPreferencesKey("last_verified_time")

        val KEY_BLOCKED_REJECTION = booleanPreferencesKey("blocked_rejection")
        val KEY_BLOCKED_CRED_HASH = stringPreferencesKey("blocked_cred_hash")
        val KEY_HOURLY_LOGIN_COUNT = intPreferencesKey("hourly_login_count")
        val KEY_HOURLY_DISCONNECT_COUNT = intPreferencesKey("hourly_disconnect_count")
        val KEY_BUDGET_WINDOW_START = longPreferencesKey("budget_window_start")
        val KEY_LAST_WEDGED_DISCONNECT = longPreferencesKey("last_wedged_disconnect")
    }

    val appSettings: Flow<AppSettings> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val autoLogin = prefs[KEY_AUTO_LOGIN] ?: false
            val ssids = prefs[KEY_TARGET_SSIDS]?.toList() ?: AppSettings.DEFAULT_TARGET_SSIDS
            val rawUrl = prefs[KEY_PORTAL_URL]
            val url = if (rawUrl.isNullOrBlank()) {
                AppSettings.DEFAULT_PORTAL_URL
            } else {
                rawUrl
            }
            val fgMonitoring = prefs[KEY_FOREGROUND_MONITORING] ?: false
            val maxRetries = (prefs[KEY_MAX_RETRIES] ?: 3).coerceIn(1, 5)
            val autoDiscover = prefs[KEY_AUTO_DISCOVER_ENDPOINT] ?: true
            val autoPause = prefs[KEY_AUTO_PAUSE_OFF_CAMPUS] ?: true
            val onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false
            AppSettings(
                autoLoginEnabled = autoLogin,
                targetSsids = ssids,
                portalUrl = url,
                foregroundMonitoringEnabled = fgMonitoring,
                maxRetries = maxRetries,
                autoDiscoverEndpoint = autoDiscover,
                autoPauseOffCampus = autoPause,
                onboardingCompleted = onboardingCompleted
            )
        }

    fun getEncryptedCredentials(): Flow<Pair<String?, String?>> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            Pair(prefs[KEY_ENCRYPTED_USER], prefs[KEY_ENCRYPTED_PASS])
        }

    suspend fun saveEncryptedCredentials(encryptedUser: String, encryptedPass: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ENCRYPTED_USER] = encryptedUser
            prefs[KEY_ENCRYPTED_PASS] = encryptedPass
            prefs[KEY_BLOCKED_REJECTION] = false
            prefs.remove(KEY_BLOCKED_CRED_HASH)
        }
    }

    suspend fun clearEncryptedCredentials() {
        context.dataStore.edit { prefs ->
            prefs.remove(KEY_ENCRYPTED_USER)
            prefs.remove(KEY_ENCRYPTED_PASS)
            prefs[KEY_BLOCKED_REJECTION] = false
            prefs.remove(KEY_BLOCKED_CRED_HASH)
        }
    }

    suspend fun setAutoLogin(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_LOGIN] = enabled
        }
    }

    suspend fun setForegroundMonitoring(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_FOREGROUND_MONITORING] = enabled
        }
    }

    suspend fun setTargetSsids(ssids: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[KEY_TARGET_SSIDS] = ssids.toSet()
        }
    }

    suspend fun setPortalUrl(url: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_PORTAL_URL] = url
        }
    }

    suspend fun setAutoDiscoverEndpoint(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_DISCOVER_ENDPOINT] = enabled
        }
    }

    suspend fun setAutoPauseOffCampus(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_AUTO_PAUSE_OFF_CAMPUS] = enabled
        }
    }

    suspend fun setMaxRetries(retries: Int) {
        context.dataStore.edit { prefs ->
            prefs[KEY_MAX_RETRIES] = retries.coerceIn(1, 5)
        }
    }

    val discoveredPortalUrl: Flow<String?> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs -> prefs[KEY_DISCOVERED_PORTAL_URL] }

    suspend fun setDiscoveredPortalUrl(url: String?) {
        context.dataStore.edit { prefs ->
            if (url.isNullOrBlank()) prefs.remove(KEY_DISCOVERED_PORTAL_URL)
            else prefs[KEY_DISCOVERED_PORTAL_URL] = url
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    val persistedState: Flow<PersistedControllerState> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { prefs ->
            val now = System.currentTimeMillis()
            val windowStart = prefs[KEY_BUDGET_WINDOW_START] ?: 0L
            val isWindowExpired = (now - windowStart) > 3600_000L

            PersistedControllerState(
                isBlockedDueToRejection = prefs[KEY_BLOCKED_REJECTION] ?: false,
                blockedCredentialHash = prefs[KEY_BLOCKED_CRED_HASH],
                hourlyLoginCount = if (isWindowExpired) 0 else (prefs[KEY_HOURLY_LOGIN_COUNT] ?: 0),
                hourlyDisconnectCount = if (isWindowExpired) 0 else (prefs[KEY_HOURLY_DISCONNECT_COUNT] ?: 0),
                windowStartTimestamp = if (isWindowExpired) now else windowStart,
                lastWedgedDisconnectTimestamp = prefs[KEY_LAST_WEDGED_DISCONNECT] ?: 0L
            )
        }

    suspend fun recordRejection(credentialHash: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_BLOCKED_REJECTION] = true
            prefs[KEY_BLOCKED_CRED_HASH] = credentialHash
        }
    }

    suspend fun clearRejectionBlock() {
        context.dataStore.edit { prefs ->
            prefs[KEY_BLOCKED_REJECTION] = false
            prefs.remove(KEY_BLOCKED_CRED_HASH)
        }
    }

    suspend fun recordLoginAttempt(timestamp: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_LOGIN] = timestamp
            val windowStart = prefs[KEY_BUDGET_WINDOW_START] ?: 0L
            if (timestamp - windowStart > 3600_000L) {
                prefs[KEY_BUDGET_WINDOW_START] = timestamp
                prefs[KEY_HOURLY_LOGIN_COUNT] = 1
                prefs[KEY_HOURLY_DISCONNECT_COUNT] = 0
            } else {
                val current = prefs[KEY_HOURLY_LOGIN_COUNT] ?: 0
                prefs[KEY_HOURLY_LOGIN_COUNT] = current + 1
            }
        }
    }

    suspend fun recordDisconnectAttempt(timestamp: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_WEDGED_DISCONNECT] = timestamp
            val windowStart = prefs[KEY_BUDGET_WINDOW_START] ?: 0L
            if (timestamp - windowStart > 3600_000L) {
                prefs[KEY_BUDGET_WINDOW_START] = timestamp
                prefs[KEY_HOURLY_LOGIN_COUNT] = 0
                prefs[KEY_HOURLY_DISCONNECT_COUNT] = 1
            } else {
                val current = prefs[KEY_HOURLY_DISCONNECT_COUNT] ?: 0
                prefs[KEY_HOURLY_DISCONNECT_COUNT] = current + 1
            }
        }
    }

    suspend fun recordVerificationSuccess(timestamp: Long = System.currentTimeMillis()) {
        context.dataStore.edit { prefs ->
            prefs[KEY_LAST_VERIFIED] = timestamp
        }
    }

    val lastLoginTimestamp: Flow<Long?> = context.dataStore.data.map { it[KEY_LAST_LOGIN] }
    val lastVerifiedTimestamp: Flow<Long?> = context.dataStore.data.map { it[KEY_LAST_VERIFIED] }
}
