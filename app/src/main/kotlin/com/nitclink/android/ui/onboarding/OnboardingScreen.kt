package com.nitclink.android.ui.onboarding

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.nitclink.android.ui.theme.AppIcons
import com.nitclink.android.ui.theme.NitcMotion
import com.nitclink.android.ui.theme.pressScale
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val title: String,
    val subtitle: String,
    val whatToAdd: String,
    val icon: ImageVector,
    val accentColor: @Composable () -> Color
)

@Composable
fun OnboardingScreen(
    onComplete: (openSettings: Boolean) -> Unit
) {
    val pages = remember {
        listOf(
            OnboardingPage(
                title = "Welcome to CampusPulse",
                subtitle = "Zero-tap captive portal authentication across NIT Calicut Hostel and Academic Wi-Fi networks.",
                whatToAdd = "Step 1: Add your NITC Roll Number & Portal Password in Settings. Credentials are encrypted with hardware Keystore (AES-256-GCM) and never leave your device.",
                icon = AppIcons.Wifi,
                accentColor = { MaterialTheme.colorScheme.primaryContainer }
            ),
            OnboardingPage(
                title = "Hostel & Campus Smart Discovery",
                subtitle = "Automatically adapts between Hostel (172.20.28.1) and Academic Campus (172.20.24.1) portals.",
                whatToAdd = "Step 2: Keep Smart Endpoint Discovery enabled, and add any custom hostel SSIDs if needed. Monitoring automatically pauses off-campus to save battery.",
                icon = AppIcons.Router,
                accentColor = { MaterialTheme.colorScheme.secondaryContainer }
            ),
            OnboardingPage(
                title = "Private, Safe & Ready",
                subtitle = "Strict origin pinning blocks rogue portals and pfSense admin pages before credentials are ever sent.",
                whatToAdd = "Step 3: Allow Location (for SSID check) & Notifications, then toggle Auto-Login on the Home screen. You're all set!",
                icon = AppIcons.Shield,
                accentColor = { MaterialTheme.colorScheme.tertiaryContainer }
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val buttonInteraction = remember { MutableInteractionSource() }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Setup Guide • ${pagerState.currentPage + 1}/${pages.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = { onComplete(false) }) {
                    Text("Skip")
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { index ->
                val page = pages[index]
                val isCurrent = pagerState.currentPage == index
                val iconScale by animateFloatAsState(
                    targetValue = if (isCurrent) 1f else 0.84f,
                    animationSpec = NitcMotion.settle(),
                    label = "OnboardingIconScale"
                )
                val containerColor by animateColorAsState(
                    targetValue = page.accentColor(),
                    label = "OnboardingAccent"
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = containerColor,
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .size(112.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = page.icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(52.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = page.subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(22.dp))

                    ElevatedCard(
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                AppIcons.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = page.whatToAdd,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Animated page indicator pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pages.size) { idx ->
                    val selected = pagerState.currentPage == idx
                    val width by animateDpAsState(
                        targetValue = if (selected) 26.dp else 8.dp,
                        animationSpec = NitcMotion.settle(),
                        label = "IndicatorWidth"
                    )
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            val isLastPage = pagerState.currentPage == pages.lastIndex
            Button(
                onClick = {
                    if (isLastPage) {
                        onComplete(true)
                    } else {
                        scope.launch {
                            pagerState.animateScrollToPage(pagerState.currentPage + 1)
                        }
                    }
                },
                interactionSource = buttonInteraction,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .pressScale(buttonInteraction)
            ) {
                Text(
                    text = if (isLastPage) "Add Credentials in Settings" else "Continue",
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
