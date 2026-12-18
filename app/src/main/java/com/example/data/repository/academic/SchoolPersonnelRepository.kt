package com.example.data.repository.academic

import android.content.Context
import android.util.Log
import com.example.data.model.shared.PersonnelType
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider

class SchoolPersonnelRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val personnelCollection = db.collection("school_personnel")
    private val subjectsCollection = db.collection("school_subjects")
    private val classesCollection = db.collection("school_classes")

    companion object {
        fun sortPersonnel(items: List<SchoolPersonnel>): List<SchoolPersonnel> {
            return items.sortedWith(
                compareBy<SchoolPersonnel>(
                    { if (it.isTeacher) 0 else 1 },
                    { it.name.trim().lowercase() }
                )
            )
        }
    }

    fun observePersonnel(): Flow<List<SchoolPersonnel>> {
        return personnelCollection.snapshots()
            .map { snapshot -> sortPersonnel(snapshot.toObjects(SchoolPersonnel::class.java)) }
            .catch { error ->
                Log.w("SchoolPersonnelRepo", "Gagal memantau daftar guru & staff: ${error.message}")
                emit(emptyList())
            }
    }

    suspend fun getPersonnelOnce(): List<SchoolPersonnel> {
        return try {
            sortPersonnel(personnelCollection.get().await().toObjects(SchoolPersonnel::class.java))
        } catch (e: Exception) {
            Log.e("SchoolPersonnelRepo", "Gagal membaca daftar guru & staff", e)
            emptyList()
        }
    }

    suspend fun addPersonnel(
        type: PersonnelType,
        name: String,
        nip: String,
        subjectIds: List<String>,
        homeroomClassId: String?
    ): Result<String> {
        return try {
            val payload = validateAndBuildPayload(
                existingId = null,
                type = type,
                name = name,
                nip = nip,
                subjectIds = subjectIds,
                homeroomClassId = homeroomClassId
            )
            val docRef = personnelCollection.document()
            docRef.set(
                payload + mapOf(
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("SchoolPersonnelRepo", "Gagal menambah data guru/staff", e)
            Result.failure(e)
        }
    }

    suspend fun updatePersonnel(
        personnelId: String,
        type: PersonnelType,
        name: String,
        nip: String,
        subjectIds: List<String>,
        homeroomClassId: String?
    ): Result<Unit> {
        return try {
            require(personnelId.isNotBlank()) { "ID guru/staff tidak valid." }
            val docRef = personnelCollection.document(personnelId)
            docRef.get().await().toObject(SchoolPersonnel::class.java)
                ?: return Result.failure(IllegalStateException("Data guru/staff tidak ditemukan."))

            val payload = validateAndBuildPayload(
                existingId = personnelId,
                type = type,
                name = name,
                nip = nip,
                subjectIds = subjectIds,
                homeroomClassId = homeroomClassId
            )
            docRef.set(
                payload + mapOf("updatedAt" to FieldValue.serverTimestamp()),
                SetOptions.merge()
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SchoolPersonnelRepo", "Gagal memperbarui data guru/staff", e)
            Result.failure(e)
        }
    }

    suspend fun deletePersonnel(personnelId: String): Result<Unit> {
        return try {
            require(personnelId.isNotBlank()) { "ID guru/staff tidak valid." }
            personnelCollection.document(personnelId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SchoolPersonnelRepo", "Gagal menghapus data guru/staff", e)
            Result.failure(e)
        }
    }

    private suspend fun validateAndBuildPayload(
        existingId: String?,
        type: PersonnelType,
        name: String,
        nip: String,
        subjectIds: List<String>,
        homeroomClassId: String?
    ): Map<String, Any> {
        val trimmedName = name.trim()
        val trimmedNip = nip.trim()
        require(trimmedName.isNotBlank()) { "Nama lengkap wajib diisi." }
        require(trimmedName.length <= 100) { "Nama lengkap maksimal 100 karakter." }
        require(trimmedNip.length <= 40) { "NIP / NUPTK maksimal 40 karakter." }

        val allPersonnel = personnelCollection.get().await().toObjects(SchoolPersonnel::class.java)
        if (trimmedNip.isNotBlank() && allPersonnel.any {
                it.id != existingId && it.nip.trim().equals(trimmedNip, ignoreCase = true)
            }
        ) {
            throw IllegalStateException("NIP/NUPTK '$trimmedNip' sudah digunakan oleh personil lain.")
        }

        if (type == PersonnelType.STAFF) {
            // Staff wajib mengosongkan Mata Pelajaran dan Wali Kelas
            return mapOf(
                "type" to PersonnelType.STAFF.code,
                "name" to trimmedName,
                "nip" to trimmedNip,
                "subjectIds" to emptyList<String>(),
                "subjectNames" to emptyList<String>(),
                "homeroomClassId" to "",
                "homeroomClassName" to ""
            )
        }

        // Guru wajib memiliki minimal 1 Mata Pelajaran
        val distinctSubjectIds = subjectIds.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (distinctSubjectIds.isEmpty()) {
            throw IllegalArgumentException("Guru wajib memiliki minimal 1 Mata Pelajaran.")
        }

        val allSubjects = subjectsCollection.get().await().toObjects(SchoolSubject::class.java)
            .associateBy { it.id }
        val resolvedSubjectNames = distinctSubjectIds.map { sid ->
            allSubjects[sid]?.name
                ?: throw IllegalStateException("Mata pelajaran dengan ID '$sid' tidak ditemukan di master data.")
        }

        val cleanClassId = homeroomClassId?.trim().orEmpty()
        val resolvedClassName = if (cleanClassId.isNotBlank()) {
            val cls = classesCollection.document(cleanClassId).get().await().toObject(SchoolClass::class.java)
                ?: throw IllegalStateException("Kelas wali kelas yang dipilih tidak ditemukan.")
            val conflictTeacher = allPersonnel.firstOrNull {
                it.id != existingId && it.homeroomClassId == cleanClassId
            }
            if (conflictTeacher != null) {
                throw IllegalStateException(
                    "Kelas '${cls.name}' sudah diampu sebagai Wali Kelas oleh ${conflictTeacher.name}."
                )
            }
            cls.name
        } else {
            ""
        }

        return mapOf(
            "type" to PersonnelType.GURU.code,
            "name" to trimmedName,
            "nip" to trimmedNip,
            "subjectIds" to distinctSubjectIds,
            "subjectNames" to resolvedSubjectNames,
            "homeroomClassId" to cleanClassId,
            "homeroomClassName" to resolvedClassName
        )
    }
}
