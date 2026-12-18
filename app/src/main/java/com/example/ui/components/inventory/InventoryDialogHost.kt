package com.example.ui.components.inventory

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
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
import com.example.util.ExcelExportHelper
import com.example.util.LabelPrintHelper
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
    assetToDelete: Asset?,
    showExportCategoryDialog: Boolean,
    showPrintLabelsDialog: Boolean = false,
    schoolName: String = "SIMLAB",
    numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    onDismissAdd: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDetail: () -> Unit,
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
            selectedLabId = selectedLabId,
            onDismiss = onDismissPrintLabels,
            onConfirmPrint = { targetAssets, scopeLabel ->
                onDismissPrintLabels()
                val res = LabelPrintHelper.printAssetLabels(
                    context = context,
                    assets = targetAssets,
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
                            entityId = "BATCH_${targetAssets.size}",
                            labId = selectedLabId,
                            details = "Mencetak label QR inventaris ($scopeLabel: ${targetAssets.size} aset, $pageCount halaman A4)"
                        )
                    }
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Menyiapkan cetak ${targetAssets.size} label QR ($pageCount halaman A4)...",
                            "Preparing print for ${targetAssets.size} QR labels ($pageCount A4 pages)..."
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

@Composable
private fun PrintInventoryLabelsDialog(
    allAssets: List<Asset>,
    filteredAssets: List<Asset>,
    selectedLabId: String,
    onDismiss: () -> Unit,
    onConfirmPrint: (targetAssets: List<Asset>, scopeLabel: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val hasDistinctFilter = filteredAssets.isNotEmpty() && filteredAssets.size < allAssets.size
    var printFilteredOnly by remember(hasDistinctFilter) { mutableStateOf(false) }

    val selectedAssets = if (printFilteredOnly && hasDistinctFilter) filteredAssets else allAssets
    val pageCount = remember(selectedAssets.size) { LabelPrintHelper.totalLabelPages(selectedAssets.size) }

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
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = localizedText(
                        "Setiap halaman A4 memuat 10 label stiker QR siap potong (grid 2×5) lengkap dengan kode aset, nama, Ruang Lab, dan merk/model.",
                        "Each A4 sheet prints 10 cut-ready QR sticker labels (2×5 grid) with asset code, name, Lab Room, and brand/model."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (!printFilteredOnly) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        )
                        .border(
                            width = if (!printFilteredOnly) 1.5.dp else 1.dp,
                            color = if (!printFilteredOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { printFilteredOnly = false }
                        .padding(12.dp)
                        .testTag("opt_print_all_assets"),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = localizedText(
                            "Semua Data Inventaris (${allAssets.size} Aset)",
                            "All Inventory Data (${allAssets.size} Assets)"
                        ),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Seluruh aset pada lab ${if (selectedLabId == "ALL") "dalam cakupan" else selectedLabId} • ${LabelPrintHelper.totalLabelPages(allAssets.size)} halaman A4",
                            "All assets in ${if (selectedLabId == "ALL") "scoped labs" else "Lab $selectedLabId"} • ${LabelPrintHelper.totalLabelPages(allAssets.size)} A4 pages"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (hasDistinctFilter) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (printFilteredOnly) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            )
                            .border(
                                width = if (printFilteredOnly) 1.5.dp else 1.dp,
                                color = if (printFilteredOnly) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable { printFilteredOnly = true }
                            .padding(12.dp)
                            .testTag("opt_print_filtered_assets"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = localizedText(
                                "Hanya Data Sesuai Filter (${filteredAssets.size} Aset)",
                                "Active Filtered Data Only (${filteredAssets.size} Assets)"
                            ),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Sesuai pencarian / chip kondisi aktif • ${LabelPrintHelper.totalLabelPages(filteredAssets.size)} halaman A4",
                                "Matches active search / condition chip • ${LabelPrintHelper.totalLabelPages(filteredAssets.size)} A4 pages"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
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
                            "Siap dicetak: ${selectedAssets.size} label QR ($pageCount lembar A4 / PDF)",
                            "Ready to print: ${selectedAssets.size} QR labels ($pageCount A4 sheets / PDF)"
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
                    val scopeLabel = if (printFilteredOnly && hasDistinctFilter) {
                        SimlabStrings.pick(lang, "Filter Tampil", "Filtered")
                    } else {
                        SimlabStrings.pick(lang, "Semua Data Inventaris", "All Inventory Data")
                    }
                    onConfirmPrint(selectedAssets, scopeLabel)
                },
                enabled = selectedAssets.isNotEmpty(),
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
