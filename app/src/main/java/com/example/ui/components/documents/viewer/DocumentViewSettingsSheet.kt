package com.example.ui.components.documents.viewer

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlin.math.roundToInt

/**
 * WPS Office-style `ModalBottomSheet` for document reading layout, zoom presets,
 * and eye-care reading mode filters.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentViewSettingsSheet(
    showLayoutAndReadingOptions: Boolean,
    layoutMode: DocumentLayoutMode,
    onLayoutModeChange: (DocumentLayoutMode) -> Unit,
    readingMode: DocumentReadingMode,
    onReadingModeChange: (DocumentReadingMode) -> Unit,
    currentScale: Float,
    onZoomPresetSelected: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("sheet_document_view_settings")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = SimlabStrings.pick(lang, "Tampilan Halaman", "Page View Settings"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${(currentScale * 100f).roundToInt()}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("txt_settings_zoom_percent")
                    )
                }
            }

            if (showLayoutAndReadingOptions) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Orientasi & Tata Letak", "Orientation & Layout"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = layoutMode == DocumentLayoutMode.CONTINUOUS_VERTICAL,
                            onClick = { onLayoutModeChange(DocumentLayoutMode.CONTINUOUS_VERTICAL) },
                            leadingIcon = {
                                Icon(Icons.Default.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            label = {
                                Text(SimlabStrings.pick(lang, "Gulir Vertikal", "Vertical Scroll"), fontSize = 12.sp)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("chip_layout_vertical")
                        )
                        FilterChip(
                            selected = layoutMode == DocumentLayoutMode.HORIZONTAL_PAGER,
                            onClick = { onLayoutModeChange(DocumentLayoutMode.HORIZONTAL_PAGER) },
                            leadingIcon = {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            label = {
                                Text(SimlabStrings.pick(lang, "Per Halaman", "Page-by-Page"), fontSize = 12.sp)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("chip_layout_pager")
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = SimlabStrings.pick(lang, "Preset Zoom", "Zoom Presets"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = currentScale in 0.96f..1.04f,
                        onClick = { onZoomPresetSelected(1.0f) },
                        leadingIcon = { Icon(Icons.Default.FitScreen, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(SimlabStrings.pick(lang, "Pas Lebar", "Fit Width"), fontSize = 11.5.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("chip_zoom_fit_width")
                    )
                    FilterChip(
                        selected = currentScale in 0.80f..0.90f,
                        onClick = { onZoomPresetSelected(0.85f) },
                        leadingIcon = { Icon(Icons.Default.Book, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text(SimlabStrings.pick(lang, "Pas Hal", "Fit Page"), fontSize = 11.5.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("chip_zoom_fit_page")
                    )
                    FilterChip(
                        selected = currentScale >= 1.9f,
                        onClick = { onZoomPresetSelected(2.0f) },
                        leadingIcon = { Icon(Icons.Default.ZoomIn, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("200%", fontSize = 11.5.sp) },
                        modifier = Modifier
                            .weight(0.8f)
                            .heightIn(min = 48.dp)
                            .testTag("chip_zoom_200")
                    )
                }
            }

            if (showLayoutAndReadingOptions) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Mode Baca", "Reading Mode"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = readingMode == DocumentReadingMode.NORMAL,
                            onClick = { onReadingModeChange(DocumentReadingMode.NORMAL) },
                            leadingIcon = { Icon(Icons.Default.LightMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(SimlabStrings.pick(lang, "Normal", "Normal"), fontSize = 11.5.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("chip_reading_normal")
                        )
                        FilterChip(
                            selected = readingMode == DocumentReadingMode.SEPIA,
                            onClick = { onReadingModeChange(DocumentReadingMode.SEPIA) },
                            label = { Text(SimlabStrings.pick(lang, "Sepia", "Sepia"), fontSize = 11.5.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("chip_reading_sepia")
                        )
                        FilterChip(
                            selected = readingMode == DocumentReadingMode.DARK,
                            onClick = { onReadingModeChange(DocumentReadingMode.DARK) },
                            leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(SimlabStrings.pick(lang, "Gelap", "Dark"), fontSize = 11.5.sp) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("chip_reading_dark")
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/**
 * Floating auto-fading page pill (`Hal 1 / 12`) shown briefly while navigating PDF/DOCX pages.
 */
@Composable
fun FloatingPageIndicatorPill(
    visible: Boolean,
    currentPageOneBased: Int,
    totalPages: Int,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    AnimatedVisibility(
        visible = visible && totalPages > 0,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.86f))
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("viewer_floating_page_pill")
        ) {
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "Hal $currentPageOneBased / $totalPages",
                    "Page $currentPageOneBased / $totalPages"
                ),
                style = MaterialTheme.typography.labelMedium.copy(
                    color = MaterialTheme.colorScheme.inverseOnSurface,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                )
            )
        }
    }
}
