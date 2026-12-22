package com.example.data.repository.governance

import android.content.Context
import android.util.Log
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.BorrowerType
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.MaintenanceStatus
import com.example.domain.governance.BackupSerializer
import com.example.domain.governance.DataHealthFixAction
import com.example.domain.governance.DataHealthIssue
import com.example.domain.governance.ParsedImportAssetRow
import com.example.domain.governance.ParsedImportScheduleRow
import com.example.domain.procurement.ProcurementWorkflow
import com.example.domain.governance.SimlabBackupBundle
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider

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
                        is DataHealthFixAction.NormalizeConsumable -> {
                            val ref = db.collection("consumables").document(action.itemId)
                            val updates = mutableMapOf<String, Any>(
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                            action.targetCurrentStock?.let { updates["currentStock"] = it.coerceAtLeast(0) }
                            if (action.targetMajorId.isNotBlank()) updates["majorId"] = action.targetMajorId
                            if (action.targetMajorCode.isNotBlank()) updates["majorCode"] = action.targetMajorCode
                            if (action.targetCategoryId.isNotBlank()) updates["categoryId"] = action.targetCategoryId
                            if (updates.size > 1) {
                                batch.update(ref, updates)
                                applied++
                            }
                        }
                        is DataHealthFixAction.UpdateMajorMetadata -> {
                            if (action.collectionName in ALLOWED_METADATA_BACKFILL_COLLECTIONS &&
                                action.docId.isNotBlank() &&
                                action.targetMajorId.isNotBlank() &&
                                action.targetMajorCode.isNotBlank()
                            ) {
                                val ref = db.collection(action.collectionName).document(action.docId)
                                val updates = mutableMapOf<String, Any>(
                                    "majorId" to action.targetMajorId,
                                    "majorCode" to action.targetMajorCode
                                )
                                if (action.collectionName != "consumable_logs") {
                                    updates["updatedAt"] = FieldValue.serverTimestamp()
                                }
                                batch.update(ref, updates)
                                applied++
                            }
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
                            "categoryId" to row.categoryId,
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
        mode: BackupRestoreMode,
        actorUid: String = "",
        actorName: String = ""
    ): Result<RestoreExecutionSummary> {
        return try {
            data class RestoreOp(
                val ref: com.google.firebase.firestore.DocumentReference,
                val payload: Map<String, Any>,
                val allowOverwrite: Boolean = true,
                val preserveExistingFields: List<String> = emptyList(),
                val ensureOwnerField: String? = null
            )

            val phases = List(5) { mutableListOf<RestoreOp>() }
            val fallbackActorName = actorName.trim().ifBlank { "Creator Web" }

            fun enqueue(
                phase: Int,
                col: String,
                rawId: String,
                payload: Map<String, Any>,
                allowOverwrite: Boolean = true,
                preserveExistingFields: List<String> = emptyList(),
                ensureOwnerField: String? = null
            ) {
                val docId = rawId.trim().takeIf { it.isNotBlank() && !it.contains("/") } ?: return
                phases[phase].add(
                    RestoreOp(
                        ref = db.collection(col).document(docId),
                        payload = payload,
                        allowOverwrite = allowOverwrite,
                        preserveExistingFields = preserveExistingFields,
                        ensureOwnerField = ensureOwnerField
                    )
                )
            }

            // Phase 0: Master foundations
            bundle.majors.forEach { m ->
                if (m.code.isBlank() || m.name.isBlank()) return@forEach
                enqueue(
                    phase = 0,
                    col = "school_majors",
                    rawId = m.id,
                    payload = mapOf(
                        "code" to m.code,
                        "name" to m.name,
                        "description" to m.description,
                        "logoBase64" to m.logoBase64,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            bundle.labs.forEach { l ->
                if (l.code.isBlank() || l.name.isBlank() || l.capacity <= 0) return@forEach
                enqueue(
                    phase = 0,
                    col = "labs",
                    rawId = l.id.ifBlank { l.code },
                    payload = mapOf(
                        "code" to l.code,
                        "name" to l.name,
                        "majorId" to l.majorId,
                        "majorCode" to l.majorCode,
                        "isSharedRoom" to l.isSharedRoom,
                        "capacity" to l.capacity,
                        "location" to l.location,
                        "isActive" to l.isActive,
                        "picName" to l.picName,
                        "picUserId" to l.picUserId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            bundle.categories.forEach { c ->
                if (c.name.isBlank()) return@forEach
                enqueue(
                    phase = 0,
                    col = "asset_categories",
                    rawId = c.id,
                    payload = mapOf(
                        "name" to c.name,
                        "description" to c.description,
                        "scope" to c.scope.ifBlank { "INVENTORY" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Phase 1: Academic structure referencing majors
            bundle.classes.forEach { cls ->
                if (cls.name.length < 3 || cls.majorId.isBlank() || cls.majorCode.isBlank()) return@forEach
                val section = cls.section.trim().uppercase().ifBlank { "A" }
                val grade = cls.gradeLevel.trim().uppercase().takeIf { it in setOf("X", "XI", "XII") } ?: "X"
                enqueue(
                    phase = 1,
                    col = "school_classes",
                    rawId = cls.id,
                    payload = mapOf(
                        "name" to cls.name,
                        "gradeLevel" to grade,
                        "majorId" to cls.majorId,
                        "majorCode" to cls.majorCode,
                        "section" to section,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            bundle.subjects.forEach { sub ->
                if (sub.name.isBlank()) return@forEach
                enqueue(
                    phase = 1,
                    col = "school_subjects",
                    rawId = sub.id,
                    payload = mapOf(
                        "subjectCodeId" to sub.subjectCodeId,
                        "code" to sub.code,
                        "name" to sub.name,
                        "description" to sub.description,
                        "isGeneralSubject" to sub.isGeneralSubject,
                        "targetGradeLevels" to sub.targetGradeLevels,
                        "targetClassIds" to sub.targetClassIds,
                        "targetClassNames" to sub.targetClassNames,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Phase 2: Personnel referencing classes/subjects
            bundle.personnel.forEach { p ->
                if (p.name.isBlank()) return@forEach
                val isStaff = p.type.equals("STAFF", ignoreCase = true) || p.subjectIds.isEmpty()
                enqueue(
                    phase = 2,
                    col = "school_personnel",
                    rawId = p.id,
                    payload = if (isStaff) {
                        mapOf(
                            "type" to "STAFF",
                            "name" to p.name,
                            "nip" to p.nip,
                            "subjectIds" to emptyList<String>(),
                            "subjectNames" to emptyList<String>(),
                            "homeroomClassId" to "",
                            "homeroomClassName" to "",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    } else {
                        mapOf(
                            "type" to "GURU",
                            "name" to p.name,
                            "nip" to p.nip,
                            "subjectIds" to p.subjectIds,
                            "subjectNames" to p.subjectNames.ifEmpty { p.subjectIds },
                            "homeroomClassId" to p.homeroomClassId,
                            "homeroomClassName" to p.homeroomClassName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    }
                )
            }

            // Phase 3: Core inventory & consumables
            bundle.assets.forEach { a ->
                if (a.labId.isBlank() || a.labId == "ALL") return@forEach
                val tot = a.totalStock.coerceAtLeast(0)
                val avail = a.availableStock.coerceIn(0, tot)
                enqueue(
                    phase = 3,
                    col = "assets",
                    rawId = a.id,
                    payload = mapOf(
                        "labId" to a.labId,
                        "majorId" to a.majorId,
                        "majorCode" to a.majorCode,
                        "categoryId" to a.categoryId,
                        "categoryName" to a.categoryName,
                        "code" to a.code,
                        "name" to a.name,
                        "brand" to a.brand,
                        "model" to a.model,
                        "condition" to a.condition,
                        "status" to a.status,
                        "totalStock" to tot,
                        "availableStock" to avail,
                        "goodCount" to a.goodCount.coerceAtLeast(0),
                        "minorDamageCount" to a.minorDamageCount.coerceAtLeast(0),
                        "heavyDamageCount" to a.heavyDamageCount.coerceAtLeast(0),
                        "lostCount" to a.lostCount.coerceAtLeast(0),
                        "notes" to a.notes,
                        "createdBy" to (actorUid.ifBlank { a.createdBy }),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            bundle.consumables.forEach { c ->
                if (c.labId.isBlank() || c.labId == "ALL" || c.code.isBlank() || c.name.isBlank()) return@forEach
                enqueue(
                    phase = 3,
                    col = "consumables",
                    rawId = c.id,
                    payload = mapOf(
                        "labId" to c.labId,
                        "majorId" to c.majorId,
                        "majorCode" to c.majorCode,
                        "code" to c.code,
                        "name" to c.name,
                        "categoryId" to c.categoryId.trim().take(128),
                        "category" to c.category.ifBlank { "Umum" },
                        "unit" to c.unit.ifBlank { "pcs" },
                        "currentStock" to c.currentStock.coerceAtLeast(0),
                        "minStock" to c.minStock.coerceAtLeast(0),
                        "notes" to c.notes,
                        "createdBy" to (actorUid.ifBlank { c.createdBy }),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    preserveExistingFields = listOf("labId", "createdBy"),
                    ensureOwnerField = "createdBy"
                )
            }

            // Phase 4: Child workstations, logs, bookings, loans, damage reports, maintenance, shift logs, announcements
            bundle.workstations.forEach { w ->
                if (w.assetId.isBlank() || w.labId.isBlank() || w.labId == "ALL" || w.unitLabel.isBlank()) return@forEach
                enqueue(
                    phase = 4,
                    col = "asset_workstations",
                    rawId = w.id,
                    payload = mapOf(
                        "assetId" to w.assetId,
                        "assetCode" to w.assetCode,
                        "assetName" to w.assetName.ifBlank { w.assetCode.ifBlank { w.unitLabel } },
                        "labId" to w.labId,
                        "majorId" to w.majorId,
                        "majorCode" to w.majorCode,
                        "unitLabel" to w.unitLabel,
                        "serialNumber" to w.serialNumber,
                        "specsSummary" to w.specsSummary,
                        "condition" to w.condition,
                        "notes" to w.notes,
                        "lastMaintenanceAtMs" to w.lastMaintenanceAtMs.coerceAtLeast(0L),
                        "createdBy" to (actorUid.ifBlank { w.createdBy }),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    preserveExistingFields = listOf("labId", "assetId", "createdBy"),
                    ensureOwnerField = "createdBy"
                )
            }
            bundle.consumableLogs.forEach { log ->
                if (log.consumableId.isBlank() || log.consumableName.isBlank() || log.labId.isBlank() || log.labId == "ALL" || log.quantity <= 0) {
                    return@forEach
                }
                enqueue(
                    phase = 4,
                    col = "consumable_logs",
                    rawId = log.id,
                    payload = mapOf(
                        "consumableId" to log.consumableId,
                        "consumableName" to log.consumableName,
                        "labId" to log.labId,
                        "majorId" to log.majorId,
                        "majorCode" to log.majorCode,
                        "txType" to (if (log.txType in setOf("IN", "OUT")) log.txType else "OUT"),
                        "quantity" to log.quantity,
                        "beforeStock" to log.beforeStock.coerceAtLeast(0),
                        "afterStock" to log.afterStock.coerceAtLeast(0),
                        "purposeOrSource" to log.purposeOrSource,
                        "actorId" to (actorUid.ifBlank { log.actorId }),
                        "actorName" to log.actorName.ifBlank { fallbackActorName }
                    ),
                    allowOverwrite = false, // consumable_logs update rule is always false
                    ensureOwnerField = "actorId"
                )
            }
            bundle.bookings.forEach { b ->
                if (b.labId.isBlank()) return@forEach
                val map = mutableMapOf<String, Any>(
                    "labId" to b.labId,
                    "labName" to b.labName,
                    "majorId" to b.majorId,
                    "majorCode" to b.majorCode,
                    "scopeType" to b.scopeType,
                    "borrowerType" to b.borrowerType,
                    "borrowerName" to b.borrowerName,
                    "borrowerClass" to b.borrowerClass,
                    "purpose" to b.purpose,
                    "bookingType" to b.bookingType,
                    "dayOfWeek" to b.dayOfWeek,
                    "dateString" to b.dateString,
                    "lessonHour" to b.lessonHour,
                    "subjectName" to b.subjectName,
                    "teacherName" to b.teacherName,
                    "isRecurringKBM" to b.isRecurringKBM,
                    "isFullDay" to b.isFullDay,
                    "status" to b.status,
                    "createdBy" to (actorUid.ifBlank { b.createdBy }),
                    "createdByName" to b.createdByName.ifBlank { fallbackActorName },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                BackupSerializer.millisToTimestamp(b.startTimeMs)?.let { map["startTime"] = it }
                BackupSerializer.millisToTimestamp(b.endTimeMs)?.let { map["endTime"] = it }
                enqueue(
                    phase = 4,
                    col = "lab_bookings",
                    rawId = b.id,
                    payload = map,
                    preserveExistingFields = listOf("createdBy"),
                    ensureOwnerField = "createdBy"
                )
            }
            bundle.loans.forEach { l ->
                if (l.labId.isBlank() || l.labId == "ALL" || l.items.isEmpty()) return@forEach
                val map = mutableMapOf<String, Any>(
                    "labId" to l.labId,
                    "labName" to l.labName,
                    "majorId" to l.majorId,
                    "majorCode" to l.majorCode,
                    "borrowerType" to l.borrowerType,
                    "borrowerName" to l.borrowerName,
                    "borrowerClass" to l.borrowerClass,
                    "status" to l.status,
                    "items" to l.items.map { item ->
                        mapOf(
                            "assetId" to item.assetId,
                            "assetName" to item.assetName,
                            "quantity" to item.quantity,
                            "conditionOut" to item.conditionOut,
                            "conditionIn" to item.conditionIn
                        )
                    },
                    "notes" to l.notes,
                    "createdBy" to (actorUid.ifBlank { l.createdBy }),
                    "createdByName" to l.createdByName.ifBlank { fallbackActorName },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                BackupSerializer.millisToTimestamp(l.loanDateMs)?.let { map["loanDate"] = it }
                BackupSerializer.millisToTimestamp(l.dueDateMs)?.let { map["dueDate"] = it }
                BackupSerializer.millisToTimestamp(l.returnedAtMs)?.let { map["returnedAt"] = it }
                enqueue(
                    phase = 4,
                    col = "equipment_loans",
                    rawId = l.id,
                    payload = map,
                    preserveExistingFields = listOf("createdBy"),
                    ensureOwnerField = "createdBy"
                )
            }
            bundle.damageReports.forEach { r ->
                if (r.labId.isBlank() || r.labId == "ALL") return@forEach
                enqueue(
                    phase = 4,
                    col = "damage_reports",
                    rawId = r.id,
                    payload = mapOf(
                        "labId" to r.labId,
                        "labName" to r.labName,
                        "majorId" to r.majorId,
                        "majorCode" to r.majorCode,
                        "assetId" to r.assetId,
                        "assetName" to r.assetName,
                        "reporterName" to r.reporterName,
                        "description" to r.description,
                        "severity" to r.severity,
                        "status" to r.status,
                        "reportedBy" to (actorUid.ifBlank { r.reportedBy }),
                        "actionTaken" to r.actionTaken,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    preserveExistingFields = listOf("reportedBy"),
                    ensureOwnerField = "reportedBy"
                )
            }
            bundle.maintenanceTasks.forEach { m ->
                if (m.labId.isBlank() || m.labId == "ALL" || m.title.isBlank()) return@forEach
                val safeScope = if (m.scopeType == "SPECIFIC_UNITS" && m.targetUnitLabels.isEmpty()) {
                    "ALL_UNITS"
                } else if (m.scopeType in setOf("ALL_UNITS", "SPECIFIC_UNITS", "LAB_WIDE")) {
                    m.scopeType
                } else {
                    "ALL_UNITS"
                }
                val safeScheduledMs = if (m.scheduledAtMs > 0L) m.scheduledAtMs else System.currentTimeMillis()
                enqueue(
                    phase = 4,
                    col = "maintenance_tasks",
                    rawId = m.id,
                    payload = mapOf(
                        "labId" to m.labId,
                        "labName" to m.labName,
                        "majorId" to m.majorId,
                        "majorCode" to m.majorCode,
                        "assetId" to m.assetId,
                        "assetCode" to m.assetCode,
                        "assetName" to m.assetName,
                        "scopeType" to safeScope,
                        "targetUnitLabels" to m.targetUnitLabels.take(100),
                        "title" to m.title.take(150),
                        "taskType" to m.taskType,
                        "intervalDays" to m.intervalDays.coerceIn(0, 730),
                        "recurring" to m.recurring,
                        "scheduledAtMs" to safeScheduledMs,
                        "completedAtMs" to m.completedAtMs.coerceAtLeast(0L),
                        "status" to (if (m.status in setOf("SCHEDULED", "OVERDUE", "COMPLETED", "CANCELLED")) m.status else "SCHEDULED"),
                        "technicianNotes" to m.technicianNotes,
                        "createdBy" to (actorUid.ifBlank { m.createdBy }),
                        "createdByName" to m.createdByName.ifBlank { fallbackActorName },
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    preserveExistingFields = listOf("createdBy"),
                    ensureOwnerField = "createdBy"
                )
            }
            bundle.shiftLogs.forEach { s ->
                if (s.labId.isBlank() || s.labId == "ALL") return@forEach
                val safeDate = s.dateString.trim().takeIf { it.length >= 8 } ?: "2026-01-01"
                val safeSummary = s.summaryNotes.trim().ifBlank { "-" }.take(500)
                enqueue(
                    phase = 4,
                    col = "lab_shift_logs",
                    rawId = s.id,
                    payload = mapOf(
                        "labId" to s.labId,
                        "labName" to s.labName,
                        "majorId" to s.majorId,
                        "majorCode" to s.majorCode,
                        "dateString" to safeDate,
                        "shiftPeriod" to (if (s.shiftPeriod in setOf("MORNING", "AFTERNOON", "EVENING")) s.shiftPeriod else "MORNING"),
                        "powerOk" to s.powerOk,
                        "networkOk" to s.networkOk,
                        "acOk" to s.acOk,
                        "cleanlinessOk" to s.cleanlinessOk,
                        "securityLockOk" to s.securityLockOk,
                        "summaryNotes" to safeSummary,
                        "handoverNotes" to s.handoverNotes.take(500),
                        "createdBy" to (actorUid.ifBlank { s.createdBy }),
                        "createdByName" to s.createdByName.ifBlank { fallbackActorName },
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    preserveExistingFields = listOf("labId", "createdBy"),
                    ensureOwnerField = "createdBy"
                )
            }
            bundle.announcements.forEach { a ->
                if (a.title.isBlank() || a.message.isBlank()) return@forEach
                enqueue(
                    phase = 4,
                    col = "global_announcements",
                    rawId = a.id,
                    payload = mapOf(
                        "title" to a.title.take(140),
                        "message" to a.message.take(600),
                        "priority" to (if (a.priority in setOf("INFO", "WARNING", "URGENT")) a.priority else "INFO"),
                        "targetScope" to (if (a.targetScope in setOf("ALL", "MAJOR", "LAB")) a.targetScope else "ALL"),
                        "targetId" to a.targetId,
                        "targetLabel" to a.targetLabel,
                        "isPinned" to a.isPinned,
                        "isActive" to a.isActive,
                        "expiresAtMs" to a.expiresAtMs.coerceAtLeast(0L),
                        "createdBy" to (actorUid.ifBlank { a.createdBy }),
                        "createdByName" to a.createdByName.ifBlank { fallbackActorName },
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    preserveExistingFields = listOf("createdBy"),
                    ensureOwnerField = "createdBy"
                )
            }
            bundle.procurementRequests.forEach { pr ->
                val cleanLab = pr.labId.trim()
                val cleanTitle = pr.title.trim().take(ProcurementWorkflow.MAX_TITLE_LEN)
                if (cleanLab.isBlank() || cleanLab == "ALL" || cleanTitle.length < ProcurementWorkflow.MIN_TITLE_LEN || pr.items.isEmpty()) {
                    return@forEach
                }
                val canPreserveFreshSubmit = pr.status == "SUBMITTED" &&
                    pr.revisionCount == 0 &&
                    pr.itemDecisions.isEmpty() &&
                    pr.creatorReview.state.isBlank() &&
                    pr.approvals["kepalaLab"]?.state.orEmpty().ifBlank { "PENDING" } == "PENDING" &&
                    pr.approvals["kaprog"]?.state.orEmpty().ifBlank { "PENDING" } == "PENDING"
                val restoredStatus = if (canPreserveFreshSubmit) "SUBMITTED" else "DRAFT"
                val restoredReqNo = pr.requestNo.trim().takeIf { it.length in 6..40 }
                    ?: ProcurementWorkflow.generateRequestNo()
                val freshStage = mapOf(
                    "state" to "PENDING",
                    "byUid" to "",
                    "byName" to "",
                    "byRole" to "",
                    "at" to null,
                    "note" to ""
                )
                val restoredTimeline = pr.timeline.takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES - 1).map { entry ->
                    mapOf(
                        "action" to entry.action,
                        "byUid" to entry.byUid,
                        "byName" to entry.byName,
                        "byRole" to entry.byRole,
                        "at" to BackupSerializer.millisToTimestamp(entry.atMs),
                        "note" to entry.note
                    )
                }.toMutableList()
                if (pr.status !in setOf("DRAFT", "SUBMITTED") || !canPreserveFreshSubmit && pr.status != "DRAFT") {
                    restoredTimeline.add(
                        mapOf(
                            "action" to "RESTORED_FROM_BACKUP",
                            "byUid" to actorUid,
                            "byName" to fallbackActorName,
                            "byRole" to "creator_web",
                            "at" to Timestamp.now(),
                            "note" to "Dipulihkan dari backup sebagai DRAFT (status asal: ${pr.status})."
                        )
                    )
                }
                val payload = mutableMapOf<String, Any>(
                    "requestNo" to restoredReqNo,
                    "labId" to cleanLab.take(30),
                    "labName" to pr.labName.trim().ifBlank { cleanLab },
                    "majorId" to pr.majorId,
                    "majorCode" to pr.majorCode,
                    "title" to cleanTitle,
                    "reason" to pr.reason.trim().take(ProcurementWorkflow.MAX_REASON_LEN),
                    "priority" to (if (pr.priority in setOf("LOW", "NORMAL", "HIGH", "URGENT")) pr.priority else "NORMAL"),
                    "items" to pr.items.take(ProcurementWorkflow.MAX_ITEMS).map { item ->
                        mapOf(
                            "name" to item.name.trim().take(120).ifBlank { "Item" },
                            "itemType" to (if (item.itemType in setOf("EQUIPMENT", "SUPPLY")) item.itemType else "EQUIPMENT"),
                            "categoryId" to item.categoryId.trim().take(128),
                            "category" to item.category.trim().take(60),
                            "quantity" to item.quantity.coerceIn(ProcurementWorkflow.MIN_QTY, ProcurementWorkflow.MAX_QTY),
                            "unit" to item.unit.trim().take(30).ifBlank { "unit" },
                            "estUnitPrice" to item.estUnitPrice.coerceAtLeast(0L),
                            "specification" to item.specification.trim().take(300),
                            "storeLocation" to item.storeLocation.trim().take(500),
                            "notes" to item.notes.trim().take(300)
                        )
                    },
                    "status" to restoredStatus,
                    "approvals" to mapOf(
                        "kepalaLab" to freshStage,
                        "kaprog" to freshStage
                    ),
                    "itemDecisions" to emptyMap<String, Any>(),
                    "creatorReview" to mapOf(
                        "state" to "",
                        "byUid" to "",
                        "byName" to "",
                        "byRole" to "",
                        "at" to null,
                        "note" to ""
                    ),
                    "timeline" to restoredTimeline.takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES),
                    "revisionCount" to 0,
                    "createdBy" to actorUid.ifBlank { pr.createdBy },
                    "createdByName" to pr.createdByName.ifBlank { fallbackActorName },
                    "createdByRole" to pr.createdByRole.ifBlank { "creator_web" },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                BackupSerializer.millisToTimestamp(pr.neededByMs)?.let { payload["neededBy"] = it }
                if (restoredStatus == "SUBMITTED") {
                    payload["submittedAt"] = BackupSerializer.millisToTimestamp(pr.submittedAtMs) ?: Timestamp.now()
                }
                enqueue(
                    phase = 4,
                    col = "procurement_requests",
                    rawId = pr.id,
                    payload = payload,
                    allowOverwrite = false,
                    ensureOwnerField = "createdBy"
                )
            }

            var restored = 0
            var skipped = 0
            phases.forEach { phaseOps ->
                phaseOps.chunked(250).forEach { chunk ->
                    val batch = db.batch()
                    var hasWrites = false
                    for (op in chunk) {
                        val existing = op.ref.get().await()
                        if (existing.exists()) {
                            if (mode == BackupRestoreMode.MERGE_SAFE || !op.allowOverwrite) {
                                skipped++
                                continue
                            }
                            val updatePayload = op.payload.toMutableMap()
                            op.preserveExistingFields.forEach { field ->
                                existing.get(field)?.let { existingVal ->
                                    if (existingVal !is String || existingVal.isNotBlank()) {
                                        updatePayload[field] = existingVal
                                    }
                                }
                            }
                            batch.set(op.ref, updatePayload, SetOptions.merge())
                            restored++
                            hasWrites = true
                        } else {
                            val createPayload = op.payload.toMutableMap()
                            if (op.ensureOwnerField != null && actorUid.isNotBlank()) {
                                createPayload[op.ensureOwnerField] = actorUid
                            }
                            if ("createdAt" !in createPayload && op.ref.parent.id != "consumable_logs") {
                                createPayload["createdAt"] = FieldValue.serverTimestamp()
                            } else if (op.ref.parent.id == "consumable_logs") {
                                createPayload["createdAt"] = FieldValue.serverTimestamp()
                            }
                            batch.set(op.ref, createPayload)
                            restored++
                            hasWrites = true
                        }
                    }
                    if (hasWrites) {
                        batch.commit().await()
                    }
                }
            }
            Result.success(RestoreExecutionSummary(restoredCount = restored, skippedCount = skipped))
        } catch (e: Exception) {
            Log.e("DataGovRepo", "Failed restoring backup", e)
            Result.failure(e)
        }
    }

    companion object {
        private val ALLOWED_METADATA_BACKFILL_COLLECTIONS = setOf(
            "assets",
            "asset_workstations",
            "consumables",
            "consumable_logs",
            "equipment_loans",
            "damage_reports",
            "maintenance_tasks",
            "lab_bookings",
            "lab_shift_logs",
            "procurement_requests"
        )
    }
}
