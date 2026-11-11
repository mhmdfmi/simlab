package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.AuditLog
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class AuditRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val auditCollection = db.collection("audit_logs")

    fun observeAuditLogs(labIdFilter: String? = null): Flow<List<AuditLog>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            auditCollection
        } else {
            auditCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(AuditLog::class.java).sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
    }

    suspend fun logActivity(
        actorId: String,
        actorName: String,
        actorRole: String,
        action: String,
        entityType: String,
        entityId: String,
        labId: String,
        details: String
    ) {
        try {
            val docRef = auditCollection.document()
            val payload = mapOf(
                "actorId" to actorId,
                "actorName" to actorName,
                "actorRole" to actorRole,
                "action" to action,
                "entityType" to entityType,
                "entityId" to entityId,
                "labId" to labId,
                "details" to details,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
        } catch (e: Exception) {
            Log.e("AuditRepo", "Gagal menyimpan log audit", e)
        }
    }

    suspend fun seedInitialAuditIfEmpty() {
        try {
            val snapshot = auditCollection.limit(1).get().await()
            if (snapshot.isEmpty) {
                val seedLogs = listOf(
                    AuditLog(
                        actorName = "Creator Web",
                        actorRole = "creator_web",
                        action = "SYSTEM_INITIALIZED",
                        entityType = "LAB",
                        labId = "TKJ1",
                        details = "Inisialisasi sistem SIMLAB TKJ dan master data 5 laboratorium"
                    ),
                    AuditLog(
                        actorName = "Kaprog",
                        actorRole = "kaprog",
                        action = "APPROVE_BOOKING",
                        entityType = "LAB_BOOKING",
                        labId = "TKJ1",
                        details = "Menyetujui peminjaman Lab TKJ 1 untuk praktikum Firewall Kelas XII TKJ 1"
                    ),
                    AuditLog(
                        actorName = "Staf 1",
                        actorRole = "staf_lab",
                        action = "LOAN_EQUIPMENT",
                        entityType = "EQUIPMENT_LOAN",
                        labId = "TKJ1",
                        details = "Mencatat peminjaman alat Crimping Tool dan LAN Tester atas nama Muhammad Rizky"
                    )
                )
                val batch = db.batch()
                for (log in seedLogs) {
                    val ref = auditCollection.document()
                    batch.set(ref, mapOf(
                        "actorId" to "system-seed",
                        "actorName" to log.actorName,
                        "actorRole" to log.actorRole,
                        "action" to log.action,
                        "entityType" to log.entityType,
                        "entityId" to "",
                        "labId" to log.labId,
                        "details" to log.details,
                        "createdAt" to FieldValue.serverTimestamp()
                    ))
                }
                batch.commit().await()
                Log.d("AuditRepo", "Seeding audit logs berhasil.")
            }
        } catch (e: Exception) {
            Log.e("AuditRepo", "Gagal seed audit logs", e)
        }
    }
}
