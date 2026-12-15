package com.nitclink.android

import com.nitclink.android.data.security.KeystoreManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Base64

class KeystoreManagerTest {

    private lateinit var keystoreManager: KeystoreManager

    @Before
    fun setUp() {
        // Initializing with useAndroidKeyStore = false forces pure JVM fallback AES-GCM for unit tests
        keystoreManager = KeystoreManager(useAndroidKeyStore = false)
    }

    @Test
    fun `encrypt and decrypt roundtrip preserves original plaintext`() {
        val originalSecret = "B210999CS_SecretPassword#2026"
        val encrypted = keystoreManager.encrypt(originalSecret)

        assertNotEquals(originalSecret, encrypted)
        assertTrue(encrypted.isNotEmpty())

        val decrypted = keystoreManager.decrypt(encrypted)
        assertEquals(originalSecret, decrypted)
    }

    @Test
    fun `encrypt produces unique ciphertexts for identical plaintext due to random IV`() {
        val plaintext = "ConsistentRollNumber"
        val cipher1 = keystoreManager.encrypt(plaintext)
        val cipher2 = keystoreManager.encrypt(plaintext)

        assertNotEquals(cipher1, cipher2)
        assertEquals(plaintext, keystoreManager.decrypt(cipher1))
        assertEquals(plaintext, keystoreManager.decrypt(cipher2))
    }

    @Test
    fun `encrypt and decrypt empty string returns empty string`() {
        val encrypted = keystoreManager.encrypt("")
        assertEquals("", encrypted)

        val decrypted = keystoreManager.decrypt("")
        assertEquals("", decrypted)
    }

    @Test(expected = Exception::class)
    fun `decrypting tampered ciphertext throws authentication exception`() {
        val plaintext = "TamperResistanceTest"
        val encrypted = keystoreManager.encrypt(plaintext)

        val rawBytes = Base64.getDecoder().decode(encrypted)
        // Flip bits in the ciphertext portion
        rawBytes[rawBytes.size - 1] = (rawBytes[rawBytes.size - 1].toInt() xor 0xFF).toByte()
        val tamperedBase64 = Base64.getEncoder().encodeToString(rawBytes)

        keystoreManager.decrypt(tamperedBase64)
    }
}
