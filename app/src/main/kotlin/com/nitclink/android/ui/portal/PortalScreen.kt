package com.nitclink.android.ui.portal

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.nitclink.android.NitcLinkApp
import com.nitclink.android.data.model.LogLevel
import com.nitclink.android.data.model.UserCredentials
import com.nitclink.android.portal.client.PortalEndpointResolver
import com.nitclink.android.portal.webview.PortalEventListener
import com.nitclink.android.portal.webview.PortalJsBridge
import com.nitclink.android.ui.theme.AppIcons
import kotlinx.coroutines.flow.first

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalScreen(
    portalUrl: String,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as NitcLinkApp
    val connectivityManager = remember {
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var statusText by remember { mutableStateOf("Loading captive portal…") }
    var isLoading by remember { mutableStateOf(true) }
    var credentials by remember { mutableStateOf<UserCredentials?>(null) }

    LaunchedEffect(Unit) {
        credentials = app.credentialStore.getCredentials()
    }

    // Bind process to target network during portal interaction
    DisposableEffect(Unit) {
        val cm = connectivityManager
        val targetNetwork = app.networkMonitor.activeNetwork
            ?: cm.activeNetwork?.takeIf {
                cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            }
            ?: cm.allNetworks.firstOrNull {
                cm.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            }

        if (targetNetwork != null) {
            try {
                connectivityManager.bindProcessToNetwork(targetNetwork)
                app.logRepository.log(LogLevel.INFO, "WebView Bound", "Socket routing bound to Wi-Fi network: $targetNetwork")
            } catch (e: Exception) {
                app.logRepository.log(LogLevel.WARNING, "WebView Bind Warning", e.message ?: "")
            }
        }

        onDispose {
            try {
                connectivityManager.bindProcessToNetwork(null)
            } catch (_: Exception) {}
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Campus Portal", style = MaterialTheme.typography.titleMedium)
                        Text(statusText, style = MaterialTheme.typography.bodySmall)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = "Close Portal")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        try {
                            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(portalUrl)).apply {
                                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            app.logRepository.log(LogLevel.WARNING, "Browser Launch Failed", e.message ?: "")
                        }
                    }) {
                        Icon(AppIcons.OpenInNew, contentDescription = "Open in External Browser")
                    }
                    IconButton(onClick = { webViewInstance?.reload() }) {
                        Icon(AppIcons.Refresh, contentDescription = "Reload")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        webViewInstance = this

                        settings.apply {
                            javaScriptEnabled = true
                            domStorageEnabled = true
                            allowFileAccess = false
                            allowContentAccess = false
                            cacheMode = WebSettings.LOAD_NO_CACHE
                        }

                        val bridge = PortalJsBridge(object : PortalEventListener {
                            override fun onFormDetected() {
                                statusText = "Form located. Injecting credentials…"
                                app.logRepository.log(LogLevel.INFO, "Portal Form Located", "Injected login fields")
                            }

                            override fun onAlreadyAuthenticated() {
                                statusText = "Already authenticated on Wi-Fi."
                                app.logRepository.log(LogLevel.SUCCESS, "Portal Status", "Active session detected")
                            }

                            override fun onCaptchaDetected() {
                                statusText = "Manual verification required (CAPTCHA/2FA)."
                                app.logRepository.log(LogLevel.WARNING, "Portal Challenge", "Manual action required")
                            }

                            override fun onAuthError(error: String) {
                                statusText = "Portal error: $error"
                                app.logRepository.log(LogLevel.ERROR, "Portal Rejection", error)
                            }

                            override fun onSubmissionInitiated() {
                                statusText = "Credentials submitted. Waiting for response…"
                                app.logRepository.log(LogLevel.INFO, "Credentials Submitted", "Clicked login button")
                            }
                        })

                        addJavascriptInterface(bridge, PortalJsBridge.INTERFACE_NAME)

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                val dest = request?.url?.toString() ?: return false
                                val host = request.url?.host?.lowercase() ?: ""
                                val isSafeProbe = host == "captive.apple.com" || host == "connectivitycheck.gstatic.com"
                                return if (PortalEndpointResolver.isAllowedOrigin(dest, portalUrl) || isSafeProbe) {
                                    false
                                } else {
                                    app.logRepository.log(LogLevel.WARNING, "Navigation Blocked", "Untrusted domain: $dest")
                                    true
                                }
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                super.onReceivedError(view, request, error)
                                if (request?.isForMainFrame == true) {
                                    isLoading = false
                                    val desc = error?.description?.toString() ?: "Connection error"
                                    statusText = "Failed to load: $desc"
                                    app.logRepository.log(
                                        LogLevel.ERROR,
                                        "WebView Error",
                                        "Code: ${error?.errorCode} ($desc) on ${request.url}"
                                    )
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                isLoading = false
                                statusText = "Portal loaded"

                                // Only inject credentials on verified campus portal origins
                                val currentUrl = url ?: return
                                if (!PortalEndpointResolver.isAllowedOrigin(currentUrl, portalUrl)) return

                                val creds = credentials
                                if (creds != null && creds.isValid()) {
                                    val script = PortalJsBridge.getInjectionScript(creds.username, creds.password)
                                    view?.evaluateJavascript(script, null)
                                }
                            }
                        }

                        if (PortalEndpointResolver.isAllowedOrigin(portalUrl, portalUrl)) {
                            loadUrl(portalUrl)
                        } else {
                            statusText = "Blocked untrusted portal URL"
                        }
                    }
                }
            )
        }
    }
}
