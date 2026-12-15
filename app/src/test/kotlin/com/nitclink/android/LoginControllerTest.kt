package com.nitclink.android

import com.nitclink.android.data.model.UserCredentials
import com.nitclink.android.data.preferences.PersistedControllerState
import com.nitclink.android.portal.controller.ControllerConfig
import com.nitclink.android.portal.controller.ControllerDecision
import com.nitclink.android.portal.controller.LoginController
import com.nitclink.android.portal.controller.NetworkFacts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginControllerTest {

    private val defaultConfig = ControllerConfig(
        maxLoginsPerHour = 10,
        maxDisconnectsPerHour = 3,
        autoLoginEnabled = true,
        minDisconnectCooldownMs = 60_000L
    )

    private val baseTargetFacts = NetworkFacts(
        hasWifi = true,
        isTargetNetwork = true,
        ssid = "MBH2_WiFi",
        gateway = "172.20.28.1",
        hasCaptivePortalCapability = true,
        isValidatedCapability = false,
        appleProbeSuccess = false,
        isPortalReachable = true,
        isDnsWorking = true,
        isUpstreamOutage = false
    )

    private val creds = UserCredentials("b210000cs", "secretpassword")
    private val credHash = LoginController.hashCredentials(creds)

    @Test
    fun `decide returns Healthy when connection is already validated`() {
        val facts = baseTargetFacts.copy(
            isValidatedCapability = true,
            appleProbeSuccess = true
        )
        val decision = LoginController.decide(
            facts = facts,
            persisted = PersistedControllerState(),
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.Healthy)
    }

    @Test
    fun `decide returns DoNothing when no Wi-Fi is connected`() {
        val facts = baseTargetFacts.copy(hasWifi = false)
        val decision = LoginController.decide(
            facts = facts,
            persisted = PersistedControllerState(),
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.DoNothing)
        assertTrue((decision as ControllerDecision.DoNothing).reason.contains("No Wi-Fi"))
    }

    @Test
    fun `decide returns DoNothing when connected to non-target network`() {
        val facts = baseTargetFacts.copy(isTargetNetwork = false, ssid = "Home_Fiber")
        val decision = LoginController.decide(
            facts = facts,
            persisted = PersistedControllerState(),
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.DoNothing)
        assertTrue((decision as ControllerDecision.DoNothing).reason.contains("Connected to non-campus"))
    }

    @Test
    fun `decide returns AttemptLogin when captive portal detected and auto-login is enabled`() {
        val decision = LoginController.decide(
            facts = baseTargetFacts,
            persisted = PersistedControllerState(),
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.AttemptLogin)
    }

    @Test
    fun `decide returns DoNothing when auto-login is disabled`() {
        val config = defaultConfig.copy(autoLoginEnabled = false)
        val decision = LoginController.decide(
            facts = baseTargetFacts,
            persisted = PersistedControllerState(),
            config = config,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.DoNothing)
        assertTrue((decision as ControllerDecision.DoNothing).reason.contains("disabled"))
    }

    @Test
    fun `decide returns Blocked when credentials were rejected and hash matches`() {
        val persisted = PersistedControllerState(
            isBlockedDueToRejection = true,
            blockedCredentialHash = credHash
        )
        val decision = LoginController.decide(
            facts = baseTargetFacts,
            persisted = persisted,
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.Blocked)
        assertTrue((decision as ControllerDecision.Blocked).reason.contains("rejected"))
    }

    @Test
    fun `decide unblocks and attempts login when user changed credentials`() {
        val persisted = PersistedControllerState(
            isBlockedDueToRejection = true,
            blockedCredentialHash = "old_wrong_hash"
        )
        val decision = LoginController.decide(
            facts = baseTargetFacts,
            persisted = persisted,
            config = defaultConfig,
            currentCredHash = credHash
        )
        // Since currentCredHash != old_wrong_hash, it is NOT blocked!
        assertTrue(decision is ControllerDecision.AttemptLogin)
    }

    @Test
    fun `decide blocks when hourly login budget is exhausted`() {
        val persisted = PersistedControllerState(
            hourlyLoginCount = 10,
            windowStartTimestamp = System.currentTimeMillis() - 1000L
        )
        val decision = LoginController.decide(
            facts = baseTargetFacts,
            persisted = persisted,
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.Blocked)
        assertTrue((decision as ControllerDecision.Blocked).reason.contains("Hourly login limit reached"))
    }

    @Test
    fun `decide with isManual overrides rejection block and hourly budget`() {
        val persisted = PersistedControllerState(
            isBlockedDueToRejection = true,
            blockedCredentialHash = credHash,
            hourlyLoginCount = 15
        )
        val decision = LoginController.decide(
            facts = baseTargetFacts,
            persisted = persisted,
            config = defaultConfig,
            currentCredHash = credHash,
            isManual = true
        )
        assertTrue(decision is ControllerDecision.AttemptLogin)
        assertTrue((decision as ControllerDecision.AttemptLogin).reason.contains("Manual"))
    }

    @Test
    fun `decide detects upstream outage`() {
        val facts = baseTargetFacts.copy(
            isUpstreamOutage = true
        )
        val decision = LoginController.decide(
            facts = facts,
            persisted = PersistedControllerState(),
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.WaitUpstreamOutage)
    }

    @Test
    fun `decide detects DNS resolution failure`() {
        val facts = baseTargetFacts.copy(
            isDnsWorking = false
        )
        val decision = LoginController.decide(
            facts = facts,
            persisted = PersistedControllerState(),
            config = defaultConfig,
            currentCredHash = credHash
        )
        assertTrue(decision is ControllerDecision.WaitDnsIssue)
    }

    @Test
    fun `canDisconnectWedged respects budget and cooldown`() {
        val now = 100_000L
        val config = defaultConfig

        // 1. Initial state -> allowed
        val state1 = PersistedControllerState(
            hourlyDisconnectCount = 0,
            lastWedgedDisconnectTimestamp = 0L
        )
        assertTrue(LoginController.canDisconnectWedged(state1, config, now))

        // 2. Cooldown not passed (only 30s elapsed, needs 60s) -> disallowed
        val state2 = PersistedControllerState(
            hourlyDisconnectCount = 1,
            lastWedgedDisconnectTimestamp = now - 30_000L
        )
        assertFalse(LoginController.canDisconnectWedged(state2, config, now))

        // 3. Cooldown passed (70s elapsed) -> allowed
        val state3 = PersistedControllerState(
            hourlyDisconnectCount = 1,
            lastWedgedDisconnectTimestamp = now - 70_000L
        )
        assertTrue(LoginController.canDisconnectWedged(state3, config, now))

        // 4. Budget exhausted (3 disconnects) -> disallowed even if cooldown elapsed
        val state4 = PersistedControllerState(
            hourlyDisconnectCount = 3,
            lastWedgedDisconnectTimestamp = now - 120_000L
        )
        assertFalse(LoginController.canDisconnectWedged(state4, config, now))
    }

    @Test
    fun `hashCredentials produces consistent SHA-256 hex string`() {
        val hash1 = LoginController.hashCredentials(UserCredentials("user1", "pass1"))
        val hash2 = LoginController.hashCredentials(UserCredentials("user1", "pass1"))
        val hash3 = LoginController.hashCredentials(UserCredentials("user2", "pass1"))

        assertEquals(hash1, hash2)
        assertNotEquals(hash1, hash3)
        assertEquals(64, hash1?.length)
    }
}
