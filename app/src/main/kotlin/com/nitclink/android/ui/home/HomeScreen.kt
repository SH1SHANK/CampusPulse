package com.nitclink.android.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nitclink.android.data.model.NetworkState
import com.nitclink.android.ui.theme.AppIcons
import com.nitclink.android.ui.theme.NitcMotion
import com.nitclink.android.ui.theme.pressScale
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onNavigateSettings: () -> Unit,
    onNavigateDiagnostics: () -> Unit,
    onNavigatePortal: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    val netState = state.connectionDetails.state
    val isHealthy = netState == NetworkState.ONLINE || netState == NetworkState.LOGIN_SUCCESS
    val isAlert = netState == NetworkState.CAPTIVE_PORTAL_DETECTED ||
        netState == NetworkState.LOGIN_REJECTED ||
        netState == NetworkState.PORTAL_UNREACHABLE ||
        netState == NetworkState.REQUIRES_USER_ACTION

    val heroContainerColor by animateColorAsState(
        targetValue = when {
            isHealthy -> MaterialTheme.colorScheme.primaryContainer
            isAlert -> MaterialTheme.colorScheme.tertiaryContainer
            netState == NetworkState.NO_WIFI -> MaterialTheme.colorScheme.surfaceVariant
            else -> MaterialTheme.colorScheme.secondaryContainer
        },
        label = "HeroContainerColor"
    )

    val badgeLabel = when {
        netState == NetworkState.NO_WIFI -> "Wi-Fi Off"
        netState == NetworkState.NON_TARGET_WIFI -> "Off-Campus • Paused"
        isHealthy -> "Online"
        netState == NetworkState.CAPTIVE_PORTAL_DETECTED -> "Portal Login Ready"
        else -> "Campus Wi-Fi"
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = {
                    Text(
                        "CampusPulse",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceVariant
                ),
                actions = {
                    IconButton(onClick = onNavigateDiagnostics) {
                        Icon(AppIcons.Info, contentDescription = "Diagnostics")
                    }
                    IconButton(onClick = onNavigateSettings) {
                        Icon(AppIcons.Settings, contentDescription = "Settings")
                    }
                },
                scrollBehavior = scrollBehavior
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Animated Status Banner
            AnimatedVisibility(
                visible = state.statusBanner != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                state.statusBanner?.let { banner ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (state.isErrorBanner)
                                MaterialTheme.colorScheme.errorContainer
                            else
                                MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                if (state.isErrorBanner) AppIcons.Warning else AppIcons.CheckCircle,
                                contentDescription = null,
                                tint = if (state.isErrorBanner) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = banner,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.dismissBanner() }) {
                                Text("✕", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }

            // Expressive Hero Connection Card
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = heroContainerColor)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f)
                        ) {
                            Text(
                                text = badgeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        IconButton(onClick = { viewModel.onRefreshClicked() }) {
                            Icon(AppIcons.Refresh, contentDescription = "Refresh status")
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                AnimatedContent(
                                    targetState = netState,
                                    transitionSpec = {
                                        (scaleIn(initialScale = 0.72f, animationSpec = NitcMotion.pop()) +
                                            fadeIn(tween(180)))
                                            .togetherWith(
                                                scaleOut(targetScale = 0.85f, animationSpec = tween(110)) +
                                                    fadeOut(tween(110))
                                            )
                                    },
                                    label = "HeroIconSwap"
                                ) { current ->
                                    Icon(
                                        imageVector = when (current) {
                                            NetworkState.NO_WIFI -> AppIcons.WifiOff
                                            NetworkState.ONLINE, NetworkState.LOGIN_SUCCESS -> AppIcons.CheckCircle
                                            NetworkState.CAPTIVE_PORTAL_DETECTED, NetworkState.LOGIN_REJECTED -> AppIcons.Warning
                                            else -> AppIcons.Wifi
                                        },
                                        contentDescription = null,
                                        tint = if (current == NetworkState.ONLINE || current == NetworkState.LOGIN_SUCCESS)
                                            MaterialTheme.colorScheme.primary
                                        else
                                            MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = netState.userMessage,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "SSID: ${state.connectionDetails.ssid ?: "Not connected"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            state.connectionDetails.gateway?.let { gw ->
                                Text(
                                    text = "Gateway: $gw",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // Primary Expressive Action Buttons with tactile press spring
            val connectInteraction = remember { MutableInteractionSource() }
            val portalInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = { viewModel.onConnectClicked() },
                    enabled = !state.isConnecting && netState != NetworkState.NO_WIFI,
                    interactionSource = connectInteraction,
                    modifier = Modifier
                        .weight(1.4f)
                        .height(54.dp)
                        .pressScale(connectInteraction),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    if (state.isConnecting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (netState == NetworkState.SUBMITTING_CREDENTIALS ||
                                netState == NetworkState.VERIFYING_AUTHENTICATION ||
                                netState == NetworkState.WAITING_FOR_FORM
                            ) netState.userMessage else "Connecting…",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    } else {
                        Text("Connect Now", fontWeight = FontWeight.SemiBold)
                    }
                }

                FilledTonalButton(
                    onClick = onNavigatePortal,
                    interactionSource = portalInteraction,
                    modifier = Modifier
                        .weight(1f)
                        .height(54.dp)
                        .pressScale(portalInteraction),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(AppIcons.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Portal", fontWeight = FontWeight.Medium)
                }
            }

            // Auto-Login Expressive Card
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Auto-Login",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Automatically sign in across Hostel & Campus Wi-Fi, and pause off-campus",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = state.autoLoginEnabled,
                        onCheckedChange = { viewModel.onAutoLoginToggled(it) }
                    )
                }
            }

            // Missing Credentials Callout
            if (!state.hasCredentials) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    onClick = onNavigateSettings
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(AppIcons.Person, contentDescription = null)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "No saved credentials yet. Tap here to set your NITC Roll Number & Password.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Audit & Status Timestamps
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                state.lastLoginTimestamp?.let { t ->
                    Text(
                        "Last attempt: ${formatTimestamp(t)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                state.lastVerifiedTimestamp?.let { t ->
                    Text(
                        "Last verified: ${formatTimestamp(t)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }
        }
    }
}

private fun formatTimestamp(time: Long): String {
    val sdf = SimpleDateFormat("MMM dd, HH:mm:ss", Locale.getDefault())
    return sdf.format(Date(time))
}
