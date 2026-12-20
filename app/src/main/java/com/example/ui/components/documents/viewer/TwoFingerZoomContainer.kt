package com.example.ui.components.documents.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Multi-touch container providing smooth **2-finger pinch-to-zoom & pan ONLY**.
 * - Single-finger gestures pass straight through to scrolling lists, text editors, or ink canvases.
 * - Shows a subtle auto-fading percentage pill when zoomed; no `+`/`-` zoom buttons.
 */
@Composable
fun TwoFingerZoomContainer(
    modifier: Modifier = Modifier,
    minScale: Float = 0.75f,
    maxScale: Float = 4.0f,
    contentAlignment: Alignment = Alignment.TopCenter,
    resetKey: Any? = null,
    onScaleChanged: ((Float) -> Unit)? = null,
    content: @Composable BoxScope.(currentScale: Float) -> Unit
) {
    var scale by remember(resetKey) { mutableFloatStateOf(1f) }
    var offset by remember(resetKey) { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var showScaleBadge by remember { mutableStateOf(false) }
    var interactionNonce by remember { mutableStateOf(0) }

    LaunchedEffect(scale, interactionNonce) {
        if (abs(scale - 1f) > 0.02f || interactionNonce > 0) {
            showScaleBadge = true
            delay(1300)
            showScaleBadge = false
        }
    }

    fun clampOffset(raw: Offset, targetScale: Float): Offset {
        if (targetScale <= 1.01f || containerSize.width <= 0 || containerSize.height <= 0) {
            return Offset.Zero
        }
        val maxX = (containerSize.width * (targetScale - 1f)) * 0.6f
        val maxY = (containerSize.height * (targetScale - 1f)) * 0.6f
        return Offset(
            x = raw.x.coerceIn(-maxX, maxX),
            y = raw.y.coerceIn(-maxY, maxY)
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(minScale, maxScale) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pinchActive = false
                    var touchSlopReached = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount == 0) break

                        if (pressedCount >= 2) {
                            pinchActive = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                            if (!touchSlopReached) {
                                if (abs(zoomChange - 1f) > 0.01f || panChange.getDistance() > 2f || centroidSize > 0f) {
                                    touchSlopReached = true
                                }
                            }
                            if (touchSlopReached) {
                                val nextScale = (scale * zoomChange).coerceIn(minScale, maxScale)
                                val nextOffset = if (nextScale <= 1.01f) {
                                    Offset.Zero
                                } else {
                                    clampOffset(offset + panChange, nextScale)
                                }
                                scale = nextScale
                                offset = nextOffset
                                onScaleChanged?.invoke(nextScale)
                                interactionNonce++
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        } else if (pinchActive) {
                            // Keep waiting until all fingers lift after a pinch gesture
                            continue
                        }
                    }
                    if (scale in 0.96f..1.04f) {
                        scale = 1f
                        offset = Offset.Zero
                        onScaleChanged?.invoke(1f)
                    }
                }
            }
            .testTag("viewer_two_finger_zoom_box"),
        contentAlignment = contentAlignment
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            contentAlignment = contentAlignment
        ) {
            content(scale)
        }

        AnimatedVisibility(
            visible = showScaleBadge,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.85f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("viewer_zoom_badge")
            ) {
                Text(
                    text = "${(scale * 100f).roundToInt()}%",
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
