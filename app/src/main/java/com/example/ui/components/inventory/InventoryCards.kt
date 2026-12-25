package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.domain.inventory.AssetStockPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssetItemCardWithActions(
    asset: Asset,
    activeLoans: List<EquipmentLoan> = emptyList(),
    canEdit: Boolean,
    canDelete: Boolean,
    isCompact: Boolean = false,
    onEdit: () -> Unit,
    onViewDetail: () -> Unit,
    onViewLabel: () -> Unit = onViewDetail,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val conditionVariant = when (asset.assetCondition) {
        AssetCondition.GOOD -> BadgeVariant.SUCCESS
        AssetCondition.MINOR_DAMAGE -> BadgeVariant.WARNING
        AssetCondition.HEAVY_DAMAGE -> BadgeVariant.DANGER
        AssetCondition.LOST -> BadgeVariant.DANGER
    }
    val statusVariant = when (asset.assetStatus) {
        AssetStatus.AVAILABLE -> BadgeVariant.SUCCESS
        AssetStatus.IN_USE -> BadgeVariant.INFO
        AssetStatus.UNDER_REPAIR -> BadgeVariant.WARNING
        AssetStatus.DISPOSED -> BadgeVariant.NEUTRAL
    }
    val effectiveAvail = AssetStockPolicy.effectiveAvailableStock(asset, activeLoans)
    val usableUnits = AssetStockPolicy.usableUnits(asset)
    val nonActiveUnits = AssetStockPolicy.nonActiveOrLostUnits(asset)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(if (isCompact) 12.dp else 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x200284C7), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${asset.labId} • ${asset.code}",
                            color = Color(0xFF0284C7),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1
                        )
                    }
                    SimlabStatusBadge(text = asset.assetCondition.labelFor(lang), variant = conditionVariant)
                    SimlabStatusBadge(text = asset.assetStatus.labelFor(lang), variant = statusVariant)
                    if (AssetStockPolicy.needsRepairOrMinorDamage(asset) && asset.assetCondition == AssetCondition.GOOD) {
                        SimlabStatusBadge(text = localizedText("Perlu Perbaikan", "Needs Repair"), variant = BadgeVariant.WARNING)
                    }
                    if (nonActiveUnits > 0 && asset.assetStatus != AssetStatus.DISPOSED) {
                        SimlabStatusBadge(text = localizedText("Nonaktif: $nonActiveUnits", "Inactive: $nonActiveUnits"), variant = BadgeVariant.DANGER)
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = asset.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = if (isCompact) 14.sp else 15.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (asset.brand.isNotBlank() || asset.model.isNotBlank()) {
                    Text(
                        text = "${asset.brand} ${asset.model}".trim(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (asset.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = localizedText("Catatan: ${asset.notes}", "Notes: ${asset.notes}"),
                        color = Color(0xFFF59E0B),
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Column {
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = asset.categoryName.ifBlank { SimlabStrings.asset(lang) },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = localizedText("$effectiveAvail tersedia / ${asset.totalStock} total", "$effectiveAvail available / ${asset.totalStock} total"),
                        color = if (effectiveAvail > 0) Color(0xFF10B981) else Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ConditionCountMiniPill(label = localizedText("Siap Pakai: $usableUnits", "Usable: $usableUnits"), tint = Color(0xFF0F766E))
                    ConditionCountMiniPill(label = localizedText("Baik: ${asset.effectiveGoodCount()}", "Good: ${asset.effectiveGoodCount()}"), tint = Color(0xFF059669))
                    ConditionCountMiniPill(label = localizedText("R.Ringan: ${asset.effectiveMinorDamageCount()}", "Minor: ${asset.effectiveMinorDamageCount()}"), tint = Color(0xFFD97706))
                    ConditionCountMiniPill(label = localizedText("R.Berat: ${asset.effectiveHeavyDamageCount()}", "Heavy: ${asset.effectiveHeavyDamageCount()}"), tint = Color(0xFFDC2626))
                    ConditionCountMiniPill(label = localizedText("Hilang: ${asset.effectiveLostCount()}", "Lost: ${asset.effectiveLostCount()}"), tint = Color(0xFF64748B))
                    val borrowedUnits = asset.borrowedCount(activeLoans)
                    if (borrowedUnits > 0) {
                        ConditionCountMiniPill(label = localizedText("Dipinjam: $borrowedUnits", "Borrowed: $borrowedUnits"), tint = Color(0xFF0284C7))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onViewLabel,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_asset_card_label_${asset.code}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = localizedText("Pratinjau Label QR", "Preview QR Label"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    OutlinedButton(
                        onClick = onViewDetail,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(localizedText("Detail", "Details"), fontSize = 11.sp, maxLines = 1)
                    }

                    if (canEdit) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Button(
                            onClick = onEdit,
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(36.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(SimlabStrings.edit(lang), fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    if (canDelete) {
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = SimlabStrings.delete(lang),
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConditionCountMiniPill(label: String, tint: Color) {
    Box(
        modifier = Modifier
            .background(tint.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = tint,
            maxLines = 1,
            softWrap = false
        )
    }
}
