package com.example.report.builders

import com.example.data.model.shared.Lab
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.MaintenanceType
import com.example.data.repository.governance.SystemGeneralInfo
import java.util.Locale
import com.example.report.shared.CellAlign
import com.example.report.shared.CellParagraph
import com.example.report.shared.IndonesianNumber
import com.example.report.shared.InfoGridCell
import com.example.report.shared.InfoGridRow
import com.example.report.shared.Margins
import com.example.report.shared.OperationalReportScaffold
import com.example.report.shared.Orientation
import com.example.report.shared.ReportBlock
import com.example.report.shared.ReportCell
import com.example.report.shared.ReportDocument
import com.example.report.shared.ReportFormat
import com.example.report.shared.ReportPalette
import com.example.report.shared.ResolvedSigner
import com.example.report.shared.SignerOptions
import com.example.report.shared.TableRow
import com.example.report.shared.defaultSignerOptions

data class MaintenanceMonthlyReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null,
    val majorName: String,
    val month1To12: Int,
    val year: Int,
    val tasks: List<MaintenanceTask>,
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object MaintenanceMonthlyReportBuilder {

    fun buildDocNo(
        labCode: String?,
        month1To12: Int,
        year: Int,
        printedAtMs: Long,
        timeZoneId: String = "Asia/Jakarta"
    ): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val periodTag = "${year.coerceIn(2000, 2100)}${month1To12.coerceIn(1, 12).toString().padStart(2, '0')}"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "MNT/$cleanCode/$periodTag-$ts"
    }

    fun buildFileName(
        labCode: String?,
        month1To12: Int,
        year: Int,
        format: ReportFormat
    ): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val periodTag = "${year.coerceIn(2000, 2100)}_${month1To12.coerceIn(1, 12).toString().padStart(2, '0')}"
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Perawatan_${cleanCode}_${periodTag}.$ext"
    }

    fun filterTasksForMonth(
        tasks: List<MaintenanceTask>,
        lab: Lab?,
        month1To12: Int,
        year: Int,
        timeZoneId: String
    ): List<MaintenanceTask> {
        val (monthStartMs, monthEndMs) = OperationalReportScaffold.monthBoundsMs(month1To12, year, timeZoneId)
        return tasks.filter { task ->
            if (!OperationalReportScaffold.matchesLab(task.labId, lab)) return@filter false
            val baseStatus = MaintenanceStatus.fromCode(task.status)
            when (baseStatus) {
                MaintenanceStatus.COMPLETED -> {
                    val refMs = if (task.completedAtMs > 0L) task.completedAtMs else task.scheduledAtMs
                    refMs in monthStartMs..monthEndMs
                }
                MaintenanceStatus.CANCELLED -> {
                    task.scheduledAtMs in monthStartMs..monthEndMs
                }
                MaintenanceStatus.SCHEDULED, MaintenanceStatus.OVERDUE -> {
                    // Scheduled during the month OR still open/overdue before end of the selected month
                    task.scheduledAtMs in monthStartMs..monthEndMs ||
                        (task.scheduledAtMs in 1L until monthStartMs)
                }
            }
        }.sortedWith(
            compareBy<MaintenanceTask>(
                { it.effectiveStatus(monthEndMs) != MaintenanceStatus.COMPLETED },
                { it.scheduledAtMs },
                { it.labId }
            )
        )
    }

    fun buildBodyBlocks(input: MaintenanceMonthlyReportInput): List<ReportBlock> {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val (_, monthEndMs) = OperationalReportScaffold.monthBoundsMs(input.month1To12, input.year, tz)
        val periodLabel = "${OperationalReportScaffold.monthNameId(input.month1To12)} ${input.year}"
        val scopedTasks = filterTasksForMonth(input.tasks, input.lab, input.month1To12, input.year, tz)

        val completedCount = scopedTasks.count { it.effectiveStatus(monthEndMs) == MaintenanceStatus.COMPLETED }
        val scheduledCount = scopedTasks.count { it.effectiveStatus(monthEndMs) == MaintenanceStatus.SCHEDULED }
        val overdueCount = scopedTasks.count { it.effectiveStatus(monthEndMs) == MaintenanceStatus.OVERDUE }
        val cancelledCount = scopedTasks.count { it.effectiveStatus(monthEndMs) == MaintenanceStatus.CANCELLED }

        val blocks = mutableListOf<ReportBlock>()
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val docNo = buildDocNo(input.lab?.code, input.month1To12, input.year, input.printedAtMs, tz)

        blocks += ReportBlock.InfoGridBlock(
            colWidthsCm = listOf(4.2f, 8.8f, 4.2f, 8.5f),
            rows = listOf(
                InfoGridRow(
                    listOf(
                        InfoGridCell("Nomor Dokumen", docNo),
                        InfoGridCell("Bulan / Tahun", periodLabel)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Laboratorium", OperationalReportScaffold.labScopeLabel(input.lab)),
                        InfoGridCell("Program Keahlian", majorDisplay)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell(
                            "Tahun Ajaran",
                            "${input.generalInfo.academicYear.ifBlank { "-" }} (${input.generalInfo.semester.ifBlank { "-" }})"
                        ),
                        InfoGridCell("Ringkasan Tugas", "${scopedTasks.size} tugas (${completedCount} selesai, ${overdueCount} lewat jadwal)")
                    )
                )
            ),
            fontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        // Section A: Recap by Status & Type
        blocks += ReportBlock.SectionTitleBlock("A. REKAPITULASI PERAWATAN BULANAN", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val recapRows = listOf(
            TableRow(
                cells = listOf(
                    ReportCell.text(scopedTasks.size.toString(), bold = true, align = CellAlign.CENTER),
                    ReportCell.text(completedCount.toString(), bold = true, colorHex = ReportPalette.TEXT_GREEN, align = CellAlign.CENTER),
                    ReportCell.text(scheduledCount.toString(), align = CellAlign.CENTER),
                    ReportCell.text(overdueCount.toString(), bold = overdueCount > 0, colorHex = if (overdueCount > 0) ReportPalette.TEXT_RED else ReportPalette.TEXT_DARK, align = CellAlign.CENTER),
                    ReportCell.text(cancelledCount.toString(), colorHex = ReportPalette.TEXT_MUTED, align = CellAlign.CENTER),
                    ReportCell.text(scopedTasks.count { it.typeEnum == MaintenanceType.PREVENTIVE }.toString(), align = CellAlign.CENTER),
                    ReportCell.text(scopedTasks.count { it.typeEnum == MaintenanceType.CALIBRATION }.toString(), align = CellAlign.CENTER),
                    ReportCell.text(scopedTasks.count { it.typeEnum == MaintenanceType.CLEANING }.toString(), align = CellAlign.CENTER),
                    ReportCell.text(scopedTasks.count { it.typeEnum == MaintenanceType.REPAIR_CHECK }.toString(), align = CellAlign.CENTER)
                ),
                cantSplit = true
            )
        )
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(2.6f, 2.6f, 2.7f, 2.9f, 2.7f, 3.1f, 2.9f, 3.1f, 3.1f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("Total\nTugas", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Selesai", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Terjadwal", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lewat\nJadwal", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Dibatalkan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Perawatan\nRutin", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kalibrasi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Pembersihan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Cek\nKerusakan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = recapRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.30f)

        // Section B: Detailed Monthly Maintenance Log
        blocks += ReportBlock.SectionTitleBlock("B. DAFTAR KEGIATAN & CATATAN TEKNISI ($periodLabel)", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val detailRows = if (scopedTasks.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada catatan perawatan pada bulan $periodLabel.",
                            italic = true,
                            colorHex = ReportPalette.TEXT_MUTED,
                            align = CellAlign.CENTER,
                            colSpan = 7
                        )
                    ),
                    cantSplit = true
                )
            )
        } else {
            scopedTasks.mapIndexed { idx, task ->
                val effStatus = task.effectiveStatus(monthEndMs)
                val statusColor = when (effStatus) {
                    MaintenanceStatus.COMPLETED -> ReportPalette.TEXT_GREEN
                    MaintenanceStatus.OVERDUE -> ReportPalette.TEXT_RED
                    MaintenanceStatus.SCHEDULED -> ReportPalette.TEXT_AMBER
                    MaintenanceStatus.CANCELLED -> ReportPalette.TEXT_MUTED
                }
                val scheduledStr = if (task.scheduledAtMs > 0L) {
                    IndonesianNumber.formatTanggalPendek(task.scheduledAtMs, tz)
                } else "-"
                val completedStr = if (task.completedAtMs > 0L) {
                    IndonesianNumber.formatTanggalPendek(task.completedAtMs, tz)
                } else "-"
                val targetCell = ReportCell(
                    paragraphs = listOf(
                        CellParagraph.plain(
                            text = "${task.labId.ifBlank { "-" }} • ${task.scopeSummary()}",
                            bold = true,
                            fontSizePt = 9.0f
                        ),
                        CellParagraph.plain(
                            text = task.assetCode.trim().ifBlank { task.scope.shortName },
                            colorHex = ReportPalette.TEXT_MUTED,
                            fontSizePt = 8.0f
                        )
                    )
                )
                val titleCell = ReportCell(
                    paragraphs = listOf(
                        CellParagraph.plain(
                            text = task.title.trim().ifBlank { "-" },
                            fontSizePt = 9.0f
                        ),
                        CellParagraph.plain(
                            text = task.typeEnum.displayName,
                            colorHex = ReportPalette.TEXT_MUTED,
                            fontSizePt = 8.0f
                        )
                    )
                )
                val techNoteText = buildString {
                    val actor = task.completedByName.ifBlank { task.createdByName }.trim()
                    if (actor.isNotBlank()) append("Petugas: $actor")
                    val note = task.technicianNotes.trim()
                    if (note.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append(note)
                    } else if (isEmpty()) {
                        append("-")
                    }
                }
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        targetCell,
                        titleCell,
                        ReportCell.text(scheduledStr, align = CellAlign.CENTER),
                        ReportCell.text(completedStr, align = CellAlign.CENTER),
                        ReportCell.text(effStatus.displayName, bold = true, colorHex = statusColor, align = CellAlign.CENTER),
                        ReportCell.text(techNoteText, align = CellAlign.LEFT)
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 5.2f, 5.0f, 2.6f, 2.6f, 2.5f, 6.8f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab & Target Aset / Unit", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kegiatan & Jenis", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tgl Jadwal", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tgl Selesai", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Status", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Petugas & Catatan Teknisi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = detailRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        return blocks
    }

    fun build(input: MaintenanceMonthlyReportInput): ReportDocument {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val docNo = buildDocNo(input.lab?.code, input.month1To12, input.year, input.printedAtMs, tz)
        val periodLabel = "${OperationalReportScaffold.monthNameId(input.month1To12).uppercase(Locale.ROOT)} ${input.year}"

        val images = OperationalReportScaffold.buildImagesMap(
            schoolLogoBytes = input.schoolLogoBytes,
            majorLogoBytes = input.majorLogoBytes,
            verificationCode = input.verificationCode,
            verificationQrBytes = input.verificationQrBytes,
            resolvedSigners = input.resolvedSigners
        )
        val blocks = mutableListOf<ReportBlock>()
        blocks += OperationalReportScaffold.buildKopBlock(input.generalInfo, majorDisplay, images)
        blocks += ReportBlock.SpacerBlock(0.22f)
        blocks += ReportBlock.TitleBlock(
            title = "LAPORAN BULANAN PERAWATAN & PEMELIHARAAN LABORATORIUM",
            subtitle = "PERIODE $periodLabel"
        )
        blocks += ReportBlock.SpacerBlock(0.22f)
        blocks += buildBodyBlocks(input)

        val footerLeft = OperationalReportScaffold.appendSignatureAndVerification(
            blocks = blocks,
            generalInfo = input.generalInfo,
            resolvedSigners = input.resolvedSigners,
            printedAtMs = input.printedAtMs,
            printedByName = input.printedByName,
            docNo = docNo,
            verificationCode = input.verificationCode,
            images = images
        )

        return ReportDocument(
            orientation = Orientation.LANDSCAPE,
            marginsCm = Margins(topCm = 2.0f, bottomCm = 1.9f, leftCm = 2.0f, rightCm = 2.0f),
            blocks = blocks,
            footerLeft = footerLeft,
            images = images
        )
    }
}
