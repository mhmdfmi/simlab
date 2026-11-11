package com.example.util

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.Asset
import com.example.data.model.DamageReport
import com.example.data.model.EquipmentLoan
import com.example.data.model.LabBooking
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ExcelExportHelper {

    private val fileDateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale("id", "ID"))
    private val humanDateFormat = SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm 'WIB'", Locale("id", "ID"))
    private val shortDateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID"))
    private val dateOnlyFormat = SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID"))

    private fun escapeCsv(value: Any?): String {
        if (value == null) return "\"\""
        val str = value.toString().replace("\"", "\"\"")
        return "\"$str\""
    }

    private fun getHeaderBlock(
        reportTitle: String,
        labFilter: String,
        actorName: String
    ): String {
        val now = humanDateFormat.format(Date())
        val labStr = if (labFilter.isBlank() || labFilter == "ALL") "Seluruh Laboratorium TKJ & TIK" else "Laboratorium $labFilter"
        return buildString {
            append(escapeCsv("SISTEM INFORMASI MANAJEMEN LABORATORIUM TKJ (SIMLAB TKJ)")).append("\n")
            append(escapeCsv("SMK MUHAMMADIYAH 2 CILEUNGSI")).append("\n")
            append(escapeCsv("DOKUMEN RESMI LAPORAN: $reportTitle")).append("\n")
            append(escapeCsv("Cakupan Lab: $labStr")).append("\n")
            append(escapeCsv("Waktu Ekspor: $now")).append("\n")
            append(escapeCsv("Dicetak Oleh: $actorName")).append("\n")
            append("\n") // Blank row before table
        }
    }

    private fun shareFile(context: Context, file: File, subject: String) {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri = FileProvider.getUriForFile(context, authority, file)

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, "$subject - SIMLAB TKJ SMK Muhammadiyah 2 Cileungsi")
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

    private fun writeCsvFile(context: Context, filename: String, content: String): File {
        val dir = File(context.cacheDir, "reports").apply { if (!exists()) mkdirs() }
        val file = File(dir, filename)

        FileOutputStream(file).use { fos ->
            // Write UTF-8 BOM so Microsoft Excel renders correctly without text-to-columns
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.write(content)
                writer.flush()
            }
        }
        return file
    }

    /**
     * Export Inventory Assets to CSV/Excel
     */
    fun exportInventory(
        context: Context,
        assets: List<Asset>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab"
    ): Result<File> {
        return try {
            val filename = "SIMLAB_Inventaris_${fileDateFormat.format(Date())}.csv"
            val csv = buildString {
                append(getHeaderBlock("LAPORAN INVENTARIS & SARANA LABORATORIUM", labFilter, actorName))

                // Table Header
                append(
                    listOf(
                        "No",
                        "Kode Aset",
                        "Nama Barang",
                        "Merk",
                        "Model / Tipe",
                        "Lab Lokasi",
                        "Kategori",
                        "Kondisi Fisik",
                        "Status Operasional",
                        "Total Stok",
                        "Stok Tersedia",
                        "Catatan Pemeliharaan"
                    ).joinToString(",") { escapeCsv(it) }
                ).append("\n")

                // Table Rows
                assets.forEachIndexed { index, a ->
                    append(
                        listOf(
                            (index + 1).toString(),
                            a.code,
                            a.name,
                            a.brand,
                            a.model,
                            a.labId,
                            a.categoryName.ifBlank { "Alat Lab" },
                            a.assetCondition.displayName,
                            a.assetStatus.displayName,
                            a.totalStock.toString(),
                            a.availableStock.toString(),
                            a.notes
                        ).joinToString(",") { escapeCsv(it) }
                    ).append("\n")
                }
            }

            val file = writeCsvFile(context, filename, csv)
            shareFile(context, file, "Laporan Inventaris Aset Lab")
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor inventaris", e)
            Result.failure(e)
        }
    }

    /**
     * Export Lab Bookings to CSV/Excel
     */
    fun exportLabBookings(
        context: Context,
        bookings: List<LabBooking>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab"
    ): Result<File> {
        return try {
            val filename = "SIMLAB_PeminjamanLab_${fileDateFormat.format(Date())}.csv"
            val csv = buildString {
                append(getHeaderBlock("LAPORAN PEMAKAIAN & PEMINJAMAN RUANGAN LAB", labFilter, actorName))

                // Table Header
                append(
                    listOf(
                        "No",
                        "Kode Booking",
                        "Ruang Lab",
                        "Tanggal & Jam Mulai",
                        "Jam Selesai",
                        "Status Pengajuan",
                        "Tipe Peminjam",
                        "Nama Peminjam",
                        "Kelas / Jurusan",
                        "Tujuan / Keperluan",
                        "Disetujui Oleh",
                        "Dicatat Oleh",
                        "Catatan Penolakan / Alasan"
                    ).joinToString(",") { escapeCsv(it) }
                ).append("\n")

                // Table Rows
                bookings.forEachIndexed { index, b ->
                    val startStr = b.startTime?.toDate()?.let { shortDateFormat.format(it) } ?: "-"
                    val endStr = b.endTime?.toDate()?.let { shortDateFormat.format(it) } ?: "-"
                    append(
                        listOf(
                            (index + 1).toString(),
                            b.id,
                            b.labName.ifBlank { b.labId },
                            startStr,
                            endStr,
                            b.bookingStatus.displayName,
                            b.borrowerTypeEnum.displayName,
                            b.borrowerName,
                            b.borrowerClass,
                            b.purpose,
                            b.decidedByName.ifBlank { "-" },
                            b.createdByName.ifBlank { "-" },
                            b.rejectionReason.ifBlank { "-" }
                        ).joinToString(",") { escapeCsv(it) }
                    ).append("\n")
                }
            }

            val file = writeCsvFile(context, filename, csv)
            shareFile(context, file, "Laporan Peminjaman Ruang Lab")
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor peminjaman lab", e)
            Result.failure(e)
        }
    }

    /**
     * Export Equipment Loans to CSV/Excel
     */
    fun exportEquipmentLoans(
        context: Context,
        loans: List<EquipmentLoan>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab"
    ): Result<File> {
        return try {
            val filename = "SIMLAB_PeminjamanAlat_${fileDateFormat.format(Date())}.csv"
            val csv = buildString {
                append(getHeaderBlock("LAPORAN PEMINJAMAN & SIRKULASI ALAT LAB", labFilter, actorName))

                // Table Header
                append(
                    listOf(
                        "No",
                        "ID Peminjaman",
                        "Ruang Lab",
                        "Tanggal Pinjam",
                        "Tenggat Pengembalian",
                        "Tanggal Dikembalikan",
                        "Status Peminjaman",
                        "Nama Peminjam",
                        "Tipe Peminjam",
                        "Kelas",
                        "Rincian Alat & Unit",
                        "Kondisi Saat Keluar",
                        "Kondisi Saat Kembali",
                        "Petugas Pengesah",
                        "Catatan"
                    ).joinToString(",") { escapeCsv(it) }
                ).append("\n")

                // Table Rows
                loans.forEachIndexed { index, l ->
                    val loanDateStr = l.loanDate?.toDate()?.let { dateOnlyFormat.format(it) } ?: "-"
                    val dueDateStr = l.dueDate?.toDate()?.let { dateOnlyFormat.format(it) } ?: "-"
                    val returnedStr = l.returnedAt?.toDate()?.let { dateOnlyFormat.format(it) } ?: "-"

                    val itemsDetail = l.items.joinToString("; ") { "${it.assetName} (${it.quantity}x)" }
                    val conditionOutDetail = l.items.joinToString("; ") { "${it.assetName}: ${it.conditionOut}" }
                    val conditionInDetail = l.items.joinToString("; ") { "${it.assetName}: ${it.conditionIn}" }

                    append(
                        listOf(
                            (index + 1).toString(),
                            l.id,
                            l.labName.ifBlank { l.labId },
                            loanDateStr,
                            dueDateStr,
                            returnedStr,
                            l.loanStatus.displayName,
                            l.borrowerName,
                            l.borrowerTypeEnum.displayName,
                            l.borrowerClass,
                            itemsDetail,
                            conditionOutDetail,
                            conditionInDetail,
                            l.approvedByName.ifBlank { "-" },
                            l.notes
                        ).joinToString(",") { escapeCsv(it) }
                    ).append("\n")
                }
            }

            val file = writeCsvFile(context, filename, csv)
            shareFile(context, file, "Laporan Peminjaman Alat Lab")
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor peminjaman alat", e)
            Result.failure(e)
        }
    }

    /**
     * Export Damage Reports to CSV/Excel
     */
    fun exportDamageReports(
        context: Context,
        reports: List<DamageReport>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab"
    ): Result<File> {
        return try {
            val filename = "SIMLAB_LaporanKerusakan_${fileDateFormat.format(Date())}.csv"
            val csv = buildString {
                append(getHeaderBlock("LAPORAN KERUSAKAN & INVESTIGASI SARANA LAB", labFilter, actorName))

                // Table Header
                append(
                    listOf(
                        "No",
                        "ID Laporan",
                        "Ruang Lab",
                        "Komponen / Sarana Bermasalah",
                        "Tingkat Urgensi (Severity)",
                        "Status Penanganan",
                        "Nama Pelapor",
                        "Tanggal Pelaporan",
                        "Tindak Lanjut / Solusi",
                        "Deskripsi Kerusakan"
                    ).joinToString(",") { escapeCsv(it) }
                ).append("\n")

                // Table Rows
                reports.forEachIndexed { index, r ->
                    val dateStr = r.createdAt?.toDate()?.let { shortDateFormat.format(it) } ?: "-"
                    append(
                        listOf(
                            (index + 1).toString(),
                            r.id,
                            r.labName.ifBlank { r.labId },
                            r.assetName.ifBlank { "Sarana Lab" },
                            r.damageSeverity.displayName,
                            r.reportStatus.displayName,
                            r.reporterName,
                            dateStr,
                            r.actionTaken.ifBlank { "Belum ada tindakan" },
                            r.description
                        ).joinToString(",") { escapeCsv(it) }
                    ).append("\n")
                }
            }

            val file = writeCsvFile(context, filename, csv)
            shareFile(context, file, "Laporan Kerusakan Lab")
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor laporan kerusakan", e)
            Result.failure(e)
        }
    }

    /**
     * Export Schedule to CSV/Excel
     */
    fun exportScheduleToExcel(
        context: Context,
        bookings: List<LabBooking>,
        dateLabel: String = "",
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab"
    ): Result<File> {
        return try {
            val filename = "SIMLAB_JadwalLab_${fileDateFormat.format(Date())}.csv"
            val csv = buildString {
                append(getHeaderBlock("JADWAL PEMAKAIAN & PRAKTIKUM LABORATORIUM (${dateLabel.ifBlank { "Semua Jadwal Aktif" }})", labFilter, actorName))

                // Table Header
                append(
                    listOf(
                        "No",
                        "Kode Booking",
                        "Ruang Lab",
                        "Jam Mulai",
                        "Jam Selesai",
                        "Materi / Keperluan",
                        "Guru / Penanggung Jawab",
                        "Kelas",
                        "Status Pemakaian",
                        "Disetujui Oleh"
                    ).joinToString(",") { escapeCsv(it) }
                ).append("\n")

                // Table Rows
                bookings.forEachIndexed { index, b ->
                    val startStr = b.startTime?.toDate()?.let { shortDateFormat.format(it) } ?: "-"
                    val endStr = b.endTime?.toDate()?.let { shortDateFormat.format(it) } ?: "-"
                    append(
                        listOf(
                            (index + 1).toString(),
                            b.id,
                            b.labName.ifBlank { b.labId },
                            startStr,
                            endStr,
                            b.purpose,
                            b.borrowerName,
                            b.borrowerClass,
                            b.bookingStatus.displayName,
                            b.decidedByName.ifBlank { "-" }
                        ).joinToString(",") { escapeCsv(it) }
                    ).append("\n")
                }
            }

            val file = writeCsvFile(context, filename, csv)
            shareFile(context, file, "Jadwal Pemakaian Laboratorium")
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor jadwal lab", e)
            Result.failure(e)
        }
    }

    /**
     * Export Audit Trail Logs to CSV/Excel
     */
    fun exportAuditLogsToExcel(
        context: Context,
        logs: List<com.example.data.model.AuditLog>,
        labFilter: String = "ALL",
        actorName: String = "Pengelola Lab"
    ): Result<File> {
        return try {
            val filename = "SIMLAB_AuditTrail_${fileDateFormat.format(Date())}.csv"
            val csv = buildString {
                append(getHeaderBlock("REKAM JEJAK AKTIVITAS & AUDIT TRAIL LABORATORIUM", labFilter, actorName))

                // Table Header
                append(
                    listOf(
                        "No",
                        "Waktu Kejadian",
                        "Nama Aktor",
                        "Peran (Role)",
                        "Aksi",
                        "Tipe Entitas",
                        "ID Entitas",
                        "Lab Lokasi",
                        "Rincian Perubahan"
                    ).joinToString(",") { escapeCsv(it) }
                ).append("\n")

                // Table Rows
                logs.forEachIndexed { index, log ->
                    val dateStr = log.createdAt?.toDate()?.let { humanDateFormat.format(it) } ?: "-"
                    append(
                        listOf(
                            (index + 1).toString(),
                            dateStr,
                            log.actorName,
                            log.actorRole,
                            log.action,
                            log.entityType,
                            log.entityId,
                            log.labId.ifBlank { "Semua Lab" },
                            log.details
                        ).joinToString(",") { escapeCsv(it) }
                    ).append("\n")
                }
            }

            val file = writeCsvFile(context, filename, csv)
            shareFile(context, file, "Audit Trail Log SIMLAB")
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Gagal ekspor audit trail", e)
            Result.failure(e)
        }
    }
}
