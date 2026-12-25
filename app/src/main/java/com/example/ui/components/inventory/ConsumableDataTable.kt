package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.domain.shared.AccessPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@Composable
fun ConsumableDataTable(
    items: List<ConsumableItem>,
    labs: List<Lab>,
    userProfile: UserProfile?,
    canOperate: Boolean,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onUseStock: (ConsumableItem) -> Unit,
    onRestock: (ConsumableItem) -> Unit,
    onEditItem: (ConsumableItem) -> Unit,
    onDeleteItem: (ConsumableItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val horizontalScrollState = rememberScrollState()
    val wScale = if (isWideMode) 1.22f else 1f
    val colCode = 140.dp * wScale
    val colName = 220.dp * wScale
    val colLab = 90.dp * wScale
    val colCategory = 155.dp * wScale
    val colStock = 135.dp * wScale
    val colStatus = 130.dp * wScale
    val colNotes = 190.dp * wScale
    val colActions = if (canOperate) 215.dp else 80.dp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
        ) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(text = localizedText("KODE", "CODE"), width = colCode)
                TableHeaderCell(text = localizedText("NAMA BAHAN", "ITEM NAME"), width = colName)
                TableHeaderCell(text = localizedText("RUANG LAB", "LAB ROOM"), width = colLab)
                TableHeaderCell(text = localizedText("KATEGORI", "CATEGORY"), width = colCategory)
                TableHeaderCell(text = localizedText("STOK / MIN", "STOCK / MIN"), width = colStock)
                TableHeaderCell(text = "STATUS", width = colStatus)
                TableHeaderCell(text = localizedText("CATATAN RAK", "SHELF NOTES"), width = colNotes)
                if (canOperate) {
                    TableHeaderCell(text = localizedText("AKSI", "ACTIONS"), width = colActions)
                }
            }

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(
                state = tableListState,
                modifier = Modifier.fillMaxSize().testTag("consumable_data_table_list")
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.id.ifBlank { item.code } },
                    contentType = { _, _ -> "consumable_table_row" }
                ) { index, item ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }
                    val badgeVariant = when {
                        item.isOutOfStock -> BadgeVariant.DANGER
                        item.isLowStock -> BadgeVariant.WARNING
                        else -> BadgeVariant.SUCCESS
                    }
                    val badgeText = when {
                        item.isOutOfStock -> localizedText("Habis", "Out of Stock")
                        item.isLowStock -> localizedText("Stok Menipis", "Low Stock")
                        else -> localizedText("Aman", "Sufficient")
                    }
                    val canDeleteRow = AccessPolicy.canOperateLab(userProfile, item.labId, labs)

                    Row(
                        modifier = Modifier
                            .animateItem()
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(colCode)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x200284C7))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = item.code,
                                    color = Color(0xFF0284C7),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Column(modifier = Modifier.width(colName).padding(end = 12.dp)) {
                            Text(
                                text = item.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = if (isWideMode) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${localizedText("Satuan", "Unit")}: ${item.unit}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1
                            )
                        }

                        Box(modifier = Modifier.width(colLab)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = item.labId,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        Box(modifier = Modifier.width(colCategory).padding(end = 8.dp)) {
                            Text(
                                text = item.category.ifBlank { "-" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(modifier = Modifier.width(colStock).padding(end = 8.dp)) {
                            Text(
                                text = "${item.currentStock} ${item.unit}",
                                color = if (item.isLowStock) Color(0xFFEF4444) else Color(0xFF059669),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${localizedText("Min", "Min")}: ${item.minStock} ${item.unit}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.5.sp
                            )
                        }

                        Box(modifier = Modifier.width(colStatus)) {
                            SimlabStatusBadge(text = badgeText, variant = badgeVariant)
                        }

                        Box(modifier = Modifier.width(colNotes).padding(end = 8.dp)) {
                            Text(
                                text = item.notes.ifBlank { "-" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.5.sp,
                                maxLines = if (isWideMode) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (canOperate) {
                            Row(
                                modifier = Modifier.width(colActions),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (item.currentStock > 0) Color(0x200284C7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                        .clickable(enabled = item.currentStock > 0) { onUseStock(item) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Remove,
                                        contentDescription = localizedText("Pakai Stok", "Use Stock"),
                                        tint = if (item.currentStock > 0) Color(0xFF0284C7) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x20059669))
                                        .clickable { onRestock(item) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Add,
                                        contentDescription = localizedText("Restock", "Restock"),
                                        tint = Color(0xFF059669),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2014B8A6))
                                        .clickable { onEditItem(item) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = SimlabStrings.edit(lang),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (canDeleteRow) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0x18EF4444))
                                            .clickable { onDeleteItem(item) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = SimlabStrings.delete(lang),
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(if (isFocusMode) 16.dp else 84.dp)) }
            }
        }
    }
}
