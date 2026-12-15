package com.nitclink.android

import kotlinx.serialization.Serializable

@Serializable
sealed class AppScreen {
    @Serializable data object Home : AppScreen()
    @Serializable data object Onboarding : AppScreen()
    @Serializable data object Settings : AppScreen()
    @Serializable data object Diagnostics : AppScreen()
    @Serializable data object Portal : AppScreen()
}
