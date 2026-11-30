package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Asset
import com.example.data.model.AssetCategory
import com.example.data.model.AssetCondition
import com.example.data.model.DamageReport
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.MaintenanceTask
import com.example.data.model.StockOpnameSession
import com.example.data.model.UserProfile
import com.example.data.model.WorkstationUnit
import com.example.data.repository.AuditRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.WorkstationRepository
import com.example.domain.AssetStockPolicy
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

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
    schoolName: String = "SIMLAB",
    onDismissAdd: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDetail: () -> Unit,
    onSwitchDetailToEdit: (Asset) -> Unit,
    onDismissDelete: () -> Unit,
    onDismissExport: () -> Unit
) {
    val lang = LocalAppLanguage.current
    var workstationRegistryAsset by remember { mutableStateOf<Asset?>(null) }
    var timelineAsset by remember { mutableStateOf<Asset?>(null) }

    val timelineAuditFlow = remember(timelineAsset?.id, timelineAsset?.labId, auditRepository) {
        val target = timelineAsset
        if (target == null) emptyFlow() else auditRepository.observeAuditLogs(labIdFilter = target.labId)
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
            onDismiss = onDismissAdd,
            onSave = { newAsset ->
                coroutineScope.launch {
                    val result = inventoryRepository.addAsset(newAsset, userProfile?.name ?: "Pengelola")
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "CREATE_ASSET",
                            entityType = "ASSET",
                            entityId = result.getOrDefault(""),
                            labId = newAsset.labId,
                            details = "Menambahkan aset inventaris ${newAsset.name} (${newAsset.code}) kategori ${newAsset.categoryName} sebanyak ${newAsset.totalStock} unit di Lab ${newAsset.labId}"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Aset ${newAsset.name} (${newAsset.code}) berhasil ditambahkan",
                                "Asset ${newAsset.name} (${newAsset.code}) added successfully"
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
        EditAssetDialog(
            asset = asset,
            labs = editableLabs,
            categories = categoryOptions,
            inventoryRepository = inventoryRepository,
            activeLoans = activeLoans,
            onDismiss = onDismissEdit,
            onSave = { updatedAsset ->
                coroutineScope.launch {
                    val result = inventoryRepository.updateAsset(updatedAsset)
                    if (result.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "UPDATE_ASSET",
                            entityType = "ASSET",
                            entityId = updatedAsset.id,
                            labId = updatedAsset.labId,
                            details = "Memperbarui aset ${updatedAsset.name} (${updatedAsset.code}) • Kategori: ${updatedAsset.categoryName}, Kondisi: ${updatedAsset.condition}, Status: ${updatedAsset.status}, Stok: ${updatedAsset.availableStock}/${updatedAsset.totalStock}"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Perubahan aset ${updatedAsset.code} berhasil disimpan",
                                "Changes to asset ${updatedAsset.code} saved"
                            ),
                            Toast.LENGTH_SHORT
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
            val canDeleteWs = if (matchedLab != null) MultiMajorScopePolicy.canUserApproveInLab(userProfile, matchedLab) else userProfile?.canAdminLab(targetAsset.labId) == true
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
}
