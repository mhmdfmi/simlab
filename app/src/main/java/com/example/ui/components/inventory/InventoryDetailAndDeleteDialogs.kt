package com.example.ui.components.inventory

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.domain.inventory.AssetStockPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.LabelPrintHelper
import com.example.util.QrCodeUtils
import com.example.util.QrLabelIdentityBuilder
import com.example.util.UnifiedLabelRenderer
import com.example.ui.components.shared.DetailRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssetDetailDialog(
    asset: Asset,
    activeLoans: List<EquipmentLoan> = emptyList(),
    canEdit: Boolean,
    schoolName: String = "SIMLAB",
    workstationCount: Int = 0,
    workstations: List<WorkstationUnit> = emptyList(),
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    onOpenLabelPreview: (() -> Unit)? = null,
    onOpenWorkstations: (() -> Unit)? = null,
    onOpenTimeline: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val unitTargets = remember(asset, workstations) {
        QrLabelIdentityBuilder.expandAssetUnits(asset, workstations)
    }
    val primaryTarget = unitTargets.first()
    val labelBitmap by produceState<Bitmap?>(
        initialValue = null,
        primaryTarget,
        schoolName,
        lang,
        numberingQrPolicy.showSchoolLogoOnQr,
        numberingQrPolicy.showConditionBadgeOnQr
    ) {
        value = withContext(Dispatchers.Default) {
            val logo = QrCodeUtils.loadCachedLogoBitmapIfEnabled(context, numberingQrPolicy.showSchoolLogoOnQr)
            try {
                UnifiedLabelRenderer.createAssetUnitLabelBitmap(
                    target = primaryTarget,
                    schoolName = schoolName,
                    language = lang,
                    showConditionBadge = numberingQrPolicy.showConditionBadgeOnQr,
                    logoBitmap = logo
                )
            } finally {
                runCatching { logo?.recycle() }
            }
        }
    }
    val effectiveAvail = remember(asset, activeLoans) {
        AssetStockPolicy.effectiveAvailableStock(asset, activeLoans)
    }
    val usableUnits = remember(asset) { AssetStockPolicy.usableUnits(asset) }
    val nonActiveUnits = remember(asset) { AssetStockPolicy.nonActiveOrLostUnits(asset) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = TealLight)
                Text(localizedText("Detail & Label QR Aset", "Asset Details & QR Label"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(UnifiedLabelRenderer.PREVIEW_WIDTH_PX.toFloat() / UnifiedLabelRenderer.PREVIEW_HEIGHT_PX.toFloat())
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = labelBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = localizedText("Label QR ${asset.code} ${primaryTarget.unitBadgeText}", "QR Label ${asset.code} ${primaryTarget.unitBadgeText}"),
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            } else {
                                CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                            }
                        }
                        Text(
                            text = "${primaryTarget.unitBadgeText} • ${primaryTarget.uniqueUnitId}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (onOpenLabelPreview != null) {
                                OutlinedButton(
                                    onClick = onOpenLabelPreview,
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_open_unit_label_preview_from_detail"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        localizedText("Pratinjau (${unitTargets.size} Unit)", "Preview (${unitTargets.size} Units)"),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val res = QrCodeUtils.shareAssetUnitQrLabelBitmap(
                                        context = context,
                                        target = primaryTarget,
                                        schoolName = schoolName,
                                        language = lang,
                                        showConditionBadge = numberingQrPolicy.showConditionBadgeOnQr,
                                        showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr
                                    )
                                    if (res.isFailure) {
                                        Toast.makeText(
                                            context,
                                            SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal membuat label QR", "Failed to generate QR label"),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_share_qr_label"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = localizedText("Bagikan Label QR", "Share QR Label"), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(localizedText("Bagikan Label", "Share Label"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    val res = LabelPrintHelper.printAssetUnitLabels(
                                        context = context,
                                        targets = unitTargets,
                                        schoolName = schoolName,
                                        language = lang,
                                        preset = numberingQrPolicy.resolvedQrPreset,
                                        showConditionBadge = numberingQrPolicy.showConditionBadgeOnQr,
                                        showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr,
                                        signatory = reportSignatory
                                    )
                                    if (res.isFailure) {
                                        Toast.makeText(
                                            context,
                                            SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mencetak label QR", "Failed to print QR label"),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_print_single_qr_label"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Print, contentDescription = localizedText("Cetak Label QR", "Print QR Label"), modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (unitTargets.size > 1) localizedText("Cetak (${unitTargets.size} Unit)", "Print (${unitTargets.size} Units)")
                                    else localizedText("Cetak Label", "Print Label"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (onOpenWorkstations != null || onOpenTimeline != null) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (onOpenWorkstations != null) {
                            OutlinedButton(
                                onClick = onOpenWorkstations,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 44.dp).testTag("btn_asset_detail_workstations")
                            ) {
                                Icon(Icons.Default.Computer, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (workstationCount > 0) "${SimlabStrings.workstations(lang)} ($workstationCount)"
                                    else SimlabStrings.workstations(lang),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        if (onOpenTimeline != null) {
                            OutlinedButton(
                                onClick = onOpenTimeline,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.heightIn(min = 44.dp).testTag("btn_asset_detail_timeline")
                            ) {
                                Icon(Icons.Default.Timeline, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(SimlabStrings.assetTimeline360(lang), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                DetailRow(label = localizedText("Nama Aset", "Asset Name"), value = asset.name)
                DetailRow(label = SimlabStrings.labRoom(lang), value = "${SimlabStrings.labRoom(lang)} ${asset.labId}")
                DetailRow(label = localizedText("Kategori", "Category"), value = asset.categoryName.ifBlank { SimlabStrings.asset(lang) })
                DetailRow(label = localizedText("Merk & Tipe", "Brand & Model"), value = "${asset.brand} ${asset.model}".trim().ifBlank { "-" })
                DetailRow(label = localizedText("Kondisi Fisik Utama", "Primary Condition"), value = asset.assetCondition.labelFor(lang))
                DetailRow(
                    label = localizedText("Rincian Kondisi Unit", "Unit Condition Breakdown"),
                    value = localizedText(
                        "Baik: ${asset.effectiveGoodCount()}, R.Ringan: ${asset.effectiveMinorDamageCount()}, R.Berat: ${asset.effectiveHeavyDamageCount()}, Hilang: ${asset.effectiveLostCount()}",
                        "Good: ${asset.effectiveGoodCount()}, Minor: ${asset.effectiveMinorDamageCount()}, Heavy: ${asset.effectiveHeavyDamageCount()}, Lost: ${asset.effectiveLostCount()}"
                    )
                )
                DetailRow(label = localizedText("Status Operasional", "Operational Status"), value = asset.assetStatus.labelFor(lang))
                DetailRow(
                    label = localizedText("Ketersediaan Stok", "Stock Availability"),
                    value = localizedText(
                        "$effectiveAvail tersedia • $usableUnits siap pakai • $nonActiveUnits nonaktif/hilang (Total ${asset.totalStock})",
                        "$effectiveAvail available • $usableUnits usable • $nonActiveUnits inactive/lost (Total ${asset.totalStock})"
                    )
                )
                DetailRow(label = localizedText("Sedang Dipinjam", "Currently Borrowed"), value = SimlabStrings.unitCount(asset.borrowedCount(activeLoans), lang))

                if (asset.notes.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x20F59E0B))
                            .padding(10.dp)
                    ) {
                        Column {
                            Text(localizedText("Catatan Perawatan:", "Maintenance Notes:"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                            Text(asset.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canEdit) {
                Button(onClick = onEdit, colors = ButtonDefaults.buttonColors(containerColor = TealDark)) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(localizedText("Edit Aset", "Edit Asset"))
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.close(lang)) } }
    )
}

@Composable
fun DeleteAssetConfirmDialog(
    asset: Asset,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedText("Hapus Aset Inventaris?", "Delete Inventory Asset?"), fontWeight = FontWeight.Bold) },
        text = {
            Text(
                localizedText(
                    "Apakah Anda yakin ingin menghapus aset \"${asset.name}\" (${asset.code}) dari inventaris ${SimlabStrings.labRoom(lang)} ${asset.labId}? Tindakan ini akan menghapus data aset dari sistem.",
                    "Are you sure you want to delete asset \"${asset.name}\" (${asset.code}) from ${SimlabStrings.labRoom(lang)} ${asset.labId}? This action permanently removes the asset record."
                )
            )
        },
        confirmButton = {
            Button(onClick = onConfirmDelete, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))) {
                Text(SimlabStrings.delete(lang))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}
