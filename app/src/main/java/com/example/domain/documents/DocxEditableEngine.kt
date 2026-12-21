package com.example.domain.documents

import android.util.Log
import org.apache.poi.util.Units
import org.apache.poi.wp.usermodel.HeaderFooterType
import org.apache.poi.xwpf.usermodel.BreakType
import org.apache.poi.xwpf.usermodel.Document as PoiDocument
import org.apache.poi.xwpf.usermodel.IBodyElement
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.UnderlinePatterns
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import org.apache.poi.xwpf.usermodel.XWPFTable
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

/**
 * Print-faithful OOXML (.docx) reader & writer powered by **Apache POI (`poi-ooxml` `XWPFDocument`)**
 * configured with Aalto StAX for Android, plus a safe anti-XXE XML fallback.
 *
 * Extracts & saves:
 * - Page size (`w:pgSz`) & margins (`w:pgMar`) with selectable presets (A4, F4, Letter, Legal, A5, B5)
 * - Per-run inline styling (bold, italic, underline, strike, color, highlight, font size, font family)
 * - Paragraph alignment including **JUSTIFY**, line spacing, before/after spacing, indents, lists & page breaks
 * - Styled tables (proportional column widths, borders, cell shading, vertical alignment, rich cell runs)
 * - Embedded images (bounded safely for memory) + Headers & Footers
 */
object DocxEditableEngine {

    private const val TAG = "DocxEditableEngine"
    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val MAX_DOC_XML_BYTES = 12 * 1024 * 1024
    private const val MAX_SINGLE_IMAGE_BYTES = 4 * 1024 * 1024
    private const val MAX_TOTAL_IMAGES_BYTES = 16 * 1024 * 1024
    private val staxConfigured = AtomicBoolean(false)

    fun ensureAndroidStaxConfigured() {
        if (staxConfigured.compareAndSet(false, true)) {
            runCatching {
                System.setProperty(
                    "org.apache.poi.javax.xml.stream.XMLInputFactory",
                    "com.fasterxml.aalto.stax.InputFactoryImpl"
                )
                System.setProperty(
                    "org.apache.poi.javax.xml.stream.XMLOutputFactory",
                    "com.fasterxml.aalto.stax.OutputFactoryImpl"
                )
                System.setProperty(
                    "org.apache.poi.javax.xml.stream.XMLEventFactory",
                    "com.fasterxml.aalto.stax.EventFactoryImpl"
                )
                if (System.getProperty("javax.xml.stream.XMLInputFactory").isNullOrBlank()) {
                    System.setProperty("javax.xml.stream.XMLInputFactory", "com.fasterxml.aalto.stax.InputFactoryImpl")
                }
                if (System.getProperty("javax.xml.stream.XMLOutputFactory").isNullOrBlank()) {
                    System.setProperty("javax.xml.stream.XMLOutputFactory", "com.fasterxml.aalto.stax.OutputFactoryImpl")
                }
                if (System.getProperty("javax.xml.stream.XMLEventFactory").isNullOrBlank()) {
                    System.setProperty("javax.xml.stream.XMLEventFactory", "com.fasterxml.aalto.stax.EventFactoryImpl")
                }
            }.onFailure {
                staxConfigured.set(false)
                Log.w(TAG, "Failed configuring Aalto StAX properties: ${it.message}")
            }
        }
    }

    fun parseFile(file: File): DocxEditableDocument {
        if (!file.exists() || !file.isFile) return DocxEditableDocument()
        val poiResult = runCatching {
            ensureAndroidStaxConfigured()
            parseWithApachePoi(file)
        }
        if (poiResult.isSuccess) return poiResult.getOrThrow()

        Log.w(TAG, "Apache POI parse failed, using XML fallback: ${poiResult.exceptionOrNull()?.message}")
        return parseFileLegacyXml(file)
    }

    private fun parseWithApachePoi(file: File): DocxEditableDocument {
        FileInputStream(file).use { fis ->
            XWPFDocument(fis).use { doc ->
                val sectPrEl = DocxPoiXmlHelpers.parseXmlFragment(runCatching { doc.document.body?.sectPr?.xmlText() }.getOrNull())
                val (rawW, rawH, isLandscape) = DocxPoiXmlHelpers.parsePageSizeAndOrientation(sectPrEl)
                val margins = DocxPoiXmlHelpers.parseMargins(sectPrEl)
                val stylesMap = runCatching {
                    doc.styles?.packagePart?.inputStream?.use { stylesStream ->
                        val factory = DocumentBuilderFactory.newInstance().apply {
                            isNamespaceAware = true
                            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                        }
                        val stylesDoc = factory.newDocumentBuilder().parse(stylesStream)
                        DocxPoiXmlHelpers.parseDocDefaultsAndStyles(stylesDoc.documentElement)
                    }.orEmpty()
                }.getOrDefault(emptyMap())
                val defaultStyle = stylesMap["__default__"] ?: DocxStyleDefaults()
                val imageBudget = intArrayOf(MAX_TOTAL_IMAGES_BYTES)
                val listCounters = mutableMapOf<String, Int>()

                val headerBlocks = mutableListOf<DocxEditableBlock>()
                var headerText = ""
                runCatching {
                    val firstHdr = doc.headerList.firstOrNull { it.bodyElements.isNotEmpty() || it.text.isNotBlank() }
                    if (firstHdr != null) {
                        headerText = firstHdr.text.trim()
                        for (el in firstHdr.bodyElements) {
                            when (el) {
                                is XWPFParagraph -> parsePoiParagraph(el, headerBlocks, stylesMap, defaultStyle, listCounters, imageBudget, allowPageBreakEmit = false)
                                is XWPFTable -> parsePoiTable(el, stylesMap, defaultStyle)?.let { headerBlocks += it }
                            }
                        }
                    }
                }

                val footerBlocks = mutableListOf<DocxEditableBlock>()
                var footerText = ""
                runCatching {
                    val firstFtr = doc.footerList.firstOrNull { it.bodyElements.isNotEmpty() || it.text.isNotBlank() }
                    if (firstFtr != null) {
                        footerText = firstFtr.text.trim()
                        for (el in firstFtr.bodyElements) {
                            when (el) {
                                is XWPFParagraph -> parsePoiParagraph(el, footerBlocks, stylesMap, defaultStyle, listCounters, imageBudget, allowPageBreakEmit = false)
                                is XWPFTable -> parsePoiTable(el, stylesMap, defaultStyle)?.let { footerBlocks += it }
                            }
                        }
                    }
                }

                val blocks = mutableListOf<DocxEditableBlock>()
                for (element: IBodyElement in doc.bodyElements) {
                    when (element) {
                        is XWPFParagraph -> parsePoiParagraph(element, blocks, stylesMap, defaultStyle, listCounters, imageBudget, allowPageBreakEmit = true)
                        is XWPFTable -> parsePoiTable(element, stylesMap, defaultStyle)?.let { blocks += it }
                    }
                }

                return DocxEditableDocument(
                    isLandscape = isLandscape,
                    blocks = blocks,
                    footerText = footerText,
                    paperSize = DocxPaperSize.ORIGINAL,
                    customWidthTwips = rawW,
                    customHeightTwips = rawH,
                    margins = margins,
                    headerText = headerText,
                    headerBlocks = headerBlocks,
                    footerBlocks = footerBlocks
                )
            }
        }
    }

    private fun parsePoiParagraph(
        p: XWPFParagraph,
        outBlocks: MutableList<DocxEditableBlock>,
        stylesMap: Map<String, DocxStyleDefaults>,
        defaultStyle: DocxStyleDefaults,
        listCounters: MutableMap<String, Int>,
        imageBudgetBytes: IntArray,
        allowPageBreakEmit: Boolean
    ) {
        val styleId = p.style.orEmpty()
        val pStyleDef = stylesMap[styleId]
        val isTitle = styleId.equals("Title", ignoreCase = true)
        val isHeading = styleId.startsWith("Heading", ignoreCase = true) || isTitle

        val inheritedFont = pStyleDef?.fontFamily?.ifBlank { defaultStyle.fontFamily } ?: defaultStyle.fontFamily
        val inheritedSize = when {
            pStyleDef != null && pStyleDef.fontSizePt > 0f -> pStyleDef.fontSizePt
            isTitle -> 16f
            isHeading -> 13.5f
            defaultStyle.fontSizePt > 0f -> defaultStyle.fontSizePt
            else -> 11f
        }
        val inheritedBold = pStyleDef?.bold ?: isHeading
        val inheritedItalic = pStyleDef?.italic ?: false
        val inheritedColor = pStyleDef?.colorHex?.ifBlank { defaultStyle.colorHex } ?: defaultStyle.colorHex

        val pAlign = when (p.alignment) {
            ParagraphAlignment.CENTER -> DocxTextAlign.CENTER
            ParagraphAlignment.RIGHT, ParagraphAlignment.END -> DocxTextAlign.RIGHT
            ParagraphAlignment.BOTH, ParagraphAlignment.DISTRIBUTE -> DocxTextAlign.JUSTIFY
            ParagraphAlignment.LEFT, ParagraphAlignment.START -> DocxTextAlign.LEFT
            else -> pStyleDef?.align ?: DocxTextAlign.LEFT
        }

        val pEl = DocxPoiXmlHelpers.parseXmlFragment(runCatching { p.ctp?.xmlText() }.getOrNull())
        val pPrNode = DocxPoiXmlHelpers.firstChild(pEl, "pPr")
        val spacingEl = DocxPoiXmlHelpers.firstChild(pPrNode, "spacing")
        val spaceBeforePt = DocxPoiXmlHelpers.attrInt(spacingEl, "before")?.let { it / 20f }
            ?: pStyleDef?.spaceBeforePt ?: (if (isHeading) 6f else 0f)
        val spaceAfterPt = DocxPoiXmlHelpers.attrInt(spacingEl, "after")?.let { it / 20f }
            ?: pStyleDef?.spaceAfterPt ?: (if (isHeading) 4f else 4f)
        val lineVal = DocxPoiXmlHelpers.attrInt(spacingEl, "line")
        val lineRule = DocxPoiXmlHelpers.attr(spacingEl, "lineRule")
        val lineSpacingMult = when {
            lineVal != null && lineVal > 0 && (lineRule.equals("auto", true) || lineRule.isBlank()) ->
                (lineVal / 240f).coerceIn(0.9f, 2.5f)
            else -> pStyleDef?.lineSpacingMultiple ?: 1.15f
        }

        val leftIndentPt = (p.indentationLeft.takeIf { it > 0 } ?: 0) / 20f
        val rightIndentPt = (p.indentationRight.takeIf { it > 0 } ?: 0) / 20f
        val firstLineIndentPt = (p.indentationFirstLine.takeIf { it != -1 } ?: 0) / 20f
        val pageBreakBefore = allowPageBreakEmit && runCatching { p.isPageBreak }.getOrDefault(false)

        val numId = runCatching { p.numID?.toString().orEmpty() }.getOrDefault("")
        val numFmt = runCatching { p.numFmt.orEmpty() }.getOrDefault("")
        val numIlvl = runCatching { p.numIlvl?.toInt() ?: 0 }.getOrDefault(0)
        val isBullet = numId.isNotBlank() && (numFmt.equals("bullet", true) || numFmt.isBlank())
        val listPrefix = if (numId.isNotBlank() && !isBullet) {
            val key = "${numId}_$numIlvl"
            val next = (listCounters[key] ?: 0) + 1
            listCounters[key] = next
            when (numFmt.lowercase()) {
                "lowerletter" -> "${('a' + ((next - 1) % 26))}."
                "upperletter" -> "${('A' + ((next - 1) % 26))}."
                "lowerroman" -> "${toRoman(next).lowercase()}."
                "upperroman" -> "${toRoman(next)}."
                else -> "$next."
            }
        } else ""

        val runs = mutableListOf<DocxTextRun>()
        var emittedBreakBefore = false

        fun flushParagraphRuns() {
            val fullText = runs.joinToString("") { it.text }
            if (fullText.isEmpty()) {
                runs.clear()
                return
            }
            val anyBold = runs.any { it.bold }
            val anyItalic = runs.any { it.italic }
            val anyUnderline = runs.any { it.underline }
            val dominantSize = runs.maxOfOrNull { it.fontSizePt } ?: inheritedSize
            val firstColor = runs.firstOrNull { it.colorHex.isNotBlank() }?.colorHex.orEmpty()
            val firstFont = runs.firstOrNull { it.fontFamily.isNotBlank() }?.fontFamily.orEmpty().ifBlank { inheritedFont }

            outBlocks += DocxEditableBlock.Paragraph(
                text = fullText.trimEnd('\r'),
                bold = anyBold,
                italic = anyItalic,
                underline = anyUnderline,
                isHeading = isHeading,
                isBullet = isBullet,
                colorHex = firstColor,
                align = pAlign,
                fontSizePt = dominantSize,
                runs = runs.toList(),
                fontFamily = firstFont,
                lineSpacingMultiple = lineSpacingMult,
                spaceBeforePt = spaceBeforePt,
                spaceAfterPt = spaceAfterPt,
                leftIndentPt = leftIndentPt,
                rightIndentPt = rightIndentPt,
                firstLineIndentPt = firstLineIndentPt,
                listPrefix = listPrefix,
                pageBreakBefore = pageBreakBefore && !emittedBreakBefore
            )
            emittedBreakBefore = true
            runs.clear()
        }

        for (run in p.runs) {
            val rEl = DocxPoiXmlHelpers.parseXmlFragment(runCatching { run.ctr?.xmlText() }.getOrNull())
            val hasLastRenderedBreak = allowPageBreakEmit && DocxPoiXmlHelpers.hasLastRenderedPageBreak(rEl)
            val hasExplicitPageBreak = allowPageBreakEmit && DocxPoiXmlHelpers.hasPageBreakInsideRun(rEl)

            if (hasLastRenderedBreak && runs.isNotEmpty()) {
                flushParagraphRuns()
                outBlocks += DocxEditableBlock.PageBreak()
            } else if (hasLastRenderedBreak && outBlocks.isNotEmpty() && outBlocks.last() !is DocxEditableBlock.PageBreak) {
                outBlocks += DocxEditableBlock.PageBreak()
            }

            // Embedded images inside this run
            val pictures = runCatching { run.embeddedPictures }.getOrDefault(emptyList())
            if (pictures.isNotEmpty()) {
                if (runs.isNotEmpty()) flushParagraphRuns()
                val extentPt = DocxPoiXmlHelpers.extractPictureSizePt(rEl)
                for (pic in pictures) {
                    val data = runCatching { pic.pictureData?.data }.getOrNull() ?: continue
                    if (data.isEmpty() || data.size > MAX_SINGLE_IMAGE_BYTES || imageBudgetBytes[0] - data.size < 0) continue
                    imageBudgetBytes[0] -= data.size
                    val mime = runCatching { pic.pictureData?.packagePart?.contentType }.getOrNull().orEmpty().ifBlank { "image/png" }
                    val wPt = extentPt?.first?.coerceIn(24f, 520f) ?: 180f
                    val hPt = extentPt?.second?.coerceIn(16f, 680f) ?: 120f
                    outBlocks += DocxEditableBlock.Image(
                        imageBytes = data,
                        mimeType = mime,
                        widthPt = wPt,
                        heightPt = hPt,
                        align = if (pAlign == DocxTextAlign.JUSTIFY) DocxTextAlign.CENTER else pAlign,
                        altText = runCatching { pic.description.orEmpty() }.getOrDefault("")
                    )
                }
            }

            val rawRunText = buildString {
                val nodes = rEl?.childNodes
                if (nodes != null && nodes.length > 0) {
                    for (i in 0 until nodes.length) {
                        val n = nodes.item(i)
                        if (n.nodeType != Node.ELEMENT_NODE) continue
                        when (DocxPoiXmlHelpers.localNameOf(n)) {
                            "t" -> append(n.textContent.orEmpty())
                            "tab" -> append("    ")
                            "br" -> {
                                val brType = DocxPoiXmlHelpers.attr(n as Element, "type")
                                if (!brType.equals("page", true)) append('\n')
                            }
                        }
                    }
                } else {
                    append(run.text().orEmpty())
                }
            }

            if (rawRunText.isNotEmpty()) {
                val rColor = DocxPoiXmlHelpers.parseColorHex(run.color.orEmpty()).ifBlank { inheritedColor }
                val rFont = DocxPoiXmlHelpers.parseRunFontFamily(rEl)
                    .ifBlank { run.fontFamily.orEmpty() }
                    .ifBlank { inheritedFont }
                val rSize = DocxPoiXmlHelpers.parseRunSizeHalfPt(rEl)
                    ?: run.fontSizeAsDouble?.takeIf { it > 0.0 }?.toFloat()?.coerceIn(6f, 72f)
                    ?: inheritedSize
                val (isSup, isSub) = DocxPoiXmlHelpers.runVerticalAlign(rEl)
                runs += DocxTextRun(
                    text = rawRunText,
                    bold = if (run.isBold) true else inheritedBold && rawRunText.isNotBlank() && !DocxPoiXmlHelpers.runHasExplicitBoolFlag(rEl, "b"),
                    italic = if (run.isItalic) true else inheritedItalic && !DocxPoiXmlHelpers.runHasExplicitBoolFlag(rEl, "i"),
                    underline = run.underline != null && run.underline != UnderlinePatterns.NONE,
                    strike = run.isStrikeThrough,
                    colorHex = rColor,
                    highlightHex = DocxPoiXmlHelpers.runHighlightHex(rEl),
                    fontSizePt = rSize,
                    fontFamily = rFont,
                    isSuperscript = isSup,
                    isSubscript = isSub
                )
            }

            if (hasExplicitPageBreak) {
                flushParagraphRuns()
                outBlocks += DocxEditableBlock.PageBreak()
            }
        }

        if (runs.isNotEmpty()) {
            flushParagraphRuns()
        } else if (p.runs.isEmpty() && allowPageBreakEmit && p.text.isBlank()) {
            // Preserve intentional empty spacing lines in cover/signature pages
            val prev = outBlocks.lastOrNull()
            if (prev is DocxEditableBlock.Paragraph && prev.text.isNotBlank()) {
                outBlocks += DocxEditableBlock.Paragraph(
                    text = "",
                    fontSizePt = inheritedSize.coerceIn(8f, 14f),
                    spaceAfterPt = spaceAfterPt,
                    lineSpacingMultiple = 1.0f,
                    align = pAlign
                )
            }
        }
    }

    private fun parsePoiTable(
        tbl: XWPFTable,
        stylesMap: Map<String, DocxStyleDefaults>,
        defaultStyle: DocxStyleDefaults
    ): DocxEditableBlock.Table? {
        val rowEntities = tbl.rows
        if (rowEntities.isEmpty()) return null

        val (gridWeights, widthPct) = DocxPoiXmlHelpers.parseTableGridWeights(tbl)
        val tableAlign = DocxPoiXmlHelpers.parseTableAlign(tbl)
        val (tblOuter, insidePair) = DocxPoiXmlHelpers.parseTableDefaultBorders(tbl)
        val (insideH, insideV) = insidePair
        val rowCount = rowEntities.size
        val colCount = maxOf(
            gridWeights.size,
            rowEntities.maxOfOrNull { it.tableCells.size } ?: 1,
            1
        )

        val richRows = mutableListOf<List<DocxTableCell>>()
        val plainRows = mutableListOf<List<String>>()
        val dummyBudget = intArrayOf(0)
        val dummyCounters = mutableMapOf<String, Int>()

        rowEntities.forEachIndexed { rIdx, row ->
            val richCells = mutableListOf<DocxTableCell>()
            val plainCells = mutableListOf<String>()
            var colCursor = 0
            row.tableCells.forEach { cell ->
                val (shd, borders, meta) = DocxPoiXmlHelpers.parseCellProps(
                    cell = cell,
                    rowIdx = rIdx,
                    rowCount = rowCount,
                    colIdx = colCursor,
                    colCount = colCount,
                    tblOuter = tblOuter,
                    insideH = insideH,
                    insideV = insideV
                )
                val (vAlign, colSpan, tcW) = meta
                colCursor += colSpan

                val cellBlocks = mutableListOf<DocxEditableBlock>()
                cell.paragraphs.forEach { cp ->
                    parsePoiParagraph(cp, cellBlocks, stylesMap, defaultStyle, dummyCounters, dummyBudget, allowPageBreakEmit = false)
                }
                val cellParagraphs = cellBlocks.filterIsInstance<DocxEditableBlock.Paragraph>()
                    .ifEmpty {
                        listOf(
                            DocxEditableBlock.Paragraph(
                                text = cell.text.orEmpty().trim(),
                                fontSizePt = defaultStyle.fontSizePt.takeIf { it > 0f } ?: 10f,
                                spaceAfterPt = 0f
                            )
                        )
                    }
                richCells += DocxTableCell(
                    paragraphs = cellParagraphs,
                    shadingHex = shd,
                    borders = borders,
                    verticalAlign = vAlign,
                    colSpan = colSpan,
                    widthTwips = tcW
                )
                plainCells += cellParagraphs.joinToString("\n") { it.text }.trim()
            }
            richRows += richCells
            plainRows += if (plainCells.size < colCount && richCells.all { it.colSpan == 1 }) {
                plainCells + List(colCount - plainCells.size) { "" }
            } else plainCells
        }

        val hasHeaderRow = richRows.size >= 2 && (
            richRows.first().any { it.shadingHex.isNotBlank() } ||
                richRows.first().any { c -> c.paragraphs.any { it.bold } }
            )

        return DocxEditableBlock.Table(
            rows = plainRows,
            hasHeaderRow = hasHeaderRow || (plainRows.size >= 2 && richRows.first().none { it.borders.top?.isVisible == false }),
            columnWeights = gridWeights,
            tableWidthPct = widthPct,
            tableAlign = tableAlign,
            richRows = richRows
        )
    }

    fun writeFile(document: DocxEditableDocument, outputFile: File) {
        outputFile.parentFile?.mkdirs()
        FileOutputStream(outputFile).use { fos ->
            write(document, fos)
            fos.flush()
        }
    }

    fun write(document: DocxEditableDocument, outputStream: OutputStream) {
        val poiResult = runCatching {
            ensureAndroidStaxConfigured()
            writeWithApachePoi(document, outputStream)
        }
        if (poiResult.isSuccess) return

        Log.w(TAG, "Apache POI write failed, using XML fallback: ${poiResult.exceptionOrNull()?.message}")
        writeLegacyXml(document, outputStream)
    }

    private fun writeWithApachePoi(document: DocxEditableDocument, outputStream: OutputStream) {
        val (pageW, pageH) = document.resolvedPageSizeTwips()
        val margins = document.margins
        val contentWidthTwips = (pageW - margins.left - margins.right).coerceAtLeast(1800)

        XWPFDocument().use { doc ->
            val body = doc.document.body
            val sectPr = if (body.isSetSectPr) body.sectPr else body.addNewSectPr()
            val pgSz = if (sectPr.isSetPgSz) sectPr.pgSz else sectPr.addNewPgSz()
            pgSz.w = BigInteger.valueOf(pageW.toLong())
            pgSz.h = BigInteger.valueOf(pageH.toLong())
            pgSz.orient = if (document.isLandscape) STPageOrientation.LANDSCAPE else STPageOrientation.PORTRAIT

            val pgMar = if (sectPr.isSetPgMar) sectPr.pgMar else sectPr.addNewPgMar()
            pgMar.top = BigInteger.valueOf(margins.top.toLong())
            pgMar.bottom = BigInteger.valueOf(margins.bottom.toLong())
            pgMar.left = BigInteger.valueOf(margins.left.toLong())
            pgMar.right = BigInteger.valueOf(margins.right.toLong())
            pgMar.header = BigInteger.valueOf(margins.header.toLong())
            pgMar.footer = BigInteger.valueOf(margins.footer.toLong())

            for (block in document.blocks) {
                when (block) {
                    is DocxEditableBlock.PageBreak -> {
                        val p = doc.createParagraph()
                        p.createRun().addBreak(BreakType.PAGE)
                    }
                    is DocxEditableBlock.Image -> {
                        val p = doc.createParagraph()
                        p.alignment = toPoiAlign(block.align)
                        val r = p.createRun()
                        val picType = when (block.mimeType.lowercase()) {
                            "image/jpeg", "image/jpg" -> PoiDocument.PICTURE_TYPE_JPEG
                            "image/gif" -> PoiDocument.PICTURE_TYPE_GIF
                            "image/bmp" -> PoiDocument.PICTURE_TYPE_BMP
                            else -> PoiDocument.PICTURE_TYPE_PNG
                        }
                        runCatching {
                            r.addPicture(
                                ByteArrayInputStream(block.imageBytes),
                                picType,
                                "img_${block.id.take(8)}.${if (picType == PoiDocument.PICTURE_TYPE_JPEG) "jpg" else "png"}",
                                Units.toEMU(block.widthPt.toDouble()),
                                Units.toEMU(block.heightPt.toDouble())
                            )
                        }
                    }
                    is DocxEditableBlock.Paragraph -> {
                        val p = doc.createParagraph()
                        writePoiParagraph(p, block)
                    }
                    is DocxEditableBlock.Table -> {
                        val richRows = block.effectiveRichRows()
                        val rowCount = richRows.size.coerceAtLeast(1)
                        val colCount = block.effectiveColumnCount()
                        val weights = block.effectiveColumnWeights(colCount)
                        val tableW = (contentWidthTwips * block.tableWidthPct.coerceIn(0.35f, 1.0f)).toInt()
                        val table = doc.createTable(rowCount, colCount)
                        DocxPoiXmlHelpers.writeTableGridWidths(table, weights, tableW)
                        richRows.firstOrNull()?.firstOrNull()?.borders?.let {
                            DocxPoiXmlHelpers.writeTableBorders(table, it)
                        }

                        richRows.forEachIndexed { rIdx, rowCells ->
                            val row = table.getRow(rIdx) ?: return@forEachIndexed
                            var colCursor = 0
                            rowCells.forEach { cellModel ->
                                val cell = row.getCell(colCursor) ?: return@forEach
                                val colW = (weights.getOrElse(colCursor) { 1f / colCount } * tableW).toInt()
                                DocxPoiXmlHelpers.writeCellShadingAndWidth(cell, cellModel.shadingHex, colW, cellModel.verticalAlign)
                                val firstCp = cell.paragraphs.firstOrNull() ?: cell.addParagraph()
                                cellModel.paragraphs.forEachIndexed { pIdx, pModel ->
                                    val targetP = if (pIdx == 0) firstCp else cell.addParagraph()
                                    writePoiParagraph(targetP, pModel)
                                }
                                colCursor += cellModel.colSpan.coerceAtLeast(1)
                            }
                        }
                    }
                }
            }

            if (document.headerText.isNotBlank()) {
                val hdr = doc.createHeader(HeaderFooterType.DEFAULT)
                val hp = hdr.createParagraph()
                hp.alignment = ParagraphAlignment.RIGHT
                val hr = hp.createRun()
                hr.fontSize = 8
                hr.color = "64748B"
                hr.setText(document.headerText)
            }

            if (document.footerText.isNotBlank()) {
                val footer = doc.createFooter(HeaderFooterType.DEFAULT)
                val fp = footer.createParagraph()
                fp.alignment = ParagraphAlignment.RIGHT
                val fr = fp.createRun()
                fr.fontSize = 8
                fr.color = "64748B"
                fr.setText(document.footerText)
            }

            doc.write(outputStream)
            outputStream.flush()
        }
    }

    private fun writePoiParagraph(p: XWPFParagraph, block: DocxEditableBlock.Paragraph) {
        p.alignment = toPoiAlign(block.align)
        if (block.isHeading) p.style = "Heading1"
        if (block.pageBreakBefore) p.isPageBreak = true
        if (block.spaceBeforePt > 0f) p.spacingBefore = (block.spaceBeforePt * 20f).roundToInt()
        if (block.spaceAfterPt >= 0f) p.spacingAfter = (block.spaceAfterPt * 20f).roundToInt()
        if (block.lineSpacingMultiple > 0f) p.spacingBetween = block.lineSpacingMultiple.toDouble()
        if (block.leftIndentPt > 0f) p.indentationLeft = (block.leftIndentPt * 20f).roundToInt()
        if (block.rightIndentPt > 0f) p.indentationRight = (block.rightIndentPt * 20f).roundToInt()
        if (block.firstLineIndentPt != 0f) p.indentationFirstLine = (block.firstLineIndentPt * 20f).roundToInt()

        val prefix = when {
            block.listPrefix.isNotBlank() && !block.text.trimStart().startsWith(block.listPrefix) -> "${block.listPrefix} "
            block.isBullet && !block.text.trimStart().startsWith("•") -> "• "
            else -> ""
        }
        val runsToWrite = block.effectiveRuns()
        var prefixWritten = false
        for (rModel in runsToWrite) {
            val lines = rModel.text.split('\n')
            lines.forEachIndexed { lineIdx, line ->
                val run = p.createRun()
                run.fontFamily = rModel.fontFamily.ifBlank { block.fontFamily.ifBlank { "Calibri" } }
                run.isBold = rModel.bold
                run.isItalic = rModel.italic
                if (rModel.underline) run.underline = UnderlinePatterns.SINGLE
                if (rModel.strike) run.isStrikeThrough = true
                val safePt = if (block.isHeading && rModel.fontSizePt < 13f) 13.5 else rModel.fontSizePt.toDouble()
                run.fontSize = safePt.roundToInt().coerceIn(7, 48)
                val cleanHex = DocxPoiXmlHelpers.parseColorHex(rModel.colorHex)
                run.color = cleanHex.ifBlank { if (block.isHeading) "0F766E" else "0F172A" }
                if (lineIdx > 0) run.addBreak()
                val textPayload = if (!prefixWritten && prefix.isNotEmpty()) {
                    prefixWritten = true
                    "$prefix$line"
                } else line
                run.setText(textPayload)
            }
        }
    }

    private fun toPoiAlign(align: DocxTextAlign): ParagraphAlignment = when (align) {
        DocxTextAlign.LEFT -> ParagraphAlignment.LEFT
        DocxTextAlign.CENTER -> ParagraphAlignment.CENTER
        DocxTextAlign.RIGHT -> ParagraphAlignment.RIGHT
        DocxTextAlign.JUSTIFY -> ParagraphAlignment.BOTH
    }

    private fun toRoman(num: Int): String {
        val pairs = listOf(100 to "C", 90 to "XC", 50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
        var n = num.coerceIn(1, 399)
        return buildString {
            for ((v, s) in pairs) {
                while (n >= v) {
                    append(s)
                    n -= v
                }
            }
        }
    }

    // --- Safe XML Fallback (used only if Apache POI encounters a malformed archive) ---

    private fun parseFileLegacyXml(file: File): DocxEditableDocument {
        var docXmlBytes: ByteArray? = null
        var footerText = ""
        var headerText = ""
        ZipInputStream(FileInputStream(file)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').trimStart('/')
                when {
                    name.equals("word/document.xml", true) -> docXmlBytes = readBounded(zip, MAX_DOC_XML_BYTES)
                    name.startsWith("word/header", true) && name.endsWith(".xml", true) && headerText.isBlank() -> {
                        headerText = extractSimplePartText(readBounded(zip, 512 * 1024))
                    }
                    name.startsWith("word/footer", true) && name.endsWith(".xml", true) && footerText.isBlank() -> {
                        footerText = extractSimplePartText(readBounded(zip, 512 * 1024))
                    }
                }
                zip.closeEntry()
            }
        }
        val bytes = docXmlBytes ?: return DocxEditableDocument()
        return parseDocumentXml(bytes, headerText, footerText)
    }

    private fun parseDocumentXml(bytes: ByteArray, headerText: String, footerText: String): DocxEditableDocument {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = factory.newDocumentBuilder().parse(bytes.inputStream())
        val body = doc.getElementsByTagNameNS(W_NS, "body").item(0) ?: doc.documentElement
            ?: return DocxEditableDocument()

        val sectPrEl = doc.getElementsByTagNameNS(W_NS, "sectPr").item(0) as? Element
        val (wTw, hTw, isLandscape) = DocxPoiXmlHelpers.parsePageSizeAndOrientation(sectPrEl)
        val margins = DocxPoiXmlHelpers.parseMargins(sectPrEl)

        val blocks = mutableListOf<DocxEditableBlock>()
        val children = body.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            when (DocxPoiXmlHelpers.localNameOf(child)) {
                "p" -> {
                    val el = child as Element
                    val runs = extractLegacyRuns(el)
                    val full = runs.joinToString("") { it.text }.trim()
                    if (full.isNotBlank()) blocks += buildLegacyParagraph(el, full, runs)
                    if (containsPageBreak(el)) blocks += DocxEditableBlock.PageBreak()
                }
                "tbl" -> {
                    val rows = extractLegacyTableRows(child as Element)
                    if (rows.isNotEmpty()) {
                        val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
                        val normalized = rows.map { if (it.size < maxCols) it + List(maxCols - it.size) { "" } else it }
                        blocks += DocxEditableBlock.Table(rows = normalized, hasHeaderRow = normalized.size >= 2)
                    }
                }
            }
        }
        return DocxEditableDocument(
            isLandscape = isLandscape,
            blocks = blocks,
            footerText = footerText,
            headerText = headerText,
            customWidthTwips = wTw,
            customHeightTwips = hTw,
            margins = margins
        )
    }

    private fun extractLegacyRuns(pEl: Element): List<DocxTextRun> {
        val runs = mutableListOf<DocxTextRun>()
        val rNodes = pEl.getElementsByTagNameNS(W_NS, "r")
        for (i in 0 until rNodes.length) {
            val rEl = rNodes.item(i) as? Element ?: continue
            val text = buildString {
                val nodes = rEl.childNodes
                for (j in 0 until nodes.length) {
                    val n = nodes.item(j)
                    if (n.nodeType != Node.ELEMENT_NODE) continue
                    when (DocxPoiXmlHelpers.localNameOf(n)) {
                        "t" -> append(n.textContent.orEmpty())
                        "tab" -> append("    ")
                        "br" -> if (!DocxPoiXmlHelpers.attr(n as Element, "type").equals("page", true)) append('\n')
                    }
                }
            }
            if (text.isEmpty()) continue
            val rPr = DocxPoiXmlHelpers.firstChild(rEl, "rPr")
            runs += DocxTextRun(
                text = text,
                bold = DocxPoiXmlHelpers.firstChild(rPr, "b") != null,
                italic = DocxPoiXmlHelpers.firstChild(rPr, "i") != null,
                underline = DocxPoiXmlHelpers.firstChild(rPr, "u") != null,
                colorHex = DocxPoiXmlHelpers.parseColorHex(DocxPoiXmlHelpers.attr(DocxPoiXmlHelpers.firstChild(rPr, "color"), "val")),
                fontSizePt = DocxPoiXmlHelpers.parseRunSizeHalfPt(rEl) ?: 11f,
                fontFamily = DocxPoiXmlHelpers.parseRunFontFamily(rEl)
            )
        }
        return runs
    }

    private fun buildLegacyParagraph(pEl: Element, text: String, runs: List<DocxTextRun>): DocxEditableBlock.Paragraph {
        val pPr = DocxPoiXmlHelpers.firstChild(pEl, "pPr")
        val styleVal = DocxPoiXmlHelpers.attr(DocxPoiXmlHelpers.firstChild(pPr, "pStyle"), "val")
        val isHeading = styleVal.startsWith("Heading", true) || styleVal.equals("Title", true)
        val isBullet = DocxPoiXmlHelpers.firstChild(pPr, "numPr") != null
        val align = DocxPoiXmlHelpers.parseAlign(DocxPoiXmlHelpers.attr(DocxPoiXmlHelpers.firstChild(pPr, "jc"), "val"))
            ?: DocxTextAlign.LEFT
        return DocxEditableBlock.Paragraph(
            text = text,
            bold = isHeading || runs.any { it.bold },
            italic = runs.any { it.italic },
            underline = runs.any { it.underline },
            isHeading = isHeading,
            isBullet = isBullet,
            colorHex = runs.firstOrNull { it.colorHex.isNotBlank() }?.colorHex.orEmpty(),
            align = align,
            fontSizePt = runs.maxOfOrNull { it.fontSizePt } ?: 11f,
            runs = runs
        )
    }

    private fun containsPageBreak(pEl: Element): Boolean {
        val breaks = pEl.getElementsByTagNameNS(W_NS, "br")
        for (i in 0 until breaks.length) {
            val br = breaks.item(i) as? Element ?: continue
            if (DocxPoiXmlHelpers.attr(br, "type").equals("page", true)) return true
        }
        return false
    }

    private fun extractLegacyTableRows(tblEl: Element): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        for (tr in DocxPoiXmlHelpers.allChildren(tblEl, "tr")) {
            val rowCells = DocxPoiXmlHelpers.allChildren(tr, "tc").map { tc ->
                val pEls = tc.getElementsByTagNameNS(W_NS, "p")
                buildList {
                    for (pIdx in 0 until pEls.length) {
                        val line = extractLegacyRuns(pEls.item(pIdx) as Element).joinToString("") { it.text }.trim()
                        if (line.isNotBlank()) add(line)
                    }
                }.joinToString("\n")
            }
            if (rowCells.isNotEmpty()) rows += rowCells
        }
        return rows
    }

    private fun extractSimplePartText(bytes: ByteArray): String = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = factory.newDocumentBuilder().parse(bytes.inputStream())
        val tNodes = doc.getElementsByTagNameNS(W_NS, "t")
        buildString { for (i in 0 until tNodes.length) append(tNodes.item(i).textContent.orEmpty()) }.trim()
    }.getOrDefault("")

    private fun readBounded(zip: ZipInputStream, maxBytes: Int): ByteArray {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zip.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes) throw IllegalArgumentException("Berkas DOCX terlalu besar untuk diproses.")
            baos.write(buf, 0, read)
        }
        return baos.toByteArray()
    }

    private fun writeLegacyXml(document: DocxEditableDocument, outputStream: OutputStream) {
        val (pageW, pageH) = document.resolvedPageSizeTwips()
        val contentW = (pageW - document.margins.left - document.margins.right).coerceAtLeast(1800)
        ZipOutputStream(outputStream).use { zip ->
            writeEntry(zip, "[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/></Types>""")
            writeEntry(zip, "_rels/.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            writeEntry(zip, "word/_rels/document.xml.rels", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
            writeEntry(zip, "word/styles.xml", """<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style><w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="28"/></w:rPr></w:style></w:styles>""")
            writeEntry(zip, "word/document.xml", buildLegacyDocumentXml(document, pageW, pageH, contentW))
        }
    }

    private fun buildLegacyDocumentXml(document: DocxEditableDocument, pageW: Int, pageH: Int, contentW: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>""")
        for (block in document.blocks) {
            when (block) {
                is DocxEditableBlock.PageBreak -> append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                is DocxEditableBlock.Image -> Unit
                is DocxEditableBlock.Paragraph -> {
                    val jc = when (block.align) {
                        DocxTextAlign.LEFT -> "left"
                        DocxTextAlign.CENTER -> "center"
                        DocxTextAlign.RIGHT -> "right"
                        DocxTextAlign.JUSTIFY -> "both"
                    }
                    append("<w:p><w:pPr>")
                    if (block.isHeading) append("""<w:pStyle w:val="Heading1"/>""")
                    append("""<w:jc w:val="$jc"/></w:pPr>""")
                    for (r in block.effectiveRuns()) {
                        val szHalfPt = (r.fontSizePt * 2f).roundToInt().coerceIn(12, 72)
                        append("<w:r><w:rPr>")
                        if (r.bold) append("<w:b/>")
                        if (r.italic) append("<w:i/>")
                        if (r.underline) append("""<w:u w:val="single"/>""")
                        append("""<w:sz w:val="$szHalfPt"/></w:rPr><w:t xml:space="preserve">${escapeXml(r.text)}</w:t></w:r>""")
                    }
                    append("</w:p>")
                }
                is DocxEditableBlock.Table -> {
                    val cols = block.effectiveColumnCount()
                    val colW = (contentW / cols).coerceAtLeast(400)
                    append("<w:tbl>")
                    block.rows.forEach { row ->
                        append("<w:tr>")
                        for (c in 0 until cols) {
                            append("""<w:tc><w:tcPr><w:tcW w:w="$colW" w:type="dxa"/></w:tcPr><w:p><w:r><w:t xml:space="preserve">${escapeXml(row.getOrNull(c).orEmpty())}</w:t></w:r></w:p></w:tc>""")
                        }
                        append("</w:tr>")
                    }
                    append("</w:tbl>")
                }
            }
        }
        append("""<w:sectPr><w:pgSz w:w="$pageW" w:h="$pageH"${if (document.isLandscape) " w:orient=\"landscape\"" else ""}/></w:sectPr></w:body></w:document>""")
    }

    private fun writeEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\n' || ch == '\t') append(ch)
            }
        }
    }
}
