package com.example.ui.components.documents.viewer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.documents.LabDocument
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.shared.AppLanguage
import com.example.report.shared.InstalledDocumentViewer
import com.example.report.shared.ReportDocument
import com.example.report.shared.ReportFormat
import com.example.ui.components.documents.ChosenComponentTracker
import com.example.ui.components.documents.DeliveryActionKind
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

enum class DocumentSourceType {
    CLOUD_LAB_DOC,
    LOCAL_FILE,
    EXTERNAL_URI
}

enum class DocumentFormatKind {
    SPREADSHEET_XLSX,
    SPREADSHEET_CSV,
    DOCX,
    PDF,
    TEXT,
    IMAGE,
    LEGACY_OFFICE,
    UNSUPPORTED
}

enum class DocumentLayoutMode {
    CONTINUOUS_VERTICAL,
    HORIZONTAL_PAGER
}

enum class DocumentReadingMode {
    NORMAL,
    SEPIA,
    DARK
}

data class DocumentLaunchRequest(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val fileName: String,
    val mimeType: String,
    val fileExtension: String = DocumentUploadPolicy.extractExtension(fileName),
    val fileSizeLabel: String = "",
    val sourceType: DocumentSourceType,
    val allowExport: Boolean = true,
    val allowOverwrite: Boolean = false,
    val allowUpload: Boolean = true,
    val localFile: File? = null,
    val externalUri: Uri? = null,
    val cloudDoc: LabDocument? = null,
    val documentRepository: DocumentRepository? = null,
    val reportDocument: ReportDocument? = null,
    val externalViewers: List<InstalledDocumentViewer> = emptyList(),
    val isFromExport: Boolean = false,
    val verificationCode: String = "",
    val isVerificationPending: Boolean = false,
    val needsDeviceSave: Boolean = false,
    val onDeviceSaveConfirmed: (() -> Unit)? = null,
    val onDeliveryConfirmed: ((DeliveryActionKind, String) -> Unit)? = null,
    val onDiscardPendingVerification: (suspend () -> Unit)? = null
)

/**
 * Central bus connecting SIMLAB exports (`ExcelExportFormatters`), external OS `ACTION_VIEW` intents,
 * and device file picks to the unified [UniversalDocumentViewerDialog] hosted in `SimlabAppShell`.
 */
object DocumentViewerBus {
    private val _activeRequest = MutableStateFlow<DocumentLaunchRequest?>(null)
    val activeRequest: StateFlow<DocumentLaunchRequest?> = _activeRequest.asStateFlow()

    private val _pendingExternalIntentUri = MutableStateFlow<Uri?>(null)
    val pendingExternalIntentUri: StateFlow<Uri?> = _pendingExternalIntentUri.asStateFlow()

    @Volatile
    var isHostMounted: Boolean = false

    fun openRequest(request: DocumentLaunchRequest) {
        _activeRequest.value = request
    }

    fun openLocalFile(
        file: File,
        title: String = file.nameWithoutExtension.ifBlank { file.name },
        mimeType: String = DocumentViewerFileHelper.guessMimeType(file.name),
        allowOverwrite: Boolean = true,
        allowUpload: Boolean = true,
        isFromExport: Boolean = false,
        reportDocument: ReportDocument? = null
    ): Boolean {
        if (!isHostMounted || !file.exists()) return false
        val sizeLabel = DocumentViewerFileHelper.formatSize(file.length())
        _activeRequest.value = DocumentLaunchRequest(
            id = "local_${file.absolutePath}_${file.lastModified()}",
            title = title,
            fileName = file.name,
            mimeType = mimeType,
            fileExtension = DocumentUploadPolicy.extractExtension(file.name),
            fileSizeLabel = sizeLabel,
            sourceType = DocumentSourceType.LOCAL_FILE,
            allowExport = true,
            allowOverwrite = allowOverwrite,
            allowUpload = allowUpload,
            localFile = file,
            isFromExport = isFromExport,
            reportDocument = reportDocument
        )
        return true
    }

    fun enqueueExternalUri(uri: Uri) {
        _pendingExternalIntentUri.value = uri
    }

    fun consumePendingExternalUri(): Uri? {
        val current = _pendingExternalIntentUri.value
        _pendingExternalIntentUri.value = null
        return current
    }

    fun openExternalUri(
        context: Context,
        uri: Uri,
        allowWriteBack: Boolean = false
    ) {
        val meta = DocumentViewerFileHelper.inspectUriMeta(context, uri)
        _activeRequest.value = DocumentLaunchRequest(
            id = "ext_${uri.hashCode()}_${System.currentTimeMillis()}",
            title = meta.fileName.substringBeforeLast('.').ifBlank { meta.fileName },
            fileName = meta.fileName,
            mimeType = meta.mimeType,
            fileExtension = DocumentUploadPolicy.extractExtension(meta.fileName),
            fileSizeLabel = if (meta.sizeBytes > 0L) DocumentViewerFileHelper.formatSize(meta.sizeBytes) else "",
            sourceType = DocumentSourceType.EXTERNAL_URI,
            allowExport = true,
            allowOverwrite = allowWriteBack,
            allowUpload = true,
            externalUri = uri
        )
    }

    fun dismiss() {
        _activeRequest.value = null
    }
}

data class UriMetaInfo(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long
)

object DocumentViewerFileHelper {
    const val MAX_VIEWER_FILE_BYTES = 25L * 1024L * 1024L
    const val MAX_EDITABLE_TEXT_BYTES = 2L * 1024L * 1024L

    const val MIME_XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    const val MIME_CSV = "text/csv"
    const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    const val MIME_PDF = "application/pdf"
    const val MIME_TXT = "text/plain"

    fun detectFormat(fileName: String, mimeType: String): DocumentFormatKind {
        val ext = DocumentUploadPolicy.extractExtension(fileName).lowercase()
        val mime = mimeType.lowercase()
        return when {
            ext == "xlsx" || ext == "xlsm" ||
                mime == MIME_XLSX ||
                mime == "application/vnd.ms-excel.sheet.macroenabled.12" -> DocumentFormatKind.SPREADSHEET_XLSX
            ext == "csv" || ext == "tsv" ||
                mime == "text/csv" || mime == "text/tab-separated-values" || mime == "application/csv" -> DocumentFormatKind.SPREADSHEET_CSV
            ext == "docx" || mime == MIME_DOCX -> DocumentFormatKind.DOCX
            ext == "pdf" || mime == MIME_PDF -> DocumentFormatKind.PDF
            ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif") || mime.startsWith("image/") -> DocumentFormatKind.IMAGE
            ext in setOf("txt", "md", "json", "xml", "log", "ini", "yaml", "yml", "properties", "sql", "html", "htm") ||
                mime.startsWith("text/") || mime == "application/json" || mime == "application/xml" -> DocumentFormatKind.TEXT
            ext in setOf("doc", "xls", "ppt", "pptx", "odt", "ods", "odp", "rtf") -> DocumentFormatKind.LEGACY_OFFICE
            else -> DocumentFormatKind.UNSUPPORTED
        }
    }

    fun formatBadgeLabel(format: DocumentFormatKind, ext: String): String = when (format) {
        DocumentFormatKind.SPREADSHEET_XLSX -> "XLSX"
        DocumentFormatKind.SPREADSHEET_CSV -> if (ext.equals("tsv", true)) "TSV" else "CSV"
        DocumentFormatKind.DOCX -> "DOCX"
        DocumentFormatKind.PDF -> "PDF"
        DocumentFormatKind.IMAGE -> ext.uppercase().ifBlank { "IMG" }
        DocumentFormatKind.TEXT -> ext.uppercase().ifBlank { "TXT" }
        DocumentFormatKind.LEGACY_OFFICE -> ext.uppercase().ifBlank { "OFFICE" }
        DocumentFormatKind.UNSUPPORTED -> ext.uppercase().ifBlank { "FILE" }
    }

    fun isEditableFormat(format: DocumentFormatKind): Boolean = when (format) {
        DocumentFormatKind.SPREADSHEET_XLSX,
        DocumentFormatKind.SPREADSHEET_CSV,
        DocumentFormatKind.DOCX,
        DocumentFormatKind.TEXT,
        DocumentFormatKind.PDF -> true
        else -> false
    }

    fun guessMimeType(fileName: String): String {
        val ext = DocumentUploadPolicy.extractExtension(fileName).lowercase()
        return when (ext) {
            "xlsx" -> MIME_XLSX
            "xlsm" -> "application/vnd.ms-excel.sheet.macroenabled.12"
            "xls" -> "application/vnd.ms-excel"
            "csv" -> MIME_CSV
            "tsv" -> "text/tab-separated-values"
            "docx" -> MIME_DOCX
            "doc" -> "application/msword"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pdf" -> MIME_PDF
            "txt", "log", "md" -> MIME_TXT
            "json" -> "application/json"
            "xml" -> "application/xml"
            else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
    }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes.toDouble() / (1024.0 * 1024.0))
        bytes >= 1024L -> "${bytes / 1024L} KB"
        bytes > 0L -> "$bytes B"
        else -> ""
    }

    fun sanitizeName(raw: String, fallback: String): String =
        raw.trim().replace(Regex("[\\\\/:*?\"<>|\\r\\n]+"), "_").ifBlank { fallback }

    fun inspectUriMeta(context: Context, uri: Uri): UriMetaInfo {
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
        val mime = context.contentResolver.getType(uri).orEmpty()
            .ifBlank { guessMimeType(displayName) }
        var safeName = displayName.ifBlank {
            uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { null }
                ?: "dokumen_${System.currentTimeMillis()}"
        }
        if (DocumentUploadPolicy.extractExtension(safeName).isBlank()) {
            val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            if (!ext.isNullOrBlank()) safeName = "$safeName.$ext"
        }
        return UriMetaInfo(
            fileName = sanitizeName(safeName, "dokumen_simlab"),
            mimeType = mime,
            sizeBytes = reportedSize
        )
    }

    suspend fun copyUriToTempFile(
        context: Context,
        uri: Uri,
        suggestedName: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "documents").apply { if (!exists()) mkdirs() }
            val safeName = sanitizeName(suggestedName, "dokumen_${System.currentTimeMillis()}")
            val outFile = File(dir, "viewer_${UUID.randomUUID()}_$safeName")
            val input = context.contentResolver.openInputStream(uri)
                ?: error("Berkas tidak dapat dibuka dari penyedia sistem.")
            var total = 0L
            val buf = ByteArray(8192)
            input.use { src ->
                FileOutputStream(outFile).use { dst ->
                    while (true) {
                        val read = src.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_VIEWER_FILE_BYTES) {
                            outFile.delete()
                            error("Ukuran berkas melebihi batas aman pratinjau (25 MB).")
                        }
                        dst.write(buf, 0, read)
                    }
                    dst.flush()
                }
            }
            if (total <= 0L) {
                outFile.delete()
                error("Berkas kosong (0 byte).")
            }
            outFile
        }
    }

    suspend fun writeFileToUri(context: Context, sourceFile: File, targetUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val out = context.contentResolver.openOutputStream(targetUri, "wt")
                    ?: context.contentResolver.openOutputStream(targetUri)
                    ?: error("Tidak dapat menulis ke lokasi berkas yang dipilih.")
                out.use { dst ->
                    sourceFile.inputStream().use { src -> src.copyTo(dst) }
                    dst.flush()
                }
            }
        }

    suspend fun replaceLocalFileAtomically(targetFile: File, editedTempFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val parent = targetFile.parentFile ?: error("Direktori berkas tidak valid.")
                if (!parent.exists()) parent.mkdirs()
                val staging = File(parent, ".tmp_${UUID.randomUUID()}_${targetFile.name}")
                editedTempFile.inputStream().use { src ->
                    FileOutputStream(staging).use { dst ->
                        src.copyTo(dst)
                        dst.flush()
                    }
                }
                if (targetFile.exists() && !targetFile.delete()) {
                    // Fallback overwrite directly if delete fails
                    staging.inputStream().use { src ->
                        FileOutputStream(targetFile).use { dst ->
                            src.copyTo(dst)
                            dst.flush()
                        }
                    }
                    staging.delete()
                } else if (!staging.renameTo(targetFile)) {
                    staging.copyTo(targetFile, overwrite = true)
                    staging.delete()
                }
                targetFile
            }
        }

    fun shareFile(
        context: Context,
        file: File,
        title: String,
        mimeType: String,
        lang: AppLanguage,
        verificationCode: String = "",
        requestTag: String = ""
    ): Result<Unit> =
        runCatching {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType.ifBlank { guessMimeType(file.name) }
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, title)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooserTitle = SimlabStrings.pick(lang, "Bagikan $title", "Share $title")
            val chooser = if (verificationCode.isNotBlank() || requestTag.isNotBlank()) {
                val sender = ChosenComponentTracker.createIntentSender(
                    context = context,
                    kind = DeliveryActionKind.SHARE,
                    verificationCode = verificationCode,
                    requestTag = requestTag
                )
                Intent.createChooser(intent, chooserTitle, sender)
            } else {
                Intent.createChooser(intent, chooserTitle)
            }.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }

    fun openExternal(
        context: Context,
        file: File,
        mimeType: String,
        targetPackageName: String? = null,
        lang: AppLanguage = AppLanguage.INDONESIAN,
        verificationCode: String = "",
        requestTag: String = ""
    ): Result<Unit> = runCatching {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType.ifBlank { guessMimeType(file.name) })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (!targetPackageName.isNullOrBlank()) {
            viewIntent.setPackage(targetPackageName)
            context.startActivity(viewIntent)
            if (verificationCode.isNotBlank() || requestTag.isNotBlank()) {
                ChosenComponentTracker.recordDirectLaunch(
                    context = context,
                    kind = DeliveryActionKind.EXTERNAL_OPEN,
                    targetPackage = targetPackageName,
                    verificationCode = verificationCode,
                    requestTag = requestTag
                )
            }
            return@runCatching
        }
        val chooserTitle = SimlabStrings.pick(lang, "Buka dengan Aplikasi Lain...", "Open with Another App...")
        val chooser = if (verificationCode.isNotBlank() || requestTag.isNotBlank()) {
            val sender = ChosenComponentTracker.createIntentSender(
                context = context,
                kind = DeliveryActionKind.EXTERNAL_OPEN,
                verificationCode = verificationCode,
                requestTag = requestTag
            )
            Intent.createChooser(viewIntent, chooserTitle, sender)
        } else {
            Intent.createChooser(viewIntent, chooserTitle)
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(chooser)
    }

    fun saveExtensionFor(format: DocumentFormatKind, originalFileName: String): String = when (format) {
        DocumentFormatKind.SPREADSHEET_XLSX -> "xlsx"
        DocumentFormatKind.SPREADSHEET_CSV -> if (originalFileName.endsWith(".tsv", true)) "tsv" else "csv"
        DocumentFormatKind.DOCX -> "docx"
        DocumentFormatKind.PDF -> "pdf"
        else -> DocumentUploadPolicy.extractExtension(originalFileName).ifBlank { "txt" }
    }

    fun suggestEditedFileName(originalFileName: String, format: DocumentFormatKind): String {
        val ext = saveExtensionFor(format, originalFileName)
        val base = originalFileName.substringBeforeLast('.').ifBlank { "dokumen" }
        return if (base.endsWith("_edit", true)) "$base.$ext" else "${base}_edit.$ext"
    }

    fun reportFormatOrNull(format: DocumentFormatKind): ReportFormat? = when (format) {
        DocumentFormatKind.PDF -> ReportFormat.PDF
        DocumentFormatKind.DOCX -> ReportFormat.DOCX
        else -> null
    }
}
