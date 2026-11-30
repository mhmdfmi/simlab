package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Asset
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.DamageSeverity
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.domain.AssetStockPolicy
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ReportDetailDialog(
    report: DamageReport,
    canDelete: Boolean = false,
    onDelete: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val dateLocale = if (lang == com.example.data.repository.AppLanguage.ENGLISH) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    val fullDateFormat = remember(lang) {
        SimpleDateFormat(SimlabStrings.pick(lang, "EEEE, dd MMMM yyyy • HH:mm 'WIB'", "EEEE, dd MMMM yyyy • HH:mm"), dateLocale)
    }
    val dateStr = report.createdAt?.toDate()?.let { fullDateFormat.format(it) } ?: "-"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFEF4444))
                Text(SimlabStrings.pick(lang, "Detail Laporan Kerusakan", "Damage Report Details"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(label = SimlabStrings.pick(lang, "ID Laporan", "Report ID"), value = report.id)
                DetailRow(label = SimlabStrings.labRoom(lang), value = report.labName.ifBlank { report.labId })
                DetailRow(label = SimlabStrings.pick(lang, "Aset / Komponen", "Asset / Component"), value = report.assetName.ifBlank { SimlabStrings.pick(lang, "Sarana Lab", "Lab Facility") })
                DetailRow(label = SimlabStrings.pick(lang, "Tingkat Urgensi", "Severity Level"), value = report.damageSeverity.labelFor(lang))
                DetailRow(label = SimlabStrings.pick(lang, "Status Investigasi", "Investigation Status"), value = report.reportStatus.labelFor(lang))
                DetailRow(label = SimlabStrings.pick(lang, "Nama Pelapor", "Reporter"), value = report.reporterName)
                DetailRow(label = SimlabStrings.pick(lang, "Waktu Lapor", "Reported At"), value = dateStr)
                DetailRow(label = SimlabStrings.pick(lang, "Tindak Lanjut", "Action Taken"), value = report.actionTaken.ifBlank { SimlabStrings.pick(lang, "Belum ada tindakan", "No action yet") })

                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(10.dp)
                ) {
                    Column {
                        Text(SimlabStrings.pick(lang, "Deskripsi Kerusakan:", "Damage Description:"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(report.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.close(lang)) }
        },
        dismissButton = {
            if (canDelete) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFEF4444))
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(SimlabStrings.pick(lang, "Hapus Laporan", "Delete Report"))
                }
            }
        }
    )
}

@Composable
fun CreateDamageReportDialog(
    labs: List<Lab>,
    defaultLabId: String,
    userProfile: UserProfile?,
    initialAsset: Asset? = null,
    labAssets: List<Asset> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (DamageReport) -> Unit
) {
    val lang = LocalAppLanguage.current
    val labCodes = remember(labs) { labs.map { it.code } }
    var selectedLabCode by remember(initialAsset, defaultLabId, labCodes) {
        val preferred = initialAsset?.labId?.takeIf { it in labCodes }
            ?: defaultLabId.takeIf { it.isNotBlank() && it in labCodes }
            ?: labCodes.firstOrNull().orEmpty()
        mutableStateOf(preferred)
    }
    var selectedAssetId by remember(initialAsset) { mutableStateOf(initialAsset?.id.orEmpty()) }
    var linkedAssetDisplay by remember(initialAsset) {
        mutableStateOf(
            if (initialAsset != null) "${initialAsset.name} (${initialAsset.code})" else ""
        )
    }
    var assetName by remember(initialAsset) {
        mutableStateOf(
            if (initialAsset != null) "${initialAsset.name} (${initialAsset.code})" else ""
        )
    }
    var description by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf(DamageSeverity.MEDIUM) }

    val matchingLabAssets = remember(labAssets, selectedLabCode) {
        labAssets.filter { it.labId.equals(selectedLabCode, ignoreCase = true) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(SimlabStrings.pick(lang, "Catat Laporan Kerusakan", "Log Damage Report"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${SimlabStrings.labRoom(lang)}:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (labCodes.isEmpty()) {
                    Text(SimlabStrings.pick(lang, "Belum ada Ruang Lab dalam cakupan Anda.", "No Lab Rooms in your scope."), color = Color(0xFFEF4444), fontSize = 11.sp)
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        labCodes.forEach { lCode ->
                            ConditionFilterChip(
                                label = lCode,
                                isSelected = selectedLabCode == lCode,
                                onClick = {
                                    selectedLabCode = lCode
                                    if (selectedAssetId.isNotBlank() &&
                                        matchingLabAssets.none { it.id == selectedAssetId && it.labId.equals(lCode, ignoreCase = true) }
                                    ) {
                                        selectedAssetId = ""
                                        linkedAssetDisplay = ""
                                    }
                                }
                            )
                        }
                    }
                }

                if (matchingLabAssets.isNotEmpty()) {
                    Text(SimlabStrings.pick(lang, "Tautkan Aset Inventaris (Opsional):", "Link Inventory Asset (Optional):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ConditionFilterChip(
                            label = SimlabStrings.pick(lang, "Input Manual", "Manual Input"),
                            isSelected = selectedAssetId.isBlank(),
                            onClick = {
                                selectedAssetId = ""
                                linkedAssetDisplay = ""
                            }
                        )
                        matchingLabAssets.take(15).forEach { asset ->
                            ConditionFilterChip(
                                label = "${asset.code} • ${asset.name}",
                                isSelected = selectedAssetId == asset.id,
                                onClick = {
                                    val display = "${asset.name} (${asset.code})"
                                    selectedAssetId = asset.id
                                    linkedAssetDisplay = display
                                    assetName = display
                                }
                            )
                        }
                    }
                }

                Text(SimlabStrings.pick(lang, "Tingkat Urgensi Kerusakan:", "Damage Severity Level:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DamageSeverity.entries.forEach { sev ->
                        ConditionFilterChip(
                            label = sev.labelFor(lang),
                            isSelected = severity == sev,
                            onClick = { severity = sev }
                        )
                    }
                }

                OutlinedTextField(
                    value = assetName,
                    onValueChange = {
                        assetName = it
                        if (selectedAssetId.isNotBlank() && it.trim() != linkedAssetDisplay.trim()) {
                            selectedAssetId = ""
                            linkedAssetDisplay = ""
                        }
                    },
                    label = { Text(SimlabStrings.pick(lang, "Nama Aset / Komponen Bermasalah", "Affected Asset / Component Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Deskripsi Kerusakan / Kendala", "Damage / Issue Description")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "Jelaskan gejala, nomor unit, atau dampak kerusakan...", "Describe symptoms, unit number, or impact...")) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = selectedLabCode.isNotBlank(),
                onClick = {
                    val matchedLab = labs.firstOrNull { it.code.equals(selectedLabCode, ignoreCase = true) }
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(
                        labId = selectedLabCode,
                        labs = labs,
                        actor = userProfile
                    )
                    onSubmit(
                        DamageReport(
                            labId = selectedLabCode,
                            labName = matchedLab?.name ?: selectedLabCode,
                            majorId = scopeMeta.majorId,
                            majorCode = scopeMeta.majorCode,
                            assetId = selectedAssetId,
                            assetName = assetName.ifBlank { SimlabStrings.pick(lang, "Sarana Lab", "Lab Facility") },
                            reporterName = userProfile?.name ?: "Pengelola Lab",
                            description = description.ifBlank { SimlabStrings.pick(lang, "Perlu pengecekan kondisi fisik", "Requires physical condition inspection") },
                            severity = severity.code,
                            status = DamageReportStatus.PENDING.code,
                            reportedBy = userProfile?.id.orEmpty()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
            ) {
                Text(SimlabStrings.pick(lang, "Kirim Laporan", "Submit Report"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}

@Composable
fun UpdateDamageReportStatusDialog(
    report: DamageReport,
    nextStatus: DamageReportStatus,
    defaultActionNote: String,
    linkedAsset: Asset?,
    onDismiss: () -> Unit,
    onConfirm: (actionNote: String, syncCounts: List<Int>?) -> Unit
) {
    val lang = LocalAppLanguage.current
    var actionNote by remember(defaultActionNote) { mutableStateOf(defaultActionNote) }
    var shouldSyncAsset by remember(linkedAsset) { mutableStateOf(false) }
    var goodStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveGoodCount() ?: 0).toString()) }
    var minorStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveMinorDamageCount() ?: 0).toString()) }
    var heavyStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveHeavyDamageCount() ?: 0).toString()) }
    var lostStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveLostCount() ?: 0).toString()) }

    val g = goodStr.toIntOrNull() ?: 0
    val m = minorStr.toIntOrNull() ?: 0
    val h = heavyStr.toIntOrNull() ?: 0
    val l = lostStr.toIntOrNull() ?: 0
    val previewUsable = g + m

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = TealDark)
                Text(SimlabStrings.pick(lang, "Ubah Status Laporan?", "Update Report Status?"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Laporan '${report.assetName.ifBlank { "Sarana Lab" }}' (${report.labName.ifBlank { report.labId }}) akan diubah menjadi '${nextStatus.labelFor(lang)}'.",
                        "Report '${report.assetName.ifBlank { "Lab Facility" }}' (${report.labName.ifBlank { report.labId }}) will be updated to '${nextStatus.labelFor(lang)}'."
                    ),
                    fontSize = 12.5.sp
                )
                OutlinedTextField(
                    value = actionNote,
                    onValueChange = { actionNote = it },
                    label = { Text(SimlabStrings.pick(lang, "Catatan Tindak Lanjut", "Action Taken Notes")) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                if (linkedAsset != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = shouldSyncAsset,
                            onCheckedChange = { shouldSyncAsset = it }
                        )
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Sekaligus sinkronkan kondisi unit aset ${linkedAsset.code}",
                                "Also sync condition counts for asset ${linkedAsset.code}"
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (shouldSyncAsset) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = goodStr,
                                onValueChange = { goodStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text(SimlabStrings.pick(lang, "Baik", "Good")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = minorStr,
                                onValueChange = { minorStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text(SimlabStrings.pick(lang, "R.Ringan", "Minor")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = heavyStr,
                                onValueChange = { heavyStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text(SimlabStrings.pick(lang, "R.Berat", "Heavy")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = lostStr,
                                onValueChange = { lostStr = it.filter { ch -> ch.isDigit() } },
                                label = { Text(SimlabStrings.pick(lang, "Hilang", "Lost")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        val previewTotal = g + m + h + l
                        val previewNonActive = AssetStockPolicy.nonActiveOrLostUnits(
                            linkedAsset.copy(goodCount = g, minorDamageCount = m, heavyDamageCount = h, lostCount = l, totalStock = previewTotal)
                        )
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Total: $previewTotal • Siap Pakai: $previewUsable • Nonaktif/Hilang: $previewNonActive",
                                "Total: $previewTotal • Usable: $previewUsable • Non-Active/Lost: $previewNonActive"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sync = if (linkedAsset != null && shouldSyncAsset) listOf(g, m, h, l) else null
                    onConfirm(actionNote, sync)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_confirm_report_status")
            ) {
                Text(SimlabStrings.pick(lang, "Ya, Perbarui", "Yes, Update"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
