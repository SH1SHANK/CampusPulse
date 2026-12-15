package com.nitclink.android.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nitclink.android.data.model.ConnectionDetails
import com.nitclink.android.data.model.NetworkState
import com.nitclink.android.data.repository.NitcLinkRepository
import com.nitclink.android.portal.coordinator.LoginResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val connectionDetails: ConnectionDetails = ConnectionDetails(state = NetworkState.IDLE),
    val autoLoginEnabled: Boolean = false,
    val hasCredentials: Boolean = false,
    val isConnecting: Boolean = false,
    val lastLoginTimestamp: Long? = null,
    val lastVerifiedTimestamp: Long? = null,
    val statusBanner: String? = null,
    val isErrorBanner: Boolean = false
)

class HomeViewModel(
    private val repository: NitcLinkRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.connectionState.collectLatest { details ->
                _uiState.update { it.copy(connectionDetails = details) }
            }
        }

        viewModelScope.launch {
            repository.appSettings.collectLatest { settings ->
                _uiState.update { it.copy(autoLoginEnabled = settings.autoLoginEnabled) }
            }
        }

        viewModelScope.launch {
            repository.lastLoginTimestamp.collectLatest { time ->
                _uiState.update { it.copy(lastLoginTimestamp = time) }
            }
        }

        viewModelScope.launch {
            repository.lastVerifiedTimestamp.collectLatest { time ->
                _uiState.update { it.copy(lastVerifiedTimestamp = time) }
            }
        }

        viewModelScope.launch {
            repository.loginState.collectLatest { result ->
                when (result) {
                    is LoginResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isConnecting = false,
                                statusBanner = result.message,
                                isErrorBanner = false
                            )
                        }
                    }
                    is LoginResult.Rejected -> {
                        _uiState.update {
                            it.copy(
                                isConnecting = false,
                                statusBanner = "Authentication rejected: ${result.reason}",
                                isErrorBanner = true
                            )
                        }
                    }
                    is LoginResult.ConcurrentLimit -> {
                        _uiState.update {
                            it.copy(
                                isConnecting = false,
                                statusBanner = "Maximum concurrent login sessions reached for account",
                                isErrorBanner = true
                            )
                        }
                    }
                    is LoginResult.RequiresManualAction -> {
                        _uiState.update {
                            it.copy(
                                isConnecting = false,
                                statusBanner = "Manual action required (${result.challenge})",
                                isErrorBanner = true
                            )
                        }
                    }
                    is LoginResult.Unreachable -> {
                        _uiState.update {
                            it.copy(
                                isConnecting = false,
                                statusBanner = result.message,
                                isErrorBanner = true
                            )
                        }
                    }
                    is LoginResult.Failed -> {
                        _uiState.update {
                            it.copy(
                                isConnecting = false,
                                statusBanner = result.error,
                                isErrorBanner = true
                            )
                        }
                    }
                    null -> {
                        _uiState.update { it.copy(isConnecting = false) }
                    }
                }
            }
        }

        checkCredentials()
    }

    fun checkCredentials() {
        viewModelScope.launch {
            val hasCreds = repository.hasCredentials()
            _uiState.update { it.copy(hasCredentials = hasCreds) }
        }
    }

    fun onConnectClicked() {
        _uiState.update { it.copy(isConnecting = true, statusBanner = "Connecting to campus Wi-Fi…", isErrorBanner = false) }
        repository.triggerManualLogin()
    }

    fun onAutoLoginToggled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoLogin(enabled)
        }
    }

    fun onRefreshClicked() {
        repository.refreshNetworkState()
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }
}
