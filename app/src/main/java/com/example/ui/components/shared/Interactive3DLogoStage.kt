package com.example.ui.components.shared

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Lightweight GPU-accelerated interactive 3D logo stage for authentication.
 * Combines calm ambient floating orbit with touch-drag 3D rotation and elastic spring snap-back.
 * Uses zero hardware sensors so background battery and permission overhead remain zero.
 */
@Composable
fun Interactive3DLogoStage(
    logoBase64: String,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalReduceMotion.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val performHaptic = rememberAppHaptic()

    val dragRotX = remember { Animatable(0f) }
    val dragRotY = remember { Animatable(0f) }
    val tapPulse = remember { Animatable(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var hasInteracted by remember { mutableStateOf(false) }

    val orbitAngle: Float
    val sheenOffset: Float
    if (reduceMotion) {
        orbitAngle = 0f
        sheenOffset = -1f
    } else {
        val ambientTransition = rememberInfiniteTransition(label = "auth_logo_3d_ambient")
        val animatedOrbit by ambientTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 7200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "auth_logo_orbit"
        )
        val animatedSheen by ambientTransition.animateFloat(
            initialValue = -0.45f,
            targetValue = 1.45f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3800, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "auth_logo_sheen"
        )
        orbitAngle = animatedOrbit
        sheenOffset = animatedSheen
    }

    val rad = Math.toRadians(orbitAngle.toDouble())
    val ambientRotY = if (reduceMotion || isDragging) 0f else (sin(rad).toFloat() * 11f)
    val ambientRotX = if (reduceMotion || isDragging) 0f else (cos(rad).toFloat() * 5.5f)
    val ambientFloatY = if (reduceMotion || isDragging) 0f else (sin(rad * 1.5).toFloat() * 4f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(164.dp)
                .testTag("auth_logo_3d_stage")
                .pointerInput(reduceMotion) {
                    detectTapGestures(
                        onTap = {
                            hasInteracted = true
                            performHaptic(HapticFeedbackType.TextHandleMove)
                            if (!reduceMotion) {
                                scope.launch {
                                    tapPulse.snapTo(0.92f)
                                    tapPulse.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(dampingRatio = 0.50f, stiffness = 480f)
                                    )
                                }
                            }
                        }
                    )
                }
                .pointerInput(reduceMotion) {
                    detectDragGestures(
                        onDragStart = {
                            isDragging = true
                            hasInteracted = true
                            performHaptic(HapticFeedbackType.TextHandleMove)
                        },
                        onDragEnd = {
                            isDragging = false
                            scope.launch {
                                launch {
                                    dragRotX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.58f, stiffness = 240f)
                                    )
                                }
                                launch {
                                    dragRotY.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(dampingRatio = 0.58f, stiffness = 240f)
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            isDragging = false
                            scope.launch {
                                launch { dragRotX.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 260f)) }
                                launch { dragRotY.animateTo(0f, spring(dampingRatio = 0.62f, stiffness = 260f)) }
                            }
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (!reduceMotion) {
                                scope.launch {
                                    val nextY = InteractiveTiltMath.applyDragDelta(
                                        currentDeg = dragRotY.value,
                                        deltaPx = dragAmount.x
                                    )
                                    val nextX = InteractiveTiltMath.applyDragDelta(
                                        currentDeg = dragRotX.value,
                                        deltaPx = -dragAmount.y
                                    )
                                    dragRotY.snapTo(nextY)
                                    dragRotX.snapTo(nextX)
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            // Orbiting glow ring (drawn on GPU Canvas without allocating per frame)
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val outerRadius = size.minDimension * 0.46f
                drawCircle(
                    color = TealLight.copy(alpha = 0.10f),
                    radius = outerRadius,
                    center = center
                )
                drawCircle(
                    color = TealLight.copy(alpha = 0.18f),
                    radius = outerRadius,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx())
                )
                if (!reduceMotion) {
                    drawArc(
                        color = TealLight.copy(alpha = if (isDragging) 0.90f else 0.58f),
                        startAngle = orbitAngle,
                        sweepAngle = 72f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                        size = androidx.compose.ui.geometry.Size(outerRadius * 2f, outerRadius * 2f),
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = Color(0xFF5EEAD4).copy(alpha = 0.30f),
                        startAngle = orbitAngle + 180f,
                        sweepAngle = 44f,
                        useCenter = false,
                        topLeft = Offset(center.x - outerRadius, center.y - outerRadius),
                        size = androidx.compose.ui.geometry.Size(outerRadius * 2f, outerRadius * 2f),
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            // 3D Logo Card
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .graphicsLayer {
                        val finalRotY = InteractiveTiltMath.clampTilt(dragRotY.value + ambientRotY)
                        val finalRotX = InteractiveTiltMath.clampTilt(dragRotX.value + ambientRotX)
                        rotationY = finalRotY
                        rotationX = finalRotX
                        translationY = ambientFloatY * density
                        cameraDistance = 12f * density
                        val dragScale = if (isDragging && !reduceMotion) 1.05f else 1f
                        val s = dragScale * tapPulse.value
                        scaleX = s
                        scaleY = s
                        shadowElevation = (if (isDragging) 24.dp else 14.dp).toPx()
                        shape = RoundedCornerShape(26.dp)
                        clip = true
                    }
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF134E4A), TealDark)
                        )
                    )
                    .border(
                        width = if (isDragging) 2.dp else 1.5.dp,
                        color = TealLight.copy(alpha = if (isDragging) 0.72f else 0.42f),
                        shape = RoundedCornerShape(26.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                SchoolLogoImage(
                    logoBase64 = logoBase64,
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .size(86.dp)
                        .clip(RoundedCornerShape(18.dp))
                )

                // Specular diagonal sheen responding to drag tilt or calm idle sweep
                if (!reduceMotion) {
                    val dynamicSheen = if (isDragging) {
                        (0.5f + (dragRotY.value / 64f) - (dragRotX.value / 96f)).coerceIn(0f, 1f)
                    } else {
                        sheenOffset
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    colorStops = arrayOf(
                                        (dynamicSheen - 0.25f).coerceIn(0f, 1f) to Color.Transparent,
                                        dynamicSheen.coerceIn(0f, 1f) to Color.White.copy(alpha = if (isDragging) 0.24f else 0.14f),
                                        (dynamicSheen + 0.25f).coerceIn(0f, 1f) to Color.Transparent
                                    )
                                )
                            )
                    )
                }
            }
        }

        // Subtle interactive hint that gracefully fades after first touch
        Box(modifier = Modifier.height(18.dp), contentAlignment = Alignment.Center) {
            androidx.compose.animation.AnimatedVisibility(
                visible = !hasInteracted && !reduceMotion,
                enter = fadeIn(tween(300)),
                exit = fadeOut(tween(260))
            ) {
                Text(
                    text = localizedText("Geser atau ketuk logo 3D", "Drag or tap the 3D logo"),
                    color = TealLight.copy(alpha = 0.65f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.2.sp
                )
            }
        }
    }
}
