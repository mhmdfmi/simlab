package com.example.application

import android.util.Log
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.domain.shared.HierarchyReferenceResolver
import com.example.domain.shared.MultiMajorScopePolicy
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

/**
 * Application service untuk backfill satu kali (idempoten) metadata multi-jurusan
 * pada koleksi legacy di Firestore (`labs`, `assets`, `asset_workstations`, `consumables`,
 * `consumable_logs`, `maintenance_tasks`, `stock_opname_sessions`, `lab_shift_logs`,
 * `procurement_requests`, `lab_bookings`, `equipment_loans`, `damage_reports`,
 * `document_folders`, `documents`, `users`).
 */
class MultiMajorMigrationService(private val db: FirebaseFirestore) {

    private val appStateDoc = db.collection("system_config").document("app_state")

    suspend fun migrateIfNeeded() {
        try {
            val stateSnap = runCatching { appStateDoc.get(Source.SERVER).await() }.getOrNull() ?: return
            val currentVersion = stateSnap.getLong("multiMajorMigrationVersion") ?: 0L
            if (currentVersion >= CURRENT_MIGRATION_VERSION) return

            val majors = db.collection("school_majors").get(Source.SERVER).await().toObjects(SchoolMajor::class.java)
            val majorById = majors.associateBy { it.id }

            val labs = backfillLabs(majors, majorById)
            val labMap = labs.associateBy { it.code.trim().uppercase() }
            val labIndex = HierarchyReferenceResolver.indexLabs(labs)

            backfillCollectionByLab("assets", labIndex)
            backfillCollectionByLab("asset_workstations", labIndex)
            backfillCollectionByLab("consumables", labIndex)
            backfillCollectionByLab("consumable_logs", labIndex)
            backfillCollectionByLab("maintenance_tasks", labIndex)
            backfillCollectionByLab("stock_opname_sessions", labIndex)
            backfillCollectionByLab("lab_shift_logs", labIndex)
            backfillCollectionByLab("procurement_requests", labIndex)
            backfillBookingsOrDocs("lab_bookings", labMap, includeLabScopeKey = false)
            backfillCollectionByLab("equipment_loans", labIndex)
            backfillCollectionByLab("damage_reports", labIndex)
            val folderMap = backfillFolders(labMap)
            backfillBookingsOrDocs("documents", labMap, includeLabScopeKey = true, folderMap = folderMap)
            backfillUsers(labs, labMap, majorById)

            appStateDoc.set(
                mapOf(
                    "isMultiMajorMigrated" to true,
                    "multiMajorMigrationVersion" to CURRENT_MIGRATION_VERSION,
                    "multiMajorMigratedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            Log.d("MultiMajorMigration", "Migrasi multi-jurusan v$CURRENT_MIGRATION_VERSION selesai tanpa duplikasi.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("MultiMajorMigration", "Migrasi multi-jurusan ditunda: ${e.message}")
        }
    }

    private suspend fun backfillLabs(
        majors: List<SchoolMajor>,
        majorById: Map<String, SchoolMajor>
    ): List<Lab> {
        val snap = db.collection("labs").get().await()
        val labs = snap.toObjects(Lab::class.java)
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        val updatedLabs = mutableListOf<Lab>()

        for (doc in snap.documents) {
            val lab = doc.toObject(Lab::class.java)?.copy(id = doc.id) ?: continue
            if (lab.majorId.isBlank() || lab.majorCode.isBlank()) {
                val (inferredMajorId, inferredShared) = MultiMajorScopePolicy.inferMajorCodeForLegacyLab(lab.code, majors)
                val resolvedCode = if (inferredShared) Lab.SHARED_MAJOR_CODE else (majorById[inferredMajorId]?.code ?: Lab.SHARED_MAJOR_CODE)
                updates += doc.reference to mapOf(
                    "majorId" to inferredMajorId,
                    "majorCode" to resolvedCode,
                    "isSharedRoom" to inferredShared,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updatedLabs += lab.copy(majorId = inferredMajorId, majorCode = resolvedCode, isSharedRoom = inferredShared)
            } else {
                updatedLabs += lab
            }
        }
        commitBatchedUpdates(updates)
        return updatedLabs
    }

    private suspend fun backfillCollectionByLab(
        collectionName: String,
        labIndex: HierarchyReferenceResolver.LabIndex
    ) {
        val snap = db.collection(collectionName).get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        for (doc in snap.documents) {
            val existingMajorId = doc.getString("majorId").orEmpty()
            val existingMajorCode = doc.getString("majorCode").orEmpty()
            if (existingMajorId.isBlank() || existingMajorCode.isBlank()) {
                val labCode = doc.getString("labId").orEmpty()
                val lab = labIndex.resolve(labCode)
                val (resolvedId, resolvedCode) = if (lab != null) {
                    HierarchyReferenceResolver.expectedMajorPair(lab)
                } else {
                    Lab.SHARED_MAJOR_ID to Lab.SHARED_MAJOR_CODE
                }
                val payload = mutableMapOf<String, Any>()
                if (existingMajorId.isBlank()) payload["majorId"] = resolvedId
                if (existingMajorCode.isBlank()) payload["majorCode"] = resolvedCode
                if (payload.isNotEmpty()) {
                    updates += doc.reference to payload
                }
            }
        }
        commitBatchedUpdates(updates)
    }

    private suspend fun backfillBookingsOrDocs(
        collectionName: String,
        labMap: Map<String, Lab>,
        includeLabScopeKey: Boolean,
        folderMap: Map<String, DocumentFolder> = emptyMap()
    ) {
        val snap = db.collection(collectionName).get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        for (doc in snap.documents) {
            val existingMajorId = doc.getString("majorId").orEmpty()
            val existingMajorCode = doc.getString("majorCode").orEmpty()
            val existingScope = doc.getString("scopeType").orEmpty()
            val existingScopeKey = doc.getString("labScopeKey").orEmpty()
            val labCode = doc.getString("labId").orEmpty().trim().uppercase()

            val resolvedMajorId: String
            val resolvedMajorCode: String
            val resolvedScope: String
            if (existingMajorId.isBlank() || existingScope.isBlank()) {
                if (labCode == "ALL" || labCode.isBlank()) {
                    resolvedMajorId = Lab.SHARED_MAJOR_ID
                    resolvedMajorCode = Lab.SHARED_MAJOR_CODE
                    resolvedScope = LabBooking.SCOPE_SHARED_GLOBAL
                } else {
                    val lab = labMap[labCode]
                    resolvedMajorId = lab?.effectiveMajorId() ?: Lab.SHARED_MAJOR_ID
                    resolvedMajorCode = lab?.effectiveMajorCode() ?: Lab.SHARED_MAJOR_CODE
                    resolvedScope = LabBooking.SCOPE_LAB
                }
            } else {
                resolvedMajorId = existingMajorId
                resolvedMajorCode = existingMajorCode.ifBlank { Lab.SHARED_MAJOR_CODE }
                resolvedScope = existingScope
            }

            val expectedScopeKey = if (includeLabScopeKey) {
                LabDocument.computeLabScopeKey(labCode.ifBlank { "ALL" }, resolvedMajorId, resolvedScope)
            } else {
                ""
            }
            val expectedDocKeys = if (includeLabScopeKey) {
                val folderId = doc.getString("folderId").orEmpty().trim()
                val uploadedBy = doc.getString("uploadedBy").orEmpty()
                LabDocument.buildDocAccessKeys(
                    labId = labCode.ifBlank { "ALL" },
                    folder = folderMap[folderId],
                    uploadedBy = uploadedBy,
                    majorId = resolvedMajorId,
                    scopeType = resolvedScope
                )
            } else {
                emptyList()
            }
            val existingDocKeys = (doc.get("accessKeys") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty()
            val needsScopeUpdate = existingMajorId.isBlank() || existingScope.isBlank()
            val needsKeyUpdate = includeLabScopeKey && existingScopeKey != expectedScopeKey
            val needsAccessKeysUpdate = includeLabScopeKey && existingDocKeys.toSet() != expectedDocKeys.toSet()
            if (needsScopeUpdate || needsKeyUpdate || needsAccessKeysUpdate) {
                val payload = mutableMapOf<String, Any>(
                    "majorId" to resolvedMajorId,
                    "majorCode" to resolvedMajorCode,
                    "scopeType" to resolvedScope
                )
                if (includeLabScopeKey) {
                    payload["labScopeKey"] = expectedScopeKey
                    payload["accessKeys"] = expectedDocKeys
                }
                updates += doc.reference to payload
            }
        }
        commitBatchedUpdates(updates)
    }

    private suspend fun backfillFolders(labMap: Map<String, Lab>): Map<String, DocumentFolder> {
        val snap = db.collection("document_folders").get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        val folderMap = mutableMapOf<String, DocumentFolder>()
        for (doc in snap.documents) {
            val folder = doc.toObject(DocumentFolder::class.java)?.copy(id = doc.id) ?: continue
            val cleanLab = folder.labId.trim().uppercase().ifBlank { "ALL" }
            val resolvedScope = if (cleanLab == "ALL") {
                if (folder.scopeType == LabBooking.SCOPE_MAJOR_ALL && folder.majorId.isNotBlank() && folder.majorId != Lab.SHARED_MAJOR_ID) {
                    LabBooking.SCOPE_MAJOR_ALL
                } else {
                    LabBooking.SCOPE_SHARED_GLOBAL
                }
            } else {
                LabBooking.SCOPE_LAB
            }
            val lab = labMap[cleanLab]
            val resolvedMajorId = folder.majorId.ifBlank { lab?.effectiveMajorId() ?: Lab.SHARED_MAJOR_ID }
            val resolvedMajorCode = folder.majorCode.ifBlank { lab?.effectiveMajorCode() ?: Lab.SHARED_MAJOR_CODE }
            val expectedKeys = DocumentFolder.buildAccessKeys(
                labId = cleanLab,
                allowedRoles = folder.allowedRoles,
                allowedUserIds = folder.allowedUserIds,
                createdBy = folder.createdBy,
                majorId = resolvedMajorId,
                scopeType = resolvedScope
            )
            folderMap[doc.id] = folder.copy(
                majorId = resolvedMajorId,
                majorCode = resolvedMajorCode,
                scopeType = resolvedScope,
                accessKeys = expectedKeys
            )
            val keysDiffer = folder.accessKeys.toSet() != expectedKeys.toSet()
            if (folder.majorId.isBlank() || folder.scopeType.isBlank() || keysDiffer) {
                updates += doc.reference to mapOf(
                    "majorId" to resolvedMajorId,
                    "majorCode" to resolvedMajorCode,
                    "scopeType" to resolvedScope,
                    "accessKeys" to expectedKeys
                )
            }
        }
        commitBatchedUpdates(updates)
        return folderMap
    }

    private suspend fun backfillUsers(
        labs: List<Lab>,
        labMap: Map<String, Lab>,
        majorById: Map<String, SchoolMajor>
    ) {
        val snap = db.collection("users").get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        for (doc in snap.documents) {
            val user = doc.toObject(UserProfile::class.java)?.copy(id = doc.id) ?: continue
            val existingStatus = doc.getString("status").orEmpty()
            if (user.isPermanentCreatorWeb) {
                val creatorUpdates = mutableMapOf<String, Any>()
                if (user.assignedMajorId != "ALL") {
                    creatorUpdates["assignedMajorId"] = "ALL"
                    creatorUpdates["assignedMajorCode"] = "ALL"
                }
                if (existingStatus != UserProfile.STATUS_ACTIVE) {
                    creatorUpdates["status"] = UserProfile.STATUS_ACTIVE
                }
                if (creatorUpdates.isNotEmpty()) {
                    updates += doc.reference to creatorUpdates
                }
                continue
            }

            val payload = mutableMapOf<String, Any>()
            var effectiveMajorId = user.assignedMajorId
            if (effectiveMajorId.isBlank()) {
                val firstDedicatedLab = user.assignedLabIds
                    .mapNotNull { labMap[it.trim().uppercase()] }
                    .firstOrNull { !it.isSharedRoom && it.majorId.isNotBlank() && it.majorId != Lab.SHARED_MAJOR_ID }
                if (firstDedicatedLab != null) {
                    val mCode = majorById[firstDedicatedLab.majorId]?.code ?: firstDedicatedLab.majorCode
                    effectiveMajorId = firstDedicatedLab.majorId
                    payload["assignedMajorId"] = firstDedicatedLab.majorId
                    payload["assignedMajorCode"] = mCode
                }
            }

            val normalizedLabs = user.assignedLabIds
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() && it != "ALL" }
                .distinct()
            if (normalizedLabs != user.assignedLabIds) {
                payload["assignedLabIds"] = normalizedLabs
            }

            if (user.userRole == UserRole.KAPROG && normalizedLabs.isEmpty() && effectiveMajorId.isNotBlank()) {
                val defaultKaprogLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                    role = UserRole.KAPROG.code,
                    majorId = effectiveMajorId,
                    allLabs = labs
                )
                if (defaultKaprogLabs.isNotEmpty()) {
                    payload["assignedLabIds"] = defaultKaprogLabs
                }
            }

            if (existingStatus.isBlank() &&
                !user.role.equals(UserProfile.ROLE_PENDING, ignoreCase = true) &&
                (effectiveMajorId.isNotBlank() || normalizedLabs.isNotEmpty())
            ) {
                payload["status"] = UserProfile.STATUS_ACTIVE
            }

            if (payload.isNotEmpty()) {
                updates += doc.reference to payload
            }
        }
        commitBatchedUpdates(updates)
    }

    private suspend fun commitBatchedUpdates(items: List<Pair<DocumentReference, Map<String, Any>>>) {
        if (items.isEmpty()) return
        for (chunk in items.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { (ref, map) -> batch.set(ref, map, SetOptions.merge()) }
            batch.commit().await()
        }
    }

    companion object {
        const val CURRENT_MIGRATION_VERSION = 5L
    }
}
