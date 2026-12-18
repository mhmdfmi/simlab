package com.example.util

import android.util.Base64
import com.example.data.model.documents.LabDocument
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Helper utilitas transfer berkas dokumen terpecah (chunked Base64) untuk Firestore.
 */
object DocumentFileTransferHelper {

    suspend fun writeFileChunks(
        db: FirebaseFirestore,
        docRef: DocumentReference,
        labId: String,
        file: File,
        chunkRawBytes: Int
    ) {
        val chunksRef = docRef.collection("chunks")
        val buffer = ByteArray(chunkRawBytes)
        FileInputStream(file).use { input ->
            var chunkIndex = 0
            var batch = db.batch()
            var opsInBatch = 0

            while (true) {
                var offset = 0
                while (offset < buffer.size) {
                    val read = input.read(buffer, offset, buffer.size - offset)
                    if (read <= 0) break
                    offset += read
                }
                if (offset == 0) break

                val encoded = Base64.encodeToString(buffer, 0, offset, Base64.NO_WRAP)
                val chunkDoc = chunksRef.document(chunkIndex.toString().padStart(5, '0'))
                batch.set(
                    chunkDoc,
                    mapOf(
                        "index" to chunkIndex,
                        "labId" to labId,
                        "data" to encoded
                    )
                )
                chunkIndex++
                opsInBatch++

                if (opsInBatch >= 2) {
                    batch.commit().await()
                    batch = db.batch()
                    opsInBatch = 0
                }
            }
            if (opsInBatch > 0) {
                batch.commit().await()
            }
        }
    }

    suspend fun deleteAllChunks(db: FirebaseFirestore, docRef: DocumentReference) {
        val snap = try {
            docRef.collection("chunks").get().await()
        } catch (_: Exception) {
            return
        }
        if (snap.isEmpty) return
        for (group in snap.documents.chunked(300)) {
            val batch = db.batch()
            group.forEach { batch.delete(it.reference) }
            batch.commit().await()
        }
    }

    suspend fun assembleDocumentToFile(
        docRef: DocumentReference,
        doc: LabDocument,
        targetFile: File
    ): File {
        targetFile.parentFile?.mkdirs()

        if (doc.chunkCount > 0) {
            val chunkSnap = docRef.collection("chunks").orderBy("index").get().await()
            if (!chunkSnap.isEmpty) {
                FileOutputStream(targetFile).use { fos ->
                    for (c in chunkSnap.documents) {
                        val b64 = c.getString("data") ?: continue
                        if (b64.isNotBlank()) {
                            val decoded = Base64.decode(b64, Base64.DEFAULT)
                            fos.write(decoded)
                        }
                    }
                }
                if (targetFile.length() > 0L) {
                    return targetFile
                }
            }
        }

        val fullDoc = docRef.get().await()
        val inlineB64 = fullDoc.getString("fileContentBase64").orEmpty()
        if (inlineB64.isNotBlank()) {
            val decoded = Base64.decode(inlineB64, Base64.DEFAULT)
            targetFile.writeBytes(decoded)
            return targetFile
        }

        val textContent = """
            ============================================================
            DOKUMEN RESMI LABORATORIUM SIMLAB
            ============================================================
            Judul Dokumen: ${doc.title}
            Folder       : ${doc.folderName.ifBlank { "Umum" }}
            Kategori     : ${doc.documentCategory.displayName}
            Ruang Lab    : ${doc.labId}
            Jurusan      : ${doc.majorCode.ifBlank { "UMUM" }}
            Pengunggah   : ${doc.uploadedByName}
            Keterangan   : ${doc.description}
            Ukuran File  : ${doc.fileSize}
            ============================================================
            Petunjuk Pelaksanaan & Tata Tertib:
            1. Setiap peserta praktikum wajib mematuhi aturan K3 dan tata tertib lab.
            2. Penggunaan perangkat praktikum harus di bawah bimbingan guru/teknisi.
            3. Dilarang merusak, memindahkan aset, atau mengubah konfigurasi tanpa izin.
            ============================================================
        """.trimIndent()
        targetFile.writeText(textContent, Charsets.UTF_8)
        return targetFile
    }
}
