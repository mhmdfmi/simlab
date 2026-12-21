package com.example.domain.documents

import java.util.UUID
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Paragraph & table cell horizontal alignment matching Word/OOXML (`w:jc`).
 */
enum class DocxTextAlign {
    LEFT, CENTER, RIGHT, JUSTIFY
}

/**
 * Standard print paper sizes in OOXML twips (`1 pt = 20 twips`, `1 inch = 1440 twips`).
 */
enum class DocxPaperSize(
    val shortTwips: Int,
    val longTwips: Int,
    val labelId: String,
    val labelEn: String,
    val dimensionsMm: String
) {
    ORIGINAL(11906, 16838, "Asli File", "Original", "Sesuai dokumen"),
    A4(11906, 16838, "A4", "A4", "210 × 297 mm"),
    F4_FOLIO(12240, 18720, "F4 / Folio", "F4 / Folio", "215.9 × 330.2 mm"),
    LETTER(12240, 15840, "Letter", "Letter", "215.9 × 279.4 mm"),
    LEGAL(12240, 20160, "Legal", "Legal", "215.9 × 355.6 mm"),
    A5(8391, 11906, "A5", "A5", "148 × 210 mm"),
    B5(9979, 14173, "B5", "B5", "176 × 250 mm");

    companion object {
        const val TWIPS_PER_PT = 20f
        fun twipsToPt(twips: Int): Float = twips / TWIPS_PER_PT
        fun ptToTwips(pt: Float): Int = (pt * TWIPS_PER_PT).roundToInt()

        /** Matches arbitrary twip page dimensions to the closest named preset if within 4 mm (~225 twips). */
        fun detectClosest(widthTwips: Int, heightTwips: Int): DocxPaperSize? {
            val shortSide = minOf(widthTwips, heightTwips)
            val longSide = maxOf(widthTwips, heightTwips)
            if (shortSide <= 0 || longSide <= 0) return null
            val tolerance = 240
            return entries.firstOrNull { preset ->
                preset != ORIGINAL &&
                    kotlin.math.abs(preset.shortTwips - shortSide) <= tolerance &&
                    kotlin.math.abs(preset.longTwips - longSide) <= tolerance
            }
        }
    }
}

/**
 * Page margins in OOXML twips (Word default is 1 inch = 1440 twips = 72 pt).
 */
data class DocxPageMarginsTwips(
    val top: Int = 1440,
    val bottom: Int = 1440,
    val left: Int = 1440,
    val right: Int = 1440,
    val header: Int = 720,
    val footer: Int = 720
) {
    val topPt: Float get() = DocxPaperSize.twipsToPt(top.coerceIn(0, 5040))
    val bottomPt: Float get() = DocxPaperSize.twipsToPt(bottom.coerceIn(0, 5040))
    val leftPt: Float get() = DocxPaperSize.twipsToPt(left.coerceIn(0, 5040))
    val rightPt: Float get() = DocxPaperSize.twipsToPt(right.coerceIn(0, 5040))
    val headerPt: Float get() = DocxPaperSize.twipsToPt(header.coerceIn(0, 2880))
    val footerPt: Float get() = DocxPaperSize.twipsToPt(footer.coerceIn(0, 2880))
}

/**
 * Run-level inline formatting so mixed styling within one paragraph
 * (e.g. "EDUKASI DAMPAK NEGATIF JUDI *ONLINE* BAGI") renders accurately.
 */
data class DocxTextRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strike: Boolean = false,
    val colorHex: String = "",
    val highlightHex: String = "",
    val fontSizePt: Float = 11f,
    val fontFamily: String = "",
    val isSuperscript: Boolean = false,
    val isSubscript: Boolean = false
)

data class DocxBorderEdge(
    val style: String = "single",
    val widthPt: Float = 0.5f,
    val colorHex: String = "333333"
) {
    val isVisible: Boolean
        get() = widthPt > 0f && !style.equals("none", true) && !style.equals("nil", true)
}

data class DocxCellBorders(
    val top: DocxBorderEdge? = null,
    val bottom: DocxBorderEdge? = null,
    val left: DocxBorderEdge? = null,
    val right: DocxBorderEdge? = null
)

data class DocxTableCell(
    val paragraphs: List<DocxEditableBlock.Paragraph> = emptyList(),
    val shadingHex: String = "",
    val borders: DocxCellBorders = DocxCellBorders(),
    val verticalAlign: String = "top",
    val colSpan: Int = 1,
    val widthTwips: Int = 0
) {
    val plainText: String
        get() = paragraphs.joinToString("\n") { it.text }
}

sealed interface DocxEditableBlock {
    val id: String

    data class Paragraph(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val underline: Boolean = false,
        val isHeading: Boolean = false,
        val isBullet: Boolean = false,
        val colorHex: String = "",
        val align: DocxTextAlign = DocxTextAlign.LEFT,
        val fontSizePt: Float = 11f,
        val runs: List<DocxTextRun> = emptyList(),
        val fontFamily: String = "",
        val lineSpacingMultiple: Float = 1.15f,
        val spaceBeforePt: Float = 0f,
        val spaceAfterPt: Float = 4f,
        val leftIndentPt: Float = 0f,
        val rightIndentPt: Float = 0f,
        val firstLineIndentPt: Float = 0f,
        val listPrefix: String = "",
        val pageBreakBefore: Boolean = false
    ) : DocxEditableBlock {
        fun effectiveRuns(): List<DocxTextRun> {
            if (runs.isNotEmpty()) return runs
            return listOf(
                DocxTextRun(
                    text = text,
                    bold = bold || isHeading,
                    italic = italic,
                    underline = underline,
                    colorHex = colorHex,
                    fontSizePt = fontSizePt,
                    fontFamily = fontFamily
                )
            )
        }

        /**
         * Updates paragraph text while preserving uniform run styling if edited inline.
         */
        fun withUpdatedText(nextText: String): Paragraph {
            if (nextText == text) return this
            val nextRuns = if (runs.size <= 1) {
                val base = runs.firstOrNull() ?: DocxTextRun(
                    text = nextText,
                    bold = bold || isHeading,
                    italic = italic,
                    underline = underline,
                    colorHex = colorHex,
                    fontSizePt = fontSizePt,
                    fontFamily = fontFamily
                )
                listOf(base.copy(text = nextText))
            } else {
                // Keep per-run styling if only trailing/leading edit matches prefix/suffix, otherwise fold cleanly
                val first = runs.first()
                if (runs.all {
                        it.bold == first.bold &&
                            it.italic == first.italic &&
                            it.underline == first.underline &&
                            it.colorHex == first.colorHex &&
                            it.fontSizePt == first.fontSizePt &&
                            it.fontFamily == first.fontFamily
                    }
                ) {
                    listOf(first.copy(text = nextText))
                } else {
                    // Best-effort splice preserving unchanged leading/trailing styled runs
                    val oldFull = text
                    var prefixLen = 0
                    val minLen = minOf(oldFull.length, nextText.length)
                    while (prefixLen < minLen && oldFull[prefixLen] == nextText[prefixLen]) prefixLen++
                    var suffixLen = 0
                    while (
                        suffixLen < (minLen - prefixLen) &&
                        oldFull[oldFull.length - 1 - suffixLen] == nextText[nextText.length - 1 - suffixLen]
                    ) suffixLen++
                    val inserted = nextText.substring(prefixLen, nextText.length - suffixLen)
                    val editEndOld = oldFull.length - suffixLen

                    val out = mutableListOf<DocxTextRun>()
                    var cursor = 0
                    var insertedDone = false
                    for (r in runs) {
                        val rStart = cursor
                        val rEnd = cursor + r.text.length
                        cursor = rEnd
                        when {
                            rEnd <= prefixLen -> out += r
                            rStart >= editEndOld -> {
                                if (!insertedDone && inserted.isNotEmpty()) {
                                    out += (out.lastOrNull() ?: r).copy(text = inserted)
                                    insertedDone = true
                                }
                                out += r
                            }
                            else -> {
                                val keepStart = (prefixLen - rStart).coerceIn(0, r.text.length)
                                val keepEnd = (editEndOld - rStart).coerceIn(keepStart, r.text.length)
                                val head = r.text.substring(0, keepStart)
                                val tail = r.text.substring(keepEnd)
                                val mid = if (!insertedDone) {
                                    insertedDone = true
                                    inserted
                                } else ""
                                val merged = "$head$mid$tail"
                                if (merged.isNotEmpty()) out += r.copy(text = merged)
                            }
                        }
                    }
                    if (!insertedDone && inserted.isNotEmpty()) {
                        out += first.copy(text = inserted)
                    }
                    out.ifEmpty { listOf(first.copy(text = nextText)) }
                }
            }
            return copy(text = nextText, runs = nextRuns)
        }
    }

    data class Table(
        override val id: String = UUID.randomUUID().toString(),
        val rows: List<List<String>>,
        val hasHeaderRow: Boolean = true,
        val columnWeights: List<Float> = emptyList(),
        val tableWidthPct: Float = 1.0f,
        val tableAlign: DocxTextAlign = DocxTextAlign.LEFT,
        val richRows: List<List<DocxTableCell>> = emptyList()
    ) : DocxEditableBlock {
        fun effectiveColumnCount(): Int {
            val fromRich = richRows.maxOfOrNull { row -> row.sumOf { it.colSpan.coerceAtLeast(1) } } ?: 0
            val fromPlain = rows.maxOfOrNull { it.size } ?: 0
            return maxOf(fromRich, fromPlain, 1)
        }

        fun effectiveColumnWeights(colCount: Int = effectiveColumnCount()): List<Float> {
            if (columnWeights.size == colCount && columnWeights.all { it > 0f }) {
                val sum = columnWeights.sum()
                if (sum > 0f) return columnWeights.map { it / sum }
            }
            return List(colCount) { 1f / colCount.toFloat() }
        }

        fun effectiveRichRows(): List<List<DocxTableCell>> {
            if (richRows.isNotEmpty()) return richRows
            val defaultBorder = DocxBorderEdge("single", 0.5f, "334155")
            val defaultBorders = DocxCellBorders(defaultBorder, defaultBorder, defaultBorder, defaultBorder)
            return rows.mapIndexed { rIdx, row ->
                val isHdr = hasHeaderRow && rIdx == 0
                row.map { txt ->
                    DocxTableCell(
                        paragraphs = listOf(
                            Paragraph(
                                text = txt,
                                bold = isHdr,
                                fontSizePt = 10f,
                                align = if (isHdr) DocxTextAlign.CENTER else DocxTextAlign.LEFT,
                                spaceAfterPt = 0f,
                                lineSpacingMultiple = 1.1f
                            )
                        ),
                        shadingHex = if (isHdr) "D9D9D9" else "",
                        borders = defaultBorders,
                        verticalAlign = "center"
                    )
                }
            }
        }
    }

    data class Image(
        override val id: String = UUID.randomUUID().toString(),
        val imageBytes: ByteArray,
        val mimeType: String = "image/png",
        val widthPt: Float = 180f,
        val heightPt: Float = 120f,
        val align: DocxTextAlign = DocxTextAlign.CENTER,
        val altText: String = ""
    ) : DocxEditableBlock {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is Image) return false
            return id == other.id &&
                mimeType == other.mimeType &&
                widthPt == other.widthPt &&
                heightPt == other.heightPt &&
                align == other.align &&
                altText == other.altText &&
                imageBytes.contentEquals(other.imageBytes)
        }

        override fun hashCode(): Int {
            var result = id.hashCode()
            result = 31 * result + imageBytes.contentHashCode()
            result = 31 * result + mimeType.hashCode()
            result = 31 * result + widthPt.hashCode()
            result = 31 * result + heightPt.hashCode()
            result = 31 * result + align.hashCode()
            result = 31 * result + altText.hashCode()
            return result
        }
    }

    data class PageBreak(
        override val id: String = UUID.randomUUID().toString()
    ) : DocxEditableBlock
}

data class DocxEditableDocument(
    val isLandscape: Boolean = false,
    val blocks: List<DocxEditableBlock> = emptyList(),
    val footerText: String = "",
    val paperSize: DocxPaperSize = DocxPaperSize.ORIGINAL,
    val customWidthTwips: Int = DocxPaperSize.A4.shortTwips,
    val customHeightTwips: Int = DocxPaperSize.A4.longTwips,
    val margins: DocxPageMarginsTwips = DocxPageMarginsTwips(),
    val headerText: String = "",
    val headerBlocks: List<DocxEditableBlock> = emptyList(),
    val footerBlocks: List<DocxEditableBlock> = emptyList()
) {
    /**
     * Resolves exact `(widthTwips, heightTwips)` respecting user-selected [paperSize] and [isLandscape].
     */
    fun resolvedPageSizeTwips(): Pair<Int, Int> {
        val rawW: Int
        val rawH: Int
        if (paperSize == DocxPaperSize.ORIGINAL && customWidthTwips > 1000 && customHeightTwips > 1000) {
            rawW = customWidthTwips
            rawH = customHeightTwips
        } else {
            val preset = if (paperSize == DocxPaperSize.ORIGINAL) DocxPaperSize.A4 else paperSize
            rawW = preset.shortTwips
            rawH = preset.longTwips
        }
        val shortSide = minOf(rawW, rawH)
        val longSide = maxOf(rawW, rawH)
        return if (isLandscape) longSide to shortSide else shortSide to longSide
    }

    /**
     * Resolves exact `(widthPt, heightPt)` used for proportional print-layout rendering and pagination.
     */
    fun resolvedPageSizePt(): Pair<Float, Float> {
        val (wTw, hTw) = resolvedPageSizeTwips()
        return DocxPaperSize.twipsToPt(wTw) to DocxPaperSize.twipsToPt(hTw)
    }

    /**
     * Height-based pagination using actual paper dimensions, margins, font sizes,
     * line spacing, explicit `PageBreak` blocks, `pageBreakBefore`, tables, and images.
     */
    fun paginateIntoPages(): List<List<DocxEditableBlock>> {
        if (blocks.isEmpty()) return listOf(emptyList())
        val (pageWPt, pageHPt) = resolvedPageSizePt()
        val contentWPt = (pageWPt - margins.leftPt - margins.rightPt).coerceAtLeast(180f)
        val contentHPt = (pageHPt - margins.topPt - margins.bottomPt).coerceAtLeast(220f)

        val pages = mutableListOf<List<DocxEditableBlock>>()
        var current = mutableListOf<DocxEditableBlock>()
        var usedHPt = 0f

        fun flush() {
            if (current.isNotEmpty()) {
                pages += current.toList()
                current = mutableListOf()
                usedHPt = 0f
            }
        }

        for (block in blocks) {
            when (block) {
                is DocxEditableBlock.PageBreak -> {
                    flush()
                }
                is DocxEditableBlock.Paragraph -> {
                    if (block.pageBreakBefore && current.isNotEmpty()) {
                        flush()
                    }
                    val estH = estimateParagraphHeightPt(block, contentWPt)
                    if (current.isNotEmpty() && usedHPt + estH > contentHPt) {
                        flush()
                    }
                    current += block
                    usedHPt += estH
                }
                is DocxEditableBlock.Table -> {
                    val estH = estimateTableHeightPt(block, contentWPt)
                    if (current.isNotEmpty() && usedHPt + estH > contentHPt) {
                        flush()
                    }
                    current += block
                    usedHPt += estH
                }
                is DocxEditableBlock.Image -> {
                    val maxImgW = contentWPt
                    val clampedW = block.widthPt.coerceIn(16f, maxImgW)
                    val ratio = if (block.widthPt > 0f) clampedW / block.widthPt else 1f
                    val estH = (block.heightPt * ratio).coerceIn(16f, contentHPt * 0.9f) + 8f
                    if (current.isNotEmpty() && usedHPt + estH > contentHPt) {
                        flush()
                    }
                    current += block
                    usedHPt += estH
                }
            }
        }
        flush()
        return pages.ifEmpty { listOf(emptyList()) }
    }

    private fun estimateParagraphHeightPt(p: DocxEditableBlock.Paragraph, contentWPt: Float): Float {
        val availW = (contentWPt - p.leftIndentPt - p.rightIndentPt).coerceAtLeast(80f)
        val effectivePt = p.runs.maxOfOrNull { it.fontSizePt } ?: p.fontSizePt
        val avgCharW = (effectivePt * 0.49f).coerceAtLeast(3.5f)
        val prefixLen = when {
            p.listPrefix.isNotBlank() -> p.listPrefix.length + 1
            p.isBullet -> 2
            else -> 0
        }
        val charsPerLine = max(12, (availW / avgCharW).toInt())
        var lines = 0
        val segments = (if (prefixLen > 0) " ".repeat(prefixLen) + p.text else p.text).split('\n')
        for (seg in segments) {
            if (seg.isEmpty()) {
                lines += 1
            } else {
                lines += max(1, ceil(seg.length.toFloat() / charsPerLine.toFloat()).toInt())
            }
        }
        val lineH = effectivePt * p.lineSpacingMultiple.coerceIn(0.9f, 2.5f) * 1.15f
        return p.spaceBeforePt.coerceAtLeast(0f) + (lines * lineH) + p.spaceAfterPt.coerceAtLeast(0f)
    }

    private fun estimateTableHeightPt(t: DocxEditableBlock.Table, contentWPt: Float): Float {
        val colCount = t.effectiveColumnCount()
        val weights = t.effectiveColumnWeights(colCount)
        val tableW = contentWPt * t.tableWidthPct.coerceIn(0.3f, 1.0f)
        val rows = t.effectiveRichRows()
        var total = 8f
        for (row in rows) {
            var maxRowH = 16f
            var colCursor = 0
            for (cell in row) {
                val span = cell.colSpan.coerceIn(1, (colCount - colCursor).coerceAtLeast(1))
                val cellW = (0 until span).sumOf { idx ->
                    (weights.getOrElse(colCursor + idx) { 1f / colCount } * tableW).toDouble()
                }.toFloat().coerceAtLeast(24f)
                colCursor += span
                val innerW = (cellW - 8f).coerceAtLeast(16f)
                val cellH = cell.paragraphs.sumOf { p ->
                    estimateParagraphHeightPt(p, innerW).toDouble()
                }.toFloat() + 6f
                if (cellH > maxRowH) maxRowH = cellH
            }
            total += maxRowH
        }
        return total
    }
}
