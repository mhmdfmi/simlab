package com.example.data.repository.documents

import android.content.Context
import android.util.Log
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

data class FolderListState(
    val folders: List<DocumentFolder> = emptyList(),
    val hasLoaded: Boolean = false,
    val errorMessage: String? = null
)

class DocumentPolicyRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val foldersCollection = db.collection("document_folders")
    private val docsCollection = db.collection("documents")
    private val policyDoc = db.collection("system_config").document("document_policy")

    fun observeUploadPolicy(): Flow<DocumentUploadPolicy> {
        return policyDoc.snapshots()
            .map { snap -> DocumentFolderPolicyHelper.parsePolicySnapshot(snap.data) }
            .catch { error ->
                Log.w("DocPolicyRepo", "Gagal memantau kebijakan upload dokumen: ${error.message}")
                emit(DocumentUploadPolicy())
            }
    }

    suspend fun getUploadPolicyOnce(forceRefresh: Boolean = false): DocumentUploadPolicy {
        return try {
            val snap = FirestoreQueryUtils.getDocumentCacheFirstWithTtl(
                docRef = policyDoc,
                logTag = "DocPolicyRepo",
                documentPath = "system_config/document_policy",
                ttlMs = FirestoreQueryUtils.DEFAULT_POLICY_TTL_MS,
                forceRefresh = forceRefresh
            )
            DocumentFolderPolicyHelper.parsePolicySnapshot(snap.data)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            Log.w(
                "DocPolicyRepo",
                "Gagal membaca kebijakan upload [code=$codeName, cat=$category, op=GET, path=system_config/document_policy]: ${e.message}"
            )
            DocumentUploadPolicy()
        }
    }

    suspend fun updateUploadPolicy(
        allowedExtensions: List<String>,
        maxFileSizeMb: Double,
        actorId: String,
        actorName: String
    ): Result<Unit> {
        return try {
            val cleanExts = allowedExtensions
                .mapNotNull { DocumentUploadPolicy.normalizeExtension(it) }
                .distinct()
            require(cleanExts.isNotEmpty()) { "Minimal 1 ekstensi berkas yang diizinkan harus dipilih (contoh: pdf)." }
            require(cleanExts.size <= 50) { "Maksimal 50 ekstensi berkas yang dapat dikonfigurasi." }
            require(!maxFileSizeMb.isNaN() && maxFileSizeMb >= DocumentUploadPolicy.MIN_FILE_SIZE_MB) {
                "Kapasitas maksimal minimal ${DocumentUploadPolicy.MIN_FILE_SIZE_MB} MB."
            }
            require(maxFileSizeMb <= DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB) {
                "Kapasitas maksimal tidak boleh melebihi batas sistem 8 MB."
            }

            val payload = mapOf(
                "allowedExtensions" to cleanExts,
                "maxFileSizeMb" to maxFileSizeMb,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            policyDoc.set(payload, SetOptions.merge()).await()
            FirestoreQueryUtils.invalidateCacheKey("doc:system_config/document_policy")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("DocPolicyRepo", "Gagal memperbarui kebijakan upload dokumen", e)
            Result.failure(e)
        }
    }

    fun observeAllFolders(limit: Long = DEFAULT_FOLDER_QUERY_LIMIT): Flow<List<DocumentFolder>> =
        observeAllFoldersState(limit = limit).map { it.folders }

    fun observeAllFoldersState(limit: Long = DEFAULT_FOLDER_QUERY_LIMIT): Flow<FolderListState> {
        val safeLimit = limit.coerceAtLeast(1L)
        return foldersCollection
            .limit(safeLimit)
            .snapshots()
            .map { snapshot ->
                val list = snapshot.toObjects(DocumentFolder::class.java)
                    .distinctBy { it.id }
                    .sortedWith(compareBy<DocumentFolder>({ !it.isSystemDefault }, { it.name.lowercase() }))
                FolderListState(folders = list, hasLoaded = true)
            }
            .catch { error ->
                val detail = FirestoreQueryUtils.unwrapFirestoreErrorMessage(error, "Gagal memuat daftar folder dokumen.")
                Log.w("DocPolicyRepo", "Gagal memantau semua folder: $detail", error)
                emit(
                    FolderListState(
                        folders = emptyList(),
                        hasLoaded = true,
                        errorMessage = detail
                    )
                )
            }
    }

    fun observeAccessibleFolders(
        userProfile: UserProfile?,
        scopedLabCodes: List<String> = emptyList(),
        labs: List<Lab> = emptyList(),
        limit: Long = DEFAULT_FOLDER_QUERY_LIMIT
    ): Flow<List<DocumentFolder>> =
        observeAccessibleFoldersState(userProfile, scopedLabCodes, labs, limit = limit).map { it.folders }

    fun observeAccessibleFoldersState(
        userProfile: UserProfile?,
        scopedLabCodes: List<String> = emptyList(),
        labs: List<Lab> = emptyList(),
        limit: Long = DEFAULT_FOLDER_QUERY_LIMIT
    ): Flow<FolderListState> {
        if (userProfile == null || userProfile.banned) return flowOf(FolderListState(emptyList(), hasLoaded = true))
        if (userProfile.isPermanentCreatorWeb) return observeAllFoldersState(limit = limit)

        val queryKeys = DocumentFolder.buildUserAccessQueryKeys(userProfile, scopedLabCodes)
        if (queryKeys.isEmpty()) return flowOf(FolderListState(emptyList(), hasLoaded = true))

        val safeLimit = limit.coerceAtLeast(1L)
        val flows = queryKeys.chunked(10).map { chunk ->
            foldersCollection
                .whereArrayContainsAny("accessKeys", chunk)
                .limit(safeLimit)
                .snapshots()
                .map { snap -> snap.toObjects(DocumentFolder::class.java) to (null as String?) }
                .catch { error ->
                    val detail = FirestoreQueryUtils.unwrapFirestoreErrorMessage(error, "Gagal memuat folder dokumen.")
                    Log.w("DocPolicyRepo", "Gagal memantau folder akses pengguna: $detail", error)
                    emit(emptyList<DocumentFolder>() to detail)
                }
        }

        return combine(flows) { arrays ->
            val filtered = arrays.flatMap { it.first }
                .filter { it.canUserAccess(userProfile, labs) }
                .distinctBy { it.id }
                .sortedWith(compareBy<DocumentFolder>({ !it.isSystemDefault }, { it.name.lowercase() }))
            val firstError = if (filtered.isEmpty()) arrays.firstNotNullOfOrNull { it.second } else null
            FolderListState(folders = filtered, hasLoaded = true, errorMessage = firstError)
        }
    }

    private suspend fun fetchVisibleFoldersOnce(actorProfile: UserProfile?): List<DocumentFolder> {
        if (actorProfile == null || actorProfile.isPermanentCreatorWeb) {
            return foldersCollection.get().await().toObjects(DocumentFolder::class.java).distinctBy { it.id }
        }
        val queryKeys = DocumentFolder.buildUserAccessQueryKeys(actorProfile)
        if (queryKeys.isEmpty()) return emptyList()
        val collected = mutableListOf<DocumentFolder>()
        for (chunk in queryKeys.chunked(10)) {
            val snap = foldersCollection.whereArrayContainsAny("accessKeys", chunk).get().await()
            collected += snap.toObjects(DocumentFolder::class.java)
        }
        return collected.filter { it.canUserAccess(actorProfile) }.distinctBy { it.id }
    }

    private suspend fun fetchLinkedDocsCount(
        folderId: String,
        folderLabId: String,
        actorProfile: UserProfile?
    ): Int {
        if (actorProfile == null || actorProfile.isPermanentCreatorWeb) {
            return try {
                docsCollection.whereEqualTo("folderId", folderId)
                    .count()
                    .get(AggregateSource.SERVER)
                    .await()
                    .count
                    .toInt()
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                Log.w("DocPolicyRepo", "Agregasi count folder '$folderId' gagal, fallback ke get(): ${e.message}")
                docsCollection.whereEqualTo("folderId", folderId).get().await().size()
            }
        }
        val extraLabs = if (folderLabId.isNotBlank() && folderLabId != "ALL") listOf(folderLabId) else emptyList()
        val queryKeys = DocumentFolder.buildUserAccessQueryKeys(actorProfile, extraLabs)
        if (queryKeys.isEmpty()) return 0
        val seenIds = mutableSetOf<String>()
        for (chunk in queryKeys.chunked(10)) {
            val snap = docsCollection.whereArrayContainsAny("accessKeys", chunk).get().await()
            snap.documents
                .filter { it.getString("folderId") == folderId }
                .forEach { seenIds.add(it.id) }
        }
        return seenIds.size
    }

    suspend fun addFolder(
        name: String,
        description: String,
        labId: String,
        allowedRoles: List<String>,
        allowedUserIds: List<String>,
        actorId: String,
        actorName: String,
        parentFolderId: String = "",
        actorProfile: UserProfile? = null,
        category: String = DocumentFolder.CATEGORY_ALL,
        majorId: String = "",
        majorCode: String = "",
        scopeType: String = "",
        allowExport: Boolean = true
    ): Result<String> {
        return try {
            val cleanName = name.trim()
            require(cleanName.isNotBlank()) { "Nama folder wajib diisi." }
            require(cleanName.length <= 80) { "Nama folder maksimal 80 karakter." }
            val cleanLab = labId.trim().uppercase().ifBlank { "ALL" }
            val cleanCategory = DocumentFolder.normalizeCategory(category)
            val cleanParentId = parentFolderId.trim()
            val (resolvedMajorId, resolvedMajorCode, resolvedScopeType) =
                DocumentFolderPolicyHelper.resolveFolderScope(db, cleanLab, majorId, majorCode, scopeType, actorProfile)

            var resolvedParentName = ""
            if (cleanParentId.isNotBlank()) {
                val parent = foldersCollection.document(cleanParentId).get().await().toObject(DocumentFolder::class.java)
                    ?: return Result.failure(IllegalStateException("Folder induk tidak ditemukan."))
                if (parent.labId != "ALL" && parent.labId != cleanLab) {
                    return Result.failure(IllegalStateException("Scope lab subfolder ($cleanLab) harus sesuai dengan folder induk (${parent.labId})."))
                }
                val parentCategory = DocumentFolder.normalizeCategory(parent.category)
                if (parentCategory != DocumentFolder.CATEGORY_ALL && cleanCategory != parentCategory) {
                    return Result.failure(IllegalStateException("Kategori subfolder ($cleanCategory) harus sesuai dengan folder induk (${parent.categoryDisplayLabel()})."))
                }
                resolvedParentName = parent.name
            }

            val visibleFolders = fetchVisibleFoldersOnce(actorProfile)
            val duplicate = visibleFolders.any {
                it.name.trim().equals(cleanName, ignoreCase = true) &&
                    it.labId.trim().equals(cleanLab, ignoreCase = true) &&
                    it.parentFolderId.trim() == cleanParentId &&
                    it.majorId == resolvedMajorId
            }
            if (duplicate) {
                return Result.failure(IllegalStateException("Folder '$cleanName' pada scope $cleanLab sudah terdaftar di lokasi ini."))
            }

            val cleanRoles = (allowedRoles.map { it.trim().lowercase() }.filter { it.isNotBlank() } + "creator_web").distinct()
            val cleanUsers = allowedUserIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val accessKeys = DocumentFolder.buildAccessKeys(
                labId = cleanLab,
                allowedRoles = cleanRoles,
                allowedUserIds = cleanUsers,
                createdBy = actorId,
                majorId = resolvedMajorId,
                scopeType = resolvedScopeType
            )

            val docRef = foldersCollection.document()
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim(),
                    "labId" to cleanLab,
                    "majorId" to resolvedMajorId,
                    "majorCode" to resolvedMajorCode,
                    "scopeType" to resolvedScopeType,
                    "category" to cleanCategory,
                    "parentFolderId" to cleanParentId,
                    "parentFolderName" to resolvedParentName,
                    "allowedRoles" to cleanRoles,
                    "allowedUserIds" to cleanUsers,
                    "accessKeys" to accessKeys,
                    "allowExport" to allowExport,
                    "isSystemDefault" to false,
                    "createdBy" to actorId,
                    "createdByName" to actorName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("DocPolicyRepo", "Gagal menambah folder dokumen", e)
            Result.failure(e)
        }
    }

    suspend fun updateFolder(
        folderId: String,
        name: String,
        description: String,
        labId: String,
        allowedRoles: List<String>,
        allowedUserIds: List<String>,
        parentFolderId: String? = null,
        actorProfile: UserProfile? = null,
        category: String? = null,
        majorId: String = "",
        majorCode: String = "",
        scopeType: String = "",
        allowExport: Boolean? = null
    ): Result<Unit> {
        return try {
            require(folderId.isNotBlank()) { "ID folder tidak valid." }
            val cleanName = name.trim()
            require(cleanName.isNotBlank()) { "Nama folder wajib diisi." }
            require(cleanName.length <= 80) { "Nama folder maksimal 80 karakter." }
            val cleanLab = labId.trim().uppercase().ifBlank { "ALL" }

            val docRef = foldersCollection.document(folderId)
            val current = docRef.get().await().toObject(DocumentFolder::class.java)
                ?: return Result.failure(IllegalStateException("Folder tidak ditemukan."))

            val (resolvedMajorId, resolvedMajorCode, resolvedScopeType) =
                DocumentFolderPolicyHelper.resolveFolderScope(
                    db = db,
                    labId = cleanLab,
                    explicitMajorId = majorId.ifBlank { current.majorId },
                    explicitMajorCode = majorCode.ifBlank { current.majorCode },
                    explicitScopeType = scopeType.ifBlank { current.scopeType },
                    actorProfile = actorProfile
                )

            val cleanCategory = DocumentFolder.normalizeCategory(category ?: current.category)
            val targetParentId = (parentFolderId ?: current.parentFolderId).trim()
            if (targetParentId == folderId) {
                return Result.failure(IllegalArgumentException("Folder tidak dapat menjadi induk bagi dirinya sendiri."))
            }

            var resolvedParentName = ""
            if (targetParentId.isNotBlank()) {
                val parent = foldersCollection.document(targetParentId).get().await().toObject(DocumentFolder::class.java)
                    ?: return Result.failure(IllegalStateException("Folder induk tidak ditemukan."))
                if (parent.labId != "ALL" && parent.labId != cleanLab) {
                    return Result.failure(IllegalStateException("Scope lab subfolder ($cleanLab) harus sesuai dengan folder induk (${parent.labId})."))
                }
                val parentCategory = DocumentFolder.normalizeCategory(parent.category)
                if (parentCategory != DocumentFolder.CATEGORY_ALL && cleanCategory != parentCategory) {
                    return Result.failure(IllegalStateException("Kategori subfolder ($cleanCategory) harus sesuai dengan folder induk (${parent.categoryDisplayLabel()})."))
                }
                resolvedParentName = parent.name
            }

            val visibleFolders = fetchVisibleFoldersOnce(actorProfile)
            if (targetParentId.isNotBlank()) {
                val folderById = visibleFolders.associateBy { it.id }
                var cursor: String? = targetParentId
                val visited = mutableSetOf(folderId)
                while (!cursor.isNullOrBlank()) {
                    if (!visited.add(cursor)) {
                        return Result.failure(IllegalArgumentException("Hirarki folder melingkar tidak diperbolehkan."))
                    }
                    cursor = folderById[cursor]?.parentFolderId?.trim()
                }
            }

            val duplicate = visibleFolders.any {
                it.id != folderId &&
                    it.name.trim().equals(cleanName, ignoreCase = true) &&
                    it.labId.trim().equals(cleanLab, ignoreCase = true) &&
                    it.parentFolderId.trim() == targetParentId &&
                    it.majorId == resolvedMajorId
            }
            if (duplicate) {
                return Result.failure(IllegalStateException("Nama folder '$cleanName' sudah digunakan pada lokasi & scope $cleanLab."))
            }

            val cleanRoles = (allowedRoles.map { it.trim().lowercase() }.filter { it.isNotBlank() } + "creator_web").distinct()
            val cleanUsers = allowedUserIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            val accessKeys = DocumentFolder.buildAccessKeys(
                labId = cleanLab,
                allowedRoles = cleanRoles,
                allowedUserIds = cleanUsers,
                createdBy = current.createdBy,
                majorId = resolvedMajorId,
                scopeType = resolvedScopeType
            )

            val resolvedAllowExport = allowExport ?: current.allowExport
            docRef.set(
                mapOf(
                    "name" to cleanName,
                    "description" to description.trim(),
                    "labId" to cleanLab,
                    "majorId" to resolvedMajorId,
                    "majorCode" to resolvedMajorCode,
                    "scopeType" to resolvedScopeType,
                    "category" to cleanCategory,
                    "parentFolderId" to targetParentId,
                    "parentFolderName" to resolvedParentName,
                    "allowedRoles" to cleanRoles,
                    "allowedUserIds" to cleanUsers,
                    "accessKeys" to accessKeys,
                    "allowExport" to resolvedAllowExport,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            val updatedFolderSnapshot = DocumentFolder(
                id = folderId,
                name = cleanName,
                description = description.trim(),
                labId = cleanLab,
                majorId = resolvedMajorId,
                majorCode = resolvedMajorCode,
                scopeType = resolvedScopeType,
                category = cleanCategory,
                parentFolderId = targetParentId,
                parentFolderName = resolvedParentName,
                allowedRoles = cleanRoles,
                allowedUserIds = cleanUsers,
                accessKeys = accessKeys,
                allowExport = resolvedAllowExport,
                isSystemDefault = current.isSystemDefault,
                createdBy = current.createdBy,
                createdByName = current.createdByName
            )
            DocumentFolderPolicyHelper.syncUpdatedFolderChildren(
                db = db,
                foldersCollection = foldersCollection,
                docsCollection = docsCollection,
                folderId = folderId,
                previousName = current.name,
                updatedFolder = updatedFolderSnapshot,
                visibleFolders = visibleFolders,
                actorProfile = actorProfile
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("DocPolicyRepo", "Gagal memperbarui folder dokumen", e)
            Result.failure(e)
        }
    }

    suspend fun deleteFolder(folderId: String, actorProfile: UserProfile? = null): Result<Unit> {
        return try {
            require(folderId.isNotBlank()) { "ID folder tidak valid." }
            val docRef = foldersCollection.document(folderId)
            val current = docRef.get().await().toObject(DocumentFolder::class.java)
                ?: return Result.failure(IllegalStateException("Folder tidak ditemukan."))

            val visibleFolders = fetchVisibleFoldersOnce(actorProfile)
            val childFolderCount = visibleFolders.count { it.parentFolderId == folderId }
            if (childFolderCount > 0) {
                return Result.failure(
                    IllegalStateException("Folder '${current.name}' masih memiliki $childFolderCount subfolder. Hapus atau pindahkan subfolder terlebih dahulu.")
                )
            }

            val linkedCount = fetchLinkedDocsCount(folderId, current.labId, actorProfile)
            if (linkedCount > 0) {
                return Result.failure(
                    IllegalStateException("Folder '${current.name}' masih berisi $linkedCount dokumen. Pindahkan atau hapus dokumen terlebih dahulu sebelum menghapus folder.")
                )
            }

            docRef.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("DocPolicyRepo", "Gagal menghapus folder dokumen", e)
            Result.failure(e)
        }
    }

    suspend fun seedDefaultFoldersAndPolicyIfEmpty(actorId: String, actorName: String) {
        DocumentFolderSeedHelper.seedDefaultFoldersAndPolicyIfEmpty(db, actorId, actorName)
    }

    suspend fun migrateLegacyDocumentsFolderField() {
        DocumentFolderSeedHelper.migrateLegacyDocumentsFolderField(db)
    }

    companion object {
        const val DEFAULT_FOLDER_QUERY_LIMIT = 200L
    }
}
