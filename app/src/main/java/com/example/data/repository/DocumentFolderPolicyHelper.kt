package com.example.data.repository

import android.util.Log
import com.example.data.model.DocumentFolder
import com.example.data.model.DocumentUploadPolicy
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * Helper serialisasi kebijakan upload dan sinkronisasi folder anak untuk DocumentPolicyRepository.
 */
internal object DocumentFolderPolicyHelper {

    fun parsePolicySnapshot(data: Map<String, Any>?): DocumentUploadPolicy {
        if (data == null) return DocumentUploadPolicy()
        val rawExts = (data["allowedExtensions"] as? List<*>)
            ?.mapNotNull { it?.toString()?.let(DocumentUploadPolicy::normalizeExtension) }
            ?.distinct()
            ?.takeIf { it.isNotEmpty() }
            ?: DocumentUploadPolicy.DEFAULT_ALLOWED_EXTENSIONS

        val rawMaxMb = (data["maxFileSizeMb"] as? Number)?.toDouble()
            ?: DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB
        val clampedMb = rawMaxMb.coerceIn(
            DocumentUploadPolicy.MIN_FILE_SIZE_MB,
            DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB
        )
        return DocumentUploadPolicy(
            allowedExtensions = rawExts,
            maxFileSizeMb = clampedMb,
            updatedByName = data["updatedByName"]?.toString().orEmpty()
        )
    }

    suspend fun resolveFolderScope(
        db: FirebaseFirestore,
        labId: String,
        explicitMajorId: String,
        explicitMajorCode: String,
        explicitScopeType: String,
        actorProfile: UserProfile?
    ): Triple<String, String, String> {
        val cleanLab = labId.trim().uppercase().ifBlank { "ALL" }
        if (cleanLab == "ALL") {
            val scopeType = explicitScopeType.ifBlank {
                if (actorProfile == null || actorProfile.isPermanentCreatorWeb || actorProfile.assignedMajorId.isBlank() || actorProfile.assignedMajorId == "ALL") {
                    LabBooking.SCOPE_SHARED_GLOBAL
                } else {
                    LabBooking.SCOPE_MAJOR_ALL
                }
            }
            val majorId = explicitMajorId.ifBlank {
                if (scopeType == LabBooking.SCOPE_SHARED_GLOBAL) Lab.SHARED_MAJOR_ID else actorProfile?.assignedMajorId.orEmpty()
            }
            val majorCode = explicitMajorCode.ifBlank {
                if (scopeType == LabBooking.SCOPE_SHARED_GLOBAL) Lab.SHARED_MAJOR_CODE else actorProfile?.assignedMajorCode.orEmpty()
            }
            return Triple(majorId, majorCode, scopeType)
        }
        val labMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, cleanLab)
        return Triple(
            explicitMajorId.ifBlank { labMeta.majorId },
            explicitMajorCode.ifBlank { labMeta.majorCode },
            LabBooking.SCOPE_LAB
        )
    }

    suspend fun syncRenamedFolderChildren(
        db: FirebaseFirestore,
        foldersCollection: CollectionReference,
        docsCollection: CollectionReference,
        folderId: String,
        cleanName: String,
        cleanLab: String,
        visibleFolders: List<DocumentFolder>,
        actorProfile: UserProfile?
    ) {
        try {
            val isPermCreator = actorProfile == null || actorProfile.isPermanentCreatorWeb
            val docsToUpdate = if (isPermCreator) {
                docsCollection.whereEqualTo("folderId", folderId).get().await().documents
            } else {
                val targetLabs = ((actorProfile?.assignedLabIds ?: emptyList()) + cleanLab + "ALL")
                    .filter { it.isNotBlank() }
                    .distinct()
                targetLabs.flatMap { lCode ->
                    docsCollection
                        .whereEqualTo("folderId", folderId)
                        .whereEqualTo("labId", lCode)
                        .whereEqualTo("uploadedBy", actorProfile!!.id)
                        .get()
                        .await()
                        .documents
                }
            }
            for (chunk in docsToUpdate.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { snap ->
                    batch.set(
                        snap.reference,
                        mapOf("folderName" to cleanName, "updatedAt" to FieldValue.serverTimestamp()),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
            val childFoldersToUpdate = visibleFolders.filter { child ->
                child.parentFolderId == folderId && (isPermCreator || child.createdBy == actorProfile?.id)
            }
            for (chunk in childFoldersToUpdate.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { child ->
                    batch.set(
                        foldersCollection.document(child.id),
                        mapOf("parentFolderName" to cleanName, "updatedAt" to FieldValue.serverTimestamp()),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
        } catch (syncErr: Exception) {
            Log.w("DocPolicyRepo", "Folder diperbarui, sinkronisasi nama folder gagal sebagian: ${syncErr.message}")
        }
    }
}
