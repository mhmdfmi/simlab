package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.DamageSeverity
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.LoanStatus
import com.example.domain.inventory.AssetStockPolicy
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

class DamageReportRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val reportsCollection = db.collection("damage_reports")
    private val assetsCollection = db.collection("assets")
    private val loansCollection = db.collection("equipment_loans")
    private val labsCollection = db.collection("labs")

    private val workstationsCollection = db.collection("asset_workstations")

    private val activeLoanStatuses = setOf(
        LoanStatus.BORROWED.code,
        LoanStatus.OVERDUE.code,
        LoanStatus.PARTIALLY_RETURNED.code
    )

    fun observeReports(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<DamageReport>> {
        if (allowedLabIds != null) {
            val cleanAllowed = allowedLabIds.filter { it.isNotBlank() && it != "ALL" }.distinct()
            if (cleanAllowed.isEmpty()) return flowOf(emptyList())
            val targetLabs = if (!labIdFilter.isNullOrBlank() && labIdFilter != "ALL") {
                if (labIdFilter !in cleanAllowed) return flowOf(emptyList())
                listOf(labIdFilter)
            } else {
                cleanAllowed
            }
            return FirestoreQueryUtils.observeChunkedLabField(
                collection = reportsCollection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(DamageReport::class.java) },
                logTag = "DamageRepo",
                orderByDescField = "createdAt",
                limitPerChunk = 500L
            ).map { list ->
                com.example.domain.shared.HistoryDeduplicator.deduplicateReports(list)
            }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            reportsCollection
        } else {
            reportsCollection.whereEqualTo("labId", labIdFilter)
        }
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(500L)

        return query.snapshots().map { snapshot ->
            com.example.domain.shared.HistoryDeduplicator.deduplicateReports(
                snapshot.toObjects(DamageReport::class.java)
            )
        }.safeFirestoreList("DamageRepo")
    }

    suspend fun createReport(report: DamageReport): Result<String> {
        return try {
            require(report.labId.isNotBlank()) { "Ruang Lab wajib dipilih." }
            require(report.assetId.isNotBlank()) { "Aset inventaris wajib dipilih." }
            require(report.description.trim().isNotBlank()) { "Deskripsi kerusakan wajib diisi." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Pelaporan kerusakan")

            val targetCondition = if (report.reportedCondition.isNotBlank()) {
                val parsed = com.example.data.model.inventory.AssetCondition.fromCode(report.reportedCondition)
                require(parsed in com.example.domain.inventory.AssetDamageSyncPolicy.reportableConditions) {
                    "Kondisi laporan kerusakan harus Rusak Ringan, Rusak Berat, atau Hilang."
                }
                parsed
            } else {
                com.example.domain.inventory.AssetDamageSyncPolicy.fallbackConditionForSeverity(report.damageSeverity)
            }

            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, report.labId)
            val activeLoans = loansCollection.whereEqualTo("labId", report.labId).get().await()
                .toObjects(EquipmentLoan::class.java)
                .filter { it.status in activeLoanStatuses }
            val assetWorkstations = workstationsCollection
                .whereEqualTo("labId", report.labId)
                .whereEqualTo("assetId", report.assetId)
                .get()
                .await()
                .toObjects(com.example.data.model.inventory.WorkstationUnit::class.java)

            val docRef = reportsCollection.document()
            val assetRef = assetsCollection.document(report.assetId)
            val requestedLabels = report.targetUnitLabels
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() }
                .distinct()

            db.runTransaction { tx ->
                // All reads MUST precede all writes in a Firestore transaction
                val asset = tx.get(assetRef).toObject(Asset::class.java)
                    ?: throw IllegalStateException("Aset inventaris tidak ditemukan.")
                if (!asset.labId.equals(report.labId, ignoreCase = true)) {
                    throw IllegalStateException("Aset '${asset.name}' berada di ${asset.labId}, bukan di ${report.labId}.")
                }

                val liveActiveLoans = activeLoans.mapNotNull { loan ->
                    if (loan.id.isBlank()) loan
                    else tx.get(loansCollection.document(loan.id)).toObject(EquipmentLoan::class.java)
                }.filter { it.status in activeLoanStatuses }

                val wsPairs = assetWorkstations
                    .filter { it.id.isNotBlank() }
                    .mapNotNull { unit ->
                        val ref = workstationsCollection.document(unit.id)
                        val loaded = tx.get(ref).toObject(com.example.data.model.inventory.WorkstationUnit::class.java)
                        loaded?.let { ref to it }
                    }

                val matchedWs = if (wsPairs.isNotEmpty()) {
                    if (requestedLabels.isEmpty()) {
                        throw IllegalArgumentException(
                            "Aset '${asset.name}' memiliki Registri Workstation. Pilih unit / PC yang terdampak."
                        )
                    }
                    val byLabel = wsPairs.associateBy { it.second.unitLabel.trim().uppercase() }
                    val resolved = requestedLabels.map { label ->
                        byLabel[label]
                            ?: throw IllegalStateException("Unit workstation '$label' tidak ditemukan pada aset '${asset.name}'.")
                    }
                    resolved.forEach { (_, unit) ->
                        if (!com.example.domain.inventory.AssetDamageSyncPolicy.isWorkstationUnitEligible(unit.unitCondition, targetCondition)) {
                            throw IllegalStateException(
                                "Unit ${unit.unitLabel} berstatus ${unit.unitCondition.displayName} dan tidak dapat dilaporkan sebagai ${targetCondition.displayName}."
                            )
                        }
                    }
                    resolved
                } else {
                    emptyList()
                }

                val effectiveQty = if (wsPairs.isNotEmpty()) matchedWs.size else report.affectedQuantity.coerceAtLeast(1)
                val priorUnitConditions = matchedWs.associate { (_, unit) ->
                    unit.unitLabel.trim().uppercase() to unit.unitCondition.code
                }
                val loanedQty = asset.activeLoanedQuantity(liveActiveLoans)
                val applyRes = com.example.domain.inventory.AssetDamageSyncPolicy.applyDamage(
                    asset = asset,
                    reportedCondition = targetCondition,
                    affectedQuantity = effectiveQty,
                    loanedQuantity = loanedQty
                )
                val normalized = applyRes.normalizedAsset

                tx.update(
                    assetRef,
                    mapOf(
                        "condition" to normalized.summaryCondition,
                        "status" to normalized.resolvedStatus,
                        "totalStock" to normalized.totalStock,
                        "availableStock" to normalized.availableStock,
                        "goodCount" to normalized.goodCount,
                        "minorDamageCount" to normalized.minorDamageCount,
                        "heavyDamageCount" to normalized.heavyDamageCount,
                        "lostCount" to normalized.lostCount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                matchedWs.forEach { (wsRef, _) ->
                    tx.update(
                        wsRef,
                        mapOf(
                            "condition" to targetCondition.code,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val payload = mapOf(
                    "labId" to report.labId,
                    "labName" to report.labName,
                    "majorId" to report.majorId.ifBlank { scopeMeta.majorId },
                    "majorCode" to report.majorCode.ifBlank { scopeMeta.majorCode },
                    "assetId" to asset.id,
                    "assetName" to asset.name,
                    "reporterName" to report.reporterName,
                    "description" to report.description.trim(),
                    "severity" to report.severity,
                    "status" to DamageReportStatus.PENDING.code,
                    "reportedBy" to report.reportedBy,
                    "actionTaken" to "",
                    "reportedCondition" to targetCondition.code,
                    "affectedQuantity" to effectiveQty,
                    "targetUnitLabels" to requestedLabels,
                    "priorUnitConditions" to priorUnitConditions,
                    "priorMinorDeducted" to applyRes.deductedFromMinor,
                    "stockSyncState" to DamageReport.SYNC_APPLIED,
                    "sourceLoanId" to report.sourceLoanId,
                    "isDummyData" to report.isDummyData,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(docRef, payload)
                null
            }.await()

            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("DamageRepo", "Gagal mengirim laporan kerusakan", e)
            Result.failure(e)
        }
    }

    suspend fun updateReportStatus(
        reportId: String,
        newStatus: DamageReportStatus,
        actionTaken: String,
        repairedSuccess: Boolean = false
    ): Result<Unit> {
        return try {
            require(reportId.isNotBlank()) { "ID laporan tidak valid." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Pembaruan status laporan kerusakan")
            val reportRef = reportsCollection.document(reportId)
            val preReport = reportRef.get().await().toObject(DamageReport::class.java)
                ?: return Result.failure(IllegalStateException("Laporan kerusakan tidak ditemukan."))

            val shouldPotentiallyRestore = preReport.hasAutomaticStockSync &&
                preReport.stockSyncState == DamageReport.SYNC_APPLIED &&
                (newStatus == DamageReportStatus.REJECTED || (newStatus == DamageReportStatus.RESOLVED && repairedSuccess))

            val activeLoans = if (shouldPotentiallyRestore) {
                loansCollection.whereEqualTo("labId", preReport.labId).get().await()
                    .toObjects(EquipmentLoan::class.java)
                    .filter { it.status in activeLoanStatuses }
            } else {
                emptyList()
            }
            val candidateWorkstations = if (shouldPotentiallyRestore && preReport.targetUnitLabels.isNotEmpty()) {
                val targetLabels = preReport.targetUnitLabels.map { it.trim().uppercase() }.toSet()
                workstationsCollection
                    .whereEqualTo("labId", preReport.labId)
                    .whereEqualTo("assetId", preReport.assetId)
                    .get()
                    .await()
                    .toObjects(com.example.data.model.inventory.WorkstationUnit::class.java)
                    .filter { it.unitLabel.trim().uppercase() in targetLabels }
            } else {
                emptyList()
            }

            db.runTransaction { tx ->
                // All reads MUST precede writes
                val report = tx.get(reportRef).toObject(DamageReport::class.java)
                    ?: throw IllegalStateException("Laporan kerusakan tidak ditemukan.")
                val reportedCond = report.effectiveReportedCondition
                val restoreCondition = reportedCond?.takeIf {
                    report.hasAutomaticStockSync &&
                        report.stockSyncState == DamageReport.SYNC_APPLIED &&
                        (newStatus == DamageReportStatus.REJECTED || (newStatus == DamageReportStatus.RESOLVED && repairedSuccess))
                }

                val assetRef = if (restoreCondition != null) assetsCollection.document(report.assetId) else null
                val asset = assetRef?.let { tx.get(it).toObject(Asset::class.java) }
                val liveActiveLoans = if (restoreCondition != null && asset != null) {
                    activeLoans.mapNotNull { loan ->
                        if (loan.id.isBlank()) loan
                        else tx.get(loansCollection.document(loan.id)).toObject(EquipmentLoan::class.java)
                    }.filter { it.status in activeLoanStatuses }
                } else {
                    emptyList()
                }
                val wsPairs = if (restoreCondition != null) {
                    candidateWorkstations
                        .filter { it.id.isNotBlank() }
                        .mapNotNull { unit ->
                            val ref = workstationsCollection.document(unit.id)
                            tx.get(ref).toObject(com.example.data.model.inventory.WorkstationUnit::class.java)?.let { ref to it }
                        }
                } else {
                    emptyList()
                }

                var nextSyncState = report.stockSyncState
                if (restoreCondition != null) {
                    if (assetRef != null && asset != null) {
                        val loanedQty = asset.activeLoanedQuantity(liveActiveLoans)
                        val restoreRes = com.example.domain.inventory.AssetDamageSyncPolicy.restoreDamage(
                            asset = asset,
                            reportedCondition = restoreCondition,
                            affectedQuantity = report.affectedQuantity,
                            loanedQuantity = loanedQty,
                            restoreToOriginalSplit = (newStatus == DamageReportStatus.REJECTED),
                            priorMinorDeducted = report.priorMinorDeducted
                        )
                        val normalized = restoreRes.normalizedAsset
                        tx.update(
                            assetRef,
                            mapOf(
                                "condition" to normalized.summaryCondition,
                                "status" to normalized.resolvedStatus,
                                "totalStock" to normalized.totalStock,
                                "availableStock" to normalized.availableStock,
                                "goodCount" to normalized.goodCount,
                                "minorDamageCount" to normalized.minorDamageCount,
                                "heavyDamageCount" to normalized.heavyDamageCount,
                                "lostCount" to normalized.lostCount,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    wsPairs.forEach { (wsRef, unit) ->
                        if (unit.unitCondition == restoreCondition) {
                            val targetCondCode = if (newStatus == DamageReportStatus.REJECTED) {
                                val prior = report.priorUnitConditions[unit.unitLabel.trim().uppercase()]
                                com.example.data.model.inventory.AssetCondition.fromCode(prior ?: com.example.data.model.inventory.AssetCondition.GOOD.code).code
                            } else {
                                com.example.data.model.inventory.AssetCondition.GOOD.code
                            }
                            tx.update(
                                wsRef,
                                mapOf(
                                    "condition" to targetCondCode,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    nextSyncState = DamageReport.SYNC_RESTORED
                } else if (report.hasAutomaticStockSync &&
                    report.stockSyncState == DamageReport.SYNC_APPLIED &&
                    newStatus == DamageReportStatus.RESOLVED &&
                    !repairedSuccess
                ) {
                    nextSyncState = DamageReport.SYNC_KEPT_DAMAGED
                }

                val reportUpdates = mutableMapOf<String, Any>(
                    "status" to newStatus.code,
                    "actionTaken" to actionTaken.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (nextSyncState.isNotBlank()) {
                    reportUpdates["stockSyncState"] = nextSyncState
                }
                tx.update(reportRef, reportUpdates)
                null
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("DamageRepo", "Gagal memperbarui status laporan", e)
            Result.failure(e)
        }
    }

    suspend fun updateReportStatusWithAssetSync(
        reportId: String,
        newStatus: DamageReportStatus,
        actionTaken: String,
        updatedGood: Int? = null,
        updatedMinor: Int? = null,
        updatedHeavy: Int? = null,
        updatedLost: Int? = null
    ): Result<Unit> {
        return try {
            require(reportId.isNotBlank()) { "ID laporan tidak valid." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Sinkronisasi stok laporan kerusakan")
            val reportRef = reportsCollection.document(reportId)
            val shouldPotentiallySync = updatedGood != null && updatedMinor != null && updatedHeavy != null && updatedLost != null
            val preReport = if (shouldPotentiallySync) {
                reportRef.get().await().toObject(DamageReport::class.java)
                    ?: return Result.failure(IllegalStateException("Laporan kerusakan tidak ditemukan."))
            } else {
                null
            }
            val activeLoans = if (preReport != null && preReport.assetId.isNotBlank()) {
                loansCollection.whereEqualTo("labId", preReport.labId).get().await()
                    .toObjects(EquipmentLoan::class.java)
                    .filter { it.status in activeLoanStatuses }
            } else {
                emptyList()
            }

            db.runTransaction { tx ->
                val report = tx.get(reportRef).toObject(DamageReport::class.java)
                    ?: throw IllegalStateException("Laporan kerusakan tidak ditemukan.")
                val shouldSyncAsset = report.assetId.isNotBlank() &&
                    updatedGood != null && updatedMinor != null && updatedHeavy != null && updatedLost != null
                val assetRef = if (shouldSyncAsset) assetsCollection.document(report.assetId) else null
                val asset = assetRef?.let { tx.get(it).toObject(Asset::class.java) }
                val liveActiveLoans = if (assetRef != null && asset != null) {
                    activeLoans.mapNotNull { loan ->
                        if (loan.id.isBlank()) loan
                        else tx.get(loansCollection.document(loan.id)).toObject(EquipmentLoan::class.java)
                    }.filter { it.status in activeLoanStatuses }
                } else {
                    emptyList()
                }

                if (assetRef != null && asset != null) {
                    val loanedQty = asset.activeLoanedQuantity(liveActiveLoans)
                    val candidate = asset.copy(
                        goodCount = updatedGood!!.coerceAtLeast(0),
                        minorDamageCount = updatedMinor!!.coerceAtLeast(0),
                        heavyDamageCount = updatedHeavy!!.coerceAtLeast(0),
                        lostCount = updatedLost!!.coerceAtLeast(0),
                        totalStock = (updatedGood + updatedMinor + updatedHeavy + updatedLost).coerceAtLeast(0)
                    )
                    val usable = AssetStockPolicy.usableUnits(candidate)
                    if (usable < loanedQty) {
                        throw IllegalStateException("Stok siap pakai ($usable unit) lebih kecil dari yang sedang dipinjam ($loanedQty unit).")
                    }
                    val desiredAvail = (usable - loanedQty).coerceIn(0, usable)
                    val normalized = AssetStockPolicy.normalizeForSave(
                        asset = candidate.copy(availableStock = desiredAvail),
                        loanedQuantity = loanedQty
                    )

                    tx.update(
                        reportRef,
                        mapOf(
                            "status" to newStatus.code,
                            "actionTaken" to actionTaken.trim(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(
                        assetRef,
                        mapOf(
                            "condition" to normalized.summaryCondition,
                            "status" to normalized.resolvedStatus,
                            "totalStock" to normalized.totalStock,
                            "availableStock" to normalized.availableStock,
                            "goodCount" to normalized.goodCount,
                            "minorDamageCount" to normalized.minorDamageCount,
                            "heavyDamageCount" to normalized.heavyDamageCount,
                            "lostCount" to normalized.lostCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.update(
                        reportRef,
                        mapOf(
                            "status" to newStatus.code,
                            "actionTaken" to actionTaken.trim(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                null
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("DamageRepo", "Gagal memperbarui laporan & kondisi aset", e)
            Result.failure(e)
        }
    }

    suspend fun deleteReport(reportId: String): Result<Unit> {
        return try {
            require(reportId.isNotBlank()) { "ID laporan tidak valid." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Penghapusan laporan kerusakan")
            val reportRef = reportsCollection.document(reportId)
            val preReport = reportRef.get().await().toObject(DamageReport::class.java)
                ?: return Result.success(Unit)

            val shouldPotentiallyRestore = preReport.hasAutomaticStockSync &&
                preReport.stockSyncState == DamageReport.SYNC_APPLIED &&
                preReport.reportStatus != DamageReportStatus.RESOLVED &&
                preReport.reportStatus != DamageReportStatus.REJECTED

            val activeLoans = if (shouldPotentiallyRestore) {
                loansCollection.whereEqualTo("labId", preReport.labId).get().await()
                    .toObjects(EquipmentLoan::class.java)
                    .filter { it.status in activeLoanStatuses }
            } else {
                emptyList()
            }
            val candidateWorkstations = if (shouldPotentiallyRestore && preReport.targetUnitLabels.isNotEmpty()) {
                val targetLabels = preReport.targetUnitLabels.map { it.trim().uppercase() }.toSet()
                workstationsCollection
                    .whereEqualTo("labId", preReport.labId)
                    .whereEqualTo("assetId", preReport.assetId)
                    .get()
                    .await()
                    .toObjects(com.example.data.model.inventory.WorkstationUnit::class.java)
                    .filter { it.unitLabel.trim().uppercase() in targetLabels }
            } else {
                emptyList()
            }

            db.runTransaction { tx ->
                val report = tx.get(reportRef).toObject(DamageReport::class.java) ?: return@runTransaction null
                val reportedCond = report.effectiveReportedCondition
                val restoreCondition = reportedCond?.takeIf {
                    report.hasAutomaticStockSync &&
                        report.stockSyncState == DamageReport.SYNC_APPLIED &&
                        report.reportStatus != DamageReportStatus.RESOLVED &&
                        report.reportStatus != DamageReportStatus.REJECTED
                }

                val assetRef = if (restoreCondition != null) assetsCollection.document(report.assetId) else null
                val asset = assetRef?.let { tx.get(it).toObject(Asset::class.java) }
                val liveActiveLoans = if (restoreCondition != null && asset != null) {
                    activeLoans.mapNotNull { loan ->
                        if (loan.id.isBlank()) loan
                        else tx.get(loansCollection.document(loan.id)).toObject(EquipmentLoan::class.java)
                    }.filter { it.status in activeLoanStatuses }
                } else {
                    emptyList()
                }
                val wsPairs = if (restoreCondition != null) {
                    candidateWorkstations
                        .filter { it.id.isNotBlank() }
                        .mapNotNull { unit ->
                            val ref = workstationsCollection.document(unit.id)
                            tx.get(ref).toObject(com.example.data.model.inventory.WorkstationUnit::class.java)?.let { ref to it }
                        }
                } else {
                    emptyList()
                }

                if (restoreCondition != null) {
                    if (assetRef != null && asset != null) {
                        val loanedQty = asset.activeLoanedQuantity(liveActiveLoans)
                        val restoreRes = com.example.domain.inventory.AssetDamageSyncPolicy.restoreDamage(
                            asset = asset,
                            reportedCondition = restoreCondition,
                            affectedQuantity = report.affectedQuantity,
                            loanedQuantity = loanedQty,
                            restoreToOriginalSplit = true,
                            priorMinorDeducted = report.priorMinorDeducted
                        )
                        val normalized = restoreRes.normalizedAsset
                        tx.update(
                            assetRef,
                            mapOf(
                                "condition" to normalized.summaryCondition,
                                "status" to normalized.resolvedStatus,
                                "totalStock" to normalized.totalStock,
                                "availableStock" to normalized.availableStock,
                                "goodCount" to normalized.goodCount,
                                "minorDamageCount" to normalized.minorDamageCount,
                                "heavyDamageCount" to normalized.heavyDamageCount,
                                "lostCount" to normalized.lostCount,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                    wsPairs.forEach { (wsRef, unit) ->
                        if (unit.unitCondition == restoreCondition) {
                            val prior = report.priorUnitConditions[unit.unitLabel.trim().uppercase()]
                            val targetCondCode = com.example.data.model.inventory.AssetCondition
                                .fromCode(prior ?: com.example.data.model.inventory.AssetCondition.GOOD.code)
                                .code
                            tx.update(
                                wsRef,
                                mapOf(
                                    "condition" to targetCondCode,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                tx.delete(reportRef)
                null
            }.await()

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("DamageRepo", "Gagal menghapus laporan kerusakan", e)
            Result.failure(e)
        }
    }

    suspend fun clearDummyData(): Result<Int> {
        return try {
            val toDelete = mutableSetOf<com.google.firebase.firestore.DocumentReference>()
            val snapshot1 = try {
                reportsCollection.whereEqualTo("isDummyData", true).get(Source.SERVER).await()
            } catch (_: Exception) {
                reportsCollection.whereEqualTo("isDummyData", true).get().await()
            }
            for (doc in snapshot1.documents) {
                toDelete.add(doc.reference)
            }
            val snapshot2 = try {
                reportsCollection.whereEqualTo("reportedBy", "system-seed").get(Source.SERVER).await()
            } catch (_: Exception) {
                reportsCollection.whereEqualTo("reportedBy", "system-seed").get().await()
            }
            for (doc in snapshot2.documents) {
                toDelete.add(doc.reference)
            }

            if (toDelete.isNotEmpty()) {
                val batch = db.batch()
                for (ref in toDelete) {
                    batch.delete(ref)
                }
                batch.commit().await()
            }

            Result.success(toDelete.size)
        } catch (e: Exception) {
            Log.e("DamageRepo", "Gagal membersihkan laporan kerusakan dummy", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialReportsIfEmpty() {
        try {
            val snapshot = try {
                reportsCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }
            if (snapshot.isEmpty) {
                val sample = DamageReport(
                    labId = "TKJ2",
                    labName = "Lab TKJ 2",
                    assetName = "LAN Network Cable Tester",
                    reporterName = "Kepala Lab TIK",
                    description = "Indikator LED pin nomor 3 tidak menyala saat pengetesan kabel",
                    severity = DamageSeverity.MEDIUM.code,
                    status = DamageReportStatus.PENDING.code,
                    reportedBy = "system-seed",
                    isDummyData = true
                )
                val ref = reportsCollection.document()
                ref.set(
                    mapOf(
                        "labId" to sample.labId,
                        "labName" to sample.labName,
                        "assetId" to "",
                        "assetName" to sample.assetName,
                        "reporterName" to sample.reporterName,
                        "description" to sample.description,
                        "severity" to sample.severity,
                        "status" to sample.status,
                        "reportedBy" to sample.reportedBy,
                        "actionTaken" to "",
                        "isDummyData" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Log.d("DamageRepo", "Seeding laporan kerusakan berhasil.")
            }
        } catch (e: Exception) {
            Log.e("DamageRepo", "Gagal seed laporan kerusakan", e)
        }
    }

    suspend fun getReportsForReport(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): List<DamageReport> {
        return try {
            val cleanFilter = labIdFilter?.trim().orEmpty()
            val targetLabs: List<String>? = if (allowedLabIds != null) {
                val cleanAllowed = allowedLabIds.map { it.trim().uppercase() }.filter { it.isNotBlank() && it != "ALL" }.distinct()
                if (cleanAllowed.isEmpty()) return emptyList()
                if (cleanFilter.isNotBlank() && !cleanFilter.equals("ALL", ignoreCase = true)) {
                    val match = cleanAllowed.firstOrNull { it.equals(cleanFilter, ignoreCase = true) } ?: return emptyList()
                    listOf(match)
                } else {
                    cleanAllowed
                }
            } else if (cleanFilter.isNotBlank() && !cleanFilter.equals("ALL", ignoreCase = true)) {
                listOf(cleanFilter)
            } else {
                null
            }

            val raw = if (targetLabs == null) {
                reportsCollection.get().await().toObjects(DamageReport::class.java)
            } else {
                val acc = mutableListOf<DamageReport>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += reportsCollection.whereIn("labId", chunk).get().await().toObjects(DamageReport::class.java)
                }
                acc
            }
            com.example.domain.shared.HistoryDeduplicator.deduplicateReports(raw)
                .filter { !it.isDummyData }
        } catch (e: Exception) {
            Log.w("DamageRepo", "Gagal mengambil laporan kerusakan untuk dokumen resmi: ${e.message}")
            emptyList()
        }
    }
}
