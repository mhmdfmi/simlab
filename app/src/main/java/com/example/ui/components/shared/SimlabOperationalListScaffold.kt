package com.example.ui.components.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

internal data class CollapseScrollResult(
    val newOffsetPx: Float,
    val consumedY: Float
)

internal fun consumePreScrollForCollapsibleHeader(
    availableY: Float,
    currentOffsetPx: Float,
    maxCollapsePx: Float
): CollapseScrollResult {
    if (maxCollapsePx <= 0f || availableY >= 0f) {
        return CollapseScrollResult(currentOffsetPx, 0f)
    }
    val desired = (currentOffsetPx - availableY).coerceIn(0f, maxCollapsePx)
    return CollapseScrollResult(desired, -(desired - currentOffsetPx))
}

internal fun consumePostScrollForCollapsibleHeader(
    availableY: Float,
    currentOffsetPx: Float,
    maxCollapsePx: Float
): CollapseScrollResult {
    if (maxCollapsePx <= 0f || availableY <= 0f) {
        return CollapseScrollResult(currentOffsetPx, 0f)
    }
    val desired = (currentOffsetPx - availableY).coerceIn(0f, maxCollapsePx)
    return CollapseScrollResult(desired, -(desired - currentOffsetPx))
}

/**
 * Template layar operasional SIMLAB yang reusable (prinsip DRY) untuk seluruh layar
 * berbasis Tabel/Kartu agar header, stat grid, tab atas, dan banner info ikut ter-scroll
 * ke atas hingga search bar, filter chip, dan toolbar 1-baris menempel (sticky) di puncak.
 * Setelah menempel, hanya bagian kartu/tabel yang dapat di-scroll.
 */
@Composable
fun SimlabOperationalListScaffold(
    headerTitle: String,
    headerIcon: ImageVector,
    stats: List<SimlabMiniStatItem>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    searchPlaceholder: String,
    countText: String,
    sortContent: @Composable () -> Unit,
    viewToggle: (@Composable (compact: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    headerSubtitle: String? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    topTabsContent: (@Composable ColumnScope.() -> Unit)? = null,
    searchTestTag: String = "input_search_filter",
    filterChipsContent: (@Composable RowScope.() -> Unit)? = null,
    extraHeaderBanner: (@Composable ColumnScope.() -> Unit)? = null,
    focusButton: (@Composable (compact: Boolean) -> Unit)? = null,
    exportAction: (@Composable (compact: Boolean) -> Unit)? = null,
    showToolbar: Boolean = true,
    bottomFooter: (@Composable ColumnScope.() -> Unit)? = null,
    speedDialActions: List<SimlabSpeedDialAction> = emptyList(),
    speedDialExpanded: Boolean = false,
    onSpeedDialExpandedChange: (Boolean) -> Unit = {},
    speedDialToggleTag: String = "fab_speed_dial_menu",
    mainFab: (@Composable () -> Unit)? = null,
    snackbarHost: @Composable () -> Unit = {},
    bodyContent: @Composable BoxScope.() -> Unit
) {
    val maxCollapsePxState = remember { mutableFloatStateOf(0f) }
    val collapseOffsetPxState = remember { mutableFloatStateOf(0f) }

    val isHeaderStuck by remember {
        derivedStateOf {
            val maxPx = maxCollapsePxState.floatValue
            maxPx > 0f && collapseOffsetPxState.floatValue >= maxPx - 1f
        }
    }
    val dividerAlpha by animateFloatAsState(
        targetValue = if (isHeaderStuck) 0.75f else 0f,
        animationSpec = tween(durationMillis = 140),
        label = "sticky_header_divider_alpha"
    )

    val nestedScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val result = consumePreScrollForCollapsibleHeader(
                    availableY = available.y,
                    currentOffsetPx = collapseOffsetPxState.floatValue,
                    maxCollapsePx = maxCollapsePxState.floatValue
                )
                collapseOffsetPxState.floatValue = result.newOffsetPx
                return Offset(0f, result.consumedY)
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val result = consumePostScrollForCollapsibleHeader(
                    availableY = available.y,
                    currentOffsetPx = collapseOffsetPxState.floatValue,
                    maxCollapsePx = maxCollapsePxState.floatValue
                )
                collapseOffsetPxState.floatValue = result.newOffsetPx
                return Offset(0f, result.consumedY)
            }
        }
    }

    val headerDragScrollState = rememberScrollableState { delta ->
        val maxPx = maxCollapsePxState.floatValue
        if (maxPx <= 0f) return@rememberScrollableState 0f
        val current = collapseOffsetPxState.floatValue
        val desired = (current - delta).coerceIn(0f, maxPx)
        collapseOffsetPxState.floatValue = desired
        -(desired - current)
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = snackbarHost,
        floatingActionButton = {
            SimlabSpeedDialFabColumn(
                actions = speedDialActions,
                expanded = speedDialExpanded,
                onExpandedChange = onSpeedDialExpandedChange,
                toggleTestTag = speedDialToggleTag,
                mainFab = mainFab
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .nestedScroll(nestedScrollConnection)
            ) {
                // Blok atas yang ikut ter-scroll keluar (header, KPI, tab atas, dan banner info).
                // Perubahan collapseOffsetPx dibaca hanya pada fase layout untuk menghindari rekomposisi.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .scrollable(
                            state = headerDragScrollState,
                            orientation = Orientation.Vertical
                        )
                        .clipToBounds()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            val fullHeight = placeable.height
                            if (maxCollapsePxState.floatValue != fullHeight.toFloat()) {
                                maxCollapsePxState.floatValue = fullHeight.toFloat()
                                if (collapseOffsetPxState.floatValue > fullHeight.toFloat()) {
                                    collapseOffsetPxState.floatValue = fullHeight.toFloat()
                                }
                            }
                            val collapsed = collapseOffsetPxState.floatValue
                                .roundToInt()
                                .coerceIn(0, fullHeight)
                            layout(placeable.width, fullHeight - collapsed) {
                                placeable.placeRelative(0, -collapsed)
                            }
                        }
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))

                        SimlabPageHeader(
                            title = headerTitle,
                            subtitle = headerSubtitle,
                            leadingIcon = headerIcon,
                            trailingContent = headerTrailing
                        )

                        if (stats.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            SimlabUniformStatGrid(stats = stats)
                        }

                        if (topTabsContent != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            topTabsContent()
                        }

                        extraHeaderBanner?.invoke(this)

                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }

                // Blok sticky: menempel di puncak saat di-scroll dengan latar solid dan garis bawah halus.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .scrollable(
                            state = headerDragScrollState,
                            orientation = Orientation.Vertical
                        )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp)
                    ) {
                        Spacer(modifier = Modifier.height(8.dp))

                        SimlabSearchFilterBar(
                            query = searchQuery,
                            onQueryChanged = onSearchQueryChange,
                            placeholder = searchPlaceholder,
                            inputTestTag = searchTestTag
                        )

                        if (filterChipsContent != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clipToBounds()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                content = filterChipsContent
                            )
                        }

                        if (showToolbar) {
                            Spacer(modifier = Modifier.height(10.dp))

                            SimlabTableToolbarHeader(
                                countText = countText,
                                sortContent = sortContent,
                                viewToggle = viewToggle,
                                focusButton = focusButton,
                                exportAction = exportAction
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer { alpha = dividerAlpha }
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    content = bodyContent
                )

                bottomFooter?.let { footer ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        content = footer
                    )
                }
            }

            if (speedDialActions.isNotEmpty()) {
                SimlabSpeedDialScrim(
                    visible = speedDialExpanded,
                    onDismiss = { onSpeedDialExpandedChange(false) }
                )
            }
        }
    }
}
