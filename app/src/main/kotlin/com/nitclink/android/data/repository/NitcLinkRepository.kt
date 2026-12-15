package com.nitclink.android.data.repository

import com.nitclink.android.data.model.AppSettings
import com.nitclink.android.data.model.ConnectionDetails
import com.nitclink.android.data.model.DiagnosticLog
import com.nitclink.android.data.model.UserCredentials
import com.nitclink.android.data.preferences.DiagnosticLogRepository
import com.nitclink.android.data.preferences.SettingsDataStore
import com.nitclink.android.data.security.CredentialStore
import com.nitclink.android.network.monitor.NetworkMonitor
import com.nitclink.android.portal.controller.LoginController
import com.nitclink.android.portal.coordinator.LoginCoordinator
import com.nitclink.android.portal.coordinator.LoginResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

class NitcLinkRepository(
    private val settingsDataStore: SettingsDataStore,
    private val credentialStore: CredentialStore,
    private val networkMonitor: NetworkMonitor,
    private val loginCoordinator: LoginCoordinator,
    private val loginController: LoginController,
    private val logRepository: DiagnosticLogRepository
) {
    val connectionState: StateFlow<ConnectionDetails> = networkMonitor.connectionState
    val appSettings: Flow<AppSettings> = settingsDataStore.appSettings
    val diagnosticLogs: StateFlow<List<DiagnosticLog>> = logRepository.logsFlow
    val loginState: StateFlow<LoginResult?> = loginCoordinator.loginState

    val lastLoginTimestamp: Flow<Long?> = settingsDataStore.lastLoginTimestamp
    val lastVerifiedTimestamp: Flow<Long?> = settingsDataStore.lastVerifiedTimestamp

    fun triggerManualLogin() {
        loginController.triggerManualLogin()
    }

    fun refreshNetworkState() {
        networkMonitor.refreshState()
    }

    suspend fun saveCredentials(credentials: UserCredentials) {
        credentialStore.saveCredentials(credentials)
    }

    suspend fun getCredentials(): UserCredentials? {
        return credentialStore.getCredentials()
    }

    suspend fun clearCredentials() {
        credentialStore.clearCredentials()
    }

    suspend fun hasCredentials(): Boolean {
        return credentialStore.hasCredentials()
    }

    suspend fun setAutoLogin(enabled: Boolean) {
        settingsDataStore.setAutoLogin(enabled)
    }

    suspend fun setForegroundMonitoring(enabled: Boolean) {
        settingsDataStore.setForegroundMonitoring(enabled)
    }

    suspend fun setTargetSsids(ssids: List<String>) {
        settingsDataStore.setTargetSsids(ssids)
    }

    suspend fun setPortalUrl(url: String) {
        settingsDataStore.setPortalUrl(url)
    }

    suspend fun setAutoDiscoverEndpoint(enabled: Boolean) {
        settingsDataStore.setAutoDiscoverEndpoint(enabled)
    }

    suspend fun setAutoPauseOffCampus(enabled: Boolean) {
        settingsDataStore.setAutoPauseOffCampus(enabled)
    }

    suspend fun setMaxRetries(retries: Int) {
        settingsDataStore.setMaxRetries(retries)
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        settingsDataStore.setOnboardingCompleted(completed)
    }

    fun clearLogs() {
        logRepository.clear()
    }
}
