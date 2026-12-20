package com.example.domain.documents

import android.util.Log
import org.apache.poi.xwpf.usermodel.BreakType
import org.apache.poi.xwpf.usermodel.IBodyElement
import org.apache.poi.xwpf.usermodel.ParagraphAlignment
import org.apache.poi.xwpf.usermodel.UnderlinePatterns
import org.apache.poi.xwpf.usermodel.XWPFDocument
import org.apache.poi.xwpf.usermodel.XWPFParagraph
import org.apache.poi.xwpf.usermodel.XWPFTable
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STPageOrientation
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigInteger
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.roundToInt

enum class DocxTextAlign {
    LEFT, CENTER, RIGHT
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
        val fontSizePt: Float = 11f
    ) : DocxEditableBlock

    data class Table(
        override val id: String = UUID.randomUUID().toString(),
        val rows: List<List<String>>,
        val hasHeaderRow: Boolean = true
    ) : DocxEditableBlock

    data class PageBreak(
        override val id: String = UUID.randomUUID().toString()
    ) : DocxEditableBlock
}

data class DocxEditableDocument(
    val isLandscape: Boolean = false,
    val blocks: List<DocxEditableBlock> = emptyList(),
    val footerText: String = ""
) {
    /**
     * Splits blocks into virtual A4 pages honoring explicit `PageBreak` blocks and
     * soft overflow limits so WPS-style pager/continuous paper views feel authentic.
     */
    fun paginateIntoPages(): List<List<DocxEditableBlock>> {
        if (blocks.isEmpty()) return listOf(emptyList())
        val pages = mutableListOf<List<DocxEditableBlock>>()
        var current = mutableListOf<DocxEditableBlock>()
        var estUnits = 0

        fun flush() {
            if (current.isNotEmpty()) {
                pages += current.toList()
                current = mutableListOf()
                estUnits = 0
            }
        }

        for (block in blocks) {
            when (block) {
                is DocxEditableBlock.PageBreak -> {
                    flush()
                }
                is DocxEditableBlock.Paragraph -> {
                    val cost = ((block.text.length / 72) + block.text.count { it == '\n' } + 1).coerceAtLeast(1)
                    if (current.isNotEmpty() && estUnits + cost > 36) {
                        flush()
                    }
                    current += block
                    estUnits += cost + if (block.isHeading) 1 else 0
                }
                is DocxEditableBlock.Table -> {
                    val cost = (block.rows.size * 2).coerceAtLeast(2)
                    if (current.isNotEmpty() && estUnits + cost > 36) {
                        flush()
                    }
                    current += block
                    estUnits += cost
                }
            }
        }
        flush()
        return pages.ifEmpty { listOf(emptyList()) }
    }
}

/**
 * OOXML (.docx) reader & writer powered by **Apache POI (`poi-ooxml` `XWPFDocument`)**
 * configured with Aalto StAX for Android `minSdk 24`, plus a safe pure-XML fallback.
 */
object DocxEditableEngine {

    private const val TAG = "DocxEditableEngine"
    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val MAX_DOC_XML_BYTES = 12 * 1024 * 1024
    private const val PAGE_SHORT_TWIPS = 11906
    private const val PAGE_LONG_TWIPS = 16838
    private const val DEFAULT_MARGIN_TWIPS = 1134 // ~2 cm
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
                val isLandscape = runCatching {
                    val sectPr = doc.document.body?.sectPr
                    val orient = sectPr?.pgSz?.orient
                    orient == STPageOrientation.LANDSCAPE
                }.getOrDefault(false)

                val footerText = runCatching {
                    doc.footerList
                        .map { it.text.trim() }
                        .firstOrNull { it.isNotBlank() }
                        .orEmpty()
                }.getOrDefault("")

                val blocks = mutableListOf<DocxEditableBlock>()
                for (element: IBodyElement in doc.bodyElements) {
                    when (element) {
                        is XWPFParagraph -> parsePoiParagraph(element, blocks)
                        is XWPFTable -> parsePoiTable(element)?.let { blocks += it }
                    }
                }
                return DocxEditableDocument(
                    isLandscape = isLandscape,
                    blocks = blocks,
                    footerText = footerText
                )
            }
        }
    }

    private fun parsePoiParagraph(p: XWPFParagraph, outBlocks: MutableList<DocxEditableBlock>) {
        val rawText = p.text.orEmpty()
        val hasPageBreak = runCatching {
            p.runs.any { run ->
                run.ctr?.brList?.any { br -> br.type?.toString().equals("page", ignoreCase = true) } == true
            }
        }.getOrDefault(false)

        if (rawText.isNotBlank()) {
            val styleId = p.style.orEmpty()
            val isHeading = styleId.startsWith("Heading", ignoreCase = true) ||
                styleId.equals("Title", ignoreCase = true)
            val isBullet = runCatching { p.numID != null || p.numFmt != null }.getOrDefault(false)

            var bold = isHeading
            var italic = false
            var underline = false
            var colorHex = ""
            var fontSizePt = if (styleId.equals("Title", ignoreCase = true)) 15f else if (isHeading) 13.5f else 11f

            for (run in p.runs) {
                if (run.isBold) bold = true
                if (run.isItalic) italic = true
                if (run.underline != null && run.underline != UnderlinePatterns.NONE) underline = true
                val rColor = run.color?.trim().orEmpty().removePrefix("#")
                if (rColor.length == 6 && colorHex.isBlank()) colorHex = rColor.uppercase()
                val rSize = run.fontSizeAsDouble
                if (rSize != null && rSize > 0.0) {
                    fontSizePt = rSize.toFloat().coerceIn(8f, 28f)
                    if (fontSizePt >= 13f && bold) {
                        // Treat enlarged bold lines as heading candidates
                    }
                }
            }

            val align = when (p.alignment) {
                ParagraphAlignment.CENTER -> DocxTextAlign.CENTER
                ParagraphAlignment.RIGHT, ParagraphAlignment.END -> DocxTextAlign.RIGHT
                else -> DocxTextAlign.LEFT
            }

            outBlocks += DocxEditableBlock.Paragraph(
                text = rawText.trimEnd(),
                bold = bold,
                italic = italic,
                underline = underline,
                isHeading = isHeading || (fontSizePt >= 13.5f && bold),
                isBullet = isBullet,
                colorHex = colorHex,
                align = align,
                fontSizePt = fontSizePt
            )
        }
        if (hasPageBreak) {
            outBlocks += DocxEditableBlock.PageBreak()
        }
    }

    private fun parsePoiTable(tbl: XWPFTable): DocxEditableBlock.Table? {
        val rawRows = tbl.rows.map { row ->
            row.tableCells.map { cell ->
                cell.paragraphs.joinToString("\n") { it.text.orEmpty().trim() }.trim()
            }
        }
        if (rawRows.isEmpty()) return null
        val maxCols = rawRows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
        val normalized = rawRows.map { r -> if (r.size < maxCols) r + List(maxCols - r.size) { "" } else r }
        return DocxEditableBlock.Table(rows = normalized, hasHeaderRow = normalized.size >= 2)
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
        val pageW = if (document.isLandscape) PAGE_LONG_TWIPS else PAGE_SHORT_TWIPS
        val pageH = if (document.isLandscape) PAGE_SHORT_TWIPS else PAGE_LONG_TWIPS

        XWPFDocument().use { doc ->
            // Configure A4 page dimensions & margins
            val body = doc.document.body
            val sectPr = if (body.isSetSectPr) body.sectPr else body.addNewSectPr()
            val pgSz = if (sectPr.isSetPgSz) sectPr.pgSz else sectPr.addNewPgSz()
            pgSz.w = BigInteger.valueOf(pageW.toLong())
            pgSz.h = BigInteger.valueOf(pageH.toLong())
            if (document.isLandscape) {
                pgSz.orient = STPageOrientation.LANDSCAPE
            }
            val pgMar = if (sectPr.isSetPgMar) sectPr.pgMar else sectPr.addNewPgMar()
            val margin = BigInteger.valueOf(DEFAULT_MARGIN_TWIPS.toLong())
            pgMar.top = margin
            pgMar.bottom = margin
            pgMar.left = margin
            pgMar.right = margin

            for (block in document.blocks) {
                when (block) {
                    is DocxEditableBlock.PageBreak -> {
                        val p = doc.createParagraph()
                        val r = p.createRun()
                        r.addBreak(BreakType.PAGE)
                    }
                    is DocxEditableBlock.Paragraph -> {
                        val p = doc.createParagraph()
                        p.alignment = when (block.align) {
                            DocxTextAlign.LEFT -> ParagraphAlignment.LEFT
                            DocxTextAlign.CENTER -> ParagraphAlignment.CENTER
                            DocxTextAlign.RIGHT -> ParagraphAlignment.RIGHT
                        }
                        if (block.isHeading) {
                            p.style = "Heading1"
                        }
                        val lines = block.text.split('\n')
                        val prefix = if (block.isBullet && !block.text.trimStart().startsWith("•")) "• " else ""
                        lines.forEachIndexed { idx, line ->
                            val run = p.createRun()
                            run.fontFamily = "Calibri"
                            run.isBold = block.bold || block.isHeading
                            run.isItalic = block.italic
                            if (block.underline) run.underline = UnderlinePatterns.SINGLE
                            val safePt = if (block.isHeading && block.fontSizePt < 13f) 13.5 else block.fontSizePt.toDouble()
                            run.fontSize = safePt.roundToInt().coerceIn(8, 36)
                            val cleanHex = block.colorHex.removePrefix("#").trim()
                            run.color = when {
                                cleanHex.length == 6 && cleanHex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' } -> cleanHex.uppercase()
                                block.isHeading -> "0F766E"
                                else -> "0F172A"
                            }
                            if (idx > 0) run.addBreak()
                            run.setText(if (idx == 0) "$prefix$line" else line)
                        }
                    }
                    is DocxEditableBlock.Table -> {
                        val rowCount = block.rows.size.coerceAtLeast(1)
                        val colCount = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                        val table = doc.createTable(rowCount, colCount)
                        block.rows.forEachIndexed { rIdx, rowValues ->
                            val row = table.getRow(rIdx) ?: return@forEachIndexed
                            val isHdr = block.hasHeaderRow && rIdx == 0
                            for (cIdx in 0 until colCount) {
                                val cell = row.getCell(cIdx) ?: continue
                                if (isHdr) cell.color = "CCFBF1"
                                val text = rowValues.getOrNull(cIdx).orEmpty()
                                val cp = cell.paragraphs.firstOrNull() ?: cell.addParagraph()
                                val run = cp.createRun()
                                run.fontFamily = "Calibri"
                                run.fontSize = 10
                                run.isBold = isHdr
                                run.setText(text)
                            }
                        }
                    }
                }
            }

            if (document.footerText.isNotBlank()) {
                val footer = doc.createFooter(org.apache.poi.wp.usermodel.HeaderFooterType.DEFAULT)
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

    // --- Safe XML Fallback (used only if Apache POI encounters a malformed archive) ---

    private fun parseFileLegacyXml(file: File): DocxEditableDocument {
        var docXmlBytes: ByteArray? = null
        var footerText = ""
        ZipInputStream(FileInputStream(file)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').trimStart('/')
                when {
                    name.equals("word/document.xml", true) -> docXmlBytes = readBounded(zip, MAX_DOC_XML_BYTES)
                    name.startsWith("word/footer", true) && name.endsWith(".xml", true) && footerText.isBlank() -> {
                        footerText = extractFooterText(readBounded(zip, 512 * 1024))
                    }
                }
                zip.closeEntry()
            }
        }
        val bytes = docXmlBytes ?: return DocxEditableDocument()
        return parseDocumentXml(bytes, footerText)
    }

    private fun parseDocumentXml(bytes: ByteArray, footerText: String): DocxEditableDocument {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = factory.newDocumentBuilder().parse(bytes.inputStream())
        val body = doc.getElementsByTagNameNS(W_NS, "body").item(0) ?: doc.documentElement
            ?: return DocxEditableDocument()

        var isLandscape = false
        val pgSzList = doc.getElementsByTagNameNS(W_NS, "pgSz")
        if (pgSzList.length > 0) {
            val pgSz = pgSzList.item(0) as? Element
            val orient = pgSz?.getAttributeNS(W_NS, "orient").orEmpty()
                .ifBlank { pgSz?.getAttribute("w:orient").orEmpty() }
            isLandscape = orient.equals("landscape", true)
        }

        val blocks = mutableListOf<DocxEditableBlock>()
        val children = body.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val local = child.localName ?: child.nodeName.substringAfter(':')
            when (local) {
                "p" -> {
                    val el = child as Element
                    val textPart = extractParagraphText(el)
                    if (textPart.isNotBlank()) blocks += parseParagraphBlock(el, textPart)
                    if (containsPageBreak(el)) blocks += DocxEditableBlock.PageBreak()
                }
                "tbl" -> {
                    val rows = extractTableRows(child as Element)
                    if (rows.isNotEmpty()) {
                        val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
                        val normalizedRows = rows.map { row ->
                            if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
                        }
                        blocks += DocxEditableBlock.Table(rows = normalizedRows, hasHeaderRow = normalizedRows.size >= 2)
                    }
                }
            }
        }
        return DocxEditableDocument(isLandscape = isLandscape, blocks = blocks, footerText = footerText)
    }

    private fun containsPageBreak(pEl: Element): Boolean {
        val breaks = pEl.getElementsByTagNameNS(W_NS, "br")
        for (i in 0 until breaks.length) {
            val br = breaks.item(i) as? Element ?: continue
            val t = br.getAttributeNS(W_NS, "type").ifBlank { br.getAttribute("w:type") }
            if (t.equals("page", true)) return true
        }
        return false
    }

    private fun parseParagraphBlock(pEl: Element, text: String): DocxEditableBlock.Paragraph {
        var bold = false
        var italic = false
        var underline = false
        var colorHex = ""
        var sizePt = 11f
        var align = DocxTextAlign.LEFT
        var isHeading = false
        var isBullet = false

        val pPr = firstChildByLocalName(pEl, "pPr")
        if (pPr != null) {
            val pStyle = firstChildByLocalName(pPr, "pStyle")
            val styleVal = pStyle?.getAttributeNS(W_NS, "val").orEmpty().ifBlank { pStyle?.getAttribute("w:val").orEmpty() }
            if (styleVal.startsWith("Heading", true) || styleVal.equals("Title", true)) {
                isHeading = true
                bold = true
                sizePt = if (styleVal.equals("Title", true)) 15f else 13f
            }
            if (firstChildByLocalName(pPr, "numPr") != null) isBullet = true
            val jc = firstChildByLocalName(pPr, "jc")
            val jcVal = jc?.getAttributeNS(W_NS, "val").orEmpty().ifBlank { jc?.getAttribute("w:val").orEmpty() }
            align = when (jcVal.lowercase()) {
                "center" -> DocxTextAlign.CENTER
                "right", "end" -> DocxTextAlign.RIGHT
                else -> DocxTextAlign.LEFT
            }
        }
        val runs = pEl.getElementsByTagNameNS(W_NS, "r")
        for (i in 0 until runs.length) {
            val run = runs.item(i) as? Element ?: continue
            val rPr = firstChildByLocalName(run, "rPr") ?: continue
            if (firstChildByLocalName(rPr, "b") != null) bold = true
            if (firstChildByLocalName(rPr, "i") != null) italic = true
            if (firstChildByLocalName(rPr, "u") != null) underline = true
            val colorEl = firstChildByLocalName(rPr, "color")
            val cVal = colorEl?.getAttributeNS(W_NS, "val").orEmpty().ifBlank { colorEl?.getAttribute("w:val").orEmpty() }
            if (cVal.length == 6 && colorHex.isBlank()) colorHex = cVal.uppercase()
            val sz = firstChildByLocalName(rPr, "sz")
            val halfPtVal = sz?.getAttributeNS(W_NS, "val")?.toFloatOrNull() ?: sz?.getAttribute("w:val")?.toFloatOrNull()
            if (halfPtVal != null && halfPtVal > 0f) sizePt = (halfPtVal / 2f).coerceIn(7f, 28f)
        }
        return DocxEditableBlock.Paragraph(
            text = text,
            bold = bold,
            italic = italic,
            underline = underline,
            isHeading = isHeading,
            isBullet = isBullet,
            colorHex = colorHex,
            align = align,
            fontSizePt = sizePt
        )
    }

    private fun extractParagraphText(pEl: Element): String {
        val sb = StringBuilder()
        val runs = pEl.getElementsByTagNameNS(W_NS, "r")
        for (i in 0 until runs.length) {
            val run = runs.item(i) as? Element ?: continue
            val nodes = run.childNodes
            for (j in 0 until nodes.length) {
                val n = nodes.item(j)
                if (n.nodeType != Node.ELEMENT_NODE) continue
                val local = n.localName ?: n.nodeName.substringAfter(':')
                when (local) {
                    "t" -> sb.append(n.textContent.orEmpty())
                    "tab" -> sb.append('\t')
                    "br" -> {
                        val brType = (n as Element).getAttributeNS(W_NS, "type").ifBlank { n.getAttribute("w:type") }
                        if (!brType.equals("page", true)) sb.append('\n')
                    }
                }
            }
        }
        return sb.toString().trim()
    }

    private fun extractTableRows(tblEl: Element): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val children = tblEl.childNodes
        for (i in 0 until children.length) {
            val tr = children.item(i)
            if (tr.nodeType != Node.ELEMENT_NODE || (tr.localName ?: tr.nodeName.substringAfter(':')) != "tr") continue
            val rowCells = mutableListOf<String>()
            val tcNodes = tr.childNodes
            for (c in 0 until tcNodes.length) {
                val tc = tcNodes.item(c)
                if (tc.nodeType != Node.ELEMENT_NODE || (tc.localName ?: tc.nodeName.substringAfter(':')) != "tc") continue
                val pEls = (tc as Element).getElementsByTagNameNS(W_NS, "p")
                rowCells += buildList {
                    for (pIdx in 0 until pEls.length) {
                        val line = extractParagraphText(pEls.item(pIdx) as Element)
                        if (line.isNotBlank()) add(line)
                    }
                }.joinToString("\n")
            }
            if (rowCells.isNotEmpty()) rows += rowCells
        }
        return rows
    }

    private fun extractFooterText(bytes: ByteArray): String = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = factory.newDocumentBuilder().parse(bytes.inputStream())
        val tNodes = doc.getElementsByTagNameNS(W_NS, "t")
        buildString { for (i in 0 until tNodes.length) append(tNodes.item(i).textContent.orEmpty()) }.trim()
    }.getOrDefault("")

    private fun firstChildByLocalName(parent: Element, localName: String): Element? {
        val list = parent.childNodes
        for (i in 0 until list.length) {
            val node = list.item(i)
            if (node.nodeType == Node.ELEMENT_NODE && (node.localName ?: node.nodeName.substringAfter(':')) == localName) {
                return node as Element
            }
        }
        return null
    }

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
        val pageW = if (document.isLandscape) PAGE_LONG_TWIPS else PAGE_SHORT_TWIPS
        val pageH = if (document.isLandscape) PAGE_SHORT_TWIPS else PAGE_LONG_TWIPS
        val contentW = pageW - (DEFAULT_MARGIN_TWIPS * 2)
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
                is DocxEditableBlock.Paragraph -> {
                    val jc = when (block.align) {
                        DocxTextAlign.LEFT -> "left"
                        DocxTextAlign.CENTER -> "center"
                        DocxTextAlign.RIGHT -> "right"
                    }
                    val szHalfPt = (block.fontSizePt * 2f).roundToInt().coerceIn(12, 64)
                    append("<w:p><w:pPr>")
                    if (block.isHeading) append("""<w:pStyle w:val="Heading1"/>""")
                    append("""<w:jc w:val="$jc"/></w:pPr><w:r><w:rPr>""")
                    if (block.bold || block.isHeading) append("<w:b/>")
                    if (block.italic) append("<w:i/>")
                    if (block.underline) append("""<w:u w:val="single"/>""")
                    append("""<w:sz w:val="$szHalfPt"/></w:rPr><w:t xml:space="preserve">${escapeXml(block.text)}</w:t></w:r></w:p>""")
                }
                is DocxEditableBlock.Table -> {
                    val cols = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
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
