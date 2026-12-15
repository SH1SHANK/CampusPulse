package com.nitclink.android.network.classifier

import com.nitclink.android.data.model.NetworkState

class NetworkClassifier {

    /**
     * Classifies network status deterministically based on observed OS capabilities and probe results.
     */
    fun classify(
        hasWifi: Boolean,
        isTargetNetwork: Boolean,
        hasCaptivePortalCapability: Boolean,
        isValidatedCapability: Boolean,
        appleProbeSuccess: Boolean,
        isPortalReachable: Boolean,
        isProbing: Boolean = false
    ): NetworkState {
        if (!hasWifi) {
            return NetworkState.NO_WIFI
        }

        if (!isTargetNetwork) {
            return NetworkState.NON_TARGET_WIFI
        }

        if (isValidatedCapability || appleProbeSuccess) {
            return NetworkState.ONLINE
        }

        if (hasCaptivePortalCapability) {
            return if (isPortalReachable) {
                NetworkState.CAPTIVE_PORTAL_DETECTED
            } else {
                NetworkState.PORTAL_UNREACHABLE
            }
        }

        if (isProbing) {
            return NetworkState.CHECKING_CONNECTIVITY
        }

        return if (isPortalReachable) {
            NetworkState.CAPTIVE_PORTAL_DETECTED
        } else {
            NetworkState.PORTAL_UNREACHABLE
        }
    }
}
