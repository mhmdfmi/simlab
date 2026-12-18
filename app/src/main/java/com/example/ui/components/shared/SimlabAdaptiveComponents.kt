package com.example.ui.components.shared

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.ui.theme.localizedText

/**
 * Menghitung jumlah kolom adaptif berdasarkan lebar tersedia (tanpa hardcode lebar layar).
 */
fun computeAdaptiveColumns(availableWidth: Dp, minCardWidth: Dp = 290.dp, maxColumns: Int = 3): Int {
    if (availableWidth < 600.dp) return 1
    val raw = (availableWidth / minCardWidth).toInt().coerceAtLeast(1)
    return raw.coerceAtMost(maxColumns)
}

/**
 * Merender daftar item menjadi baris-baris grid adaptif langsung di dalam LazyColumn
 * agar virtualisasi penuh tetap terjaga (hanya baris terlihat yang dikomposisi) + animasi item halus.
 */
fun <T> LazyListScope.simlabAdaptiveGridRows(
    items: List<T>,
    columns: Int,
    isCompact: Boolean,
    keyPrefix: String,
    keySelector: (T) -> Any,
    horizontalSpacing: Dp = 10.dp,
    contentType: String = "adaptive_grid_row",
    itemContent: @Composable (item: T, isCompact: Boolean) -> Unit
) {
    if (items.isEmpty()) return
    val resolvedCols = columns.coerceAtLeast(1)
    val rows = items.chunked(resolvedCols)
    itemsIndexed(
        items = rows,
        key = { _, rowItems ->
            "${keyPrefix}_row_" + rowItems.joinToString("|") { keySelector(it).toString() }
        },
        contentType = { _, _ -> contentType }
    ) { _, rowItems ->
        Box(modifier = Modifier.animateItem()) {
            SimlabEqualHeightRow(
                rowItems = rowItems,
                columns = resolvedCols,
                isCompact = isCompact,
                horizontalSpacing = horizontalSpacing,
                itemContent = itemContent
            )
        }
    }
}

/**
 * Grid adaptif dengan tinggi card seragam per baris menggunakan IntrinsicSize.Min.
 * Catatan: Untuk daftar panjang (>10 item) di dalam LazyColumn, prioritaskan simlabAdaptiveGridRows.
 */
@Composable
fun <T> SimlabAdaptiveCardGrid(
    items: List<T>,
    modifier: Modifier = Modifier,
    minCardWidth: Dp = 290.dp,
    maxColumns: Int = 3,
    horizontalSpacing: Dp = 10.dp,
    verticalSpacing: Dp = 10.dp,
    bottomPadding: Dp = 0.dp,
    key: ((T) -> Any)? = null,
    keySelector: ((T) -> Any)? = null,
    itemContent: @Composable (item: T, isCompact: Boolean) -> Unit
) {
    if (items.isEmpty()) return

    val resolvedKeySelector = key ?: keySelector
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isCompact = maxWidth < 380.dp
        val columns = computeAdaptiveColumns(maxWidth, minCardWidth, maxColumns)
        val rows = remember(items, columns) { items.chunked(columns) }

        val scrollModifier = if (bottomPadding > 0.dp) {
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomPadding)
        } else {
            Modifier.fillMaxWidth()
        }

        Column(
            modifier = scrollModifier,
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)
                ) {
                    rowItems.forEach { item ->
                        val itemModifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                        if (resolvedKeySelector != null) {
                            androidx.compose.runtime.key(resolvedKeySelector(item)) {
                                Box(modifier = itemModifier) {
                                    itemContent(item, isCompact)
                                }
                            }
                        } else {
                            Box(modifier = itemModifier) {
                                itemContent(item, isCompact)
                            }
                        }
                    }
                    val missing = columns - rowItems.size
                    repeat(missing) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * Baris kartu ringkas untuk LazyColumn yang menjaga tinggi seragam tiap baris.
 */
@Composable
fun SimlabEqualHeightRow(
    horizontalSpacing: Dp = 10.dp,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
        content = content
    )
}

@Composable
fun <T> SimlabEqualHeightRow(
    rowItems: List<T>,
    columns: Int,
    isCompact: Boolean,
    horizontalSpacing: Dp = 10.dp,
    itemContent: @Composable (item: T, isCompact: Boolean) -> Unit
) {
    val equalizeSiblingHeights = columns > 1 && rowItems.size > 1
    Row(
        modifier = if (equalizeSiblingHeights) {
            Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        } else {
            Modifier.fillMaxWidth()
        },
        horizontalArrangement = Arrangement.spacedBy(horizontalSpacing)
    ) {
        rowItems.forEach { item ->
            Box(
                modifier = if (equalizeSiblingHeights) {
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                } else {
                    Modifier.weight(1f)
                }
            ) {
                itemContent(item, isCompact)
            }
        }
        repeat((columns - rowItems.size).coerceAtLeast(0)) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
fun SimlabStatMiniCard(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    isCompact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .animateContentSize(animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
            .padding(horizontal = if (isCompact) 10.dp else 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontSize = if (isCompact) 10.5.sp else 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(if (isCompact) 28.dp else 32.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(if (isCompact) 15.dp else 17.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = value,
            fontSize = if (isCompact) 17.sp else 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = subtitle,
            fontSize = if (isCompact) 9.5.sp else 10.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun JurusanBadge(
    majorCode: String,
    isSharedRoom: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cleanCode = majorCode.trim().uppercase().ifBlank { Lab.SHARED_MAJOR_CODE }
    val variant = when {
        isSharedRoom || cleanCode == Lab.SHARED_MAJOR_CODE -> BadgeVariant.INFO
        cleanCode == "ALL" || cleanCode.contains("LINTAS") -> BadgeVariant.PURPLE
        else -> BadgeVariant.SUCCESS
    }
    val label = if (isSharedRoom || cleanCode == Lab.SHARED_MAJOR_CODE) {
        localizedText("Ruang Bersama (UMUM)", "Shared Room (GENERAL)")
    } else {
        "${localizedText("Jurusan", "Major")} $cleanCode"
    }
    SimlabStatusBadge(
        text = label,
        variant = variant,
        fontSize = 10.sp,
        modifier = modifier
    )
}
