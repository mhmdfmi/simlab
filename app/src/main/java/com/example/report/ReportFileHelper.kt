package com.example.report

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.data.repository.AppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object ReportFileHelper {

    const val MIME_PDF = "application/pdf"
    const val MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    private const val TTL_24H_MS = 24L * 60L * 60L * 1000L

    fun mimeFor(format: ReportFormat): String = when (format) {
        ReportFormat.PDF -> MIME_PDF
        ReportFormat.DOCX -> MIME_DOCX
    }

    fun reportsCacheDir(context: Context): File =
        File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }

    fun cleanupOldReports(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val dir = reportsCacheDir(context)
        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.isFile && (nowMs - file.lastModified()) > TTL_24H_MS) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun generateReportFile(
        context: Context,
        document: ReportDocument,
        fileName: String,
        format: ReportFormat
    ): File = withContext(Dispatchers.IO) {
        cleanupOldReports(context)
        val outFile = File(reportsCacheDir(context), fileName)
        when (format) {
            ReportFormat.PDF -> {
                PdfReportRenderer.render(document, outFile)
            }
            ReportFormat.DOCX -> {
                FileOutputStream(outFile).use { fos ->
                    DocxReportWriter.write(document, fos)
                    fos.flush()
                }
            }
        }
        outFile
    }

    fun shareReport(
        context: Context,
        file: File,
        format: ReportFormat,
        subject: String,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Result<Unit> = runCatching {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeFor(format)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, subject)
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooserTitle = SimlabStrings.pick(
            language,
            "Bagikan Laporan ($subject)",
            "Share Report ($subject)"
        )
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun openReport(
        context: Context,
        file: File,
        format: ReportFormat,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Result<Unit> = runCatching {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeFor(format))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (viewIntent.resolveActivity(context.packageManager) == null) {
            error(
                SimlabStrings.pick(
                    language,
                    "Tidak ditemukan aplikasi pembuka file ${if (format == ReportFormat.PDF) "PDF" else "Word (.docx)"} di perangkat ini.",
                    "No viewer app found for ${if (format == ReportFormat.PDF) "PDF" else "Word (.docx)"} files on this device."
                )
            )
        }
        context.startActivity(viewIntent)
    }
}
