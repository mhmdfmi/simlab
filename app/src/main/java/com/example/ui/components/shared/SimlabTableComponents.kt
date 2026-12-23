package com.example.ui.components.shared

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ViewColumn
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.shared.Lab
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.RecordSortOrder

@Composable
fun ConditionFilterChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    count: Int? = null
) {
    val displayLabel = if (count != null) "$label ($count)" else label
    val primary = MaterialTheme.colorScheme.primary
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) primary else MaterialTheme.colorScheme.surface,
        animationSpec = tween(durationMillis = 160),
        label = "chip_bg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        animationSpec = tween(durationMillis = 160),
        label = "chip_border"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(durationMillis = 160),
        label = "chip_text"
    )

    Box(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(999.dp))
            .semantics { selected = isSelected }
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = displayLabel,
            color = textColor,
            fontSize = 11.5.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun LocalLabFilterChips(
    scopedLabs: List<Lab>,
    selectedLabCode: String?,
    showControls: Boolean,
    onSelectLab: (String?) -> Unit,
    testTagPrefix: String
) {
    if (!showControls) return
    val lang = LocalAppLanguage.current
    ConditionFilterChip(
        label = SimlabStrings.pick(lang, "Semua Lab", "All Labs"),
        isSelected = selectedLabCode == null,
        onClick = { onSelectLab(null) },
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag("${testTagPrefix}_lab_all")
    )
    scopedLabs.forEach { lab ->
        val isLabSelected = selectedLabCode.equals(lab.code, ignoreCase = true)
        val tagCode = lab.code.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "lab" }
        ConditionFilterChip(
            label = lab.code.ifBlank { lab.name },
            isSelected = isLabSelected,
            onClick = { onSelectLab(if (isLabSelected) null else lab.code) },
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag("${testTagPrefix}_lab_$tagCode")
        )
    }
}

@Composable
fun TableHeaderCell(
    text: String,
    width: Dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .width(width)
            .padding(vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp
        )
    }
}

@Composable
fun DetailRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 0.5.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 12.dp)
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SimlabSortToggleChip(
    sortOrder: RecordSortOrder,
    onToggle: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val accent = MaterialTheme.colorScheme.primary
    val sortLabel = sortOrder.labelFor(lang)
    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Default.SwapVert,
            contentDescription = "${SimlabStrings.sort(lang)}: $sortLabel",
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "${localizedText("Urut", "Sort")}: $sortLabel",
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun <T> SimlabSortMenuChip(
    options: List<T>,
    selectedOption: T,
    optionLabel: (T) -> String,
    onSelect: (T) -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    prefix: String? = null
) {
    val lang = LocalAppLanguage.current
    val resolvedPrefix = prefix ?: localizedText("Urut", "Sort")
    var expanded by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { expanded = false }
    }
    val accent = MaterialTheme.colorScheme.primary
    val currentLabel = optionLabel(selectedOption)

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(accent.copy(alpha = 0.12f))
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 8.dp)
                .testTag(testTag),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.SwapVert,
                contentDescription = "$resolvedPrefix: $currentLabel",
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$resolvedPrefix: $currentLabel",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp)
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEachIndexed { idx, opt ->
                val isSelected = opt == selectedOption
                val label = optionLabel(opt)
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            fontSize = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurface
                        )
                    },
                    trailingIcon = {
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = localizedText("Dipilih", "Selected"),
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelect(opt)
                    },
                    modifier = Modifier.testTag("${testTag}_opt_$idx")
                )
            }
        }
    }
}

@Composable
fun SimlabFocusTableButton(
    onClick: () -> Unit,
    testTag: String = "btn_focus_table",
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)
    ) {
        Icon(
            imageVector = Icons.Default.OpenInFull,
            contentDescription = localizedText("Mode Fokus Tabel Lebar", "Wide Table Focus Mode"),
            tint = accent,
            modifier = Modifier.size(if (compact) 14.dp else 15.dp)
        )
        Text(
            text = if (compact) localizedText("Fokus", "Focus") else localizedText("Mode Fokus", "Focus Mode"),
            fontSize = if (compact) 10.5.sp else 11.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun SimlabToolbarActionChip(
    label: String,
    icon: ImageVector,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    contentDescription: String = label
) {
    Row(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.42f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = accentColor,
            modifier = Modifier.size(if (compact) 14.dp else 15.dp)
        )
        Text(
            text = label,
            fontSize = if (compact) 10.5.sp else 11.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SimlabTableToolbarHeader(
    countText: String,
    sortContent: @Composable () -> Unit,
    viewToggle: (@Composable (compact: Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier,
    focusButton: (@Composable (compact: Boolean) -> Unit)? = null,
    exportAction: (@Composable (compact: Boolean) -> Unit)? = null
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
                Text(
                    text = countText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            sortContent()
        }

        if (exportAction != null || focusButton != null || viewToggle != null) {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val needsCompact = when {
                    exportAction != null && focusButton != null && viewToggle != null -> maxWidth < 372.dp
                    else -> maxWidth < 310.dp
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (exportAction != null) {
                        Arrangement.spacedBy(6.dp)
                    } else {
                        Arrangement.spacedBy(8.dp, Alignment.End)
                    },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (exportAction != null) {
                        exportAction(needsCompact)
                        if (focusButton != null || viewToggle != null) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                    focusButton?.invoke(needsCompact)
                    viewToggle?.invoke(needsCompact)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SimlabFocusTableDialog(
    title: String,
    countLabel: String,
    isWideMode: Boolean,
    onToggleWideMode: () -> Unit,
    onDismiss: () -> Unit,
    searchQuery: String? = null,
    onSearchQueryChange: ((String) -> Unit)? = null,
    searchPlaceholder: String? = null,
    filterContent: (@Composable () -> Unit)? = null,
    sortContent: (@Composable () -> Unit)? = null,
    isTableView: Boolean? = null,
    onViewModeChange: ((Boolean) -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val lang = LocalAppLanguage.current
    val hasControls = onSearchQueryChange != null ||
        filterContent != null ||
        sortContent != null ||
        (isTableView != null && onViewModeChange != null)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            RoundedCornerShape(14.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = title,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = countLabel,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isTableView != false) {
                            val accent = MaterialTheme.colorScheme.primary
                            Row(
                                modifier = Modifier
                                    .heightIn(min = 40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(
                                        if (isWideMode) accent else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                    .clickable(onClick = onToggleWideMode)
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("btn_focus_toggle_width"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ViewColumn,
                                    contentDescription = localizedText("Lebar Kolom", "Column Width"),
                                    tint = if (isWideMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = if (isWideMode) localizedText("Lebar", "Wide") else localizedText("Standar", "Compact"),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isWideMode) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }

                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 44.dp)
                                .testTag("btn_close_focus_table")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = localizedText("Tutup Mode Fokus", "Close Focus Mode"),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = SimlabStrings.close(lang),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (hasControls) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onSearchQueryChange != null) {
                            SimlabSearchFilterBar(
                                query = searchQuery.orEmpty(),
                                onQueryChanged = onSearchQueryChange,
                                placeholder = searchPlaceholder,
                                inputTestTag = "input_focus_search"
                            )
                        }
                        if (filterContent != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clipToBounds()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                filterContent()
                            }
                        }
                        if (sortContent != null || (isTableView != null && onViewModeChange != null)) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(modifier = Modifier.padding(end = 8.dp)) {
                                    sortContent?.invoke()
                                }
                                if (isTableView != null && onViewModeChange != null) {
                                    SimlabViewModeToggle(
                                        isTableMode = isTableView,
                                        onModeChange = onViewModeChange,
                                        tableTag = "btn_focus_view_table",
                                        cardTag = "btn_focus_view_card"
                                    )
                                }
                            }
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    content()
                }
            }
        }
    }
}
