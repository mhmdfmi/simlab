package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.BookingStatus
import com.example.data.model.LabBooking
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object ExcelExportFormatters {

    val fileDateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.forLanguageTag("id-ID"))
    val humanDateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))
    val shortDateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("id-ID"))
    val dateOnlyFormat = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("id-ID"))
    val isoOnlyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private const val XLSX_MIME_TYPE =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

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
        categoryLabel: String? = null
    ): List<XlsxExportWriter.SheetRow> {
        val now = humanDateFormat.format(Date())
        val labStr = if (labFilter.isBlank() || labFilter.equals("ALL", ignoreCase = true)) {
            "Seluruh Laboratorium Terdaftar"
        } else {
            "Laboratorium $labFilter"
        }
        val rows = mutableListOf(
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("SISTEM INFORMASI MANAJEMEN LABORATORIUM TERPADU (SIMLAB)")),
                style = XlsxExportWriter.RowStyle.TITLE
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("SMK MUHAMMADIYAH 2 CILEUNGSI")),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("DOKUMEN RESMI LAPORAN: $reportTitle")),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("Cakupan Lab: $labStr")),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("Waktu Ekspor: $now")),
                style = XlsxExportWriter.RowStyle.META
            ),
            XlsxExportWriter.SheetRow(
                cells = listOf(XlsxExportWriter.CellValue.Text("Dicetak Oleh: $actorName")),
                style = XlsxExportWriter.RowStyle.META
            )
        )
        if (!categoryLabel.isNullOrBlank()) {
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(XlsxExportWriter.CellValue.Text("Kategori Ekspor: $categoryLabel")),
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

    fun shareFile(context: Context, file: File, subject: String) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = XLSX_MIME_TYPE
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, "$subject - SIMLAB SMK Muhammadiyah 2 Cileungsi")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Buka / Ekspor Laporan Excel ($subject)").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal membagikan berkas laporan", e)
        }
    }

    fun textCells(vararg values: String): List<XlsxExportWriter.CellValue> =
        values.map { XlsxExportWriter.CellValue.Text(it) }

    fun buildScheduleRow(index: Int, b: LabBooking): XlsxExportWriter.SheetRow {
        val dateStr = b.dateString.ifBlank {
            b.startTime?.toDate()?.let { isoOnlyFormat.format(it) } ?: "-"
        }
        val dayStr = b.dayOfWeek.ifBlank { "-" }
        val hourStr = b.lessonHour.ifBlank { "-" }
        val timeStr = if (b.startTime != null && b.endTime != null) {
            "${shortDateFormat.format(b.startTime.toDate())} - ${shortDateFormat.format(b.endTime.toDate())}"
        } else {
            b.lessonHour.ifBlank { "-" }
        }
        val title = b.subjectName.ifBlank { b.purpose }
        val teacher = b.teacherName.ifBlank { b.borrowerName }
        val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
        val statusText = runCatching { b.bookingStatus.displayName }.getOrDefault(BookingStatus.PENDING.displayName)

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
                XlsxExportWriter.CellValue.Text(if (b.isKbmSchedule()) "KBM Rutin" else "Praktikum / Kegiatan"),
                XlsxExportWriter.CellValue.Text(statusText)
            ),
            style = rowStyle
        )
    }
}
