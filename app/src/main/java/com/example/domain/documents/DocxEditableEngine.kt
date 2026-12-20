package com.example.domain.documents

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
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
        val isHeading: Boolean = false,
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
)

/**
 * Pure-Kotlin OOXML (.docx) structured reader & writer.
 * Parses `word/document.xml` safely (XXE/DTD disabled, bounded ZIP read) into editable
 * paragraphs, tables, and page breaks, and writes Word/LibreOffice/WPS-compatible `.docx`.
 */
object DocxEditableEngine {

    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private const val MAX_DOC_XML_BYTES = 12 * 1024 * 1024
    private const val PAGE_SHORT_TWIPS = 11906
    private const val PAGE_LONG_TWIPS = 16838
    private const val DEFAULT_MARGIN_TWIPS = 1134 // ~2 cm

    fun parseFile(file: File): DocxEditableDocument {
        if (!file.exists() || !file.isFile) return DocxEditableDocument()
        var docXmlBytes: ByteArray? = null
        var footerText = ""
        ZipInputStream(FileInputStream(file)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val name = entry.name.replace('\\', '/').trimStart('/')
                when {
                    name.equals("word/document.xml", true) -> {
                        docXmlBytes = readBounded(zip, MAX_DOC_XML_BYTES)
                    }
                    name.startsWith("word/footer", true) && name.endsWith(".xml", true) && footerText.isBlank() -> {
                        val fBytes = readBounded(zip, 512 * 1024)
                        footerText = extractFooterText(fBytes)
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
                    if (containsPageBreak(el)) {
                        val textPart = extractParagraphText(el)
                        if (textPart.isNotBlank()) {
                            blocks += parseParagraphBlock(el, textPart)
                        }
                        blocks += DocxEditableBlock.PageBreak()
                    } else {
                        val textPart = extractParagraphText(el)
                        if (textPart.isNotBlank()) {
                            blocks += parseParagraphBlock(el, textPart)
                        }
                    }
                }
                "tbl" -> {
                    val rows = extractTableRows(child as Element)
                    if (rows.isNotEmpty()) {
                        val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
                        val normalizedRows = rows.map { row ->
                            if (row.size < maxCols) row + List(maxCols - row.size) { "" } else row
                        }
                        blocks += DocxEditableBlock.Table(
                            rows = normalizedRows,
                            hasHeaderRow = normalizedRows.size >= 2
                        )
                    }
                }
            }
        }
        return DocxEditableDocument(
            isLandscape = isLandscape,
            blocks = blocks,
            footerText = footerText
        )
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
        var sizePt = 11f
        var align = DocxTextAlign.LEFT
        var isHeading = false

        val pPr = firstChildByLocalName(pEl, "pPr")
        if (pPr != null) {
            val pStyle = firstChildByLocalName(pPr, "pStyle")
            val styleVal = pStyle?.getAttributeNS(W_NS, "val").orEmpty()
                .ifBlank { pStyle?.getAttribute("w:val").orEmpty() }
            if (styleVal.startsWith("Heading", true) || styleVal.equals("Title", true)) {
                isHeading = true
                bold = true
                sizePt = if (styleVal.equals("Title", true)) 15f else 13f
            }
            val jc = firstChildByLocalName(pPr, "jc")
            val jcVal = jc?.getAttributeNS(W_NS, "val").orEmpty()
                .ifBlank { jc?.getAttribute("w:val").orEmpty() }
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
            val sz = firstChildByLocalName(rPr, "sz")
            val halfPtVal = sz?.getAttributeNS(W_NS, "val")?.toFloatOrNull()
                ?: sz?.getAttribute("w:val")?.toFloatOrNull()
            if (halfPtVal != null && halfPtVal > 0f) {
                sizePt = (halfPtVal / 2f).coerceIn(7f, 28f)
                if (sizePt >= 13f && bold) isHeading = true
            }
        }

        return DocxEditableBlock.Paragraph(
            text = text,
            bold = bold,
            italic = italic,
            isHeading = isHeading,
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
                        val brType = (n as Element).getAttributeNS(W_NS, "type")
                            .ifBlank { n.getAttribute("w:type") }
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
            if (tr.nodeType != Node.ELEMENT_NODE) continue
            if ((tr.localName ?: tr.nodeName.substringAfter(':')) != "tr") continue
            val rowCells = mutableListOf<String>()
            val tcNodes = tr.childNodes
            for (c in 0 until tcNodes.length) {
                val tc = tcNodes.item(c)
                if (tc.nodeType != Node.ELEMENT_NODE) continue
                if ((tc.localName ?: tc.nodeName.substringAfter(':')) != "tc") continue
                val pEls = (tc as Element).getElementsByTagNameNS(W_NS, "p")
                val lines = buildList {
                    for (pIdx in 0 until pEls.length) {
                        val line = extractParagraphText(pEls.item(pIdx) as Element)
                        if (line.isNotBlank()) add(line)
                    }
                }
                rowCells += lines.joinToString("\n")
            }
            if (rowCells.any { it.isNotBlank() } || rowCells.isNotEmpty()) {
                rows += rowCells
            }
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
        buildString {
            for (i in 0 until tNodes.length) {
                append(tNodes.item(i).textContent.orEmpty())
            }
        }.trim()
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

    fun writeFile(document: DocxEditableDocument, outputFile: File) {
        FileOutputStream(outputFile).use { fos ->
            write(document, fos)
            fos.flush()
        }
    }

    fun write(document: DocxEditableDocument, outputStream: OutputStream) {
        val pageW = if (document.isLandscape) PAGE_LONG_TWIPS else PAGE_SHORT_TWIPS
        val pageH = if (document.isLandscape) PAGE_SHORT_TWIPS else PAGE_LONG_TWIPS
        val contentW = pageW - (DEFAULT_MARGIN_TWIPS * 2)

        ZipOutputStream(outputStream).use { zip ->
            writeEntry(zip, "[Content_Types].xml", buildContentTypesXml())
            writeEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeEntry(zip, "word/_rels/document.xml.rels", buildDocumentRelsXml())
            writeEntry(zip, "word/styles.xml", buildStylesXml())
            writeEntry(zip, "word/footer1.xml", buildFooterXml(document.footerText, contentW))
            writeEntry(zip, "word/document.xml", buildDocumentXml(document, pageW, pageH, contentW))
        }
    }

    private fun writeEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            val code = ch.code
            val valid = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (!valid) continue
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> append(ch)
            }
        }
    }

    private fun buildContentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
<Default Extension="xml" ContentType="application/xml"/>
<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
<Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>
</Types>"""

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun buildDocumentRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>
</Relationships>"""

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
<w:docDefaults>
<w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/><w:sz w:val="22"/><w:szCs w:val="22"/><w:color w:val="0F172A"/></w:rPr></w:rPrDefault>
<w:pPrDefault><w:pPr><w:spacing w:before="0" w:after="100" w:line="260" w:lineRule="auto"/></w:pPr></w:pPrDefault>
</w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>
<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="28"/><w:szCs w:val="28"/></w:rPr></w:style>
</w:styles>"""

    private fun buildFooterXml(footerText: String, contentW: Int): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
        append("""<w:p><w:pPr><w:jc w:val="right"/><w:spacing w:before="40" w:after="0"/></w:pPr>""")
        if (footerText.isNotBlank()) {
            append("""<w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t xml:space="preserve">${escapeXml(footerText)}  •  </w:t></w:r>""")
        } else {
            val dummy = contentW > 0
            if (dummy) {
                append("""<w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t xml:space="preserve">Halaman </w:t></w:r>""")
            }
        }
        append("""<w:fldSimple w:instr=" PAGE "><w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>""")
        append("""<w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t xml:space="preserve"> / </w:t></w:r>""")
        append("""<w:fldSimple w:instr=" NUMPAGES "><w:r><w:rPr><w:sz w:val="16"/><w:color w:val="64748B"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>""")
        append("</w:p></w:ftr>")
    }

    private fun buildDocumentXml(
        document: DocxEditableDocument,
        pageW: Int,
        pageH: Int,
        contentW: Int
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">""")
        append("<w:body>")

        for (block in document.blocks) {
            when (block) {
                is DocxEditableBlock.PageBreak -> {
                    append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                }
                is DocxEditableBlock.Paragraph -> {
                    val jc = when (block.align) {
                        DocxTextAlign.LEFT -> "left"
                        DocxTextAlign.CENTER -> "center"
                        DocxTextAlign.RIGHT -> "right"
                    }
                    val szHalfPt = ((if (block.isHeading && block.fontSizePt < 13f) 13.5f else block.fontSizePt) * 2f).roundToInt().coerceIn(12, 64)
                    append("<w:p><w:pPr>")
                    if (block.isHeading) append("""<w:pStyle w:val="Heading1"/><w:keepNext/>""")
                    append("""<w:jc w:val="$jc"/>""")
                    append("""<w:spacing w:before="${if (block.isHeading) 120 else 0}" w:after="${if (block.isHeading) 60 else 100}" w:line="260" w:lineRule="auto"/>""")
                    append("</w:pPr>")
                    val lines = block.text.split('\n')
                    lines.forEachIndexed { idx, line ->
                        append("<w:r><w:rPr>")
                        append("""<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>""")
                        if (block.bold || block.isHeading) append("<w:b/>")
                        if (block.italic) append("<w:i/>")
                        append("""<w:sz w:val="$szHalfPt"/><w:szCs w:val="$szHalfPt"/>""")
                        append("""<w:color w:val="${if (block.isHeading) "0F766E" else "0F172A"}"/>""")
                        append("</w:rPr>")
                        if (idx > 0) append("<w:br/>")
                        append("""<w:t xml:space="preserve">${escapeXml(line)}</w:t></w:r>""")
                    }
                    append("</w:p>")
                }
                is DocxEditableBlock.Table -> {
                    val colCount = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                    val colW = (contentW / colCount).coerceAtLeast(400)
                    append("<w:tbl><w:tblPr>")
                    append("""<w:tblW w:w="$contentW" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
                    append("""<w:tblBorders>""")
                    append("""<w:top w:val="single" w:sz="4" w:space="0" w:color="64748B"/>""")
                    append("""<w:left w:val="single" w:sz="4" w:space="0" w:color="64748B"/>""")
                    append("""<w:bottom w:val="single" w:sz="4" w:space="0" w:color="64748B"/>""")
                    append("""<w:right w:val="single" w:sz="4" w:space="0" w:color="64748B"/>""")
                    append("""<w:insideH w:val="single" w:sz="4" w:space="0" w:color="94A3B8"/>""")
                    append("""<w:insideV w:val="single" w:sz="4" w:space="0" w:color="94A3B8"/>""")
                    append("</w:tblBorders>")
                    append("""<w:tblCellMar><w:top w:w="60" w:type="dxa"/><w:bottom w:w="60" w:type="dxa"/><w:left w:w="90" w:type="dxa"/><w:right w:w="90" w:type="dxa"/></w:tblCellMar>""")
                    append("</w:tblPr><w:tblGrid>")
                    repeat(colCount) { append("""<w:gridCol w:w="$colW"/>""") }
                    append("</w:tblGrid>")

                    block.rows.forEachIndexed { rIdx, row ->
                        val isHdr = block.hasHeaderRow && rIdx == 0
                        append("<w:tr><w:trPr>")
                        if (isHdr) append("<w:tblHeader/>")
                        append("<w:cantSplit/></w:trPr>")
                        for (cIdx in 0 until colCount) {
                            val cellText = row.getOrNull(cIdx).orEmpty()
                            append("<w:tc><w:tcPr>")
                            append("""<w:tcW w:w="$colW" w:type="dxa"/>""")
                            if (isHdr) append("""<w:shd w:val="clear" w:color="auto" w:fill="CCFBF1"/>""")
                            append("""<w:vAlign w:val="top"/></w:tcPr>""")
                            val lines = cellText.split('\n').ifEmpty { listOf("") }
                            lines.forEach { ln ->
                                append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"20\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr>")
                                append("<w:r><w:rPr>")
                                append("""<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/>""")
                                if (isHdr) append("<w:b/>")
                                append("""<w:sz w:val="19"/><w:szCs w:val="19"/>""")
                                append("""</w:rPr><w:t xml:space="preserve">${escapeXml(ln)}</w:t></w:r></w:p>""")
                            }
                            append("</w:tc>")
                        }
                        append("</w:tr>")
                    }
                    append("</w:tbl>")
                    append("""<w:p><w:pPr><w:spacing w:before="0" w:after="60"/></w:pPr></w:p>""")
                }
            }
        }

        append("<w:sectPr>")
        append("""<w:footerReference w:type="default" r:id="rId2"/>""")
        if (document.isLandscape) {
            append("""<w:pgSz w:w="$pageW" w:h="$pageH" w:orient="landscape"/>""")
        } else {
            append("""<w:pgSz w:w="$pageW" w:h="$pageH"/>""")
        }
        append("""<w:pgMar w:top="$DEFAULT_MARGIN_TWIPS" w:right="$DEFAULT_MARGIN_TWIPS" w:bottom="$DEFAULT_MARGIN_TWIPS" w:left="$DEFAULT_MARGIN_TWIPS" w:header="567" w:footer="567" w:gutter="0"/>""")
        append("</w:sectPr></w:body></w:document>")
    }
}
