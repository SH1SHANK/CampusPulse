package com.nitclink.android

import com.nitclink.android.data.model.UserCredentials
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserCredentialsTest {

    @Test
    fun `isValid returns true for non-empty credentials`() {
        val creds = UserCredentials("B210555CS", "Pass123")
        assertTrue(creds.isValid())
    }

    @Test
    fun `isValid returns false when username is blank`() {
        val creds = UserCredentials("   ", "Pass123")
        assertFalse(creds.isValid())
    }

    @Test
    fun `isValid returns false when password is blank`() {
        val creds = UserCredentials("B210555CS", "")
        assertFalse(creds.isValid())
    }
}
