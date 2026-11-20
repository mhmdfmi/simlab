package com.example.ui.components

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.data.model.Asset
import com.example.data.model.AssetCategory
import com.example.data.model.AssetCondition
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.InventoryRepository
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.CoroutineScope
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
    categoryOptions: List<AssetCategory>,
    inventoryRepository: InventoryRepository,
    auditRepository: AuditRepository,
    showAddDialog: Boolean,
    assetToEdit: Asset?,
    assetToViewDetail: Asset?,
    assetToDelete: Asset?,
    showExportCategoryDialog: Boolean,
    onDismissAdd: () -> Unit,
    onDismissEdit: () -> Unit,
    onDismissDetail: () -> Unit,
    onSwitchDetailToEdit: (Asset) -> Unit,
    onDismissDelete: () -> Unit,
    onDismissExport: () -> Unit
) {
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
                        Toast.makeText(context, "Aset ${newAsset.name} (${newAsset.code}) berhasil ditambahkan", Toast.LENGTH_SHORT).show()
                        onDismissAdd()
                    } else {
                        Toast.makeText(context, "Gagal menambah aset: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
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
                        Toast.makeText(context, "Perubahan aset ${updatedAsset.code} berhasil disimpan", Toast.LENGTH_SHORT).show()
                        onDismissEdit()
                    } else {
                        Toast.makeText(context, "Gagal memperbarui: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    assetToViewDetail?.let { asset ->
        val matchedLab = labs.firstOrNull { it.code.equals(asset.labId, ignoreCase = true) }
        val canEditDetail = if (matchedLab != null) userProfile?.hasLabScope(matchedLab) == true else userProfile?.hasLabScope(asset.labId) == true
        AssetDetailDialog(
            asset = asset,
            activeLoans = activeLoans,
            canEdit = canEditDetail,
            onDismiss = onDismissDetail,
            onEdit = { onSwitchDetailToEdit(asset) }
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
                        Toast.makeText(context, "Aset ${asset.code} dihapus & kode lab ${asset.labId} dirapikan", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Gagal menghapus: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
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
        val exportOptions = remember(filteredAssets, categoryNames) {
            val allOpt = ExcelExportCategoryOption("ALL", "Semua Aset Tampil", "Seluruh data inventaris sesuai filter lab/pencarian aktif", filteredAssets.size)
            val catOpts = categoryNames.map { catName ->
                ExcelExportCategoryOption(
                    key = "CAT_$catName",
                    label = "Kategori: $catName",
                    subtitle = "Ekspor khusus kategori $catName",
                    count = filteredAssets.count { it.categoryName.equals(catName, ignoreCase = true) }
                )
            }
            val condOpts = AssetCondition.entries.map { cond ->
                ExcelExportCategoryOption(
                    key = "COND_${cond.code}",
                    label = "Kondisi: ${cond.displayName}",
                    subtitle = "Ekspor aset dengan kondisi ${cond.displayName}",
                    count = filteredAssets.count { it.condition == cond.code }
                )
            }
            listOf(allOpt) + catOpts + condOpts
        }
        ExcelCategoryExportDialog(
            title = "Ekspor Excel Inventaris",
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
                        filteredAssets.filter { it.condition == condCode }
                    }
                    else -> filteredAssets
                }
                onDismissExport()
                ExcelExportHelper.exportInventory(
                    context = context,
                    assets = exportRows,
                    labFilter = selectedLabId,
                    actorName = userProfile?.name ?: "Pengelola Lab",
                    categoryLabel = if (chosen.key == "ALL") null else chosen.label,
                    activeLoans = activeLoans
                )
                Toast.makeText(context, "Membuka ekspor Excel (${chosen.label})...", Toast.LENGTH_SHORT).show()
            }
        )
    }
}
