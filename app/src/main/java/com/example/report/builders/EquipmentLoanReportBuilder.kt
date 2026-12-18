package com.example.report.builders

import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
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

data class EquipmentLoanReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null,
    val majorName: String,
    val startDateIso: String = "",
    val endDateIso: String = "",
    val loans: List<EquipmentLoan>,
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object EquipmentLoanReportBuilder {

    fun buildDocNo(labCode: String?, printedAtMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "LOAN/$cleanCode/$ts"
    }

    fun buildFileName(labCode: String?, printedAtMs: Long, format: ReportFormat, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val date = IndonesianNumber.formatFileDate(printedAtMs, timeZoneId)
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Peminjaman_Alat_${cleanCode}_$date.$ext"
    }

    fun filterLoans(
        loans: List<EquipmentLoan>,
        lab: Lab?,
        startDateIso: String,
        endDateIso: String,
        timeZoneId: String
    ): List<EquipmentLoan> {
        return loans.filter { loan ->
            if (loan.isDummyData) return@filter false
            if (!OperationalReportScaffold.matchesLab(loan.labId, lab)) return@filter false
            val epoch = loan.loanDate?.toDate()?.time ?: loan.createdAt?.toDate()?.time ?: 0L
            OperationalReportScaffold.isEpochInIsoRange(epoch, startDateIso, endDateIso, timeZoneId)
        }.sortedByDescending { it.loanDate?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
    }

    fun buildBodyBlocks(input: EquipmentLoanReportInput): List<ReportBlock> {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val filtered = filterLoans(input.loans, input.lab, input.startDateIso, input.endDateIso, tz)
        val docNo = buildDocNo(input.lab?.code, input.printedAtMs, tz)
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val periodLabel = OperationalReportScaffold.formatPeriodLabel(input.startDateIso, input.endDateIso, tz)

        val borrowedCount = filtered.count { it.loanStatus == LoanStatus.BORROWED }
        val partialCount = filtered.count { it.loanStatus == LoanStatus.PARTIALLY_RETURNED }
        val overdueCount = filtered.count { it.loanStatus == LoanStatus.OVERDUE }
        val returnedCount = filtered.count { it.loanStatus == LoanStatus.RETURNED }
        val activeUnitsCount = filtered
            .filter {
                it.loanStatus == LoanStatus.BORROWED ||
                    it.loanStatus == LoanStatus.PARTIALLY_RETURNED ||
                    it.loanStatus == LoanStatus.OVERDUE
            }
            .sumOf { loan -> loan.items.sumOf { it.quantity.coerceAtLeast(0) } }

        val blocks = mutableListOf<ReportBlock>()
        blocks += ReportBlock.InfoGridBlock(
            colWidthsCm = listOf(4.2f, 8.8f, 4.2f, 8.5f),
            rows = listOf(
                InfoGridRow(
                    listOf(
                        InfoGridCell("Nomor Dokumen", docNo),
                        InfoGridCell("Periode Laporan", periodLabel)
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
                        InfoGridCell("Total Transaksi", "${filtered.size} transaksi peminjaman"),
                        InfoGridCell("Unit Aktif Dipinjam", "$activeUnitsCount unit (termasuk sebagian & terlambat)")
                    )
                )
            ),
            fontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        blocks += ReportBlock.SectionTitleBlock("A. RINGKASAN PEMINJAMAN ALAT", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(4.2f, 4.2f, 4.5f, 4.2f, 4.2f, 4.4f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("Total\nTransaksi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Dipinjam\nPenuh", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Sebagian\nKembali", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Terlambat", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Sudah\nKembali", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Unit Aktif\nDipinjam", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(filtered.size.toString(), bold = true, align = CellAlign.CENTER),
                        ReportCell.text(borrowedCount.toString(), align = CellAlign.CENTER),
                        ReportCell.text(partialCount.toString(), colorHex = ReportPalette.TEXT_AMBER, align = CellAlign.CENTER),
                        ReportCell.text(overdueCount.toString(), bold = overdueCount > 0, colorHex = if (overdueCount > 0) ReportPalette.TEXT_RED else ReportPalette.TEXT_DARK, align = CellAlign.CENTER),
                        ReportCell.text(returnedCount.toString(), colorHex = ReportPalette.TEXT_GREEN, align = CellAlign.CENTER),
                        ReportCell.text(activeUnitsCount.toString(), bold = true, align = CellAlign.CENTER)
                    ),
                    cantSplit = true
                )
            ),
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.30f)

        blocks += ReportBlock.SectionTitleBlock("B. RIWAYAT PEMINJAMAN ALAT LABORATORIUM", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val rows = if (filtered.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada transaksi peminjaman alat pada periode ini.",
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
            filtered.mapIndexed { idx, loan ->
                val statusEnum = loan.loanStatus
                val statusColor = when (statusEnum) {
                    LoanStatus.RETURNED -> ReportPalette.TEXT_GREEN
                    LoanStatus.OVERDUE -> ReportPalette.TEXT_RED
                    LoanStatus.PARTIALLY_RETURNED -> ReportPalette.TEXT_AMBER
                    LoanStatus.BORROWED -> ReportPalette.TEXT_DARK
                }
                val loanDateStr = loan.loanDate?.toDate()?.time?.let { IndonesianNumber.formatTanggalPendek(it, tz) } ?: "-"
                val dueDateStr = loan.dueDate?.toDate()?.time?.let { IndonesianNumber.formatTanggalPendek(it, tz) } ?: "-"
                val returnStr = loan.returnedAt?.toDate()?.time?.let { IndonesianNumber.formatTanggalPendek(it, tz) } ?: "-"
                val borrowerCell = ReportCell(
                    paragraphs = listOf(
                        CellParagraph.plain(loan.borrowerName.ifBlank { "-" }, bold = true, fontSizePt = 9.0f),
                        CellParagraph.plain(
                            "${loan.borrowerTypeEnum.displayName}${if (loan.borrowerClass.isNotBlank()) " • ${loan.borrowerClass}" else ""}",
                            colorHex = ReportPalette.TEXT_MUTED,
                            fontSizePt = 8.0f
                        )
                    )
                )
                val itemsText = loan.items.joinToString("\n") { "• ${it.assetName} (${it.quantity} unit)" }.ifBlank { "-" }
                val actorText = buildString {
                    val approver = loan.approvedByName.ifBlank { loan.createdByName }.trim()
                    if (approver.isNotBlank()) append("Petugas: $approver")
                    if (loan.notes.isNotBlank()) {
                        if (isNotEmpty()) append("\n")
                        append(loan.notes.trim())
                    }
                    if (isEmpty()) append("-")
                }
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        borrowerCell,
                        ReportCell.text(loan.labId.ifBlank { "-" }, align = CellAlign.CENTER),
                        ReportCell.text(itemsText, align = CellAlign.LEFT),
                        ReportCell.text("Pinjam: $loanDateStr\nTenggat: $dueDateStr", align = CellAlign.CENTER),
                        ReportCell.text(returnStr, align = CellAlign.CENTER),
                        ReportCell.text("${statusEnum.displayName}\n$actorText", colorHex = statusColor, align = CellAlign.LEFT)
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 4.3f, 2.2f, 6.4f, 3.8f, 2.7f, 5.3f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Peminjam / Kelas", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Alat yang Dipinjam", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Pinjam & Tenggat", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tgl Kembali", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Status & Catatan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = rows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        return blocks
    }

    fun build(input: EquipmentLoanReportInput): ReportDocument {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val docNo = buildDocNo(input.lab?.code, input.printedAtMs, tz)
        val periodLabel = OperationalReportScaffold.formatPeriodLabel(input.startDateIso, input.endDateIso, tz)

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
            title = "LAPORAN PEMINJAMAN ALAT LABORATORIUM",
            subtitle = periodLabel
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
