package com.example.domain.governance

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.procurement.ProcurementRequest
import com.example.domain.shared.HierarchyReferenceResolver

/**
 * Modular operational audit routines called by [DataHealthAnalyzer].
 *
 * Strictly deterministic auto-fixes only (`NormalizeConsumable` for negative stock /
 * missing major / matching master categoryId, and `UpdateMajorMetadata` for missing/stale
 * `majorId`/`majorCode` from parent `Lab`). Orphaned foreign keys are read-only warnings.
 */
internal object DataHealthOperationalAudits {

    fun auditConsumables(
        consumables: List<ConsumableItem>,
        labIndex: HierarchyReferenceResolver.LabIndex,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        categoryIndex: HierarchyReferenceResolver.CategoryIndex,
        out: MutableList<DataHealthIssue>
    ) {
        consumables.forEach { item ->
            val matchedLab = labIndex.resolve(item.labId)
            val label = item.name.ifBlank { item.code.ifBlank { item.id } }

            val needsStockClamp = item.currentStock < 0
            val needsMajorFix = matchedLab != null &&
                !HierarchyReferenceResolver.isMajorMetadataValid(item.majorId, item.majorCode, majorIndex)
            val matchedCat = if (item.categoryId.isBlank() && item.category.isNotBlank()) {
                categoryIndex.resolve(
                    categoryId = null,
                    categoryName = item.category,
                    preferredScope = CategoryScope.CONSUMABLE
                )
            } else {
                null
            }
            val needsCategoryLink = matchedCat != null && matchedCat.id.isNotBlank()

            if (matchedLab == null) {
                out.add(missingLabIssue("cons_lab_${item.id}", "CONSUMABLE", item.id, item.labId, label, "BHP"))
            }

            if (needsStockClamp || needsMajorFix || needsCategoryLink) {
                val (targetMajorId, targetMajorCode) = if (needsMajorFix && matchedLab != null) {
                    HierarchyReferenceResolver.expectedMajorPair(matchedLab)
                } else {
                    "" to ""
                }
                val targetCatId = if (needsCategoryLink) matchedCat?.id.orEmpty() else ""
                val severity = if (needsStockClamp) DataHealthSeverity.CRITICAL else DataHealthSeverity.INFO
                val titleId = when {
                    needsStockClamp -> "Stok BHP Negatif: $label"
                    needsMajorFix -> "Metadata Jurusan BHP Kosong/Usang: $label"
                    else -> "Kategori BHP Belum Tertaut ID: $label"
                }
                val titleEn = when {
                    needsStockClamp -> "Negative Consumable Stock: $label"
                    needsMajorFix -> "Missing/Stale Major Metadata on Consumable: $label"
                    else -> "Unlinked Consumable Category ID: $label"
                }
                val partsId = buildList {
                    if (needsStockClamp) add("stok saat ini ${item.currentStock} -> 0")
                    if (needsMajorFix) add("majorId='$targetMajorId', majorCode='$targetMajorCode'")
                    if (needsCategoryLink) add("tautkan categoryId='$targetCatId'")
                }.joinToString("; ")
                val partsEn = buildList {
                    if (needsStockClamp) add("stock ${item.currentStock} -> 0")
                    if (needsMajorFix) add("majorId='$targetMajorId', majorCode='$targetMajorCode'")
                    if (needsCategoryLink) add("link categoryId='$targetCatId'")
                }.joinToString("; ")

                out.add(
                    DataHealthIssue(
                        id = "cons_fix_${item.id}",
                        type = if (needsStockClamp || needsCategoryLink) {
                            DataHealthIssueType.CONSUMABLE_STOCK_OR_CATEGORY_ISSUE
                        } else {
                            DataHealthIssueType.BROKEN_LAB_OR_MAJOR_REF
                        },
                        severity = severity,
                        entityType = "CONSUMABLE",
                        entityId = item.id,
                        labId = item.labId,
                        titleId = titleId,
                        titleEn = titleEn,
                        descriptionId = "Item BHP '$label' memerlukan normalisasi data ($partsId).",
                        descriptionEn = "Consumable '$label' requires safe normalization ($partsEn).",
                        fixPreviewId = "Perbaiki otomatis: $partsId",
                        fixPreviewEn = "Auto-fix: $partsEn",
                        fixAction = DataHealthFixAction.NormalizeConsumable(
                            itemId = item.id,
                            targetCurrentStock = if (needsStockClamp) 0 else null,
                            targetMajorId = targetMajorId,
                            targetMajorCode = targetMajorCode,
                            targetCategoryId = targetCatId
                        )
                    )
                )
            }
        }
    }

    fun auditConsumableLogs(
        consumableLogs: List<ConsumableTransaction>,
        consumablesById: Map<String, ConsumableItem>,
        labIndex: HierarchyReferenceResolver.LabIndex,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        consumableLogs.forEach { log ->
            val label = log.consumableName.ifBlank { log.consumableId.ifBlank { log.id } }
            val matchedLab = labIndex.resolve(log.labId)
            if (matchedLab == null) {
                out.add(missingLabIssue("clog_lab_${log.id}", "CONSUMABLE_LOG", log.id, log.labId, label, "Log BHP"))
            } else {
                addMajorMetadataIssueIfNeeded(
                    id = "clog_maj_${log.id}",
                    collectionName = "consumable_logs",
                    entityType = "CONSUMABLE_LOG",
                    docId = log.id,
                    lab = matchedLab,
                    majorId = log.majorId,
                    majorCode = log.majorCode,
                    label = label,
                    majorIndex = majorIndex,
                    out = out
                )
            }
            if (consumablesById.isNotEmpty() && log.consumableId.isNotBlank() && log.consumableId !in consumablesById) {
                out.add(
                    orphanedRefIssue(
                        id = "clog_ref_${log.id}",
                        entityType = "CONSUMABLE_LOG",
                        entityId = log.id,
                        labId = log.labId,
                        titleId = "Referensi BHP Terhapus pada Log: $label",
                        titleEn = "Orphaned Consumable Ref in Log: $label",
                        descId = "Transaksi BHP merujuk consumableId '${log.consumableId}' yang tidak ada di master BHP.",
                        descEn = "Consumable transaction references missing consumableId '${log.consumableId}'."
                    )
                )
            }
        }
    }

    fun auditLoans(
        loans: List<EquipmentLoan>,
        assetsById: Map<String, Asset>,
        labIndex: HierarchyReferenceResolver.LabIndex,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        loans.forEach { loan ->
            val label = loan.borrowerName.ifBlank { loan.id }
            val matchedLab = labIndex.resolve(loan.labId)
            if (matchedLab == null) {
                out.add(missingLabIssue("loan_lab_${loan.id}", "EQUIPMENT_LOAN", loan.id, loan.labId, label, "Peminjaman"))
            } else {
                addMajorMetadataIssueIfNeeded(
                    id = "loan_maj_${loan.id}",
                    collectionName = "equipment_loans",
                    entityType = "EQUIPMENT_LOAN",
                    docId = loan.id,
                    lab = matchedLab,
                    majorId = loan.majorId,
                    majorCode = loan.majorCode,
                    label = label,
                    majorIndex = majorIndex,
                    out = out
                )
            }
            if (assetsById.isNotEmpty()) {
                val missingIds = loan.items
                    .map { it.assetId.trim() }
                    .filter { it.isNotEmpty() && it !in assetsById }
                    .distinct()
                if (missingIds.isNotEmpty()) {
                    out.add(
                        orphanedRefIssue(
                            id = "loan_ast_${loan.id}",
                            entityType = "EQUIPMENT_LOAN",
                            entityId = loan.id,
                            labId = loan.labId,
                            titleId = "Aset Peminjaman Tidak Ditemukan: $label",
                            titleEn = "Orphaned Asset Ref on Loan: $label",
                            descId = "Peminjaman memuat ID aset yang sudah dihapus/tidak terdaftar: ${missingIds.joinToString(", ")}.",
                            descEn = "Loan references missing asset IDs: ${missingIds.joinToString(", ")}."
                        )
                    )
                }
            }
        }
    }

    fun auditDamageReports(
        reports: List<DamageReport>,
        assetsById: Map<String, Asset>,
        labIndex: HierarchyReferenceResolver.LabIndex,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        reports.forEach { report ->
            val label = report.reporterName.ifBlank { report.id }
            val matchedLab = labIndex.resolve(report.labId)
            if (matchedLab == null) {
                out.add(missingLabIssue("dmg_lab_${report.id}", "DAMAGE_REPORT", report.id, report.labId, label, "Laporan Kerusakan"))
            } else {
                addMajorMetadataIssueIfNeeded(
                    id = "dmg_maj_${report.id}",
                    collectionName = "damage_reports",
                    entityType = "DAMAGE_REPORT",
                    docId = report.id,
                    lab = matchedLab,
                    majorId = report.majorId,
                    majorCode = report.majorCode,
                    label = label,
                    majorIndex = majorIndex,
                    out = out
                )
            }
            if (assetsById.isNotEmpty() && report.assetId.isNotBlank() && report.assetId !in assetsById) {
                out.add(
                    orphanedRefIssue(
                        id = "dmg_ast_${report.id}",
                        entityType = "DAMAGE_REPORT",
                        entityId = report.id,
                        labId = report.labId,
                        titleId = "Aset Laporan Kerusakan Hilang: $label",
                        titleEn = "Orphaned Asset Ref on Damage Report: $label",
                        descId = "Laporan kerusakan merujuk assetId '${report.assetId}' yang tidak ada di Inventaris Aset.",
                        descEn = "Damage report references missing assetId '${report.assetId}'."
                    )
                )
            }
        }
    }

    fun auditBookings(
        bookings: List<LabBooking>,
        labIndex: HierarchyReferenceResolver.LabIndex,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        bookings.forEach { booking ->
            val cleanLab = booking.labId.trim().uppercase()
            if (cleanLab.isEmpty() || cleanLab == "ALL" ||
                booking.scopeType == LabBooking.SCOPE_SHARED_GLOBAL ||
                booking.scopeType == LabBooking.SCOPE_MAJOR_ALL
            ) {
                return@forEach
            }
            val label = booking.subjectName.ifBlank { booking.purpose.ifBlank { booking.borrowerName.ifBlank { booking.id } } }
            val matchedLab = labIndex.resolve(booking.labId)
            if (matchedLab == null) {
                out.add(missingLabIssue("bkg_lab_${booking.id}", "LAB_BOOKING", booking.id, booking.labId, label, "Jadwal/Booking"))
            } else {
                addMajorMetadataIssueIfNeeded(
                    id = "bkg_maj_${booking.id}",
                    collectionName = "lab_bookings",
                    entityType = "LAB_BOOKING",
                    docId = booking.id,
                    lab = matchedLab,
                    majorId = booking.majorId,
                    majorCode = booking.majorCode,
                    label = label,
                    majorIndex = majorIndex,
                    out = out
                )
            }
        }
    }

    fun auditShiftLogs(
        shiftLogs: List<LabShiftLog>,
        labIndex: HierarchyReferenceResolver.LabIndex,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        shiftLogs.forEach { shift ->
            val label = "${shift.dateString.ifBlank { "-" }} (${shift.shiftPeriod})"
            val matchedLab = labIndex.resolve(shift.labId)
            if (matchedLab == null) {
                out.add(missingLabIssue("shift_lab_${shift.id}", "LAB_SHIFT_LOG", shift.id, shift.labId, label, "Log Shift"))
            } else {
                addMajorMetadataIssueIfNeeded(
                    id = "shift_maj_${shift.id}",
                    collectionName = "lab_shift_logs",
                    entityType = "LAB_SHIFT_LOG",
                    docId = shift.id,
                    lab = matchedLab,
                    majorId = shift.majorId,
                    majorCode = shift.majorCode,
                    label = label,
                    majorIndex = majorIndex,
                    out = out
                )
            }
        }
    }

    fun auditMaintenanceMajorRef(
        task: MaintenanceTask,
        labIndex: HierarchyReferenceResolver.LabIndex,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        val matchedLab = labIndex.resolve(task.labId) ?: return
        addMajorMetadataIssueIfNeeded(
            id = "maint_maj_${task.id}",
            collectionName = "maintenance_tasks",
            entityType = "MAINTENANCE_TASK",
            docId = task.id,
            lab = matchedLab,
            majorId = task.majorId,
            majorCode = task.majorCode,
            label = task.title.ifBlank { task.id },
            majorIndex = majorIndex,
            out = out
        )
    }

    fun auditProcurementMajorRef(
        req: ProcurementRequest,
        matchedLab: Lab,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        addMajorMetadataIssueIfNeeded(
            id = "proc_maj_${req.id}",
            collectionName = "procurement_requests",
            entityType = "PROCUREMENT_REQUEST",
            docId = req.id,
            lab = matchedLab,
            majorId = req.majorId,
            majorCode = req.majorCode,
            label = req.requestNo.ifBlank { req.title },
            majorIndex = majorIndex,
            out = out
        )
    }

    private fun addMajorMetadataIssueIfNeeded(
        id: String,
        collectionName: String,
        entityType: String,
        docId: String,
        lab: Lab,
        majorId: String,
        majorCode: String,
        label: String,
        majorIndex: HierarchyReferenceResolver.MajorIndex,
        out: MutableList<DataHealthIssue>
    ) {
        if (HierarchyReferenceResolver.isMajorMetadataValid(majorId, majorCode, majorIndex)) return
        val (targetId, targetCode) = HierarchyReferenceResolver.expectedMajorPair(lab)
        out.add(
            DataHealthIssue(
                id = id,
                type = DataHealthIssueType.BROKEN_LAB_OR_MAJOR_REF,
                severity = DataHealthSeverity.INFO,
                entityType = entityType,
                entityId = docId,
                labId = lab.code,
                titleId = "Metadata Jurusan Kosong/Usang: $label",
                titleEn = "Missing/Stale Major Metadata: $label",
                descriptionId = "Data pada '$collectionName' belum menyertakan majorId/majorCode sesuai Ruang Lab ${lab.code} ($targetCode).",
                descriptionEn = "Record in '$collectionName' is missing majorId/majorCode matching Lab Room ${lab.code} ($targetCode).",
                fixPreviewId = "Lengkapi majorId='$targetId', majorCode='$targetCode'",
                fixPreviewEn = "Populate majorId='$targetId', majorCode='$targetCode'",
                fixAction = DataHealthFixAction.UpdateMajorMetadata(
                    collectionName = collectionName,
                    docId = docId,
                    targetMajorId = targetId,
                    targetMajorCode = targetCode
                )
            )
        )
    }

    private fun missingLabIssue(
        id: String,
        entityType: String,
        entityId: String,
        labId: String,
        label: String,
        moduleLabelId: String
    ): DataHealthIssue = DataHealthIssue(
        id = id,
        type = DataHealthIssueType.BROKEN_LAB_OR_MAJOR_REF,
        severity = DataHealthSeverity.WARNING,
        entityType = entityType,
        entityId = entityId,
        labId = labId,
        titleId = "Referensi Lab $moduleLabelId Hilang: $label",
        titleEn = "Missing Lab Reference ($entityType): $label",
        descriptionId = "Data merujuk kode ruang '$labId' yang tidak terdaftar di Master Ruang Lab.",
        descriptionEn = "Record references lab code '$labId' which does not exist in Lab Rooms master data.",
        fixPreviewId = "Periksa secara manual pada modul terkait",
        fixPreviewEn = "Review manually in the corresponding module",
        fixAction = null
    )

    private fun orphanedRefIssue(
        id: String,
        entityType: String,
        entityId: String,
        labId: String,
        titleId: String,
        titleEn: String,
        descId: String,
        descEn: String
    ): DataHealthIssue = DataHealthIssue(
        id = id,
        type = DataHealthIssueType.ORPHANED_ENTITY_REF,
        severity = DataHealthSeverity.WARNING,
        entityType = entityType,
        entityId = entityId,
        labId = labId,
        titleId = titleId,
        titleEn = titleEn,
        descriptionId = descId,
        descriptionEn = descEn,
        fixPreviewId = "Tinjau manual — relasi induk sudah tidak ditemukan",
        fixPreviewEn = "Manual review required — parent entity no longer exists",
        fixAction = null
    )
}
