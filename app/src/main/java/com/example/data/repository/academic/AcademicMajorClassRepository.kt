package com.example.data.repository.academic

import android.util.Log
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolClassLetter
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreQueryUtils

private const val MAX_MAJOR_LOGO_BASE64_CHARS = 250_000

class AcademicMajorClassRepository(private val db: FirebaseFirestore) {

    private val majorsCollection = db.collection("school_majors")
    private val classLettersCollection = db.collection("school_class_letters")
    private val classesCollection = db.collection("school_classes")
    private val subjectsCollection = db.collection("school_subjects")
    private val personnelCollection = db.collection("school_personnel")
    private val labsCollection = db.collection("labs")
    private val usersCollection = db.collection("users")
    private val letterHelper = AcademicClassLetterHelper(db)

    companion object {
        const val CACHE_KEY_MAJORS = "col:school_majors"
        const val CACHE_KEY_CLASS_LETTERS = "col:school_class_letters"
        const val CACHE_KEY_CLASSES = "col:school_classes"
    }

    fun observeMajors(): Flow<List<SchoolMajor>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = majorsCollection,
            cacheKey = CACHE_KEY_MAJORS,
            logTag = "AcademicMajorRepo",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            SchoolAcademicRepository.sortMajors(snapshot.toObjects(SchoolMajor::class.java))
        }.catch { error ->
            Log.w("AcademicMajorRepo", "Gagal memantau daftar jurusan: ${error.message}")
            emit(emptyList())
        }
    }

    fun refreshMajors() {
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_MAJORS)
    }

    suspend fun getMajorsOnce(forceRefresh: Boolean = false): List<SchoolMajor> {
        return try {
            val snap = FirestoreQueryUtils.getQueryCacheFirstWithTtl(
                query = majorsCollection,
                cacheKey = CACHE_KEY_MAJORS,
                logTag = "AcademicMajorRepo",
                operationDesc = "getMajorsOnce",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            SchoolAcademicRepository.sortMajors(snap.toObjects(SchoolMajor::class.java))
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal membaca daftar jurusan", e)
            emptyList()
        }
    }

    suspend fun addMajor(
        code: String,
        name: String,
        description: String,
        logoBase64: String = ""
    ): Result<String> {
        return try {
            val normalizedCode = code.trim().uppercase()
            val trimmedName = name.trim()
            val cleanLogo = logoBase64.trim()
            require(normalizedCode.isNotBlank()) { "Kode jurusan wajib diisi (mis. TKJ)." }
            require(normalizedCode.length <= 20) { "Kode jurusan maksimal 20 karakter." }
            require(!normalizedCode.contains(" ")) { "Kode jurusan tidak boleh mengandung spasi (mis. TKJ, ANIMASI)." }
            require(trimmedName.isNotBlank()) { "Nama jurusan wajib diisi." }
            require(trimmedName.length <= 100) { "Nama jurusan maksimal 100 karakter." }
            require(cleanLogo.length <= MAX_MAJOR_LOGO_BASE64_CHARS) { "Ukuran logo jurusan terlalu besar (maks 250 KB Base64)." }

            val existing = majorsCollection.get().await().toObjects(SchoolMajor::class.java)
            if (existing.any { it.code.trim().equals(normalizedCode, ignoreCase = true) }) {
                return Result.failure(IllegalStateException("Jurusan '$normalizedCode' sudah terdaftar."))
            }

            val docRef = majorsCollection.document()
            docRef.set(
                mapOf(
                    "code" to normalizedCode,
                    "name" to trimmedName,
                    "description" to description.trim(),
                    "logoBase64" to cleanLogo,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            refreshMajors()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal menambah jurusan", e)
            Result.failure(e)
        }
    }

    suspend fun updateMajor(
        majorId: String,
        code: String,
        name: String,
        description: String,
        logoBase64: String? = null
    ): Result<Unit> {
        return try {
            require(majorId.isNotBlank()) { "ID jurusan tidak valid." }
            val normalizedCode = code.trim().uppercase()
            val trimmedName = name.trim()
            val cleanLogo = logoBase64?.trim()
            require(normalizedCode.isNotBlank()) { "Kode jurusan wajib diisi." }
            require(normalizedCode.length <= 20) { "Kode jurusan maksimal 20 karakter." }
            require(!normalizedCode.contains(" ")) { "Kode jurusan tidak boleh mengandung spasi." }
            require(trimmedName.isNotBlank()) { "Nama jurusan wajib diisi." }
            require(trimmedName.length <= 100) { "Nama jurusan maksimal 100 karakter." }
            if (cleanLogo != null) {
                require(cleanLogo.length <= MAX_MAJOR_LOGO_BASE64_CHARS) { "Ukuran logo jurusan terlalu besar (maks 250 KB Base64)." }
            }

            val docRef = majorsCollection.document(majorId)
            val current = docRef.get().await().toObject(SchoolMajor::class.java)
                ?: return Result.failure(IllegalStateException("Jurusan tidak ditemukan."))

            val duplicate = majorsCollection.get().await().toObjects(SchoolMajor::class.java)
                .any { it.id != majorId && it.code.trim().equals(normalizedCode, ignoreCase = true) }
            if (duplicate) {
                return Result.failure(IllegalStateException("Kode jurusan '$normalizedCode' sudah digunakan oleh jurusan lain."))
            }

            val updates = mutableMapOf<String, Any>(
                "code" to normalizedCode,
                "name" to trimmedName,
                "description" to description.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanLogo != null) {
                updates["logoBase64"] = cleanLogo
            }

            docRef.set(updates, SetOptions.merge()).await()

            if (!current.code.equals(normalizedCode, ignoreCase = true)) {
                val linkedClasses = classesCollection.whereEqualTo("majorId", majorId).get().await()
                    .toObjects(SchoolClass::class.java)
                for (cls in linkedClasses) {
                    val newClassName = SchoolClass.formatClassName(cls.gradeLevel, normalizedCode, cls.section)
                    classesCollection.document(cls.id).set(
                        mapOf(
                            "majorCode" to normalizedCode,
                            "name" to newClassName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                    letterHelper.syncHomeroomClassNameToPersonnel(cls.id, newClassName)
                    letterHelper.syncTargetClassNameToSubjects(cls.id, newClassName)
                }
                val linkedLabs = labsCollection.whereEqualTo("majorId", majorId).get().await().documents
                for (chunk in linkedLabs.chunked(400)) {
                    val batch = db.batch()
                    chunk.forEach { snap ->
                        batch.set(
                            snap.reference,
                            mapOf("majorCode" to normalizedCode, "updatedAt" to FieldValue.serverTimestamp()),
                            SetOptions.merge()
                        )
                    }
                    batch.commit().await()
                }
            }
            refreshMajors()
            refreshClasses()
            FirestoreQueryUtils.triggerCacheRefresh(LabRepository.CACHE_KEY_LABS_ACTIVE)
            FirestoreQueryUtils.triggerCacheRefresh(LabRepository.CACHE_KEY_LABS_ALL)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal memperbarui jurusan", e)
            Result.failure(e)
        }
    }

    suspend fun deleteMajor(majorId: String): Result<Unit> {
        return try {
            require(majorId.isNotBlank()) { "ID jurusan tidak valid." }
            val docRef = majorsCollection.document(majorId)
            val current = docRef.get().await().toObject(SchoolMajor::class.java)
                ?: return Result.failure(IllegalStateException("Jurusan tidak ditemukan."))

            val linkedClasses = classesCollection.whereEqualTo("majorId", majorId).get().await().documents
            if (linkedClasses.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Jurusan '${current.code}' masih memiliki ${linkedClasses.size} kelas terhubung. Hapus kelas terkait terlebih dahulu.")
                )
            }
            val linkedLabs = labsCollection.whereEqualTo("majorId", majorId).limit(1).get().await().documents
            if (linkedLabs.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Jurusan '${current.code}' masih digunakan oleh ruang laboratorium. Pindahkan kategori ruangan terlebih dahulu.")
                )
            }
            val linkedUsers = usersCollection.whereEqualTo("assignedMajorId", majorId).limit(1).get().await().documents
            if (linkedUsers.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Jurusan '${current.code}' masih ditetapkan sebagai jurusan utama pengguna. Ubah penugasan pengguna terlebih dahulu.")
                )
            }
            docRef.delete().await()
            refreshMajors()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal menghapus jurusan", e)
            Result.failure(e)
        }
    }

    fun observeClassLetters(): Flow<List<SchoolClassLetter>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = classLettersCollection,
            cacheKey = CACHE_KEY_CLASS_LETTERS,
            logTag = "AcademicMajorRepo",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            SchoolAcademicRepository.sortClassLetters(snapshot.toObjects(SchoolClassLetter::class.java))
        }.catch { error ->
            Log.w("AcademicMajorRepo", "Gagal memantau tingkatan letter: ${error.message}")
            emit(emptyList())
        }
    }

    fun refreshClassLetters() {
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_CLASS_LETTERS)
    }

    suspend fun getClassLettersOnce(): List<SchoolClassLetter> =
        letterHelper.getClassLettersOnce()

    suspend fun addClassLetter(letter: String, order: Int? = null, description: String = ""): Result<String> =
        letterHelper.addClassLetter(letter, order, description).also { if (it.isSuccess) refreshClassLetters() }

    suspend fun updateClassLetter(letterId: String, order: Int, description: String): Result<Unit> =
        letterHelper.updateClassLetter(letterId, order, description).also {
            if (it.isSuccess) {
                refreshClassLetters()
                refreshClasses()
            }
        }

    suspend fun deleteClassLetter(letterId: String): Result<Unit> =
        letterHelper.deleteClassLetter(letterId).also { if (it.isSuccess) refreshClassLetters() }

    fun observeClasses(): Flow<List<SchoolClass>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = classesCollection,
            cacheKey = CACHE_KEY_CLASSES,
            logTag = "AcademicMajorRepo",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            SchoolAcademicRepository.sortClasses(snapshot.toObjects(SchoolClass::class.java))
        }.catch { error ->
            Log.w("AcademicMajorRepo", "Gagal memantau daftar kelas: ${error.message}")
            emit(emptyList())
        }
    }

    fun refreshClasses() {
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_CLASSES)
    }

    suspend fun getClassesOnce(forceRefresh: Boolean = false): List<SchoolClass> {
        return try {
            val snap = FirestoreQueryUtils.getQueryCacheFirstWithTtl(
                query = classesCollection,
                cacheKey = CACHE_KEY_CLASSES,
                logTag = "AcademicMajorRepo",
                operationDesc = "getClassesOnce",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            SchoolAcademicRepository.sortClasses(snap.toObjects(SchoolClass::class.java))
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal membaca daftar kelas", e)
            emptyList()
        }
    }

    suspend fun addClass(gradeLevel: String, majorId: String, section: String): Result<String> {
        return try {
            val normGrade = gradeLevel.trim().uppercase()
            val normSection = SchoolClassLetter.normalize(section)
            val allowedSections = letterHelper.resolveAllowedSections()
            require(normGrade in SchoolClass.GRADE_LEVELS) { "Tingkat kelas harus X, XI, atau XII." }
            require(normSection in allowedSections) {
                "Tingkatan letter '$normSection' belum terdaftar. Tambahkan dulu di tab Tingkatan Letter."
            }
            require(majorId.isNotBlank()) { "Jurusan wajib dipilih untuk membuat kelas." }

            val major = majorsCollection.document(majorId).get().await().toObject(SchoolMajor::class.java)
                ?: return Result.failure(IllegalStateException("Jurusan tidak ditemukan."))
            val className = SchoolClass.formatClassName(normGrade, major.code, normSection)
            val existing = classesCollection.get().await().toObjects(SchoolClass::class.java)
            if (existing.any { it.name.trim().equals(className, ignoreCase = true) }) {
                return Result.failure(IllegalStateException("Kelas '$className' sudah terdaftar."))
            }

            val docRef = classesCollection.document()
            docRef.set(
                mapOf(
                    "name" to className,
                    "gradeLevel" to normGrade,
                    "majorId" to major.id,
                    "majorCode" to major.code.trim().uppercase(),
                    "section" to normSection,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            refreshClasses()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal menambah kelas", e)
            Result.failure(e)
        }
    }

    suspend fun updateClass(classId: String, gradeLevel: String, majorId: String, section: String): Result<Unit> {
        return try {
            require(classId.isNotBlank()) { "ID kelas tidak valid." }
            val normGrade = gradeLevel.trim().uppercase()
            val normSection = SchoolClassLetter.normalize(section)
            val allowedSections = letterHelper.resolveAllowedSections()
            require(normGrade in SchoolClass.GRADE_LEVELS) { "Tingkat kelas harus X, XI, atau XII." }
            require(normSection in allowedSections) {
                "Tingkatan letter '$normSection' belum terdaftar. Tambahkan dulu di tab Tingkatan Letter."
            }
            require(majorId.isNotBlank()) { "Jurusan wajib dipilih." }

            val docRef = classesCollection.document(classId)
            val current = docRef.get().await().toObject(SchoolClass::class.java)
                ?: return Result.failure(IllegalStateException("Data kelas tidak ditemukan."))
            val major = majorsCollection.document(majorId).get().await().toObject(SchoolMajor::class.java)
                ?: return Result.failure(IllegalStateException("Jurusan tidak ditemukan."))

            val newClassName = SchoolClass.formatClassName(normGrade, major.code, normSection)
            val duplicate = classesCollection.get().await().toObjects(SchoolClass::class.java)
                .any { it.id != classId && it.name.trim().equals(newClassName, ignoreCase = true) }
            if (duplicate) {
                return Result.failure(IllegalStateException("Kelas '$newClassName' sudah terdaftar."))
            }

            docRef.set(
                mapOf(
                    "name" to newClassName,
                    "gradeLevel" to normGrade,
                    "majorId" to major.id,
                    "majorCode" to major.code.trim().uppercase(),
                    "section" to normSection,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            if (!current.name.equals(newClassName, ignoreCase = true)) {
                letterHelper.syncHomeroomClassNameToPersonnel(classId, newClassName)
                letterHelper.syncTargetClassNameToSubjects(classId, newClassName)
            }
            refreshClasses()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal memperbarui kelas", e)
            Result.failure(e)
        }
    }

    suspend fun deleteClass(classId: String): Result<Unit> {
        return try {
            require(classId.isNotBlank()) { "ID kelas tidak valid." }
            val docRef = classesCollection.document(classId)
            val current = docRef.get().await().toObject(SchoolClass::class.java)
                ?: return Result.failure(IllegalStateException("Kelas tidak ditemukan."))

            val homeroomTeachers = personnelCollection.whereEqualTo("homeroomClassId", classId)
                .get().await().toObjects(SchoolPersonnel::class.java)
            if (homeroomTeachers.isNotEmpty()) {
                val teacherNames = homeroomTeachers.joinToString(", ") { it.name }
                return Result.failure(
                    IllegalStateException("Kelas '${current.name}' masih menjadi Wali Kelas dari $teacherNames. Kosongkan data Wali Kelas guru tersebut terlebih dahulu.")
                )
            }

            val linkedSubjects = subjectsCollection.whereArrayContains("targetClassIds", classId)
                .get().await().toObjects(SchoolSubject::class.java)
            val soleTargetSubj = linkedSubjects.firstOrNull { subj ->
                !subj.isGeneralSubject && subj.targetClassIds.filter { it.isNotBlank() }.distinct().size <= 1
            }
            if (soleTargetSubj != null) {
                return Result.failure(
                    IllegalStateException("Kelas '${current.name}' masih menjadi satu-satunya target kelas untuk mapel '${soleTargetSubj.name}'. Ubah relasi kelas mapel terlebih dahulu.")
                )
            }

            for (subj in linkedSubjects) {
                val remainingIds = subj.targetClassIds.filter { it != classId }
                val remainingNames = subj.targetClassNames.filterNot { it.equals(current.name, ignoreCase = true) }
                subjectsCollection.document(subj.id).set(
                    mapOf("targetClassIds" to remainingIds, "targetClassNames" to remainingNames, "updatedAt" to FieldValue.serverTimestamp()),
                    SetOptions.merge()
                ).await()
            }
            docRef.delete().await()
            refreshClasses()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal menghapus kelas", e)
            Result.failure(e)
        }
    }

    suspend fun generateStandardClassesForMajor(majorId: String): Result<Int> {
        return try {
            val major = majorsCollection.document(majorId).get().await().toObject(SchoolMajor::class.java)
                ?: return Result.failure(IllegalStateException("Jurusan tidak ditemukan."))
            val sections = letterHelper.resolveAllowedSections()
            val existingNames = classesCollection.get().await().toObjects(SchoolClass::class.java)
                .map { it.name.trim().uppercase() }
                .toSet()

            val batch = db.batch()
            var addedCount = 0
            for (grade in SchoolClass.GRADE_LEVELS) {
                for (section in sections) {
                    val className = SchoolClass.formatClassName(grade, major.code, section)
                    if (className !in existingNames) {
                        val docRef = classesCollection.document()
                        batch.set(
                            docRef,
                            mapOf(
                                "name" to className,
                                "gradeLevel" to grade,
                                "majorId" to major.id,
                                "majorCode" to major.code.trim().uppercase(),
                                "section" to section,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        addedCount++
                    }
                }
            }
            if (addedCount > 0) {
                batch.commit().await()
                refreshClasses()
            }
            Result.success(addedCount)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal membuat paket kelas untuk jurusan", e)
            Result.failure(e)
        }
    }

}
