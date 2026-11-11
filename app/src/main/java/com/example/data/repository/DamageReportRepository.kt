package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.DamageSeverity
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DamageReportRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val reportsCollection = db.collection("damage_reports")

    fun observeReports(labIdFilter: String? = null): Flow<List<DamageReport>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            reportsCollection
        } else {
            reportsCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(DamageReport::class.java).sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
    }

    suspend fun createReport(report: DamageReport): Result<String> {
        return try {
            val docRef = reportsCollection.document()
            val payload = mapOf(
                "labId" to report.labId,
                "labName" to report.labName,
                "assetId" to report.assetId,
                "assetName" to report.assetName,
                "reporterName" to report.reporterName,
                "description" to report.description,
                "severity" to report.severity,
                "status" to DamageReportStatus.PENDING.code,
                "reportedBy" to report.reportedBy,
                "actionTaken" to "",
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

    suspend fun seedInitialReportsIfEmpty() {
        try {
            val snapshot = reportsCollection.limit(1).get().await()
            if (snapshot.isEmpty) {
                val sample = DamageReport(
                    labId = "TKJ2",
                    labName = "Lab TKJ 2",
                    assetName = "LAN Network Cable Tester",
                    reporterName = "Kepala Lab TIK",
                    description = "Indikator LED pin nomor 3 tidak menyala saat pengetesan kabel",
                    severity = DamageSeverity.MEDIUM.code,
                    status = DamageReportStatus.PENDING.code,
                    reportedBy = "system-seed"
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
