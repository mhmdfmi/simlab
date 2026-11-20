package com.example.ui.components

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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Asset
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.example.data.model.EquipmentLoan
import com.example.ui.theme.TealDark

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
    onDelete: () -> Unit
) {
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
                    SimlabStatusBadge(text = asset.assetCondition.displayName, variant = conditionVariant)
                    SimlabStatusBadge(text = asset.assetStatus.displayName, variant = statusVariant)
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
                        text = "Catatan: ${asset.notes}",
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
                        text = "Kategori: ${asset.categoryName.ifBlank { "Alat Praktikum" }}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Stok: ${asset.availableStock}/${asset.totalStock}",
                        color = if (asset.availableStock > 0) Color(0xFF10B981) else Color(0xFFEF4444),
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
                    ConditionCountMiniPill(label = "Baik: ${asset.effectiveGoodCount()}", tint = Color(0xFF059669))
                    ConditionCountMiniPill(label = "R.Ringan: ${asset.effectiveMinorDamageCount()}", tint = Color(0xFFD97706))
                    ConditionCountMiniPill(label = "R.Berat: ${asset.effectiveHeavyDamageCount()}", tint = Color(0xFFDC2626))
                    ConditionCountMiniPill(label = "Hilang: ${asset.effectiveLostCount()}", tint = Color(0xFF64748B))
                    val borrowedUnits = asset.borrowedCount(activeLoans)
                    if (borrowedUnits > 0) {
                        ConditionCountMiniPill(label = "Dipinjam: $borrowedUnits", tint = Color(0xFF0284C7))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onViewDetail,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("Detail", fontSize = 11.sp, maxLines = 1)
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
                            Text("Ubah", fontSize = 11.sp, maxLines = 1)
                        }
                    }

                    if (canDelete) {
                        Spacer(modifier = Modifier.width(4.dp))
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Hapus",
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
