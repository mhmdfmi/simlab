package com.example.data.repository

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentUploadPolicy
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.LabDocument
import com.example.domain.HistoryDeduplicator
import com.example.util.DocumentFileTransferHelper
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

data class DocumentListState(
    val documents: List<LabDocument> = emptyList(),
    val errorMessage: String? = null
)

class DocumentRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val docsCollection = db.collection("documents")
    private val foldersCollection = db.collection("document_folders")
    private val policyRepository by lazy { DocumentPolicyRepository(db) }

    fun observeDocuments(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        accessibleFolderIds: List<String>? = null,
        availableLabCodes: List<String> = emptyList(),
        userMajorId: String? = null
    ): Flow<List<LabDocument>> {
        return observeDocumentsState(
            labIdFilter = labIdFilter,
            allowedLabIds = allowedLabIds,
            accessibleFolderIds = accessibleFolderIds,
            availableLabCodes = availableLabCodes,
            userMajorId = userMajorId
        ).map { it.documents }
    }

    fun observeDocumentsState(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        accessibleFolderIds: List<String>? = null,
        availableLabCodes: List<String> = emptyList(),
        userMajorId: String? = null
    ): Flow<DocumentListState> {
        if (accessibleFolderIds != null) {
            val targetFolders = (listOf("") + accessibleFolderIds.filter { it.isNotBlank() }).distinct()
            val targetLabs: List<String> = when {
                !labIdFilter.isNullOrBlank() && labIdFilter != "ALL" -> {
                    if (allowedLabIds != null && labIdFilter !in allowedLabIds) {
                        return flowOf(DocumentListState(emptyList(), null))
                    }
                    listOf(labIdFilter, "ALL").distinct()
                }
                allowedLabIds != null -> {
                    (allowedLabIds.filter { it.isNotBlank() && it != "ALL" } + "ALL").distinct()
                }
                else -> {
                    (availableLabCodes.filter { it.isNotBlank() && it != "ALL" } + "ALL").distinct()
                }
            }

            fun observeQuerySafe(q: Query, logLabel: String): Flow<Pair<List<LabDocument>, String?>> =
                q.snapshots()
                    .map { snapshot ->
                        snapshot.documents.mapNotNull { DocumentRecordMapper.parseMetadataSafely(it) } to (null as String?)
                    }
                    .catch { error ->
                        Log.w("DocumentRepo", "Gagal memantau $logLabel: ${error.message}")
                        emit(emptyList<LabDocument>() to (error.localizedMessage ?: "Gagal memuat dokumen."))
                    }

            val cleanMajor = userMajorId?.trim().orEmpty()
            val queryFlows = mutableListOf<Flow<Pair<List<LabDocument>, String?>>>()
            for (folderId in targetFolders) {
                for (labCode in targetLabs) {
                    if (labCode == "ALL" && cleanMajor.isNotBlank()) {
                        queryFlows += observeQuerySafe(
                            docsCollection
                                .whereEqualTo("folderId", folderId)
                                .whereEqualTo("labId", "ALL")
                                .whereEqualTo("scopeType", LabBooking.SCOPE_SHARED_GLOBAL),
                            "folder=$folderId lab=ALL global"
                        )
                        queryFlows += observeQuerySafe(
                            docsCollection
                                .whereEqualTo("folderId", folderId)
                                .whereEqualTo("labId", "ALL")
                                .whereEqualTo("majorId", cleanMajor),
                            "folder=$folderId lab=ALL major=$cleanMajor"
                        )
                        queryFlows += observeQuerySafe(
                            docsCollection
                                .whereEqualTo("folderId", folderId)
                                .whereEqualTo("labId", "ALL")
                                .whereEqualTo("majorId", Lab.SHARED_MAJOR_ID),
                            "folder=$folderId lab=ALL shared"
                        )
                    } else {
                        queryFlows += observeQuerySafe(
                            docsCollection
                                .whereEqualTo("folderId", folderId)
                                .whereEqualTo("labId", labCode),
                            "folder=$folderId lab=$labCode"
                        )
                    }
                }
            }

            if (queryFlows.isEmpty()) {
                return flowOf(DocumentListState(emptyList(), null))
            }

            return combine(queryFlows) { results ->
                val docs = HistoryDeduplicator.deduplicateDocuments(results.flatMap { it.first })
                val firstError = if (docs.isEmpty()) results.firstNotNullOfOrNull { it.second } else null
                DocumentListState(documents = docs, errorMessage = firstError)
            }
        }

        if (allowedLabIds != null) {
            val cleanAllowed = (allowedLabIds.filter { it.isNotBlank() && it != "ALL" } + "ALL").distinct()
            val targetLabs = if (!labIdFilter.isNullOrBlank() && labIdFilter != "ALL") {
                if (labIdFilter !in cleanAllowed) return flowOf(DocumentListState(emptyList(), null))
                listOf(labIdFilter, "ALL").distinct()
            } else {
                cleanAllowed
            }
            return FirestoreQueryUtils.observeChunkedLabField(
                collection = docsCollection,
                labCodes = targetLabs,
                mapper = { snapshot -> snapshot.documents.mapNotNull { DocumentRecordMapper.parseMetadataSafely(it) } },
                logTag = "DocumentRepo"
            ).map { list ->
                DocumentListState(
                    documents = HistoryDeduplicator.deduplicateDocuments(list),
                    errorMessage = null
                )
            }.catch { error ->
                emit(
                    DocumentListState(
                        documents = emptyList(),
                        errorMessage = error.localizedMessage ?: "Gagal memuat dokumen dari Firestore."
                    )
                )
            }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            docsCollection
        } else {
            docsCollection.whereIn("labId", listOf(labIdFilter, "ALL"))
        }

        return query.snapshots()
            .map { snapshot ->
                val list = HistoryDeduplicator.deduplicateDocuments(
                    snapshot.documents.mapNotNull { DocumentRecordMapper.parseMetadataSafely(it) }
                )
                DocumentListState(documents = list, errorMessage = null)
            }
            .catch { error ->
                Log.e("DocumentRepo", "Gagal memantau dokumen lab", error)
                emit(
                    DocumentListState(
                        documents = emptyList(),
                        errorMessage = error.localizedMessage ?: "Gagal memuat dokumen dari Firestore."
                    )
                )
            }
    }

    private suspend fun resolveAndVerifyFolderName(
        folderId: String,
        fallbackName: String,
        docLabId: String? = null,
        docCategory: String? = null
    ): String {
        if (folderId.isBlank()) return ""
        val snap = foldersCollection.document(folderId).get().await()
        if (!snap.exists()) {
            throw IllegalStateException("Folder tujuan tidak ditemukan di database.")
        }
        val folderLab = snap.getString("labId").orEmpty().ifBlank { "ALL" }
        if (!docLabId.isNullOrBlank() && folderLab != "ALL" && docLabId != "ALL" && !folderLab.equals(docLabId, ignoreCase = true)) {
            throw IllegalStateException("Lab dokumen ($docLabId) tidak cocok dengan scope folder tujuan ($folderLab).")
        }
        val folderCategory = snap.getString("category").orEmpty().ifBlank { "ALL" }
        if (!docCategory.isNullOrBlank() && folderCategory != "ALL" && !folderCategory.equals(docCategory, ignoreCase = true)) {
            val catLabel = DocumentCategory.fromCode(folderCategory).displayName
            throw IllegalStateException("Kategori dokumen ($docCategory) tidak cocok dengan kategori folder tujuan ($catLabel).")
        }
        return snap.getString("name").orEmpty().ifBlank { fallbackName }
    }

    private suspend fun validateAgainstUploadPolicy(fileName: String, fileBytesLength: Long) {
        if (fileBytesLength > MAX_DOCUMENT_BYTES) {
            throw IllegalArgumentException("Ukuran berkas melebihi batas maksimal sistem 8 MB untuk penyimpanan Firestore.")
        }
        val policy = policyRepository.getUploadPolicyOnce()
        val effectiveMaxBytes = minOf(policy.maxFileSizeBytes, MAX_DOCUMENT_BYTES)
        if (fileBytesLength > effectiveMaxBytes) {
            throw IllegalArgumentException(
                "Ukuran berkas melebihi batas kapasitas maksimal yang ditetapkan (${policy.maxFileSizeLabel}, batas sistem 8 MB)."
            )
        }
        val ext = DocumentUploadPolicy.extractExtension(fileName)
        if (ext.isBlank() || !policy.isExtensionAllowed(fileName)) {
            throw IllegalArgumentException(
                "Ekstensi berkas '${if (ext.isBlank()) "tanpa ekstensi" else ".$ext"}' tidak diizinkan untuk diunggah. " +
                    "Ekstensi diizinkan: ${policy.allowedExtensionsSummary}"
            )
        }
    }

    suspend fun addDocumentFromFile(doc: LabDocument, tempFile: File?): Result<String> = withContext(Dispatchers.IO) {
        try {
            require(doc.title.trim().isNotBlank()) { "Judul dokumen wajib diisi." }
            val (resolvedMajorId, resolvedMajorCode, resolvedScope) = DocumentRecordMapper.resolveDocScopeFields(db, doc)
            val resolvedFolderName = resolveAndVerifyFolderName(doc.folderId, doc.folderName, doc.labId, doc.category)

            val fileBytesLength = if (tempFile != null && tempFile.exists()) tempFile.length() else 0L
            val cleanFileName = doc.fileName.trim().ifBlank { "dokumen.pdf" }
            if (tempFile != null && tempFile.exists() && fileBytesLength > 0L) {
                validateAgainstUploadPolicy(cleanFileName, fileBytesLength)
            } else if (fileBytesLength > MAX_DOCUMENT_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("Ukuran berkas melebihi batas maksimal sistem 8 MB."))
            }

            val chunkCount = if (fileBytesLength > 0L) ((fileBytesLength + CHUNK_RAW_BYTES - 1L) / CHUNK_RAW_BYTES).toInt() else 0
            val docRef = docsCollection.document()
            val payload = DocumentRecordMapper.buildCreatePayload(
                doc = doc,
                majorId = resolvedMajorId,
                majorCode = resolvedMajorCode,
                scopeType = resolvedScope,
                resolvedFolderName = resolvedFolderName,
                cleanFileName = cleanFileName,
                chunkCount = chunkCount,
                fileBytesLength = fileBytesLength
            )
            docRef.set(payload).await()

            if (tempFile != null && tempFile.exists() && chunkCount > 0) {
                try {
                    DocumentFileTransferHelper.writeFileChunks(db, docRef, doc.labId, tempFile, CHUNK_RAW_BYTES)
                } catch (chunkErr: Throwable) {
                    runCatching { DocumentFileTransferHelper.deleteAllChunks(db, docRef) }
                    runCatching { docRef.delete().await() }
                    throw chunkErr
                }
            }
            Result.success(docRef.id)
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal menyimpan dokumen ke Firestore", t)
            Result.failure(if (t is Exception) t else RuntimeException(t.message ?: "Terjadi kesalahan saat mengunggah.", t))
        }
    }

    suspend fun updateDocumentFromFile(doc: LabDocument, newTempFile: File?): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            require(doc.id.isNotBlank()) { "ID dokumen tidak valid." }
            require(doc.title.trim().isNotBlank()) { "Judul dokumen wajib diisi." }
            val (resolvedMajorId, resolvedMajorCode, resolvedScope) = DocumentRecordMapper.resolveDocScopeFields(db, doc)
            val resolvedFolderName = resolveAndVerifyFolderName(doc.folderId, doc.folderName, doc.labId, doc.category)

            val docRef = docsCollection.document(doc.id)
            val hasNewFile = newTempFile != null && newTempFile.exists() && newTempFile.length() > 0L
            val cleanFileName = doc.fileName.trim().ifBlank { "dokumen.pdf" }

            val updates = mutableMapOf<String, Any>(
                "labId" to doc.labId,
                "majorId" to resolvedMajorId,
                "majorCode" to resolvedMajorCode,
                "scopeType" to resolvedScope,
                "folderId" to doc.folderId.trim(),
                "folderName" to resolvedFolderName,
                "title" to doc.title.trim(),
                "category" to doc.category,
                "description" to doc.description.trim(),
                "fileName" to cleanFileName,
                "fileSize" to doc.fileSize,
                "mimeType" to doc.mimeType.ifBlank { "application/pdf" },
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (hasNewFile) {
                val len = newTempFile!!.length()
                validateAgainstUploadPolicy(cleanFileName, len)
                val chunkCount = ((len + CHUNK_RAW_BYTES - 1L) / CHUNK_RAW_BYTES).toInt()
                DocumentFileTransferHelper.deleteAllChunks(db, docRef)
                updates["fileContentBase64"] = ""
                updates["chunkCount"] = chunkCount
                updates["hasFileContent"] = true
                updates["fileSizeBytes"] = len
                docRef.update(updates).await()
                DocumentFileTransferHelper.writeFileChunks(db, docRef, doc.labId, newTempFile, CHUNK_RAW_BYTES)
            } else {
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal memperbarui dokumen", t)
            Result.failure(if (t is Exception) t else RuntimeException(t.message ?: "Gagal memperbarui dokumen.", t))
        }
    }

    suspend fun moveDocumentToFolder(docId: String, targetFolderId: String, targetFolderName: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                require(docId.isNotBlank()) { "ID dokumen tidak valid." }
                val docSnap = docsCollection.document(docId).get().await()
                val resolvedName = resolveAndVerifyFolderName(
                    folderId = targetFolderId,
                    fallbackName = targetFolderName,
                    docLabId = docSnap.getString("labId"),
                    docCategory = docSnap.getString("category")
                )
                docsCollection.document(docId).update(
                    mapOf("folderId" to targetFolderId.trim(), "folderName" to resolvedName, "updatedAt" to FieldValue.serverTimestamp())
                ).await()
                Result.success(Unit)
            } catch (t: Throwable) {
                Log.e("DocumentRepo", "Gagal memindahkan dokumen ke folder", t)
                Result.failure(if (t is Exception) t else RuntimeException(t.message ?: "Gagal memindahkan folder dokumen.", t))
            }
        }

    suspend fun downloadDocumentToFile(doc: LabDocument, targetFile: File): Result<File> = withContext(Dispatchers.IO) {
        try {
            val outFile = DocumentFileTransferHelper.assembleDocumentToFile(docsCollection.document(doc.id), doc, targetFile)
            Result.success(outFile)
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal mengunduh dokumen ${doc.id}", t)
            Result.failure(if (t is Exception) t else RuntimeException(t.message ?: "Gagal mengunduh berkas.", t))
        }
    }

    suspend fun addDocument(doc: LabDocument): Result<String> {
        return try {
            require(doc.title.trim().isNotBlank()) { "Judul dokumen wajib diisi." }
            if (doc.fileContentBase64.isNotBlank()) {
                val rawBytes = Base64.decode(doc.fileContentBase64, Base64.DEFAULT)
                val temp = File.createTempFile("doc_inline_", ".bin")
                return try {
                    temp.writeBytes(rawBytes)
                    addDocumentFromFile(doc, temp)
                } finally {
                    temp.delete()
                }
            }
            addDocumentFromFile(doc, null)
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal menyimpan dokumen", t)
            Result.failure(if (t is Exception) t else RuntimeException(t.message, t))
        }
    }

    suspend fun updateDocument(doc: LabDocument): Result<Unit> {
        return try {
            require(doc.id.isNotBlank()) { "ID dokumen tidak valid." }
            require(doc.title.trim().isNotBlank()) { "Judul dokumen wajib diisi." }
            if (doc.fileContentBase64.isNotBlank()) {
                val rawBytes = Base64.decode(doc.fileContentBase64, Base64.DEFAULT)
                val temp = File.createTempFile("doc_upd_", ".bin")
                return try {
                    temp.writeBytes(rawBytes)
                    updateDocumentFromFile(doc, temp)
                } finally {
                    temp.delete()
                }
            }
            updateDocumentFromFile(doc, null)
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal memperbarui dokumen", t)
            Result.failure(if (t is Exception) t else RuntimeException(t.message, t))
        }
    }

    suspend fun deleteDocument(docId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val docRef = docsCollection.document(docId)
            DocumentFileTransferHelper.deleteAllChunks(db, docRef)
            docRef.delete().await()
            Result.success(Unit)
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal menghapus dokumen", t)
            Result.failure(if (t is Exception) t else RuntimeException(t.message, t))
        }
    }

    suspend fun clearDummyData(): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val refs = mutableSetOf<DocumentReference>()
            val snap1 = runCatching { docsCollection.whereEqualTo("isDummyData", true).get(Source.SERVER).await() }
                .getOrElse { docsCollection.whereEqualTo("isDummyData", true).get().await() }
            snap1.documents.forEach { refs.add(it.reference) }
            val snap2 = runCatching { docsCollection.whereEqualTo("uploadedBy", "system-seed").get(Source.SERVER).await() }
                .getOrElse { docsCollection.whereEqualTo("uploadedBy", "system-seed").get().await() }
            snap2.documents.forEach { refs.add(it.reference) }

            val list = refs.toList()
            for (ref in list) runCatching { DocumentFileTransferHelper.deleteAllChunks(db, ref) }
            for (chunk in list.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            Result.success(list.size)
        } catch (t: Throwable) {
            Log.e("DocumentRepo", "Gagal membersihkan dokumen dummy", t)
            Result.failure(if (t is Exception) t else RuntimeException(t.message, t))
        }
    }

    suspend fun seedInitialDocsIfEmpty() {
        DocumentRecordMapper.seedInitialDocsIfEmpty(db)
    }

    companion object {
        const val CHUNK_RAW_BYTES = 240 * 1024
        const val MAX_DOCUMENT_BYTES = DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_BYTES
    }
}
