package com.nitclink.android.portal.coordinator

sealed class LoginResult {
    data class Success(val message: String = "Authentication verified") : LoginResult()
    data class Rejected(val reason: String) : LoginResult()
    data object ConcurrentLimit : LoginResult()
    data class RequiresManualAction(val challenge: String) : LoginResult()
    data class Unreachable(val message: String) : LoginResult()
    data class Failed(val error: String) : LoginResult()
}
