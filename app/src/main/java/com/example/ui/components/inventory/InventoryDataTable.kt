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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@Composable
fun InventoryStatMiniCard(
    title: String,
    value: String,
    icon: ImageVector,
    tint: Color,
    bgTint: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(text = title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            }
        }
    }
}

@Composable
fun InventoryDataTable(
    assets: List<Asset>,
    activeLoans: List<EquipmentLoan> = emptyList(),
    labs: List<Lab> = emptyList(),
    userProfile: UserProfile?,
    modifier: Modifier = Modifier,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onEditAsset: (Asset) -> Unit,
    onViewDetail: (Asset) -> Unit,
    onViewLabel: (Asset) -> Unit = onViewDetail,
    onDeleteAsset: (Asset) -> Unit
) {
    val lang = LocalAppLanguage.current
    val horizontalScrollState = rememberScrollState()
    val wScale = if (isWideMode) 1.25f else 1f
    val colCode = 120.dp * wScale
    val colName = 230.dp * wScale
    val colLab = 85.dp * wScale
    val colCategory = 115.dp * wScale
    val colCondition = 135.dp * wScale
    val colCondDetail = 210.dp * wScale
    val colStatus = 155.dp * wScale
    val colStock = 150.dp * wScale
    val colActions = 216.dp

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
                TableHeaderCell(text = localizedText("NAMA & SPESIFIKASI", "NAME & SPECS"), width = colName)
                TableHeaderCell(text = localizedText("RUANG LAB", "LAB ROOM"), width = colLab)
                TableHeaderCell(text = localizedText("KATEGORI", "CATEGORY"), width = colCategory)
                TableHeaderCell(text = localizedText("KONDISI", "CONDITION"), width = colCondition)
                TableHeaderCell(text = localizedText("RINCIAN KONDISI (UNIT)", "UNIT BREAKDOWN"), width = colCondDetail)
                TableHeaderCell(text = "STATUS", width = colStatus)
                TableHeaderCell(text = localizedText("STOK (TERSEDIA)", "STOCK (AVAILABLE)"), width = colStock)
                TableHeaderCell(text = localizedText("AKSI", "ACTIONS"), width = colActions)
            }

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(
                state = tableListState,
                modifier = Modifier.fillMaxSize().testTag("inventory_data_table_list")
            ) {
                itemsIndexed(
                    items = assets,
                    key = { _, item -> item.id.ifBlank { item.code } },
                    contentType = { _, _ -> "inventory_table_row" }
                ) { index, asset ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }
                    val canEditRow = AccessPolicy.canAct(AccessAction.MANAGE_ASSETS, userProfile, asset.labId, labs)
                    val canDeleteRow = AccessPolicy.canAct(AccessAction.DELETE_ASSET, userProfile, asset.labId, labs)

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
                                    text = asset.code,
                                    color = Color(0xFF0284C7),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1
                                )
                            }
                        }

                        Column(modifier = Modifier.width(colName).padding(end = 12.dp)) {
                            Text(
                                text = asset.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = if (isWideMode) 2 else 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val spec = "${asset.brand} ${asset.model}".trim()
                            if (spec.isNotBlank()) {
                                Text(
                                    text = spec,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Box(modifier = Modifier.width(colLab)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = asset.labId,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }

                        Box(modifier = Modifier.width(colCategory).padding(end = 8.dp)) {
                            Text(
                                text = asset.categoryName.ifBlank { SimlabStrings.asset(lang) },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Box(modifier = Modifier.width(colCondition)) {
                            val conditionVariant = when (asset.assetCondition) {
                                AssetCondition.GOOD -> BadgeVariant.SUCCESS
                                AssetCondition.MINOR_DAMAGE -> BadgeVariant.WARNING
                                AssetCondition.HEAVY_DAMAGE -> BadgeVariant.DANGER
                                AssetCondition.LOST -> BadgeVariant.DANGER
                            }
                            SimlabStatusBadge(text = asset.assetCondition.labelFor(lang), variant = conditionVariant)
                        }

                        Column(modifier = Modifier.width(colCondDetail).padding(end = 8.dp)) {
                            Text(
                                text = localizedText(
                                    "Baik: ${asset.effectiveGoodCount()} • R.Ringan: ${asset.effectiveMinorDamageCount()}",
                                    "Good: ${asset.effectiveGoodCount()} • Minor: ${asset.effectiveMinorDamageCount()}"
                                ),
                                color = Color(0xFF059669),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = localizedText(
                                    "R.Berat: ${asset.effectiveHeavyDamageCount()} • Hilang: ${asset.effectiveLostCount()}",
                                    "Heavy: ${asset.effectiveHeavyDamageCount()} • Lost: ${asset.effectiveLostCount()}"
                                ),
                                color = if (asset.effectiveHeavyDamageCount() + asset.effectiveLostCount() > 0) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Column(modifier = Modifier.width(colStatus)) {
                            val statusVariant = when (asset.assetStatus) {
                                AssetStatus.AVAILABLE -> BadgeVariant.SUCCESS
                                AssetStatus.IN_USE -> BadgeVariant.INFO
                                AssetStatus.UNDER_REPAIR -> BadgeVariant.WARNING
                                AssetStatus.DISPOSED -> BadgeVariant.NEUTRAL
                            }
                            SimlabStatusBadge(text = asset.assetStatus.labelFor(lang), variant = statusVariant)
                            if (AssetStockPolicy.needsRepairOrMinorDamage(asset) && asset.assetCondition == AssetCondition.GOOD) {
                                Text(
                                    text = localizedText("Perlu perbaikan (${asset.effectiveMinorDamageCount()})", "Needs repair (${asset.effectiveMinorDamageCount()})"),
                                    color = Color(0xFFD97706),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Column(modifier = Modifier.width(colStock)) {
                            val effectiveAvail = AssetStockPolicy.effectiveAvailableStock(asset, activeLoans)
                            val usableUnits = AssetStockPolicy.usableUnits(asset)
                            val nonActiveUnits = AssetStockPolicy.nonActiveOrLostUnits(asset)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "$effectiveAvail",
                                    color = if (effectiveAvail > 0) Color(0xFF10B981) else Color(0xFFEF4444),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = " / ${SimlabStrings.unitCount(asset.totalStock, lang)}",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            Text(
                                text = if (nonActiveUnits > 0) {
                                    localizedText("Siap: $usableUnits • Nonaktif: $nonActiveUnits", "Usable: $usableUnits • Inactive: $nonActiveUnits")
                                } else {
                                    localizedText("Siap pakai: $usableUnits", "Usable: $usableUnits")
                                },
                                color = if (nonActiveUnits > 0) Color(0xFFDC2626) else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                            val borrowedUnits = asset.borrowedCount(activeLoans)
                            if (borrowedUnits > 0) {
                                Text(
                                    text = localizedText("Dipinjam: ${SimlabStrings.unitCount(borrowedUnits, lang)}", "Borrowed: ${SimlabStrings.unitCount(borrowedUnits, lang)}"),
                                    color = Color(0xFF0284C7),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.width(colActions),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canEditRow) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2514B8A6))
                                        .clickable { onEditAsset(asset) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.Edit, contentDescription = localizedText("Edit Aset", "Edit Asset"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                                        Text(text = SimlabStrings.edit(lang), color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                    .clickable { onViewLabel(asset) }
                                    .testTag("btn_asset_table_label_${asset.code}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.QrCode2,
                                    contentDescription = localizedText("Label QR", "QR Label"),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { onViewDetail(asset) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Info, contentDescription = localizedText("Detail", "Details"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                            if (canDeleteRow) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x15EF4444))
                                        .clickable { onDeleteAsset(asset) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = localizedText("Hapus Aset", "Delete Asset"), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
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
