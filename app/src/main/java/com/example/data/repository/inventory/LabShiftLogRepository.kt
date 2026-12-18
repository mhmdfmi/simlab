package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.ShiftPeriod
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

class LabShiftLogRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val collection = db.collection("lab_shift_logs")

    fun observeShiftLogs(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): Flow<List<LabShiftLog>> {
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
                collection = collection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(LabShiftLog::class.java) },
                logTag = "ShiftLogRepo"
            ).map { list ->
                list.distinctBy { it.id }.sortedWith(
                    compareByDescending<LabShiftLog> { it.dateString }
                        .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                )
            }.catch { emit(emptyList()) }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            collection
        } else {
            collection.whereEqualTo("labId", labIdFilter)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(LabShiftLog::class.java)
                    .distinctBy { it.id }
                    .sortedWith(
                        compareByDescending<LabShiftLog> { it.dateString }
                            .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    )
            }
            .catch { error ->
                Log.w("ShiftLogRepo", "Failed observing shift logs: ${error.message}")
                emit(emptyList())
            }
    }

    suspend fun saveShiftLog(log: LabShiftLog): Result<String> {
        return try {
            require(log.labId.isNotBlank()) { "Ruang Lab wajib dipilih." }
            require(log.dateString.trim().isNotBlank()) { "Tanggal log wajib diisi." }
            require(log.summaryNotes.trim().isNotBlank()) { "Catatan ringkasan shift wajib diisi." }

            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, log.labId)
            val normalized = log.copy(
                shiftPeriod = ShiftPeriod.fromCode(log.shiftPeriod).code,
                majorId = log.majorId.ifBlank { scopeMeta.majorId },
                majorCode = log.majorCode.ifBlank { scopeMeta.majorCode },
                summaryNotes = log.summaryNotes.trim(),
                handoverNotes = log.handoverNotes.trim()
            )

            if (normalized.id.isBlank()) {
                val ref = collection.document()
                FirestoreProvider.awaitOnlineOrQueued(
                    ref.set(
                        normalized.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp())
                    )
                )
                Result.success(ref.id)
            } else {
                val updates = normalized.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp()).toMutableMap()
                updates.remove("createdAt")
                FirestoreProvider.awaitOnlineOrQueued(
                    collection.document(normalized.id).set(updates, SetOptions.merge())
                )
                Result.success(normalized.id)
            }
        } catch (e: Exception) {
            Log.e("ShiftLogRepo", "Failed saving shift log", e)
            Result.failure(e)
        }
    }

    suspend fun deleteShiftLog(logId: String): Result<Unit> {
        return try {
            require(logId.isNotBlank()) { "ID log shift tidak valid." }
            FirestoreProvider.awaitOnlineOrQueued(collection.document(logId).delete())
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ShiftLogRepo", "Failed deleting shift log", e)
            Result.failure(e)
        }
    }

    suspend fun getShiftLogsForReport(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): List<LabShiftLog> {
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
                collection.get().await().toObjects(LabShiftLog::class.java)
            } else {
                val acc = mutableListOf<LabShiftLog>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += collection.whereIn("labId", chunk).get().await().toObjects(LabShiftLog::class.java)
                }
                acc
            }
            raw.distinctBy { it.id }.sortedWith(
                compareByDescending<LabShiftLog> { it.dateString }
                    .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
            )
        } catch (e: Exception) {
            Log.w("ShiftLogRepo", "Gagal mengambil data shift log untuk laporan: ${e.message}")
            emptyList()
        }
    }
}
