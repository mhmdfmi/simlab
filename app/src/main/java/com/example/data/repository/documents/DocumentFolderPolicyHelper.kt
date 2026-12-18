package com.example.data.repository.documents

import android.util.Log
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.access.UserProfile
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreQueryUtils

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

    suspend fun syncUpdatedFolderChildren(
        db: FirebaseFirestore,
        foldersCollection: CollectionReference,
        docsCollection: CollectionReference,
        folderId: String,
        previousName: String,
        updatedFolder: DocumentFolder,
        visibleFolders: List<DocumentFolder>,
        actorProfile: UserProfile?
    ) {
        try {
            val isPermCreator = actorProfile == null || actorProfile.isPermanentCreatorWeb
            val docsToUpdate = if (isPermCreator) {
                docsCollection.whereEqualTo("folderId", folderId).get().await().documents
            } else {
                val uid = actorProfile?.id.orEmpty()
                val queryKeys = if (uid.isBlank()) emptyList() else DocumentFolder.buildUserAccessQueryKeys(actorProfile!!)
                if (uid.isBlank() || queryKeys.isEmpty()) emptyList()
                else queryKeys.chunked(10).flatMap { chunk ->
                    docsCollection.whereArrayContainsAny("accessKeys", chunk).get().await().documents
                }
                    .distinctBy { it.id }
                    .filter { it.getString("folderId") == folderId && it.getString("uploadedBy") == uid }
            }
            val renamed = !previousName.equals(updatedFolder.name, ignoreCase = false)
            for (chunk in docsToUpdate.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { snap ->
                    val docLab = snap.getString("labId").orEmpty().ifBlank { "ALL" }
                    val docMajor = snap.getString("majorId").orEmpty()
                    val docScope = snap.getString("scopeType").orEmpty()
                    val docUploader = snap.getString("uploadedBy").orEmpty()
                    val newAccessKeys = com.example.data.model.documents.LabDocument.buildDocAccessKeys(
                        labId = docLab,
                        folder = updatedFolder,
                        uploadedBy = docUploader,
                        majorId = docMajor,
                        scopeType = docScope
                    )
                    val updates = mutableMapOf<String, Any>(
                        "accessKeys" to newAccessKeys,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (renamed) {
                        updates["folderName"] = updatedFolder.name
                    }
                    batch.set(snap.reference, updates, SetOptions.merge())
                }
                batch.commit().await()
            }
            if (renamed) {
                val childFoldersToUpdate = visibleFolders.filter { child ->
                    child.parentFolderId == folderId && (isPermCreator || child.createdBy == actorProfile?.id)
                }
                for (chunk in childFoldersToUpdate.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { child ->
                        batch.set(
                            foldersCollection.document(child.id),
                            mapOf("parentFolderName" to updatedFolder.name, "updatedAt" to FieldValue.serverTimestamp()),
                            SetOptions.merge()
                        )
                    }
                    batch.commit().await()
                }
            }
        } catch (syncErr: Exception) {
            Log.w("DocPolicyRepo", "Folder diperbarui, sinkronisasi child dokumen gagal sebagian: ${syncErr.message}")
        }
    }
}
