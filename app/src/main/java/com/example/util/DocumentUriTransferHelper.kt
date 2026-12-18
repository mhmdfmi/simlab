package com.example.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.documents.LabDocument
import com.example.data.repository.documents.DocumentRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

data class PickedDocumentMeta(
    val tempFile: File,
    val fileName: String,
    val fileSizeLabel: String,
    val fileSizeBytes: Long,
    val mimeType: String
)

object DocumentUriTransferHelper {

    suspend fun copyUriToSafeTempFile(
        context: Context,
        uri: Uri,
        uploadPolicy: DocumentUploadPolicy = DocumentUploadPolicy()
    ): Result<PickedDocumentMeta> = withContext(Dispatchers.IO) {
        try {
            var displayName = ""
            var reportedSize = -1L

            runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx).orEmpty()
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }
            }

            val maxAllowedBytes = minOf(uploadPolicy.maxFileSizeBytes, DocumentRepository.MAX_DOCUMENT_BYTES)
            val mime = context.contentResolver.getType(uri).orEmpty().ifBlank { "application/octet-stream" }
            var safeName = displayName.ifBlank {
                uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null } ?: "dokumen_${System.currentTimeMillis()}"
            }
            if (DocumentUploadPolicy.extractExtension(safeName).isBlank()) {
                val mimeExt = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                if (!mimeExt.isNullOrBlank()) {
                    safeName = "$safeName.$mimeExt"
                }
            }

            if (!uploadPolicy.isExtensionAllowed(safeName)) {
                val ext = DocumentUploadPolicy.extractExtension(safeName)
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "Ekstensi '${if (ext.isBlank()) "tanpa ekstensi" else ".$ext"}' tidak diizinkan. " +
                            "Ekstensi yang diperbolehkan: ${uploadPolicy.allowedExtensionsSummary}"
                    )
                )
            }

            if (reportedSize > maxAllowedBytes) {
                val sizeMb = String.format(Locale.US, "%.1f MB", reportedSize.toDouble() / (1024 * 1024))
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "Ukuran berkas ($sizeMb) melebihi kapasitas maksimal (${uploadPolicy.maxFileSizeLabel}, batas sistem 8 MB)."
                    )
                )
            }

            val uploadDir = File(context.cacheDir, "pending_uploads").apply { mkdirs() }
            val tempFile = File(uploadDir, "doc_${UUID.randomUUID()}.tmp")

            var totalBytes = 0L
            val buffer = ByteArray(8192)
            val inputStream = context.contentResolver.openInputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Berkas tidak dapat dibuka dari penyedia sistem."))

            inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        totalBytes += read
                        if (totalBytes > maxAllowedBytes) {
                            tempFile.delete()
                            return@withContext Result.failure(
                                IllegalArgumentException(
                                    "Ukuran berkas melebihi kapasitas maksimal (${uploadPolicy.maxFileSizeLabel}, batas sistem 8 MB)."
                                )
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                }
            }

            if (totalBytes <= 0L) {
                tempFile.delete()
                return@withContext Result.failure(IllegalArgumentException("Berkas kosong (0 byte)."))
            }

            Result.success(
                PickedDocumentMeta(
                    tempFile = tempFile,
                    fileName = safeName,
                    fileSizeLabel = formatReadableSize(totalBytes),
                    fileSizeBytes = totalBytes,
                    mimeType = mime
                )
            )
        } catch (t: Throwable) {
            Result.failure(if (t is Exception) t else RuntimeException(t.message ?: "Gagal membaca berkas", t))
        }
    }

    fun formatReadableSize(bytes: Long): String {
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024 * 1024))
            bytes >= 1024L -> "${bytes / 1024} KB"
            else -> "$bytes B"
        }
    }

    fun sanitizeFileName(raw: String, fallback: String): String {
        val cleaned = raw.trim().replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_")
        return cleaned.ifBlank { fallback }
    }

    suspend fun downloadDocumentToPreviewFile(
        context: Context,
        documentRepository: DocumentRepository,
        doc: LabDocument
    ): Result<File> {
        return try {
            val rawName = if (doc.fileName.isNotBlank()) doc.fileName else "${doc.title}.pdf"
            val fileName = sanitizeFileName(rawName, "dokumen_lab.pdf")
            val docsDir = File(context.cacheDir, "documents").apply { mkdirs() }
            val uniquePrefix = sanitizeFileName(doc.id.ifBlank { "doc" }, "doc")
            val targetFile = File(docsDir, "preview_${uniquePrefix}_$fileName")
            if (targetFile.exists()) {
                targetFile.delete()
            }
            documentRepository.downloadDocumentToFile(doc, targetFile)
        } catch (t: Throwable) {
            Result.failure(if (t is Exception) t else RuntimeException(t.message ?: "Gagal menyiapkan pratinjau.", t))
        }
    }

    fun cleanupTempFile(file: File?) {
        if (file == null) return
        runCatching {
            if (file.exists()) {
                file.delete()
            }
        }
    }

    suspend fun downloadAndOpenFile(
        context: Context,
        documentRepository: DocumentRepository,
        doc: LabDocument,
        onDownloaded: (() -> Unit)? = null
    ) {
        try {
            val rawName = if (doc.fileName.isNotBlank()) doc.fileName else "${doc.title}.txt"
            val fileName = sanitizeFileName(rawName, "dokumen_lab.pdf")
            val docsDir = File(context.cacheDir, "documents").apply { mkdirs() }
            val uniquePrefix = sanitizeFileName(doc.id.ifBlank { "doc" }, "doc")
            val targetFile = File(docsDir, "${uniquePrefix}_$fileName")
            if (targetFile.exists()) {
                targetFile.delete()
            }

            val result = documentRepository.downloadDocumentToFile(doc, targetFile)
            if (result.isFailure) {
                Toast.makeText(
                    context,
                    "Gagal mengunduh berkas: ${result.exceptionOrNull()?.message ?: "Terjadi kesalahan"}",
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            onDownloaded?.invoke()

            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, targetFile)
            val mime = if (doc.mimeType.isNotBlank()) doc.mimeType else "*/*"

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_SUBJECT, doc.title)
                putExtra(Intent.EXTRA_TEXT, "Dokumen SIMLAB: ${doc.title}")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Unduh / Bagikan ${doc.title}").apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(chooser)
        } catch (t: Throwable) {
            Toast.makeText(context, "Gagal membuka berkas: ${t.message}", Toast.LENGTH_LONG).show()
        }
    }
}
