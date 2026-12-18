package com.example.report.builders

import com.example.data.model.shared.Lab
import com.example.data.model.inventory.OpnameItemCheckStatus
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.inventory.StockOpnameItem
import com.example.data.model.inventory.StockOpnameSession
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

data class StockOpnameReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null,
    val majorName: String,
    val startDateIso: String = "",
    val endDateIso: String = "",
    val sessions: List<StockOpnameSession>,
    val itemsBySession: Map<String, List<StockOpnameItem>> = emptyMap(),
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object StockOpnameReportBuilder {

    fun buildDocNo(labCode: String?, printedAtMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "OPN/$cleanCode/$ts"
    }

    fun buildFileName(labCode: String?, printedAtMs: Long, format: ReportFormat, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val date = IndonesianNumber.formatFileDate(printedAtMs, timeZoneId)
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Stock_Opname_${cleanCode}_$date.$ext"
    }

    fun filterSessions(
        sessions: List<StockOpnameSession>,
        lab: Lab?,
        startDateIso: String,
        endDateIso: String,
        timeZoneId: String
    ): List<StockOpnameSession> {
        return sessions.filter { s ->
            if (!OperationalReportScaffold.matchesLab(s.labId, lab)) return@filter false
            val epoch = s.finalizedAt?.toDate()?.time ?: s.createdAt?.toDate()?.time ?: 0L
            OperationalReportScaffold.isEpochInIsoRange(epoch, startDateIso, endDateIso, timeZoneId)
        }.sortedByDescending { it.finalizedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L }
    }

    fun buildBodyBlocks(input: StockOpnameReportInput): List<ReportBlock> {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val filtered = filterSessions(input.sessions, input.lab, input.startDateIso, input.endDateIso, tz)
        val docNo = buildDocNo(input.lab?.code, input.printedAtMs, tz)
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val periodLabel = OperationalReportScaffold.formatPeriodLabel(input.startDateIso, input.endDateIso, tz)

        val finalizedCount = filtered.count { it.sessionStatus == OpnameSessionStatus.FINALIZED }
        val totalDiscrepancy = filtered.sumOf { it.discrepancyItems.coerceAtLeast(0) }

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
                        InfoGridCell("Total Sesi Opname", "${filtered.size} sesi ($finalizedCount tersinkron)"),
                        InfoGridCell("Temuan Selisih", "$totalDiscrepancy aset dengan selisih kondisi/stok")
                    )
                )
            ),
            fontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        blocks += ReportBlock.SectionTitleBlock("A. RINGKASAN SESI STOCK OPNAME", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val sessionRows = if (filtered.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada sesi stock opname pada periode ini.",
                            italic = true,
                            colorHex = ReportPalette.TEXT_MUTED,
                            align = CellAlign.CENTER,
                            colSpan = 8
                        )
                    ),
                    cantSplit = true
                )
            )
        } else {
            filtered.mapIndexed { idx, session ->
                val dateStr = (session.finalizedAt ?: session.createdAt)?.toDate()?.time?.let {
                    IndonesianNumber.formatTanggalPendek(it, tz)
                } ?: "-"
                val isFinal = session.sessionStatus == OpnameSessionStatus.FINALIZED
                val actor = session.finalizedByName.ifBlank { session.createdByName }.ifBlank { "-" }
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        ReportCell.text(dateStr, align = CellAlign.CENTER),
                        ReportCell.text(session.labId.ifBlank { "-" }, align = CellAlign.CENTER),
                        ReportCell.text(
                            "${session.title.ifBlank { "-" }}\n(${session.periodLabel.ifBlank { "-" }})",
                            align = CellAlign.LEFT
                        ),
                        ReportCell.text("${session.checkedItems}/${session.totalItems}", align = CellAlign.CENTER),
                        ReportCell.text(
                            session.discrepancyItems.toString(),
                            bold = session.discrepancyItems > 0,
                            colorHex = if (session.discrepancyItems > 0) ReportPalette.TEXT_AMBER else ReportPalette.TEXT_GREEN,
                            align = CellAlign.CENTER
                        ),
                        ReportCell.text(
                            session.sessionStatus.displayName,
                            bold = true,
                            colorHex = if (isFinal) ReportPalette.TEXT_GREEN else ReportPalette.TEXT_AMBER,
                            align = CellAlign.CENTER
                        ),
                        ReportCell.text(
                            "$actor${if (session.notes.isNotBlank()) "\n${session.notes.trim()}" else ""}",
                            align = CellAlign.LEFT
                        )
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 2.6f, 2.0f, 6.0f, 2.6f, 2.2f, 3.2f, 6.1f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tanggal", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Judul & Periode Sesi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Dicek", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Selisih", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Status", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Petugas & Catatan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = sessionRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.30f)

        // Section B: Detailed Item Checklist / Discrepancies
        val detailedRows = mutableListOf<TableRow>()
        var rowIndex = 0
        filtered.forEach { session ->
            val items = input.itemsBySession[session.id].orEmpty()
            items.forEach { item ->
                rowIndex++
                val diff = item.unitDifference
                val diffLabel = when {
                    diff > 0 -> "+$diff"
                    diff < 0 -> "$diff"
                    item.hasAnyBreakdownDifference -> "Kondisi beda"
                    else -> "0"
                }
                val diffColor = if (item.hasAnyBreakdownDifference) ReportPalette.TEXT_AMBER else ReportPalette.TEXT_GREEN
                val sysBreakdown = "Tot:${item.systemTotalStock} (B:${item.systemGoodCount} RR:${item.systemMinorCount} RB:${item.systemHeavyCount} H:${item.systemLostCount})"
                val physBreakdown = "Tot:${item.physicalTotalStock} (B:${item.physicalGoodCount} RR:${item.physicalMinorCount} RB:${item.physicalHeavyCount} H:${item.physicalLostCount})"
                detailedRows += TableRow(
                    cells = listOf(
                        ReportCell.text("$rowIndex.", align = CellAlign.CENTER),
                        ReportCell.text("${session.labId}\n${session.periodLabel.ifBlank { session.title }}", align = CellAlign.LEFT),
                        ReportCell.text("${item.assetCode.ifBlank { "-" }}\n${item.assetName.ifBlank { "-" }}", align = CellAlign.LEFT),
                        ReportCell.text(sysBreakdown, align = CellAlign.LEFT),
                        ReportCell.text(physBreakdown, align = CellAlign.LEFT),
                        ReportCell.text(diffLabel, bold = item.hasAnyBreakdownDifference, colorHex = diffColor, align = CellAlign.CENTER),
                        ReportCell.text(
                            "${item.itemStatus.displayName}${if (item.notes.isNotBlank()) "\n${item.notes.trim()}" else ""}",
                            colorHex = if (item.itemStatus == OpnameItemCheckStatus.ADJUSTED) ReportPalette.TEXT_AMBER else ReportPalette.TEXT_DARK,
                            align = CellAlign.LEFT
                        )
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.SectionTitleBlock("B. RINCIAN PEMERIKSAAN FISIK PER ASET", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val itemDataRows = if (detailedRows.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada rincian item stock opname tercatat.",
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
            detailedRows
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 3.6f, 4.7f, 4.7f, 4.7f, 2.3f, 4.7f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab & Sesi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kode & Nama Aset", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Data Sistem", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Hasil Fisik", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Selisih", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Status & Catatan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = itemDataRows,
            repeatHeader = true,
            defaultFontSizePt = 8.5f
        )
        return blocks
    }

    fun build(input: StockOpnameReportInput): ReportDocument {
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
            title = "LAPORAN HASIL STOCK OPNAME INVENTARIS LAB",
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
