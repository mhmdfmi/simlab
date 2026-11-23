package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.AuditLog
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class AuditRepository(
    private val db: FirebaseFirestore,
    context: Context? = null
) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context), context.applicationContext)

    private val auditCollection = db.collection("audit_logs")
    private val labNotificationRepository by lazy { LabNotificationRepository(db, context?.applicationContext) }
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun observeAuditLogs(
        labIdFilter: String? = null,
        actorIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): Flow<List<AuditLog>> {
        if (!actorIdFilter.isNullOrBlank()) {
            return auditCollection.whereEqualTo("actorId", actorIdFilter).snapshots().map { snapshot ->
                val logs = snapshot.toObjects(AuditLog::class.java)
                val filtered = logs.filter { log ->
                    val matchesSelected = labIdFilter.isNullOrBlank() || labIdFilter == "ALL" ||
                        log.labId == labIdFilter || log.labId == "ALL"
                    val matchesScope = allowedLabIds == null || log.labId == "ALL" || log.labId in allowedLabIds
                    matchesSelected && matchesScope
                }
                com.example.domain.HistoryDeduplicator.deduplicateAuditLogs(filtered)
            }
        }

        if (allowedLabIds != null) {
            val cleanAllowed = (allowedLabIds.filter { it.isNotBlank() && it != "ALL" } + "ALL").distinct()
            val targetLabs = if (!labIdFilter.isNullOrBlank() && labIdFilter != "ALL") {
                if (labIdFilter !in cleanAllowed) return kotlinx.coroutines.flow.flowOf(emptyList())
                listOf(labIdFilter, "ALL").distinct()
            } else {
                cleanAllowed
            }
            return FirestoreQueryUtils.observeChunkedLabField(
                collection = auditCollection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(AuditLog::class.java) },
                logTag = "AuditRepo"
            ).map { list ->
                com.example.domain.HistoryDeduplicator.deduplicateAuditLogs(list)
            }
        }

        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            auditCollection
        } else {
            auditCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            com.example.domain.HistoryDeduplicator.deduplicateAuditLogs(
                snapshot.toObjects(AuditLog::class.java)
            )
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
        details: String,
        majorId: String = "",
        majorCode: String = ""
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
                "majorId" to majorId,
                "majorCode" to majorCode,
                "details" to details,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            backgroundScope.launch {
                labNotificationRepository.publishFromAudit(
                    actorId = actorId,
                    actorName = actorName,
                    actorRole = actorRole,
                    rawAction = action,
                    entityType = entityType,
                    entityId = entityId,
                    labId = labId,
                    details = details,
                    majorId = majorId,
                    majorCode = majorCode
                )
            }
        } catch (e: Exception) {
            Log.e("AuditRepo", "Gagal menyimpan log audit", e)
        }
    }

    suspend fun clearDummySeedLogs(): Result<Int> {
        return try {
            val snapshot = try {
                auditCollection.whereEqualTo("actorId", "system-seed").get(Source.SERVER).await()
            } catch (_: Exception) {
                auditCollection.whereEqualTo("actorId", "system-seed").get().await()
            }
            if (!snapshot.isEmpty) {
                val batch = db.batch()
                for (doc in snapshot.documents) {
                    batch.delete(doc.reference)
                }
                batch.commit().await()
            }
            Result.success(snapshot.size())
        } catch (e: Exception) {
            Log.e("AuditRepo", "Gagal membersihkan audit log dummy", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialAuditIfEmpty() {
        try {
            val snapshot = try {
                auditCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }
            if (snapshot.isEmpty) {
                val seedLogs = listOf(
                    AuditLog(
                        actorName = "Creator Web",
                        actorRole = "creator_web",
                        action = "SYSTEM_INITIALIZED",
                        entityType = "LAB",
                        labId = "TKJ1",
                        majorId = "major_tkj",
                        majorCode = "TKJ",
                        details = "Inisialisasi sistem SIMLAB Multi-Jurusan dan master data laboratorium awal"
                    ),
                    AuditLog(
                        actorName = "Kaprog TKJ",
                        actorRole = "kaprog",
                        action = "APPROVE_BOOKING",
                        entityType = "LAB_BOOKING",
                        labId = "TKJ1",
                        majorId = "major_tkj",
                        majorCode = "TKJ",
                        details = "Menyetujui jadwal Lab TKJ 1 untuk praktikum Firewall Kelas XII TKJ 1"
                    ),
                    AuditLog(
                        actorName = "Staf 1",
                        actorRole = "staf_lab",
                        action = "LOAN_EQUIPMENT",
                        entityType = "EQUIPMENT_LOAN",
                        labId = "TKJ1",
                        majorId = "major_tkj",
                        majorCode = "TKJ",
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
                        "majorId" to log.majorId,
                        "majorCode" to log.majorCode,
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
