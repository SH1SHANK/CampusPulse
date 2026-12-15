package com.nitclink.android.portal.client

import com.nitclink.android.data.model.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortalEndpointResolverTest {

    @Test
    fun `allows hostel and academic 172_20 campus gateways`() {
        assertTrue(PortalEndpointResolver.isAllowedOrigin("http://172.20.28.1:8002/index.php?zone=hostelzone"))
        assertTrue(PortalEndpointResolver.isAllowedOrigin("http://172.20.24.1:8002/index.php?zone=campus"))
        assertTrue(PortalEndpointResolver.isAllowedOrigin("http://172.20.16.1:8002/"))
    }

    @Test
    fun `blocks external or non-campus origins`() {
        assertFalse(PortalEndpointResolver.isAllowedOrigin("http://evil.example.com:8002/"))
        assertFalse(PortalEndpointResolver.isAllowedOrigin("http://192.168.1.1:8002/"))
        assertFalse(PortalEndpointResolver.isAllowedOrigin("http://172.17.0.1:8002/"))
    }

    @Test
    fun `candidateUrls prioritizes captive redirect then configured then gateway`() {
        val candidates = PortalEndpointResolver.candidateUrls(
            configuredUrl = AppSettings.DEFAULT_PORTAL_URL,
            discoveredRedirectUrl = "http://172.20.24.1:8002/index.php?zone=academic",
            gatewayIp = "172.20.24.1",
            autoDiscover = true
        )
        assertEquals("http://172.20.24.1:8002/index.php?zone=academic", candidates[0])
        assertEquals(AppSettings.DEFAULT_PORTAL_URL, candidates[1])
        assertTrue(candidates.contains("http://172.20.24.1:8002/"))
    }
}
