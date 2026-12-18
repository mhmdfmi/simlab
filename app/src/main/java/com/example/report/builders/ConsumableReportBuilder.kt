package com.example.report.builders

import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.ConsumableTxType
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

data class ConsumableReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null,
    val majorName: String,
    val startDateIso: String = "",
    val endDateIso: String = "",
    val items: List<ConsumableItem>,
    val transactions: List<ConsumableTransaction> = emptyList(),
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object ConsumableReportBuilder {

    fun buildDocNo(labCode: String?, printedAtMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "BHP/$cleanCode/$ts"
    }

    fun buildFileName(labCode: String?, printedAtMs: Long, format: ReportFormat, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val date = IndonesianNumber.formatFileDate(printedAtMs, timeZoneId)
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_BHP_${cleanCode}_$date.$ext"
    }

    fun filterItems(items: List<ConsumableItem>, lab: Lab?): List<ConsumableItem> =
        items.filter { OperationalReportScaffold.matchesLab(it.labId, lab) }
            .sortedWith(compareBy({ it.labId }, { it.category.lowercase(Locale.ROOT) }, { it.name.lowercase(Locale.ROOT) }))

    fun filterTransactions(
        transactions: List<ConsumableTransaction>,
        lab: Lab?,
        startDateIso: String,
        endDateIso: String,
        timeZoneId: String
    ): List<ConsumableTransaction> {
        return transactions.filter { tx ->
            if (!OperationalReportScaffold.matchesLab(tx.labId, lab)) return@filter false
            val epoch = tx.createdAt?.toDate()?.time ?: 0L
            OperationalReportScaffold.isEpochInIsoRange(epoch, startDateIso, endDateIso, timeZoneId)
        }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
    }

    fun buildBodyBlocks(input: ConsumableReportInput): List<ReportBlock> {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val scopedItems = filterItems(input.items, input.lab)
        val scopedLogs = filterTransactions(input.transactions, input.lab, input.startDateIso, input.endDateIso, tz)
        val docNo = buildDocNo(input.lab?.code, input.printedAtMs, tz)
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val periodLabel = OperationalReportScaffold.formatPeriodLabel(input.startDateIso, input.endDateIso, tz)

        val outCount = scopedItems.count { it.isOutOfStock }
        val lowCount = scopedItems.count { it.isLowStock && !it.isOutOfStock }
        val safeCount = (scopedItems.size - outCount - lowCount).coerceAtLeast(0)

        val blocks = mutableListOf<ReportBlock>()
        blocks += ReportBlock.InfoGridBlock(
            colWidthsCm = listOf(4.2f, 8.8f, 4.2f, 8.5f),
            rows = listOf(
                InfoGridRow(
                    listOf(
                        InfoGridCell("Nomor Dokumen", docNo),
                        InfoGridCell("Periode Mutasi", periodLabel)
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
                        InfoGridCell("Ringkasan Stok", "${scopedItems.size} item ($safeCount aman, $lowCount menipis, $outCount habis)"),
                        InfoGridCell("Log Mutasi", "${scopedLogs.size} transaksi keluar/masuk")
                    )
                )
            ),
            fontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        blocks += ReportBlock.SectionTitleBlock("A. DAFTAR STOK BAHAN HABIS PAKAI", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val itemRows = if (scopedItems.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada bahan habis pakai pada cakupan ini.",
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
            scopedItems.mapIndexed { idx, item ->
                val (statusLabel, statusColor) = when {
                    item.isOutOfStock -> "Habis" to ReportPalette.TEXT_RED
                    item.isLowStock -> "Menipis" to ReportPalette.TEXT_AMBER
                    else -> "Aman" to ReportPalette.TEXT_GREEN
                }
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        ReportCell.text(item.code.ifBlank { "-" }, align = CellAlign.CENTER),
                        ReportCell.text(item.name.ifBlank { "-" }, align = CellAlign.LEFT),
                        ReportCell.text(item.category.ifBlank { "-" }, align = CellAlign.LEFT),
                        ReportCell.text(item.labId.ifBlank { "-" }, align = CellAlign.CENTER),
                        ReportCell.text("${item.currentStock} ${item.unit}", bold = true, align = CellAlign.CENTER),
                        ReportCell.text("${item.minStock} ${item.unit}", align = CellAlign.CENTER),
                        ReportCell.text(
                            "$statusLabel${if (item.notes.isNotBlank()) "\n${item.notes.trim()}" else ""}",
                            colorHex = statusColor,
                            align = CellAlign.LEFT
                        )
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 3.0f, 5.2f, 3.3f, 2.1f, 2.7f, 2.6f, 5.8f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kode", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Nama Bahan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kategori", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Stok", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Min. Stok", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Status & Catatan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = itemRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.30f)

        blocks += ReportBlock.SectionTitleBlock("B. RIWAYAT MUTASI BAHAN HABIS PAKAI", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val logRows = if (scopedLogs.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada mutasi stok bahan habis pakai pada periode ini.",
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
            scopedLogs.mapIndexed { idx, log ->
                val dateStr = log.createdAt?.toDate()?.time?.let { IndonesianNumber.formatDateTimeWib(it, tz) } ?: "-"
                val isOut = log.typeEnum == ConsumableTxType.OUT
                val typeLabel = if (isOut) "Keluar (-${log.quantity})" else "Masuk (+${log.quantity})"
                val typeColor = if (isOut) ReportPalette.TEXT_RED else ReportPalette.TEXT_GREEN
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        ReportCell.text(dateStr, align = CellAlign.CENTER),
                        ReportCell.text(log.labId.ifBlank { "-" }, align = CellAlign.CENTER),
                        ReportCell.text(log.consumableName.ifBlank { "-" }, align = CellAlign.LEFT),
                        ReportCell.text(typeLabel, bold = true, colorHex = typeColor, align = CellAlign.CENTER),
                        ReportCell.text("${log.beforeStock} -> ${log.afterStock}", align = CellAlign.CENTER),
                        ReportCell.text(
                            "${log.purposeOrSource.ifBlank { "-" }}\n(${log.actorName.ifBlank { "-" }})",
                            align = CellAlign.LEFT
                        )
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 3.6f, 2.0f, 5.2f, 2.8f, 3.0f, 8.1f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Waktu", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Nama Bahan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Jenis & Qty", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Perubahan Stok", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Keperluan / Sumber & Petugas", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = logRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        return blocks
    }

    fun build(input: ConsumableReportInput): ReportDocument {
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
            title = "LAPORAN STOK & MUTASI BAHAN HABIS PAKAI",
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
