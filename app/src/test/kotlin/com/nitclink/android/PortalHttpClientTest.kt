package com.nitclink.android

import com.nitclink.android.portal.client.PortalHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PortalHttpClientTest {

    private lateinit var client: PortalHttpClient

    @Before
    fun setUp() {
        client = PortalHttpClient()
    }

    @Test
    fun `isAllowedOrigin permits matching host and port`() {
        val portalUrl = "http://172.20.28.1:8002/index.php?zone=hostelzone"
        assertTrue(client.isAllowedOrigin("http://172.20.28.1:8002/", portalUrl))
        assertTrue(client.isAllowedOrigin("http://172.20.28.1:8002/index.php?zone=hostelzone", portalUrl))
    }

    @Test
    fun `isAllowedOrigin blocks mismatched host, non-portal port, or protocol`() {
        val portalUrl = "http://172.20.28.1:8002/index.php?zone=hostelzone"
        // Different host
        assertFalse(client.isAllowedOrigin("http://1.1.1.1:8002/", portalUrl))
        assertFalse(client.isAllowedOrigin("http://evil.com:8002/", portalUrl))
        // Non-portal port
        assertFalse(client.isAllowedOrigin("http://172.20.28.1:9999/", portalUrl))
        // Non-HTTP protocol
        assertFalse(client.isAllowedOrigin("ftp://172.20.28.1:8002/", portalUrl))
        // Malformed URL
        assertFalse(client.isAllowedOrigin("not-a-valid-url", portalUrl))
        // Campus academic gateway on 172.20.24.1:8002 is allowed
        assertTrue(client.isAllowedOrigin("http://172.20.24.1:8002/index.php?zone=academic", portalUrl))
    }

    @Test
    fun `extractHiddenFields extracts hidden inputs from captive portal html`() {
        val html = """
            <!DOCTYPE html>
            <html>
            <body>
            <form method="post" action=":8002/index.php?zone=hostelzone">
                <input name="zone" type="hidden" value="hostelzone" />
                <input name="redirurl" type="hidden" value="http://captive.apple.com/hotspot-detect.html" />
                <input name="auth_user" type="text" />
                <input name="auth_pass" type="password" />
                <input type="hidden" name="magic_token" value="abc123xyz" />
                <input name="accept" type="submit" value="Continue" />
            </form>
            </body>
            </html>
        """.trimIndent()

        val fields = client.extractHiddenFields(html)
        assertEquals(3, fields.size)
        assertEquals("hostelzone", fields["zone"])
        assertEquals("http://captive.apple.com/hotspot-detect.html", fields["redirurl"])
        assertEquals("abc123xyz", fields["magic_token"])
        assertNull(fields["auth_user"])
        assertNull(fields["auth_pass"])
    }

    @Test
    fun `extractFormAction resolves relative and absolute action urls`() {
        val pageUrl = "http://172.20.28.1:8002/index.php?zone=hostelzone"
        val htmlRelative = """<form method="post" action="index.php?zone=hostelzone">"""
        val action = client.extractFormAction(htmlRelative, pageUrl)
        assertEquals("http://172.20.28.1:8002/index.php?zone=hostelzone", action)

        val htmlRootRelative = """<form method="post" action="/login">"""
        val action2 = client.extractFormAction(htmlRootRelative, pageUrl)
        assertEquals("http://172.20.28.1:8002/login", action2)

        val htmlPortRelative = """<form method="post" action=":8002/index.php?zone=hostelzone">"""
        val action3 = client.extractFormAction(htmlPortRelative, pageUrl)
        assertEquals("http://172.20.28.1:8002/index.php?zone=hostelzone", action3)

        val htmlNoForm = "<div>No form here</div>"
        assertEquals(pageUrl, client.extractFormAction(htmlNoForm, pageUrl))
    }

    @Test
    fun `extractLogoutId and extractZone correctly identify wedged sessions`() {
        val wedgedHtml = """
            <html>
            <body>
            <p>Your portal session is connected.</p>
            <form method="post" action="index.php?zone=hostelzone">
                <input type="hidden" name="logout_id" value="sess_7a8b9c" />
                <input type="hidden" name="zone" value="hostelzone" />
                <input type="submit" name="logout" value="Disconnect" />
            </form>
            </body>
            </html>
        """.trimIndent()

        val logoutId = client.extractLogoutId(wedgedHtml)
        val zone = client.extractZone(wedgedHtml)
        assertEquals("sess_7a8b9c", logoutId)
        assertEquals("hostelzone", zone)
    }

    @Test
    fun `extractErrorMessage parses pfSense error banner`() {
        val htmlWithError = """
            <div id="error-message">
                <strong>Invalid credentials specified.</strong>
            </div>
        """.trimIndent()

        val error = client.extractErrorMessage(htmlWithError)
        assertNotNull(error)
        assertTrue(error!!.contains("Invalid credentials specified"))
    }

    @Test
    fun `submitLogin rejects hidden fields matching admin WebGUI`() = kotlinx.coroutines.runBlocking {
        val constructor = android.net.Network::class.java.getDeclaredConstructor()
        constructor.isAccessible = true
        val dummyNetwork = constructor.newInstance()
        val adminHidden = mapOf("__csrf_magic" to "sid:123456789")
        val creds = com.nitclink.android.data.model.UserCredentials("testuser", "testpass")
        val result = client.submitLogin(
            dummyNetwork,
            "http://172.20.28.1:8002/index.php",
            "http://172.20.28.1:8002/index.php",
            adminHidden,
            creds
        )
        assertTrue(result is com.nitclink.android.portal.client.PortalSubmitResult.Failed)
        assertTrue((result as com.nitclink.android.portal.client.PortalSubmitResult.Failed).error.contains("Security check failed"))
    }
}
