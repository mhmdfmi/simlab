package com.example.ui.components.shared

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Presentation state for action buttons with animated wave-dot loading and checkmark completion.
 */
enum class SimlabActionState {
    IDLE,
    LOADING,
    SUCCESS
}

/**
 * Pure math helpers for staggered reveal delays, wave-dot oscillations, and shimmer sweeps.
 */
object SimlabMotionMath {
    const val MAX_STAGGER_INDEX: Int = 8
    const val DEFAULT_STAGGER_STEP_MS: Int = 38

    fun staggerDelayMs(
        index: Int,
        stepMs: Int = DEFAULT_STAGGER_STEP_MS,
        maxIndex: Int = MAX_STAGGER_INDEX
    ): Int {
        if (stepMs <= 0 || maxIndex <= 0) return 0
        val clampedIndex = index.coerceIn(0, maxIndex)
        return clampedIndex * stepMs
    }

    fun waveDotOffsetFraction(
        cycleProgress: Float,
        dotIndex: Int,
        dotCount: Int = 3
    ): Float {
        if (!cycleProgress.isFinite() || dotCount <= 0) return 0f
        val wrapped = ((cycleProgress % 1f) + 1f) % 1f
        val safeIndex = ((dotIndex % dotCount) + dotCount) % dotCount
        val phaseShift = safeIndex.toDouble() / dotCount.toDouble()
        val angle = (wrapped.toDouble() - phaseShift) * 2.0 * PI
        return sin(angle).toFloat().coerceIn(-1f, 1f)
    }

    fun waveDotAlpha(offsetFraction: Float): Float {
        if (!offsetFraction.isFinite()) return 0.7f
        val peak = ((offsetFraction.coerceIn(-1f, 1f) + 1f) * 0.5f)
        return (0.45f + (peak * 0.55f)).coerceIn(0.45f, 1f)
    }

    fun shimmerFraction(progress: Float): Float {
        if (!progress.isFinite()) return 0f
        return progress.coerceIn(0f, 1f)
    }
}

/**
 * Lightweight 3-dot wave loading indicator rendered with GPU-only transforms.
 * Falls back to crisp static dots when Reduce Motion is enabled.
 */
@Composable
fun SimlabWaveDots(
    modifier: Modifier = Modifier,
    color: Color = LocalContentColor.current,
    dotSize: Dp = 6.dp,
    spacing: Dp = 5.dp,
    maxBounce: Dp = 4.dp,
    dotCount: Int = 3
) {
    val reduceMotion = LocalReduceMotion.current
    val bouncePx = with(LocalDensity.current) { maxBounce.toPx() }
    val cycleProgress: Float
    if (reduceMotion) {
        cycleProgress = 0.25f
    } else {
        val transition = rememberInfiniteTransition(label = "simlab_wave_dots")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 920, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "simlab_wave_phase"
        )
        cycleProgress = animated
    }

    Row(
        modifier = modifier.semantics(mergeDescendants = true) {
            progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate
        },
        horizontalArrangement = Arrangement.spacedBy(spacing),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(dotCount.coerceAtLeast(1)) { index ->
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .graphicsLayer {
                        if (!reduceMotion) {
                            val wave = SimlabMotionMath.waveDotOffsetFraction(cycleProgress, index, dotCount)
                            translationY = -wave * bouncePx
                            alpha = SimlabMotionMath.waveDotAlpha(wave)
                            val scale = 0.86f + (0.20f * ((wave + 1f) * 0.5f))
                            scaleX = scale
                            scaleY = scale
                        } else {
                            alpha = 0.85f
                        }
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

/**
 * Smooth morphing content for buttons supporting IDLE -> LOADING (wave dots) -> SUCCESS (checkmark).
 */
@Composable
fun SimlabButtonContent(
    state: SimlabActionState,
    modifier: Modifier = Modifier,
    loadingText: String? = null,
    successText: String? = null,
    indicatorColor: Color = LocalContentColor.current,
    loadingIndicatorTag: String? = null,
    idleContent: @Composable () -> Unit
) {
    val reduceMotion = LocalReduceMotion.current
    val performHaptic = rememberAppHaptic()

    LaunchedEffect(state) {
        if (state == SimlabActionState.SUCCESS) {
            performHaptic(HapticFeedbackType.LongPress)
        }
    }

    AnimatedContent(
        targetState = state,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (fadeIn(tween(180)) + scaleIn(initialScale = 0.86f, animationSpec = spring(dampingRatio = 0.65f, stiffness = 460f))) togetherWith
                    (fadeOut(tween(120)) + scaleOut(targetScale = 0.88f, animationSpec = tween(120)))
            }
        },
        contentAlignment = Alignment.Center,
        modifier = modifier,
        label = "simlab_button_state"
    ) { currentState ->
        when (currentState) {
            SimlabActionState.IDLE -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    idleContent()
                }
            }

            SimlabActionState.LOADING -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    SimlabWaveDots(
                        color = indicatorColor,
                        dotSize = 6.dp,
                        spacing = 5.dp,
                        maxBounce = 3.5.dp,
                        modifier = if (!loadingIndicatorTag.isNullOrBlank()) {
                            Modifier.testTag(loadingIndicatorTag)
                        } else {
                            Modifier
                        }
                    )
                    if (!loadingText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = loadingText,
                            color = indicatorColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            SimlabActionState.SUCCESS -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = indicatorColor,
                        modifier = Modifier.size(19.dp)
                    )
                    if (!successText.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = successText,
                            color = indicatorColor,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Convenience overload for buttons driven by boolean loading/success flags.
 */
@Composable
fun SimlabButtonContent(
    isLoading: Boolean,
    isSuccess: Boolean = false,
    modifier: Modifier = Modifier,
    loadingText: String? = null,
    successText: String? = null,
    indicatorColor: Color = LocalContentColor.current,
    loadingIndicatorTag: String? = null,
    idleContent: @Composable () -> Unit
) {
    val state = when {
        isSuccess -> SimlabActionState.SUCCESS
        isLoading -> SimlabActionState.LOADING
        else -> SimlabActionState.IDLE
    }
    SimlabButtonContent(
        state = state,
        modifier = modifier,
        loadingText = loadingText,
        successText = successText,
        indicatorColor = indicatorColor,
        loadingIndicatorTag = loadingIndicatorTag,
        idleContent = idleContent
    )
}

/**
 * One-shot GPU-only staggered entrance reveal for menu cards and dashboard sections.
 * Delay is capped via [SimlabMotionMath.staggerDelayMs] so long lists never feel sluggish.
 */
fun Modifier.simlabStaggeredReveal(
    index: Int,
    stepMs: Int = SimlabMotionMath.DEFAULT_STAGGER_STEP_MS,
    durationMs: Int = 260,
    offsetY: Dp = 14.dp
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    if (reduceMotion) return@composed this

    val density = LocalDensity.current
    val initialOffsetPx = remember(density, offsetY) { with(density) { offsetY.toPx() } }
    val alphaAnim = remember { Animatable(0f) }
    val translateAnim = remember { Animatable(initialOffsetPx) }

    LaunchedEffect(Unit) {
        val waitMs = SimlabMotionMath.staggerDelayMs(index, stepMs)
        if (waitMs > 0) delay(waitMs.toLong())
        launch {
            alphaAnim.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
            )
        }
        launch {
            translateAnim.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = durationMs + 40, easing = FastOutSlowInEasing)
            )
        }
    }

    this.graphicsLayer {
        alpha = alphaAnim.value
        translationY = translateAnim.value
    }
}

/**
 * GPU diagonal shimmer brush modifier for skeleton placeholders.
 * Stops animating completely when Reduce Motion is enabled.
 */
fun Modifier.simlabShimmer(
    cornerRadius: Dp = 12.dp,
    baseColor: Color? = null,
    highlightColor: Color? = null
): Modifier = composed {
    val reduceMotion = LocalReduceMotion.current
    val resolvedBase = baseColor ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
    val resolvedHighlight = highlightColor ?: MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    val shape = RoundedCornerShape(cornerRadius)

    if (reduceMotion) {
        return@composed this
            .clip(shape)
            .background(resolvedBase)
    }

    val transition = rememberInfiniteTransition(label = "simlab_shimmer_sweep")
    val rawProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "simlab_shimmer_progress"
    )

    this
        .clip(shape)
        .drawWithCache {
            val width = size.width.coerceAtLeast(1f)
            val height = size.height.coerceAtLeast(1f)
            val bandWidth = width * 0.55f
            onDrawBehind {
                val p = SimlabMotionMath.shimmerFraction(rawProgress)
                val startX = (-bandWidth) + ((width + (bandWidth * 2f)) * p)
                val brush = Brush.linearGradient(
                    colors = listOf(resolvedBase, resolvedHighlight, resolvedBase),
                    start = Offset(startX, 0f),
                    end = Offset(startX + bandWidth, height * 0.65f)
                )
                drawRect(brush = brush)
            }
        }
}

/**
 * Reusable shimmer skeleton list for document feeds, changelogs, and async panels.
 */
@Composable
fun SimlabShimmerList(
    modifier: Modifier = Modifier,
    itemCount: Int = 4,
    itemHeight: Dp = 74.dp,
    spacing: Dp = 8.dp,
    testTag: String = "simlab_shimmer_skeleton"
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        repeat(itemCount.coerceAtLeast(1)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(itemHeight)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(14.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .simlabShimmer(cornerRadius = 11.dp)
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.72f)
                            .height(13.dp)
                            .simlabShimmer(cornerRadius = 6.dp)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.46f)
                            .height(10.dp)
                            .simlabShimmer(cornerRadius = 5.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(22.dp)
                        .simlabShimmer(cornerRadius = 999.dp)
                )
            }
        }
    }
}

/**
 * Compact shimmer placeholder block for inline cards (e.g., changelog/release loading).
 */
@Composable
fun SimlabShimmerBlock(
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    cornerRadius: Dp = 12.dp
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .simlabShimmer(cornerRadius = cornerRadius)
    )
}

/**
 * Smooth integer counter text for KPI chips and dashboard summaries.
 */
@Composable
fun SimlabAnimatedCounter(
    targetValue: Int,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    formatter: (Int) -> String = { it.toString() }
) {
    val reduceMotion = LocalReduceMotion.current
    val animatedValue by animateIntAsState(
        targetValue = targetValue,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "simlab_animated_counter"
    )
    Text(
        text = formatter(animatedValue),
        modifier = modifier,
        style = style,
        color = color,
        maxLines = 1
    )
}
