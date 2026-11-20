package com.example.application

import android.util.Log
import com.example.data.model.DocumentFolder
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.domain.MultiMajorScopePolicy
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * Application service untuk backfill satu kali (idempoten) metadata multi-jurusan
 * pada koleksi legacy di Firestore (`labs`, `assets`, `lab_bookings`, `equipment_loans`,
 * `damage_reports`, `document_folders`, `documents`, `users`).
 */
class MultiMajorMigrationService(private val db: FirebaseFirestore) {

    private val appStateDoc = db.collection("system_config").document("app_state")

    suspend fun migrateIfNeeded() {
        try {
            val stateSnap = runCatching { appStateDoc.get(Source.SERVER).await() }.getOrNull() ?: return
            if (stateSnap.getBoolean("isMultiMajorMigrated") == true) return

            val majors = db.collection("school_majors").get(Source.SERVER).await().toObjects(SchoolMajor::class.java)
            val majorById = majors.associateBy { it.id }

            val labs = backfillLabs(majors, majorById)
            val labMap = labs.associateBy { it.code.trim().uppercase() }

            backfillCollectionByLab("assets", labMap)
            backfillBookingsOrDocs("lab_bookings", labMap)
            backfillCollectionByLab("equipment_loans", labMap)
            backfillCollectionByLab("damage_reports", labMap)
            backfillFolders(labMap)
            backfillBookingsOrDocs("documents", labMap)
            backfillUsers(labMap, majorById)

            appStateDoc.set(
                mapOf(
                    "isMultiMajorMigrated" to true,
                    "multiMajorMigratedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()
            Log.d("MultiMajorMigration", "Migrasi multi-jurusan selesai tanpa duplikasi.")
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

    private suspend fun backfillCollectionByLab(collectionName: String, labMap: Map<String, Lab>) {
        val snap = db.collection(collectionName).get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        for (doc in snap.documents) {
            val existingMajorId = doc.getString("majorId").orEmpty()
            val existingMajorCode = doc.getString("majorCode").orEmpty()
            if (existingMajorId.isBlank() || existingMajorCode.isBlank()) {
                val labCode = doc.getString("labId").orEmpty().trim().uppercase()
                val lab = labMap[labCode]
                val mId = lab?.effectiveMajorId() ?: Lab.SHARED_MAJOR_ID
                val mCode = lab?.effectiveMajorCode() ?: Lab.SHARED_MAJOR_CODE
                updates += doc.reference to mapOf("majorId" to mId, "majorCode" to mCode)
            }
        }
        commitBatchedUpdates(updates)
    }

    private suspend fun backfillBookingsOrDocs(collectionName: String, labMap: Map<String, Lab>) {
        val snap = db.collection(collectionName).get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        for (doc in snap.documents) {
            val majorId = doc.getString("majorId").orEmpty()
            val scopeType = doc.getString("scopeType").orEmpty()
            if (majorId.isBlank() || scopeType.isBlank()) {
                val labCode = doc.getString("labId").orEmpty().trim().uppercase()
                if (labCode == "ALL" || labCode.isBlank()) {
                    updates += doc.reference to mapOf(
                        "majorId" to Lab.SHARED_MAJOR_ID,
                        "majorCode" to Lab.SHARED_MAJOR_CODE,
                        "scopeType" to LabBooking.SCOPE_SHARED_GLOBAL
                    )
                } else {
                    val lab = labMap[labCode]
                    updates += doc.reference to mapOf(
                        "majorId" to (lab?.effectiveMajorId() ?: Lab.SHARED_MAJOR_ID),
                        "majorCode" to (lab?.effectiveMajorCode() ?: Lab.SHARED_MAJOR_CODE),
                        "scopeType" to LabBooking.SCOPE_LAB
                    )
                }
            }
        }
        commitBatchedUpdates(updates)
    }

    private suspend fun backfillFolders(labMap: Map<String, Lab>) {
        val snap = db.collection("document_folders").get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        for (doc in snap.documents) {
            val folder = doc.toObject(DocumentFolder::class.java)?.copy(id = doc.id) ?: continue
            val cleanLab = folder.labId.trim().uppercase().ifBlank { "ALL" }
            val resolvedScope = if (cleanLab == "ALL") LabBooking.SCOPE_SHARED_GLOBAL else LabBooking.SCOPE_LAB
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
            if (folder.majorId.isBlank() || folder.scopeType.isBlank() || !folder.accessKeys.containsAll(expectedKeys)) {
                updates += doc.reference to mapOf(
                    "majorId" to resolvedMajorId,
                    "majorCode" to resolvedMajorCode,
                    "scopeType" to resolvedScope,
                    "accessKeys" to expectedKeys
                )
            }
        }
        commitBatchedUpdates(updates)
    }

    private suspend fun backfillUsers(labMap: Map<String, Lab>, majorById: Map<String, SchoolMajor>) {
        val snap = db.collection("users").get().await()
        val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
        for (doc in snap.documents) {
            val user = doc.toObject(UserProfile::class.java)?.copy(id = doc.id) ?: continue
            if (user.isPermanentCreatorWeb) {
                if (user.assignedMajorId != "ALL") {
                    updates += doc.reference to mapOf("assignedMajorId" to "ALL", "assignedMajorCode" to "ALL")
                }
            } else if (user.assignedMajorId.isBlank()) {
                val firstDedicatedLab = user.assignedLabIds
                    .mapNotNull { labMap[it.trim().uppercase()] }
                    .firstOrNull { !it.isSharedRoom && it.majorId.isNotBlank() && it.majorId != Lab.SHARED_MAJOR_ID }
                if (firstDedicatedLab != null) {
                    val mCode = majorById[firstDedicatedLab.majorId]?.code ?: firstDedicatedLab.majorCode
                    updates += doc.reference to mapOf(
                        "assignedMajorId" to firstDedicatedLab.majorId,
                        "assignedMajorCode" to mCode
                    )
                }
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
}
