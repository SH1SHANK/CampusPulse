package com.nitclink.android.data.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.nio.ByteBuffer
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed Android Keystore AES-GCM Encryptor.
 * Provides authenticated encryption for stored credentials.
 */
class KeystoreManager(
    private val keyAlias: String = DEFAULT_KEY_ALIAS,
    private val useAndroidKeyStore: Boolean = true
) {
    companion object {
        const val DEFAULT_KEY_ALIAS = "nitc_link_auth_key"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH = 12
        private const val GCM_TAG_LENGTH = 128
    }

    private var fallbackKey: SecretKey? = null

    init {
        try {
            if (useAndroidKeyStore) {
                initAndroidKeyStoreKey()
            } else {
                initFallbackKey()
            }
        } catch (_: Exception) {
            // In unit test JVM environments where AndroidKeyStore provider is absent
            initFallbackKey()
        }
    }

    private fun initAndroidKeyStoreKey() {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (!keyStore.containsAlias(keyAlias)) {
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()

            keyGenerator.init(spec)
            keyGenerator.generateKey()
        }
    }

    private fun initFallbackKey() {
        if (fallbackKey == null) {
            val keyGenerator = KeyGenerator.getInstance("AES")
            keyGenerator.init(256)
            fallbackKey = keyGenerator.generateKey()
        }
    }

    private fun getSecretKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val key = keyStore.getKey(keyAlias, null) as? SecretKey
            key ?: fallbackKey ?: throw IllegalStateException("Could not retrieve Keystore secret key")
        } catch (_: Exception) {
            fallbackKey ?: throw IllegalStateException("Could not retrieve fallback secret key")
        }
    }

    /**
     * Encrypts plaintext string returning Base64 string containing [IV (12 bytes) + Ciphertext + Tag].
     */
    fun encrypt(plaintext: String): String {
        if (plaintext.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey())
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))

        val combined = ByteBuffer.allocate(iv.size + ciphertext.size)
            .put(iv)
            .put(ciphertext)
            .array()

        return Base64.getEncoder().encodeToString(combined)
    }

    /**
     * Decrypts Base64 string containing [IV (12 bytes) + Ciphertext + Tag].
     */
    fun decrypt(encodedCiphertext: String): String {
        if (encodedCiphertext.isEmpty()) return ""
        val combined = Base64.getDecoder().decode(encodedCiphertext)
        if (combined.size < GCM_IV_LENGTH) {
            throw IllegalArgumentException("Invalid ciphertext length")
        }

        val buffer = ByteBuffer.wrap(combined)
        val iv = ByteArray(GCM_IV_LENGTH)
        buffer.get(iv)

        val ciphertext = ByteArray(buffer.remaining())
        buffer.get(ciphertext)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH, iv)
        cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), spec)

        val decryptedBytes = cipher.doFinal(ciphertext)
        return String(decryptedBytes, Charsets.UTF_8)
    }
}
