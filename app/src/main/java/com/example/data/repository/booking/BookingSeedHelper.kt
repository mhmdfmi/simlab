package com.example.data.repository.booking

import android.util.Log
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.BorrowerType
import com.example.data.model.booking.LabBooking
import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import java.util.Calendar

internal object BookingSeedHelper {
    suspend fun clearDummyData(
        db: FirebaseFirestore,
        bookingsCollection: CollectionReference
    ): Result<Int> {
        return try {
            val refs = mutableSetOf<DocumentReference>()
            val snap1 = try {
                bookingsCollection.whereEqualTo("isDummyData", true).get(Source.SERVER).await()
            } catch (_: Exception) {
                bookingsCollection.whereEqualTo("isDummyData", true).get().await()
            }
            snap1.documents.forEach { refs.add(it.reference) }
            val snap2 = try {
                bookingsCollection.whereEqualTo("createdBy", "system-seed").get(Source.SERVER).await()
            } catch (_: Exception) {
                bookingsCollection.whereEqualTo("createdBy", "system-seed").get().await()
            }
            snap2.documents.forEach { refs.add(it.reference) }

            val list = refs.toList()
            for (chunk in list.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            Result.success(list.size)
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal membersihkan data dummy booking", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialBookingsIfEmpty(
        db: FirebaseFirestore,
        bookingsCollection: CollectionReference
    ) {
        try {
            val snapshot = try {
                bookingsCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }
            if (snapshot.isEmpty) {
                val cal = Calendar.getInstance()
                cal.set(Calendar.HOUR_OF_DAY, 8)
                cal.set(Calendar.MINUTE, 0)
                val start1 = Timestamp(cal.time)
                cal.add(Calendar.HOUR_OF_DAY, 3)
                val end1 = Timestamp(cal.time)

                val sampleBookings = listOf(
                    LabBooking(
                        labId = "TKJ1",
                        labName = "Lab TKJ 1",
                        majorId = "major_tkj",
                        majorCode = "TKJ",
                        scopeType = LabBooking.SCOPE_LAB,
                        borrowerType = BorrowerType.TEACHER.code,
                        borrowerName = "Ahmad S.Kom",
                        borrowerClass = "Kelas XII TKJ A",
                        purpose = "Praktikum Konfigurasi Firewall & Mikrotik Routing",
                        bookingType = "KBM_TETAP",
                        dayOfWeek = "Senin",
                        lessonHour = "07:30 - 10:30 (Jam 1 - 4)",
                        subjectName = "Administrasi Server Jaringan",
                        teacherName = "Ahmad S.Kom",
                        isRecurringKBM = true,
                        isDummyData = true,
                        startTime = start1,
                        endTime = end1,
                        status = BookingStatus.APPROVED.code,
                        createdByName = "Staf Lab",
                        decidedByName = "Kaprog TKJ"
                    ),
                    LabBooking(
                        labId = "TKJ2",
                        labName = "Lab TKJ 2",
                        majorId = "major_tkj",
                        majorCode = "TKJ",
                        scopeType = LabBooking.SCOPE_LAB,
                        borrowerType = BorrowerType.TEACHER.code,
                        borrowerName = "Nurul M.Pd",
                        borrowerClass = "Kelas XI TKJ B",
                        purpose = "Simulasi Splicing Kabel Fiber Optik",
                        bookingType = "KBM_TETAP",
                        dayOfWeek = "Selasa",
                        lessonHour = "08:00 - 11:00 (Jam 2 - 5)",
                        subjectName = "Teknologi Jaringan Berbasis Luas",
                        teacherName = "Nurul M.Pd",
                        isRecurringKBM = true,
                        isDummyData = true,
                        startTime = start1,
                        endTime = end1,
                        status = BookingStatus.APPROVED.code,
                        createdByName = "Kepala Lab",
                        decidedByName = "Kaprog TKJ"
                    )
                )

                val batch = db.batch()
                for (b in sampleBookings) {
                    val ref = bookingsCollection.document()
                    batch.set(ref, mapOf(
                        "labId" to b.labId,
                        "labName" to b.labName,
                        "majorId" to b.majorId,
                        "majorCode" to b.majorCode,
                        "scopeType" to b.scopeType,
                        "borrowerType" to b.borrowerType,
                        "borrowerName" to b.borrowerName,
                        "borrowerClass" to b.borrowerClass,
                        "purpose" to b.purpose,
                        "bookingType" to b.bookingType,
                        "dayOfWeek" to b.dayOfWeek,
                        "dateString" to b.dateString,
                        "lessonHour" to b.lessonHour,
                        "subjectName" to b.subjectName,
                        "teacherName" to b.teacherName,
                        "isRecurringKBM" to b.isRecurringKBM,
                        "isFullDay" to false,
                        "overrideKbm" to false,
                        "transitionMinutes" to 0,
                        "applyToAllLabs" to false,
                        "isDummyData" to true,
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
                Log.d("BookingRepo", "Seeding awal peminjaman & jadwal KBM berhasil.")
            }
        } catch (e: Exception) {
            Log.e("BookingRepo", "Gagal inisialisasi peminjaman awal", e)
        }
    }
}
