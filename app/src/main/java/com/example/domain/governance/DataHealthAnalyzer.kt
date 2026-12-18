package com.example.domain.governance

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.procurement.ProcurementWorkflow
import com.example.domain.shared.HierarchyReferenceResolver

enum class DataHealthIssueType {
    STOCK_BREAKDOWN_MISMATCH,
    STALE_DISPOSED_OR_AVAILABLE_STATUS,
    BROKEN_LAB_OR_MAJOR_REF,
    OVERDUE_MAINTENANCE_TASK,
    WORKSTATION_COUNT_MISMATCH,
    PROCUREMENT_STATE_OR_REF_ISSUE,
    CONSUMABLE_STOCK_OR_CATEGORY_ISSUE,
    ORPHANED_ENTITY_REF
}

enum class DataHealthSeverity {
    CRITICAL,
    WARNING,
    INFO
}

sealed interface DataHealthFixAction {
    data class NormalizeAsset(
        val assetId: String,
        val targetGood: Int,
        val targetMinor: Int,
        val targetHeavy: Int,
        val targetLost: Int,
        val targetTotal: Int,
        val targetAvailable: Int,
        val targetCondition: String,
        val targetStatus: String,
        val targetMajorId: String,
        val targetMajorCode: String
    ) : DataHealthFixAction

    data class MarkMaintenanceOverdue(
        val taskId: String
    ) : DataHealthFixAction

    data class SyncWorkstationsToAsset(
        val assetId: String,
        val targetGood: Int,
        val targetMinor: Int,
        val targetHeavy: Int,
        val targetLost: Int,
        val targetTotal: Int,
        val targetAvailable: Int,
        val targetCondition: String,
        val targetStatus: String
    ) : DataHealthFixAction

    data class NormalizeConsumable(
        val itemId: String,
        val targetCurrentStock: Int? = null,
        val targetMajorId: String = "",
        val targetMajorCode: String = "",
        val targetCategoryId: String = ""
    ) : DataHealthFixAction

    data class UpdateMajorMetadata(
        val collectionName: String,
        val docId: String,
        val targetMajorId: String,
        val targetMajorCode: String
    ) : DataHealthFixAction
}

data class DataHealthIssue(
    val id: String,
    val type: DataHealthIssueType,
    val severity: DataHealthSeverity,
    val entityType: String,
    val entityId: String,
    val labId: String,
    val titleId: String,
    val titleEn: String,
    val descriptionId: String,
    val descriptionEn: String,
    val fixPreviewId: String,
    val fixPreviewEn: String,
    val fixAction: DataHealthFixAction? = null
) {
    fun title(lang: AppLanguage): String = SimlabStrings.pick(lang, titleId, titleEn)
    fun description(lang: AppLanguage): String = SimlabStrings.pick(lang, descriptionId, descriptionEn)
    fun fixPreview(lang: AppLanguage): String = SimlabStrings.pick(lang, fixPreviewId, fixPreviewEn)
}

data class DataHealthReport(
    val scannedAtMs: Long = System.currentTimeMillis(),
    val issues: List<DataHealthIssue> = emptyList()
) {
    val autoFixableCount: Int get() = issues.count { it.fixAction != null }
    val criticalCount: Int get() = issues.count { it.severity == DataHealthSeverity.CRITICAL }
    val warningCount: Int get() = issues.count { it.severity == DataHealthSeverity.WARNING }
}

object DataHealthAnalyzer {

    fun analyze(
        assets: List<Asset>,
        loans: List<EquipmentLoan>,
        maintenanceTasks: List<MaintenanceTask>,
        labs: List<Lab>,
        majors: List<SchoolMajor>,
        workstations: List<WorkstationUnit>,
        nowMs: Long = System.currentTimeMillis(),
        procurementRequests: List<ProcurementRequest> = emptyList(),
        consumables: List<ConsumableItem> = emptyList(),
        consumableLogs: List<ConsumableTransaction> = emptyList(),
        damageReports: List<DamageReport> = emptyList(),
        bookings: List<LabBooking> = emptyList(),
        shiftLogs: List<LabShiftLog> = emptyList(),
        categories: List<AssetCategory> = emptyList()
    ): DataHealthReport {
        val issues = mutableListOf<DataHealthIssue>()
        val labIndex = HierarchyReferenceResolver.indexLabs(labs)
        val majorIndex = HierarchyReferenceResolver.indexMajors(majors)
        val categoryIndex = HierarchyReferenceResolver.indexCategories(categories)
        val assetsById = assets.associateBy { it.id }
        val consumablesById = consumables.associateBy { it.id }
        val wsByAsset = workstations.filter { it.assetId.isNotBlank() }.groupBy { it.assetId }

        assets.forEach { asset ->
            val good = AssetStockPolicy.goodUnits(asset)
            val minor = AssetStockPolicy.minorDamageUnits(asset)
            val heavy = AssetStockPolicy.heavyDamageUnits(asset)
            val lost = AssetStockPolicy.lostUnits(asset)
            val sumBreakdown = good + minor + heavy + lost
            val loaned = asset.activeLoanedQuantity(loans)
            val usable = (good + minor).coerceAtLeast(0)
            val expectedMaxAvail = if (usable <= 0) 0 else (usable - loaned).coerceAtLeast(0)
            val expectedStatus = AssetStockPolicy.resolveOperationalStatus(
                requestedStatus = asset.status,
                totalStock = sumBreakdown.coerceAtLeast(asset.totalStock),
                usableUnits = usable,
                availableStock = asset.availableStock.coerceIn(0, expectedMaxAvail),
                loanedQuantity = loaned
            )
            val expectedCondition = AssetStockPolicy.resolveSummaryCondition(good, minor, heavy, lost, asset.condition)
            val matchedLab = labIndex.resolve(asset.labId)
            val targetMajorId = asset.majorId.ifBlank { matchedLab?.effectiveMajorId().orEmpty() }
            val targetMajorCode = asset.majorCode.ifBlank { matchedLab?.effectiveMajorCode().orEmpty() }

            val breakdownMismatch = asset.hasDetailedConditionBreakdown() && sumBreakdown != asset.totalStock
            val availMismatch = asset.availableStock < 0 || asset.availableStock > expectedMaxAvail
            val statusMismatch = expectedStatus != asset.status
            val missingBreakdownFields = !asset.hasDetailedConditionBreakdown() && asset.totalStock > 0

            if (breakdownMismatch || availMismatch || missingBreakdownFields) {
                val fixedTotal = if (sumBreakdown > 0) sumBreakdown else asset.totalStock.coerceAtLeast(0)
                val fixedAvail = if (usable <= 0) 0 else asset.availableStock.coerceIn(0, expectedMaxAvail)
                val resolvedSt = AssetStockPolicy.resolveOperationalStatus(
                    requestedStatus = asset.status,
                    totalStock = fixedTotal,
                    usableUnits = usable,
                    availableStock = fixedAvail,
                    loanedQuantity = loaned
                )
                issues.add(
                    DataHealthIssue(
                        id = "stock_${asset.id}",
                        type = DataHealthIssueType.STOCK_BREAKDOWN_MISMATCH,
                        severity = DataHealthSeverity.CRITICAL,
                        entityType = "ASSET",
                        entityId = asset.id,
                        labId = asset.labId,
                        titleId = "Ketidaksinkronan Stok: ${asset.name}",
                        titleEn = "Stock Breakdown Mismatch: ${asset.name}",
                        descriptionId = "Total stok (${asset.totalStock}), rincian kondisi ($sumBreakdown), atau stok tersedia (${asset.availableStock}, maks $expectedMaxAvail) tidak konsisten.",
                        descriptionEn = "Total stock (${asset.totalStock}), condition breakdown ($sumBreakdown), or available stock (${asset.availableStock}, max $expectedMaxAvail) is out of sync.",
                        fixPreviewId = "Sinkronkan Total=$fixedTotal, Tersedia=$fixedAvail, Status=${AssetStatus.fromCode(resolvedSt).displayName}",
                        fixPreviewEn = "Sync Total=$fixedTotal, Available=$fixedAvail, Status=$resolvedSt",
                        fixAction = DataHealthFixAction.NormalizeAsset(
                            assetId = asset.id,
                            targetGood = good,
                            targetMinor = minor,
                            targetHeavy = heavy,
                            targetLost = lost,
                            targetTotal = fixedTotal,
                            targetAvailable = fixedAvail,
                            targetCondition = expectedCondition,
                            targetStatus = resolvedSt,
                            targetMajorId = targetMajorId,
                            targetMajorCode = targetMajorCode
                        )
                    )
                )
            } else if (statusMismatch) {
                val fixedAvail = if (usable <= 0) 0 else asset.availableStock.coerceIn(0, expectedMaxAvail)
                issues.add(
                    DataHealthIssue(
                        id = "status_${asset.id}",
                        type = DataHealthIssueType.STALE_DISPOSED_OR_AVAILABLE_STATUS,
                        severity = DataHealthSeverity.WARNING,
                        entityType = "ASSET",
                        entityId = asset.id,
                        labId = asset.labId,
                        titleId = "Status Aset Usang: ${asset.name}",
                        titleEn = "Stale Asset Status: ${asset.name}",
                        descriptionId = "Status saat ini '${asset.status}' tidak sesuai dengan unit siap pakai ($usable unit).",
                        descriptionEn = "Current status '${asset.status}' conflicts with usable units ($usable units).",
                        fixPreviewId = "Ubah status ke $expectedStatus (Tersedia=$fixedAvail)",
                        fixPreviewEn = "Update status to $expectedStatus (Available=$fixedAvail)",
                        fixAction = DataHealthFixAction.NormalizeAsset(
                            assetId = asset.id,
                            targetGood = good,
                            targetMinor = minor,
                            targetHeavy = heavy,
                            targetLost = lost,
                            targetTotal = asset.totalStock,
                            targetAvailable = fixedAvail,
                            targetCondition = expectedCondition,
                            targetStatus = expectedStatus,
                            targetMajorId = targetMajorId,
                            targetMajorCode = targetMajorCode
                        )
                    )
                )
            }

            // Broken Lab or Major reference
            if (matchedLab == null) {
                issues.add(
                    DataHealthIssue(
                        id = "labref_${asset.id}",
                        type = DataHealthIssueType.BROKEN_LAB_OR_MAJOR_REF,
                        severity = DataHealthSeverity.WARNING,
                        entityType = "ASSET",
                        entityId = asset.id,
                        labId = asset.labId,
                        titleId = "Referensi Ruang Lab Tidak Ditemukan: ${asset.name}",
                        titleEn = "Missing Lab Room Reference: ${asset.name}",
                        descriptionId = "Aset merujuk ke kode ruang '${asset.labId}' yang tidak terdaftar di Master Ruang Lab.",
                        descriptionEn = "Asset references lab code '${asset.labId}' which does not exist in Lab Rooms master data.",
                        fixPreviewId = "Periksa atau pindahkan aset ini di menu Inventaris Aset",
                        fixPreviewEn = "Verify or reassign this asset inside Asset Inventory",
                        fixAction = null
                    )
                )
            } else if (!HierarchyReferenceResolver.isMajorMetadataValid(asset.majorId, asset.majorCode, majorIndex)) {
                issues.add(
                    DataHealthIssue(
                        id = "majorref_${asset.id}",
                        type = DataHealthIssueType.BROKEN_LAB_OR_MAJOR_REF,
                        severity = DataHealthSeverity.INFO,
                        entityType = "ASSET",
                        entityId = asset.id,
                        labId = asset.labId,
                        titleId = "Metadata Jurusan Kosong/Usang: ${asset.name}",
                        titleEn = "Missing/Stale Major Metadata: ${asset.name}",
                        descriptionId = "Aset belum menyertakan majorId/majorCode sesuai Ruang Lab ${matchedLab.code} (${matchedLab.effectiveMajorCode()}).",
                        descriptionEn = "Asset is missing majorId/majorCode matching Lab Room ${matchedLab.code} (${matchedLab.effectiveMajorCode()}).",
                        fixPreviewId = "Lengkapi majorId='${matchedLab.effectiveMajorId()}', majorCode='${matchedLab.effectiveMajorCode()}'",
                        fixPreviewEn = "Populate majorId='${matchedLab.effectiveMajorId()}', majorCode='${matchedLab.effectiveMajorCode()}'",
                        fixAction = DataHealthFixAction.NormalizeAsset(
                            assetId = asset.id,
                            targetGood = good,
                            targetMinor = minor,
                            targetHeavy = heavy,
                            targetLost = lost,
                            targetTotal = asset.totalStock,
                            targetAvailable = asset.availableStock.coerceIn(0, expectedMaxAvail),
                            targetCondition = expectedCondition,
                            targetStatus = expectedStatus,
                            targetMajorId = matchedLab.effectiveMajorId(),
                            targetMajorCode = matchedLab.effectiveMajorCode()
                        )
                    )
                )
            }

            // Workstation synchronization mismatch
            val units = wsByAsset[asset.id].orEmpty()
            if (units.isNotEmpty()) {
                val uGood = units.count { it.unitCondition.code == "GOOD" }
                val uMinor = units.count { it.unitCondition.code == "MINOR_DAMAGE" }
                val uHeavy = units.count { it.unitCondition.code == "HEAVY_DAMAGE" }
                val uLost = units.count { it.unitCondition.code == "LOST" }
                val uTotal = units.size
                if (uGood != good || uMinor != minor || uHeavy != heavy || uLost != lost || uTotal != asset.totalStock) {
                    val uUsable = uGood + uMinor
                    val uAvail = (uUsable - loaned).coerceIn(0, uUsable)
                    val uCondition = AssetStockPolicy.resolveSummaryCondition(uGood, uMinor, uHeavy, uLost, asset.condition)
                    val uStatus = AssetStockPolicy.resolveOperationalStatus(asset.status, uTotal, uUsable, uAvail, loaned)
                    issues.add(
                        DataHealthIssue(
                            id = "ws_${asset.id}",
                            type = DataHealthIssueType.WORKSTATION_COUNT_MISMATCH,
                            severity = DataHealthSeverity.WARNING,
                            entityType = "ASSET_WORKSTATION",
                            entityId = asset.id,
                            labId = asset.labId,
                            titleId = "Unit Workstation Tidak Sinkron: ${asset.name}",
                            titleEn = "Workstation Units Out of Sync: ${asset.name}",
                            descriptionId = "Ada $uTotal unit PC terdaftar (Baik $uGood, R.Ringan $uMinor, R.Berat $uHeavy, Hilang $uLost), berbeda dengan rincian aset induk (${asset.totalStock} unit).",
                            descriptionEn = "$uTotal workstation units registered (Good $uGood, Minor $uMinor, Heavy $uHeavy, Lost $uLost) differ from parent asset breakdown (${asset.totalStock} units).",
                            fixPreviewId = "Perbarui rincian aset induk agar cocok dengan $uTotal unit Workstation",
                            fixPreviewEn = "Update parent asset counts to match $uTotal registered Workstation units",
                            fixAction = DataHealthFixAction.SyncWorkstationsToAsset(
                                assetId = asset.id,
                                targetGood = uGood,
                                targetMinor = uMinor,
                                targetHeavy = uHeavy,
                                targetLost = uLost,
                                targetTotal = uTotal,
                                targetAvailable = uAvail,
                                targetCondition = uCondition,
                                targetStatus = uStatus
                            )
                        )
                    )
                }
            }
        }

        // Overdue maintenance tasks still saved as SCHEDULED
        maintenanceTasks.forEach { task ->
            if (task.status == MaintenanceStatus.SCHEDULED.code &&
                task.scheduledAtMs in 1L until nowMs
            ) {
                issues.add(
                    DataHealthIssue(
                        id = "maint_${task.id}",
                        type = DataHealthIssueType.OVERDUE_MAINTENANCE_TASK,
                        severity = DataHealthSeverity.INFO,
                        entityType = "MAINTENANCE_TASK",
                        entityId = task.id,
                        labId = task.labId,
                        titleId = "Status Perawatan Lewat Jadwal: ${task.title}",
                        titleEn = "Stale Scheduled Maintenance: ${task.title}",
                        descriptionId = "Tugas perawatan masih berstatus SCHEDULED padahal jadwalnya sudah lewat.",
                        descriptionEn = "Maintenance task is still stored as SCHEDULED even though its due timestamp has passed.",
                        fixPreviewId = "Tandai status di database menjadi OVERDUE",
                        fixPreviewEn = "Update stored status to OVERDUE",
                        fixAction = DataHealthFixAction.MarkMaintenanceOverdue(task.id)
                    )
                )
            }
            DataHealthOperationalAudits.auditMaintenanceMajorRef(task, labIndex, majorIndex, issues)
        }

        // Procurement request integrity checks (broken lab ref, empty items, or out-of-sync stage/status)
        procurementRequests.forEach { req ->
            val matchedLab = labIndex.resolve(req.labId)
            if (matchedLab == null) {
                issues.add(
                    DataHealthIssue(
                        id = "proc_lab_${req.id}",
                        type = DataHealthIssueType.BROKEN_LAB_OR_MAJOR_REF,
                        severity = DataHealthSeverity.WARNING,
                        entityType = "PROCUREMENT_REQUEST",
                        entityId = req.id,
                        labId = req.labId,
                        titleId = "Referensi Lab Pengajuan Hilang: ${req.requestNo.ifBlank { req.title }}",
                        titleEn = "Missing Lab Reference on Request: ${req.requestNo.ifBlank { req.title }}",
                        descriptionId = "Pengajuan alat/bahan merujuk ke ruang lab '${req.labId}' yang tidak terdaftar di Master Ruang Lab.",
                        descriptionEn = "Procurement request references lab '${req.labId}' which does not exist in Lab Rooms master data.",
                        fixPreviewId = "Periksa dokumen pengajuan pada menu Pengajuan Alat & Bahan",
                        fixPreviewEn = "Inspect the request under Equipment & Supply Requests",
                        fixAction = null
                    )
                )
            } else {
                DataHealthOperationalAudits.auditProcurementMajorRef(req, matchedLab, majorIndex, issues)
            }
            if (req.items.isEmpty()) {
                issues.add(
                    DataHealthIssue(
                        id = "proc_items_${req.id}",
                        type = DataHealthIssueType.PROCUREMENT_STATE_OR_REF_ISSUE,
                        severity = DataHealthSeverity.CRITICAL,
                        entityType = "PROCUREMENT_REQUEST",
                        entityId = req.id,
                        labId = req.labId,
                        titleId = "Daftar Item Pengajuan Kosong: ${req.requestNo.ifBlank { req.title }}",
                        titleEn = "Empty Procurement Item List: ${req.requestNo.ifBlank { req.title }}",
                        descriptionId = "Dokumen pengajuan tidak memiliki baris item alat/bahan sama sekali.",
                        descriptionEn = "Procurement request contains zero equipment/supply line items.",
                        fixPreviewId = "Lengkapi item atau hapus draft pengajuan bermasalah",
                        fixPreviewEn = "Add line items or remove the invalid draft request",
                        fixAction = null
                    )
                )
            }
            val mode = req.approvalModeEnum
            val computedStatus = ProcurementWorkflow.expectedStatus(req.approvals, mode)
            val staleSubmitted = req.status == ProcurementStatus.SUBMITTED.code && computedStatus != ProcurementStatus.SUBMITTED.code
            val prematureApproval = when (mode) {
                com.example.data.model.procurement.ProcurementApprovalMode.NONE -> false
                else -> req.status in setOf(ProcurementStatus.APPROVED.code, ProcurementStatus.SCREENED.code) &&
                    computedStatus != ProcurementStatus.APPROVED.code
            }
            if (staleSubmitted || prematureApproval) {
                issues.add(
                    DataHealthIssue(
                        id = "proc_state_${req.id}",
                        type = DataHealthIssueType.PROCUREMENT_STATE_OR_REF_ISSUE,
                        severity = DataHealthSeverity.WARNING,
                        entityType = "PROCUREMENT_REQUEST",
                        entityId = req.id,
                        labId = req.labId,
                        titleId = "Status Tahap Pengajuan Tidak Sinkron: ${req.requestNo.ifBlank { req.title }}",
                        titleEn = "Out-of-Sync Request Approval State: ${req.requestNo.ifBlank { req.title }}",
                        descriptionId = "Status tersimpan '${req.status}' tidak selaras dengan hasil tahap persetujuan ($computedStatus).",
                        descriptionEn = "Stored status '${req.status}' conflicts with computed stage result ($computedStatus).",
                        fixPreviewId = "Tinjau detail tahapan Kepala Lab & Kaprog pada menu Pengajuan",
                        fixPreviewEn = "Review Kepala Lab & Kaprog stages in the Requests screen",
                        fixAction = null
                    )
                )
            }
        }

        // Extended operational hierarchy & integrity audits
        DataHealthOperationalAudits.auditConsumables(consumables, labIndex, majorIndex, categoryIndex, issues)
        DataHealthOperationalAudits.auditConsumableLogs(consumableLogs, consumablesById, labIndex, majorIndex, issues)
        DataHealthOperationalAudits.auditLoans(loans, assetsById, labIndex, majorIndex, issues)
        DataHealthOperationalAudits.auditDamageReports(damageReports, assetsById, labIndex, majorIndex, issues)
        DataHealthOperationalAudits.auditBookings(bookings, labIndex, majorIndex, issues)
        DataHealthOperationalAudits.auditShiftLogs(shiftLogs, labIndex, majorIndex, issues)

        return DataHealthReport(
            scannedAtMs = nowMs,
            issues = issues.sortedWith(
                compareBy<DataHealthIssue>(
                    {
                        when (it.severity) {
                            DataHealthSeverity.CRITICAL -> 0
                            DataHealthSeverity.WARNING -> 1
                            DataHealthSeverity.INFO -> 2
                        }
                    },
                    { it.labId },
                    { it.titleId }
                )
            )
        )
    }
}
