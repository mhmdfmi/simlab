package com.example.report.builders

import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.shared.Lab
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

data class DamageReportOfficialInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null,
    val majorName: String,
    val startDateIso: String = "",
    val endDateIso: String = "",
    val reports: List<DamageReport>,
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object DamageReportOfficialBuilder {

    fun buildDocNo(labCode: String?, printedAtMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "DMG/$cleanCode/$ts"
    }

    fun buildFileName(labCode: String?, printedAtMs: Long, format: ReportFormat, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val date = IndonesianNumber.formatFileDate(printedAtMs, timeZoneId)
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Kerusakan_${cleanCode}_$date.$ext"
    }

    fun filterReports(
        reports: List<DamageReport>,
        lab: Lab?,
        startDateIso: String,
        endDateIso: String,
        timeZoneId: String
    ): List<DamageReport> {
        return reports.filter { r ->
            if (r.isDummyData) return@filter false
            if (!OperationalReportScaffold.matchesLab(r.labId, lab)) return@filter false
            val epoch = r.createdAt?.toDate()?.time ?: r.updatedAt?.toDate()?.time ?: 0L
            OperationalReportScaffold.isEpochInIsoRange(epoch, startDateIso, endDateIso, timeZoneId)
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun buildBodyBlocks(input: DamageReportOfficialInput): List<ReportBlock> {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val filtered = filterReports(input.reports, input.lab, input.startDateIso, input.endDateIso, tz)
        val docNo = buildDocNo(input.lab?.code, input.printedAtMs, tz)
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val periodLabel = OperationalReportScaffold.formatPeriodLabel(input.startDateIso, input.endDateIso, tz)

        val pending = filtered.count { it.reportStatus == DamageReportStatus.PENDING }
        val verified = filtered.count { it.reportStatus == DamageReportStatus.VERIFIED }
        val inRepair = filtered.count { it.reportStatus == DamageReportStatus.IN_REPAIR }
        val resolved = filtered.count { it.reportStatus == DamageReportStatus.RESOLVED }
        val rejected = filtered.count { it.reportStatus == DamageReportStatus.REJECTED }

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
                        InfoGridCell("Total Laporan", "${filtered.size} laporan kerusakan"),
                        InfoGridCell("Selesai / Ditolak", "$resolved selesai • $rejected ditolak")
                    )
                )
            ),
            fontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        blocks += ReportBlock.SectionTitleBlock("A. REKAPITULASI STATUS LAPORAN KERUSAKAN", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(4.2f, 4.2f, 4.3f, 4.4f, 4.3f, 4.3f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("Total", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Menunggu", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Diverifikasi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Dalam Perbaikan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Selesai", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Ditolak", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(filtered.size.toString(), bold = true, align = CellAlign.CENTER),
                        ReportCell.text(pending.toString(), colorHex = ReportPalette.TEXT_AMBER, align = CellAlign.CENTER),
                        ReportCell.text(verified.toString(), align = CellAlign.CENTER),
                        ReportCell.text(inRepair.toString(), colorHex = ReportPalette.TEXT_RED, align = CellAlign.CENTER),
                        ReportCell.text(resolved.toString(), colorHex = ReportPalette.TEXT_GREEN, align = CellAlign.CENTER),
                        ReportCell.text(rejected.toString(), colorHex = ReportPalette.TEXT_MUTED, align = CellAlign.CENTER)
                    ),
                    cantSplit = true
                )
            ),
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.30f)

        blocks += ReportBlock.SectionTitleBlock("B. DAFTAR LAPORAN KERUSAKAN & TINDAK LANJUT", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val rows = if (filtered.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada laporan kerusakan pada periode ini.",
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
            filtered.mapIndexed { idx, r ->
                val dateStr = r.createdAt?.toDate()?.time?.let { IndonesianNumber.formatTanggalPendek(it, tz) } ?: "-"
                val statusEnum = r.reportStatus
                val statusColor = when (statusEnum) {
                    DamageReportStatus.RESOLVED -> ReportPalette.TEXT_GREEN
                    DamageReportStatus.IN_REPAIR, DamageReportStatus.PENDING -> ReportPalette.TEXT_RED
                    DamageReportStatus.VERIFIED -> ReportPalette.TEXT_AMBER
                    DamageReportStatus.REJECTED -> ReportPalette.TEXT_MUTED
                }
                val assetDetail = buildString {
                    append(r.labId.ifBlank { "-" })
                    append(" • ")
                    append(r.assetName.ifBlank { "-" })
                    if (r.targetUnitLabels.isNotEmpty()) {
                        append("\nUnit: ")
                        append(r.targetUnitLabels.joinToString(", "))
                    } else if (r.affectedQuantity > 1) {
                        append(" (${r.affectedQuantity} unit)")
                    }
                }
                val sevCond = buildString {
                    append(r.damageSeverity.displayName)
                    r.effectiveReportedCondition?.let { append("\n(${it.displayName})") }
                }
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        ReportCell.text(dateStr, align = CellAlign.CENTER),
                        ReportCell.text(assetDetail, align = CellAlign.LEFT),
                        ReportCell.text(r.reporterName.ifBlank { "-" }, align = CellAlign.LEFT),
                        ReportCell.text(sevCond, align = CellAlign.CENTER),
                        ReportCell.text(r.description.trim().ifBlank { "-" }, align = CellAlign.LEFT),
                        ReportCell.text(
                            "${statusEnum.displayName}${if (r.actionTaken.isNotBlank()) "\n${r.actionTaken.trim()}" else ""}",
                            colorHex = statusColor,
                            align = CellAlign.LEFT
                        )
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 2.6f, 4.8f, 3.0f, 2.8f, 6.2f, 5.3f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tanggal", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab & Aset / Unit", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Pelapor", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tingkat", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Deskripsi Kerusakan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Status & Tindakan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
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

    fun build(input: DamageReportOfficialInput): ReportDocument {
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
            title = "LAPORAN KERUSAKAN & PERBAIKAN ASET LABORATORIUM",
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
