package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.Asset
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.DamageSeverity
import com.example.data.model.EquipmentLoan
import com.example.data.model.LoanStatus
import com.example.domain.AssetStockPolicy
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DamageReportRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val reportsCollection = db.collection("damage_reports")
    private val assetsCollection = db.collection("assets")
    private val loansCollection = db.collection("equipment_loans")
    private val labsCollection = db.collection("labs")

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
                logTag = "DamageRepo"
            ).map { list ->
                com.example.domain.HistoryDeduplicator.deduplicateReports(list)
            }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            reportsCollection
        } else {
            reportsCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            com.example.domain.HistoryDeduplicator.deduplicateReports(
                snapshot.toObjects(DamageReport::class.java)
            )
        }
    }

    suspend fun createReport(report: DamageReport): Result<String> {
        return try {
            require(report.labId.isNotBlank()) { "Ruang Lab wajib dipilih." }
            require(report.description.trim().isNotBlank()) { "Deskripsi kerusakan wajib diisi." }
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, report.labId)

            val docRef = reportsCollection.document()
            val payload = mapOf(
                "labId" to report.labId,
                "labName" to report.labName,
                "majorId" to report.majorId.ifBlank { scopeMeta.majorId },
                "majorCode" to report.majorCode.ifBlank { scopeMeta.majorCode },
                "assetId" to report.assetId,
                "assetName" to report.assetName,
                "reporterName" to report.reporterName,
                "description" to report.description,
                "severity" to report.severity,
                "status" to DamageReportStatus.PENDING.code,
                "reportedBy" to report.reportedBy,
                "actionTaken" to "",
                "isDummyData" to report.isDummyData,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("DamageRepo", "Gagal mengirim laporan kerusakan", e)
            Result.failure(e)
        }
    }

    suspend fun updateReportStatus(reportId: String, newStatus: DamageReportStatus, actionTaken: String): Result<Unit> {
        return try {
            reportsCollection.document(reportId).update(
                mapOf(
                    "status" to newStatus.code,
                    "actionTaken" to actionTaken,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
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
            val reportRef = reportsCollection.document(reportId)
            val shouldPotentiallySync = updatedGood != null && updatedMinor != null && updatedHeavy != null && updatedLost != null
            val preReport = if (shouldPotentiallySync) {
                reportRef.get().await().toObject(DamageReport::class.java)
                    ?: return Result.failure(IllegalStateException("Laporan kerusakan tidak ditemukan."))
            } else {
                null
            }
            val activeStatuses = setOf(
                LoanStatus.BORROWED.code,
                LoanStatus.OVERDUE.code,
                LoanStatus.PARTIALLY_RETURNED.code
            )
            val activeLoans = if (preReport != null && preReport.assetId.isNotBlank()) {
                loansCollection.whereEqualTo("labId", preReport.labId).get().await()
                    .toObjects(EquipmentLoan::class.java)
                    .filter { it.status in activeStatuses }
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

                if (assetRef != null && asset != null) {
                    val loanedQty = asset.activeLoanedQuantity(activeLoans)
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
            reportsCollection.document(reportId).delete().await()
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
}
