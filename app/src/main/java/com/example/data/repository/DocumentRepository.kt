package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.DocumentCategory
import com.example.data.model.LabDocument
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class DocumentRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val docsCollection = db.collection("documents")

    fun observeDocuments(labIdFilter: String? = null): Flow<List<LabDocument>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            docsCollection
        } else {
            docsCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(LabDocument::class.java).sortedByDescending { it.createdAt?.seconds ?: 0L }
        }
    }

    suspend fun addDocument(doc: LabDocument): Result<String> {
        return try {
            val docRef = docsCollection.document()
            val payload = mapOf(
                "labId" to doc.labId,
                "title" to doc.title,
                "category" to doc.category,
                "description" to doc.description,
                "fileUrl" to doc.fileUrl,
                "fileSize" to doc.fileSize,
                "uploadedBy" to doc.uploadedBy,
                "uploadedByName" to doc.uploadedByName,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("DocumentRepo", "Gagal menyimpan dokumen", e)
            Result.failure(e)
        }
    }

    suspend fun deleteDocument(docId: String): Result<Unit> {
        return try {
            docsCollection.document(docId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("DocumentRepo", "Gagal menghapus dokumen", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialDocsIfEmpty() {
        try {
            val snapshot = docsCollection.limit(1).get().await()
            if (snapshot.isEmpty) {
                val sampleDocs = listOf(
                    LabDocument(
                        labId = "TKJ1",
                        title = "SOP Pemakaian Laboratorium TKJ 1",
                        category = DocumentCategory.SOP.code,
                        description = "Prosedur operasional baku pemakaian perangkat komputer & router",
                        fileSize = "1.8 MB",
                        uploadedByName = "Staf 1"
                    ),
                    LabDocument(
                        labId = "TKJ2",
                        title = "Modul Praktikum Penyambungan Fiber Optik",
                        category = DocumentCategory.PANDUAN.code,
                        description = "Panduan K3 dan teknik splicing kabel serat optik kelas XI & XII",
                        fileSize = "4.2 MB",
                        uploadedByName = "Kepala Lab TIK"
                    ),
                    LabDocument(
                        labId = "SRV",
                        title = "Berita Acara Maintenance Server & Backup",
                        category = DocumentCategory.BERITA_ACARA.code,
                        description = "Dokumen verifikasi pemeliharaan berkala server ujian sekolah",
                        fileSize = "850 KB",
                        uploadedByName = "Kaprog"
                    ),
                    LabDocument(
                        labId = "TIK",
                        title = "Tata Tertib dan Disiplin Laboratorium",
                        category = DocumentCategory.TATA_TERTIB.code,
                        description = "Aturan penggunaan ruang dan sanksi pelanggaran fasilitas",
                        fileSize = "620 KB",
                        uploadedByName = "Kepala Lab TIK"
                    )
                )

                val batch = db.batch()
                for (doc in sampleDocs) {
                    val ref = docsCollection.document()
                    batch.set(ref, mapOf(
                        "labId" to doc.labId,
                        "title" to doc.title,
                        "category" to doc.category,
                        "description" to doc.description,
                        "fileUrl" to "https://example.com/docs/${doc.labId}",
                        "fileSize" to doc.fileSize,
                        "uploadedBy" to "system-seed",
                        "uploadedByName" to doc.uploadedByName,
                        "createdAt" to FieldValue.serverTimestamp()
                    ))
                }
                batch.commit().await()
                Log.d("DocumentRepo", "Seeding dokumen awal berhasil.")
            }
        } catch (e: Exception) {
            Log.e("DocumentRepo", "Gagal seed dokumen awal", e)
        }
    }
}
