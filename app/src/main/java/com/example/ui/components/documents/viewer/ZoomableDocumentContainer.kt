package com.example.ui.components.documents.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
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
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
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
 * Pure focal-point zoom math helper anchored to the container center (`TransformOrigin.Center`).
 */
internal fun calculateFocalZoomOffset(
    currentOffset: Offset,
    currentScale: Float,
    targetScale: Float,
    centroid: Offset,
    containerSize: IntSize,
    panDelta: Offset = Offset.Zero
): Offset {
    if (currentScale <= 0f || containerSize.width <= 0 || containerSize.height <= 0) {
        return Offset.Zero
    }
    val center = Offset(containerSize.width / 2f, containerSize.height / 2f)
    val deltaFromCenter = centroid - center
    val scaleRatio = targetScale / currentScale
    val rawOffset = deltaFromCenter - (deltaFromCenter - currentOffset) * scaleRatio + panDelta
    return clampZoomOffset(rawOffset, targetScale, containerSize)
}

/**
 * Bounds pan translation so zoomed content stays reachable inside the viewport.
 */
internal fun clampZoomOffset(
    rawOffset: Offset,
    targetScale: Float,
    containerSize: IntSize
): Offset {
    if (targetScale <= 1.01f || containerSize.width <= 0 || containerSize.height <= 0) {
        return Offset.Zero
    }
    val maxX = (containerSize.width * (targetScale - 1f)) * 0.52f
    val maxY = (containerSize.height * (targetScale - 1f)) * 0.52f
    return Offset(
        x = rawOffset.x.coerceIn(-maxX, maxX),
        y = rawOffset.y.coerceIn(-maxY, maxY)
    )
}

/**
 * Pure vertical scroll-routing helper when a `LazyColumn` is scaled by [scale] (> 1.0).
 *
 * Returns the remaining screen-space delta (px) that should be absorbed by `translationY`
 * after forwarding as much as possible to `LazyListState.dispatchRawDelta`.
 * Sign convention:
 * - [panDeltaY] < 0 means finger moves UP (scroll down / forward in list).
 * - `dispatchRawDelta(delta)` expects > 0 to scroll down / forward.
 */
internal fun routeZoomVerticalDelta(
    panDeltaY: Float,
    scale: Float,
    consumeListDelta: (unscaledDeltaPx: Float) -> Float
): Float {
    if (scale <= 1.01f || panDeltaY == 0f) return panDeltaY
    val requestedListDelta = -panDeltaY / scale
    val consumedListDelta = consumeListDelta(requestedListDelta)
    return panDeltaY + (consumedListDelta * scale)
}

@Stable
class DocumentZoomController(
    minScale: Float = 1.0f,
    val maxScale: Float = 4.0f,
    initialScale: Float = 1.0f
) {
    /** Locked floor: zoom-out can never shrink below 100% fit-to-screen/paper width. */
    val minScale: Float = minScale.coerceAtLeast(1.0f)

    var scale by mutableFloatStateOf(initialScale.coerceIn(this.minScale, maxScale))
        internal set
    var offset by mutableStateOf(Offset.Zero)
        internal set
    var isGestureActive by mutableStateOf(false)
        internal set
    var gestureSettledNonce by mutableIntStateOf(0)
        internal set
    internal var containerSize: IntSize = IntSize.Zero
    internal var interactionNonce by mutableIntStateOf(0)

    fun setZoomPreset(targetScale: Float) {
        val clamped = targetScale.coerceIn(minScale, maxScale)
        scale = clamped
        offset = if (clamped <= 1.01f) {
            Offset.Zero
        } else {
            clampZoomOffset(offset, clamped, containerSize)
        }
        interactionNonce++
        gestureSettledNonce++
    }

    fun reset() {
        scale = 1.0f
        offset = Offset.Zero
        interactionNonce++
        gestureSettledNonce++
    }

    internal fun applyPinch(
        zoomChange: Float,
        panChange: Offset,
        centroid: Offset,
        verticalScrollConsumer: ((Float) -> Float)? = null
    ) {
        val nextScale = (scale * zoomChange).coerceIn(minScale, maxScale)
        val effectivePan = if (verticalScrollConsumer != null && nextScale > 1.01f && abs(panChange.y) > 0f) {
            val remainingY = routeZoomVerticalDelta(panChange.y, nextScale, verticalScrollConsumer)
            Offset(panChange.x, remainingY)
        } else {
            panChange
        }
        val nextOffset = if (nextScale <= 1.01f) {
            Offset.Zero
        } else {
            calculateFocalZoomOffset(
                currentOffset = offset,
                currentScale = scale,
                targetScale = nextScale,
                centroid = centroid,
                containerSize = containerSize,
                panDelta = effectivePan
            )
        }
        scale = nextScale
        offset = nextOffset
        interactionNonce++
    }

    internal fun applySingleFingerPan(
        panChange: Offset,
        verticalScrollConsumer: ((Float) -> Float)? = null
    ) {
        if (scale <= 1.01f) return
        val remainingY = if (verticalScrollConsumer != null && abs(panChange.y) > 0f) {
            routeZoomVerticalDelta(panChange.y, scale, verticalScrollConsumer)
        } else {
            panChange.y
        }
        offset = clampZoomOffset(
            Offset(offset.x + panChange.x, offset.y + remainingY),
            scale,
            containerSize
        )
        interactionNonce++
    }

    internal fun toggleDoubleTapZoom(tapPosition: Offset) {
        val targetScale = if (scale > 1.15f) 1.0f else 2.0f.coerceIn(minScale, maxScale)
        val nextOffset = if (targetScale <= 1.01f) {
            Offset.Zero
        } else {
            calculateFocalZoomOffset(
                currentOffset = offset,
                currentScale = scale,
                targetScale = targetScale,
                centroid = tapPosition,
                containerSize = containerSize
            )
        }
        scale = targetScale
        offset = nextOffset
        interactionNonce++
        gestureSettledNonce++
    }
}

@Composable
fun rememberDocumentZoomController(
    resetKey: Any? = null,
    minScale: Float = 1.0f,
    maxScale: Float = 4.0f
): DocumentZoomController = remember(resetKey, minScale, maxScale) {
    DocumentZoomController(minScale = minScale, maxScale = maxScale)
}

/**
 * WPS-grade unified gesture container:
 * - **2-finger pinch-to-zoom** (`1.0x`–`4.0x`) anchored at the pinch centroid (`calculateCentroid()`).
 * - **Minimum zoom-out is strictly locked to `1.0x` (100% fit-to-screen/paper width).**
 * - **Double-tap** quick toggle between `1.0x` and `2.0x` at the tapped point (disabled during editing).
 * - **1-finger pan + scroll-through** when `scale > 1.01f`: horizontal pan stays bounded to paper edges,
 *   while vertical drag scrolls seamlessly across all pages via [verticalScrollConsumer] (`LazyListState.dispatchRawDelta`).
 * - **Pass-through** when `scale == 1.0f` so `LazyColumn`/`HorizontalPager` scroll normally.
 * - **Gesture isolation** (`lockSingleFingerGestures = true`) keeps canvas steady during PDF ink drawing
 *   (while 2-finger zoom/pan/scroll remains active).
 */
@Composable
fun ZoomableDocumentContainer(
    modifier: Modifier = Modifier,
    controller: DocumentZoomController = rememberDocumentZoomController(),
    lockSingleFingerGestures: Boolean = false,
    allowDoubleTapZoom: Boolean = !lockSingleFingerGestures,
    verticalScrollConsumer: ((unscaledDeltaPx: Float) -> Float)? = null,
    contentAlignment: Alignment = Alignment.TopCenter,
    showZoomBadge: Boolean = true,
    onScaleChanged: ((Float) -> Unit)? = null,
    content: @Composable BoxScope.(currentScale: Float) -> Unit
) {
    var badgeVisible by remember { mutableStateOf(false) }

    LaunchedEffect(controller.scale, controller.interactionNonce) {
        onScaleChanged?.invoke(controller.scale)
        if (showZoomBadge && (abs(controller.scale - 1f) > 0.02f || controller.interactionNonce > 0)) {
            badgeVisible = true
            delay(1400)
            badgeVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { controller.containerSize = it }
            .pointerInput(controller, lockSingleFingerGestures, allowDoubleTapZoom, verticalScrollConsumer) {
                var lastTapTimeMs = 0L
                var lastTapPos = Offset.Zero
                val doubleTapTimeoutMs = viewConfiguration.doubleTapTimeoutMillis
                val touchSlopPx = viewConfiguration.touchSlop
                val doubleTapSlopPx = touchSlopPx * 4f

                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    var pinchActive = false
                    var singlePanActive = false
                    var pointerMovedBeyondSlop = false
                    var totalDrag = Offset.Zero
                    val startDownPos = firstDown.position
                    val startDownTimeMs = firstDown.uptimeMillis

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }
                        val pressedCount = pressedChanges.size
                        if (pressedCount == 0) break

                        if (pressedCount >= 2) {
                            pinchActive = true
                            singlePanActive = false
                            pointerMovedBeyondSlop = true
                            controller.isGestureActive = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val centroidSize = event.calculateCentroidSize(useCurrent = false)
                            if (centroid != Offset.Unspecified &&
                                (abs(zoomChange - 1f) > 0.005f || panChange.getDistance() > 1f || centroidSize > 0f)
                            ) {
                                controller.applyPinch(
                                    zoomChange = zoomChange,
                                    panChange = panChange,
                                    centroid = centroid,
                                    verticalScrollConsumer = verticalScrollConsumer
                                )
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        } else if (!pinchActive) {
                            val ch = pressedChanges.first()
                            // Skip drags already claimed by child controls (e.g., text selection handles)
                            if (ch.isConsumed && !singlePanActive) continue
                            val panDelta = ch.position - ch.previousPosition
                            totalDrag += panDelta
                            if (totalDrag.getDistance() > touchSlopPx) {
                                pointerMovedBeyondSlop = true
                            }
                            if (!lockSingleFingerGestures && controller.scale > 1.01f && pointerMovedBeyondSlop) {
                                singlePanActive = true
                                controller.isGestureActive = true
                                controller.applySingleFingerPan(
                                    panChange = panDelta,
                                    verticalScrollConsumer = verticalScrollConsumer
                                )
                                ch.consume()
                            }
                        }
                    }

                    val hadTransformGesture = pinchActive || singlePanActive
                    if (hadTransformGesture) {
                        controller.isGestureActive = false
                        // Snap gently back to 100% floor when close
                        if (controller.scale <= 1.04f && !singlePanActive) {
                            controller.reset()
                        } else {
                            controller.gestureSettledNonce++
                        }
                    }

                    // Double-tap zoom toggle when allowed
                    if (!pinchActive && !pointerMovedBeyondSlop && allowDoubleTapZoom) {
                        val timeDelta = startDownTimeMs - lastTapTimeMs
                        val distDelta = (startDownPos - lastTapPos).getDistance()
                        if (timeDelta in 40L..doubleTapTimeoutMs && distDelta <= doubleTapSlopPx) {
                            controller.toggleDoubleTapZoom(startDownPos)
                            lastTapTimeMs = 0L
                            lastTapPos = Offset.Zero
                        } else {
                            lastTapTimeMs = startDownTimeMs
                            lastTapPos = startDownPos
                        }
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
                    transformOrigin = TransformOrigin.Center
                    scaleX = controller.scale
                    scaleY = controller.scale
                    translationX = controller.offset.x
                    translationY = controller.offset.y
                },
            contentAlignment = contentAlignment
        ) {
            content(controller.scale)
        }

        AnimatedVisibility(
            visible = showZoomBadge && badgeVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.86f))
                    .padding(horizontal = 10.dp, vertical = 4.dp)
                    .testTag("viewer_zoom_badge")
            ) {
                Text(
                    text = "${(controller.scale * 100f).roundToInt()}%",
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
