package com.example.ui.components.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.rememberAppHaptic
import kotlin.math.abs

/**
 * Pure tilt math helpers for touch-driven 3D rotation stages.
 * Keeps drag physics bounded, finite, and softly damped near extreme angles.
 */
object InteractiveTiltMath {
    const val MAX_DRAG_TILT_DEG: Float = 32f
    const val DEFAULT_SENSITIVITY_DEG_PER_PX: Float = 0.24f

    fun clampTilt(degrees: Float, maxAbsDegrees: Float = MAX_DRAG_TILT_DEG): Float {
        if (!degrees.isFinite() || !maxAbsDegrees.isFinite() || maxAbsDegrees <= 0f) return 0f
        return degrees.coerceIn(-maxAbsDegrees, maxAbsDegrees)
    }

    fun applyDragDelta(
        currentDeg: Float,
        deltaPx: Float,
        sensitivityDegPerPx: Float = DEFAULT_SENSITIVITY_DEG_PER_PX,
        maxAbsDegrees: Float = MAX_DRAG_TILT_DEG
    ): Float {
        if (!currentDeg.isFinite() || !deltaPx.isFinite() || !sensitivityDegPerPx.isFinite() || maxAbsDegrees <= 0f) {
            return clampTilt(currentDeg, maxAbsDegrees)
        }
        val normalized = (abs(currentDeg) / maxAbsDegrees).coerceIn(0f, 1f)
        // Soft edge resistance prevents abrupt stops when approaching max tilt angle.
        val resistance = (1f - (normalized * normalized * 0.65f)).coerceIn(0.35f, 1f)
        val next = currentDeg + (deltaPx * sensitivityDegPerPx * resistance)
        return clampTilt(next, maxAbsDegrees)
    }
}

/**
 * Tracks press state from [interactionSource], plays a single subtle haptic tap when pressed,
 * and returns a GPU-friendly spring-animated scale [State] with zero idle animation frames.
 */
@Composable
fun rememberSimlabPressScaleState(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
    hapticType: HapticFeedbackType? = HapticFeedbackType.TextHandleMove
): State<Float> {
    val isPressed by interactionSource.collectIsPressedAsState()
    val reduceMotion = LocalReduceMotion.current
    val performHaptic = rememberAppHaptic()

    LaunchedEffect(isPressed, enabled) {
        if (isPressed && enabled && hapticType != null) {
            performHaptic(hapticType)
        }
    }

    val targetScale = if (isPressed && enabled && !reduceMotion) pressedScale else 1f
    return animateFloatAsState(
        targetValue = targetScale,
        animationSpec = if (reduceMotion) {
            snap()
        } else {
            spring(
                dampingRatio = 0.62f,
                stiffness = 550f
            )
        },
        label = "simlab_press_scale"
    )
}

/**
 * Applies GPU-only spring press scaling + subtle haptic feedback without altering layout
 * or suppressing Material 3 ripple indications.
 */
@Composable
fun Modifier.simlabPressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
    enabled: Boolean = true,
    hapticType: HapticFeedbackType? = HapticFeedbackType.TextHandleMove
): Modifier {
    val scaleState = rememberSimlabPressScaleState(
        interactionSource = interactionSource,
        pressedScale = pressedScale,
        enabled = enabled,
        hapticType = hapticType
    )
    return this.graphicsLayer {
        val s = scaleState.value
        scaleX = s
        scaleY = s
    }
}
