package com.example.report.builders

import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.ShiftPeriod
import com.example.data.repository.governance.SystemGeneralInfo
import java.util.Locale
import com.example.report.shared.CellAlign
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

data class ShiftLogbookReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null,
    val majorName: String,
    val startDateIso: String = "",
    val endDateIso: String = "",
    val logs: List<LabShiftLog>,
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object ShiftLogbookReportBuilder {

    fun buildDocNo(labCode: String?, printedAtMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "SHIFT/$cleanCode/$ts"
    }

    fun buildFileName(labCode: String?, printedAtMs: Long, format: ReportFormat, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val date = IndonesianNumber.formatFileDate(printedAtMs, timeZoneId)
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Logbook_Shift_${cleanCode}_$date.$ext"
    }

    fun filterLogs(
        logs: List<LabShiftLog>,
        lab: Lab?,
        startDateIso: String,
        endDateIso: String,
        timeZoneId: String
    ): List<LabShiftLog> {
        val cleanStart = startDateIso.trim()
        val cleanEnd = endDateIso.trim()
        return logs.filter { log ->
            if (!OperationalReportScaffold.matchesLab(log.labId, lab)) return@filter false
            val iso = log.dateString.trim().ifBlank {
                log.createdAt?.toDate()?.time?.let { OperationalReportScaffold.toIsoDate(it, timeZoneId) }.orEmpty()
            }
            if (cleanStart.isBlank() && cleanEnd.isBlank()) true
            else if (iso.isBlank()) false
            else (cleanStart.isBlank() || iso >= cleanStart) && (cleanEnd.isBlank() || iso <= cleanEnd)
        }.sortedWith(
            compareByDescending<LabShiftLog> { it.dateString }
                .thenByDescending { it.createdAt?.toDate()?.time ?: 0L }
        )
    }

    fun buildBodyBlocks(input: ShiftLogbookReportInput): List<ReportBlock> {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val filtered = filterLogs(input.logs, input.lab, input.startDateIso, input.endDateIso, tz)
        val docNo = buildDocNo(input.lab?.code, input.printedAtMs, tz)
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val periodLabel = OperationalReportScaffold.formatPeriodLabel(input.startDateIso, input.endDateIso, tz)

        val passedAllCount = filtered.count { it.allChecksPassed }
        val issuesCount = (filtered.size - passedAllCount).coerceAtLeast(0)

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
                        InfoGridCell("Total Catatan Shift", "${filtered.size} entri"),
                        InfoGridCell("Kepatuhan Checklist", "$passedAllCount sesuai • $issuesCount ada kendala")
                    )
                )
            ),
            fontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        blocks += ReportBlock.SectionTitleBlock("A. RINGKASAN KENDALA FASILITAS SHIFT", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(3.8f, 3.8f, 3.8f, 3.6f, 3.6f, 3.5f, 3.6f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("Total\nShift", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lolos\nSemua", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kendala\nListrik", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kendala\nJaringan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kendala\nAC", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kendala\nKebersihan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kendala\nKunci", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(filtered.size.toString(), bold = true, align = CellAlign.CENTER),
                        ReportCell.text(passedAllCount.toString(), colorHex = ReportPalette.TEXT_GREEN, align = CellAlign.CENTER),
                        ReportCell.text(filtered.count { !it.powerOk }.toString(), align = CellAlign.CENTER),
                        ReportCell.text(filtered.count { !it.networkOk }.toString(), align = CellAlign.CENTER),
                        ReportCell.text(filtered.count { !it.acOk }.toString(), align = CellAlign.CENTER),
                        ReportCell.text(filtered.count { !it.cleanlinessOk }.toString(), align = CellAlign.CENTER),
                        ReportCell.text(filtered.count { !it.securityLockOk }.toString(), align = CellAlign.CENTER)
                    ),
                    cantSplit = true
                )
            ),
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.30f)

        blocks += ReportBlock.SectionTitleBlock("B. LOGBOOK KONTROL SHIFT & SERAH TERIMA", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val rows = if (filtered.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada entri logbook shift pada periode ini.",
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
            filtered.mapIndexed { idx, log ->
                val shiftLabel = when (log.shiftEnum) {
                    ShiftPeriod.MORNING -> "Pagi"
                    ShiftPeriod.AFTERNOON -> "Siang"
                    ShiftPeriod.EVENING -> "Sore/Malam"
                }
                val dateDisp = OperationalReportScaffold.formatIsoLong(log.dateString, tz)
                val failedChecks = buildList {
                    if (!log.powerOk) add("Listrik")
                    if (!log.networkOk) add("Jaringan")
                    if (!log.acOk) add("AC")
                    if (!log.cleanlinessOk) add("Kebersihan")
                    if (!log.securityLockOk) add("Kunci")
                }
                val checkText = if (failedChecks.isEmpty()) {
                    "5/5 OK"
                } else {
                    "${log.passedChecklistCount}/5\nKendala: ${failedChecks.joinToString(", ")}"
                }
                val checkColor = if (failedChecks.isEmpty()) ReportPalette.TEXT_GREEN else ReportPalette.TEXT_RED
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        ReportCell.text("$dateDisp\nShift $shiftLabel", align = CellAlign.CENTER),
                        ReportCell.text(log.labId.ifBlank { "-" }, align = CellAlign.CENTER),
                        ReportCell.text(checkText, bold = true, colorHex = checkColor, align = CellAlign.LEFT),
                        ReportCell.text(log.summaryNotes.trim().ifBlank { "-" }, align = CellAlign.LEFT),
                        ReportCell.text(log.handoverNotes.trim().ifBlank { "-" }, align = CellAlign.LEFT),
                        ReportCell.text(log.createdByName.trim().ifBlank { "-" }, align = CellAlign.LEFT)
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 3.1f, 2.0f, 4.0f, 6.2f, 5.8f, 3.6f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tanggal & Shift", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Checklist Fasilitas", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Ringkasan Shift", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Serah Terima", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Petugas", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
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

    fun build(input: ShiftLogbookReportInput): ReportDocument {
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
            title = "LAPORAN LOGBOOK SHIFT & KESIAPAN LABORATORIUM",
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
