package com.nitclink.android

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.nitclink.android.ui.diagnostics.DiagnosticsScreen
import com.nitclink.android.ui.diagnostics.DiagnosticsViewModel
import com.nitclink.android.ui.home.HomeScreen
import com.nitclink.android.ui.home.HomeViewModel
import com.nitclink.android.ui.onboarding.OnboardingScreen
import com.nitclink.android.ui.portal.PortalScreen
import com.nitclink.android.ui.settings.SettingsScreen
import com.nitclink.android.ui.settings.SettingsViewModel
import com.nitclink.android.ui.splash.SplashIntro
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun MainNavigation(
    app: NitcLinkApp,
    initialScreen: AppScreen = AppScreen.Home
) {
    val backStack = remember { mutableStateListOf<AppScreen>(initialScreen) }
    val currentScreen = backStack.lastOrNull() ?: AppScreen.Home
    var showSplashIntro by remember { mutableStateOf(initialScreen == AppScreen.Home) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(initialScreen) {
        if (initialScreen == AppScreen.Home) {
            val settings = app.settingsDataStore.appSettings.first()
            if (!settings.onboardingCompleted && !backStack.contains(AppScreen.Onboarding)) {
                backStack.add(AppScreen.Onboarding)
            }
        }
    }

    val homeViewModel: HomeViewModel = viewModel { HomeViewModel(app.repository) }
    val settingsViewModel: SettingsViewModel = viewModel { SettingsViewModel(app.repository) }
    val diagnosticsViewModel: DiagnosticsViewModel = viewModel { DiagnosticsViewModel(app.repository) }

    BackHandler(enabled = backStack.size > 1) {
        backStack.removeAt(backStack.lastIndex)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = currentScreen,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val isForward = targetState != AppScreen.Home
                if (isForward) {
                    // Spatial forward push: 260ms ease-out from right
                    (slideInHorizontally(animationSpec = tween(260, easing = FastOutSlowInEasing)) { it / 5 } +
                        fadeIn(animationSpec = tween(220)))
                        .togetherWith(
                            slideOutHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it / 16 } +
                                fadeOut(animationSpec = tween(160))
                        )
                } else {
                    // Fast closing on back: 160ms ease-in out to right
                    (slideInHorizontally(animationSpec = tween(220, easing = FastOutSlowInEasing)) { -it / 16 } +
                        fadeIn(animationSpec = tween(180)))
                        .togetherWith(
                            slideOutHorizontally(animationSpec = tween(160, easing = FastOutLinearInEasing)) { it / 5 } +
                                fadeOut(animationSpec = tween(140))
                        )
                }
            },
            label = "SpatialScreenTransition"
        ) { screen ->
            when (screen) {
                is AppScreen.Home -> {
                    HomeScreen(
                        viewModel = homeViewModel,
                        onNavigateSettings = { backStack.add(AppScreen.Settings) },
                        onNavigateDiagnostics = { backStack.add(AppScreen.Diagnostics) },
                        onNavigatePortal = { backStack.add(AppScreen.Portal) }
                    )
                }
                is AppScreen.Onboarding -> {
                    OnboardingScreen(
                        onComplete = { openSettings ->
                            scope.launch {
                                app.repository.setOnboardingCompleted(true)
                            }
                            backStack.removeAll { it is AppScreen.Onboarding }
                            if (openSettings) {
                                backStack.add(AppScreen.Settings)
                            }
                        }
                    )
                }
                is AppScreen.Settings -> {
                    SettingsScreen(
                        viewModel = settingsViewModel,
                        onNavigateBack = { backStack.removeAt(backStack.lastIndex) },
                        onReplayOnboarding = { backStack.add(AppScreen.Onboarding) }
                    )
                }
                is AppScreen.Diagnostics -> {
                    DiagnosticsScreen(
                        viewModel = diagnosticsViewModel,
                        onNavigateBack = { backStack.removeAt(backStack.lastIndex) }
                    )
                }
                is AppScreen.Portal -> {
                    val settingsState by app.settingsDataStore.appSettings.collectAsState(
                        initial = com.nitclink.android.data.model.AppSettings()
                    )
                    PortalScreen(
                        portalUrl = settingsState.portalUrl,
                        onNavigateBack = { backStack.removeAt(backStack.lastIndex) }
                    )
                }
            }
        }

        if (showSplashIntro) {
            SplashIntro(onFinished = { showSplashIntro = false })
        }
    }
}
