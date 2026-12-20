package com.example.ui.components.documents.viewer

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier

/**
 * Compatibility wrapper delegating to [ZoomableDocumentContainer] so existing callers
 * (image/text viewers) automatically inherit focal-point pinch zoom, double-tap, and bounded pan.
 */
@Composable
fun TwoFingerZoomContainer(
    modifier: Modifier = Modifier,
    minScale: Float = 0.75f,
    maxScale: Float = 4.0f,
    contentAlignment: Alignment = Alignment.TopCenter,
    resetKey: Any? = null,
    lockSingleFingerGestures: Boolean = false,
    onScaleChanged: ((Float) -> Unit)? = null,
    content: @Composable BoxScope.(currentScale: Float) -> Unit
) {
    val controller = rememberDocumentZoomController(
        resetKey = resetKey,
        minScale = minScale,
        maxScale = maxScale
    )
    ZoomableDocumentContainer(
        modifier = modifier,
        controller = controller,
        lockSingleFingerGestures = lockSingleFingerGestures,
        contentAlignment = contentAlignment,
        onScaleChanged = onScaleChanged,
        content = content
    )
}
