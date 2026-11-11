package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.BookingStatus
import com.example.data.model.BorrowerType
import com.example.data.model.LabBooking
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class BookingRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val bookingsCollection = db.collection("lab_bookings")

    fun observeActiveBookings(labIdFilter: String? = null): Flow<List<LabBooking>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            bookingsCollection
        } else {
            bookingsCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(LabBooking::class.java)
                .filter { it.status == BookingStatus.PENDING.code || it.status == BookingStatus.APPROVED.code }
                .sortedByDescending { it.startTime?.seconds ?: 0L }
        }
    }

    fun observeArchivedBookings(labIdFilter: String? = null): Flow<List<LabBooking>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            bookingsCollection
        } else {
            bookingsCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(LabBooking::class.java)
                .filter { it.status == BookingStatus.COMPLETED.code || it.status == BookingStatus.REJECTED.code || it.status == BookingStatus.CANCELLED.code }
                .sortedByDescending { it.archivedAt?.seconds ?: it.updatedAt?.seconds ?: 0L }
        }
    }

    suspend fun createBooking(booking: LabBooking): Result<String> {
        return try {
            val startSec = booking.startTime?.seconds ?: 0L
            val endSec = booking.endTime?.seconds ?: 0L

            require(endSec > startSec) { "Waktu selesai harus lebih besar daripada waktu mulai." }

            // Deteksi bentrok jadwal pada lab yang sama
            val existing = bookingsCollection
                .whereEqualTo("labId", booking.labId)
                .get()
                .await()
                .toObjects(LabBooking::class.java)
                .filter { it.status == BookingStatus.APPROVED.code || it.status == BookingStatus.PENDING.code }

            val isConflict = existing.any { item ->
                val itStart = item.startTime?.seconds ?: 0L
                val itEnd = item.endTime?.seconds ?: 0L
                // Overlap condition: startA < endB && endA > startB
                startSec < itEnd && endSec > itStart
            }

            if (isConflict) {
                return Result.failure(IllegalStateException("Jadwal bentrok dengan peminjaman lain pada laboratorium ini."))
            }

            val docRef = bookingsCollection.document()
            val payload = mapOf(
                "labId" to booking.labId,
                "labName" to booking.labName,
                "borrowerType" to booking.borrowerType,
                "borrowerName" to booking.borrowerName,
                "borrowerClass" to booking.borrowerClass,
                "purpose" to booking.purpose,
                "startTime" to booking.startTime,
                "endTime" to booking.endTime,
                "status" to booking.status,
                "createdBy" to booking.createdBy,
                "createdByName" to booking.createdByName,
                "decidedBy" to booking.decidedBy,
                "decidedByName" to booking.decidedByName,
                "rejectionReason" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal membuat peminjaman lab", e)
            Result.failure(e)
        }
    }

    suspend fun approveBooking(bookingId: String, actorId: String, actorName: String): Result<Unit> {
        return try {
            bookingsCollection.document(bookingId).update(
                mapOf(
                    "status" to BookingStatus.APPROVED.code,
                    "decidedBy" to actorId,
                    "decidedByName" to actorName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal menyetujui peminjaman", e)
            Result.failure(e)
        }
    }

    suspend fun rejectBooking(bookingId: String, actorId: String, actorName: String, reason: String): Result<Unit> {
        return try {
            bookingsCollection.document(bookingId).update(
                mapOf(
                    "status" to BookingStatus.REJECTED.code,
                    "decidedBy" to actorId,
                    "decidedByName" to actorName,
                    "rejectionReason" to reason,
                    "archivedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal menolak peminjaman", e)
            Result.failure(e)
        }
    }

    suspend fun completeBooking(bookingId: String): Result<Unit> {
        return try {
            bookingsCollection.document(bookingId).update(
                mapOf(
                    "status" to BookingStatus.COMPLETED.code,
                    "archivedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal menyelesaikan peminjaman", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialBookingsIfEmpty() {
        try {
            val snapshot = bookingsCollection.limit(1).get().await()
            if (snapshot.isEmpty) {
                val cal = Calendar.getInstance()
                cal.set(Calendar.HOUR_OF_DAY, 8)
                cal.set(Calendar.MINUTE, 0)
                val start1 = Timestamp(cal.time)
                cal.add(Calendar.HOUR_OF_DAY, 3)
                val end1 = Timestamp(cal.time)

                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 10)
                val start2 = Timestamp(cal.time)
                cal.add(Calendar.HOUR_OF_DAY, 2)
                val end2 = Timestamp(cal.time)

                val sampleBookings = listOf(
                    LabBooking(
                        labId = "TKJ1",
                        labName = "Lab TKJ 1",
                        borrowerType = BorrowerType.TEACHER.code,
                        borrowerName = "Ahmad S.Kom",
                        borrowerClass = "Kelas XII TKJ 1",
                        purpose = "Praktikum Konfigurasi Firewall & Mikrotik Routing",
                        startTime = start1,
                        endTime = end1,
                        status = BookingStatus.APPROVED.code,
                        createdByName = "Staf 1",
                        decidedByName = "Kaprog"
                    ),
                    LabBooking(
                        labId = "TKJ2",
                        labName = "Lab TKJ 2",
                        borrowerType = BorrowerType.TEACHER.code,
                        borrowerName = "Nurul M.Pd",
                        borrowerClass = "Kelas XI TKJ 2",
                        purpose = "Simulasi Splicing Kabel Fiber Optik",
                        startTime = start2,
                        endTime = end2,
                        status = BookingStatus.PENDING.code,
                        createdByName = "Kepala Lab TIK"
                    )
                )

                val batch = db.batch()
                for (b in sampleBookings) {
                    val ref = bookingsCollection.document()
                    batch.set(ref, mapOf(
                        "labId" to b.labId,
                        "labName" to b.labName,
                        "borrowerType" to b.borrowerType,
                        "borrowerName" to b.borrowerName,
                        "borrowerClass" to b.borrowerClass,
                        "purpose" to b.purpose,
                        "startTime" to b.startTime,
                        "endTime" to b.endTime,
                        "status" to b.status,
                        "createdBy" to "system-seed",
                        "createdByName" to b.createdByName,
                        "decidedBy" to "",
                        "decidedByName" to b.decidedByName,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }
                batch.commit().await()
                Log.d("BookingRepo", "Seeding awal peminjaman ruangan lab berhasil.")
            }
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal inisialisasi peminjaman awal", e)
        }
    }
}
