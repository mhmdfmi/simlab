package com.example.ui.components.shared

import androidx.compose.foundation.background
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

/**
 * Template layar operasional SIMLAB yang reusable (prinsip DRY) untuk seluruh layar
 * berbasis Tabel/Kartu agar header, stat grid, pencarian, filter chip, toolbar 1-baris,
 * mode fokus, speed-dial FAB, dan area konten memiliki struktur serta jarak yang seragam.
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
                    .padding(horizontal = 16.dp)
            ) {
                Spacer(modifier = Modifier.height(12.dp))

                SimlabPageHeader(
                    title = headerTitle,
                    subtitle = headerSubtitle,
                    leadingIcon = headerIcon,
                    trailingContent = headerTrailing
                )

                Spacer(modifier = Modifier.height(12.dp))

                SimlabUniformStatGrid(stats = stats)

                if (topTabsContent != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    topTabsContent()
                }

                Spacer(modifier = Modifier.height(10.dp))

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

                extraHeaderBanner?.invoke(this)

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

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    content = bodyContent
                )

                bottomFooter?.invoke(this)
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
