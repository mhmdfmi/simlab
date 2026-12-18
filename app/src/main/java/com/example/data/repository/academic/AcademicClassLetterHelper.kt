package com.example.data.repository.academic

import android.util.Log
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolClassLetter
import com.example.data.model.shared.SchoolSubject
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

internal class AcademicClassLetterHelper(private val db: FirebaseFirestore) {
    private val classLettersCollection = db.collection("school_class_letters")
    private val classesCollection = db.collection("school_classes")
    private val subjectsCollection = db.collection("school_subjects")
    private val personnelCollection = db.collection("school_personnel")

    suspend fun getClassLettersOnce(): List<SchoolClassLetter> {
        return try {
            SchoolAcademicRepository.sortClassLetters(classLettersCollection.get().await().toObjects(SchoolClassLetter::class.java))
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal membaca tingkatan letter", e)
            emptyList()
        }
    }

    suspend fun resolveAllowedSections(): List<String> {
        val letters = getClassLettersOnce().map { SchoolClassLetter.normalize(it.letter) }.filter { it.isNotBlank() }
        return letters.ifEmpty { SchoolClass.DEFAULT_SECTIONS }
    }

    suspend fun addClassLetter(letter: String, order: Int? = null, description: String = ""): Result<String> {
        return try {
            val normLetter = SchoolClassLetter.normalize(letter)
            require(SchoolClassLetter.LETTER_REGEX.matches(normLetter)) {
                "Kode tingkatan letter wajib 1-5 huruf/angka tanpa spasi (mis. A, B, C, D)."
            }
            val resolvedOrder = (order ?: 0).let { if (it > 0) it else SchoolClassLetter.defaultOrderFor(normLetter) }
            val trimmedDesc = description.trim()
            require(trimmedDesc.length <= 200) { "Keterangan letter maksimal 200 karakter." }

            val docRef = classLettersCollection.document(normLetter)
            if (docRef.get().await().exists()) {
                return Result.failure(IllegalStateException("Tingkatan letter '$normLetter' sudah terdaftar."))
            }
            docRef.set(
                mapOf(
                    "letter" to normLetter,
                    "order" to resolvedOrder,
                    "description" to trimmedDesc,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(normLetter)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal menambah tingkatan letter", e)
            Result.failure(e)
        }
    }

    suspend fun updateClassLetter(letterId: String, order: Int, description: String): Result<Unit> {
        return try {
            val normId = SchoolClassLetter.normalize(letterId)
            require(normId.isNotBlank()) { "ID tingkatan letter tidak valid." }
            require(order in 1..999) { "Urutan tampil harus antara 1 sampai 999." }
            val trimmedDesc = description.trim()
            require(trimmedDesc.length <= 200) { "Keterangan letter maksimal 200 karakter." }

            val docRef = classLettersCollection.document(normId)
            if (!docRef.get().await().exists()) {
                return Result.failure(IllegalStateException("Tingkatan letter '$normId' tidak ditemukan."))
            }
            docRef.set(
                mapOf("letter" to normId, "order" to order, "description" to trimmedDesc, "updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal memperbarui tingkatan letter", e)
            Result.failure(e)
        }
    }

    suspend fun deleteClassLetter(letterId: String): Result<Unit> {
        return try {
            val normId = SchoolClassLetter.normalize(letterId)
            require(normId.isNotBlank()) { "ID tingkatan letter tidak valid." }

            val allLetters = classLettersCollection.get().await().documents
            if (allLetters.size <= 1) {
                return Result.failure(IllegalStateException("Minimal harus tersisa 1 tingkatan letter kelas."))
            }
            val linkedClasses = classesCollection.whereEqualTo("section", normId).get().await().documents
            if (linkedClasses.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Tingkatan letter '$normId' masih digunakan oleh ${linkedClasses.size} kelas. Hapus kelas terkait terlebih dahulu.")
                )
            }
            classLettersCollection.document(normId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AcademicMajorRepo", "Gagal menghapus tingkatan letter", e)
            Result.failure(e)
        }
    }

    suspend fun syncHomeroomClassNameToPersonnel(classId: String, newClassName: String) {
        try {
            val teachers = personnelCollection.whereEqualTo("homeroomClassId", classId).get().await().documents
            for (chunk in teachers.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { snap ->
                    batch.set(
                        snap.reference,
                        mapOf("homeroomClassName" to newClassName, "updatedAt" to FieldValue.serverTimestamp()),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
        } catch (e: Exception) {
            Log.w("AcademicMajorRepo", "Sinkronisasi nama wali kelas gagal: ${e.message}")
        }
    }

    suspend fun syncTargetClassNameToSubjects(classId: String, newClassName: String) {
        try {
            val allClasses = classesCollection.get().await().toObjects(SchoolClass::class.java).associate { it.id to it.name }
            val linkedSubjects = subjectsCollection.whereArrayContains("targetClassIds", classId)
                .get().await().toObjects(SchoolSubject::class.java)
            for (chunk in linkedSubjects.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { subj ->
                    val updatedNames = subj.targetClassIds.mapNotNull { cid ->
                        if (cid == classId) newClassName else allClasses[cid]
                    }.filter { it.isNotBlank() }
                    batch.set(
                        subjectsCollection.document(subj.id),
                        mapOf("targetClassNames" to updatedNames, "updatedAt" to FieldValue.serverTimestamp()),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }
        } catch (e: Exception) {
            Log.w("AcademicMajorRepo", "Sinkronisasi nama kelas ke mapel gagal: ${e.message}")
        }
    }
}
