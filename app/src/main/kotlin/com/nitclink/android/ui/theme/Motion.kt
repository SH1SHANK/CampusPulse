package com.nitclink.android.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Physics-driven spring presets grounded in D3 Motion & UX Motion principles.
 */
object NitcMotion {
    fun <T> settle() = spring<T>(dampingRatio = 0.78f, stiffness = 280f)
    fun <T> soft() = spring<T>(dampingRatio = 0.85f, stiffness = 260f)
    fun <T> pop() = spring<T>(dampingRatio = 0.62f, stiffness = 520f)
    fun <T> snappy() = spring<T>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 620f)
}

/**
 * Interruptible tactile press scale (0.97x on press) for primary interactive surfaces.
 */
fun Modifier.pressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = NitcMotion.snappy(),
        label = "PressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
