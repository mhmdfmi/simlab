package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceScope
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.WorkstationUnit
import com.example.domain.inventory.AssetStockPolicy
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

data class MaintenanceCompletionAssetSync(
    val goodCount: Int,
    val minorDamageCount: Int,
    val heavyDamageCount: Int,
    val lostCount: Int,
    val notesUpdate: String? = null
)

class MaintenanceRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val tasksCollection = db.collection("maintenance_tasks")
    private val assetsCollection = db.collection("assets")
    private val loansCollection = db.collection("equipment_loans")
    private val workstationsCollection = db.collection("asset_workstations")

    fun observeTasks(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        limit: Long = DEFAULT_TASKS_LIMIT
    ): Flow<List<MaintenanceTask>> {
        val safeLimit = limit.coerceAtLeast(1L)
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
                collection = tasksCollection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(MaintenanceTask::class.java) },
                logTag = "MaintenanceRepo",
                orderByDescField = "scheduledAtMs",
                limitPerChunk = safeLimit
            ).map { list ->
                list.distinctBy { it.id }
                    .sortedWith(
                        compareBy<MaintenanceTask> { it.status == MaintenanceStatus.COMPLETED.code }
                            .thenBy { it.scheduledAtMs }
                    )
                    .take(safeLimit.toInt())
            }
        }

        val query: Query = (
            if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
                tasksCollection
            } else {
                tasksCollection.whereEqualTo("labId", labIdFilter)
            }
            )
            .orderBy("scheduledAtMs", Query.Direction.DESCENDING)
            .limit(safeLimit)

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(MaintenanceTask::class.java)
                .distinctBy { it.id }
                .sortedWith(
                    compareBy<MaintenanceTask> { it.status == MaintenanceStatus.COMPLETED.code }
                        .thenBy { it.scheduledAtMs }
                )
        }.safeFirestoreList("MaintenanceRepo")
    }

    suspend fun createTask(task: MaintenanceTask): Result<String> {
        return try {
            require(task.labId.isNotBlank()) { "Ruang Lab wajib dipilih." }
            require(task.title.trim().isNotBlank()) { "Judul tugas maintenance wajib diisi." }
            require(task.scheduledAtMs > 0L) { "Tanggal jadwal maintenance wajib ditentukan." }
            val scope = task.scope
            val cleanLabels = task.targetUnitLabels
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
            if (scope != MaintenanceScope.LAB_WIDE) {
                require(task.assetId.isNotBlank() || task.assetName.isNotBlank()) {
                    "Pilih aset target maintenance terlebih dahulu."
                }
            }
            if (scope == MaintenanceScope.SPECIFIC_UNITS) {
                require(cleanLabels.isNotEmpty()) {
                    "Pilih minimal 1 label unit / PC untuk maintenance per-unit."
                }
            }

            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, task.labId)
            val docRef = tasksCollection.document()
            val payload = mapOf(
                "labId" to task.labId,
                "labName" to task.labName.ifBlank { "Lab ${task.labId}" },
                "majorId" to task.majorId.ifBlank { scopeMeta.majorId },
                "majorCode" to task.majorCode.ifBlank { scopeMeta.majorCode },
                "assetId" to if (scope == MaintenanceScope.LAB_WIDE) "" else task.assetId,
                "assetCode" to if (scope == MaintenanceScope.LAB_WIDE) "" else task.assetCode.trim(),
                "assetName" to if (scope == MaintenanceScope.LAB_WIDE) "" else task.assetName.trim(),
                "scopeType" to scope.code,
                "targetUnitLabels" to if (scope == MaintenanceScope.SPECIFIC_UNITS) cleanLabels else emptyList<String>(),
                "title" to task.title.trim(),
                "taskType" to task.taskType,
                "intervalDays" to task.intervalDays.coerceAtLeast(0),
                "recurring" to (task.recurring && task.intervalDays > 0),
                "scheduledAtMs" to task.scheduledAtMs,
                "completedAtMs" to 0L,
                "status" to MaintenanceStatus.SCHEDULED.code,
                "technicianNotes" to task.technicianNotes.trim(),
                "applyConditionToAsset" to task.applyConditionToAsset,
                "createdBy" to task.createdBy,
                "createdByName" to task.createdByName.trim(),
                "completedBy" to "",
                "completedByName" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            FirestoreProvider.awaitOnlineOrQueued(docRef.set(payload))
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("MaintenanceRepo", "Gagal membuat jadwal maintenance", e)
            Result.failure(e)
        }
    }

    suspend fun updateTask(task: MaintenanceTask): Result<Unit> {
        return try {
            require(task.id.isNotBlank()) { "ID tugas maintenance tidak valid." }
            require(task.labId.isNotBlank()) { "Ruang Lab wajib dipilih." }
            require(task.title.trim().isNotBlank()) { "Judul tugas wajib diisi." }
            val scope = task.scope
            val cleanLabels = task.targetUnitLabels.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (scope == MaintenanceScope.SPECIFIC_UNITS) {
                require(cleanLabels.isNotEmpty()) {
                    "Pilih minimal 1 label unit / PC untuk maintenance per-unit."
                }
            }
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, task.labId)
            val updates = mapOf(
                "labId" to task.labId,
                "labName" to task.labName.ifBlank { "Lab ${task.labId}" },
                "majorId" to task.majorId.ifBlank { scopeMeta.majorId },
                "majorCode" to task.majorCode.ifBlank { scopeMeta.majorCode },
                "assetId" to if (scope == MaintenanceScope.LAB_WIDE) "" else task.assetId,
                "assetCode" to if (scope == MaintenanceScope.LAB_WIDE) "" else task.assetCode.trim(),
                "assetName" to if (scope == MaintenanceScope.LAB_WIDE) "" else task.assetName.trim(),
                "scopeType" to scope.code,
                "targetUnitLabels" to if (scope == MaintenanceScope.SPECIFIC_UNITS) cleanLabels else emptyList<String>(),
                "title" to task.title.trim(),
                "taskType" to task.taskType,
                "intervalDays" to task.intervalDays.coerceAtLeast(0),
                "recurring" to (task.recurring && task.intervalDays > 0),
                "scheduledAtMs" to task.scheduledAtMs,
                "technicianNotes" to task.technicianNotes.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            FirestoreProvider.awaitOnlineOrQueued(tasksCollection.document(task.id).set(updates, SetOptions.merge()))
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("MaintenanceRepo", "Gagal memperbarui jadwal maintenance", e)
            Result.failure(e)
        }
    }

    suspend fun completeTask(
        taskId: String,
        technicianNotes: String,
        completedByUid: String,
        completedByName: String,
        assetSync: MaintenanceCompletionAssetSync? = null,
        scheduleNextCycle: Boolean = true
    ): Result<String?> {
        return try {
            require(taskId.isNotBlank()) { "ID tugas tidak valid." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Penyelesaian tugas perawatan")
            val taskRef = tasksCollection.document(taskId)
            val preTask = taskRef.get().await().toObject(MaintenanceTask::class.java)
                ?: return Result.failure(IllegalStateException("Jadwal maintenance tidak ditemukan."))

            val activeStatuses = setOf(
                LoanStatus.BORROWED.code,
                LoanStatus.OVERDUE.code,
                LoanStatus.PARTIALLY_RETURNED.code
            )
            val activeLoans = if (assetSync != null && preTask.assetId.isNotBlank()) {
                FirestoreQueryUtils.fetchActiveLoansForLab(
                    db = db,
                    labId = preTask.labId,
                    activeStatusCodes = activeStatuses,
                    logTag = "MaintenanceRepo"
                )
            } else {
                emptyList()
            }

            val matchingWorkstations = if (preTask.assetId.isNotBlank() &&
                (preTask.scope == MaintenanceScope.ALL_UNITS || preTask.scope == MaintenanceScope.SPECIFIC_UNITS)
            ) {
                val allAssetUnits = workstationsCollection
                    .whereEqualTo("labId", preTask.labId)
                    .whereEqualTo("assetId", preTask.assetId)
                    .get()
                    .await()
                    .toObjects(WorkstationUnit::class.java)
                if (preTask.scope == MaintenanceScope.ALL_UNITS) {
                    allAssetUnits
                } else {
                    val targetLabels = preTask.targetUnitLabels.map { it.trim().uppercase() }.toSet()
                    allAssetUnits.filter { it.unitLabel.trim().uppercase() in targetLabels }
                }
            } else {
                emptyList()
            }

            var createdNextTaskId: String? = null
            val nowMs = System.currentTimeMillis()

            db.runTransaction { tx ->
                // All reads MUST precede all writes in Firestore transactions
                val task = tx.get(taskRef).toObject(MaintenanceTask::class.java)
                    ?: throw IllegalStateException("Tugas maintenance tidak ditemukan.")
                if (task.status == MaintenanceStatus.COMPLETED.code) {
                    throw IllegalStateException("Tugas maintenance ini sudah ditandai selesai.")
                }

                val assetRef = if (assetSync != null && task.assetId.isNotBlank()) {
                    assetsCollection.document(task.assetId)
                } else null
                val asset = assetRef?.let { tx.get(it).toObject(Asset::class.java) }
                val existingWorkstationRefs = matchingWorkstations
                    .filter { it.id.isNotBlank() }
                    .mapNotNull { unit ->
                        val ref = workstationsCollection.document(unit.id)
                        if (tx.get(ref).exists()) ref else null
                    }

                if (assetRef != null && asset != null && assetSync != null) {
                    val loanedQty = asset.activeLoanedQuantity(activeLoans)
                    val newTotal = assetSync.goodCount + assetSync.minorDamageCount + assetSync.heavyDamageCount + assetSync.lostCount
                    val candidate = asset.copy(
                        goodCount = assetSync.goodCount,
                        minorDamageCount = assetSync.minorDamageCount,
                        heavyDamageCount = assetSync.heavyDamageCount,
                        lostCount = assetSync.lostCount,
                        totalStock = newTotal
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
                    val assetUpdates = mutableMapOf<String, Any>(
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
                    if (!assetSync.notesUpdate.isNullOrBlank()) {
                        assetUpdates["notes"] = assetSync.notesUpdate.trim()
                    }
                    tx.update(assetRef, assetUpdates)
                }

                existingWorkstationRefs.forEach { wsRef ->
                    tx.update(
                        wsRef,
                        mapOf(
                            "lastMaintenanceAtMs" to nowMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                tx.update(
                    taskRef,
                    mapOf(
                        "status" to MaintenanceStatus.COMPLETED.code,
                        "completedAtMs" to nowMs,
                        "completedBy" to completedByUid,
                        "completedByName" to completedByName.trim().ifBlank { "Teknisi Lab" },
                        "technicianNotes" to technicianNotes.trim(),
                        "applyConditionToAsset" to (assetSync != null),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (scheduleNextCycle && task.recurring && task.intervalDays > 0) {
                    val nextRef = tasksCollection.document()
                    val baseAnchor = maxOf(nowMs, task.scheduledAtMs)
                    val nextScheduledMs = baseAnchor + TimeUnit.DAYS.toMillis(task.intervalDays.toLong())
                    tx.set(
                        nextRef,
                        mapOf(
                            "labId" to task.labId,
                            "labName" to task.labName,
                            "majorId" to task.majorId,
                            "majorCode" to task.majorCode,
                            "assetId" to task.assetId,
                            "assetCode" to task.assetCode,
                            "assetName" to task.assetName,
                            "scopeType" to task.scopeType,
                            "targetUnitLabels" to task.targetUnitLabels,
                            "title" to task.title,
                            "taskType" to task.taskType,
                            "intervalDays" to task.intervalDays,
                            "recurring" to true,
                            "scheduledAtMs" to nextScheduledMs,
                            "completedAtMs" to 0L,
                            "status" to MaintenanceStatus.SCHEDULED.code,
                            "technicianNotes" to "",
                            "applyConditionToAsset" to false,
                            "createdBy" to completedByUid,
                            "createdByName" to completedByName.trim().ifBlank { "Sistem Berkala" },
                            "completedBy" to "",
                            "completedByName" to "",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    createdNextTaskId = nextRef.id
                }
                null
            }.await()

            Result.success(createdNextTaskId)
        } catch (e: Exception) {
            Log.e("MaintenanceRepo", "Gagal menyelesaikan jadwal maintenance", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTask(taskId: String): Result<Unit> {
        return try {
            require(taskId.isNotBlank()) { "ID tugas tidak valid." }
            FirestoreProvider.awaitOnlineOrQueued(tasksCollection.document(taskId).delete())
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("MaintenanceRepo", "Gagal menghapus jadwal maintenance", e)
            Result.failure(e)
        }
    }

    suspend fun getTasksForReport(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): List<MaintenanceTask> {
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
                tasksCollection.get().await().toObjects(MaintenanceTask::class.java)
            } else {
                val acc = mutableListOf<MaintenanceTask>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += tasksCollection.whereIn("labId", chunk).get().await().toObjects(MaintenanceTask::class.java)
                }
                acc
            }
            raw.distinctBy { it.id }
                .sortedWith(
                    compareBy<MaintenanceTask> { it.scheduledAtMs }
                        .thenBy { it.completedAtMs }
                )
        } catch (e: Exception) {
            Log.w("MaintenanceRepo", "Gagal mengambil data maintenance untuk laporan: ${e.message}")
            emptyList()
        }
    }

    companion object {
        const val DEFAULT_TASKS_LIMIT = 200L
    }
}
