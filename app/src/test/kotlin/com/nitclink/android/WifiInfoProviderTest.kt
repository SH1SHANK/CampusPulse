package com.nitclink.android

import com.nitclink.android.network.monitor.WifiInfoProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WifiInfoProviderTest {

    private lateinit var provider: WifiInfoProvider
    private val defaultTargetSsids = listOf("MBH2_WiFi", "MBH_2_WiFi", "NITC_WLAN", "Hostel_WiFi")

    @Before
    fun setUp() {
        provider = WifiInfoProvider()
    }

    @Test
    fun `cleanSsid removes quotes and whitespace`() {
        assertEquals("MBH2_WiFi", provider.cleanSsid("\"MBH2_WiFi\""))
        assertEquals("MBH_2_WiFi", provider.cleanSsid("\"MBH_2_WiFi\""))
        assertEquals("NITC_WLAN", provider.cleanSsid("  \"NITC_WLAN\"  "))
        assertEquals("Plain_SSID", provider.cleanSsid("Plain_SSID"))
        assertEquals(null, provider.cleanSsid(null))
        assertEquals("", provider.cleanSsid("\"\""))
    }

    @Test
    fun `isNitcCampusNetwork matches unredacted target SSID directly`() {
        val matchesMbh2 = provider.isNitcCampusNetwork(
            cleanSsid = "MBH2_WiFi",
            isRedacted = false,
            gateway = "192.168.1.1",
            targetSsids = defaultTargetSsids
        )
        assertTrue(matchesMbh2)

        val matches = provider.isNitcCampusNetwork(
            cleanSsid = "MBH_2_WiFi",
            isRedacted = false,
            gateway = "192.168.1.1",
            targetSsids = defaultTargetSsids
        )
        assertTrue(matches)
    }

    @Test
    fun `isNitcCampusNetwork rejects unredacted non-target SSID even if gateway unknown`() {
        val matches = provider.isNitcCampusNetwork(
            cleanSsid = "Home_Network",
            isRedacted = false,
            gateway = "192.168.1.1",
            targetSsids = defaultTargetSsids
        )
        assertFalse(matches)
    }

    @Test
    fun `isNitcCampusNetwork matches campus keyword in SSID even if not in explicit list`() {
        val matchesMbh1 = provider.isNitcCampusNetwork(
            cleanSsid = "MBH1_WiFi",
            isRedacted = false,
            gateway = "172.20.28.1",
            targetSsids = defaultTargetSsids
        )
        assertTrue(matchesMbh1)

        val matchesMegaHostel = provider.isNitcCampusNetwork(
            cleanSsid = "Mega_Hostel_BlockA",
            isRedacted = false,
            gateway = "172.20.28.1",
            targetSsids = defaultTargetSsids
        )
        assertTrue(matchesMegaHostel)
    }

    @Test
    fun `isNitcCampusNetwork falls back to 172_20_0_0 slash 16 gateway when SSID is redacted`() {
        // Redacted SSID: <unknown ssid>
        val matchesHostel = provider.isNitcCampusNetwork(
            cleanSsid = "<unknown ssid>",
            isRedacted = true,
            gateway = "172.20.28.1", // Standard NITC hostel gateway
            targetSsids = defaultTargetSsids
        )
        assertTrue("Gateway 172.20.28.1 should match NITC 172.20.0.0/16 subnet", matchesHostel)

        val matchesAcademic = provider.isNitcCampusNetwork(
            cleanSsid = null,
            isRedacted = true,
            gateway = "172.20.24.1", // Standard NITC academic/campus gateway
            targetSsids = defaultTargetSsids
        )
        assertTrue("Gateway 172.20.24.1 should match NITC 172.20.0.0/16 subnet", matchesAcademic)

        val rejectsDockerOrHome = provider.isNitcCampusNetwork(
            cleanSsid = null,
            isRedacted = true,
            gateway = "172.17.0.1",
            targetSsids = defaultTargetSsids
        )
        assertFalse("172.17.0.1 should not match tightened 172.20.0.0/16 subnet", rejectsDockerOrHome)
    }

    @Test
    fun `isNitcCampusNetwork rejects non-campus gateways when SSID is redacted`() {
        val matchesHome = provider.isNitcCampusNetwork(
            cleanSsid = "<unknown ssid>",
            isRedacted = true,
            gateway = "192.168.1.1",
            targetSsids = defaultTargetSsids
        )
        assertFalse(matchesHome)

        val matchesMobileHotspot = provider.isNitcCampusNetwork(
            cleanSsid = null,
            isRedacted = true,
            gateway = "10.0.0.1",
            targetSsids = defaultTargetSsids
        )
        assertFalse(matchesMobileHotspot)
    }
}
