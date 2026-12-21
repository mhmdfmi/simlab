package com.example.data.repository.documents

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabDocument
import com.example.data.model.access.UserProfile
import com.example.domain.shared.HistoryDeduplicator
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
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

data class DocumentListState(
    val documents: List<LabDocument> = emptyList(),
    val hasLoaded: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null
)

class DocumentRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val docsCollection = db.collection("documents")
    private val foldersCollection = db.collection("document_folders")
    private val policyRepository by lazy { DocumentPolicyRepository(db) }

    private data class ResolvedFolderMeta(
        val name: String,
        val folder: DocumentFolder?
    )

    fun observeDocuments(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        accessibleFolderIds: List<String>? = null,
        availableLabCodes: List<String> = emptyList(),
        userMajorId: String? = null,
        userProfile: UserProfile? = null,
        limit: Long = DEFAULT_DOC_QUERY_LIMIT
    ): Flow<List<LabDocument>> {
        return observeDocumentsState(
            labIdFilter = labIdFilter,
            allowedLabIds = allowedLabIds,
            accessibleFolderIds = accessibleFolderIds,
            availableLabCodes = availableLabCodes,
            userMajorId = userMajorId,
            userProfile = userProfile,
            limit = limit
        ).map { it.documents }
    }

    fun observeDocumentsState(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        accessibleFolderIds: List<String>? = null,
        availableLabCodes: List<String> = emptyList(),
        userMajorId: String? = null,
        userProfile: UserProfile? = null,
        limit: Long = DEFAULT_DOC_QUERY_LIMIT
    ): Flow<DocumentListState> {
        val safeLimit = limit.coerceAtLeast(1L)
        val queryLimit = safeLimit + 1L

        fun observeQuerySafe(q: Query, logLabel: String): Flow<Pair<List<LabDocument>, String?>> =
            q.snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { DocumentRecordMapper.parseMetadataSafely(it) } to (null as String?)
                }
                .catch { error ->
                    val detail = FirestoreQueryUtils.unwrapFirestoreErrorMessage(error, "Gagal memuat dokumen.")
                    Log.w("DocumentRepo", "Gagal memantau $logLabel: $detail", error)
                    emit(emptyList<LabDocument>() to detail)
                }

        if (userProfile != null && userProfile.banned) {
            return flowOf(DocumentListState(emptyList(), hasLoaded = true, hasMore = false, errorMessage = null))
        }

        if (userProfile != null && !userProfile.isPermanentCreatorWeb) {
            val queryKeys = DocumentFolder.buildUserAccessQueryKeys(userProfile, availableLabCodes)
            if (queryKeys.isEmpty()) {
                return flowOf(DocumentListState(emptyList(), hasLoaded = true, hasMore = false, errorMessage = null))
            }
            val cleanFilterLab = labIdFilter?.trim()?.uppercase().orEmpty()
            val allowedFolderSet = accessibleFolderIds?.filter { it.isNotBlank() }?.toSet()
            val queryFlows = queryKeys.chunked(10).map { chunk ->
                observeQuerySafe(
                    docsCollection
                        .whereArrayContainsAny("accessKeys", chunk)
                        .limit(queryLimit),
                    "accessKeys(${chunk.size})"
                )
            }
            return combine(queryFlows) { results ->
                val branchHitLimit = results.any { it.first.size >= queryLimit.toInt() }
                val rawDocs = HistoryDeduplicator.deduplicateDocuments(results.flatMap { it.first })
                val filtered = rawDocs.filter { doc ->
                    val matchesFolder = allowedFolderSet == null || doc.folderId.isBlank() || doc.folderId in allowedFolderSet
                    val matchesLab = cleanFilterLab.isBlank() || cleanFilterLab == "ALL" ||
                        doc.labId.equals("ALL", ignoreCase = true) ||
                        doc.labId.equals(cleanFilterLab, ignoreCase = true)
                    matchesFolder && matchesLab
                }.sortedByDescending { it.createdAt?.seconds ?: 0L }
                val hasMore = branchHitLimit || filtered.size > safeLimit.toInt()
                val firstError = if (filtered.isEmpty()) results.firstNotNullOfOrNull { it.second } else null
                DocumentListState(
                    documents = filtered.take(safeLimit.toInt()),
                    hasLoaded = true,
                    hasMore = hasMore,
                    errorMessage = firstError
                )
            }
        }

        if (accessibleFolderIds != null) {
            val cleanAllowed = (allowedLabIds ?: availableLabCodes)
                .filter { it.isNotBlank() && it != "ALL" }
                .distinct()
            val targetLabs = if (!labIdFilter.isNullOrBlank() && labIdFilter != "ALL") {
                if (allowedLabIds != null && labIdFilter !in allowedLabIds) {
                    return flowOf(DocumentListState(emptyList(), hasLoaded = true, hasMore = false, errorMessage = null))
                }
                listOf(labIdFilter, "ALL").distinct()
            } else {
                (cleanAllowed + "ALL").distinct()
            }
            val allowedFolderSet = accessibleFolderIds.filter { it.isNotBlank() }.toSet()
            return FirestoreQueryUtils.observeChunkedLabField(
                collection = docsCollection,
                labCodes = targetLabs,
                mapper = { snapshot -> snapshot.documents.mapNotNull { DocumentRecordMapper.parseMetadataSafely(it) } },
                logTag = "DocumentRepo",
                limitPerChunk = queryLimit
            ).map { list ->
                val rawHitLimit = list.size >= queryLimit.toInt()
                val deduped = HistoryDeduplicator.deduplicateDocuments(list)
                    .filter { it.folderId.isBlank() || it.folderId in allowedFolderSet }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                val hasMore = rawHitLimit || deduped.size > safeLimit.toInt()
                DocumentListState(
                    documents = deduped.take(safeLimit.toInt()),
                    hasLoaded = true,
                    hasMore = hasMore,
                    errorMessage = null
                )
            }.catch { error ->
                val detail = FirestoreQueryUtils.unwrapFirestoreErrorMessage(error, "Gagal memuat dokumen dari Firestore.")
                emit(DocumentListState(documents = emptyList(), hasLoaded = true, hasMore = false, errorMessage = detail))
            }
        }

        if (allowedLabIds != null) {
            val cleanAllowed = (allowedLabIds.filter { it.isNotBlank() && it != "ALL" } + "ALL").distinct()
            val targetLabs = if (!labIdFilter.isNullOrBlank() && labIdFilter != "ALL") {
                if (labIdFilter !in cleanAllowed) {
                    return flowOf(DocumentListState(emptyList(), hasLoaded = true, hasMore = false, errorMessage = null))
                }
                listOf(labIdFilter, "ALL").distinct()
            } else {
                cleanAllowed
            }
            return FirestoreQueryUtils.observeChunkedLabField(
                collection = docsCollection,
                labCodes = targetLabs,
                mapper = { snapshot -> snapshot.documents.mapNotNull { DocumentRecordMapper.parseMetadataSafely(it) } },
                logTag = "DocumentRepo",
                limitPerChunk = queryLimit
            ).map { list ->
                val rawHitLimit = list.size >= queryLimit.toInt()
                val deduped = HistoryDeduplicator.deduplicateDocuments(list)
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                val hasMore = rawHitLimit || deduped.size > safeLimit.toInt()
                DocumentListState(
                    documents = deduped.take(safeLimit.toInt()),
                    hasLoaded = true,
                    hasMore = hasMore,
                    errorMessage = null
                )
            }.catch { error ->
                val detail = FirestoreQueryUtils.unwrapFirestoreErrorMessage(error, "Gagal memuat dokumen dari Firestore.")
                emit(
                    DocumentListState(
                        documents = emptyList(),
                        hasLoaded = true,
                        hasMore = false,
                        errorMessage = detail
                    )
                )
            }
        }

        val query: Query = (
            if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
                docsCollection
            } else {
                docsCollection.whereIn("labId", listOf(labIdFilter, "ALL"))
            }
            )
            .limit(queryLimit)

        return query.snapshots()
            .map { snapshot ->
                val rawHitLimit = snapshot.documents.size >= queryLimit.toInt()
                val list = HistoryDeduplicator.deduplicateDocuments(
                    snapshot.documents.mapNotNull { DocumentRecordMapper.parseMetadataSafely(it) }
                ).sortedByDescending { it.createdAt?.seconds ?: 0L }
                val hasMore = rawHitLimit || list.size > safeLimit.toInt()
                DocumentListState(
                    documents = list.take(safeLimit.toInt()),
                    hasLoaded = true,
                    hasMore = hasMore,
                    errorMessage = null
                )
            }
            .catch { error ->
                val detail = FirestoreQueryUtils.unwrapFirestoreErrorMessage(error, "Gagal memuat dokumen dari Firestore.")
                Log.e("DocumentRepo", "Gagal memantau dokumen lab: $detail", error)
                emit(
                    DocumentListState(
                        documents = emptyList(),
                        hasLoaded = true,
                        hasMore = false,
                        errorMessage = detail
                    )
                )
            }
    }

    private suspend fun resolveAndVerifyFolderMeta(
        folderId: String,
        fallbackName: String,
        docLabId: String? = null,
        docCategory: String? = null
    ): ResolvedFolderMeta {
        val cleanId = folderId.trim()
        if (cleanId.isBlank()) return ResolvedFolderMeta(name = "", folder = null)
        val snap = foldersCollection.document(cleanId).get().await()
        if (!snap.exists()) {
            throw IllegalStateException("Folder tujuan tidak ditemukan di database.")
        }
        val folder = snap.toObject(DocumentFolder::class.java)?.copy(id = snap.id)
        val folderLab = snap.getString("labId").orEmpty().ifBlank { "ALL" }
        if (!docLabId.isNullOrBlank() && folderLab != "ALL" && docLabId != "ALL" && !folderLab.equals(docLabId, ignoreCase = true)) {
            throw IllegalStateException("Lab dokumen ($docLabId) tidak cocok dengan scope folder tujuan ($folderLab).")
        }
        val folderCategory = snap.getString("category").orEmpty().ifBlank { "ALL" }
        if (!docCategory.isNullOrBlank() && folderCategory != "ALL" && !folderCategory.equals(docCategory, ignoreCase = true)) {
            val catLabel = DocumentCategory.fromCode(folderCategory).displayName
            throw IllegalStateException("Kategori dokumen ($docCategory) tidak cocok dengan kategori folder tujuan ($catLabel).")
        }
        val name = snap.getString("name").orEmpty().ifBlank { fallbackName }
        return ResolvedFolderMeta(name = name, folder = folder)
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
            val folderMeta = resolveAndVerifyFolderMeta(doc.folderId, doc.folderName, doc.labId, doc.category)
            val docAccessKeys = LabDocument.buildDocAccessKeys(
                labId = doc.labId,
                folder = folderMeta.folder,
                uploadedBy = doc.uploadedBy,
                majorId = resolvedMajorId,
                scopeType = resolvedScope
            )

            val fileBytesLength = if (tempFile != null && tempFile.exists()) tempFile.length() else 0L
            val cleanFileName = doc.fileName.trim().ifBlank { "dokumen.pdf" }
            if (tempFile != null && tempFile.exists() && fileBytesLength > 0L) {
                validateAgainstUploadPolicy(cleanFileName, fileBytesLength)
            } else if (fileBytesLength > MAX_DOCUMENT_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("Ukuran berkas melebihi batas maksimal sistem 8 MB."))
            }

            val hasSourceFile = tempFile != null && tempFile.exists() && fileBytesLength > 0L
            val (uploadFile, isTempCompressed) = if (hasSourceFile) {
                DocumentFileTransferHelper.prepareCompressedFileForUpload(tempFile!!)
            } else {
                tempFile to false
            }
            try {
                val uploadBytesLength = if (uploadFile != null && uploadFile.exists()) uploadFile.length() else 0L
                val chunkCount = if (uploadBytesLength > 0L) ((uploadBytesLength + CHUNK_RAW_BYTES - 1L) / CHUNK_RAW_BYTES).toInt() else 0
                val docRef = docsCollection.document()
                val payload = DocumentRecordMapper.buildCreatePayload(
                    doc = doc,
                    majorId = resolvedMajorId,
                    majorCode = resolvedMajorCode,
                    scopeType = resolvedScope,
                    resolvedFolderName = folderMeta.name,
                    accessKeys = docAccessKeys,
                    cleanFileName = cleanFileName,
                    chunkCount = chunkCount,
                    fileBytesLength = fileBytesLength
                )
                docRef.set(payload).await()

                if (uploadFile != null && uploadFile.exists() && chunkCount > 0) {
                    try {
                        DocumentFileTransferHelper.writeFileChunks(db, docRef, doc.labId, uploadFile, CHUNK_RAW_BYTES)
                    } catch (chunkErr: Throwable) {
                        runCatching { DocumentFileTransferHelper.deleteAllChunks(db, docRef) }
                        runCatching { docRef.delete().await() }
                        throw chunkErr
                    }
                }
                Result.success(docRef.id)
            } finally {
                if (isTempCompressed) uploadFile?.delete()
            }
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
            val folderMeta = resolveAndVerifyFolderMeta(doc.folderId, doc.folderName, doc.labId, doc.category)
            val docAccessKeys = LabDocument.buildDocAccessKeys(
                labId = doc.labId,
                folder = folderMeta.folder,
                uploadedBy = doc.uploadedBy,
                majorId = resolvedMajorId,
                scopeType = resolvedScope
            )

            val docRef = docsCollection.document(doc.id)
            val hasNewFile = newTempFile != null && newTempFile.exists() && newTempFile.length() > 0L
            val cleanFileName = doc.fileName.trim().ifBlank { "dokumen.pdf" }

            val updates = mutableMapOf<String, Any>(
                "labId" to doc.labId,
                "majorId" to resolvedMajorId,
                "majorCode" to resolvedMajorCode,
                "scopeType" to resolvedScope,
                "labScopeKey" to LabDocument.computeLabScopeKey(doc.labId, resolvedMajorId, resolvedScope),
                "folderId" to doc.folderId.trim(),
                "folderName" to folderMeta.name,
                "accessKeys" to docAccessKeys,
                "title" to doc.title.trim(),
                "category" to doc.category,
                "description" to doc.description.trim(),
                "fileName" to cleanFileName,
                "fileSize" to doc.fileSize,
                "mimeType" to doc.mimeType.ifBlank { "application/pdf" },
                "reviewDueAtMs" to doc.reviewDueAtMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (hasNewFile) {
                val len = newTempFile!!.length()
                validateAgainstUploadPolicy(cleanFileName, len)
                val (uploadFile, isTempCompressed) = DocumentFileTransferHelper.prepareCompressedFileForUpload(newTempFile)
                try {
                    val uploadLen = uploadFile.length()
                    val chunkCount = ((uploadLen + CHUNK_RAW_BYTES - 1L) / CHUNK_RAW_BYTES).toInt()
                    DocumentFileTransferHelper.deleteAllChunks(db, docRef)
                    updates["fileContentBase64"] = ""
                    updates["chunkCount"] = chunkCount
                    updates["hasFileContent"] = true
                    updates["fileSizeBytes"] = len
                    docRef.update(updates).await()
                    DocumentFileTransferHelper.writeFileChunks(db, docRef, doc.labId, uploadFile, CHUNK_RAW_BYTES)
                } finally {
                    if (isTempCompressed) uploadFile.delete()
                }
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
                val docLab = docSnap.getString("labId").orEmpty().ifBlank { "ALL" }
                val docMajor = docSnap.getString("majorId").orEmpty()
                val docScope = docSnap.getString("scopeType").orEmpty()
                val docUploader = docSnap.getString("uploadedBy").orEmpty()
                val folderMeta = resolveAndVerifyFolderMeta(
                    folderId = targetFolderId,
                    fallbackName = targetFolderName,
                    docLabId = docLab,
                    docCategory = docSnap.getString("category")
                )
                val updatedAccessKeys = LabDocument.buildDocAccessKeys(
                    labId = docLab,
                    folder = folderMeta.folder,
                    uploadedBy = docUploader,
                    majorId = docMajor,
                    scopeType = docScope
                )
                docsCollection.document(docId).update(
                    mapOf(
                        "folderId" to targetFolderId.trim(),
                        "folderName" to folderMeta.name,
                        "accessKeys" to updatedAccessKeys,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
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
        const val DEFAULT_DOC_QUERY_LIMIT = 100L
        const val CHUNK_RAW_BYTES = 240 * 1024
        const val MAX_DOCUMENT_BYTES = DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_BYTES
    }
}
