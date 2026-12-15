package com.nitclink.android

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.ui.theme.NITCLinkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val app = application as NitcLinkApp
        val notificationGranted = permissions[Manifest.permission.POST_NOTIFICATIONS] ?: false
        val fineLocationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        app.logRepository.log(
            LogLevel.INFO,
            "Permissions Updated",
            "Notification: $notificationGranted, Location: $fineLocationGranted"
        )
        app.networkMonitor.refreshState()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        splashScreen.setOnExitAnimationListener { splashView ->
            splashView.iconView.animate()
                .scaleX(1.08f)
                .scaleY(1.08f)
                .alpha(0f)
                .setDuration(220L)
                .withEndAction { splashView.remove() }
                .start()
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as NitcLinkApp
        var initialScreen: AppScreen = AppScreen.Home

        requestRequiredPermissions()

        // Process incoming captive portal intent or notification action
        if (intent != null) {
            val action = intent.action
            val extraAction = intent.getStringExtra("EXTRA_ACTION")

            if (action == "android.net.conn.CAPTIVE_PORTAL") {
                val network = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(ConnectivityManager.EXTRA_NETWORK, Network::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(ConnectivityManager.EXTRA_NETWORK)
                }

                app.logRepository.log(
                    LogLevel.INFO,
                    "Captive Portal Intent",
                    "Received system captive portal intent for network: $network"
                )

                CoroutineScope(Dispatchers.Main).launch {
                    val settings = app.settingsDataStore.appSettings.first()
                    if (settings.autoLoginEnabled) {
                        app.loginCoordinator.executeLogin(network, isManual = false)
                    } else {
                        initialScreen = AppScreen.Portal
                    }
                }
            } else if (extraAction == "LOGIN") {
                initialScreen = AppScreen.Portal
            }
        }

        setContent {
            NITCLinkTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    MainNavigation(app = app, initialScreen = initialScreen)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }

    private fun requestRequiredPermissions() {
        val permissionsToRequest = mutableListOf<String>()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            permissionsToRequest.add(Manifest.permission.ACCESS_FINE_LOCATION)
            permissionsToRequest.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        }

        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }
}
