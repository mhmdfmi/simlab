package com.example.data.repository.booking

import android.content.Context
import android.util.Log
import com.example.data.model.booking.BookingStatus
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.domain.booking.BookingConflictValidator
import com.example.domain.shared.HistoryDeduplicator
import com.example.util.ScheduleTimeUtils
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils
import com.example.data.repository.governance.SystemConfigRepository

class BookingRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val bookingsCollection = db.collection("lab_bookings")
    private val systemConfigRepository = SystemConfigRepository(db)

    private fun scopedBookingsFlow(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): Flow<List<LabBooking>> {
        if (allowedLabIds != null) {
            val cleanAllowed = allowedLabIds.filter { it.isNotBlank() && it != "ALL" }.distinct()
            val targetLabs = if (!labIdFilter.isNullOrBlank() && labIdFilter != "ALL") {
                if (labIdFilter !in cleanAllowed) return flowOf(emptyList())
                listOf(labIdFilter, "ALL").distinct()
            } else {
                (cleanAllowed + "ALL").distinct()
            }
            return FirestoreQueryUtils.observeChunkedLabField(
                collection = bookingsCollection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(LabBooking::class.java) },
                logTag = "BookingRepo",
                orderByDescField = "createdAt",
                limitPerChunk = 500L
            ).map { list -> HistoryDeduplicator.deduplicateAndSortBookings(list) }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            bookingsCollection
        } else {
            bookingsCollection.whereIn("labId", listOf(labIdFilter, "ALL"))
        }
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(500L)
        return query.snapshots().map { snapshot ->
            HistoryDeduplicator.deduplicateAndSortBookings(snapshot.toObjects(LabBooking::class.java))
        }.safeFirestoreList("BookingRepo")
    }

    fun observeActiveBookings(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<LabBooking>> {
        return scopedBookingsFlow(labIdFilter, allowedLabIds).map { list ->
            list.filter { it.status == BookingStatus.PENDING.code || it.status == BookingStatus.APPROVED.code }
                .sortedByDescending { it.startTime?.seconds ?: it.createdAt?.seconds ?: 0L }
        }
    }

    fun observeAllBookings(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<LabBooking>> {
        return scopedBookingsFlow(labIdFilter, allowedLabIds).map { list ->
            list.sortedByDescending { it.startTime?.seconds ?: it.createdAt?.seconds ?: 0L }
        }
    }

    fun observeFixedKbmSchedules(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<LabBooking>> {
        return observeAllBookings(labIdFilter, allowedLabIds).map { list ->
            val dayOrder = mapOf(
                "Senin" to 1, "Selasa" to 2, "Rabu" to 3,
                "Kamis" to 4, "Jumat" to 5, "Sabtu" to 6
            )
            list.filter { it.isKbmSchedule() }
                .sortedWith(
                    compareBy<LabBooking>(
                        { dayOrder[it.dayOfWeek] ?: 99 },
                        { ScheduleTimeUtils.parseTimeRange(it.lessonHour)?.startMinutes ?: 0 },
                        { it.labId }
                    )
                )
        }
    }

    fun observeArchivedBookings(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<LabBooking>> {
        return scopedBookingsFlow(labIdFilter, allowedLabIds).map { list ->
            list.filter {
                it.status == BookingStatus.COMPLETED.code ||
                    it.status == BookingStatus.REJECTED.code ||
                    it.status == BookingStatus.CANCELLED.code
            }.sortedByDescending { it.archivedAt?.seconds ?: it.updatedAt?.seconds ?: 0L }
        }
    }

    /**
     * Loads full semester history (max 6 months / 186 days) from Firestore without
     * the realtime 500-document cap so older semester bookings remain reportable.
     */
    suspend fun loadSemesterBookingsForReport(
        startIso: String,
        endIso: String,
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): List<LabBooking> {
        val rangeError = ScheduleTimeUtils.validateSemesterRange(startIso, endIso)
        require(rangeError == null) { rangeError ?: "Rentang semester tidak valid." }

        val targetLabs: List<String>? = if (allowedLabIds != null) {
            val cleanAllowed = allowedLabIds.map { it.trim().uppercase() }.filter { it.isNotBlank() && it != "ALL" }.distinct()
            if (!labIdFilter.isNullOrBlank() && !labIdFilter.equals("ALL", ignoreCase = true)) {
                val cleanFilter = labIdFilter.trim().uppercase()
                if (cleanFilter !in cleanAllowed) return emptyList()
                listOf(cleanFilter, "ALL").distinct()
            } else {
                (cleanAllowed + "ALL").distinct()
            }
        } else if (!labIdFilter.isNullOrBlank() && !labIdFilter.equals("ALL", ignoreCase = true)) {
            listOf(labIdFilter.trim().uppercase(), "ALL").distinct()
        } else {
            null
        }

        val rawBookings = if (targetLabs == null) {
            bookingsCollection.get().await().toObjects(LabBooking::class.java)
        } else {
            val collected = mutableListOf<LabBooking>()
            targetLabs.chunked(10).forEach { chunk ->
                val snap = bookingsCollection.whereIn("labId", chunk).get().await()
                collected.addAll(snap.toObjects(LabBooking::class.java))
            }
            collected
        }

        val isoFmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        return HistoryDeduplicator.deduplicateAndSortBookings(rawBookings)
            .filter { booking ->
                if (booking.isDummyData) return@filter false
                if (booking.isKbmSchedule()) {
                    booking.status == BookingStatus.APPROVED.code || booking.status == BookingStatus.PENDING.code
                } else {
                    val bookingIso = booking.dateString.trim().ifBlank {
                        val ts = booking.startTime ?: booking.createdAt
                        ts?.toDate()?.let { isoFmt.format(it) }.orEmpty()
                    }
                    bookingIso.isNotBlank() && bookingIso >= startIso && bookingIso <= endIso
                }
            }
    }

    private suspend fun findConflictFromDb(
        candidate: LabBooking,
        excludeId: String? = null,
        onlyApproved: Boolean = false
    ): LabBooking? {
        val schoolHours = systemConfigRepository.getSchoolOperationalHoursOnce()
        val scopedQuery = if (candidate.labId == "ALL" || candidate.applyToAllLabs || candidate.labId.isBlank()) {
            bookingsCollection
        } else {
            bookingsCollection.whereIn("labId", listOf(candidate.labId, "ALL"))
        }
        val existing = scopedQuery.get().await().toObjects(LabBooking::class.java)
        return BookingConflictValidator.findConflict(
            candidate = candidate,
            existingBookings = existing,
            schoolHours = schoolHours,
            excludeId = excludeId,
            onlyApproved = onlyApproved
        )
    }

    private suspend fun resolveBookingScopeFields(booking: LabBooking): Triple<String, String, String> {
        val cleanLab = booking.labId.trim().uppercase()
        if (cleanLab == "ALL" || booking.applyToAllLabs) {
            val resolvedScope = booking.scopeType.ifBlank {
                if (booking.majorId.isBlank() || booking.majorId == Lab.SHARED_MAJOR_ID || booking.majorId == "ALL") {
                    LabBooking.SCOPE_SHARED_GLOBAL
                } else {
                    LabBooking.SCOPE_MAJOR_ALL
                }
            }
            val resolvedMajorId = if (resolvedScope == LabBooking.SCOPE_SHARED_GLOBAL) Lab.SHARED_MAJOR_ID else booking.majorId
            val resolvedMajorCode = if (resolvedScope == LabBooking.SCOPE_SHARED_GLOBAL) Lab.SHARED_MAJOR_CODE else booking.majorCode.ifBlank { Lab.SHARED_MAJOR_CODE }
            return Triple(resolvedMajorId, resolvedMajorCode, resolvedScope)
        }
        val labMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, cleanLab)
        return Triple(
            booking.majorId.ifBlank { labMeta.majorId },
            booking.majorCode.ifBlank { labMeta.majorCode },
            LabBooking.SCOPE_LAB
        )
    }

    suspend fun createBooking(booking: LabBooking): Result<String> {
        return try {
            val (resolvedMajorId, resolvedMajorCode, resolvedScope) = resolveBookingScopeFields(booking)
            val normalizedBooking = booking.copy(
                majorId = resolvedMajorId,
                majorCode = resolvedMajorCode,
                scopeType = resolvedScope
            )
            BookingConflictValidator.validateBookingFields(normalizedBooking)

            val conflict = findConflictFromDb(normalizedBooking, excludeId = null, onlyApproved = false)
            if (conflict != null) {
                return Result.failure(
                    IllegalStateException(
                        "Jadwal bentrok pada ${booking.labName.ifBlank { booking.labId }} dengan '${conflict.purpose.ifBlank { conflict.subjectName }}' (${conflict.lessonHour.ifBlank { conflict.borrowerName }})."
                    )
                )
            }

            val isKbm = normalizedBooking.isKbmSchedule()
            val normalizedBookingType = if (isKbm) "KBM_TETAP" else normalizedBooking.bookingType.ifBlank { "REGULAR" }
            val docRef = bookingsCollection.document()
            val payload = mapOf(
                "labId" to normalizedBooking.labId,
                "labName" to normalizedBooking.labName,
                "majorId" to resolvedMajorId,
                "majorCode" to resolvedMajorCode,
                "scopeType" to resolvedScope,
                "borrowerType" to normalizedBooking.borrowerType,
                "borrowerName" to normalizedBooking.borrowerName,
                "borrowerClass" to normalizedBooking.borrowerClass,
                "purpose" to normalizedBooking.purpose,
                "bookingType" to normalizedBookingType,
                "dayOfWeek" to normalizedBooking.dayOfWeek,
                "dateString" to if (isKbm) "" else normalizedBooking.dateString,
                "lessonHour" to normalizedBooking.lessonHour,
                "subjectName" to normalizedBooking.subjectName,
                "teacherName" to normalizedBooking.teacherName,
                "isRecurringKBM" to isKbm,
                "isFullDay" to normalizedBooking.isFullDay,
                "overrideKbm" to (normalizedBooking.overrideKbm || normalizedBooking.isFullDay),
                "transitionMinutes" to normalizedBooking.transitionMinutes.coerceAtLeast(0),
                "applyToAllLabs" to (normalizedBooking.applyToAllLabs || normalizedBooking.labId == "ALL"),
                "isDummyData" to normalizedBooking.isDummyData,
                "startTime" to normalizedBooking.startTime,
                "endTime" to normalizedBooking.endTime,
                "status" to normalizedBooking.status,
                "createdBy" to normalizedBooking.createdBy,
                "createdByName" to normalizedBooking.createdByName,
                "decidedBy" to normalizedBooking.decidedBy,
                "decidedByName" to normalizedBooking.decidedByName,
                "rejectionReason" to "",
                "proofPhotoBase64" to normalizedBooking.proofPhotoBase64,
                "proofPhotoCapturedAt" to normalizedBooking.proofPhotoCapturedAt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            FirestoreProvider.awaitOnlineOrQueued(docRef.set(payload))
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal membuat peminjaman lab", e)
            Result.failure(e)
        }
    }

    suspend fun updateBooking(booking: LabBooking): Result<Unit> {
        return try {
            require(booking.id.isNotBlank()) { "ID jadwal tidak valid." }
            val (resolvedMajorId, resolvedMajorCode, resolvedScope) = resolveBookingScopeFields(booking)
            val normalizedBooking = booking.copy(
                majorId = resolvedMajorId,
                majorCode = resolvedMajorCode,
                scopeType = resolvedScope
            )
            BookingConflictValidator.validateBookingFields(normalizedBooking)

            val isActiveStatus = normalizedBooking.status == BookingStatus.PENDING.code || normalizedBooking.status == BookingStatus.APPROVED.code
            if (isActiveStatus) {
                val conflict = findConflictFromDb(normalizedBooking, excludeId = normalizedBooking.id, onlyApproved = false)
                if (conflict != null) {
                    return Result.failure(
                        IllegalStateException(
                            "Pembaruan gagal: Jadwal bentrok pada ${normalizedBooking.labName.ifBlank { normalizedBooking.labId }} dengan '${conflict.purpose.ifBlank { conflict.subjectName }}'."
                        )
                    )
                }
            }

            val isKbm = normalizedBooking.isKbmSchedule()
            val normalizedBookingType = if (isKbm) "KBM_TETAP" else normalizedBooking.bookingType.ifBlank { "REGULAR" }
            val updates = mutableMapOf<String, Any?>(
                "labId" to normalizedBooking.labId,
                "labName" to normalizedBooking.labName,
                "majorId" to resolvedMajorId,
                "majorCode" to resolvedMajorCode,
                "scopeType" to resolvedScope,
                "borrowerType" to normalizedBooking.borrowerType,
                "borrowerName" to normalizedBooking.borrowerName,
                "borrowerClass" to normalizedBooking.borrowerClass,
                "purpose" to normalizedBooking.purpose,
                "bookingType" to normalizedBookingType,
                "dayOfWeek" to normalizedBooking.dayOfWeek,
                "dateString" to if (isKbm) "" else normalizedBooking.dateString,
                "lessonHour" to normalizedBooking.lessonHour,
                "subjectName" to normalizedBooking.subjectName,
                "teacherName" to normalizedBooking.teacherName,
                "isRecurringKBM" to isKbm,
                "isFullDay" to normalizedBooking.isFullDay,
                "overrideKbm" to (normalizedBooking.overrideKbm || normalizedBooking.isFullDay),
                "transitionMinutes" to normalizedBooking.transitionMinutes.coerceAtLeast(0),
                "applyToAllLabs" to (normalizedBooking.applyToAllLabs || normalizedBooking.labId == "ALL"),
                "startTime" to normalizedBooking.startTime,
                "endTime" to normalizedBooking.endTime,
                "status" to normalizedBooking.status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (normalizedBooking.proofPhotoBase64.isNotBlank()) {
                updates["proofPhotoBase64"] = normalizedBooking.proofPhotoBase64
                if (normalizedBooking.proofPhotoCapturedAt.isNotBlank()) {
                    updates["proofPhotoCapturedAt"] = normalizedBooking.proofPhotoCapturedAt
                }
            }
            FirestoreProvider.awaitOnlineOrQueued(bookingsCollection.document(normalizedBooking.id).update(updates))
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal memperbarui peminjaman lab", e)
            Result.failure(e)
        }
    }

    suspend fun swapBookingClass(bookingId: String, newClass: String): Result<Unit> {
        return try {
            require(bookingId.isNotBlank()) { "ID jadwal tidak valid." }
            val trimmed = newClass.trim()
            require(trimmed.isNotBlank()) { "Nama kelas pengganti wajib diisi." }
            FirestoreProvider.awaitOnlineOrQueued(
                bookingsCollection.document(bookingId).update(
                    mapOf("borrowerClass" to trimmed, "updatedAt" to FieldValue.serverTimestamp())
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal mengganti kelas jadwal", e)
            Result.failure(e)
        }
    }

    suspend fun deleteBooking(bookingId: String): Result<Unit> {
        return try {
            FirestoreProvider.awaitOnlineOrQueued(bookingsCollection.document(bookingId).delete())
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal menghapus peminjaman lab", e)
            Result.failure(e)
        }
    }

    suspend fun approveBooking(bookingId: String, actorId: String, actorName: String): Result<Unit> {
        return try {
            FirestoreProvider.requireOnlineForAtomicTransaction("Persetujuan peminjaman lab")
            val docRef = bookingsCollection.document(bookingId)
            val booking = docRef.get().await().toObject(LabBooking::class.java)
                ?: return Result.failure(IllegalStateException("Data peminjaman tidak ditemukan."))
            FirestoreQueryUtils.resolveLabScopeMeta(db, booking.labId)

            val conflict = findConflictFromDb(booking, excludeId = bookingId, onlyApproved = true)
            if (conflict != null) {
                return Result.failure(
                    IllegalStateException(
                        "Tidak dapat disetujui karena bentrok dengan jadwal aktif '${conflict.purpose.ifBlank { conflict.subjectName }}' di ${booking.labId}."
                    )
                )
            }

            db.runTransaction { tx ->
                val fresh = tx.get(docRef).toObject(LabBooking::class.java)
                    ?: throw IllegalStateException("Data peminjaman tidak ditemukan.")
                if (fresh.status != BookingStatus.PENDING.code) {
                    throw IllegalStateException("Pengajuan ini sudah berstatus ${BookingStatus.fromCode(fresh.status).displayName}.")
                }
                tx.update(
                    docRef,
                    mapOf(
                        "status" to BookingStatus.APPROVED.code,
                        "decidedBy" to actorId,
                        "decidedByName" to actorName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal menyetujui peminjaman", e)
            Result.failure(e)
        }
    }

    suspend fun rejectBooking(bookingId: String, actorId: String, actorName: String, reason: String): Result<Unit> {
        return try {
            FirestoreProvider.requireOnlineForAtomicTransaction("Penolakan peminjaman lab")
            val docRef = bookingsCollection.document(bookingId)
            db.runTransaction { tx ->
                val fresh = tx.get(docRef).toObject(LabBooking::class.java)
                    ?: throw IllegalStateException("Data peminjaman tidak ditemukan.")
                if (fresh.status != BookingStatus.PENDING.code) {
                    throw IllegalStateException("Hanya pengajuan menunggu yang dapat ditolak.")
                }
                tx.update(
                    docRef,
                    mapOf(
                        "status" to BookingStatus.REJECTED.code,
                        "decidedBy" to actorId,
                        "decidedByName" to actorName,
                        "rejectionReason" to reason,
                        "archivedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal menolak peminjaman", e)
            Result.failure(e)
        }
    }

    suspend fun completeBooking(bookingId: String): Result<Unit> {
        return try {
            FirestoreProvider.requireOnlineForAtomicTransaction("Penyelesaian peminjaman lab")
            val docRef = bookingsCollection.document(bookingId)
            db.runTransaction { tx ->
                val fresh = tx.get(docRef).toObject(LabBooking::class.java)
                    ?: throw IllegalStateException("Data peminjaman tidak ditemukan.")
                if (fresh.status == BookingStatus.COMPLETED.code) {
                    throw IllegalStateException("Peminjaman ini sudah ditandai selesai.")
                }
                if (fresh.status != BookingStatus.APPROVED.code) {
                    throw IllegalStateException("Hanya peminjaman yang disetujui yang dapat diselesaikan.")
                }
                tx.update(
                    docRef,
                    mapOf(
                        "status" to BookingStatus.COMPLETED.code,
                        "archivedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal menyelesaikan peminjaman", e)
            Result.failure(e)
        }
    }

    suspend fun clearDummyData(): Result<Int> =
        BookingSeedHelper.clearDummyData(db, bookingsCollection)

    suspend fun seedInitialBookingsIfEmpty() =
        BookingSeedHelper.seedInitialBookingsIfEmpty(db, bookingsCollection)
}
