package com.example.util

import android.util.Base64
import com.example.data.model.documents.LabDocument
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipException

/**
 * Helper utilitas transfer berkas dokumen terpecah (chunked Base64 + GZIP adaptif) untuk Firestore.
 *
 * Kompatibel penuh dengan `firestore.rules` (tanpa field wajib baru):
 * - Setiap chunk Base64 dijaga <= 360.000 karakter (raw/compressed <= 240 KB).
 * - Kompresi GZIP hanya digunakan bila ukuran hasil kompresi lebih kecil daripada berkas asli.
 * - Dokumen lama tanpa GZIP tetap terbaca normal melalui deteksi magic header `0x1F, 0x8B`.
 */
object DocumentFileTransferHelper {

    private const val GZIP_MAGIC_BYTE_0: Byte = 0x1F.toByte()
    private const val GZIP_MAGIC_BYTE_1: Byte = 0x8B.toByte()
    private const val MAX_BATCH_ENCODED_BYTES = 700_000
    private const val MAX_OPS_PER_BATCH = 8

    fun hasGzipMagicHeader(bytes: ByteArray): Boolean {
        return bytes.size >= 2 && bytes[0] == GZIP_MAGIC_BYTE_0 && bytes[1] == GZIP_MAGIC_BYTE_1
    }

    /**
     * Mengompresi array byte dengan GZIP hanya bila menghasilkan ukuran lebih kecil.
     */
    fun compressBytesIfSmaller(rawBytes: ByteArray): ByteArray {
        if (rawBytes.isEmpty()) return rawBytes
        val out = ByteArrayOutputStream(rawBytes.size.coerceAtMost(64 * 1024))
        GZIPOutputStream(out).use { gzip ->
            gzip.write(rawBytes)
        }
        val compressed = out.toByteArray()
        return if (compressed.size < rawBytes.size) compressed else rawBytes
    }

    /**
     * Mendekompresi array byte bila diawali header GZIP valid; jika tidak, kembalikan apa adanya.
     */
    fun decompressBytesIfGzip(bytes: ByteArray, isAlreadyGzipFilename: Boolean = false): ByteArray {
        if (isAlreadyGzipFilename || !hasGzipMagicHeader(bytes)) return bytes
        return try {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { gzip ->
                gzip.readBytes()
            }
        } catch (_: ZipException) {
            bytes
        } catch (_: java.io.EOFException) {
            bytes
        }
    }

    /**
     * Menyiapkan berkas siap unggah (terkompresi GZIP bila lebih hemat ruang).
     * Mengembalikan Pair(fileSiapUnggah, apakahTempBaruYangHarusDihapus).
     */
    fun prepareCompressedFileForUpload(sourceFile: File): Pair<File, Boolean> {
        val originalLength = sourceFile.length()
        if (originalLength <= 256L || !sourceFile.exists()) {
            return sourceFile to false
        }
        val ext = sourceFile.extension.lowercase()
        if (ext == "gz" || ext == "tgz") {
            return sourceFile to false
        }
        val tempCompressed = File.createTempFile("doc_gzip_", ".bin", sourceFile.parentFile)
        return try {
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(tempCompressed).use { fos ->
                    GZIPOutputStream(fos).use { gzip ->
                        input.copyTo(gzip, bufferSize = 16 * 1024)
                    }
                }
            }
            if (tempCompressed.length() in 1L until originalLength) {
                tempCompressed to true
            } else {
                tempCompressed.delete()
                sourceFile to false
            }
        } catch (_: Throwable) {
            tempCompressed.delete()
            sourceFile to false
        }
    }

    private fun isFileGzipMagic(file: File): Boolean {
        if (!file.exists() || file.length() < 2L) return false
        val header = ByteArray(2)
        return try {
            FileInputStream(file).use { input ->
                input.read(header) == 2 && hasGzipMagicHeader(header)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun decompressFileIfGzip(assembledFile: File, targetFile: File, fileName: String) {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val isRawGzipFile = ext == "gz" || ext == "tgz"
        if (isRawGzipFile || !isFileGzipMagic(assembledFile)) {
            if (assembledFile.absolutePath != targetFile.absolutePath) {
                assembledFile.copyTo(targetFile, overwrite = true)
            }
            return
        }
        val tempOut = File.createTempFile("doc_dec_", ".bin", targetFile.parentFile)
        try {
            FileInputStream(assembledFile).use { fis ->
                GZIPInputStream(fis).use { gzip ->
                    FileOutputStream(tempOut).use { fos ->
                        gzip.copyTo(fos, bufferSize = 16 * 1024)
                    }
                }
            }
            if (tempOut.length() > 0L) {
                tempOut.copyTo(targetFile, overwrite = true)
            } else if (assembledFile.absolutePath != targetFile.absolutePath) {
                assembledFile.copyTo(targetFile, overwrite = true)
            }
        } catch (_: Throwable) {
            if (assembledFile.absolutePath != targetFile.absolutePath) {
                assembledFile.copyTo(targetFile, overwrite = true)
            }
        } finally {
            tempOut.delete()
        }
    }

    suspend fun writeFileChunks(
        db: FirebaseFirestore,
        docRef: DocumentReference,
        labId: String,
        file: File,
        chunkRawBytes: Int
    ): Int {
        val chunksRef = docRef.collection("chunks")
        val buffer = ByteArray(chunkRawBytes)
        var chunkIndex = 0
        FileInputStream(file).use { input ->
            var batch = db.batch()
            var opsInBatch = 0
            var encodedBytesInBatch = 0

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
                encodedBytesInBatch += encoded.length

                if (opsInBatch >= MAX_OPS_PER_BATCH || encodedBytesInBatch >= MAX_BATCH_ENCODED_BYTES) {
                    batch.commit().await()
                    batch = db.batch()
                    opsInBatch = 0
                    encodedBytesInBatch = 0
                }
            }
            if (opsInBatch > 0) {
                batch.commit().await()
            }
        }
        return chunkIndex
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
                val assembledTemp = File.createTempFile("doc_raw_", ".bin", targetFile.parentFile)
                try {
                    FileOutputStream(assembledTemp).use { fos ->
                        for (c in chunkSnap.documents) {
                            val b64 = c.getString("data") ?: continue
                            if (b64.isNotBlank()) {
                                val decoded = Base64.decode(b64, Base64.DEFAULT)
                                fos.write(decoded)
                            }
                        }
                    }
                    if (assembledTemp.length() > 0L) {
                        decompressFileIfGzip(assembledTemp, targetFile, doc.fileName)
                        if (targetFile.length() > 0L) {
                            return targetFile
                        }
                    }
                } finally {
                    assembledTemp.delete()
                }
            }
        }

        val fullDoc = docRef.get().await()
        val inlineB64 = fullDoc.getString("fileContentBase64").orEmpty()
        if (inlineB64.isNotBlank()) {
            val decoded = decompressBytesIfGzip(
                Base64.decode(inlineB64, Base64.DEFAULT),
                isAlreadyGzipFilename = doc.fileName.endsWith(".gz", ignoreCase = true)
            )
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
