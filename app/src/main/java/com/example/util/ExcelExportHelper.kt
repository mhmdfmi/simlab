package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.model.Asset
import com.example.data.model.AuditLog
import com.example.data.model.ConsumableItem
import com.example.data.model.DamageReport
import com.example.data.model.EquipmentLoan
import com.example.data.model.LabBooking
import com.example.data.model.LabShiftLog
import com.example.data.model.MaintenanceTask
import com.example.data.model.ProcurementApprovalMode
import com.example.data.model.ProcurementDecision
import com.example.data.model.ProcurementItemType
import com.example.data.model.ProcurementRequest
import com.example.data.model.ProcurementStage
import com.example.data.model.ProcurementStageState
import com.example.data.model.ProcurementStatus
import com.example.data.model.StockOpnameItem
import com.example.data.model.StockOpnameSession
import com.example.data.model.UserRole
import com.example.data.repository.AppLanguage
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.SystemConfigRepository
import com.example.domain.AssetStockPolicy
import com.example.domain.ProcurementWorkflow
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizeConditionString
import com.example.ui.theme.scopeSummaryFor
import com.example.ui.theme.shortLabelFor
import com.example.util.ExcelExportFormatters.buildExcelFilename
import com.example.util.ExcelExportFormatters.buildHeaderRows
import com.example.util.ExcelExportFormatters.buildScheduleRow
import com.example.util.ExcelExportFormatters.dateOnlyFormat
import com.example.util.ExcelExportFormatters.humanDateFormat
import com.example.util.ExcelExportFormatters.shareFile
import com.example.util.ExcelExportFormatters.shortDateFormat
import com.example.util.ExcelExportFormatters.textCells
import com.example.util.ExcelExportFormatters.writeMultiSheetXlsxFile
import com.example.util.ExcelExportFormatters.writeXlsxFile
import java.io.File

object ExcelExportHelper {

    private fun resolveLanguage(context: Context, explicit: AppLanguage?): AppLanguage =
        explicit ?: AppPreferencesRepository.getCachedLanguageStatic(context)

    private fun buildInventorySheet(
        context: Context,
        assets: List<Asset>,
        labFilter: String,
        actorName: String,
        categoryLabel: String?,
        activeLoans: List<EquipmentLoan>,
        lang: AppLanguage
    ): XlsxExportWriter.WorkbookSheet {
        val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
        val totalGood = assets.sumOf { AssetStockPolicy.goodUnits(it) }
        val totalMinor = assets.sumOf { AssetStockPolicy.minorDamageUnits(it) }
        val totalHeavy = assets.sumOf { AssetStockPolicy.heavyDamageUnits(it) }
        val totalLost = assets.sumOf { AssetStockPolicy.lostUnits(it) }
        val totalUsable = assets.sumOf { AssetStockPolicy.usableUnits(it) }
        val totalNonActive = assets.sumOf { AssetStockPolicy.nonActiveOrLostUnits(it) }
        val totalBorrowed = assets.sumOf { it.borrowedCount(activeLoans) }
        val totalAvailable = assets.sumOf { AssetStockPolicy.effectiveAvailableStock(it, activeLoans) }
        val totalStock = assets.sumOf { it.totalStock }

        val rows = mutableListOf<XlsxExportWriter.SheetRow>()
        rows.addAll(
            buildHeaderRows(
                reportTitle = SimlabStrings.pick(
                    lang,
                    "LAPORAN INVENTARIS ASET & RINCIAN KONDISI LABORATORIUM",
                    "LABORATORY ASSET INVENTORY & CONDITION BREAKDOWN REPORT"
                ),
                labFilter = labFilter,
                actorName = actorName,
                totalRowsLabel = SimlabStrings.pick(
                    lang,
                    "Ringkasan Total: ${assets.size} Aset | Total Unit: $totalStock | Siap Pakai: $totalUsable (Baik: $totalGood, R.Ringan: $totalMinor) | Nonaktif/Hilang: $totalNonActive (R.Berat: $totalHeavy, Hilang: $totalLost)",
                    "Summary: ${assets.size} Assets | Total Units: $totalStock | Usable: $totalUsable (Good: $totalGood, Minor: $totalMinor) | Non-Active/Lost: $totalNonActive (Heavy: $totalHeavy, Lost: $totalLost)"
                ),
                categoryLabel = categoryLabel,
                schoolName = generalInfo.schoolName,
                appTitle = generalInfo.appTitle,
                timeZoneId = generalInfo.timeZoneId,
                language = lang
            )
        )
        rows.add(
            XlsxExportWriter.SheetRow(
                cells = textCells(
                    SimlabStrings.pick(lang, "No", "No"),
                    SimlabStrings.pick(lang, "Kode Aset", "Asset Code"),
                    SimlabStrings.pick(lang, "Nama Aset", "Asset Name"),
                    SimlabStrings.pick(lang, "Merek", "Brand"),
                    SimlabStrings.pick(lang, "Model / Tipe", "Model / Type"),
                    SimlabStrings.labRoom(lang),
                    SimlabStrings.pick(lang, "Kategori", "Category"),
                    SimlabStrings.pick(lang, "Kondisi Utama", "Primary Condition"),
                    SimlabStrings.pick(lang, "Status Operasional", "Operational Status"),
                    SimlabStrings.pick(lang, "Baik (Unit)", "Good (Units)"),
                    SimlabStrings.pick(lang, "Rusak Ringan (Unit)", "Minor Damage (Units)"),
                    SimlabStrings.pick(lang, "Rusak Berat (Unit)", "Heavy Damage (Units)"),
                    SimlabStrings.pick(lang, "Hilang (Unit)", "Lost (Units)"),
                    SimlabStrings.pick(lang, "Sedang Dipinjam", "Borrowed"),
                    SimlabStrings.pick(lang, "Stok Tersedia", "Available Stock"),
                    SimlabStrings.pick(lang, "Total Stok", "Total Stock"),
                    SimlabStrings.pick(lang, "Catatan Pemeliharaan", "Maintenance Notes")
                ),
                style = XlsxExportWriter.RowStyle.HEADER
            )
        )

        val firstDataRow = rows.size + 1
        assets.forEachIndexed { index, a ->
            val r = rows.size + 1
            val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
            val breakdownSum = a.effectiveGoodCount() +
                a.effectiveMinorDamageCount() +
                a.effectiveHeavyDamageCount() +
                a.effectiveLostCount()
            val totalStockCell: XlsxExportWriter.CellValue = if (breakdownSum == a.totalStock) {
                XlsxExportWriter.CellValue.Formula("SUM(J$r:M$r)", a.totalStock.toDouble())
            } else {
                XlsxExportWriter.CellValue.Number(a.totalStock)
            }
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Number(index + 1),
                        XlsxExportWriter.CellValue.Text(a.code),
                        XlsxExportWriter.CellValue.Text(a.name),
                        XlsxExportWriter.CellValue.Text(a.brand.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(a.model.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(a.labId),
                        XlsxExportWriter.CellValue.Text(a.categoryName.ifBlank { SimlabStrings.pick(lang, "Aset Lab", "Lab Asset") }),
                        XlsxExportWriter.CellValue.Text(a.assetCondition.labelFor(lang)),
                        XlsxExportWriter.CellValue.Text(a.assetStatus.labelFor(lang)),
                        XlsxExportWriter.CellValue.Number(a.effectiveGoodCount()),
                        XlsxExportWriter.CellValue.Number(a.effectiveMinorDamageCount()),
                        XlsxExportWriter.CellValue.Number(a.effectiveHeavyDamageCount()),
                        XlsxExportWriter.CellValue.Number(a.effectiveLostCount()),
                        XlsxExportWriter.CellValue.Number(a.borrowedCount(activeLoans)),
                        XlsxExportWriter.CellValue.Number(AssetStockPolicy.effectiveAvailableStock(a, activeLoans)),
                        totalStockCell,
                        XlsxExportWriter.CellValue.Text(a.notes.ifBlank { "-" })
                    ),
                    style = rowStyle
                )
            )
        }

        val lastDataRow = rows.size
        fun invSumCell(colLetter: String, fallback: Int): XlsxExportWriter.CellValue =
            if (assets.isNotEmpty()) {
                XlsxExportWriter.CellValue.Formula("SUM($colLetter$firstDataRow:$colLetter$lastDataRow)", fallback.toDouble())
            } else {
                XlsxExportWriter.CellValue.Number(0)
            }

        rows.add(
            XlsxExportWriter.SheetRow(
                cells = listOf(
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL KESELURUHAN", "GRAND TOTAL")),
                    if (assets.isNotEmpty()) {
                        XlsxExportWriter.CellValue.Formula("COUNTA(C$firstDataRow:C$lastDataRow)", assets.size.toDouble())
                    } else {
                        XlsxExportWriter.CellValue.Number(0)
                    },
                    XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                    invSumCell("J", totalGood),
                    invSumCell("K", totalMinor),
                    invSumCell("L", totalHeavy),
                    invSumCell("M", totalLost),
                    invSumCell("N", totalBorrowed),
                    invSumCell("O", totalAvailable),
                    invSumCell("P", totalStock),
                    XlsxExportWriter.CellValue.Text(
                        SimlabStrings.pick(
                            lang,
                            "Siap pakai: $totalUsable unit | Nonaktif/Hilang: $totalNonActive unit",
                            "Usable: $totalUsable units | Non-Active/Lost: $totalNonActive units"
                        )
                    )
                ),
                style = XlsxExportWriter.RowStyle.SUMMARY
            )
        )

        val widths = listOf(6.0, 16.0, 28.0, 14.0, 16.0, 12.0, 14.0, 15.0, 16.0, 14.0, 14.0, 14.0, 12.0, 14.0, 14.0, 12.0, 30.0)
        return XlsxExportWriter.WorkbookSheet(
            name = SimlabStrings.pick(lang, "Inventaris Aset", "Asset Inventory"),
            columnWidths = widths,
            rows = rows
        )
    }

    fun exportInventory(
        context: Context,
        assets: List<Asset>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        activeLoans: List<EquipmentLoan> = emptyList(),
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_InventarisAset", "SIMLAB_AssetInventory"), categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val sheet = buildInventorySheet(context, assets, labFilter, actorName, categoryLabel, activeLoans, lang)
            val file = writeXlsxFile(context, filename, sheet.name, sheet.columnWidths, sheet.rows)
            if (shareAfterExport) {
                shareFile(
                    context,
                    file,
                    SimlabStrings.pick(lang, "Laporan Inventaris Aset Lab", "Lab Asset Inventory Report"),
                    generalInfo.schoolName,
                    generalInfo.appTitle,
                    lang
                )
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed inventory export", e)
            Result.failure(e)
        }
    }

    fun exportLabBookings(
        context: Context,
        bookings: List<LabBooking>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        language: AppLanguage? = null
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_PeminjamanLab", "SIMLAB_LabBookings"), categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val shortFmt = shortDateFormat(lang)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            val images = mutableListOf<XlsxExportWriter.EmbeddedImage>()
            val withPhotoCount = bookings.count { it.proofPhotoBase64.isNotBlank() }

            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, "LAPORAN PEMINJAMAN & PEMAKAIAN RUANG LAB", "LAB ROOM BOOKINGS & USAGE REPORT"),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Total Peminjaman Lab: ${bookings.size} | Dilengkapi Foto Bukti: $withPhotoCount",
                        "Total Lab Bookings: ${bookings.size} | With Proof Photo: $withPhotoCount"
                    ),
                    categoryLabel = categoryLabel,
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
                        SimlabStrings.pick(lang, "Kode Booking", "Booking ID"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Tipe Jadwal", "Schedule Type"),
                        SimlabStrings.pick(lang, "Tanggal / Hari", "Date / Day"),
                        SimlabStrings.pick(lang, "Waktu Mulai / Jam", "Start Time / Period"),
                        SimlabStrings.pick(lang, "Jam Selesai", "End Time"),
                        SimlabStrings.pick(lang, "Status Pengajuan", "Status"),
                        SimlabStrings.pick(lang, "Tipe Peminjam", "Borrower Type"),
                        SimlabStrings.pick(lang, "Nama Peminjam", "Borrower Name"),
                        SimlabStrings.pick(lang, "Kelas / Jurusan", "Class / Major"),
                        SimlabStrings.pick(lang, "Tujuan / Keperluan", "Purpose / Subject"),
                        SimlabStrings.pick(lang, "Disetujui Oleh", "Approved By"),
                        SimlabStrings.pick(lang, "Dicatat Oleh", "Recorded By"),
                        SimlabStrings.pick(lang, "Catatan Penolakan", "Rejection Note"),
                        SimlabStrings.pick(lang, "Waktu Unggah Bukti", "Proof Uploaded At"),
                        SimlabStrings.pick(lang, "Foto Bukti", "Proof Photo")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            val photoColIndex = 16
            bookings.forEachIndexed { index, b ->
                val rowIdx = rows.size
                val startStr = b.startTime?.toDate()?.let { shortFmt.format(it) } ?: b.lessonHour.ifBlank { "-" }
                val endStr = b.endTime?.toDate()?.let { shortFmt.format(it) } ?: "-"
                val dateOrDay = listOf(b.dayOfWeek, b.dateString).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "-" }
                val photoBytes = ProofPhotoUtils.decodeBase64ToBytes(b.proofPhotoBase64)
                if (photoBytes != null && photoBytes.isNotEmpty()) {
                    images.add(XlsxExportWriter.EmbeddedImage(colIndex = photoColIndex, rowIndex = rowIdx, jpegBytes = photoBytes))
                }
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(b.id),
                            XlsxExportWriter.CellValue.Text(b.labName.ifBlank { b.labId }),
                            XlsxExportWriter.CellValue.Text(
                                if (b.isKbmSchedule()) {
                                    SimlabStrings.pick(lang, "KBM Tetap", "Regular Class")
                                } else {
                                    SimlabStrings.pick(lang, "Peminjaman / Kegiatan", "Booking / Activity")
                                }
                            ),
                            XlsxExportWriter.CellValue.Text(dateOrDay),
                            XlsxExportWriter.CellValue.Text(startStr),
                            XlsxExportWriter.CellValue.Text(endStr),
                            XlsxExportWriter.CellValue.Text(b.bookingStatus.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(b.borrowerTypeEnum.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(b.borrowerName),
                            XlsxExportWriter.CellValue.Text(b.borrowerClass.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.purpose.ifBlank { b.subjectName }),
                            XlsxExportWriter.CellValue.Text(b.decidedByName.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.createdByName.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.rejectionReason.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.proofPhotoCapturedAt.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(
                                if (photoBytes != null) "" else SimlabStrings.pick(lang, "Tidak ada foto bukti", "No proof photo")
                            )
                        ),
                        style = rowStyle
                    )
                )
            }

            val widths = listOf(6.0, 20.0, 16.0, 16.0, 18.0, 18.0, 18.0, 16.0, 12.0, 22.0, 16.0, 28.0, 18.0, 18.0, 24.0, 20.0, 24.0)
            val file = writeXlsxFile(
                context,
                filename,
                SimlabStrings.labBookings(lang),
                widths,
                rows,
                images
            )
            shareFile(
                context,
                file,
                SimlabStrings.pick(lang, "Laporan Peminjaman Ruang Lab", "Lab Bookings Report"),
                generalInfo.schoolName,
                generalInfo.appTitle,
                lang
            )
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed lab bookings export", e)
            Result.failure(e)
        }
    }

    fun exportEquipmentLoans(
        context: Context,
        loans: List<EquipmentLoan>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_PeminjamanAlat", "SIMLAB_EquipmentLoans"), categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val dateFmt = dateOnlyFormat(lang)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            val images = mutableListOf<XlsxExportWriter.EmbeddedImage>()
            val withPhotoCount = loans.count { it.proofPhotoBase64.isNotBlank() }
            val totalUnitsLoaned = loans.sumOf { loan -> loan.items.sumOf { it.quantity } }

            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, "LAPORAN PEMINJAMAN ALAT & SIRKULASI ASET", "EQUIPMENT LOANS & ASSET CIRCULATION REPORT"),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Total Sesi Peminjaman: ${loans.size} | Total Unit Dipinjam: $totalUnitsLoaned | Foto Bukti: $withPhotoCount",
                        "Total Loan Sessions: ${loans.size} | Total Units Borrowed: $totalUnitsLoaned | Proof Photos: $withPhotoCount"
                    ),
                    categoryLabel = categoryLabel,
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
                        SimlabStrings.pick(lang, "ID Peminjaman", "Loan ID"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Tanggal Pinjam", "Loan Date"),
                        SimlabStrings.pick(lang, "Tenggat Kembali", "Due Date"),
                        SimlabStrings.pick(lang, "Tanggal Dikembalikan", "Returned Date"),
                        SimlabStrings.pick(lang, "Status Peminjaman", "Loan Status"),
                        SimlabStrings.pick(lang, "Nama Peminjam", "Borrower Name"),
                        SimlabStrings.pick(lang, "Tipe Peminjam", "Borrower Type"),
                        SimlabStrings.pick(lang, "Kelas", "Class"),
                        SimlabStrings.pick(lang, "Rincian Aset & Unit", "Asset & Unit Details"),
                        SimlabStrings.pick(lang, "Total Unit", "Total Units"),
                        SimlabStrings.pick(lang, "Kondisi Keluar", "Condition Out"),
                        SimlabStrings.pick(lang, "Kondisi Kembali", "Condition In"),
                        SimlabStrings.pick(lang, "Petugas Pengesah", "Approved By"),
                        SimlabStrings.pick(lang, "Catatan", "Notes"),
                        SimlabStrings.pick(lang, "Waktu Unggah Bukti", "Proof Uploaded At"),
                        SimlabStrings.pick(lang, "Foto Bukti", "Proof Photo")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            val firstDataRow = rows.size + 1
            val photoColIndex = 17
            loans.forEachIndexed { index, l ->
                val rowIdx = rows.size
                val photoBytes = ProofPhotoUtils.decodeBase64ToBytes(l.proofPhotoBase64)
                if (photoBytes != null && photoBytes.isNotEmpty()) {
                    images.add(XlsxExportWriter.EmbeddedImage(colIndex = photoColIndex, rowIndex = rowIdx, jpegBytes = photoBytes))
                }
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(l.id),
                            XlsxExportWriter.CellValue.Text(l.labName.ifBlank { l.labId }),
                            XlsxExportWriter.CellValue.Text(l.loanDate?.toDate()?.let { dateFmt.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.dueDate?.toDate()?.let { dateFmt.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.returnedAt?.toDate()?.let { dateFmt.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.loanStatus.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(l.borrowerName),
                            XlsxExportWriter.CellValue.Text(l.borrowerTypeEnum.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(l.borrowerClass.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(
                                l.items.joinToString("\n") {
                                    "• ${it.assetName} (${SimlabStrings.unitCount(it.quantity, lang)})"
                                }.ifBlank { "-" }
                            ),
                            XlsxExportWriter.CellValue.Number(l.items.sumOf { it.quantity }),
                            XlsxExportWriter.CellValue.Text(l.items.joinToString("\n") { "${it.assetName}: ${localizeConditionString(it.conditionOut, lang)}" }.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.items.joinToString("\n") { "${it.assetName}: ${localizeConditionString(it.conditionIn, lang)}" }.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.approvedByName.ifBlank { l.createdByName.ifBlank { "-" } }),
                            XlsxExportWriter.CellValue.Text(l.notes.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.proofPhotoCapturedAt.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(
                                if (photoBytes != null) "" else SimlabStrings.pick(lang, "Tidak ada foto bukti", "No proof photo")
                            )
                        ),
                        style = rowStyle
                    )
                )
            }

            val lastDataRow = rows.size
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL KESELURUHAN", "GRAND TOTAL")),
                        if (loans.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("COUNTA(B$firstDataRow:B$lastDataRow)", loans.size.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        if (loans.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("SUM(L$firstDataRow:L$lastDataRow)", totalUnitsLoaned.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "$withPhotoCount foto terlampir", "$withPhotoCount photos attached"))
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            val widths = listOf(6.0, 20.0, 16.0, 14.0, 16.0, 16.0, 16.0, 22.0, 14.0, 14.0, 30.0, 11.0, 22.0, 22.0, 18.0, 24.0, 20.0, 24.0)
            val file = writeXlsxFile(
                context,
                filename,
                SimlabStrings.equipmentLoans(lang),
                widths,
                rows,
                images
            )
            if (shareAfterExport) {
                shareFile(
                    context,
                    file,
                    SimlabStrings.pick(lang, "Laporan Peminjaman Alat Lab", "Equipment Loans Report"),
                    generalInfo.schoolName,
                    generalInfo.appTitle,
                    lang
                )
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed equipment loans export", e)
            Result.failure(e)
        }
    }

    fun exportDamageReports(
        context: Context,
        reports: List<DamageReport>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        language: AppLanguage? = null
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_LaporanKerusakan", "SIMLAB_DamageReports"), categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val shortFmt = shortDateFormat(lang)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, "LAPORAN KERUSAKAN & INVESTIGASI ASET LAB", "DAMAGE REPORTS & ASSET INVESTIGATION"),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(lang, "Total Laporan: ${reports.size}", "Total Reports: ${reports.size}"),
                    categoryLabel = categoryLabel,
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
                        SimlabStrings.pick(lang, "ID Laporan", "Report ID"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Aset Bermasalah", "Affected Asset"),
                        SimlabStrings.pick(lang, "Tingkat Urgensi", "Severity"),
                        SimlabStrings.pick(lang, "Status Penanganan", "Handling Status"),
                        SimlabStrings.pick(lang, "Nama Pelapor", "Reporter"),
                        SimlabStrings.pick(lang, "Tanggal Pelaporan", "Reported At"),
                        SimlabStrings.pick(lang, "Tindak Lanjut / Solusi", "Action Taken"),
                        SimlabStrings.pick(lang, "Deskripsi Kerusakan", "Description")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            reports.forEachIndexed { index, r ->
                val dateStr = r.createdAt?.toDate()?.let { shortFmt.format(it) } ?: "-"
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(r.id),
                            XlsxExportWriter.CellValue.Text(r.labName.ifBlank { r.labId }),
                            XlsxExportWriter.CellValue.Text(r.assetName.ifBlank { SimlabStrings.asset(lang) }),
                            XlsxExportWriter.CellValue.Text(r.damageSeverity.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(r.reportStatus.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(r.reporterName),
                            XlsxExportWriter.CellValue.Text(dateStr),
                            XlsxExportWriter.CellValue.Text(r.actionTaken.ifBlank { SimlabStrings.pick(lang, "Belum ada tindakan", "No action yet") }),
                            XlsxExportWriter.CellValue.Text(r.description)
                        ),
                        style = rowStyle
                    )
                )
            }

            val widths = listOf(6.0, 20.0, 16.0, 26.0, 18.0, 16.0, 20.0, 18.0, 28.0, 34.0)
            val file = writeXlsxFile(
                context,
                filename,
                SimlabStrings.pick(lang, "Laporan Kerusakan", "Damage Reports"),
                widths,
                rows
            )
            shareFile(
                context,
                file,
                SimlabStrings.pick(lang, "Laporan Kerusakan Lab", "Lab Damage Reports"),
                generalInfo.schoolName,
                generalInfo.appTitle,
                lang
            )
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed damage reports export", e)
            Result.failure(e)
        }
    }

    fun exportAuditLogsToExcel(
        context: Context,
        logs: List<AuditLog>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        language: AppLanguage? = null
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename("SIMLAB_AuditTrail", categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val humanFmt = humanDateFormat(lang, generalInfo.timeZoneId)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, "REKAM JEJAK AKTIVITAS & AUDIT TRAIL LABORATORIUM", "LABORATORY ACTIVITY AUDIT TRAIL"),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(lang, "Total Log Aktivitas: ${logs.size}", "Total Audit Logs: ${logs.size}"),
                    categoryLabel = categoryLabel,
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
                        SimlabStrings.pick(lang, "Waktu Kejadian", "Timestamp"),
                        SimlabStrings.pick(lang, "Nama Aktor", "Actor Name"),
                        SimlabStrings.pick(lang, "Peran", "Role"),
                        SimlabStrings.pick(lang, "Aksi", "Action"),
                        SimlabStrings.pick(lang, "Tipe Entitas", "Entity Type"),
                        SimlabStrings.pick(lang, "ID Entitas", "Entity ID"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Rincian Perubahan", "Details")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            logs.forEachIndexed { index, log ->
                val dateStr = log.createdAt?.toDate()?.let { humanFmt.format(it) } ?: "-"
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(dateStr),
                            XlsxExportWriter.CellValue.Text(log.actorName),
                            XlsxExportWriter.CellValue.Text(if (log.actorRole.isBlank()) "-" else UserRole.fromCode(log.actorRole).shortLabelFor(lang)),
                            XlsxExportWriter.CellValue.Text(log.action),
                            XlsxExportWriter.CellValue.Text(log.entityType),
                            XlsxExportWriter.CellValue.Text(log.entityId),
                            XlsxExportWriter.CellValue.Text(log.labId.ifBlank { SimlabStrings.allLabRooms(lang) }),
                            XlsxExportWriter.CellValue.Text(log.details)
                        ),
                        style = rowStyle
                    )
                )
            }

            val widths = listOf(6.0, 28.0, 20.0, 14.0, 20.0, 16.0, 20.0, 14.0, 42.0)
            val file = writeXlsxFile(context, filename, "Audit Trail", widths, rows)
            shareFile(
                context,
                file,
                "Audit Trail Log ${generalInfo.appTitle.ifBlank { "SIMLAB" }}",
                generalInfo.schoolName,
                generalInfo.appTitle,
                lang
            )
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed audit trail export", e)
            Result.failure(e)
        }
    }

    fun exportSchedule(
        context: Context,
        bookings: List<LabBooking>,
        labFilter: String = "ALL",
        dayFilter: String = "All Days",
        actorName: String = "Lab Manager",
        categoryLabel: String? = null,
        language: AppLanguage? = null
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename(SimlabStrings.pick(lang, "SIMLAB_JadwalLab", "SIMLAB_LabSchedule"), categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, "JADWAL PEMAKAIAN RUANG LAB ($dayFilter)", "LAB ROOM SCHEDULE ($dayFilter)"),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(lang, "Total Jadwal: ${bookings.size}", "Total Schedules: ${bookings.size}"),
                    categoryLabel = categoryLabel,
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
                        SimlabStrings.pick(lang, "Tanggal", "Date"),
                        SimlabStrings.pick(lang, "Hari", "Day"),
                        SimlabStrings.pick(lang, "Jam Ke", "Lesson Period"),
                        SimlabStrings.pick(lang, "Waktu", "Time Slot"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Mata Pelajaran / Agenda", "Subject / Agenda"),
                        SimlabStrings.pick(lang, "Guru / Peminjam", "Teacher / Borrower"),
                        SimlabStrings.pick(lang, "Kelas", "Class"),
                        SimlabStrings.pick(lang, "Tipe Jadwal", "Schedule Type"),
                        SimlabStrings.pick(lang, "Status", "Status")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            bookings.forEachIndexed { index, b ->
                rows.add(buildScheduleRow(index, b, lang))
            }

            val widths = listOf(6.0, 14.0, 12.0, 20.0, 26.0, 16.0, 30.0, 22.0, 16.0, 18.0, 16.0)
            val file = writeXlsxFile(
                context,
                filename,
                SimlabStrings.pick(lang, "Jadwal Lab", "Lab Schedule"),
                widths,
                rows
            )
            shareFile(
                context,
                file,
                SimlabStrings.pick(lang, "Jadwal Pemakaian Ruang Lab ($dayFilter)", "Lab Room Schedule ($dayFilter)"),
                generalInfo.schoolName,
                generalInfo.appTitle,
                lang
            )
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed schedule export", e)
            Result.failure(e)
        }
    }

    fun exportStockOpnameReport(
        context: Context,
        session: StockOpnameSession,
        items: List<StockOpnameItem>,
        actorName: String = "Lab Manager",
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val filename = buildExcelFilename("SIMLAB_StockOpname", "${session.labId}_${session.periodLabel}")
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val totalSystemUnits = items.sumOf { it.systemTotalStock }
            val totalPhysicalUnits = items.sumOf { it.physicalTotalStock }
            val diffUnits = totalPhysicalUnits - totalSystemUnits
            val adjustedCount = items.count { it.hasAnyBreakdownDifference }

            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(
                        lang,
                        "BERITA ACARA STOCK OPNAME ASET (${session.title})",
                        "ASSET STOCK OPNAME REPORT (${session.title})"
                    ),
                    labFilter = session.labId,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Status: ${session.sessionStatus.labelFor(lang)} | Periode: ${session.periodLabel.ifBlank { "-" }} | Aset Dicek: ${session.checkedItems}/${items.size} | Penyesuaian: $adjustedCount aset | Selisih Total: ${if (diffUnits > 0) "+$diffUnits" else diffUnits.toString()} unit",
                        "Status: ${session.sessionStatus.labelFor(lang)} | Period: ${session.periodLabel.ifBlank { "-" }} | Checked: ${session.checkedItems}/${items.size} | Adjusted: $adjustedCount assets | Variance: ${if (diffUnits > 0) "+$diffUnits" else diffUnits.toString()} units"
                    ),
                    categoryLabel = session.labName.ifBlank { session.labId },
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
                        SimlabStrings.pick(lang, "Kode Aset", "Asset Code"),
                        SimlabStrings.pick(lang, "Nama Aset", "Asset Name"),
                        SimlabStrings.pick(lang, "Kategori", "Category"),
                        SimlabStrings.pick(lang, "Stok Sistem", "System Stock"),
                        SimlabStrings.pick(lang, "Baik Sistem", "System Good"),
                        SimlabStrings.pick(lang, "R.Ringan Sistem", "System Minor"),
                        SimlabStrings.pick(lang, "R.Berat Sistem", "System Heavy"),
                        SimlabStrings.pick(lang, "Hilang Sistem", "System Lost"),
                        SimlabStrings.pick(lang, "Stok Fisik", "Physical Stock"),
                        SimlabStrings.pick(lang, "Baik Fisik", "Physical Good"),
                        SimlabStrings.pick(lang, "R.Ringan Fisik", "Physical Minor"),
                        SimlabStrings.pick(lang, "R.Berat Fisik", "Physical Heavy"),
                        SimlabStrings.pick(lang, "Hilang Fisik", "Physical Lost"),
                        SimlabStrings.pick(lang, "Selisih Unit", "Unit Variance"),
                        SimlabStrings.pick(lang, "Status Cek", "Check Status"),
                        SimlabStrings.pick(lang, "Via QR", "Via QR"),
                        SimlabStrings.pick(lang, "Petugas Cek", "Checked By"),
                        SimlabStrings.pick(lang, "Catatan Audit", "Audit Notes")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            val firstDataRow = rows.size + 1
            items.forEachIndexed { index, item ->
                val r = rows.size + 1
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                val sysBreakdownSum = item.systemGoodCount + item.systemMinorCount + item.systemHeavyCount + item.systemLostCount
                val sysTotalCell: XlsxExportWriter.CellValue = if (sysBreakdownSum == item.systemTotalStock) {
                    XlsxExportWriter.CellValue.Formula("SUM(F$r:I$r)", item.systemTotalStock.toDouble())
                } else {
                    XlsxExportWriter.CellValue.Number(item.systemTotalStock)
                }
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(item.assetCode),
                            XlsxExportWriter.CellValue.Text(item.assetName),
                            XlsxExportWriter.CellValue.Text(item.categoryName.ifBlank { "-" }),
                            sysTotalCell,
                            XlsxExportWriter.CellValue.Number(item.systemGoodCount),
                            XlsxExportWriter.CellValue.Number(item.systemMinorCount),
                            XlsxExportWriter.CellValue.Number(item.systemHeavyCount),
                            XlsxExportWriter.CellValue.Number(item.systemLostCount),
                            XlsxExportWriter.CellValue.Formula("SUM(K$r:N$r)", item.physicalTotalStock.toDouble()),
                            XlsxExportWriter.CellValue.Number(item.physicalGoodCount),
                            XlsxExportWriter.CellValue.Number(item.physicalMinorCount),
                            XlsxExportWriter.CellValue.Number(item.physicalHeavyCount),
                            XlsxExportWriter.CellValue.Number(item.physicalLostCount),
                            XlsxExportWriter.CellValue.Formula("J$r-E$r", item.unitDifference.toDouble()),
                            XlsxExportWriter.CellValue.Text(item.itemStatus.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(
                                if (item.scannedViaQr) SimlabStrings.pick(lang, "Ya", "Yes") else "Manual"
                            ),
                            XlsxExportWriter.CellValue.Text(item.checkedByName.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(item.notes.ifBlank { "-" })
                        ),
                        style = rowStyle
                    )
                )
            }

            val lastDataRow = rows.size
            val totalRowNum = rows.size + 1
            fun opnameSumCell(colLetter: String, fallback: Int): XlsxExportWriter.CellValue =
                if (items.isNotEmpty()) {
                    XlsxExportWriter.CellValue.Formula("SUM($colLetter$firstDataRow:$colLetter$lastDataRow)", fallback.toDouble())
                } else {
                    XlsxExportWriter.CellValue.Number(0)
                }

            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL KESELURUHAN", "GRAND TOTAL")),
                        if (items.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("COUNTA(C$firstDataRow:C$lastDataRow)", items.size.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        opnameSumCell("E", totalSystemUnits),
                        opnameSumCell("F", items.sumOf { it.systemGoodCount }),
                        opnameSumCell("G", items.sumOf { it.systemMinorCount }),
                        opnameSumCell("H", items.sumOf { it.systemHeavyCount }),
                        opnameSumCell("I", items.sumOf { it.systemLostCount }),
                        opnameSumCell("J", totalPhysicalUnits),
                        opnameSumCell("K", items.sumOf { it.physicalGoodCount }),
                        opnameSumCell("L", items.sumOf { it.physicalMinorCount }),
                        opnameSumCell("M", items.sumOf { it.physicalHeavyCount }),
                        opnameSumCell("N", items.sumOf { it.physicalLostCount }),
                        if (items.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("J$totalRowNum-E$totalRowNum", diffUnits.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "$adjustedCount penyesuaian", "$adjustedCount adjusted")),
                        XlsxExportWriter.CellValue.Text("${items.count { it.scannedViaQr }} QR"),
                        XlsxExportWriter.CellValue.Text(session.finalizedByName.ifBlank { session.createdByName }),
                        XlsxExportWriter.CellValue.Text(session.notes.ifBlank { "-" })
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            val widths = listOf(
                6.0, 15.0, 26.0, 14.0,
                11.0, 11.0, 12.0, 12.0, 11.0,
                11.0, 11.0, 12.0, 12.0, 11.0,
                11.0, 14.0, 10.0, 18.0, 28.0
            )
            val file = writeXlsxFile(
                context,
                filename,
                SimlabStrings.pick(lang, "Berita Acara Opname", "Stock Opname Report"),
                widths,
                rows
            )
            if (shareAfterExport) {
                shareFile(
                    context,
                    file,
                    SimlabStrings.pick(lang, "Berita Acara Stock Opname ${session.labId}", "Stock Opname Report ${session.labId}"),
                    generalInfo.schoolName,
                    generalInfo.appTitle,
                    lang
                )
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed stock opname export", e)
            Result.failure(e)
        }
    }

    fun exportConsumables(
        context: Context,
        items: List<ConsumableItem>,
        labFilter: String = "ALL",
        actorName: String = "Lab Manager",
        language: AppLanguage? = null
    ): Result<File> {
        val lang = resolveLanguage(context, language)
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

    private fun buildConsumablesSheet(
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
        val lang = resolveLanguage(context, language)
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

    private fun buildMaintenanceSheet(
        context: Context,
        maintenanceTasks: List<MaintenanceTask>,
        labFilter: String,
        actorName: String,
        categoryLabel: String?,
        lang: AppLanguage
    ): XlsxExportWriter.WorkbookSheet {
        val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
        val shortFmt = shortDateFormat(lang)
        val completedCount = maintenanceTasks.count { it.effectiveStatus() == com.example.data.model.MaintenanceStatus.COMPLETED }
        val overdueCount = maintenanceTasks.count { it.effectiveStatus() == com.example.data.model.MaintenanceStatus.OVERDUE }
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
            val schedStr = if (task.scheduledAtMs > 0L) shortFmt.format(java.util.Date(task.scheduledAtMs)) else "-"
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
        val lang = resolveLanguage(context, language)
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

    private fun buildShiftLogsSheet(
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

    fun exportGlobalWorkbook(
        context: Context,
        assets: List<Asset>,
        bookings: List<LabBooking>,
        loans: List<EquipmentLoan>,
        reports: List<DamageReport>,
        maintenanceTasks: List<MaintenanceTask>,
        consumables: List<ConsumableItem>,
        shiftLogs: List<LabShiftLog>,
        actorName: String,
        language: AppLanguage? = null
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val shortFmt = shortDateFormat(lang)
            val dateFmt = dateOnlyFormat(lang)
            val sheets = mutableListOf<XlsxExportWriter.WorkbookSheet>()

            sheets.add(buildInventorySheet(context, assets, "ALL", actorName, null, loans, lang))
            sheets.add(buildConsumablesSheet(context, consumables, "ALL", actorName, lang))

            // Lab Bookings Sheet
            val bookingRows = mutableListOf<XlsxExportWriter.SheetRow>()
            bookingRows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, "PEMINJAMAN LAB & JADWAL", "LAB BOOKINGS & SCHEDULES"),
                    labFilter = "ALL",
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(lang, "${bookings.size} entri", "${bookings.size} records"),
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )
            bookingRows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No",
                        SimlabStrings.pick(lang, "Tanggal", "Date"),
                        SimlabStrings.pick(lang, "Hari", "Day"),
                        SimlabStrings.pick(lang, "Jam Ke", "Period"),
                        SimlabStrings.pick(lang, "Waktu", "Time"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Keperluan / Mapel", "Purpose / Subject"),
                        SimlabStrings.pick(lang, "Peminjam / Guru", "Borrower / Teacher"),
                        SimlabStrings.pick(lang, "Kelas", "Class"),
                        SimlabStrings.pick(lang, "Tipe", "Type"),
                        SimlabStrings.pick(lang, "Status", "Status")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )
            bookings.forEachIndexed { idx, b -> bookingRows.add(buildScheduleRow(idx, b, lang)) }
            sheets.add(
                XlsxExportWriter.WorkbookSheet(
                    name = SimlabStrings.labBookings(lang),
                    columnWidths = listOf(6.0, 14.0, 12.0, 18.0, 26.0, 16.0, 28.0, 22.0, 14.0, 18.0, 16.0),
                    rows = bookingRows
                )
            )

            // Equipment Loans Sheet
            val loanRows = mutableListOf<XlsxExportWriter.SheetRow>()
            loanRows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.equipmentLoans(lang).uppercase(),
                    labFilter = "ALL",
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(lang, "${loans.size} entri", "${loans.size} records"),
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )
            loanRows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No",
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Peminjam", "Borrower"),
                        SimlabStrings.pick(lang, "Kelas", "Class"),
                        SimlabStrings.pick(lang, "Tanggal Pinjam", "Loan Date"),
                        SimlabStrings.pick(lang, "Tenggat", "Due Date"),
                        SimlabStrings.pick(lang, "Status", "Status"),
                        SimlabStrings.pick(lang, "Daftar Aset", "Assets Borrowed")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )
            loans.forEachIndexed { idx, l ->
                loanRows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(idx + 1),
                            XlsxExportWriter.CellValue.Text(l.labName.ifBlank { l.labId }),
                            XlsxExportWriter.CellValue.Text(l.borrowerName),
                            XlsxExportWriter.CellValue.Text(l.borrowerClass.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.loanDate?.toDate()?.let { dateFmt.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.dueDate?.toDate()?.let { dateFmt.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.loanStatus.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(l.items.joinToString("; ") { "${it.assetName} x${it.quantity}" })
                        ),
                        style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                    )
                )
            }
            sheets.add(
                XlsxExportWriter.WorkbookSheet(
                    name = SimlabStrings.equipmentLoans(lang),
                    columnWidths = listOf(6.0, 16.0, 22.0, 14.0, 14.0, 14.0, 16.0, 34.0),
                    rows = loanRows
                )
            )

            // Damage Reports Sheet
            val reportRows = mutableListOf<XlsxExportWriter.SheetRow>()
            reportRows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, "LAPORAN KERUSAKAN", "DAMAGE REPORTS"),
                    labFilter = "ALL",
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(lang, "${reports.size} entri", "${reports.size} records"),
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )
            reportRows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No",
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.asset(lang),
                        SimlabStrings.pick(lang, "Urgensi", "Severity"),
                        SimlabStrings.pick(lang, "Status", "Status"),
                        SimlabStrings.pick(lang, "Pelapor", "Reporter"),
                        SimlabStrings.pick(lang, "Tanggal", "Date"),
                        SimlabStrings.pick(lang, "Deskripsi", "Description")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )
            reports.forEachIndexed { idx, r ->
                reportRows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(idx + 1),
                            XlsxExportWriter.CellValue.Text(r.labName.ifBlank { r.labId }),
                            XlsxExportWriter.CellValue.Text(r.assetName),
                            XlsxExportWriter.CellValue.Text(r.damageSeverity.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(r.reportStatus.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(r.reporterName),
                            XlsxExportWriter.CellValue.Text(r.createdAt?.toDate()?.let { shortFmt.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(r.description)
                        ),
                        style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                    )
                )
            }
            sheets.add(
                XlsxExportWriter.WorkbookSheet(
                    name = SimlabStrings.pick(lang, "Laporan Kerusakan", "Damage Reports"),
                    columnWidths = listOf(6.0, 16.0, 24.0, 16.0, 16.0, 20.0, 18.0, 34.0),
                    rows = reportRows
                )
            )

            sheets.add(buildMaintenanceSheet(context, maintenanceTasks, "ALL", actorName, null, lang))
            sheets.add(buildShiftLogsSheet(context, shiftLogs, "ALL", actorName, null, lang))

            val filename = buildExcelFilename("SIMLAB_GlobalExport", null)
            val file = writeMultiSheetXlsxFile(context, filename, sheets)
            shareFile(
                context,
                file,
                SimlabStrings.pick(lang, "Ekspor Data Global SIMLAB", "SIMLAB Global Workbook Export"),
                generalInfo.schoolName,
                generalInfo.appTitle,
                lang
            )
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed global workbook export", e)
            Result.failure(e)
        }
    }

    fun exportProcurementCreatorQueue(
        context: Context,
        requests: List<ProcurementRequest>,
        labFilter: String = "ALL",
        majorFilter: String = "ALL",
        priorityFilter: String = "ALL",
        itemTypeFilter: String = "ALL",
        actorName: String = "Creator Web",
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> = exportProcurementMultiWorkbook(
        context = context,
        requests = requests,
        reportTitleId = "ANTREAN PENGAJUAN ALAT & BAHAN (CREATOR WEB)",
        reportTitleEn = "EQUIPMENT & SUPPLY REQUESTS CREATOR QUEUE",
        filenamePrefixId = "SIMLAB_AntreanPengajuan",
        filenamePrefixEn = "SIMLAB_ProcurementQueue",
        shareTitleId = "Ekspor Antrean Pengajuan Alat & Bahan",
        shareTitleEn = "Procurement Queue Export",
        labFilter = labFilter,
        majorFilter = majorFilter,
        priorityFilter = priorityFilter,
        itemTypeFilter = itemTypeFilter,
        actorName = actorName,
        language = language,
        shareAfterExport = shareAfterExport
    )

    fun exportProcurementRequests(
        context: Context,
        requests: List<ProcurementRequest>,
        labFilter: String = "ALL",
        majorFilter: String = "ALL",
        priorityFilter: String = "ALL",
        itemTypeFilter: String = "ALL",
        actorName: String = "Lab Manager",
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> = exportProcurementMultiWorkbook(
        context = context,
        requests = requests,
        reportTitleId = "DAFTAR PENGAJUAN ALAT & BAHAN LABORATORIUM",
        reportTitleEn = "LABORATORY EQUIPMENT & SUPPLY REQUESTS LIST",
        filenamePrefixId = "SIMLAB_DaftarPengajuan",
        filenamePrefixEn = "SIMLAB_ProcurementRequests",
        shareTitleId = "Laporan Daftar Pengajuan Alat & Bahan",
        shareTitleEn = "Procurement Requests Report",
        labFilter = labFilter,
        majorFilter = majorFilter,
        priorityFilter = priorityFilter,
        itemTypeFilter = itemTypeFilter,
        actorName = actorName,
        language = language,
        shareAfterExport = shareAfterExport
    )

    private fun exportProcurementMultiWorkbook(
        context: Context,
        requests: List<ProcurementRequest>,
        reportTitleId: String,
        reportTitleEn: String,
        filenamePrefixId: String,
        filenamePrefixEn: String,
        shareTitleId: String,
        shareTitleEn: String,
        labFilter: String,
        majorFilter: String,
        priorityFilter: String,
        itemTypeFilter: String,
        actorName: String,
        language: AppLanguage?,
        shareAfterExport: Boolean = true
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val dateFmt = dateOnlyFormat(lang)
            val totalItems = requests.sumOf { req ->
                if (itemTypeFilter == "ALL") req.items.size
                else req.items.count { it.itemType.equals(itemTypeFilter, ignoreCase = true) }
            }
            val totalItemQty = requests.sumOf { req ->
                req.items
                    .filter { itemTypeFilter == "ALL" || it.itemType.equals(itemTypeFilter, ignoreCase = true) }
                    .sumOf { it.quantity.coerceAtLeast(0) }
            }
            val grandEstimatedCost = requests.sumOf { req ->
                req.items
                    .filter { itemTypeFilter == "ALL" || it.itemType.equals(itemTypeFilter, ignoreCase = true) }
                    .sumOf { it.subtotalEstimate }
            }
            val filterSummary = buildString {
                if (majorFilter != "ALL") append("Jurusan: $majorFilter")
                if (priorityFilter != "ALL") {
                    if (isNotEmpty()) append(" • ")
                    append("Prioritas: $priorityFilter")
                }
                if (itemTypeFilter != "ALL") {
                    if (isNotEmpty()) append(" • ")
                    append("Jenis: $itemTypeFilter")
                }
            }.ifBlank { null }

            val summarySheetName = SimlabStrings.pick(lang, "Ringkasan Pengajuan", "Requests Summary")
            val itemSheetName = SimlabStrings.pick(lang, "Rincian Item", "Itemized Details")
            val safeItemSheetName = XlsxExportWriter.sanitizeSheetName(
                itemSheetName,
                setOf(summarySheetName.lowercase())
            )
            val itemSheetRef = "'${safeItemSheetName.replace("'", "''")}'"

            // Sheet 2: Itemized Breakdown (built first so we know exact item row range for Sheet 1 cross-sheet formulas)
            val itemRows = mutableListOf<XlsxExportWriter.SheetRow>()
            itemRows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(
                        lang,
                        "RINCIAN ITEM PENGAJUAN ALAT & BAHAN",
                        "ITEMIZED EQUIPMENT & SUPPLY REQUESTS"
                    ),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Total Item Terfilter: $totalItems | Estimasi Total: Rp $grandEstimatedCost",
                        "Total Filtered Items: $totalItems | Total Estimate: IDR $grandEstimatedCost"
                    ),
                    categoryLabel = filterSummary,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )
            itemRows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No",
                        SimlabStrings.pick(lang, "No. Pengajuan", "Request No"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Jurusan", "Major"),
                        SimlabStrings.pick(lang, "Prioritas", "Priority"),
                        SimlabStrings.pick(lang, "Nama Item", "Item Name"),
                        SimlabStrings.pick(lang, "Jenis", "Type"),
                        SimlabStrings.pick(lang, "Kategori", "Category"),
                        SimlabStrings.pick(lang, "Jumlah", "Qty"),
                        SimlabStrings.pick(lang, "Satuan", "Unit"),
                        SimlabStrings.pick(lang, "Estimasi Harga (Rp)", "Est. Unit Price (IDR)"),
                        SimlabStrings.pick(lang, "Subtotal (Rp)", "Subtotal (IDR)"),
                        SimlabStrings.pick(lang, "Spesifikasi", "Specification"),
                        SimlabStrings.pick(lang, "Link / Alamat Toko", "Store Link / Address"),
                        SimlabStrings.pick(lang, "Catatan", "Notes"),
                        SimlabStrings.pick(lang, "Keputusan Saring", "Screening Decision"),
                        SimlabStrings.pick(lang, "Catatan Saring", "Screening Note")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )
            val itemFirstDataRow = itemRows.size + 1
            var itemRowIdx = 0
            requests.forEach { req ->
                val reqNoKey = req.requestNo.ifBlank { req.id }
                req.items.forEachIndexed { idx, item ->
                    if (itemTypeFilter == "ALL" || item.itemType.equals(itemTypeFilter, ignoreCase = true)) {
                        itemRowIdx++
                        val excelRowNum = itemRows.size + 1
                        val decisionEntry = req.itemDecisions[idx.toString()]
                        val decisionLabel = ProcurementDecision.fromCode(decisionEntry?.decision)?.labelFor(lang)
                            ?: SimlabStrings.pick(lang, "Belum Disaring", "Pending Screening")
                        val rowStyle = if (itemRowIdx % 2 == 0) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                        itemRows.add(
                            XlsxExportWriter.SheetRow(
                                cells = listOf(
                                    XlsxExportWriter.CellValue.Number(itemRowIdx),
                                    XlsxExportWriter.CellValue.Text(reqNoKey),
                                    XlsxExportWriter.CellValue.Text(req.labName.ifBlank { req.labId }),
                                    XlsxExportWriter.CellValue.Text(req.majorCode.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(req.priorityEnum.labelFor(lang)),
                                    XlsxExportWriter.CellValue.Text(item.name),
                                    XlsxExportWriter.CellValue.Text(item.itemTypeEnum.labelFor(lang)),
                                    XlsxExportWriter.CellValue.Text(item.category.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Number(item.quantity.coerceAtLeast(0)),
                                    XlsxExportWriter.CellValue.Text(item.unit.ifBlank { "unit" }),
                                    XlsxExportWriter.CellValue.Number(item.estUnitPrice.coerceAtLeast(0L).toDouble(), isCurrency = true),
                                    XlsxExportWriter.CellValue.Formula("I$excelRowNum*K$excelRowNum", item.subtotalEstimate.toDouble(), isCurrency = true),
                                    XlsxExportWriter.CellValue.Text(item.specification.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(item.storeLocation.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(item.notes.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(decisionLabel),
                                    XlsxExportWriter.CellValue.Text(decisionEntry?.note.orEmpty().ifBlank { "-" })
                                ),
                                style = rowStyle
                            )
                        )
                    }
                }
            }
            val itemLastDataRow = itemRows.size
            itemRows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL ITEM", "TOTAL ITEMS")),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (itemRowIdx > 0) {
                            XlsxExportWriter.CellValue.Formula("COUNTA(F$itemFirstDataRow:F$itemLastDataRow)", itemRowIdx.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (itemRowIdx > 0) {
                            XlsxExportWriter.CellValue.Formula("SUM(I$itemFirstDataRow:I$itemLastDataRow)", totalItemQty.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (itemRowIdx > 0) {
                            XlsxExportWriter.CellValue.Formula("SUM(L$itemFirstDataRow:L$itemLastDataRow)", grandEstimatedCost.toDouble(), isCurrency = true)
                        } else {
                            XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text("")
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            // Sheet 1: Requests Summary
            val summaryRows = mutableListOf<XlsxExportWriter.SheetRow>()
            summaryRows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, reportTitleId, reportTitleEn),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Total Pengajuan: ${requests.size} | Total Item: $totalItems | Estimasi Total: Rp $grandEstimatedCost",
                        "Total Requests: ${requests.size} | Total Items: $totalItems | Total Estimate: IDR $grandEstimatedCost"
                    ),
                    categoryLabel = filterSummary,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )
            summaryRows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No",
                        SimlabStrings.pick(lang, "No. Pengajuan", "Request No"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Jurusan", "Major"),
                        SimlabStrings.pick(lang, "Judul Pengajuan", "Request Title"),
                        SimlabStrings.pick(lang, "Prioritas", "Priority"),
                        SimlabStrings.pick(lang, "Status", "Status"),
                        SimlabStrings.pick(lang, "Pengaju", "Requester"),
                        SimlabStrings.pick(lang, "Dibutuhkan", "Needed By"),
                        SimlabStrings.pick(lang, "Jumlah Item", "Items"),
                        SimlabStrings.pick(lang, "Estimasi Biaya (Rp)", "Estimated Cost (IDR)"),
                        SimlabStrings.pick(lang, "Catatan Creator", "Creator Note")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )
            val sumFirstDataRow = summaryRows.size + 1
            requests.forEachIndexed { idx, req ->
                val r = summaryRows.size + 1
                val filteredItems = req.items.filter {
                    itemTypeFilter == "ALL" || it.itemType.equals(itemTypeFilter, ignoreCase = true)
                }
                val filteredSubtotal = filteredItems.sumOf { it.subtotalEstimate }
                val itemCountFormula = if (itemRowIdx > 0) {
                    XlsxExportWriter.CellValue.Formula(
                        "COUNTIF($itemSheetRef!\$B\$${itemFirstDataRow}:\$B\$${itemLastDataRow},B$r)",
                        filteredItems.size.toDouble()
                    )
                } else {
                    XlsxExportWriter.CellValue.Number(0)
                }
                val subtotalFormula = if (itemRowIdx > 0) {
                    XlsxExportWriter.CellValue.Formula(
                        "SUMIF($itemSheetRef!\$B\$${itemFirstDataRow}:\$B\$${itemLastDataRow},B$r,$itemSheetRef!\$L\$${itemFirstDataRow}:\$L\$${itemLastDataRow})",
                        filteredSubtotal.toDouble(),
                        isCurrency = true
                    )
                } else {
                    XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                }
                summaryRows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(idx + 1),
                            XlsxExportWriter.CellValue.Text(req.requestNo.ifBlank { req.id }),
                            XlsxExportWriter.CellValue.Text(req.labName.ifBlank { req.labId }),
                            XlsxExportWriter.CellValue.Text(req.majorCode.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(req.title),
                            XlsxExportWriter.CellValue.Text(req.priorityEnum.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(req.statusEnum.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(req.createdByName.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(req.neededBy?.toDate()?.let { dateFmt.format(it) } ?: "-"),
                            itemCountFormula,
                            subtotalFormula,
                            XlsxExportWriter.CellValue.Text(req.creatorReview.note.ifBlank { "-" })
                        ),
                        style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                    )
                )
            }
            val sumLastDataRow = summaryRows.size
            summaryRows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL KESELURUHAN", "GRAND TOTAL")),
                        if (requests.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("COUNTA(B$sumFirstDataRow:B$sumLastDataRow)", requests.size.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (requests.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("SUM(J$sumFirstDataRow:J$sumLastDataRow)", totalItems.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        if (requests.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("SUM(K$sumFirstDataRow:K$sumLastDataRow)", grandEstimatedCost.toDouble(), isCurrency = true)
                        } else {
                            XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                        },
                        XlsxExportWriter.CellValue.Text("")
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            val sheets = listOf(
                XlsxExportWriter.WorkbookSheet(
                    name = summarySheetName,
                    columnWidths = listOf(6.0, 18.0, 18.0, 10.0, 28.0, 14.0, 16.0, 20.0, 14.0, 12.0, 18.0, 28.0),
                    rows = summaryRows
                ),
                XlsxExportWriter.WorkbookSheet(
                    name = itemSheetName,
                    columnWidths = listOf(6.0, 18.0, 16.0, 10.0, 12.0, 24.0, 12.0, 14.0, 10.0, 10.0, 18.0, 18.0, 24.0, 28.0, 24.0, 16.0, 24.0),
                    rows = itemRows
                )
            )
            val filename = buildExcelFilename(
                SimlabStrings.pick(lang, filenamePrefixId, filenamePrefixEn),
                filterSummary
            )
            val file = writeMultiSheetXlsxFile(context, filename, sheets)
            if (shareAfterExport) {
                shareFile(
                    context,
                    file,
                    SimlabStrings.pick(lang, shareTitleId, shareTitleEn),
                    generalInfo.schoolName,
                    generalInfo.appTitle,
                    lang
                )
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed procurement workbook export", e)
            Result.failure(e)
        }
    }

    fun exportProcurementRequest(
        context: Context,
        request: ProcurementRequest,
        actorName: String = "Lab Manager",
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> {
        val lang = resolveLanguage(context, language)
        return try {
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val dateFmt = dateOnlyFormat(lang)
            val humanFmt = humanDateFormat(lang, generalInfo.timeZoneId)
            val isScreened = request.statusEnum == ProcurementStatus.SCREENED
            val reqNo = request.requestNo.ifBlank { request.id.ifBlank { "PENGAJUAN" } }
            val acceptedLabel = ProcurementDecision.ACCEPTED.labelFor(lang)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()

            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(
                        lang,
                        "FORMULIR PENGAJUAN ALAT & BAHAN LABORATORIUM ($reqNo)",
                        "LABORATORY EQUIPMENT & SUPPLY REQUEST FORM ($reqNo)"
                    ),
                    labFilter = request.labId.ifBlank { "ALL" },
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Status: ${request.statusEnum.labelFor(lang)} (${request.approvalModeEnum.labelFor(lang)}) | Prioritas: ${request.priorityEnum.labelFor(lang)}",
                        "Status: ${request.statusEnum.labelFor(lang)} (${request.approvalModeEnum.labelFor(lang)}) | Priority: ${request.priorityEnum.labelFor(lang)}"
                    ),
                    categoryLabel = request.majorCode.takeIf { it.isNotBlank() },
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )

            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Judul Pengajuan", "Request Title")),
                        XlsxExportWriter.CellValue.Text(request.title.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Pemohon", "Requester")),
                        XlsxExportWriter.CellValue.Text(request.createdByName.ifBlank { "-" })
                    ),
                    style = XlsxExportWriter.RowStyle.META
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Alasan / Kebutuhan", "Justification")),
                        XlsxExportWriter.CellValue.Text(request.reason.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Dibutuhkan Sebelum", "Needed By")),
                        XlsxExportWriter.CellValue.Text(request.neededBy?.toDate()?.let { dateFmt.format(it) } ?: "-")
                    ),
                    style = XlsxExportWriter.RowStyle.META
                )
            )
            rows.add(XlsxExportWriter.SheetRow(cells = emptyList(), style = XlsxExportWriter.RowStyle.BLANK))

            val headers = mutableListOf(
                "No",
                SimlabStrings.pick(lang, "Nama Barang", "Item Name"),
                SimlabStrings.pick(lang, "Jenis", "Type"),
                SimlabStrings.pick(lang, "Kategori", "Category"),
                SimlabStrings.pick(lang, "Jumlah", "Qty"),
                SimlabStrings.pick(lang, "Satuan", "Unit"),
                SimlabStrings.pick(lang, "Est. Harga Satuan (Rp)", "Est. Unit Price (IDR)"),
                SimlabStrings.pick(lang, "Subtotal (Rp)", "Subtotal (IDR)"),
                SimlabStrings.pick(lang, "Spesifikasi", "Specification"),
                SimlabStrings.pick(lang, "Link Toko Online / Alamat Toko", "Store Link / Address"),
                SimlabStrings.pick(lang, "Catatan", "Notes")
            )
            if (isScreened) {
                headers += SimlabStrings.pick(lang, "Keputusan Saring", "Screening Decision")
                headers += SimlabStrings.pick(lang, "Catatan Saring", "Screening Note")
            }
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(*headers.toTypedArray()),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            val firstItemRow = rows.size + 1
            var totalQty = 0
            var acceptedCount = 0
            var acceptedQty = 0
            var approvedTotal = 0L
            request.items.forEachIndexed { idx, item ->
                val r = rows.size + 1
                val qty = item.quantity.coerceAtLeast(0)
                val unitPrice = item.estUnitPrice.coerceAtLeast(0L)
                val subtotal = item.subtotalEstimate
                totalQty += qty

                val decEntry = request.itemDecisions[idx.toString()]
                val decEnum = ProcurementDecision.fromCode(decEntry?.decision) ?: ProcurementDecision.ACCEPTED
                if (!isScreened || decEnum == ProcurementDecision.ACCEPTED) {
                    acceptedCount++
                    acceptedQty += qty
                    approvedTotal += subtotal
                }

                val rowCells = mutableListOf<XlsxExportWriter.CellValue>(
                    XlsxExportWriter.CellValue.Number(idx + 1),
                    XlsxExportWriter.CellValue.Text(item.name.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Text(item.itemTypeEnum.labelFor(lang)),
                    XlsxExportWriter.CellValue.Text(item.category.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Number(qty),
                    XlsxExportWriter.CellValue.Text(item.unit.ifBlank { "unit" }),
                    XlsxExportWriter.CellValue.Number(unitPrice.toDouble(), isCurrency = true),
                    XlsxExportWriter.CellValue.Formula("E$r*G$r", subtotal.toDouble(), isCurrency = true),
                    XlsxExportWriter.CellValue.Text(item.specification.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Text(item.storeLocation.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Text(item.notes.ifBlank { "-" })
                )
                if (isScreened) {
                    rowCells += XlsxExportWriter.CellValue.Text(decEnum.labelFor(lang))
                    rowCells += XlsxExportWriter.CellValue.Text(decEntry?.note.orEmpty().ifBlank { "-" })
                }
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = rowCells,
                        style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                    )
                )
            }
            val lastItemRow = rows.size

            // Total Estimasi Diajukan row (uses SUM formulas)
            val totalSubmittedCells = mutableListOf<XlsxExportWriter.CellValue>(
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL ESTIMASI DIAJUKAN", "TOTAL SUBMITTED ESTIMATE")),
                if (request.items.isNotEmpty()) {
                    XlsxExportWriter.CellValue.Formula("COUNTA(B$firstItemRow:B$lastItemRow)", request.items.size.toDouble())
                } else {
                    XlsxExportWriter.CellValue.Number(0)
                },
                XlsxExportWriter.CellValue.Text(""),
                if (request.items.isNotEmpty()) {
                    XlsxExportWriter.CellValue.Formula("SUM(E$firstItemRow:E$lastItemRow)", totalQty.toDouble())
                } else {
                    XlsxExportWriter.CellValue.Number(0)
                },
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text(""),
                if (request.items.isNotEmpty()) {
                    XlsxExportWriter.CellValue.Formula("SUM(H$firstItemRow:H$lastItemRow)", request.totalEstimatedCost.toDouble(), isCurrency = true)
                } else {
                    XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                },
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text("")
            )
            if (isScreened) {
                totalSubmittedCells += XlsxExportWriter.CellValue.Text("")
                totalSubmittedCells += XlsxExportWriter.CellValue.Text("")
            }
            rows.add(XlsxExportWriter.SheetRow(cells = totalSubmittedCells, style = XlsxExportWriter.RowStyle.SUMMARY))

            // Total Estimasi Disetujui row for screened requests (uses COUNTIF & SUMIF formulas)
            if (isScreened) {
                val approvedRowCells = mutableListOf<XlsxExportWriter.CellValue>(
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL ESTIMASI DISETUJUI", "TOTAL APPROVED ESTIMATE")),
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    if (request.items.isNotEmpty()) {
                        XlsxExportWriter.CellValue.Formula("SUMIF(L$firstItemRow:L$lastItemRow,\"$acceptedLabel\",E$firstItemRow:E$lastItemRow)", acceptedQty.toDouble())
                    } else {
                        XlsxExportWriter.CellValue.Number(0)
                    },
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    if (request.items.isNotEmpty()) {
                        XlsxExportWriter.CellValue.Formula("SUMIF(L$firstItemRow:L$lastItemRow,\"$acceptedLabel\",H$firstItemRow:H$lastItemRow)", approvedTotal.toDouble(), isCurrency = true)
                    } else {
                        XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                    },
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    if (request.items.isNotEmpty()) {
                        XlsxExportWriter.CellValue.Formula("COUNTIF(L$firstItemRow:L$lastItemRow,\"$acceptedLabel\")", acceptedCount.toDouble())
                    } else {
                        XlsxExportWriter.CellValue.Number(0)
                    },
                    XlsxExportWriter.CellValue.Text("")
                )
                rows.add(XlsxExportWriter.SheetRow(cells = approvedRowCells, style = XlsxExportWriter.RowStyle.SUMMARY))
            }

            // Approval history section (following visibility rules: omitted for NONE, decided stage for EITHER_ONE, both for REQUIRED_BOTH, never Creator Web)
            val kepalaStage = request.approvals[ProcurementWorkflow.STAGE_KEPALA_LAB] ?: ProcurementStage()
            val kaprogStage = request.approvals[ProcurementWorkflow.STAGE_KAPROG] ?: ProcurementStage()
            val decidedStates = setOf(
                ProcurementStageState.APPROVED,
                ProcurementStageState.REJECTED,
                ProcurementStageState.REVISION
            )
            val approvalEntries: List<Pair<String, ProcurementStage>> = when (request.approvalModeEnum) {
                ProcurementApprovalMode.NONE -> emptyList()
                ProcurementApprovalMode.EITHER_ONE -> {
                    val decided = buildList {
                        if (kepalaStage.stageState in decidedStates) add(SimlabStrings.pick(lang, "ACC Kepala Lab", "Lab Head Approval") to kepalaStage)
                        if (kaprogStage.stageState in decidedStates) add(SimlabStrings.pick(lang, "ACC Kaprog", "Program Head Approval") to kaprogStage)
                    }
                    decided.ifEmpty {
                        val autoPassed = buildList {
                            if (kepalaStage.stageState == ProcurementStageState.AUTO_PASSED_24H) add(SimlabStrings.pick(lang, "ACC Kepala Lab", "Lab Head Approval") to kepalaStage)
                            if (kaprogStage.stageState == ProcurementStageState.AUTO_PASSED_24H) add(SimlabStrings.pick(lang, "ACC Kaprog", "Program Head Approval") to kaprogStage)
                        }
                        autoPassed.ifEmpty {
                            listOf(SimlabStrings.pick(lang, "ACC Salah Satu (Kepala Lab / Kaprog)", "Single Approval (Lab Head / Program Head)") to ProcurementStage(state = ProcurementStageState.PENDING.code))
                        }
                    }
                }
                ProcurementApprovalMode.REQUIRED_BOTH -> listOf(
                    SimlabStrings.pick(lang, "ACC Kepala Lab", "Lab Head Approval") to kepalaStage,
                    SimlabStrings.pick(lang, "ACC Kaprog", "Program Head Approval") to kaprogStage
                )
            }

            if (approvalEntries.isNotEmpty()) {
                rows.add(XlsxExportWriter.SheetRow(cells = emptyList(), style = XlsxExportWriter.RowStyle.BLANK))
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = textCells(
                            SimlabStrings.pick(lang, "Tahap Persetujuan", "Approval Stage"),
                            SimlabStrings.pick(lang, "Pejabat", "Official"),
                            SimlabStrings.pick(lang, "Keputusan", "Decision"),
                            SimlabStrings.pick(lang, "Waktu", "Timestamp"),
                            SimlabStrings.pick(lang, "Catatan", "Note")
                        ),
                        style = XlsxExportWriter.RowStyle.HEADER
                    )
                )
                approvalEntries.forEachIndexed { idx, (label, stage) ->
                    val isPending = stage.stageState == ProcurementStageState.PENDING
                    val official = if (isPending) "-" else stage.byName.ifBlank { "-" }
                    val timeStr = if (isPending) "-" else stage.at?.toDate()?.let { humanFmt.format(it) } ?: "-"
                    val noteStr = if (isPending) "-" else stage.note.ifBlank { "-" }
                    rows.add(
                        XlsxExportWriter.SheetRow(
                            cells = textCells(label, official, stage.stageState.labelFor(lang), timeStr, noteStr),
                            style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                        )
                    )
                }
            }

            val widths = buildList {
                addAll(listOf(6.0, 26.0, 12.0, 18.0, 10.0, 10.0, 18.0, 18.0, 28.0, 32.0, 26.0))
                if (isScreened) {
                    add(16.0)
                    add(26.0)
                }
            }
            val filename = buildExcelFilename("SIMLAB_Pengajuan", reqNo)
            val file = writeXlsxFile(
                context = context,
                filename = filename,
                sheetName = SimlabStrings.pick(lang, "Formulir Pengajuan", "Procurement Form"),
                columnWidths = widths,
                rows = rows
            )
            if (shareAfterExport) {
                shareFile(
                    context = context,
                    file = file,
                    subject = SimlabStrings.pick(lang, "Formulir Pengajuan $reqNo", "Procurement Form $reqNo"),
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    language = lang
                )
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed single procurement export", e)
            Result.failure(e)
        }
    }
}
