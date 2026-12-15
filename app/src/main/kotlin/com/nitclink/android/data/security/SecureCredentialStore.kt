package com.nitclink.android.data.security

import com.nitclink.android.data.model.UserCredentials
import com.nitclink.android.data.preferences.SettingsDataStore
import kotlinx.coroutines.flow.first

interface CredentialStore {
    suspend fun saveCredentials(credentials: UserCredentials)
    suspend fun getCredentials(): UserCredentials?
    suspend fun clearCredentials()
    suspend fun hasCredentials(): Boolean
}

class SecureCredentialStore(
    private val keystoreManager: KeystoreManager,
    private val dataStore: SettingsDataStore
) : CredentialStore {

    override suspend fun saveCredentials(credentials: UserCredentials) {
        val encryptedUser = keystoreManager.encrypt(credentials.username)
        val encryptedPass = keystoreManager.encrypt(credentials.password)
        dataStore.saveEncryptedCredentials(encryptedUser, encryptedPass)
    }

    override suspend fun getCredentials(): UserCredentials? {
        val (encryptedUser, encryptedPass) = dataStore.getEncryptedCredentials().first()
        if (encryptedUser.isNullOrEmpty() || encryptedPass.isNullOrEmpty()) {
            return null
        }
        return try {
            val user = keystoreManager.decrypt(encryptedUser)
            val pass = keystoreManager.decrypt(encryptedPass)
            if (user.isNotBlank() && pass.isNotBlank()) {
                UserCredentials(user, pass)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun clearCredentials() {
        dataStore.clearEncryptedCredentials()
    }

    override suspend fun hasCredentials(): Boolean {
        val (encryptedUser, encryptedPass) = dataStore.getEncryptedCredentials().first()
        return !encryptedUser.isNullOrEmpty() && !encryptedPass.isNullOrEmpty()
    }
}
