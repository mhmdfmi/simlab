package com.example.data.repository.academic

import android.util.Log
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.shared.SchoolSubjectCode
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreQueryUtils

class AcademicSubjectRepository(private val db: FirebaseFirestore) {

    private val classesCollection = db.collection("school_classes")
    private val subjectCodesCollection = db.collection("school_subject_codes")
    private val subjectsCollection = db.collection("school_subjects")
    private val personnelCollection = db.collection("school_personnel")

    companion object {
        const val CACHE_KEY_SUBJECT_CODES = "col:school_subject_codes"
        const val CACHE_KEY_SUBJECTS = "col:school_subjects"
    }

    fun observeSubjectCodes(): Flow<List<SchoolSubjectCode>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = subjectCodesCollection,
            cacheKey = CACHE_KEY_SUBJECT_CODES,
            logTag = "AcademicSubjectRepo",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            SchoolAcademicRepository.sortSubjectCodes(snapshot.toObjects(SchoolSubjectCode::class.java))
        }.catch { error ->
            Log.w("AcademicSubjectRepo", "Gagal memantau kode mata pelajaran: ${error.message}")
            emit(emptyList())
        }
    }

    fun refreshSubjectCodes() {
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_SUBJECT_CODES)
    }

    suspend fun getSubjectCodesOnce(forceRefresh: Boolean = false): List<SchoolSubjectCode> {
        return try {
            val snap = FirestoreQueryUtils.getQueryCacheFirstWithTtl(
                query = subjectCodesCollection,
                cacheKey = CACHE_KEY_SUBJECT_CODES,
                logTag = "AcademicSubjectRepo",
                operationDesc = "getSubjectCodesOnce",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            SchoolAcademicRepository.sortSubjectCodes(snap.toObjects(SchoolSubjectCode::class.java))
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal membaca kode mata pelajaran", e)
            emptyList()
        }
    }

    suspend fun addSubjectCode(code: String, description: String): Result<String> {
        return try {
            val normalizedCode = code.trim().uppercase().replace(" ", "")
            val trimmedDesc = description.trim()
            require(normalizedCode.isNotBlank()) { "Kode mata pelajaran wajib diisi (mis. ASJ, AXIOO, MAT)." }
            require(normalizedCode.length <= 30) { "Kode mata pelajaran maksimal 30 karakter." }
            require(trimmedDesc.length <= 300) { "Deskripsi maksimal 300 karakter." }

            val existing = subjectCodesCollection.get().await().toObjects(SchoolSubjectCode::class.java)
            if (existing.any { it.code.trim().equals(normalizedCode, ignoreCase = true) }) {
                return Result.failure(IllegalStateException("Kode mata pelajaran '$normalizedCode' sudah terdaftar."))
            }

            val docRef = subjectCodesCollection.document()
            docRef.set(
                mapOf(
                    "code" to normalizedCode,
                    "description" to trimmedDesc,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            refreshSubjectCodes()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal menambah kode mata pelajaran", e)
            Result.failure(e)
        }
    }

    suspend fun updateSubjectCode(subjectCodeId: String, code: String, description: String): Result<Unit> {
        return try {
            require(subjectCodeId.isNotBlank()) { "ID kode mata pelajaran tidak valid." }
            val normalizedCode = code.trim().uppercase().replace(" ", "")
            val trimmedDesc = description.trim()
            require(normalizedCode.isNotBlank()) { "Kode mata pelajaran wajib diisi." }
            require(normalizedCode.length <= 30) { "Kode mata pelajaran maksimal 30 karakter." }
            require(trimmedDesc.length <= 300) { "Deskripsi maksimal 300 karakter." }

            val docRef = subjectCodesCollection.document(subjectCodeId)
            docRef.get().await().toObject(SchoolSubjectCode::class.java)
                ?: return Result.failure(IllegalStateException("Kode mata pelajaran tidak ditemukan."))

            val existing = subjectCodesCollection.get().await().toObjects(SchoolSubjectCode::class.java)
            if (existing.any { it.id != subjectCodeId && it.code.trim().equals(normalizedCode, ignoreCase = true) }) {
                return Result.failure(IllegalStateException("Kode mata pelajaran '$normalizedCode' sudah digunakan."))
            }

            docRef.set(
                mapOf(
                    "code" to normalizedCode,
                    "description" to trimmedDesc,
                    "name" to FieldValue.delete(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            val linkedSubjects = subjectsCollection.whereEqualTo("subjectCodeId", subjectCodeId)
                .get().await().toObjects(SchoolSubject::class.java)
            for (chunk in linkedSubjects.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { subj ->
                    batch.set(
                        subjectsCollection.document(subj.id),
                        mapOf("code" to normalizedCode, "updatedAt" to FieldValue.serverTimestamp()),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
            refreshSubjectCodes()
            refreshSubjects()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal memperbarui kode mata pelajaran", e)
            Result.failure(e)
        }
    }

    suspend fun deleteSubjectCode(subjectCodeId: String): Result<Unit> {
        return try {
            require(subjectCodeId.isNotBlank()) { "ID kode mata pelajaran tidak valid." }
            val docRef = subjectCodesCollection.document(subjectCodeId)
            val current = docRef.get().await().toObject(SchoolSubjectCode::class.java)
                ?: return Result.failure(IllegalStateException("Kode mata pelajaran tidak ditemukan."))

            val linkedSubjects = subjectsCollection.whereEqualTo("subjectCodeId", subjectCodeId)
                .get().await().documents
            if (linkedSubjects.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Kode mapel '${current.code}' masih digunakan oleh ${linkedSubjects.size} data mata pelajaran. Hapus mapel terkait terlebih dahulu.")
                )
            }
            docRef.delete().await()
            refreshSubjectCodes()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal menghapus kode mata pelajaran", e)
            Result.failure(e)
        }
    }

    fun observeSubjects(): Flow<List<SchoolSubject>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = subjectsCollection,
            cacheKey = CACHE_KEY_SUBJECTS,
            logTag = "AcademicSubjectRepo",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            SchoolAcademicRepository.sortSubjects(snapshot.toObjects(SchoolSubject::class.java))
        }.catch { error ->
            Log.w("AcademicSubjectRepo", "Gagal memantau mata pelajaran: ${error.message}")
            emit(emptyList())
        }
    }

    fun refreshSubjects() {
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_SUBJECTS)
    }

    suspend fun getSubjectsOnce(forceRefresh: Boolean = false): List<SchoolSubject> {
        return try {
            val snap = FirestoreQueryUtils.getQueryCacheFirstWithTtl(
                query = subjectsCollection,
                cacheKey = CACHE_KEY_SUBJECTS,
                logTag = "AcademicSubjectRepo",
                operationDesc = "getSubjectsOnce",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            SchoolAcademicRepository.sortSubjects(snap.toObjects(SchoolSubject::class.java))
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal membaca mata pelajaran", e)
            emptyList()
        }
    }

    private suspend fun validateAndBuildSubjectPayload(
        existingSubjectId: String?,
        subjectCodeId: String,
        name: String,
        description: String,
        isGeneralSubject: Boolean,
        targetGradeLevels: List<String>,
        targetClassIds: List<String>
    ): Map<String, Any> {
        val cleanCodeId = subjectCodeId.trim()
        require(cleanCodeId.isNotBlank()) { "Kode mata pelajaran wajib dipilih dari Management Kode Mata Pelajaran." }
        val trimmedName = name.trim()
        val trimmedDesc = description.trim()
        require(trimmedName.isNotBlank()) { "Nama mata pelajaran wajib diisi." }
        require(trimmedName.length <= 100) { "Nama mata pelajaran maksimal 100 karakter." }
        require(trimmedDesc.length <= 300) { "Deskripsi mata pelajaran maksimal 300 karakter." }

        val masterCode = subjectCodesCollection.document(cleanCodeId).get().await()
            .toObject(SchoolSubjectCode::class.java)
            ?: throw IllegalStateException("Kode mata pelajaran tidak ditemukan di master data.")

        val resolvedGrades: List<String>
        val resolvedClassIds: List<String>
        val resolvedClassNames: List<String>

        if (isGeneralSubject) {
            resolvedGrades = targetGradeLevels
                .map { it.trim().uppercase() }
                .filter { it in SchoolClass.GRADE_LEVELS }
                .distinct()
                .sortedBy { SchoolClass.gradeOrder(it) }
            if (resolvedGrades.isEmpty()) {
                throw IllegalArgumentException("Pilih minimal 1 tingkat kelas Romawi (X, XI, atau XII) untuk Mata Pelajaran Umum.")
            }
            resolvedClassIds = emptyList()
            resolvedClassNames = emptyList()
        } else {
            val requestedIds = targetClassIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
            if (requestedIds.isEmpty()) {
                throw IllegalArgumentException("Pilih minimal 1 kelas target atau aktifkan opsi Mapel Umum (Romawi X-XII).")
            }
            val classMap = classesCollection.get().await().toObjects(SchoolClass::class.java).associateBy { it.id }
            val matchedClasses = SchoolAcademicRepository.sortClasses(
                requestedIds.map { cid ->
                    classMap[cid] ?: throw IllegalStateException("Kelas target dengan ID '$cid' tidak ditemukan.")
                }
            )
            resolvedGrades = emptyList()
            resolvedClassIds = matchedClasses.map { it.id }
            resolvedClassNames = matchedClasses.map { it.name }
        }

        val existingSubjects = subjectsCollection.get().await().toObjects(SchoolSubject::class.java)
        val duplicateName = existingSubjects.firstOrNull { subj ->
            subj.id != existingSubjectId && subj.name.trim().equals(trimmedName, ignoreCase = true)
        }
        if (duplicateName != null) {
            throw IllegalStateException("Nama mata pelajaran '$trimmedName' sudah terdaftar. Setiap mata pelajaran harus memiliki nama yang unik.")
        }

        return mapOf(
            "subjectCodeId" to masterCode.id,
            "code" to masterCode.code.trim().uppercase(),
            "name" to trimmedName,
            "description" to trimmedDesc,
            "isGeneralSubject" to isGeneralSubject,
            "targetGradeLevels" to resolvedGrades,
            "targetClassIds" to resolvedClassIds,
            "targetClassNames" to resolvedClassNames
        )
    }

    suspend fun addSubject(
        subjectCodeId: String,
        name: String,
        description: String = "",
        isGeneralSubject: Boolean,
        targetGradeLevels: List<String>,
        targetClassIds: List<String>
    ): Result<String> {
        return try {
            val payload = validateAndBuildSubjectPayload(
                existingSubjectId = null,
                subjectCodeId = subjectCodeId,
                name = name,
                description = description,
                isGeneralSubject = isGeneralSubject,
                targetGradeLevels = targetGradeLevels,
                targetClassIds = targetClassIds
            )
            val docRef = subjectsCollection.document()
            docRef.set(payload + mapOf("createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp())).await()
            refreshSubjects()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal menambah mata pelajaran", e)
            Result.failure(e)
        }
    }

    suspend fun updateSubject(
        subjectId: String,
        subjectCodeId: String,
        name: String,
        description: String = "",
        isGeneralSubject: Boolean,
        targetGradeLevels: List<String>,
        targetClassIds: List<String>
    ): Result<Unit> {
        return try {
            require(subjectId.isNotBlank()) { "ID mata pelajaran tidak valid." }
            val docRef = subjectsCollection.document(subjectId)
            val current = docRef.get().await().toObject(SchoolSubject::class.java)
                ?: return Result.failure(IllegalStateException("Mata pelajaran tidak ditemukan."))

            val payload = validateAndBuildSubjectPayload(
                existingSubjectId = subjectId,
                subjectCodeId = subjectCodeId,
                name = name,
                description = description,
                isGeneralSubject = isGeneralSubject,
                targetGradeLevels = targetGradeLevels,
                targetClassIds = targetClassIds
            )
            docRef.set(payload + mapOf("updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()

            val newName = payload["name"] as? String ?: ""
            if (newName.isNotBlank() && !current.name.equals(newName, ignoreCase = true)) {
                syncSubjectNamesToPersonnel(subjectId, newName)
            }
            refreshSubjects()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal memperbarui mata pelajaran", e)
            Result.failure(e)
        }
    }

    suspend fun deleteSubject(subjectId: String): Result<Unit> {
        return try {
            require(subjectId.isNotBlank()) { "ID mata pelajaran tidak valid." }
            val docRef = subjectsCollection.document(subjectId)
            val current = docRef.get().await().toObject(SchoolSubject::class.java)
                ?: return Result.failure(IllegalStateException("Mata pelajaran tidak ditemukan."))

            val linkedTeachers = personnelCollection.whereArrayContains("subjectIds", subjectId)
                .get().await().toObjects(SchoolPersonnel::class.java)
            if (linkedTeachers.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Mata pelajaran '${current.name}' masih diampu oleh ${linkedTeachers.size} guru. Ubah mapel guru terkait terlebih dahulu.")
                )
            }
            docRef.delete().await()
            refreshSubjects()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicSubjectRepo", "Gagal menghapus mata pelajaran", e)
            Result.failure(e)
        }
    }

    private suspend fun syncSubjectNamesToPersonnel(subjectId: String, newSubjectName: String) {
        try {
            val allSubjects = subjectsCollection.get().await().toObjects(SchoolSubject::class.java).associate { it.id to it.name }
            val teachers = personnelCollection.whereArrayContains("subjectIds", subjectId)
                .get().await().toObjects(SchoolPersonnel::class.java)
            for (chunk in teachers.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { teacher ->
                    val updatedNames = teacher.subjectIds.map { sid ->
                        if (sid == subjectId) newSubjectName else (allSubjects[sid] ?: "")
                    }.filter { it.isNotBlank() }
                    batch.set(
                        personnelCollection.document(teacher.id),
                        mapOf("subjectNames" to updatedNames, "updatedAt" to FieldValue.serverTimestamp()),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
        } catch (e: Exception) {
            Log.w("AcademicSubjectRepo", "Sinkronisasi nama mapel ke guru gagal: ${e.message}")
        }
    }
}
