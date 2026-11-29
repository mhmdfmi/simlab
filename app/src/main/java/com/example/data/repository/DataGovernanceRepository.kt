package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.BookingStatus
import com.example.data.model.BorrowerType
import com.example.data.model.LabBooking
import com.example.data.model.MaintenanceStatus
import com.example.domain.BackupSerializer
import com.example.domain.DataHealthFixAction
import com.example.domain.DataHealthIssue
import com.example.domain.ParsedImportAssetRow
import com.example.domain.ParsedImportScheduleRow
import com.example.domain.SimlabBackupBundle
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

enum class BackupRestoreMode {
    MERGE_SAFE,
    OVERWRITE_RECORDS
}

data class RestoreExecutionSummary(
    val restoredCount: Int,
    val skippedCount: Int
)

class DataGovernanceRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    suspend fun applyHealthFix(issue: DataHealthIssue): Result<Unit> {
        val action = issue.fixAction ?: return Result.success(Unit)
        return applyHealthFixes(listOf(action)).map { Unit }
    }

    suspend fun applyHealthFixes(actions: List<DataHealthFixAction>): Result<Int> {
        return try {
            if (actions.isEmpty()) return Result.success(0)
            var applied = 0
            actions.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { action ->
                    when (action) {
                        is DataHealthFixAction.NormalizeAsset -> {
                            val ref = db.collection("assets").document(action.assetId)
                            val updates = mutableMapOf<String, Any>(
                                "goodCount" to action.targetGood,
                                "minorDamageCount" to action.targetMinor,
                                "heavyDamageCount" to action.targetHeavy,
                                "lostCount" to action.targetLost,
                                "totalStock" to action.targetTotal,
                                "availableStock" to action.targetAvailable,
                                "condition" to action.targetCondition,
                                "status" to action.targetStatus,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            if (action.targetMajorId.isNotBlank()) updates["majorId"] = action.targetMajorId
                            if (action.targetMajorCode.isNotBlank()) updates["majorCode"] = action.targetMajorCode
                            batch.update(ref, updates)
                            applied++
                        }
                        is DataHealthFixAction.MarkMaintenanceOverdue -> {
                            val ref = db.collection("maintenance_tasks").document(action.taskId)
                            batch.update(
                                ref,
                                mapOf(
                                    "status" to MaintenanceStatus.OVERDUE.code,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            applied++
                        }
                        is DataHealthFixAction.SyncWorkstationsToAsset -> {
                            val ref = db.collection("assets").document(action.assetId)
                            batch.update(
                                ref,
                                mapOf(
                                    "goodCount" to action.targetGood,
                                    "minorDamageCount" to action.targetMinor,
                                    "heavyDamageCount" to action.targetHeavy,
                                    "lostCount" to action.targetLost,
                                    "totalStock" to action.targetTotal,
                                    "availableStock" to action.targetAvailable,
                                    "condition" to action.targetCondition,
                                    "status" to action.targetStatus,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            applied++
                        }
                    }
                }
                batch.commit().await()
            }
            Result.success(applied)
        } catch (e: Exception) {
            Log.e("DataGovRepo", "Failed applying data health fixes", e)
            Result.failure(e)
        }
    }

    suspend fun importAssets(
        rows: List<ParsedImportAssetRow>,
        actorId: String
    ): Result<Int> {
        return try {
            if (rows.isEmpty()) return Result.success(0)
            var count = 0
            rows.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val ref = db.collection("assets").document()
                    batch.set(
                        ref,
                        mapOf(
                            "labId" to row.labId,
                            "majorId" to row.majorId,
                            "majorCode" to row.majorCode,
                            "categoryId" to "",
                            "categoryName" to row.categoryName,
                            "code" to row.code,
                            "name" to row.name,
                            "brand" to row.brand,
                            "model" to row.model,
                            "condition" to row.condition,
                            "status" to row.status,
                            "totalStock" to row.totalStock,
                            "availableStock" to row.availableStock,
                            "goodCount" to row.goodCount,
                            "minorDamageCount" to row.minorDamageCount,
                            "heavyDamageCount" to row.heavyDamageCount,
                            "lostCount" to row.lostCount,
                            "notes" to row.notes,
                            "isDummyData" to false,
                            "createdBy" to actorId,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: Exception) {
            Log.e("DataGovRepo", "Failed bulk importing assets", e)
            Result.failure(e)
        }
    }

    suspend fun importSchedules(
        rows: List<ParsedImportScheduleRow>,
        actorId: String,
        actorName: String
    ): Result<Int> {
        return try {
            if (rows.isEmpty()) return Result.success(0)
            var count = 0
            rows.chunked(300).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { row ->
                    val ref = db.collection("lab_bookings").document()
                    batch.set(
                        ref,
                        mapOf(
                            "labId" to row.labId,
                            "labName" to row.labName,
                            "majorId" to row.majorId,
                            "majorCode" to row.majorCode,
                            "scopeType" to LabBooking.SCOPE_LAB,
                            "borrowerType" to BorrowerType.TEACHER.code,
                            "borrowerName" to row.teacherName,
                            "borrowerClass" to row.className,
                            "purpose" to row.purpose,
                            "bookingType" to "KBM_TETAP",
                            "dayOfWeek" to row.dayOfWeek,
                            "dateString" to row.dateString,
                            "lessonHour" to row.lessonHour,
                            "subjectName" to row.subjectName,
                            "teacherName" to row.teacherName,
                            "isRecurringKBM" to true,
                            "isFullDay" to false,
                            "status" to BookingStatus.APPROVED.code,
                            "createdBy" to actorId,
                            "createdByName" to actorName.ifBlank { "Creator Web" },
                            "decidedBy" to actorId,
                            "decidedByName" to actorName.ifBlank { "Creator Web" },
                            "isDummyData" to false,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    count++
                }
                batch.commit().await()
            }
            Result.success(count)
        } catch (e: Exception) {
            Log.e("DataGovRepo", "Failed bulk importing schedules", e)
            Result.failure(e)
        }
    }

    suspend fun restoreFromBackup(
        bundle: SimlabBackupBundle,
        mode: BackupRestoreMode
    ): Result<RestoreExecutionSummary> {
        return try {
            val operations = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            fun enqueue(col: String, rawId: String, payload: Map<String, Any>) {
                val docId = rawId.trim().takeIf { it.isNotBlank() && !it.contains("/") } ?: return
                operations.add(db.collection(col).document(docId) to payload)
            }

            bundle.majors.forEach { m ->
                enqueue("school_majors", m.id, mapOf("code" to m.code, "name" to m.name, "description" to m.description, "updatedAt" to FieldValue.serverTimestamp()))
            }
            bundle.labs.forEach { l ->
                enqueue("labs", l.id.ifBlank { l.code }, mapOf(
                    "code" to l.code, "name" to l.name, "majorId" to l.majorId, "majorCode" to l.majorCode,
                    "isSharedRoom" to l.isSharedRoom, "capacity" to l.capacity, "location" to l.location,
                    "isActive" to l.isActive, "picName" to l.picName, "picUserId" to l.picUserId,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            bundle.categories.forEach { c ->
                enqueue("asset_categories", c.id, mapOf("name" to c.name, "description" to c.description, "updatedAt" to FieldValue.serverTimestamp()))
            }
            bundle.assets.forEach { a ->
                enqueue("assets", a.id, mapOf(
                    "labId" to a.labId, "majorId" to a.majorId, "majorCode" to a.majorCode,
                    "categoryId" to a.categoryId, "categoryName" to a.categoryName,
                    "code" to a.code, "name" to a.name, "brand" to a.brand, "model" to a.model,
                    "condition" to a.condition, "status" to a.status, "totalStock" to a.totalStock,
                    "availableStock" to a.availableStock, "goodCount" to a.goodCount,
                    "minorDamageCount" to a.minorDamageCount, "heavyDamageCount" to a.heavyDamageCount,
                    "lostCount" to a.lostCount, "notes" to a.notes, "createdBy" to a.createdBy,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            bundle.workstations.forEach { w ->
                enqueue("asset_workstations", w.id, mapOf(
                    "assetId" to w.assetId, "assetCode" to w.assetCode, "assetName" to w.assetName,
                    "labId" to w.labId, "majorId" to w.majorId, "majorCode" to w.majorCode,
                    "unitLabel" to w.unitLabel, "serialNumber" to w.serialNumber, "specsSummary" to w.specsSummary,
                    "condition" to w.condition, "notes" to w.notes, "lastMaintenanceAtMs" to w.lastMaintenanceAtMs,
                    "createdBy" to w.createdBy, "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            bundle.consumables.forEach { c ->
                enqueue("consumables", c.id, mapOf(
                    "labId" to c.labId, "majorId" to c.majorId, "majorCode" to c.majorCode,
                    "code" to c.code, "name" to c.name, "category" to c.category, "unit" to c.unit,
                    "currentStock" to c.currentStock, "minStock" to c.minStock, "notes" to c.notes,
                    "createdBy" to c.createdBy, "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            bundle.bookings.forEach { b ->
                val map = mutableMapOf<String, Any>(
                    "labId" to b.labId, "labName" to b.labName, "majorId" to b.majorId, "majorCode" to b.majorCode,
                    "scopeType" to b.scopeType, "borrowerType" to b.borrowerType, "borrowerName" to b.borrowerName,
                    "borrowerClass" to b.borrowerClass, "purpose" to b.purpose, "bookingType" to b.bookingType,
                    "dayOfWeek" to b.dayOfWeek, "dateString" to b.dateString, "lessonHour" to b.lessonHour,
                    "subjectName" to b.subjectName, "teacherName" to b.teacherName, "isRecurringKBM" to b.isRecurringKBM,
                    "isFullDay" to b.isFullDay, "status" to b.status, "createdBy" to b.createdBy,
                    "createdByName" to b.createdByName, "updatedAt" to FieldValue.serverTimestamp()
                )
                BackupSerializer.millisToTimestamp(b.startTimeMs)?.let { map["startTime"] = it }
                BackupSerializer.millisToTimestamp(b.endTimeMs)?.let { map["endTime"] = it }
                enqueue("lab_bookings", b.id, map)
            }
            bundle.maintenanceTasks.forEach { m ->
                enqueue("maintenance_tasks", m.id, mapOf(
                    "labId" to m.labId, "labName" to m.labName, "majorId" to m.majorId, "majorCode" to m.majorCode,
                    "assetId" to m.assetId, "assetCode" to m.assetCode, "assetName" to m.assetName,
                    "scopeType" to m.scopeType, "targetUnitLabels" to m.targetUnitLabels, "title" to m.title,
                    "taskType" to m.taskType, "intervalDays" to m.intervalDays, "recurring" to m.recurring,
                    "scheduledAtMs" to m.scheduledAtMs, "completedAtMs" to m.completedAtMs,
                    "status" to m.status, "technicianNotes" to m.technicianNotes, "createdBy" to m.createdBy,
                    "createdByName" to m.createdByName, "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            bundle.shiftLogs.forEach { s ->
                enqueue("lab_shift_logs", s.id, mapOf(
                    "labId" to s.labId, "labName" to s.labName, "majorId" to s.majorId, "majorCode" to s.majorCode,
                    "dateString" to s.dateString, "shiftPeriod" to s.shiftPeriod, "powerOk" to s.powerOk,
                    "networkOk" to s.networkOk, "acOk" to s.acOk, "cleanlinessOk" to s.cleanlinessOk,
                    "securityLockOk" to s.securityLockOk, "summaryNotes" to s.summaryNotes,
                    "handoverNotes" to s.handoverNotes, "createdBy" to s.createdBy, "createdByName" to s.createdByName,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }
            bundle.announcements.forEach { a ->
                enqueue("global_announcements", a.id, mapOf(
                    "title" to a.title, "message" to a.message, "priority" to a.priority,
                    "targetScope" to a.targetScope, "targetId" to a.targetId, "targetLabel" to a.targetLabel,
                    "isPinned" to a.isPinned, "isActive" to a.isActive, "expiresAtMs" to a.expiresAtMs,
                    "createdBy" to a.createdBy, "createdByName" to a.createdByName,
                    "updatedAt" to FieldValue.serverTimestamp()
                ))
            }

            var restored = 0
            var skipped = 0
            operations.chunked(250).forEach { chunk ->
                val batch = db.batch()
                var hasWrites = false
                for ((ref, payload) in chunk) {
                    if (mode == BackupRestoreMode.MERGE_SAFE) {
                        val existing = ref.get().await()
                        if (existing.exists()) {
                            skipped++
                            continue
                        }
                        val withCreated = payload.toMutableMap().apply {
                            put("createdAt", FieldValue.serverTimestamp())
                        }
                        batch.set(ref, withCreated)
                        restored++
                        hasWrites = true
                    } else {
                        val withCreated = payload.toMutableMap().apply {
                            put("createdAt", FieldValue.serverTimestamp())
                        }
                        batch.set(ref, withCreated, SetOptions.merge())
                        restored++
                        hasWrites = true
                    }
                }
                if (hasWrites) {
                    batch.commit().await()
                }
            }
            Result.success(RestoreExecutionSummary(restoredCount = restored, skippedCount = skipped))
        } catch (e: Exception) {
            Log.e("DataGovRepo", "Failed restoring backup", e)
            Result.failure(e)
        }
    }
}
