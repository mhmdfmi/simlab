package com.example.report.shared

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.example.data.repository.shared.AppLanguage
import com.example.ui.components.documents.ChosenComponentTracker
import com.example.ui.components.documents.DeliveryActionKind
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import com.example.report.renderers.DocxReportWriter
import com.example.report.renderers.PdfReportRenderer

data class InstalledDocumentViewer(
    val packageName: String,
    val appLabel: String,
    val activityName: String
)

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

    fun detectInstalledViewers(
        context: Context,
        format: ReportFormat,
        file: File? = null
    ): List<InstalledDocumentViewer> {
        return runCatching {
            val mime = mimeFor(format)
            val probeUri = if (file != null && file.exists()) {
                val authority = "${context.packageName}.fileprovider"
                FileProvider.getUriForFile(context, authority, file)
            } else {
                val ext = if (format == ReportFormat.PDF) "pdf" else "docx"
                Uri.parse("content://${context.packageName}.fileprovider/reports/probe.$ext")
            }
            val queryIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(probeUri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val pm = context.packageManager
            val resolveList = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    queryIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(queryIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolveList
                .mapNotNull { info ->
                    val ai = info.activityInfo ?: return@mapNotNull null
                    val pkg = ai.packageName?.trim().orEmpty()
                    if (pkg.isBlank() || pkg == context.packageName) return@mapNotNull null
                    val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                    InstalledDocumentViewer(
                        packageName = pkg,
                        appLabel = label,
                        activityName = ai.name.orEmpty()
                    )
                }
                .distinctBy { it.packageName }
                .sortedBy { it.appLabel.lowercase() }
        }.getOrDefault(emptyList())
    }

    fun shareReport(
        context: Context,
        file: File,
        format: ReportFormat,
        subject: String,
        language: AppLanguage = AppLanguage.INDONESIAN,
        verificationCode: String = "",
        requestTag: String = ""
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

    fun openInExternalViewer(
        context: Context,
        file: File,
        format: ReportFormat,
        targetPackageName: String? = null,
        language: AppLanguage = AppLanguage.INDONESIAN,
        verificationCode: String = "",
        requestTag: String = ""
    ): Result<Unit> = runCatching {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeFor(format))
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

        val viewers = detectInstalledViewers(context, format, file)
        when {
            viewers.isEmpty() -> {
                error(
                    SimlabStrings.pick(
                        language,
                        "Tidak ditemukan aplikasi pembuka file ${if (format == ReportFormat.PDF) "PDF" else "Word (.docx)"} eksternal di perangkat ini.",
                        "No external ${if (format == ReportFormat.PDF) "PDF" else "Word (.docx)"} viewer app found on this device."
                    )
                )
            }
            viewers.size == 1 -> {
                val viewer = viewers.first()
                viewIntent.setPackage(viewer.packageName)
                context.startActivity(viewIntent)
                if (verificationCode.isNotBlank() || requestTag.isNotBlank()) {
                    ChosenComponentTracker.recordDirectLaunch(
                        context = context,
                        kind = DeliveryActionKind.EXTERNAL_OPEN,
                        targetPackage = viewer.packageName,
                        targetLabel = viewer.appLabel,
                        verificationCode = verificationCode,
                        requestTag = requestTag
                    )
                }
            }
            else -> {
                val chooserTitle = SimlabStrings.pick(
                    language,
                    "Buka Dokumen dengan...",
                    "Open Document with..."
                )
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
        }
    }

    fun openReport(
        context: Context,
        file: File,
        format: ReportFormat,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Result<Unit> = openInExternalViewer(context, file, format, null, language)
}
