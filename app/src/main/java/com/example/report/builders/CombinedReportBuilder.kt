package com.example.report.builders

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
import com.example.report.shared.ReportType
import com.example.report.shared.ResolvedSigner
import com.example.report.shared.TableRow

data class CombinedReportSection(
    val type: ReportType,
    val title: String,
    val itemCount: Int,
    val document: ReportDocument
)

data class CombinedReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null,
    val majorName: String,
    val periodLabel: String,
    val sections: List<CombinedReportSection>,
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object CombinedReportBuilder {

    fun buildDocNo(labCode: String?, printedAtMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "GABUNGAN/$cleanCode/$ts"
    }

    fun buildFileName(labCode: String?, printedAtMs: Long, format: ReportFormat, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val date = IndonesianNumber.formatFileDate(printedAtMs, timeZoneId)
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Gabungan_${cleanCode}_$date.$ext"
    }

    fun build(input: CombinedReportInput): ReportDocument {
        require(input.sections.isNotEmpty()) { "Pilih minimal 1 jenis laporan untuk digabungkan." }
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val docNo = buildDocNo(input.lab?.code, input.printedAtMs, tz)
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }

        val images = OperationalReportScaffold.buildImagesMap(
            schoolLogoBytes = input.schoolLogoBytes,
            majorLogoBytes = input.majorLogoBytes,
            verificationCode = input.verificationCode,
            verificationQrBytes = input.verificationQrBytes,
            resolvedSigners = input.resolvedSigners
        )
        // Preserve any extra non-standard image keys from child documents without overwriting shared keys
        input.sections.forEach { sec ->
            sec.document.images.forEach { (k, v) ->
                if (!images.containsKey(k)) {
                    images[k] = v
                }
            }
        }

        val blocks = mutableListOf<ReportBlock>()
        blocks += OperationalReportScaffold.buildKopBlock(input.generalInfo, majorDisplay, images)
        blocks += ReportBlock.SpacerBlock(0.22f)
        blocks += ReportBlock.TitleBlock(
            title = "DOKUMEN GABUNGAN LAPORAN RESMI LABORATORIUM",
            subtitle = input.periodLabel
        )
        blocks += ReportBlock.SpacerBlock(0.22f)

        val totalItems = input.sections.sumOf { it.itemCount.coerceAtLeast(0) }
        blocks += ReportBlock.InfoGridBlock(
            colWidthsCm = listOf(4.2f, 8.8f, 4.2f, 8.5f),
            rows = listOf(
                InfoGridRow(
                    listOf(
                        InfoGridCell("Nomor Dokumen", docNo),
                        InfoGridCell("Periode Global", input.periodLabel.ifBlank { "-" })
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Cakupan Lab", OperationalReportScaffold.labScopeLabel(input.lab)),
                        InfoGridCell("Program Keahlian", majorDisplay)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Bagian Laporan", "${input.sections.size} jenis laporan terlampir"),
                        InfoGridCell("Total Data Tercatat", "$totalItems entri keseluruhan")
                    )
                )
            ),
            fontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        blocks += ReportBlock.SectionTitleBlock("DAFTAR ISI LAPORAN GABUNGAN", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val tocRows = input.sections.mapIndexed { idx, sec ->
            TableRow(
                cells = listOf(
                    ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                    ReportCell.text(sec.title, bold = true, align = CellAlign.LEFT),
                    ReportCell.text(sec.type.code, align = CellAlign.CENTER),
                    ReportCell.text("${sec.itemCount} entri", align = CellAlign.CENTER)
                ),
                cantSplit = true
            )
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.4f, 15.0f, 5.0f, 4.3f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Bagian Laporan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kode Jenis", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Jumlah Data", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = tocRows,
            repeatHeader = true,
            defaultFontSizePt = 9.5f
        )

        input.sections.forEachIndexed { idx, sec ->
            blocks += ReportBlock.PageBreakBlock
            blocks += ReportBlock.SectionTitleBlock(
                text = "BAGIAN ${idx + 1}. ${sec.title.uppercase(Locale.ROOT)}",
                fontSizePt = 11.5f,
                keepWithNext = true
            )
            blocks += ReportBlock.SpacerBlock(0.15f)

            val stripped = stripSectionChromeBlocks(sec.document.blocks)
            blocks += stripped
        }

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

    private fun stripSectionChromeBlocks(blocks: List<ReportBlock>): List<ReportBlock> {
        val result = blocks.filterNot { block ->
            block is ReportBlock.KopBlock ||
                block is ReportBlock.TitleBlock ||
                block is ReportBlock.SignatureBlock ||
                block is ReportBlock.VerificationBlock
        }.toMutableList()
        while (result.firstOrNull() is ReportBlock.SpacerBlock) {
            result.removeAt(0)
        }
        while (result.lastOrNull() is ReportBlock.SpacerBlock) {
            result.removeAt(result.lastIndex)
        }
        return result
    }
}
