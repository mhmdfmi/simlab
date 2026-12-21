package com.example.data.repository.academic

import android.content.Context
import android.util.Log
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LoanStatus
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

class LabRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val labsCollection = db.collection("labs")
    private val assetsCollection = db.collection("assets")
    private val bookingsCollection = db.collection("lab_bookings")
    private val loansCollection = db.collection("equipment_loans")
    private val reportsCollection = db.collection("damage_reports")

    companion object {
        const val CACHE_KEY_LABS_ACTIVE = "col:labs:active"
        const val CACHE_KEY_LABS_ALL = "col:labs:all"
    }

    fun observeLabs(): Flow<List<Lab>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = labsCollection.whereEqualTo("isActive", true),
            cacheKey = CACHE_KEY_LABS_ACTIVE,
            logTag = "LabRepo",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            snapshot.toObjects(Lab::class.java).sortedBy { it.code }
        }.safeFirestoreList("LabRepo")
    }

    fun observeAllLabs(): Flow<List<Lab>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = labsCollection,
            cacheKey = CACHE_KEY_LABS_ALL,
            logTag = "LabRepoAll",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            snapshot.toObjects(Lab::class.java).sortedBy { it.code }
        }.safeFirestoreList("LabRepoAll")
    }

    fun refreshLabs() {
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_LABS_ACTIVE)
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_LABS_ALL)
    }

    suspend fun updateLab(
        code: String,
        name: String,
        capacity: Int,
        location: String,
        picName: String,
        isActive: Boolean,
        majorId: String = Lab.SHARED_MAJOR_ID,
        majorCode: String = Lab.SHARED_MAJOR_CODE,
        isSharedRoom: Boolean = false,
        picUserId: String = "",
        picNip: String = "",
        picPosition: String = ""
    ): Result<Unit> {
        return try {
            require(code.isNotBlank()) { "Kode laboratorium tidak valid." }
            require(name.trim().isNotBlank()) { "Nama laboratorium wajib diisi." }
            require(capacity > 0) { "Kapasitas laboratorium harus lebih dari 0." }

            val resolvedShared = isSharedRoom || majorId == Lab.SHARED_MAJOR_ID || majorId.isBlank()
            val resolvedMajorId = if (resolvedShared) Lab.SHARED_MAJOR_ID else majorId.trim()
            val resolvedMajorCode = if (resolvedShared) Lab.SHARED_MAJOR_CODE else majorCode.trim().uppercase().ifBlank { "UMUM" }

            labsCollection.document(code).update(
                mapOf(
                    "name" to name.trim(),
                    "capacity" to capacity,
                    "location" to location.trim(),
                    "picName" to picName.trim(),
                    "picUserId" to picUserId.trim(),
                    "picNip" to picNip.trim(),
                    "picPosition" to picPosition.trim(),
                    "isActive" to isActive,
                    "majorId" to resolvedMajorId,
                    "majorCode" to resolvedMajorCode,
                    "isSharedRoom" to resolvedShared,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            refreshLabs()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal memperbarui data lab", e)
            Result.failure(e)
        }
    }

    suspend fun updateLabManagerLink(
        code: String,
        picUserId: String,
        picName: String,
        picNip: String,
        picPosition: String
    ): Result<Unit> {
        return try {
            require(code.isNotBlank()) { "Kode laboratorium tidak valid." }
            labsCollection.document(code).update(
                mapOf(
                    "picUserId" to picUserId.trim(),
                    "picName" to picName.trim(),
                    "picNip" to picNip.trim(),
                    "picPosition" to picPosition.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            refreshLabs()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal memperbarui penanggung jawab lab $code", e)
            Result.failure(e)
        }
    }

    suspend fun addLab(lab: Lab): Result<Unit> {
        return try {
            val normalizedCode = lab.code.trim().uppercase()
            require(normalizedCode.isNotBlank()) { "Kode laboratorium wajib diisi." }
            require(lab.name.trim().isNotBlank()) { "Nama laboratorium wajib diisi." }
            require(lab.capacity > 0) { "Kapasitas laboratorium harus lebih dari 0." }

            val existing = labsCollection.document(normalizedCode).get().await()
            if (existing.exists()) {
                return Result.failure(IllegalStateException("Kode laboratorium '$normalizedCode' sudah terdaftar."))
            }

            val resolvedShared = lab.isSharedRoom || lab.majorId == Lab.SHARED_MAJOR_ID || lab.majorId.isBlank()
            val resolvedMajorId = if (resolvedShared) Lab.SHARED_MAJOR_ID else lab.majorId.trim()
            val resolvedMajorCode = if (resolvedShared) Lab.SHARED_MAJOR_CODE else lab.majorCode.trim().uppercase().ifBlank { "UMUM" }

            labsCollection.document(normalizedCode).set(
                mapOf(
                    "code" to normalizedCode,
                    "name" to lab.name.trim(),
                    "capacity" to lab.capacity,
                    "location" to lab.location.trim(),
                    "isActive" to lab.isActive,
                    "picName" to lab.picName.trim(),
                    "picUserId" to lab.picUserId.trim(),
                    "picNip" to lab.picNip.trim(),
                    "picPosition" to lab.picPosition.trim(),
                    "majorId" to resolvedMajorId,
                    "majorCode" to resolvedMajorCode,
                    "isSharedRoom" to resolvedShared,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            refreshLabs()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal menambah lab baru", e)
            Result.failure(e)
        }
    }

    suspend fun deleteLab(code: String): Result<Unit> {
        return try {
            require(code.isNotBlank()) { "Kode laboratorium tidak valid." }

            val linkedAssets = assetsCollection.whereEqualTo("labId", code).limit(1).get().await()
            if (!linkedAssets.isEmpty) {
                return Result.failure(
                    IllegalStateException("Laboratorium '$code' tidak dapat dihapus karena masih memiliki aset inventaris terdaftar.")
                )
            }

            val activeBookings = bookingsCollection.whereEqualTo("labId", code).get().await()
                .toObjects(LabBooking::class.java)
                .filter { it.status == BookingStatus.PENDING.code || it.status == BookingStatus.APPROVED.code }
            if (activeBookings.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Laboratorium '$code' tidak dapat dihapus karena masih memiliki ${activeBookings.size} jadwal/peminjaman ruang aktif.")
                )
            }

            val activeLoans = loansCollection.whereEqualTo("labId", code).get().await()
                .toObjects(EquipmentLoan::class.java)
                .filter { it.status != LoanStatus.RETURNED.code }
            if (activeLoans.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Laboratorium '$code' tidak dapat dihapus karena masih memiliki ${activeLoans.size} peminjaman alat aktif.")
                )
            }

            val openReportStatuses = setOf(
                DamageReportStatus.PENDING.code,
                DamageReportStatus.VERIFIED.code,
                DamageReportStatus.IN_REPAIR.code
            )
            val openReports = reportsCollection.whereEqualTo("labId", code).get().await()
                .toObjects(DamageReport::class.java)
                .filter { it.status in openReportStatuses }
            if (openReports.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException("Laboratorium '$code' tidak dapat dihapus karena masih memiliki ${openReports.size} laporan kerusakan belum selesai.")
                )
            }

            labsCollection.document(code).delete().await()
            refreshLabs()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal menghapus laboratorium", e)
            Result.failure(e)
        }
    }

    suspend fun getLabsOnce(forceRefresh: Boolean = false): List<Lab> {
        return try {
            val snapshot = FirestoreQueryUtils.getQueryCacheFirstWithTtl(
                query = labsCollection.whereEqualTo("isActive", true),
                cacheKey = CACHE_KEY_LABS_ACTIVE,
                logTag = "LabRepo",
                operationDesc = "getLabsOnce",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            snapshot.toObjects(Lab::class.java).sortedBy { it.code }
        } catch (e: Exception) {
            Log.e("LabRepo", "Gagal mengambil daftar lab", e)
            emptyList()
        }
    }

    suspend fun seedInitialLabsIfEmpty() {
        try {
            val snapshot = try {
                labsCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }
            if (snapshot.isEmpty) {
                val initialLabs = listOf(
                    Lab(code = "TKJ1", name = "Lab TKJ 1", capacity = 36, location = "Gedung A Lt. 2", isActive = true, picName = "Staf 1", majorId = "major_tkj", majorCode = "TKJ", isSharedRoom = false),
                    Lab(code = "TKJ2", name = "Lab TKJ 2", capacity = 36, location = "Gedung A Lt. 2", isActive = true, picName = "Kepala Lab", majorId = "major_tkj", majorCode = "TKJ", isSharedRoom = false),
                    Lab(code = "TKJ3", name = "Lab TKJ 3", capacity = 36, location = "Gedung A Lt. 2", isActive = true, picName = "Staf 2", majorId = "major_tkj", majorCode = "TKJ", isSharedRoom = false),
                    Lab(code = "TIK", name = "Lab TIK Bersama", capacity = 40, location = "Gedung B Lt. 1", isActive = true, picName = "Kepala Lab", majorId = Lab.SHARED_MAJOR_ID, majorCode = Lab.SHARED_MAJOR_CODE, isSharedRoom = true),
                    Lab(code = "SRV", name = "Lab Server/Kaprog TKJ", capacity = 15, location = "Gedung A Lt. 2", isActive = true, picName = "Kaprog TKJ", majorId = "major_tkj", majorCode = "TKJ", isSharedRoom = false)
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
                        "majorId" to lab.majorId,
                        "majorCode" to lab.majorCode,
                        "isSharedRoom" to lab.isSharedRoom,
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
