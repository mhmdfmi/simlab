package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.BorrowerType
import com.example.data.model.EquipmentLoan
import com.example.data.model.LoanItem
import com.example.data.model.LoanStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar

class LoanRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val loansCollection = db.collection("equipment_loans")
    private val assetsCollection = db.collection("assets")

    fun observeActiveLoans(labIdFilter: String? = null): Flow<List<EquipmentLoan>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            loansCollection
        } else {
            loansCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(EquipmentLoan::class.java)
                .filter { it.status == LoanStatus.BORROWED.code || it.status == LoanStatus.OVERDUE.code || it.status == LoanStatus.PARTIALLY_RETURNED.code }
                .sortedByDescending { it.loanDate?.seconds ?: 0L }
        }
    }

    fun observeArchivedLoans(labIdFilter: String? = null): Flow<List<EquipmentLoan>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            loansCollection
        } else {
            loansCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(EquipmentLoan::class.java)
                .filter { it.status == LoanStatus.RETURNED.code }
                .sortedByDescending { it.returnedAt?.seconds ?: 0L }
        }
    }

    suspend fun createLoan(loan: EquipmentLoan): Result<String> {
        return try {
            require(loan.items.isNotEmpty()) { "Daftar alat yang dipinjam tidak boleh kosong." }

            val batch = db.batch()
            val docRef = loansCollection.document()

            // Buat dokumen loan
            val payload = mapOf(
                "labId" to loan.labId,
                "labName" to loan.labName,
                "borrowerType" to loan.borrowerType,
                "borrowerName" to loan.borrowerName,
                "borrowerClass" to loan.borrowerClass,
                "loanDate" to (loan.loanDate ?: FieldValue.serverTimestamp()),
                "dueDate" to loan.dueDate,
                "status" to LoanStatus.BORROWED.code,
                "items" to loan.items.map {
                    mapOf(
                        "assetId" to it.assetId,
                        "assetName" to it.assetName,
                        "quantity" to it.quantity,
                        "conditionOut" to it.conditionOut,
                        "conditionIn" to it.conditionIn
                    )
                },
                "notes" to loan.notes,
                "createdBy" to loan.createdBy,
                "createdByName" to loan.createdByName,
                "approvedBy" to loan.approvedBy,
                "approvedByName" to loan.approvedByName,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(docRef, payload)

            // Kurangi stok tersedia (availableStock) pada aset bersangkutan
            for (item in loan.items) {
                if (item.assetId.isNotBlank()) {
                    val assetRef = assetsCollection.document(item.assetId)
                    batch.update(assetRef, "availableStock", FieldValue.increment(-item.quantity.toLong()))
                }
            }

            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal mencatat peminjaman alat", e)
            Result.failure(e)
        }
    }

    suspend fun returnLoan(loanId: String, items: List<LoanItem>): Result<Unit> {
        return try {
            val batch = db.batch()
            val loanRef = loansCollection.document(loanId)

            batch.update(
                loanRef,
                mapOf(
                    "status" to LoanStatus.RETURNED.code,
                    "returnedAt" to FieldValue.serverTimestamp(),
                    "archivedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Kembalikan stok tersedia (availableStock) pada aset
            for (item in items) {
                if (item.assetId.isNotBlank()) {
                    val assetRef = assetsCollection.document(item.assetId)
                    batch.update(assetRef, "availableStock", FieldValue.increment(item.quantity.toLong()))
                }
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal memproses pengembalian alat", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialLoansIfEmpty() {
        try {
            val snapshot = loansCollection.limit(1).get().await()
            if (snapshot.isEmpty) {
                val cal = Calendar.getInstance()
                val loanDate = Timestamp(cal.time)
                cal.add(Calendar.DAY_OF_YEAR, 3)
                val dueDate = Timestamp(cal.time)

                val sampleLoan = EquipmentLoan(
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    borrowerType = BorrowerType.STUDENT.code,
                    borrowerName = "Muhammad Rizky",
                    borrowerClass = "XII TKJ 2",
                    loanDate = loanDate,
                    dueDate = dueDate,
                    status = LoanStatus.BORROWED.code,
                    items = listOf(
                        LoanItem(assetName = "Crimping Tool RJ45", quantity = 2, conditionOut = "GOOD"),
                        LoanItem(assetName = "LAN Network Cable Tester", quantity = 1, conditionOut = "GOOD")
                    ),
                    notes = "Praktikum mandiri instalasi kabel jaringan sekolah",
                    createdByName = "Staf 1",
                    approvedByName = "Staf 1"
                )

                val ref = loansCollection.document()
                val payload = mapOf(
                    "labId" to sampleLoan.labId,
                    "labName" to sampleLoan.labName,
                    "borrowerType" to sampleLoan.borrowerType,
                    "borrowerName" to sampleLoan.borrowerName,
                    "borrowerClass" to sampleLoan.borrowerClass,
                    "loanDate" to sampleLoan.loanDate,
                    "dueDate" to sampleLoan.dueDate,
                    "status" to sampleLoan.status,
                    "items" to sampleLoan.items.map {
                        mapOf(
                            "assetId" to it.assetId,
                            "assetName" to it.assetName,
                            "quantity" to it.quantity,
                            "conditionOut" to it.conditionOut,
                            "conditionIn" to it.conditionIn
                        )
                    },
                    "notes" to sampleLoan.notes,
                    "createdBy" to "system-seed",
                    "createdByName" to sampleLoan.createdByName,
                    "approvedBy" to "system-seed",
                    "approvedByName" to sampleLoan.approvedByName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Log.d("LoanRepo", "Seeding awal peminjaman alat berhasil.")
            }
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal seeding pinjam alat", e)
        }
    }
}
