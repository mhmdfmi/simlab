package com.example.ui.components.inventory

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.shared.AccessPolicy
import com.example.domain.inventory.AssetStockPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.AssetUnitQrTarget
import com.example.util.ExcelExportHelper
import com.example.util.LabelPrintHelper
import com.example.util.QrLabelIdentityBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ExcelCategoryExportDialog
import com.example.ui.components.shared.ExcelExportCategoryOption

@Composable
fun InventoryDialogHost(
    context: Context,
    coroutineScope: CoroutineScope,
    userProfile: UserProfile?,
    labs: List<Lab>,
    scopedLabs: List<Lab>,
    selectedLabId: String,
    assets: List<Asset>,
    filteredAssets: List<Asset>,
    activeLoans: List<EquipmentLoan>,
    allLoans: List<EquipmentLoan> = activeLoans,
    categoryOptions: List<AssetCategory>,
    inventoryRepository: InventoryRepository,
    auditRepository: AuditRepository,
    workstations: List<WorkstationUnit> = emptyList(),
    workstationRepository: WorkstationRepository? = null,
    reports: List<DamageReport> = emptyList(),
    maintenanceTasks: List<MaintenanceTask> = emptyList(),
    opnameSessions: List<StockOpnameSession> = emptyList(),
    showAddDialog: Boolean,
    assetToEdit: Asset?,
    assetToViewDetail: Asset?,
    assetToViewLabel: Asset? = null,
    assetToDelete: Asset?,
    showExportCategoryDialog: Boolean,
    showPrintLabelsDialog: Boolean = false,
    schoolName: String = "SIMLAB",
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    onDismissAdd: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDetail: () -> Unit,
    onDismissLabel: () -> Unit = {},
    onOpenLabelFromDetail: (Asset) -> Unit = {},
    onSwitchDetailToEdit: (Asset) -> Unit,
    onDismissDelete: () -> Unit,
    onDismissExport: () -> Unit,
    onDismissPrintLabels: () -> Unit = {}
) {
    val lang = LocalAppLanguage.current
    var workstationRegistryAsset by remember { mutableStateOf<Asset?>(null) }
    var timelineAsset by remember { mutableStateOf<Asset?>(null) }

    val timelineAllowedLabs = remember(userProfile) {
        if (userProfile?.isPermanentCreatorWeb == true) null else userProfile?.assignedLabIds ?: emptyList()
    }
    val timelineAuditFlow = remember(timelineAsset?.id, timelineAsset?.labId, timelineAllowedLabs, auditRepository) {
        val target = timelineAsset
        if (target == null) emptyFlow() else auditRepository.observeAuditLogs(
            labIdFilter = target.labId,
            allowedLabIds = timelineAllowedLabs
        )
    }
    val timelineAuditLogs by timelineAuditFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    if (showAddDialog) {
        val defaultScopedLabId = if (selectedLabId != "ALL" && scopedLabs.any { it.code == selectedLabId }) {
            selectedLabId
        } else {
            scopedLabs.firstOrNull()?.code.orEmpty()
        }
        AddAssetDialog(
            labs = scopedLabs,
            defaultLabId = defaultScopedLabId,
            existingAssets = assets,
            categories = categoryOptions,
            inventoryRepository = inventoryRepository,
            assetCodePrefix = numberingQrPolicy.assetCodePrefix,
            onDismiss = onDismissAdd,
            onSaveWithUnitSync = { newAsset, shouldGenerateUnits, unitPrefix ->
                coroutineScope.launch {
                    val result = inventoryRepository.addAsset(newAsset, userProfile?.name ?: "Pengelola")
                    if (result.isSuccess) {
                        val newAssetId = result.getOrDefault("")
                        var unitNote = ""
                        if (shouldGenerateUnits && newAsset.totalStock > 0 && newAssetId.isNotBlank() && workstationRepository != null) {
                            val specs = listOf(newAsset.brand, newAsset.model).filter { it.isNotBlank() }.joinToString(" ")
                            val syncRes = workstationRepository.syncUnitsForAssetStockChange(
                                asset = newAsset.copy(id = newAssetId),
                                prefix = unitPrefix,
                                createdBy = userProfile?.id.orEmpty(),
                                specsSummary = specs
                            )
                            val createdUnits = syncRes.getOrNull()?.createdCount ?: 0
                            if (createdUnits > 0) {
                                unitNote = SimlabStrings.pick(
                                    lang,
                                    " & $createdUnits unit dibuat",
                                    " & $createdUnits units generated"
                                )
                            }
                        }
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "CREATE_ASSET",
                            entityType = "ASSET",
                            entityId = newAssetId,
                            labId = newAsset.labId,
                            details = "Menambahkan aset inventaris ${newAsset.name} (${newAsset.code}) kategori ${newAsset.categoryName} sebanyak ${newAsset.totalStock} unit di Lab ${newAsset.labId}$unitNote"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Aset ${newAsset.name} (${newAsset.code}) disimpan$unitNote",
                                "Asset ${newAsset.name} (${newAsset.code}) saved$unitNote"
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                        onDismissAdd()
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(result.exceptionOrNull()?.message, lang, "Gagal menambah aset", "Failed to add asset"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    assetToEdit?.let { asset ->
        val editableLabs = (scopedLabs + labs.filter { it.code == asset.labId }).distinctBy { it.code }
        val existingUnits = remember(workstations, asset.id) {
            workstations.filter { it.assetId == asset.id }
        }
        val dominantPrefix = remember(existingUnits) {
            WorkstationRepository.detectDominantPrefix(existingUnits.map { it.unitLabel }).orEmpty()
        }
        EditAssetDialog(
            asset = asset,
            labs = editableLabs,
            categories = categoryOptions,
            inventoryRepository = inventoryRepository,
            activeLoans = activeLoans,
            assetCodePrefix = numberingQrPolicy.assetCodePrefix,
            existingWorkstationCount = existingUnits.size,
            existingUnitPrefix = dominantPrefix,
            onDismiss = onDismissEdit,
            onSaveWithUnitSync = { updatedAsset, shouldSyncUnits, unitPrefix ->
                coroutineScope.launch {
                    val result = inventoryRepository.updateAsset(updatedAsset)
                    if (result.isSuccess) {
                        var unitSummary = ""
                        var warningNote: String? = null
                        if (shouldSyncUnits && workstationRepository != null) {
                            val specs = listOf(updatedAsset.brand, updatedAsset.model).filter { it.isNotBlank() }.joinToString(" ")
                            val syncRes = workstationRepository.syncUnitsForAssetStockChange(
                                asset = updatedAsset,
                                prefix = unitPrefix,
                                createdBy = userProfile?.id.orEmpty(),
                                specsSummary = specs
                            )
                            syncRes.onSuccess { outcome ->
                                if (outcome.createdCount > 0) {
                                    unitSummary = SimlabStrings.pick(
                                        lang,
                                        " (+${outcome.createdCount} unit)",
                                        " (+${outcome.createdCount} units)"
                                    )
                                } else if (outcome.removedCount > 0) {
                                    unitSummary = SimlabStrings.pick(
                                        lang,
                                        " (-${outcome.removedCount} unit)",
                                        " (-${outcome.removedCount} units)"
                                    )
                                }
                                warningNote = outcome.warningMessage
                            }
                        }
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "UPDATE_ASSET",
                            entityType = "ASSET",
                            entityId = updatedAsset.id,
                            labId = updatedAsset.labId,
                            details = "Memperbarui aset ${updatedAsset.name} (${updatedAsset.code}) • Kategori: ${updatedAsset.categoryName}, Kondisi: ${updatedAsset.condition}, Status: ${updatedAsset.status}, Stok: ${updatedAsset.availableStock}/${updatedAsset.totalStock}$unitSummary"
                        )
                        val toastMsg = warningNote ?: SimlabStrings.pick(
                            lang,
                            "Perubahan aset ${updatedAsset.code} disimpan$unitSummary",
                            "Changes to asset ${updatedAsset.code} saved$unitSummary"
                        )
                        Toast.makeText(
                            context,
                            toastMsg,
                            if (warningNote != null) Toast.LENGTH_LONG else Toast.LENGTH_SHORT
                        ).show()
                        onDismissEdit()
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(result.exceptionOrNull()?.message, lang, "Gagal memperbarui aset", "Failed to update asset"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    assetToViewDetail?.let { asset ->
        val matchedLab = labs.firstOrNull { it.code.equals(asset.labId, ignoreCase = true) }
        val canEditDetail = if (matchedLab != null) userProfile?.hasLabScope(matchedLab) == true else userProfile?.hasLabScope(asset.labId) == true
        val assetWorkstationCount = remember(workstations, asset.id) {
            workstations.count { it.assetId == asset.id }
        }
        AssetDetailDialog(
            asset = asset,
            activeLoans = activeLoans,
            canEdit = canEditDetail,
            schoolName = schoolName,
            workstationCount = assetWorkstationCount,
            workstations = workstations,
            numberingQrPolicy = numberingQrPolicy,
            reportSignatory = reportSignatory,
            onOpenLabelPreview = {
                onDismissDetail()
                onOpenLabelFromDetail(asset)
            },
            onOpenWorkstations = if (workstationRepository != null) {
                {
                    onDismissDetail()
                    workstationRegistryAsset = asset
                }
            } else null,
            onOpenTimeline = {
                onDismissDetail()
                timelineAsset = asset
            },
            onDismiss = onDismissDetail,
            onEdit = { onSwitchDetailToEdit(asset) }
        )
    }

    assetToViewLabel?.let { asset ->
        AssetUnitLabelPreviewDialog(
            asset = asset,
            workstations = workstations,
            schoolName = schoolName,
            numberingQrPolicy = numberingQrPolicy,
            reportSignatory = reportSignatory,
            onDismiss = onDismissLabel,
            onPrinted = { count, pages ->
                onDismissLabel()
                coroutineScope.launch {
                    auditRepository.logActivity(
                        actorId = userProfile?.id.orEmpty(),
                        actorName = userProfile?.name ?: "Pengelola Lab",
                        actorRole = userProfile?.role ?: "staf_lab",
                        action = "PRINT_ASSET_LABELS",
                        entityType = "ASSET",
                        entityId = asset.id.ifBlank { asset.code },
                        labId = asset.labId,
                        details = "Mencetak label QR unit aset ${asset.code} ($count unit, $pages halaman A4)"
                    )
                }
                Toast.makeText(
                    context,
                    SimlabStrings.pick(
                        lang,
                        "Menyiapkan cetak $count label QR ${asset.code} ($pages halaman A4)...",
                        "Preparing print for $count QR labels of ${asset.code} ($pages A4 pages)..."
                    ),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    workstationRegistryAsset?.let { targetAsset ->
        val repo = workstationRepository
        if (repo != null) {
            val matchedLab = labs.firstOrNull { it.code.equals(targetAsset.labId, ignoreCase = true) }
            val canEditWs = if (matchedLab != null) userProfile?.hasLabScope(matchedLab) == true else userProfile?.hasLabScope(targetAsset.labId) == true
            val canDeleteWs = AccessPolicy.canOperateLab(userProfile, targetAsset.labId, labs)
            WorkstationRegistrySheet(
                asset = targetAsset,
                workstations = workstations,
                userProfile = userProfile,
                canEdit = canEditWs,
                canDelete = canDeleteWs,
                workstationRepository = repo,
                auditRepository = auditRepository,
                onDismiss = { workstationRegistryAsset = null }
            )
        }
    }

    timelineAsset?.let { targetAsset ->
        AssetTimelineSheet(
            asset = targetAsset,
            loans = allLoans,
            reports = reports,
            maintenanceTasks = maintenanceTasks,
            workstations = workstations,
            auditLogs = timelineAuditLogs,
            opnameSessions = opnameSessions,
            onDismiss = { timelineAsset = null }
        )
    }

    assetToDelete?.let { asset ->
        DeleteAssetConfirmDialog(
            asset = asset,
            onDismiss = onDismissDelete,
            onConfirmDelete = {
                coroutineScope.launch {
                    val result = inventoryRepository.deleteAsset(asset.id)
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "DELETE_ASSET",
                            entityType = "ASSET",
                            entityId = asset.id,
                            labId = asset.labId,
                            details = "Menghapus aset ${asset.name} (${asset.code}) dari inventaris Lab ${asset.labId}"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Aset ${asset.code} dihapus & kode ${asset.labId} dirapikan",
                                "Asset ${asset.code} deleted & ${asset.labId} codes re-indexed"
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(result.exceptionOrNull()?.message, lang, "Gagal menghapus aset", "Failed to delete asset"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    onDismissDelete()
                }
            }
        )
    }

    if (showExportCategoryDialog) {
        val categoryNames = remember(categoryOptions, filteredAssets) {
            (categoryOptions.map { it.name } + filteredAssets.map { it.categoryName })
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
        }
        val exportOptions = remember(filteredAssets, categoryNames, lang) {
            val allOpt = ExcelExportCategoryOption(
                key = "ALL",
                label = SimlabStrings.pick(lang, "Semua Aset Tampil", "All Visible Assets"),
                subtitle = SimlabStrings.pick(lang, "Seluruh data inventaris sesuai filter ruang lab/pencarian aktif", "All asset records matching active lab room/search filter"),
                count = filteredAssets.size
            )
            val catOpts = categoryNames.map { catName ->
                ExcelExportCategoryOption(
                    key = "CAT_$catName",
                    label = SimlabStrings.pick(lang, "Kategori: $catName", "Category: $catName"),
                    subtitle = SimlabStrings.pick(lang, "Ekspor khusus kategori $catName", "Export category $catName only"),
                    count = filteredAssets.count { it.categoryName.equals(catName, ignoreCase = true) }
                )
            }
            val condOpts = AssetCondition.entries.map { cond ->
                val count = filteredAssets.count { asset ->
                    when (cond) {
                        AssetCondition.GOOD -> AssetStockPolicy.hasGoodUnits(asset)
                        AssetCondition.MINOR_DAMAGE -> AssetStockPolicy.needsRepairOrMinorDamage(asset)
                        AssetCondition.HEAVY_DAMAGE -> AssetStockPolicy.hasHeavyDamage(asset)
                        AssetCondition.LOST -> AssetStockPolicy.hasLostUnits(asset)
                    }
                }
                ExcelExportCategoryOption(
                    key = "COND_${cond.code}",
                    label = SimlabStrings.pick(lang, "Kondisi: ${cond.labelFor(lang)}", "Condition: ${cond.labelFor(lang)}"),
                    subtitle = SimlabStrings.pick(lang, "Ekspor aset yang memiliki unit ${cond.labelFor(lang)}", "Export assets with ${cond.labelFor(lang)} units"),
                    count = count
                )
            }
            listOf(allOpt) + catOpts + condOpts
        }
        ExcelCategoryExportDialog(
            title = SimlabStrings.pick(lang, "Ekspor Excel Inventaris", "Export Asset Inventory to Excel"),
            options = exportOptions,
            onDismiss = onDismissExport,
            onExport = { chosen ->
                val exportRows = when {
                    chosen.key.startsWith("CAT_") -> {
                        val catName = chosen.key.removePrefix("CAT_")
                        filteredAssets.filter { it.categoryName.equals(catName, ignoreCase = true) }
                    }
                    chosen.key.startsWith("COND_") -> {
                        val condCode = chosen.key.removePrefix("COND_")
                        val cond = AssetCondition.fromCode(condCode)
                        filteredAssets.filter { asset ->
                            when (cond) {
                                AssetCondition.GOOD -> AssetStockPolicy.hasGoodUnits(asset)
                                AssetCondition.MINOR_DAMAGE -> AssetStockPolicy.needsRepairOrMinorDamage(asset)
                                AssetCondition.HEAVY_DAMAGE -> AssetStockPolicy.hasHeavyDamage(asset)
                                AssetCondition.LOST -> AssetStockPolicy.hasLostUnits(asset)
                            }
                        }
                    }
                    else -> filteredAssets
                }
                onDismissExport()
                ExcelExportHelper.exportInventory(
                    context = context,
                    assets = exportRows,
                    labFilter = selectedLabId,
                    actorName = userProfile?.name ?: "Lab Manager",
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label,
                    activeLoans = activeLoans,
                    language = lang
                )
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Membuka ekspor Excel (${chosen.label})...", "Opening Excel export (${chosen.label})..."),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }

    if (showPrintLabelsDialog) {
        PrintInventoryLabelsDialog(
            allAssets = assets,
            filteredAssets = filteredAssets,
            workstations = workstations,
            selectedLabId = selectedLabId,
            numberingQrPolicy = numberingQrPolicy,
            onDismiss = onDismissPrintLabels,
            onConfirmPrintUnits = { targetUnits, scopeLabel ->
                onDismissPrintLabels()
                val res = LabelPrintHelper.printAssetUnitLabels(
                    context = context,
                    targets = targetUnits,
                    schoolName = schoolName,
                    language = lang,
                    preset = numberingQrPolicy.resolvedQrPreset,
                    showConditionBadge = numberingQrPolicy.showConditionBadgeOnQr,
                    showSchoolLogo = numberingQrPolicy.showSchoolLogoOnQr,
                    signatory = reportSignatory
                )
                if (res.isSuccess) {
                    val pageCount = res.getOrDefault(1)
                    coroutineScope.launch {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "PRINT_ASSET_LABELS",
                            entityType = "ASSET",
                            entityId = "BATCH_UNIT_${targetUnits.size}",
                            labId = selectedLabId,
                            details = "Mencetak label QR inventaris ($scopeLabel: ${targetUnits.size} label unit, $pageCount halaman A4)"
                        )
                    }
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Menyiapkan cetak ${targetUnits.size} label unit QR ($pageCount halaman A4)...",
                            "Preparing print for ${targetUnits.size} unit QR labels ($pageCount A4 pages)..."
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        SimlabStrings.localizeMessage(
                            res.exceptionOrNull()?.message,
                            lang,
                            "Gagal membuka dialog cetak label QR",
                            "Failed to open QR label print dialog"
                        ),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }
}

private enum class PrintLabelScope {
    ALL,
    FILTERED,
    CUSTOM_UNITS
}

@Composable
private fun PrintInventoryLabelsDialog(
    allAssets: List<Asset>,
    filteredAssets: List<Asset>,
    workstations: List<WorkstationUnit>,
    selectedLabId: String,
    numberingQrPolicy: SystemNumberingQrPolicy,
    onDismiss: () -> Unit,
    onConfirmPrintUnits: (targetUnits: List<AssetUnitQrTarget>, scopeLabel: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val preset = numberingQrPolicy.resolvedQrPreset
    val hasDistinctFilter = filteredAssets.isNotEmpty() && filteredAssets.size < allAssets.size

    val allUnitTargets = remember(allAssets, workstations) {
        QrLabelIdentityBuilder.expandAssetsToUnits(allAssets, workstations)
    }
    val filteredUnitTargets = remember(filteredAssets, workstations, hasDistinctFilter) {
        if (hasDistinctFilter) QrLabelIdentityBuilder.expandAssetsToUnits(filteredAssets, workstations) else allUnitTargets
    }

    var scope by remember(hasDistinctFilter) { mutableStateOf(PrintLabelScope.ALL) }
    var unitSearchQuery by remember { mutableStateOf("") }
    var selectedUnitKeys by remember(allUnitTargets.size) {
        mutableStateOf(allUnitTargets.map { it.selectionKey }.toSet())
    }

    val visibleCustomTargets = remember(allUnitTargets, unitSearchQuery) {
        val q = unitSearchQuery.trim()
        if (q.isBlank()) allUnitTargets
        else allUnitTargets.filter { target ->
            target.asset.name.contains(q, ignoreCase = true) ||
                target.asset.code.contains(q, ignoreCase = true) ||
                target.uniqueUnitId.contains(q, ignoreCase = true) ||
                target.unitLabel.contains(q, ignoreCase = true)
        }
    }

    val selectedTargets = remember(scope, hasDistinctFilter, allUnitTargets, filteredUnitTargets, selectedUnitKeys) {
        when (scope) {
            PrintLabelScope.ALL -> allUnitTargets
            PrintLabelScope.FILTERED -> if (hasDistinctFilter) filteredUnitTargets else allUnitTargets
            PrintLabelScope.CUSTOM_UNITS -> allUnitTargets.filter { it.selectionKey in selectedUnitKeys }
        }
    }
    val pageCount = remember(selectedTargets.size, preset) {
        LabelPrintHelper.totalLabelPages(selectedTargets.size, preset.labelsPerPage)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Print, contentDescription = null, tint = TealDark)
                Text(
                    localizedText("Cetak Label QR Inventaris", "Print Inventory QR Labels"),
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
                    text = localizedText(
                        "Preset aktif: ${preset.localizedLabel(lang)}. Setiap unit otomatis dibuatkan label QR unik (Unit X/N) sehingga bisa dicetak sekaligus.",
                        "Active preset: ${preset.localizedLabel(lang)}. Each unit automatically gets a unique QR label (Unit X/N) ready for batch printing."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val allPages = LabelPrintHelper.totalLabelPages(allUnitTargets.size, preset.labelsPerPage)
                PrintScopeOptionCard(
                    selected = scope == PrintLabelScope.ALL,
                    title = localizedText(
                        "Semua Unit Inventaris (${allAssets.size} Aset • ${allUnitTargets.size} Unit)",
                        "All Inventory Units (${allAssets.size} Assets • ${allUnitTargets.size} Units)"
                    ),
                    subtitle = localizedText(
                        "Seluruh aset di ${if (selectedLabId == "ALL") "cakupan lab" else "Lab $selectedLabId"} • $allPages halaman A4",
                        "All assets in ${if (selectedLabId == "ALL") "scoped labs" else "Lab $selectedLabId"} • $allPages A4 pages"
                    ),
                    testTag = "opt_print_all_assets",
                    onClick = { scope = PrintLabelScope.ALL }
                )

                if (hasDistinctFilter) {
                    val filteredPages = LabelPrintHelper.totalLabelPages(filteredUnitTargets.size, preset.labelsPerPage)
                    PrintScopeOptionCard(
                        selected = scope == PrintLabelScope.FILTERED,
                        title = localizedText(
                            "Hanya Data Sesuai Filter (${filteredAssets.size} Aset • ${filteredUnitTargets.size} Unit)",
                            "Filtered Data Only (${filteredAssets.size} Assets • ${filteredUnitTargets.size} Units)"
                        ),
                        subtitle = localizedText(
                            "Sesuai pencarian / filter aktif • $filteredPages halaman A4",
                            "Matches active search / filter • $filteredPages A4 pages"
                        ),
                        testTag = "opt_print_filtered_assets",
                        onClick = { scope = PrintLabelScope.FILTERED }
                    )
                }

                PrintScopeOptionCard(
                    selected = scope == PrintLabelScope.CUSTOM_UNITS,
                    title = localizedText(
                        "Pilih Unit / Aset Tertentu (${selectedUnitKeys.size} dipilih)",
                        "Select Specific Units / Assets (${selectedUnitKeys.size} selected)"
                    ),
                    subtitle = localizedText(
                        "Centang hanya label unit yang ingin dicetak ulang atau ditempel.",
                        "Check only the specific unit labels to print or reprint."
                    ),
                    testTag = "opt_print_custom_units",
                    onClick = { scope = PrintLabelScope.CUSTOM_UNITS }
                )

                if (scope == PrintLabelScope.CUSTOM_UNITS) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = unitSearchQuery,
                            onValueChange = { unitSearchQuery = it },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            placeholder = { Text(localizedText("Cari kode, nama, atau unit...", "Search code, name, or unit..."), fontSize = 12.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_filter_print_units")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TextButton(
                                onClick = {
                                    selectedUnitKeys = selectedUnitKeys + visibleCustomTargets.map { it.selectionKey }
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(localizedText("Pilih Semua", "Select All"), fontSize = 11.5.sp)
                            }
                            TextButton(
                                onClick = {
                                    selectedUnitKeys = if (unitSearchQuery.isBlank()) emptySet()
                                    else selectedUnitKeys - visibleCustomTargets.map { it.selectionKey }.toSet()
                                },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(localizedText("Kosongkan", "Clear"), fontSize = 11.5.sp)
                            }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 200.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = visibleCustomTargets,
                                key = { it.selectionKey }
                            ) { target ->
                                val isChecked = target.selectionKey in selectedUnitKeys
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                        )
                                        .clickable {
                                            selectedUnitKeys = if (isChecked) selectedUnitKeys - target.selectionKey
                                            else selectedUnitKeys + target.selectionKey
                                        }
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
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
                                            text = "${target.asset.name} • ${target.unitBadgeText}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = buildString {
                                                append(target.uniqueUnitId)
                                                if (target.unitLabel.isNotBlank()) append(" (${target.unitLabel})")
                                            },
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, tint = TealDark, modifier = Modifier.size(18.dp))
                    Text(
                        text = localizedText(
                            "Siap dicetak: ${selectedTargets.size} label unit QR ($pageCount lembar A4 / PDF)",
                            "Ready to print: ${selectedTargets.size} unit QR labels ($pageCount A4 sheets / PDF)"
                        ),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val scopeLabel = when (scope) {
                        PrintLabelScope.ALL -> SimlabStrings.pick(lang, "Semua Unit Inventaris", "All Inventory Units")
                        PrintLabelScope.FILTERED -> SimlabStrings.pick(lang, "Filter Tampil", "Filtered")
                        PrintLabelScope.CUSTOM_UNITS -> SimlabStrings.pick(lang, "Unit Terpilih", "Selected Units")
                    }
                    onConfirmPrintUnits(selectedTargets, scopeLabel)
                },
                enabled = selectedTargets.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_confirm_print_inventory_labels")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(localizedText("Cetak / Simpan PDF", "Print / Save PDF"), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}

@Composable
private fun PrintScopeOptionCard(
    selected: Boolean,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
            )
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag(testTag),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = title,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
