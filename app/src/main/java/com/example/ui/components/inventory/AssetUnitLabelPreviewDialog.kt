package com.example.ui.components.inventory

import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.util.AssetUnitQrTarget
import com.example.util.LabelPrintHelper
import com.example.util.QrCodeUtils
import com.example.util.QrLabelIdentityBuilder
import com.example.util.UnifiedLabelRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssetUnitLabelPreviewDialog(
    asset: Asset,
    workstations: List<WorkstationUnit> = emptyList(),
    schoolName: String = "SIMLAB",
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    onDismiss: () -> Unit,
    onPrinted: (count: Int, pages: Int) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val unitTargets = remember(asset, workstations) {
        QrLabelIdentityBuilder.expandAssetUnits(asset, workstations)
    }
    var selectedPreviewIdx by remember(asset.id, asset.code, unitTargets.size) { mutableIntStateOf(0) }
    val safePreviewIdx = selectedPreviewIdx.coerceIn(0, (unitTargets.size - 1).coerceAtLeast(0))
    val activeTarget = unitTargets[safePreviewIdx]

    var customSelectMode by remember(asset.id, asset.code) { mutableStateOf(false) }
    var selectedUnitKeys by remember(asset.id, unitTargets.size) {
        mutableStateOf(unitTargets.map { it.selectionKey }.toSet())
    }

    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        activeTarget,
        schoolName,
        lang,
        numberingQrPolicy.showSchoolLogoOnQr,
        numberingQrPolicy.showConditionBadgeOnQr
    ) {
        value = withContext(Dispatchers.Default) {
            val logo = QrCodeUtils.loadCachedLogoBitmapIfEnabled(context, numberingQrPolicy.showSchoolLogoOnQr)
            try {
                UnifiedLabelRenderer.createAssetUnitLabelBitmap(
                    target = activeTarget,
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

    val preset = numberingQrPolicy.resolvedQrPreset
    val targetsForBulkPrint = remember(customSelectMode, selectedUnitKeys, unitTargets) {
        if (customSelectMode) unitTargets.filter { it.selectionKey in selectedUnitKeys }
        else unitTargets
    }
    val bulkPages = remember(targetsForBulkPrint.size, preset) {
        LabelPrintHelper.totalLabelPages(targetsForBulkPrint.size, preset.labelsPerPage)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Column {
                    Text(
                        localizedText("Pratinjau Label QR Aset", "Asset QR Label Preview"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${asset.code} • ${unitTargets.size} unit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(UnifiedLabelRenderer.PREVIEW_WIDTH_PX.toFloat() / UnifiedLabelRenderer.PREVIEW_HEIGHT_PX.toFloat())
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = previewBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = localizedText(
                                "Pratinjau label ${asset.code} ${activeTarget.unitBadgeText}",
                                "Label preview ${asset.code} ${activeTarget.unitBadgeText}"
                            ),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = buildString {
                            append(activeTarget.unitBadgeText)
                            if (activeTarget.displayUnitMeta.isNotBlank()) {
                                append(" • ")
                                append(activeTarget.displayUnitMeta)
                            }
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "ID QR Unik: ${activeTarget.uniqueUnitId}",
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (unitTargets.size > 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = localizedText("Pilih Unit untuk Pratinjau", "Select Unit to Preview"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(
                            onClick = { customSelectMode = !customSelectMode },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_toggle_unit_multi_select")
                        ) {
                            Text(
                                text = if (customSelectMode) localizedText("Selesai Pilih", "Done Selecting")
                                else localizedText("Pilih Unit Cetak", "Select Units"),
                                fontSize = 11.5.sp
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        unitTargets.forEachIndexed { idx, target ->
                            val chipLabel = if (target.unitLabel.isNotBlank()) {
                                "${target.unitBadgeText} (${target.unitLabel})"
                            } else {
                                target.unitBadgeText
                            }
                            FilterChip(
                                selected = idx == safePreviewIdx,
                                onClick = { selectedPreviewIdx = idx },
                                label = { Text(chipLabel, fontSize = 11.sp, maxLines = 1) },
                                modifier = Modifier.testTag("chip_preview_unit_${target.safeUnitIndex}")
                            )
                        }
                    }

                    if (customSelectMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = { selectedUnitKeys = unitTargets.map { it.selectionKey }.toSet() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(localizedText("Pilih Semua", "Select All"), fontSize = 11.sp)
                            }
                            TextButton(
                                onClick = { selectedUnitKeys = emptySet() },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(localizedText("Kosongkan", "Clear"), fontSize = 11.sp)
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            unitTargets.forEachIndexed { idx, target ->
                                val isChecked = target.selectionKey in selectedUnitKeys
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                            else MaterialTheme.colorScheme.surfaceContainerLow
                                        )
                                        .clickable {
                                            selectedUnitKeys = if (isChecked) selectedUnitKeys - target.selectionKey
                                            else selectedUnitKeys + target.selectionKey
                                            selectedPreviewIdx = idx
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("row_select_unit_${target.safeUnitIndex}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isChecked) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = buildString {
                                                append(target.unitBadgeText)
                                                if (target.unitLabel.isNotBlank()) append(" • ${target.unitLabel}")
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = target.uniqueUnitId,
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val res = QrCodeUtils.shareAssetUnitQrLabelBitmap(
                                context = context,
                                target = activeTarget,
                                schoolName = schoolName,
                                language = lang,
                                showConditionBadge = numberingQrPolicy.showConditionBadgeOnQr,
                                showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr
                            )
                            if (res.isFailure) {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal membagikan label QR", "Failed to share QR label"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_share_preview_unit_label")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Bagikan Unit Ini", "Share This Unit"), fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            val res = LabelPrintHelper.printAssetUnitLabels(
                                context = context,
                                targets = listOf(activeTarget),
                                schoolName = schoolName,
                                language = lang,
                                jobName = "Label ${activeTarget.uniqueUnitId}",
                                preset = preset,
                                showConditionBadge = numberingQrPolicy.showConditionBadgeOnQr,
                                showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr,
                                signatory = reportSignatory
                            )
                            if (res.isSuccess) {
                                onPrinted(1, res.getOrDefault(1))
                            } else {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mencetak label", "Failed to print label"),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_print_single_unit_label")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Cetak Unit Ini", "Print This Unit"), fontSize = 12.sp)
                    }
                }

                if (unitTargets.size > 1) {
                    Text(
                        text = localizedText(
                            "Preset aktif: ${preset.localizedLabel(lang)} • Estimasi ${bulkPages.coerceAtLeast(1)} halaman A4",
                            "Active preset: ${preset.localizedLabel(lang)} • Est. ${bulkPages.coerceAtLeast(1)} A4 pages"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (unitTargets.size > 1) {
                Button(
                    onClick = {
                        val res = LabelPrintHelper.printAssetUnitLabels(
                            context = context,
                            targets = targetsForBulkPrint,
                            schoolName = schoolName,
                            language = lang,
                            preset = preset,
                            showConditionBadge = numberingQrPolicy.showConditionBadgeOnQr,
                            showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr,
                            signatory = reportSignatory
                        )
                        if (res.isSuccess) {
                            onPrinted(targetsForBulkPrint.size, res.getOrDefault(1))
                        } else {
                            Toast.makeText(
                                context,
                                SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mencetak label unit", "Failed to print unit labels"),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    enabled = targetsForBulkPrint.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_print_all_asset_units")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (customSelectMode) {
                            localizedText("Cetak ${targetsForBulkPrint.size} Unit Terpilih", "Print ${targetsForBulkPrint.size} Selected")
                        } else {
                            localizedText("Cetak Semua (${unitTargets.size} Unit)", "Print All (${unitTargets.size} Units)")
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(SimlabStrings.close(lang))
                }
            }
        },
        dismissButton = {
            if (unitTargets.size > 1) {
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(SimlabStrings.close(lang))
                }
            }
        }
    )
}
