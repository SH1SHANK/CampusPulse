package com.nitclink.android

import com.nitclink.android.data.model.NetworkState
import com.nitclink.android.network.classifier.NetworkClassifier
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class NetworkClassifierTest {

    private lateinit var classifier: NetworkClassifier

    @Before
    fun setUp() {
        classifier = NetworkClassifier()
    }

    @Test
    fun `when no wifi, returns NO_WIFI`() {
        val result = classifier.classify(
            hasWifi = false,
            isTargetNetwork = false,
            hasCaptivePortalCapability = false,
            isValidatedCapability = false,
            appleProbeSuccess = false,
            isPortalReachable = false
        )
        assertEquals(NetworkState.NO_WIFI, result)
    }

    @Test
    fun `when connected to non-target wifi, returns NON_TARGET_WIFI`() {
        val result = classifier.classify(
            hasWifi = true,
            isTargetNetwork = false,
            hasCaptivePortalCapability = false,
            isValidatedCapability = false,
            appleProbeSuccess = false,
            isPortalReachable = false
        )
        assertEquals(NetworkState.NON_TARGET_WIFI, result)
    }

    @Test
    fun `when target wifi and validated capability, returns ONLINE`() {
        val result = classifier.classify(
            hasWifi = true,
            isTargetNetwork = true,
            hasCaptivePortalCapability = false,
            isValidatedCapability = true,
            appleProbeSuccess = false,
            isPortalReachable = false
        )
        assertEquals(NetworkState.ONLINE, result)
    }

    @Test
    fun `when target wifi and apple probe success, returns ONLINE`() {
        val result = classifier.classify(
            hasWifi = true,
            isTargetNetwork = true,
            hasCaptivePortalCapability = false,
            isValidatedCapability = false,
            appleProbeSuccess = true,
            isPortalReachable = false
        )
        assertEquals(NetworkState.ONLINE, result)
    }

    @Test
    fun `when target wifi with captive portal capability and portal reachable, returns CAPTIVE_PORTAL_DETECTED`() {
        val result = classifier.classify(
            hasWifi = true,
            isTargetNetwork = true,
            hasCaptivePortalCapability = true,
            isValidatedCapability = false,
            appleProbeSuccess = false,
            isPortalReachable = true
        )
        assertEquals(NetworkState.CAPTIVE_PORTAL_DETECTED, result)
    }

    @Test
    fun `when target wifi with captive portal capability but portal unreachable, returns PORTAL_UNREACHABLE`() {
        val result = classifier.classify(
            hasWifi = true,
            isTargetNetwork = true,
            hasCaptivePortalCapability = true,
            isValidatedCapability = false,
            appleProbeSuccess = false,
            isPortalReachable = false
        )
        assertEquals(NetworkState.PORTAL_UNREACHABLE, result)
    }

    @Test
    fun `when actively probing, returns CHECKING_CONNECTIVITY`() {
        val result = classifier.classify(
            hasWifi = true,
            isTargetNetwork = true,
            hasCaptivePortalCapability = false,
            isValidatedCapability = false,
            appleProbeSuccess = false,
            isPortalReachable = false,
            isProbing = true
        )
        assertEquals(NetworkState.CHECKING_CONNECTIVITY, result)
    }
}
