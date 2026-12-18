package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.scopeSummaryFor
import com.example.util.ExcelExportFormatters.buildExcelFilename
import com.example.util.ExcelExportFormatters.buildHeaderRows
import com.example.util.ExcelExportFormatters.shareFile
import com.example.util.ExcelExportFormatters.shortDateFormat
import com.example.util.ExcelExportFormatters.textCells
import com.example.util.ExcelExportFormatters.writeXlsxFile
import java.io.File
import java.util.Date

internal object ExcelOperationalSheetBuilders {

    fun exportConsumables(
        context: Context,
        items: List<ConsumableItem>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        language: AppLanguage? = null
    ): Result<File> {
        val lang = ExcelExportHelper.resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_BahanHabisPakai", "SIMLAB_Consumables"), null)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val sheet = buildConsumablesSheet(context, items, labFilter, actorName, lang)
            val file = writeXlsxFile(context, filename, sheet.name, sheet.columnWidths, sheet.rows)
            shareFile(context, file, SimlabStrings.consumables(lang), generalInfo.schoolName, generalInfo.appTitle, lang)
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed consumables export", e)
            Result.failure(e)
        }
    }

    fun buildConsumablesSheet(
        context: Context,
        items: List<ConsumableItem>,
        labFilter: String,
        actorName: String,
        lang: AppLanguage
    ): XlsxExportWriter.WorkbookSheet {
        val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
        val lowCount = items.count { it.isLowStock }
        val rows = mutableListOf<XlsxExportWriter.SheetRow>()
        rows.addAll(
            buildHeaderRows(
                reportTitle = SimlabStrings.pick(lang, "LAPORAN STOK BAHAN HABIS PAKAI", "CONSUMABLES STOCK REPORT"),
                labFilter = labFilter,
                actorName = actorName,
                totalRowsLabel = SimlabStrings.pick(
                    lang,
                    "Total Item: ${items.size} | Stok Menipis/Habis: $lowCount",
                    "Total Items: ${items.size} | Low/Out of Stock: $lowCount"
                ),
                schoolName = generalInfo.schoolName,
                appTitle = generalInfo.appTitle,
                timeZoneId = generalInfo.timeZoneId,
                language = lang
            )
        )
        rows.add(
            XlsxExportWriter.SheetRow(
                cells = textCells(
                    "No",
                    SimlabStrings.pick(lang, "Kode", "Code"),
                    SimlabStrings.pick(lang, "Nama Bahan", "Item Name"),
                    SimlabStrings.pick(lang, "Kategori", "Category"),
                    SimlabStrings.labRoom(lang),
                    SimlabStrings.pick(lang, "Stok Saat Ini", "Current Stock"),
                    SimlabStrings.pick(lang, "Batas Minimum", "Min Threshold"),
                    SimlabStrings.pick(lang, "Satuan", "Unit"),
                    SimlabStrings.pick(lang, "Status Stok", "Stock Status"),
                    SimlabStrings.pick(lang, "Catatan", "Notes")
                ),
                style = XlsxExportWriter.RowStyle.HEADER
            )
        )
        items.forEachIndexed { idx, item ->
            val statusStr = when {
                item.isOutOfStock -> SimlabStrings.pick(lang, "Habis", "Out of Stock")
                item.isLowStock -> SimlabStrings.pick(lang, "Stok Menipis", "Low Stock")
                else -> SimlabStrings.pick(lang, "Aman", "Sufficient")
            }
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Number(idx + 1),
                        XlsxExportWriter.CellValue.Text(item.code),
                        XlsxExportWriter.CellValue.Text(item.name),
                        XlsxExportWriter.CellValue.Text(item.category.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(item.labId),
                        XlsxExportWriter.CellValue.Number(item.currentStock),
                        XlsxExportWriter.CellValue.Number(item.minStock),
                        XlsxExportWriter.CellValue.Text(item.unit),
                        XlsxExportWriter.CellValue.Text(statusStr),
                        XlsxExportWriter.CellValue.Text(item.notes.ifBlank { "-" })
                    ),
                    style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                )
            )
        }
        return XlsxExportWriter.WorkbookSheet(
            name = SimlabStrings.consumables(lang),
            columnWidths = listOf(6.0, 14.0, 26.0, 16.0, 14.0, 13.0, 13.0, 10.0, 16.0, 28.0),
            rows = rows
        )
    }

    fun exportMaintenanceTasks(
        context: Context,
        tasks: List<MaintenanceTask>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        language: AppLanguage? = null
    ): Result<File> {
        val lang = ExcelExportHelper.resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_PerawatanLab", "SIMLAB_Maintenance"), categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val sheet = buildMaintenanceSheet(context, tasks, labFilter, actorName, categoryLabel, lang)
            val file = writeXlsxFile(context, filename, sheet.name, sheet.columnWidths, sheet.rows)
            shareFile(
                context,
                file,
                SimlabStrings.pick(lang, "Laporan Jadwal Perawatan Lab", "Lab Maintenance Report"),
                generalInfo.schoolName,
                generalInfo.appTitle,
                lang
            )
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed maintenance export", e)
            Result.failure(e)
        }
    }

    fun buildMaintenanceSheet(
        context: Context,
        maintenanceTasks: List<MaintenanceTask>,
        labFilter: String,
        actorName: String,
        categoryLabel: String?,
        lang: AppLanguage
    ): XlsxExportWriter.WorkbookSheet {
        val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
        val shortFmt = shortDateFormat(lang)
        val completedCount = maintenanceTasks.count { it.effectiveStatus() == MaintenanceStatus.COMPLETED }
        val overdueCount = maintenanceTasks.count { it.effectiveStatus() == MaintenanceStatus.OVERDUE }
        val maintRows = mutableListOf<XlsxExportWriter.SheetRow>()
        maintRows.addAll(
            buildHeaderRows(
                reportTitle = SimlabStrings.pick(lang, "LAPORAN JADWAL & REALISASI PERAWATAN LAB", "LAB MAINTENANCE SCHEDULE & COMPLETION REPORT"),
                labFilter = labFilter,
                actorName = actorName,
                totalRowsLabel = SimlabStrings.pick(
                    lang,
                    "Total Jadwal: ${maintenanceTasks.size} | Selesai: $completedCount | Terlambat: $overdueCount",
                    "Total Tasks: ${maintenanceTasks.size} | Completed: $completedCount | Overdue: $overdueCount"
                ),
                categoryLabel = categoryLabel,
                schoolName = generalInfo.schoolName,
                appTitle = generalInfo.appTitle,
                timeZoneId = generalInfo.timeZoneId,
                language = lang
            )
        )
        maintRows.add(
            XlsxExportWriter.SheetRow(
                cells = textCells(
                    "No",
                    SimlabStrings.labRoom(lang),
                    SimlabStrings.pick(lang, "Judul Tugas", "Task Title"),
                    SimlabStrings.pick(lang, "Target / Cakupan", "Target / Scope"),
                    SimlabStrings.pick(lang, "Jenis", "Type"),
                    SimlabStrings.pick(lang, "Tanggal Jadwal", "Scheduled Date"),
                    SimlabStrings.pick(lang, "Status", "Status"),
                    SimlabStrings.pick(lang, "Petugas Selesai", "Completed By"),
                    SimlabStrings.pick(lang, "Catatan Teknisi", "Technician Notes")
                ),
                style = XlsxExportWriter.RowStyle.HEADER
            )
        )
        maintenanceTasks.forEachIndexed { idx, task ->
            val schedStr = if (task.scheduledAtMs > 0L) shortFmt.format(Date(task.scheduledAtMs)) else "-"
            maintRows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Number(idx + 1),
                        XlsxExportWriter.CellValue.Text(task.labName.ifBlank { task.labId }),
                        XlsxExportWriter.CellValue.Text(task.title),
                        XlsxExportWriter.CellValue.Text(task.scopeSummaryFor(lang)),
                        XlsxExportWriter.CellValue.Text(task.typeEnum.labelFor(lang)),
                        XlsxExportWriter.CellValue.Text(schedStr),
                        XlsxExportWriter.CellValue.Text(task.effectiveStatus().labelFor(lang)),
                        XlsxExportWriter.CellValue.Text(task.completedByName.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(task.technicianNotes.ifBlank { "-" })
                    ),
                    style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                )
            )
        }
        return XlsxExportWriter.WorkbookSheet(
            name = SimlabStrings.maintenance(lang),
            columnWidths = listOf(6.0, 16.0, 26.0, 28.0, 18.0, 18.0, 16.0, 18.0, 32.0),
            rows = maintRows
        )
    }

    fun exportShiftLogs(
        context: Context,
        logs: List<LabShiftLog>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        language: AppLanguage? = null
    ): Result<File> {
        val lang = ExcelExportHelper.resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_LogbookShift", "SIMLAB_ShiftLogbook"), categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val sheet = buildShiftLogsSheet(context, logs, labFilter, actorName, categoryLabel, lang)
            val file = writeXlsxFile(context, filename, sheet.name, sheet.columnWidths, sheet.rows)
            shareFile(
                context,
                file,
                SimlabStrings.shiftLogbook(lang),
                generalInfo.schoolName,
                generalInfo.appTitle,
                lang
            )
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed shift logs export", e)
            Result.failure(e)
        }
    }

    fun buildShiftLogsSheet(
        context: Context,
        shiftLogs: List<LabShiftLog>,
        labFilter: String,
        actorName: String,
        categoryLabel: String?,
        lang: AppLanguage
    ): XlsxExportWriter.WorkbookSheet {
        val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
        val allClearCount = shiftLogs.count { it.passedChecklistCount == 5 }
        val shiftRows = mutableListOf<XlsxExportWriter.SheetRow>()
        shiftRows.addAll(
            buildHeaderRows(
                reportTitle = SimlabStrings.pick(lang, "BUKU LOG HARIAN & SERAH TERIMA SHIFT LAB", "LAB DAILY SHIFT LOGBOOK & HANDOVER"),
                labFilter = labFilter,
                actorName = actorName,
                totalRowsLabel = SimlabStrings.pick(
                    lang,
                    "Total Log Shift: ${shiftLogs.size} | Kondisi Prima (5/5): $allClearCount",
                    "Total Shift Logs: ${shiftLogs.size} | All Clear (5/5): $allClearCount"
                ),
                categoryLabel = categoryLabel,
                schoolName = generalInfo.schoolName,
                appTitle = generalInfo.appTitle,
                timeZoneId = generalInfo.timeZoneId,
                language = lang
            )
        )
        shiftRows.add(
            XlsxExportWriter.SheetRow(
                cells = textCells(
                    "No",
                    SimlabStrings.pick(lang, "Tanggal", "Date"),
                    SimlabStrings.pick(lang, "Shift", "Shift"),
                    SimlabStrings.labRoom(lang),
                    SimlabStrings.pick(lang, "Cek Kondisi", "Checklist"),
                    SimlabStrings.pick(lang, "Ringkasan", "Summary"),
                    SimlabStrings.pick(lang, "Serah Terima", "Handover Notes"),
                    SimlabStrings.pick(lang, "Petugas", "Staff")
                ),
                style = XlsxExportWriter.RowStyle.HEADER
            )
        )
        shiftLogs.forEachIndexed { idx, log ->
            shiftRows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Number(idx + 1),
                        XlsxExportWriter.CellValue.Text(log.dateString),
                        XlsxExportWriter.CellValue.Text(log.shiftEnum.labelFor(lang)),
                        XlsxExportWriter.CellValue.Text(log.labName.ifBlank { log.labId }),
                        XlsxExportWriter.CellValue.Text("${log.passedChecklistCount}/5 OK"),
                        XlsxExportWriter.CellValue.Text(log.summaryNotes.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(log.handoverNotes.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(log.createdByName.ifBlank { "-" })
                    ),
                    style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                )
            )
        }
        return XlsxExportWriter.WorkbookSheet(
            name = SimlabStrings.pick(lang, "Log Shift Lab", "Shift Logbook"),
            columnWidths = listOf(6.0, 14.0, 14.0, 16.0, 12.0, 30.0, 30.0, 18.0),
            rows = shiftRows
        )
    }
}
