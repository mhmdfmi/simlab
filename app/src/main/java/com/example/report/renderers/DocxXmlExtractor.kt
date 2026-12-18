package com.example.report.renderers

import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.File
import java.io.FileInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

sealed interface DocxFallbackNode {
    data class Paragraph(val text: String, val bold: Boolean = false) : DocxFallbackNode
    data class Table(val rows: List<List<String>>) : DocxFallbackNode
}

data class DocxExtractedPreview(
    val isLandscape: Boolean = false,
    val nodes: List<DocxFallbackNode> = emptyList()
)

/**
 * Pure-JVM fallback extractor that reads `word/document.xml` from a `.docx` ZIP file
 * so SIMLAB's in-app reader can inspect arbitrary `.docx` exports even without a `ReportDocument` instance.
 */
object DocxXmlExtractor {

    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    fun extractPreview(file: File): DocxExtractedPreview {
        if (!file.exists() || !file.isFile) return DocxExtractedPreview()
        var docXmlBytes: ByteArray? = null
        ZipInputStream(FileInputStream(file)).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    docXmlBytes = zip.readBytes()
                    break
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val bytes = docXmlBytes ?: return DocxExtractedPreview()
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val doc = factory.newDocumentBuilder().parse(bytes.inputStream())
        val body = doc.getElementsByTagNameNS(W_NS, "body").item(0)
            ?: doc.documentElement
            ?: return DocxExtractedPreview()

        var isLandscape = false
        val pgSzList = doc.getElementsByTagNameNS(W_NS, "pgSz")
        if (pgSzList.length > 0) {
            val pgSzEl = pgSzList.item(0) as? Element
            val orient = pgSzEl?.getAttributeNS(W_NS, "orient").orEmpty()
            val orientFallback = pgSzEl?.getAttribute("w:orient").orEmpty()
            if (orient.equals("landscape", true) || orientFallback.equals("landscape", true)) {
                isLandscape = true
            }
        }

        val nodes = mutableListOf<DocxFallbackNode>()
        val children = body.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i)
            if (child.nodeType != Node.ELEMENT_NODE) continue
            val local = child.localName ?: child.nodeName.substringAfter(':')
            when (local) {
                "p" -> {
                    val (text, bold) = extractParagraph(child as Element)
                    if (text.isNotBlank()) {
                        nodes += DocxFallbackNode.Paragraph(text = text, bold = bold)
                    }
                }
                "tbl" -> {
                    val tableRows = extractTable(child as Element)
                    if (tableRows.isNotEmpty()) {
                        nodes += DocxFallbackNode.Table(rows = tableRows)
                    }
                }
            }
        }
        return DocxExtractedPreview(isLandscape = isLandscape, nodes = nodes)
    }

    private fun extractParagraph(pEl: Element): Pair<String, Boolean> {
        val sb = StringBuilder()
        var hasBold = false
        val runs = pEl.getElementsByTagNameNS(W_NS, "r")
        for (i in 0 until runs.length) {
            val run = runs.item(i) as? Element ?: continue
            if (run.getElementsByTagNameNS(W_NS, "b").length > 0) {
                hasBold = true
            }
            val texts = run.getElementsByTagNameNS(W_NS, "t")
            for (tIdx in 0 until texts.length) {
                sb.append(texts.item(tIdx).textContent.orEmpty())
            }
        }
        return sb.toString().trim() to hasBold
    }

    private fun extractTable(tblEl: Element): List<List<String>> {
        val rowsOut = mutableListOf<List<String>>()
        val trChildren = tblEl.childNodes
        for (i in 0 until trChildren.length) {
            val tr = trChildren.item(i)
            if (tr.nodeType != Node.ELEMENT_NODE) continue
            val local = tr.localName ?: tr.nodeName.substringAfter(':')
            if (local != "tr") continue
            val rowCells = mutableListOf<String>()
            val tcChildren = tr.childNodes
            for (cIdx in 0 until tcChildren.length) {
                val tc = tcChildren.item(cIdx)
                if (tc.nodeType != Node.ELEMENT_NODE) continue
                val tcLocal = tc.localName ?: tc.nodeName.substringAfter(':')
                if (tcLocal != "tc") continue
                val tcEl = tc as Element
                val pEls = tcEl.getElementsByTagNameNS(W_NS, "p")
                val lines = buildList {
                    for (pIdx in 0 until pEls.length) {
                        val txt = extractParagraph(pEls.item(pIdx) as Element).first
                        if (txt.isNotBlank()) add(txt)
                    }
                }
                rowCells += lines.joinToString("\n")
            }
            if (rowCells.any { it.isNotBlank() }) {
                rowsOut += rowCells
            }
        }
        return rowsOut
    }
}
