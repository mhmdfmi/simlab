package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.LabBooking
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.ui.components.documents.viewer.DocumentViewerBus
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object ExcelExportFormatters {

    val fileDateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
    val isoOnlyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private const val XLSX_MIME_TYPE =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun localeFor(lang: AppLanguage): Locale =
        if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")

    fun shortDateFormat(lang: AppLanguage): SimpleDateFormat =
        SimpleDateFormat("dd/MM/yyyy HH:mm", localeFor(lang))

    fun dateOnlyFormat(lang: AppLanguage): SimpleDateFormat =
        SimpleDateFormat("dd/MM/yyyy", localeFor(lang))

    fun humanDateFormat(lang: AppLanguage, timeZoneId: String = "Asia/Jakarta"): SimpleDateFormat {
        val zoneTag = when (timeZoneId) {
            "Asia/Makassar" -> "WITA"
            "Asia/Jayapura" -> "WIT"
            else -> "WIB"
        }
        val tz = runCatching { TimeZone.getTimeZone(timeZoneId) }.getOrElse { TimeZone.getTimeZone("Asia/Jakarta") }
        return SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm '$zoneTag'", localeFor(lang)).apply {
            timeZone = tz
        }
    }

    fun sanitizeFilenamePart(raw: String): String {
        return raw.trim()
            .replace(Regex("[^A-Za-z0-9]+"), "_")
            .trim('_')
            .take(28)
    }

    fun buildExcelFilename(prefix: String, categoryLabel: String?): String {
        val slug = categoryLabel?.takeIf { it.isNotBlank() }?.let(::sanitizeFilenamePart).orEmpty()
        val catPart = if (slug.isNotBlank()) "${slug}_" else ""
        return "${prefix}_${catPart}${fileDateFormat.format(Date())}.xlsx"
    }

    fun buildHeaderRows(
        reportTitle: String,
        labFilter: String,
        actorName: String,
        totalRowsLabel: String? = null,
        categoryLabel: String? = null,
        schoolName: String = SystemGeneralInfo.DEFAULT_SCHOOL_NAME,
        appTitle: String = SystemGeneralInfo.DEFAULT_APP_TITLE,
        timeZoneId: String = "Asia/Jakarta",
        language: AppLanguage = AppLanguage.INDONESIAN
    ): List<XlsxExportWriter.SheetRow> {
        val locale = localeFor(language)
        val now = humanDateFormat(language, timeZoneId).format(Date())
        val labStr = if (labFilter.isBlank() || labFilter.equals("ALL", ignoreCase = true)) {
            SimlabStrings.pick(language, "Seluruh Ruang Lab Terdaftar", "All Registered Lab Rooms")
        } else {
            SimlabStrings.pick(language, "Ruang Lab $labFilter", "Lab Room $labFilter")
        }
        val cleanTitle = appTitle.ifBlank { SystemGeneralInfo.DEFAULT_APP_TITLE }
        val cleanSchool = schoolName.ifBlank { SystemGeneralInfo.DEFAULT_SCHOOL_NAME }
        val systemBanner = SimlabStrings.pick(
            language,
            "SISTEM INFORMASI MANAJEMEN LABORATORIUM TERPADU ($cleanTitle)",
            "INTEGRATED LABORATORY MANAGEMENT SYSTEM ($cleanTitle)"
        )
        val rows = mutableListOf(
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text(systemBanner)),
                style = XlsxExportWriter.RowStyle.TITLE
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text(cleanSchool.uppercase(locale))),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text(
                        SimlabStrings.pick(language, "DOKUMEN RESMI LAPORAN: $reportTitle", "OFFICIAL REPORT: $reportTitle")
                    )
                ),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text(
                        SimlabStrings.pick(language, "Cakupan Ruang Lab: $labStr", "Lab Room Scope: $labStr")
                    )
                ),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text(
                        SimlabStrings.pick(language, "Waktu Ekspor: $now", "Exported At: $now")
                    )
                ),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text(
                        SimlabStrings.pick(language, "Dicetak Oleh: $actorName", "Exported By: $actorName")
                    )
                ),
                style = XlsxExportWriter.RowStyle.META
            )
        )
        if (!categoryLabel.isNullOrBlank()) {
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(
                            SimlabStrings.pick(language, "Kategori Ekspor: $categoryLabel", "Export Filter: $categoryLabel")
                        )
                    ),
                    style = XlsxExportWriter.RowStyle.META
                )
            )
        }
        if (!totalRowsLabel.isNullOrBlank()) {
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(XlsxExportWriter.CellValue.Text(totalRowsLabel)),
                    style = XlsxExportWriter.RowStyle.META
                )
            )
        }
        rows.add(XlsxExportWriter.SheetRow(cells = emptyList(), style = XlsxExportWriter.RowStyle.BLANK))
        return rows
    }

    fun writeXlsxFile(
        context: Context,
        filename: String,
        sheetName: String,
        columnWidths: List<Double>,
        rows: List<XlsxExportWriter.SheetRow>,
        images: List<XlsxExportWriter.EmbeddedImage> = emptyList()
    ): File {
        val dir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(dir, filename)
        FileOutputStream(file).use { fos ->
            XlsxExportWriter.writeXlsx(
                outputStream = fos,
                sheetName = sheetName,
                columnWidths = columnWidths,
                rows = rows,
                images = images
            )
            fos.flush()
        }
        return file
    }

    fun writeMultiSheetXlsxFile(
        context: Context,
        filename: String,
        sheets: List<XlsxExportWriter.WorkbookSheet>
    ): File {
        val dir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(dir, filename)
        FileOutputStream(file).use { fos ->
            XlsxExportWriter.writeMultiSheetXlsx(
                outputStream = fos,
                sheets = sheets
            )
            fos.flush()
        }
        return file
    }

    fun shareFile(
        context: Context,
        file: File,
        subject: String,
        schoolName: String = SystemGeneralInfo.DEFAULT_SCHOOL_NAME,
        appTitle: String = SystemGeneralInfo.DEFAULT_APP_TITLE,
        language: AppLanguage = AppLanguage.INDONESIAN
    ) {
        try {
            val openedInApp = DocumentViewerBus.openLocalFile(
                file = file,
                title = subject.ifBlank { file.nameWithoutExtension },
                mimeType = XLSX_MIME_TYPE,
                allowOverwrite = true,
                allowUpload = true,
                isFromExport = true
            )
            if (openedInApp) return

            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = XLSX_MIME_TYPE
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, "$subject - ${appTitle.ifBlank { "SIMLAB" }} ${schoolName.ifBlank { SystemGeneralInfo.DEFAULT_SCHOOL_NAME }}")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooserTitle = SimlabStrings.pick(
                language,
                "Buka / Ekspor Laporan Excel ($subject)",
                "Open / Export Excel Report ($subject)"
            )
            val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed to share exported workbook", e)
        }
    }

    fun textCells(vararg values: String): List<XlsxExportWriter.CellValue> =
        values.map { XlsxExportWriter.CellValue.Text(it) }

    fun buildScheduleRow(
        index: Int,
        b: LabBooking,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): XlsxExportWriter.SheetRow {
        val shortFmt = shortDateFormat(language)
        val dateStr = b.dateString.ifBlank {
            b.startTime?.toDate()?.let { isoOnlyFormat.format(it) } ?: "-"
        }
        val dayStr = b.dayOfWeek.ifBlank { "-" }
        val hourStr = b.lessonHour.ifBlank { "-" }
        val timeStr = if (b.startTime != null && b.endTime != null) {
            "${shortFmt.format(b.startTime.toDate())} - ${shortFmt.format(b.endTime.toDate())}"
        } else {
            b.lessonHour.ifBlank { "-" }
        }
        val title = b.subjectName.ifBlank { b.purpose }
        val teacher = b.teacherName.ifBlank { b.borrowerName }
        val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
        val statusText = runCatching { b.bookingStatus.labelFor(language) }
            .getOrDefault(BookingStatus.PENDING.labelFor(language))

        return XlsxExportWriter.SheetRow(
            cells = listOf(
                XlsxExportWriter.CellValue.Number(index + 1),
                XlsxExportWriter.CellValue.Text(dateStr),
                XlsxExportWriter.CellValue.Text(dayStr),
                XlsxExportWriter.CellValue.Text(hourStr),
                XlsxExportWriter.CellValue.Text(timeStr),
                XlsxExportWriter.CellValue.Text(b.labName.ifBlank { b.labId }),
                XlsxExportWriter.CellValue.Text(title),
                XlsxExportWriter.CellValue.Text(teacher),
                XlsxExportWriter.CellValue.Text(b.borrowerClass.ifBlank { "-" }),
                XlsxExportWriter.CellValue.Text(
                    if (b.isKbmSchedule()) {
                        SimlabStrings.pick(language, "KBM Rutin", "Regular Class (KBM)")
                    } else {
                        SimlabStrings.pick(language, "Praktikum / Kegiatan", "Practicum / Activity")
                    }
                ),
                XlsxExportWriter.CellValue.Text(statusText)
            ),
            style = rowStyle
        )
    }
}
