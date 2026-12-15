package com.nitclink.android.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nitclink.android.data.model.AppSettings
import com.nitclink.android.data.model.UserCredentials
import com.nitclink.android.data.repository.NitcLinkRepository
import com.nitclink.android.service.monitoring.NetworkMonitoringService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val username: String = "",
    val password: String = "",
    val hasCredentials: Boolean = false,
    val autoLoginEnabled: Boolean = false,
    val targetSsids: List<String> = emptyList(),
    val portalUrl: String = "",
    val foregroundMonitoringEnabled: Boolean = false,
    val autoDiscoverEndpoint: Boolean = true,
    val autoPauseOffCampus: Boolean = true,
    val maxRetries: Int = 3,
    val infoMessage: String? = null,
    val isErrorMessage: Boolean = false
)

class SettingsViewModel(
    private val repository: NitcLinkRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.appSettings.collectLatest { settings ->
                _uiState.update {
                    it.copy(
                        autoLoginEnabled = settings.autoLoginEnabled,
                        targetSsids = settings.targetSsids,
                        portalUrl = settings.portalUrl,
                        foregroundMonitoringEnabled = settings.foregroundMonitoringEnabled,
                        autoDiscoverEndpoint = settings.autoDiscoverEndpoint,
                        autoPauseOffCampus = settings.autoPauseOffCampus,
                        maxRetries = settings.maxRetries
                    )
                }
            }
        }

        viewModelScope.launch {
            val creds = repository.getCredentials()
            if (creds != null) {
                _uiState.update {
                    it.copy(
                        username = creds.username,
                        password = creds.password,
                        hasCredentials = true
                    )
                }
            }
        }
    }

    fun onUsernameChanged(user: String) {
        _uiState.update { it.copy(username = user) }
    }

    fun onPasswordChanged(pass: String) {
        _uiState.update { it.copy(password = pass) }
    }

    fun onPortalUrlChanged(url: String) {
        _uiState.update { it.copy(portalUrl = url) }
    }

    fun toggleAutoDiscoverEndpoint(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoDiscoverEndpoint(enabled) }
    }

    fun toggleAutoPauseOffCampus(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoPauseOffCampus(enabled) }
    }

    fun setMaxRetries(retries: Int) {
        viewModelScope.launch { repository.setMaxRetries(retries) }
    }

    fun saveCredentials() {
        val user = _uiState.value.username.trim()
        val pass = _uiState.value.password
        if (user.isBlank() || pass.isBlank()) {
            _uiState.update { it.copy(infoMessage = "Please enter both Roll Number and Password.", isErrorMessage = true) }
            return
        }

        viewModelScope.launch {
            repository.saveCredentials(UserCredentials(user, pass))
            _uiState.update {
                it.copy(
                    hasCredentials = true,
                    infoMessage = "Credentials securely saved in hardware Keystore.",
                    isErrorMessage = false
                )
            }
        }
    }

    fun clearCredentials() {
        viewModelScope.launch {
            repository.clearCredentials()
            _uiState.update {
                it.copy(
                    username = "",
                    password = "",
                    hasCredentials = false,
                    infoMessage = "Credentials cleared from Keystore.",
                    isErrorMessage = false
                )
            }
        }
    }

    fun toggleAutoLogin(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoLogin(enabled)
        }
    }

    fun toggleForegroundMonitoring(context: Context, enabled: Boolean) {
        viewModelScope.launch {
            repository.setForegroundMonitoring(enabled)
            if (enabled) {
                NetworkMonitoringService.start(context)
            } else {
                NetworkMonitoringService.stop(context)
            }
        }
    }

    fun addTargetSsid(newSsid: String) {
        val trimmed = newSsid.trim()
        if (trimmed.isNotBlank() && !_uiState.value.targetSsids.contains(trimmed)) {
            val updated = _uiState.value.targetSsids + trimmed
            viewModelScope.launch {
                repository.setTargetSsids(updated)
            }
        }
    }

    fun removeTargetSsid(ssid: String) {
        val updated = _uiState.value.targetSsids.filter { it != ssid }
        viewModelScope.launch {
            repository.setTargetSsids(updated)
        }
    }

    fun resetDefaultSsids() {
        viewModelScope.launch {
            repository.setTargetSsids(AppSettings.DEFAULT_TARGET_SSIDS)
            _uiState.update {
                it.copy(infoMessage = "Restored default campus SSIDs.", isErrorMessage = false)
            }
        }
    }

    fun savePortalUrl() {
        val url = _uiState.value.portalUrl.trim()
        if (url.startsWith("http://") || url.startsWith("https://")) {
            viewModelScope.launch {
                repository.setPortalUrl(url)
                _uiState.update { it.copy(infoMessage = "Portal URL saved.", isErrorMessage = false) }
            }
        } else {
            _uiState.update { it.copy(infoMessage = "Portal URL must start with http:// or https://", isErrorMessage = true) }
        }
    }

    fun resetDefaultPortalUrl() {
        viewModelScope.launch {
            repository.setPortalUrl(AppSettings.DEFAULT_PORTAL_URL)
            _uiState.update {
                it.copy(
                    portalUrl = AppSettings.DEFAULT_PORTAL_URL,
                    infoMessage = "Restored default campus portal URL.",
                    isErrorMessage = false
                )
            }
        }
    }

    fun dismissInfo() {
        _uiState.update { it.copy(infoMessage = null) }
    }
}
