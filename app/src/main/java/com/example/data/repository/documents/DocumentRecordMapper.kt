package com.example.data.repository.documents

import android.util.Log
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreQueryUtils

/**
 * Helper serialisasi/deserialisasi dan resolusi cakupan dokumen pada database Firestore.
 */
internal object DocumentRecordMapper {

    fun parseMetadataSafely(docSnap: DocumentSnapshot): LabDocument? {
        return try {
            val chunkCount = (docSnap.getLong("chunkCount") ?: 0L).toInt()
            val explicitHasContent = docSnap.getBoolean("hasFileContent") == true
            val legacyNotEmpty = !explicitHasContent && chunkCount == 0 && try {
                !docSnap.getString("fileContentBase64").isNullOrBlank()
            } catch (_: Throwable) {
                false
            }

            LabDocument(
                id = docSnap.id,
                labId = docSnap.getString("labId").orEmpty(),
                majorId = docSnap.getString("majorId").orEmpty(),
                majorCode = docSnap.getString("majorCode").orEmpty(),
                scopeType = docSnap.getString("scopeType").orEmpty(),
                labScopeKey = docSnap.getString("labScopeKey").orEmpty(),
                folderId = docSnap.getString("folderId").orEmpty(),
                folderName = docSnap.getString("folderName").orEmpty(),
                title = docSnap.getString("title").orEmpty().ifBlank { "Dokumen Lab" },
                category = docSnap.getString("category").orEmpty().ifBlank { DocumentCategory.SOP.code },
                description = docSnap.getString("description").orEmpty(),
                fileName = docSnap.getString("fileName").orEmpty().ifBlank { "dokumen.pdf" },
                fileSize = docSnap.getString("fileSize").orEmpty().ifBlank { "-" },
                mimeType = docSnap.getString("mimeType").orEmpty().ifBlank { "application/pdf" },
                fileContentBase64 = "",
                fileUrl = docSnap.getString("fileUrl").orEmpty(),
                chunkCount = chunkCount,
                hasFileContent = explicitHasContent || chunkCount > 0 || legacyNotEmpty,
                fileSizeBytes = docSnap.getLong("fileSizeBytes") ?: 0L,
                uploadedBy = docSnap.getString("uploadedBy").orEmpty(),
                uploadedByName = docSnap.getString("uploadedByName").orEmpty(),
                accessKeys = (docSnap.get("accessKeys") as? List<*>)?.mapNotNull { it?.toString() }.orEmpty(),
                reviewDueAtMs = docSnap.getLong("reviewDueAtMs") ?: 0L,
                isDummyData = docSnap.getBoolean("isDummyData") ?: false,
                createdAt = docSnap.getTimestamp("createdAt"),
                updatedAt = docSnap.getTimestamp("updatedAt")
            )
        } catch (t: Throwable) {
            Log.w("DocumentRepo", "Melewati dokumen corrupt ${docSnap.id}: ${t.message}")
            null
        }
    }

    suspend fun resolveDocScopeFields(db: FirebaseFirestore, doc: LabDocument): Triple<String, String, String> {
        val cleanLab = doc.labId.trim().uppercase()
        if (cleanLab.isBlank() || cleanLab == "ALL") {
            val scopeType = doc.scopeType.ifBlank {
                if (doc.majorId.isBlank() || doc.majorId == Lab.SHARED_MAJOR_ID || doc.majorId == "ALL") {
                    LabBooking.SCOPE_SHARED_GLOBAL
                } else {
                    LabBooking.SCOPE_MAJOR_ALL
                }
            }
            val majorId = if (scopeType == LabBooking.SCOPE_SHARED_GLOBAL) Lab.SHARED_MAJOR_ID else doc.majorId
            val majorCode = if (scopeType == LabBooking.SCOPE_SHARED_GLOBAL) Lab.SHARED_MAJOR_CODE else doc.majorCode.ifBlank { Lab.SHARED_MAJOR_CODE }
            return Triple(majorId, majorCode, scopeType)
        }
        val meta = FirestoreQueryUtils.resolveLabScopeMeta(db, cleanLab)
        return Triple(doc.majorId.ifBlank { meta.majorId }, doc.majorCode.ifBlank { meta.majorCode }, LabBooking.SCOPE_LAB)
    }

    fun buildCreatePayload(
        doc: LabDocument,
        majorId: String,
        majorCode: String,
        scopeType: String,
        resolvedFolderName: String,
        accessKeys: List<String>,
        cleanFileName: String,
        chunkCount: Int,
        fileBytesLength: Long
    ): Map<String, Any> = mapOf(
        "labId" to doc.labId,
        "majorId" to majorId,
        "majorCode" to majorCode,
        "scopeType" to scopeType,
        "labScopeKey" to LabDocument.computeLabScopeKey(doc.labId, majorId, scopeType),
        "folderId" to doc.folderId.trim(),
        "folderName" to resolvedFolderName,
        "title" to doc.title.trim(),
        "category" to doc.category,
        "description" to doc.description.trim(),
        "fileName" to cleanFileName,
        "fileSize" to doc.fileSize,
        "mimeType" to doc.mimeType.ifBlank { "application/pdf" },
        "fileContentBase64" to "",
        "fileUrl" to doc.fileUrl,
        "chunkCount" to chunkCount,
        "hasFileContent" to (chunkCount > 0),
        "fileSizeBytes" to fileBytesLength,
        "uploadedBy" to doc.uploadedBy,
        "uploadedByName" to doc.uploadedByName,
        "accessKeys" to accessKeys,
        "reviewDueAtMs" to doc.reviewDueAtMs.coerceAtLeast(0L),
        "isDummyData" to doc.isDummyData,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    suspend fun seedInitialDocsIfEmpty(db: FirebaseFirestore) {
        val docsCollection = db.collection("documents")
        try {
            val snapshot = try {
                docsCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }
            if (!snapshot.isEmpty) return

            val sampleDocs = listOf(
                LabDocument(labId = "TKJ1", majorId = "major_tkj", majorCode = "TKJ", scopeType = LabBooking.SCOPE_LAB, title = "SOP Pemakaian Laboratorium TKJ 1", category = DocumentCategory.SOP.code, description = "Prosedur operasional baku pemakaian perangkat komputer & router", fileName = "SOP_Lab_TKJ1.pdf", fileSize = "1.8 MB", isDummyData = true, uploadedByName = "Staf Lab"),
                LabDocument(labId = "TKJ2", majorId = "major_tkj", majorCode = "TKJ", scopeType = LabBooking.SCOPE_LAB, title = "Modul Praktikum Penyambungan Fiber Optik", category = DocumentCategory.PANDUAN.code, description = "Panduan K3 dan teknik splicing kabel serat optik kelas XI & XII", fileName = "Modul_Splicing_FO.pdf", fileSize = "4.2 MB", isDummyData = true, uploadedByName = "Kepala Lab"),
                LabDocument(labId = "SRV", majorId = "major_tkj", majorCode = "TKJ", scopeType = LabBooking.SCOPE_LAB, title = "Berita Acara Maintenance Server & Backup", category = DocumentCategory.BERITA_ACARA.code, description = "Dokumen verifikasi pemeliharaan berkala server ujian sekolah", fileName = "Berita_Acara_Server.pdf", fileSize = "850 KB", isDummyData = true, uploadedByName = "Kaprog TKJ"),
                LabDocument(labId = "TIK", majorId = Lab.SHARED_MAJOR_ID, majorCode = Lab.SHARED_MAJOR_CODE, scopeType = LabBooking.SCOPE_LAB, title = "Tata Tertib dan Disiplin Lab Bersama", category = DocumentCategory.TATA_TERTIB.code, description = "Aturan penggunaan ruang bersama lintas jurusan", fileName = "Tata_Tertib_Lab.pdf", fileSize = "620 KB", isDummyData = true, uploadedByName = "Kepala Lab")
            )
            val batch = db.batch()
            for (doc in sampleDocs) {
                val ref = docsCollection.document()
                val keys = LabDocument.buildDocAccessKeys(
                    labId = doc.labId,
                    folder = null,
                    uploadedBy = "system-seed",
                    majorId = doc.majorId,
                    scopeType = doc.scopeType
                )
                batch.set(
                    ref,
                    mapOf(
                        "labId" to doc.labId,
                        "majorId" to doc.majorId,
                        "majorCode" to doc.majorCode,
                        "scopeType" to doc.scopeType,
                        "labScopeKey" to LabDocument.computeLabScopeKey(doc.labId, doc.majorId, doc.scopeType),
                        "folderId" to "",
                        "folderName" to "",
                        "title" to doc.title,
                        "category" to doc.category,
                        "description" to doc.description,
                        "fileName" to doc.fileName,
                        "fileSize" to doc.fileSize,
                        "mimeType" to "application/pdf",
                        "fileContentBase64" to "",
                        "fileUrl" to "",
                        "chunkCount" to 0,
                        "hasFileContent" to false,
                        "fileSizeBytes" to 0L,
                        "isDummyData" to true,
                        "uploadedBy" to "system-seed",
                        "uploadedByName" to doc.uploadedByName,
                        "accessKeys" to keys,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal seed dokumen awal", t)
        }
    }
}
