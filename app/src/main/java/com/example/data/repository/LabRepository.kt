package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.Lab
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LabRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val labsCollection = db.collection("labs")

    fun observeLabs(): Flow<List<Lab>> {
        return labsCollection
            .whereEqualTo("isActive", true)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Lab::class.java).sortedBy { it.code }
            }
    }

    fun observeAllLabs(): Flow<List<Lab>> {
        return labsCollection
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(Lab::class.java).sortedBy { it.code }
            }
    }

    suspend fun updateLab(
        code: String,
        name: String,
        capacity: Int,
        location: String,
        picName: String,
        isActive: Boolean
    ): Result<Unit> {
        return try {
            labsCollection.document(code).update(
                mapOf(
                    "name" to name,
                    "capacity" to capacity,
                    "location" to location,
                    "picName" to picName,
                    "isActive" to isActive,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal memperbarui data lab", e)
            Result.failure(e)
        }
    }

    suspend fun addLab(lab: Lab): Result<Unit> {
        return try {
            labsCollection.document(lab.code).set(
                mapOf(
                    "code" to lab.code,
                    "name" to lab.name,
                    "capacity" to lab.capacity,
                    "location" to lab.location,
                    "isActive" to lab.isActive,
                    "picName" to lab.picName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal menambah lab baru", e)
            Result.failure(e)
        }
    }

    suspend fun getLabsOnce(): List<Lab> {
        return try {
            val snapshot = labsCollection.whereEqualTo("isActive", true).get().await()
            snapshot.toObjects(Lab::class.java).sortedBy { it.code }
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal mengambil daftar lab", e)
            emptyList()
        }
    }

    suspend fun seedInitialLabsIfEmpty() {
        try {
            val snapshot = labsCollection.limit(1).get().await()
            if (snapshot.isEmpty) {
                val initialLabs = listOf(
                    Lab(code = "TKJ1", name = "Lab TKJ 1", capacity = 36, location = "Gedung A Lt. 2", isActive = true, picName = "Staf 1"),
                    Lab(code = "TKJ2", name = "Lab TKJ 2", capacity = 36, location = "Gedung A Lt. 2", isActive = true, picName = "Kepala Lab TIK"),
                    Lab(code = "TKJ3", name = "Lab TKJ 3", capacity = 36, location = "Gedung A Lt. 2", isActive = true, picName = "Staf 2"),
                    Lab(code = "TIK", name = "Lab TIK Umum", capacity = 40, location = "Gedung B Lt. 1", isActive = true, picName = "Kepala Lab TIK"),
                    Lab(code = "SRV", name = "Lab Server/Kaprog", capacity = 15, location = "Gedung A Lt. 2", isActive = true, picName = "Kaprog")
                )
                val batch = db.batch()
                for (lab in initialLabs) {
                    val docRef = labsCollection.document(lab.code)
                    batch.set(docRef, mapOf(
                        "code" to lab.code,
                        "name" to lab.name,
                        "capacity" to lab.capacity,
                        "location" to lab.location,
                        "isActive" to lab.isActive,
                        "picName" to lab.picName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }
                batch.commit().await()
                Log.d("LabRepo", "Inisialisasi 5 laboratorium awal berhasil.")
            }
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal inisialisasi awal lab", e)
        }
    }
}
