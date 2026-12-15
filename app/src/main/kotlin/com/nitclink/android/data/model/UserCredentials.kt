package com.nitclink.android.data.model

data class UserCredentials(
    val username: String,
    val password: String
) {
    fun isValid(): Boolean = username.isNotBlank() && password.isNotBlank()
}
