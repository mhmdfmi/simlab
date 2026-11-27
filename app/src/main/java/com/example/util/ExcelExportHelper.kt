package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.model.Asset
import com.example.data.model.AuditLog
import com.example.data.model.DamageReport
import com.example.data.model.EquipmentLoan
import com.example.data.model.LabBooking
import com.example.data.repository.SystemConfigRepository
import com.example.util.ExcelExportFormatters.buildExcelFilename
import com.example.util.ExcelExportFormatters.buildHeaderRows
import com.example.util.ExcelExportFormatters.buildScheduleRow
import com.example.util.ExcelExportFormatters.dateOnlyFormat
import com.example.util.ExcelExportFormatters.humanDateFormat
import com.example.util.ExcelExportFormatters.shareFile
import com.example.util.ExcelExportFormatters.shortDateFormat
import com.example.util.ExcelExportFormatters.textCells
import com.example.util.ExcelExportFormatters.writeXlsxFile
import java.io.File

object ExcelExportHelper {

    fun exportInventory(
        context: Context,
        assets: List<Asset>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab",
        categoryLabel: String? = null,
        activeLoans: List<EquipmentLoan> = emptyList()
    ): Result<File> {
        return try {
            val filename = buildExcelFilename("SIMLAB_Inventaris", categoryLabel)
            val totalGood = assets.sumOf { it.effectiveGoodCount() }
            val totalMinor = assets.sumOf { it.effectiveMinorDamageCount() }
            val totalHeavy = assets.sumOf { it.effectiveHeavyDamageCount() }
            val totalLost = assets.sumOf { it.effectiveLostCount() }
            val totalBorrowed = assets.sumOf { it.borrowedCount(activeLoans) }
            val totalAvailable = assets.sumOf { it.availableStock }
            val totalStock = assets.sumOf { it.totalStock }

            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = "LAPORAN INVENTARIS & RINCIAN KONDISI SARANA LABORATORIUM",
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = "Ringkasan Total: ${assets.size} Item | Total Unit: $totalStock | Baik: $totalGood | Rusak Ringan: $totalMinor | Rusak Berat: $totalHeavy | Hilang: $totalLost",
                    categoryLabel = categoryLabel,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No", "Kode Aset", "Nama Barang", "Merk", "Model / Tipe",
                        "Lab Lokasi", "Kategori", "Kondisi Utama", "Status Operasional",
                        "Kondisi Baik (Unit)", "Rusak Ringan (Unit)", "Rusak Berat (Unit)",
                        "Hilang (Unit)", "Sedang Dipinjam", "Stok Tersedia", "Total Stok", "Catatan Pemeliharaan"
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            assets.forEachIndexed { index, a ->
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(a.code),
                            XlsxExportWriter.CellValue.Text(a.name),
                            XlsxExportWriter.CellValue.Text(a.brand.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(a.model.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(a.labId),
                            XlsxExportWriter.CellValue.Text(a.categoryName.ifBlank { "Alat Lab" }),
                            XlsxExportWriter.CellValue.Text(a.assetCondition.displayName),
                            XlsxExportWriter.CellValue.Text(a.assetStatus.displayName),
                            XlsxExportWriter.CellValue.Number(a.effectiveGoodCount()),
                            XlsxExportWriter.CellValue.Number(a.effectiveMinorDamageCount()),
                            XlsxExportWriter.CellValue.Number(a.effectiveHeavyDamageCount()),
                            XlsxExportWriter.CellValue.Number(a.effectiveLostCount()),
                            XlsxExportWriter.CellValue.Number(a.borrowedCount(activeLoans)),
                            XlsxExportWriter.CellValue.Number(a.availableStock),
                            XlsxExportWriter.CellValue.Number(a.totalStock),
                            XlsxExportWriter.CellValue.Text(a.notes.ifBlank { "-" })
                        ),
                        style = rowStyle
                    )
                )
            }

            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text("TOTAL KESELURUHAN"),
                        XlsxExportWriter.CellValue.Text("${assets.size} Jenis Aset"),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Number(totalGood),
                        XlsxExportWriter.CellValue.Number(totalMinor),
                        XlsxExportWriter.CellValue.Number(totalHeavy),
                        XlsxExportWriter.CellValue.Number(totalLost),
                        XlsxExportWriter.CellValue.Number(totalBorrowed),
                        XlsxExportWriter.CellValue.Number(totalAvailable),
                        XlsxExportWriter.CellValue.Number(totalStock),
                        XlsxExportWriter.CellValue.Text("Kondisi rusak/hilang total: ${totalMinor + totalHeavy + totalLost} unit")
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            val widths = listOf(6.0, 16.0, 28.0, 14.0, 16.0, 12.0, 14.0, 15.0, 16.0, 14.0, 14.0, 14.0, 12.0, 14.0, 14.0, 12.0, 30.0)
            val file = writeXlsxFile(context, filename, "Inventaris Lab", widths, rows)
            shareFile(context, file, "Laporan Inventaris Aset Lab", generalInfo.schoolName, generalInfo.appTitle)
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor inventaris", e)
            Result.failure(e)
        }
    }

    fun exportLabBookings(
        context: Context,
        bookings: List<LabBooking>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab",
        categoryLabel: String? = null
    ): Result<File> {
        return try {
            val filename = buildExcelFilename("SIMLAB_PeminjamanLab", categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            val images = mutableListOf<XlsxExportWriter.EmbeddedImage>()

            val withPhotoCount = bookings.count { it.proofPhotoBase64.isNotBlank() }
            rows.addAll(
                buildHeaderRows(
                    reportTitle = "LAPORAN PEMAKAIAN & PEMINJAMAN RUANGAN LAB",
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = "Total Peminjaman Lab: ${bookings.size} | Dilengkapi Foto Bukti: $withPhotoCount",
                    categoryLabel = categoryLabel,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No", "Kode Booking", "Ruang Lab", "Tipe Jadwal", "Tanggal / Hari",
                        "Waktu Mulai / Jam", "Jam Selesai", "Status Pengajuan", "Tipe Peminjam",
                        "Nama Peminjam", "Kelas / Jurusan", "Tujuan / Keperluan",
                        "Disetujui Oleh", "Dicatat Oleh", "Catatan Penolakan / Alasan",
                        "Waktu Unggah Bukti", "Foto Bukti Peminjam"
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            val photoColIndex = 16
            bookings.forEachIndexed { index, b ->
                val rowIdx = rows.size
                val startStr = b.startTime?.toDate()?.let { shortDateFormat.format(it) } ?: b.lessonHour.ifBlank { "-" }
                val endStr = b.endTime?.toDate()?.let { shortDateFormat.format(it) } ?: "-"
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
                            XlsxExportWriter.CellValue.Text(if (b.isKbmSchedule()) "KBM Tetap" else "Peminjaman / Kegiatan"),
                            XlsxExportWriter.CellValue.Text(dateOrDay),
                            XlsxExportWriter.CellValue.Text(startStr),
                            XlsxExportWriter.CellValue.Text(endStr),
                            XlsxExportWriter.CellValue.Text(b.bookingStatus.displayName),
                            XlsxExportWriter.CellValue.Text(b.borrowerTypeEnum.displayName),
                            XlsxExportWriter.CellValue.Text(b.borrowerName),
                            XlsxExportWriter.CellValue.Text(b.borrowerClass.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.purpose.ifBlank { b.subjectName }),
                            XlsxExportWriter.CellValue.Text(b.decidedByName.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.createdByName.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.rejectionReason.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(b.proofPhotoCapturedAt.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(if (photoBytes != null) "" else "Tidak ada foto bukti")
                        ),
                        style = rowStyle
                    )
                )
            }

            val widths = listOf(6.0, 20.0, 16.0, 16.0, 18.0, 18.0, 18.0, 16.0, 12.0, 22.0, 16.0, 28.0, 18.0, 18.0, 24.0, 20.0, 24.0)
            val file = writeXlsxFile(context, filename, "Peminjaman Lab", widths, rows, images)
            shareFile(context, file, "Laporan Peminjaman Ruang Lab", generalInfo.schoolName, generalInfo.appTitle)
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor peminjaman lab", e)
            Result.failure(e)
        }
    }

    fun exportEquipmentLoans(
        context: Context,
        loans: List<EquipmentLoan>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab",
        categoryLabel: String? = null
    ): Result<File> {
        return try {
            val filename = buildExcelFilename("SIMLAB_PeminjamanAlat", categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            val images = mutableListOf<XlsxExportWriter.EmbeddedImage>()
            val withPhotoCount = loans.count { it.proofPhotoBase64.isNotBlank() }
            val totalUnitsLoaned = loans.sumOf { loan -> loan.items.sumOf { it.quantity } }

            rows.addAll(
                buildHeaderRows(
                    reportTitle = "LAPORAN PEMINJAMAN & SIRKULASI ALAT LAB",
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = "Total Sesi Pinjam: ${loans.size} | Total Unit Dipinjam: $totalUnitsLoaned | Dilengkapi Foto Bukti: $withPhotoCount",
                    categoryLabel = categoryLabel,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No", "ID Peminjaman", "Ruang Lab", "Tanggal Pinjam", "Tenggat Pengembalian",
                        "Tanggal Dikembalikan", "Status Peminjaman", "Nama Peminjam", "Tipe Peminjam",
                        "Kelas", "Rincian Alat & Unit", "Total Unit", "Kondisi Saat Keluar",
                        "Kondisi Saat Kembali", "Petugas Pengesah", "Catatan", "Waktu Unggah Bukti", "Foto Bukti Peminjam"
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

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
                            XlsxExportWriter.CellValue.Text(l.loanDate?.toDate()?.let { dateOnlyFormat.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.dueDate?.toDate()?.let { dateOnlyFormat.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.returnedAt?.toDate()?.let { dateOnlyFormat.format(it) } ?: "-"),
                            XlsxExportWriter.CellValue.Text(l.loanStatus.displayName),
                            XlsxExportWriter.CellValue.Text(l.borrowerName),
                            XlsxExportWriter.CellValue.Text(l.borrowerTypeEnum.displayName),
                            XlsxExportWriter.CellValue.Text(l.borrowerClass.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.items.joinToString("\n") { "• ${it.assetName} (${it.quantity} unit)" }.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Number(l.items.sumOf { it.quantity }),
                            XlsxExportWriter.CellValue.Text(l.items.joinToString("\n") { "${it.assetName}: ${it.conditionOut}" }.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.items.joinToString("\n") { "${it.assetName}: ${it.conditionIn}" }.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.approvedByName.ifBlank { l.createdByName.ifBlank { "-" } }),
                            XlsxExportWriter.CellValue.Text(l.notes.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(l.proofPhotoCapturedAt.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(if (photoBytes != null) "" else "Tidak ada foto bukti")
                        ),
                        style = rowStyle
                    )
                )
            }

            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text("TOTAL KESELURUHAN"),
                        XlsxExportWriter.CellValue.Text("${loans.size} Transaksi"),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Number(totalUnitsLoaned),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""), XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text("$withPhotoCount foto terlampir")
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            val widths = listOf(6.0, 20.0, 16.0, 14.0, 16.0, 16.0, 16.0, 22.0, 14.0, 14.0, 30.0, 11.0, 22.0, 22.0, 18.0, 24.0, 20.0, 24.0)
            val file = writeXlsxFile(context, filename, "Peminjaman Alat", widths, rows, images)
            shareFile(context, file, "Laporan Peminjaman Alat Lab", generalInfo.schoolName, generalInfo.appTitle)
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor peminjaman alat", e)
            Result.failure(e)
        }
    }

    fun exportDamageReports(
        context: Context,
        reports: List<DamageReport>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab",
        categoryLabel: String? = null
    ): Result<File> {
        return try {
            val filename = buildExcelFilename("SIMLAB_LaporanKerusakan", categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = "LAPORAN KERUSAKAN & INVESTIGASI SARANA LAB",
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = "Total Laporan: ${reports.size}",
                    categoryLabel = categoryLabel,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No", "ID Laporan", "Ruang Lab", "Komponen / Sarana Bermasalah",
                        "Tingkat Urgensi (Severity)", "Status Penanganan", "Nama Pelapor",
                        "Tanggal Pelaporan", "Tindak Lanjut / Solusi", "Deskripsi Kerusakan"
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            reports.forEachIndexed { index, r ->
                val dateStr = r.createdAt?.toDate()?.let { shortDateFormat.format(it) } ?: "-"
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(r.id),
                            XlsxExportWriter.CellValue.Text(r.labName.ifBlank { r.labId }),
                            XlsxExportWriter.CellValue.Text(r.assetName.ifBlank { "Sarana Lab" }),
                            XlsxExportWriter.CellValue.Text(r.damageSeverity.displayName),
                            XlsxExportWriter.CellValue.Text(r.reportStatus.displayName),
                            XlsxExportWriter.CellValue.Text(r.reporterName),
                            XlsxExportWriter.CellValue.Text(dateStr),
                            XlsxExportWriter.CellValue.Text(r.actionTaken.ifBlank { "Belum ada tindakan" }),
                            XlsxExportWriter.CellValue.Text(r.description)
                        ),
                        style = rowStyle
                    )
                )
            }

            val widths = listOf(6.0, 20.0, 16.0, 26.0, 18.0, 16.0, 20.0, 18.0, 28.0, 34.0)
            val file = writeXlsxFile(context, filename, "Laporan Kerusakan", widths, rows)
            shareFile(context, file, "Laporan Kerusakan Lab", generalInfo.schoolName, generalInfo.appTitle)
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor laporan kerusakan", e)
            Result.failure(e)
        }
    }

    fun exportAuditLogsToExcel(
        context: Context,
        logs: List<AuditLog>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab",
        categoryLabel: String? = null
    ): Result<File> {
        return try {
            val filename = buildExcelFilename("SIMLAB_AuditTrail", categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = "REKAM JEJAK AKTIVITAS & AUDIT TRAIL LABORATORIUM",
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = "Total Log Aktivitas: ${logs.size}",
                    categoryLabel = categoryLabel,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No", "Waktu Kejadian", "Nama Aktor", "Peran (Role)",
                        "Aksi", "Tipe Entitas", "ID Entitas", "Lab Lokasi", "Rincian Perubahan"
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            logs.forEachIndexed { index, log ->
                val dateStr = log.createdAt?.toDate()?.let { humanDateFormat.format(it) } ?: "-"
                val rowStyle = if (index % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(index + 1),
                            XlsxExportWriter.CellValue.Text(dateStr),
                            XlsxExportWriter.CellValue.Text(log.actorName),
                            XlsxExportWriter.CellValue.Text(log.actorRole),
                            XlsxExportWriter.CellValue.Text(log.action),
                            XlsxExportWriter.CellValue.Text(log.entityType),
                            XlsxExportWriter.CellValue.Text(log.entityId),
                            XlsxExportWriter.CellValue.Text(log.labId.ifBlank { "Semua Lab" }),
                            XlsxExportWriter.CellValue.Text(log.details)
                        ),
                        style = rowStyle
                    )
                )
            }

            val widths = listOf(6.0, 28.0, 20.0, 14.0, 20.0, 16.0, 20.0, 14.0, 42.0)
            val file = writeXlsxFile(context, filename, "Audit Trail", widths, rows)
            shareFile(context, file, "Audit Trail Log ${generalInfo.appTitle.ifBlank { "SIMLAB" }}", generalInfo.schoolName, generalInfo.appTitle)
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor audit trail", e)
            Result.failure(e)
        }
    }

    fun exportSchedule(
        context: Context,
        bookings: List<LabBooking>,
        labFilter: String = "ALL",
        dayFilter: String = "Semua Hari",
        actorName: String = "Pengelola Lab",
        categoryLabel: String? = null
    ): Result<File> {
        return try {
            val filename = buildExcelFilename("SIMLAB_JadwalLab", categoryLabel)
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()
            rows.addAll(
                buildHeaderRows(
                    reportTitle = "JADWAL PEMAKAIAN LABORATORIUM ($dayFilter)",
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = "Total Jadwal: ${bookings.size}",
                    categoryLabel = categoryLabel,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No", "Tanggal", "Hari", "Jam Ke", "Waktu Jam",
                        "Ruang Lab", "Mata Pelajaran / Agenda", "Guru / Peminjam", "Kelas", "Tipe Jadwal", "Status"
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            bookings.forEachIndexed { index, b ->
                rows.add(buildScheduleRow(index, b))
            }

            val widths = listOf(6.0, 14.0, 12.0, 20.0, 26.0, 16.0, 30.0, 22.0, 16.0, 18.0, 16.0)
            val file = writeXlsxFile(context, filename, "Jadwal Lab", widths, rows)
            shareFile(context, file, "Jadwal Pemakaian Laboratorium ($dayFilter)", generalInfo.schoolName, generalInfo.appTitle)
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor jadwal", e)
            Result.failure(e)
        }
    }
}
