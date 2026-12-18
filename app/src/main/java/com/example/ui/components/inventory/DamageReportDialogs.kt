package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.WorkstationUnit
import com.example.domain.inventory.AssetDamageSyncPolicy
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.DetailRow

@Composable
fun ReportDetailDialog(
    report: DamageReport,
    canDelete: Boolean = false,
    onDelete: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val dateLocale = if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    val fullDateFormat = remember(lang) {
        SimpleDateFormat(SimlabStrings.pick(lang, "EEEE, dd MMMM yyyy • HH:mm 'WIB'", "EEEE, dd MMMM yyyy • HH:mm"), dateLocale)
    }
    val dateStr = report.createdAt?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val reportedCond = report.effectiveReportedCondition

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
                if (reportedCond != null) {
                    DetailRow(
                        label = SimlabStrings.pick(lang, "Kondisi & Jumlah", "Condition & Qty"),
                        value = "${reportedCond.labelFor(lang)} • ${SimlabStrings.unitCount(report.affectedQuantity.coerceAtLeast(1), lang)}"
                    )
                }
                if (report.targetUnitLabels.isNotEmpty()) {
                    DetailRow(
                        label = SimlabStrings.pick(lang, "Unit / PC Terdampak", "Affected Units / PCs"),
                        value = report.targetUnitLabels.joinToString(", ")
                    )
                }
                DetailRow(label = SimlabStrings.pick(lang, "Tingkat Urgensi", "Severity Level"), value = report.damageSeverity.labelFor(lang))
                DetailRow(label = SimlabStrings.pick(lang, "Status Investigasi", "Investigation Status"), value = report.reportStatus.labelFor(lang))
                if (report.stockSyncState.isNotBlank()) {
                    val syncLabel = when (report.stockSyncState) {
                        DamageReport.SYNC_APPLIED -> SimlabStrings.pick(lang, "Stok Terkurangi Otomatis", "Stock Deducted Automatically")
                        DamageReport.SYNC_RESTORED -> SimlabStrings.pick(lang, "Stok Telah Dipulihkan", "Stock Restored")
                        DamageReport.SYNC_KEPT_DAMAGED -> SimlabStrings.pick(lang, "Kondisi Rusak Dipertahankan", "Kept Damaged in Inventory")
                        else -> report.stockSyncState
                    }
                    DetailRow(label = SimlabStrings.pick(lang, "Sinkronisasi Stok", "Stock Sync"), value = syncLabel)
                }
                if (report.sourceLoanId.isNotBlank()) {
                    DetailRow(
                        label = SimlabStrings.pick(lang, "Sumber Peminjaman", "Source Loan ID"),
                        value = report.sourceLoanId.takeLast(8).uppercase()
                    )
                }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateDamageReportDialog(
    labs: List<Lab>,
    defaultLabId: String,
    userProfile: UserProfile?,
    initialAsset: Asset? = null,
    labAssets: List<Asset> = emptyList(),
    sharedWorkstations: List<WorkstationUnit> = emptyList(),
    activeLoans: List<EquipmentLoan> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (DamageReport) -> Unit
) {
    val lang = LocalAppLanguage.current
    val labCodes = remember(labs) { labs.map { it.code } }
    var selectedLabCode by rememberSaveable(initialAsset?.labId, defaultLabId, labCodes) {
        val preferred = initialAsset?.labId?.takeIf { it in labCodes }
            ?: defaultLabId.takeIf { it.isNotBlank() && it in labCodes }
            ?: labCodes.firstOrNull().orEmpty()
        mutableStateOf(preferred)
    }

    val matchingLabAssets = remember(labAssets, selectedLabCode) {
        labAssets.filter { it.labId.equals(selectedLabCode, ignoreCase = true) }
            .sortedBy { it.name.lowercase() }
    }

    var assetSearchQuery by rememberSaveable { mutableStateOf("") }
    var selectedAssetId by rememberSaveable(initialAsset?.id) {
        mutableStateOf(initialAsset?.id.orEmpty())
    }
    LaunchedEffect(matchingLabAssets) {
        if (selectedAssetId.isBlank() || matchingLabAssets.none { it.id == selectedAssetId }) {
            selectedAssetId = matchingLabAssets.firstOrNull()?.id.orEmpty()
        }
    }

    val selectedAsset = remember(matchingLabAssets, selectedAssetId) {
        matchingLabAssets.firstOrNull { it.id == selectedAssetId }
    }

    var selectedCondition by rememberSaveable { mutableStateOf(AssetCondition.HEAVY_DAMAGE) }
    var severity by rememberSaveable { mutableStateOf(AssetDamageSyncPolicy.defaultSeverityForCondition(AssetCondition.HEAVY_DAMAGE)) }
    var affectedQty by rememberSaveable { mutableIntStateOf(1) }
    var selectedUnitLabels by rememberSaveable(
        stateSaver = listSaver(
            save = { it },
            restore = { it }
        )
    ) {
        mutableStateOf<List<String>>(emptyList())
    }
    var unitSearchQuery by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }

    val assetWorkstations = remember(sharedWorkstations, selectedLabCode, selectedAssetId) {
        if (selectedAssetId.isBlank()) emptyList()
        else sharedWorkstations
            .filter { it.labId.equals(selectedLabCode, ignoreCase = true) && it.assetId == selectedAssetId }
            .sortedBy { it.unitLabel.lowercase() }
    }
    val hasWorkstationRegistry = assetWorkstations.isNotEmpty()
    val loanedQty = remember(selectedAsset, activeLoans) {
        selectedAsset?.activeLoanedQuantity(activeLoans) ?: 0
    }
    val maxReportable = remember(selectedAsset, selectedCondition, loanedQty) {
        if (selectedAsset == null) 0
        else AssetDamageSyncPolicy.maxReportableQuantity(selectedAsset, selectedCondition, loanedQty)
    }

    LaunchedEffect(selectedAssetId, selectedCondition, assetWorkstations.size) {
        selectedUnitLabels = emptyList()
        unitSearchQuery = ""
        affectedQty = if (maxReportable > 0) 1 else 0
    }

    val effectiveQty = if (hasWorkstationRegistry) selectedUnitLabels.size else affectedQty
    val previewApply = remember(selectedAsset, selectedCondition, effectiveQty, loanedQty, maxReportable) {
        if (selectedAsset != null && effectiveQty in 1..maxReportable) {
            runCatching {
                AssetDamageSyncPolicy.applyDamage(
                    asset = selectedAsset,
                    reportedCondition = selectedCondition,
                    affectedQuantity = effectiveQty,
                    loanedQuantity = loanedQty
                ).normalizedAsset
            }.getOrNull()
        } else null
    }

    val canSubmit = selectedLabCode.isNotBlank() &&
        selectedAsset != null &&
        maxReportable > 0 &&
        effectiveQty in 1..maxReportable &&
        (!hasWorkstationRegistry || selectedUnitLabels.isNotEmpty())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                SimlabStrings.pick(lang, "Catat Laporan Kerusakan", "Log Damage Report"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${SimlabStrings.labRoom(lang)}:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (labCodes.isEmpty()) {
                    Text(
                        SimlabStrings.pick(lang, "Belum ada Ruang Lab dalam cakupan Anda.", "No Lab Rooms in your scope."),
                        color = Color(0xFFEF4444),
                        fontSize = 11.sp
                    )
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
                                    assetSearchQuery = ""
                                }
                            )
                        }
                    }
                }

                Text(
                    SimlabStrings.pick(lang, "Pilih Aset Inventaris *", "Select Inventory Asset *"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (matchingLabAssets.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x18EF4444))
                            .border(1.dp, Color(0x40EF4444), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            SimlabStrings.pick(
                                lang,
                                "Belum ada aset inventaris terdaftar di Ruang Lab $selectedLabCode. Tambahkan aset di menu Inventaris terlebih dahulu.",
                                "No inventory assets registered in Lab Room $selectedLabCode. Please add an asset in Inventory first."
                            ),
                            fontSize = 11.5.sp,
                            color = Color(0xFFEF4444)
                        )
                    }
                } else {
                    if (matchingLabAssets.size > 4) {
                        OutlinedTextField(
                            value = assetSearchQuery,
                            onValueChange = { assetSearchQuery = it },
                            placeholder = {
                                Text(SimlabStrings.pick(lang, "Cari kode atau nama aset...", "Search asset code or name..."), fontSize = 12.sp)
                            },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_report_asset_search")
                        )
                    }
                    val visibleAssets = remember(matchingLabAssets, assetSearchQuery) {
                        val q = assetSearchQuery.trim()
                        if (q.isBlank()) matchingLabAssets
                        else matchingLabAssets.filter {
                            it.name.contains(q, ignoreCase = true) || it.code.contains(q, ignoreCase = true)
                        }
                    }
                    if (visibleAssets.isEmpty()) {
                        Text(
                            SimlabStrings.pick(lang, "Tidak ada aset yang cocok.", "No matching assets found."),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 140.dp)
                                .verticalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            visibleAssets.forEach { asset ->
                                ConditionFilterChip(
                                    label = "${asset.code} • ${asset.name}",
                                    isSelected = selectedAssetId == asset.id,
                                    onClick = { selectedAssetId = asset.id },
                                    modifier = Modifier.testTag("chip_report_asset_${asset.code}")
                                )
                            }
                        }
                    }
                }

                if (selectedAsset != null) {
                    Text(
                        SimlabStrings.pick(lang, "Kondisi Kerusakan yang Dilaporkan *", "Reported Damage Condition *"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AssetDamageSyncPolicy.reportableConditions.forEach { cond ->
                            ConditionFilterChip(
                                label = cond.labelFor(lang),
                                isSelected = selectedCondition == cond,
                                onClick = {
                                    selectedCondition = cond
                                    severity = AssetDamageSyncPolicy.defaultSeverityForCondition(cond)
                                },
                                modifier = Modifier.testTag("chip_report_cond_${cond.code}")
                            )
                        }
                    }

                    if (hasWorkstationRegistry) {
                        val eligibleUnits = remember(assetWorkstations, selectedCondition) {
                            assetWorkstations.filter {
                                AssetDamageSyncPolicy.isWorkstationUnitEligible(it.unitCondition, selectedCondition)
                            }
                        }
                        Text(
                            SimlabStrings.pick(
                                lang,
                                "Pilih Unit / PC Terdampak * (${selectedUnitLabels.size} dipilih, maks. $maxReportable)",
                                "Select Affected Units / PCs * (${selectedUnitLabels.size} selected, max $maxReportable)"
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (eligibleUnits.isEmpty() || maxReportable == 0) {
                            Text(
                                SimlabStrings.pick(
                                    lang,
                                    "Tidak ada unit PC yang memenuhi syarat untuk dilaporkan sebagai ${selectedCondition.labelFor(lang)}.",
                                    "No workstation units are eligible to be reported as ${selectedCondition.labelFor(lang)}."
                                ),
                                fontSize = 11.sp,
                                color = Color(0xFFEF4444)
                            )
                        } else {
                            if (assetWorkstations.size > 12) {
                                OutlinedTextField(
                                    value = unitSearchQuery,
                                    onValueChange = { unitSearchQuery = it },
                                    placeholder = { Text(SimlabStrings.pick(lang, "Filter nomor PC (mis. PC-01)...", "Filter PC label (e.g. PC-01)..."), fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("input_report_unit_search")
                                )
                            }
                            val filteredUnits = remember(assetWorkstations, unitSearchQuery) {
                                val q = unitSearchQuery.trim()
                                if (q.isBlank()) assetWorkstations
                                else assetWorkstations.filter { it.unitLabel.contains(q, ignoreCase = true) }
                            }
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 150.dp)
                                    .verticalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                filteredUnits.forEach { unit ->
                                    val labelUpper = unit.unitLabel.trim().uppercase()
                                    val eligible = AssetDamageSyncPolicy.isWorkstationUnitEligible(unit.unitCondition, selectedCondition)
                                    val selected = labelUpper in selectedUnitLabels
                                    val canSelectMore = selected || selectedUnitLabels.size < maxReportable
                                    ConditionFilterChip(
                                        label = if (eligible) unit.unitLabel else "${unit.unitLabel} (${unit.unitCondition.labelFor(lang)})",
                                        isSelected = selected,
                                        onClick = {
                                            if (eligible) {
                                                selectedUnitLabels = if (selected) {
                                                    selectedUnitLabels - labelUpper
                                                } else if (canSelectMore) {
                                                    selectedUnitLabels + labelUpper
                                                } else {
                                                    selectedUnitLabels
                                                }
                                            }
                                        },
                                        modifier = Modifier.testTag("chip_report_unit_${unit.unitLabel}")
                                    )
                                }
                            }
                        }
                    } else {
                        Text(
                            SimlabStrings.pick(
                                lang,
                                "Jumlah Unit Terdampak * (Maks: $maxReportable unit)",
                                "Affected Units * (Max: $maxReportable units)"
                            ),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (maxReportable <= 0) {
                            Text(
                                SimlabStrings.pick(
                                    lang,
                                    "Tidak ada unit yang dapat dilaporkan untuk kondisi ${selectedCondition.labelFor(lang)} (sedang dipinjam: $loanedQty unit).",
                                    "No units can be reported for ${selectedCondition.labelFor(lang)} (currently borrowed: $loanedQty units)."
                                ),
                                fontSize = 11.sp,
                                color = Color(0xFFEF4444)
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IconButton(
                                    onClick = { if (affectedQty > 1) affectedQty -= 1 },
                                    enabled = affectedQty > 1,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .testTag("btn_report_qty_minus")
                                ) {
                                    Icon(Icons.Default.Remove, contentDescription = SimlabStrings.pick(lang, "Kurangi jumlah", "Decrease quantity"))
                                }
                                OutlinedTextField(
                                    value = affectedQty.toString(),
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }
                                        val parsed = digits.toIntOrNull()
                                        affectedQty = if (parsed == null) 0 else parsed.coerceIn(0, maxReportable)
                                    },
                                    singleLine = true,
                                    modifier = Modifier.width(88.dp).testTag("input_report_qty")
                                )
                                IconButton(
                                    onClick = { if (affectedQty < maxReportable) affectedQty += 1 },
                                    enabled = affectedQty < maxReportable,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                        .testTag("btn_report_qty_plus")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Tambah jumlah", "Increase quantity"))
                                }
                            }
                        }
                    }

                    if (previewApply != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                                .padding(10.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    SimlabStrings.pick(lang, "Pratinjau Dampak Stok Aset:", "Asset Stock Impact Preview:"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                val oldGood = AssetStockPolicy.goodUnits(selectedAsset)
                                val oldMinor = AssetStockPolicy.minorDamageUnits(selectedAsset)
                                val oldHeavy = AssetStockPolicy.heavyDamageUnits(selectedAsset)
                                val oldLost = AssetStockPolicy.lostUnits(selectedAsset)
                                val oldAvail = selectedAsset.availableStock.coerceAtLeast(0)
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Baik: $oldGood → ${previewApply.goodCount}  •  R.Ringan: $oldMinor → ${previewApply.minorDamageCount}",
                                        "Good: $oldGood → ${previewApply.goodCount}  •  Minor: $oldMinor → ${previewApply.minorDamageCount}"
                                    ),
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "R.Berat: $oldHeavy → ${previewApply.heavyDamageCount}  •  Hilang: $oldLost → ${previewApply.lostCount}  •  Tersedia: $oldAvail → ${previewApply.availableStock}",
                                        "Heavy: $oldHeavy → ${previewApply.heavyDamageCount}  •  Lost: $oldLost → ${previewApply.lostCount}  •  Available: $oldAvail → ${previewApply.availableStock}"
                                    ),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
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
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Deskripsi Kerusakan / Kendala", "Damage / Issue Description")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "Jelaskan gejala, nomor unit, atau dampak kerusakan...", "Describe symptoms, unit number, or impact...")) },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("input_report_description")
                )
            }
        },
        confirmButton = {
            Button(
                enabled = canSubmit,
                onClick = {
                    val asset = selectedAsset ?: return@Button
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
                            assetId = asset.id,
                            assetName = asset.name,
                            reporterName = userProfile?.name ?: "Pengelola Lab",
                            description = description.ifBlank {
                                SimlabStrings.pick(lang, "Perlu pengecekan kondisi fisik", "Requires physical condition inspection")
                            },
                            severity = severity.code,
                            status = DamageReportStatus.PENDING.code,
                            reportedBy = userProfile?.id.orEmpty(),
                            reportedCondition = selectedCondition.code,
                            affectedQuantity = effectiveQty,
                            targetUnitLabels = if (hasWorkstationRegistry) selectedUnitLabels else emptyList(),
                            stockSyncState = DamageReport.SYNC_APPLIED
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                modifier = Modifier.testTag("btn_submit_damage_report")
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
    onConfirm: (actionNote: String, repairedSuccess: Boolean, syncCounts: List<Int>?) -> Unit
) {
    val lang = LocalAppLanguage.current
    var actionNote by remember(defaultActionNote) { mutableStateOf(defaultActionNote) }
    var repairedSuccess by remember(report.id, nextStatus) {
        mutableStateOf(report.effectiveReportedCondition != AssetCondition.LOST)
    }

    // Legacy fallback fields for old reports without reportedCondition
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

    val reportedCond = report.effectiveReportedCondition
    val isActiveAutoSynced = report.hasAutomaticStockSync && report.stockSyncState == DamageReport.SYNC_APPLIED

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = if (nextStatus == DamageReportStatus.REJECTED) Color(0xFFDC2626) else TealDark)
                Text(
                    text = if (nextStatus == DamageReportStatus.REJECTED) {
                        SimlabStrings.pick(lang, "Tolak Laporan Kerusakan?", "Reject Damage Report?")
                    } else {
                        SimlabStrings.pick(lang, "Ubah Status Laporan?", "Update Report Status?")
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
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
                    modifier = Modifier.fillMaxWidth().testTag("input_report_action_note")
                )

                if (isActiveAutoSynced && nextStatus == DamageReportStatus.REJECTED) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x1810B981))
                            .border(1.dp, Color(0x4510B981), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Menolak laporan ini akan otomatis memulihkan ${report.affectedQuantity} unit${if (report.targetUnitLabels.isNotEmpty()) " (${report.targetUnitLabels.joinToString(", ")})" else ""} ke kondisi dan stok tersedia sebelum laporan dibuat.",
                                "Rejecting this report will automatically restore ${report.affectedQuantity} unit(s)${if (report.targetUnitLabels.isNotEmpty()) " (${report.targetUnitLabels.joinToString(", ")})" else ""} back to their prior condition and available stock."
                            ),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else if (isActiveAutoSynced && nextStatus == DamageReportStatus.RESOLVED) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Checkbox(
                            checked = repairedSuccess,
                            onCheckedChange = { repairedSuccess = it },
                            modifier = Modifier.testTag("chk_report_repaired_success")
                        )
                        Text(
                            text = if (reportedCond == AssetCondition.LOST) {
                                SimlabStrings.pick(
                                    lang,
                                    "Unit ditemukan / berhasil diganti (pulihkan ${report.affectedQuantity} unit ke kondisi Baik)",
                                    "Units found / replaced (restore ${report.affectedQuantity} unit(s) to Good)"
                                )
                            } else {
                                SimlabStrings.pick(
                                    lang,
                                    "Unit berhasil diperbaiki (pulihkan ${report.affectedQuantity} unit ke kondisi Baik)",
                                    "Units repaired successfully (restore ${report.affectedQuantity} unit(s) to Good)"
                                )
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (repairedSuccess) Color(0x1610B981) else Color(0x16F59E0B)
                            )
                            .border(
                                1.dp,
                                if (repairedSuccess) Color(0x4510B981) else Color(0x45F59E0B),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(10.dp)
                    ) {
                        Text(
                            text = if (repairedSuccess) {
                                SimlabStrings.pick(
                                    lang,
                                    "Stok & unit workstation terkait akan otomatis dipulihkan ke kondisi Baik.",
                                    "Stock and linked workstation units will be automatically restored to Good."
                                )
                            } else {
                                SimlabStrings.pick(
                                    lang,
                                    "Laporan ditandai selesai tanpa perbaikan. Unit tetap tercatat ${reportedCond?.labelFor(lang) ?: "rusak/hilang"} di inventaris.",
                                    "Report marked resolved without repair. Units remain recorded as ${reportedCond?.labelFor(lang) ?: "damaged/lost"} in inventory."
                                )
                            },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                } else if (!report.hasAutomaticStockSync && linkedAsset != null) {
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
                    val sync = if (!report.hasAutomaticStockSync && linkedAsset != null && shouldSyncAsset) listOf(g, m, h, l) else null
                    onConfirm(actionNote, repairedSuccess, sync)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (nextStatus == DamageReportStatus.REJECTED) Color(0xFFDC2626) else TealDark
                ),
                modifier = Modifier.testTag("btn_confirm_report_status")
            ) {
                Text(
                    if (nextStatus == DamageReportStatus.REJECTED) {
                        SimlabStrings.pick(lang, "Ya, Tolak", "Yes, Reject")
                    } else {
                        SimlabStrings.pick(lang, "Ya, Perbarui", "Yes, Update")
                    }
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
