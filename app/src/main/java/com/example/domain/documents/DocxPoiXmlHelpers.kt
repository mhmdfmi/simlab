package com.example.domain.documents

import org.apache.poi.xwpf.usermodel.TableWidthType
import org.apache.poi.xwpf.usermodel.XWPFTable
import org.apache.poi.xwpf.usermodel.XWPFTableCell
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

internal data class DocxStyleDefaults(
    val fontFamily: String = "",
    val fontSizePt: Float = 0f,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val colorHex: String = "",
    val align: DocxTextAlign? = null,
    val spaceBeforePt: Float? = null,
    val spaceAfterPt: Float? = null,
    val lineSpacingMultiple: Float? = null
)

/**
 * Pure standard-DOM OOXML helpers that parse `xmlObject.xmlText()` through an anti-XXE
 * `DocumentBuilderFactory` (avoiding XMLBeans `domNode` "DOM Level 3 Not implemented" crashes on Android).
 * Writes use pure public Apache POI `XWPFTable` / `XWPFTableCell` APIs.
 */
internal object DocxPoiXmlHelpers {
    private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"

    private val threadLocalBuilder = object : ThreadLocal<DocumentBuilderFactory>() {
        override fun initialValue(): DocumentBuilderFactory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
    }

    /** Safely parses an OOXML fragment (`xmlObject.xmlText()`) into a standard `org.w3c.dom.Element`. */
    fun parseXmlFragment(xmlText: String?): Element? {
        val raw = xmlText?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching {
            val wrapped = if (raw.contains("xmlns:w=")) {
                raw
            } else {
                "<root xmlns:w=\"$W_NS\">$raw</root>"
            }
            val builder = threadLocalBuilder.get()!!.newDocumentBuilder()
            val doc = builder.parse(ByteArrayInputStream(wrapped.toByteArray(StandardCharsets.UTF_8)))
            val el = doc.documentElement
            if (el.nodeName == "root") firstElementChild(el) else el
        }.getOrNull()
    }

    private fun firstElementChild(parent: Node?): Element? {
        val list = parent?.childNodes ?: return null
        for (i in 0 until list.length) {
            val n = list.item(i)
            if (n.nodeType == Node.ELEMENT_NODE) return n as Element
        }
        return null
    }

    fun firstChild(parent: Node?, localName: String): Element? {
        val children = parent?.childNodes ?: return null
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && localNameOf(n) == localName) {
                return n as Element
            }
        }
        return null
    }

    fun allChildren(parent: Node?, localName: String): List<Element> {
        val children = parent?.childNodes ?: return emptyList()
        val out = mutableListOf<Element>()
        for (i in 0 until children.length) {
            val n = children.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && localNameOf(n) == localName) {
                out += n as Element
            }
        }
        return out
    }

    fun localNameOf(node: Node): String =
        node.localName ?: node.nodeName.substringAfter(':')

    fun attr(el: Element?, localName: String): String {
        if (el == null) return ""
        return el.getAttributeNS(W_NS, localName).orEmpty()
            .ifBlank { el.getAttribute("w:$localName").orEmpty() }
            .ifBlank { el.getAttribute(localName).orEmpty() }
            .trim()
    }

    fun attrInt(el: Element?, localName: String): Int? =
        attr(el, localName).toIntOrNull()

    fun parseColorHex(raw: String): String {
        val clean = raw.trim().removePrefix("#")
        if (clean.isEmpty() || clean.equals("auto", true) || clean.equals("none", true)) return ""
        return if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            clean.uppercase(Locale.ROOT)
        } else ""
    }

    fun parseAlign(raw: String): DocxTextAlign? = when (raw.lowercase(Locale.ROOT)) {
        "center" -> DocxTextAlign.CENTER
        "right", "end" -> DocxTextAlign.RIGHT
        "both", "distribute" -> DocxTextAlign.JUSTIFY
        "left", "start" -> DocxTextAlign.LEFT
        else -> null
    }

    fun parsePageSizeAndOrientation(sectPrEl: Element?): Triple<Int, Int, Boolean> {
        val pgSz = firstChild(sectPrEl, "pgSz")
        val w = attrInt(pgSz, "w") ?: DocxPaperSize.A4.shortTwips
        val h = attrInt(pgSz, "h") ?: DocxPaperSize.A4.longTwips
        val orient = attr(pgSz, "orient")
        val isLandscape = orient.equals("landscape", true) || (w > h && !orient.equals("portrait", true))
        return Triple(w.coerceAtLeast(1000), h.coerceAtLeast(1000), isLandscape)
    }

    fun parseMargins(sectPrEl: Element?): DocxPageMarginsTwips {
        val pgMar = firstChild(sectPrEl, "pgMar") ?: return DocxPageMarginsTwips()
        return DocxPageMarginsTwips(
            top = attrInt(pgMar, "top") ?: 1440,
            bottom = attrInt(pgMar, "bottom") ?: 1440,
            left = attrInt(pgMar, "left") ?: 1440,
            right = attrInt(pgMar, "right") ?: 1440,
            header = attrInt(pgMar, "header") ?: 720,
            footer = attrInt(pgMar, "footer") ?: 720
        )
    }

    fun parseTableGridWeights(tbl: XWPFTable): Pair<List<Float>, Float> {
        val tblEl = parseXmlFragment(runCatching { tbl.ctTbl?.xmlText() }.getOrNull())
        val tblGrid = firstChild(tblEl, "tblGrid")
        val gridCols = allChildren(tblGrid, "gridCol").mapNotNull { el ->
            attrInt(el, "w")?.takeIf { it > 0 }?.toFloat()
        }
        val weights = if (gridCols.isNotEmpty()) {
            val total = gridCols.sum()
            if (total > 0f) gridCols.map { it / total } else emptyList()
        } else {
            emptyList()
        }

        val tblPr = firstChild(tblEl, "tblPr")
        val tblWEl = firstChild(tblPr, "tblW")
        val tblWType = attr(tblWEl, "type")
        val tblWVal = attrInt(tblWEl, "w") ?: 0
        val widthPct = when {
            tblWType.equals("pct", true) && tblWVal > 0 -> (tblWVal / 5000f).coerceIn(0.35f, 1.0f)
            tblWType.equals("dxa", true) && tblWVal > 0 -> (tblWVal / 9026f).coerceIn(0.35f, 1.0f)
            else -> 1.0f
        }
        return weights to widthPct
    }

    fun parseTableAlign(tbl: XWPFTable): DocxTextAlign {
        val tblEl = parseXmlFragment(runCatching { tbl.ctTbl?.xmlText() }.getOrNull())
        val tblPr = firstChild(tblEl, "tblPr")
        val jcVal = attr(firstChild(tblPr, "jc"), "val")
        return parseAlign(jcVal) ?: DocxTextAlign.LEFT
    }

    fun parseTableDefaultBorders(tbl: XWPFTable): Pair<DocxCellBorders, Pair<DocxBorderEdge?, DocxBorderEdge?>> {
        val tblEl = parseXmlFragment(runCatching { tbl.ctTbl?.xmlText() }.getOrNull())
        val tblPr = firstChild(tblEl, "tblPr")
        val tblBorders = firstChild(tblPr, "tblBorders")
        val outer = DocxCellBorders(
            top = parseBorderEdge(firstChild(tblBorders, "top")),
            bottom = parseBorderEdge(firstChild(tblBorders, "bottom")),
            left = parseBorderEdge(firstChild(tblBorders, "left") ?: firstChild(tblBorders, "start")),
            right = parseBorderEdge(firstChild(tblBorders, "right") ?: firstChild(tblBorders, "end"))
        )
        val insideH = parseBorderEdge(firstChild(tblBorders, "insideH"))
        val insideV = parseBorderEdge(firstChild(tblBorders, "insideV"))
        return outer to (insideH to insideV)
    }

    fun parseBorderEdge(el: Element?): DocxBorderEdge? {
        if (el == null) return null
        val style = attr(el, "val").ifBlank { "single" }
        if (style.equals("none", true) || style.equals("nil", true)) {
            return DocxBorderEdge(style = "none", widthPt = 0f, colorHex = "")
        }
        val szEighths = attrInt(el, "sz") ?: 4
        val widthPt = (szEighths / 8f).coerceIn(0.25f, 4f)
        val color = parseColorHex(attr(el, "color")).ifBlank { "333333" }
        return DocxBorderEdge(style = style, widthPt = widthPt, colorHex = color)
    }

    fun parseCellProps(
        cell: XWPFTableCell,
        rowIdx: Int,
        rowCount: Int,
        colIdx: Int,
        colCount: Int,
        tblOuter: DocxCellBorders,
        insideH: DocxBorderEdge?,
        insideV: DocxBorderEdge?
    ): Triple<String, DocxCellBorders, Triple<String, Int, Int>> {
        val tcEl = parseXmlFragment(runCatching { cell.ctTc?.xmlText() }.getOrNull())
        val tcPr = firstChild(tcEl, "tcPr")
        val shd = parseColorHex(attr(firstChild(tcPr, "shd"), "fill"))
        val tcW = attrInt(firstChild(tcPr, "tcW"), "w") ?: 0
        val colSpan = (attrInt(firstChild(tcPr, "gridSpan"), "val") ?: 1).coerceIn(1, 20)
        val vAlign = attr(firstChild(tcPr, "vAlign"), "val").lowercase(Locale.ROOT).ifBlank { "top" }

        val tcBorders = firstChild(tcPr, "tcBorders")
        val defaultBorder = DocxBorderEdge("single", 0.5f, "334155")
        val topBorder = parseBorderEdge(firstChild(tcBorders, "top"))
            ?: (if (rowIdx == 0) tblOuter.top else insideH)
            ?: defaultBorder
        val bottomBorder = parseBorderEdge(firstChild(tcBorders, "bottom"))
            ?: (if (rowIdx == rowCount - 1) tblOuter.bottom else insideH)
            ?: defaultBorder
        val leftBorder = parseBorderEdge(firstChild(tcBorders, "left") ?: firstChild(tcBorders, "start"))
            ?: (if (colIdx == 0) tblOuter.left else insideV)
            ?: defaultBorder
        val rightBorder = parseBorderEdge(firstChild(tcBorders, "right") ?: firstChild(tcBorders, "end"))
            ?: (if (colIdx + colSpan >= colCount) tblOuter.right else insideV)
            ?: defaultBorder

        val borders = DocxCellBorders(
            top = topBorder,
            bottom = bottomBorder,
            left = leftBorder,
            right = rightBorder
        )
        return Triple(shd, borders, Triple(vAlign, colSpan, tcW))
    }

    fun hasLastRenderedPageBreak(runEl: Element?): Boolean =
        firstChild(runEl, "lastRenderedPageBreak") != null

    fun hasPageBreakInsideRun(runEl: Element?): Boolean =
        allChildren(runEl, "br").any { attr(it, "type").equals("page", true) }

    fun runHighlightHex(runEl: Element?): String {
        val rPr = firstChild(runEl, "rPr") ?: return ""
        return when (attr(firstChild(rPr, "highlight"), "val").lowercase(Locale.ROOT)) {
            "yellow" -> "FEF08A"
            "green" -> "BBF7D0"
            "cyan" -> "A5F3FC"
            "magenta" -> "F5D0FE"
            "blue" -> "BFDBFE"
            "red" -> "FECACA"
            "lightgray" -> "E5E7EB"
            else -> ""
        }
    }

    fun runVerticalAlign(runEl: Element?): Pair<Boolean, Boolean> {
        val rPr = firstChild(runEl, "rPr") ?: return false to false
        val v = attr(firstChild(rPr, "vertAlign"), "val").lowercase(Locale.ROOT)
        return (v == "superscript") to (v == "subscript")
    }

    fun runHasExplicitBoolFlag(runEl: Element?, flagLocalName: String): Boolean =
        firstChild(firstChild(runEl, "rPr"), flagLocalName) != null

    fun parseRunFontFamily(runEl: Element?): String {
        val rPr = firstChild(runEl, "rPr") ?: return ""
        val rFonts = firstChild(rPr, "rFonts") ?: return ""
        return attr(rFonts, "ascii").ifBlank { attr(rFonts, "hAnsi") }.ifBlank { attr(rFonts, "cs") }
    }

    fun parseRunSizeHalfPt(runEl: Element?): Float? {
        val rPr = firstChild(runEl, "rPr") ?: return null
        val sz = attr(firstChild(rPr, "sz"), "val").toFloatOrNull()
            ?: attr(firstChild(rPr, "szCs"), "val").toFloatOrNull()
        return sz?.takeIf { it > 0f }?.let { (it / 2f).coerceIn(6f, 72f) }
    }

    fun parseDocDefaultsAndStyles(stylesRootNode: Node?): Map<String, DocxStyleDefaults> {
        val out = mutableMapOf<String, DocxStyleDefaults>()
        if (stylesRootNode == null) return out

        val docDefaults = firstChild(stylesRootNode, "docDefaults")
        val rPrDef = firstChild(firstChild(docDefaults, "rPrDefault"), "rPr")
        val pPrDef = firstChild(firstChild(docDefaults, "pPrDefault"), "pPr")
        out["__default__"] = extractStyleDefaults(rPrDef, pPrDef)

        for (styleEl in allChildren(stylesRootNode, "style")) {
            val styleId = attr(styleEl, "styleId")
            if (styleId.isBlank()) continue
            val rPr = firstChild(styleEl, "rPr")
            val pPr = firstChild(styleEl, "pPr")
            out[styleId] = extractStyleDefaults(rPr, pPr)
        }
        return out
    }

    private fun extractStyleDefaults(rPr: Element?, pPr: Element?): DocxStyleDefaults {
        val rFonts = firstChild(rPr, "rFonts")
        val font = attr(rFonts, "ascii").ifBlank { attr(rFonts, "hAnsi") }
        val szHalf = attr(firstChild(rPr, "sz"), "val").toFloatOrNull()
        val fontSizePt = szHalf?.takeIf { it > 0f }?.div(2f) ?: 0f
        val bEl = firstChild(rPr, "b")
        val bold = if (bEl != null) {
            val v = attr(bEl, "val")
            !(v.equals("0", true) || v.equals("false", true))
        } else null
        val iEl = firstChild(rPr, "i")
        val italic = if (iEl != null) {
            val v = attr(iEl, "val")
            !(v.equals("0", true) || v.equals("false", true))
        } else null
        val color = parseColorHex(attr(firstChild(rPr, "color"), "val"))
        val align = parseAlign(attr(firstChild(pPr, "jc"), "val"))
        val spacing = firstChild(pPr, "spacing")
        val beforePt = attrInt(spacing, "before")?.let { it / 20f }
        val afterPt = attrInt(spacing, "after")?.let { it / 20f }
        val lineVal = attrInt(spacing, "line")
        val lineRule = attr(spacing, "lineRule")
        val lineMult = if (lineVal != null && lineVal > 0) {
            if (lineRule.equals("auto", true) || lineRule.isBlank()) (lineVal / 240f).coerceIn(0.85f, 3.0f) else null
        } else null
        return DocxStyleDefaults(
            fontFamily = font,
            fontSizePt = fontSizePt,
            bold = bold,
            italic = italic,
            colorHex = color,
            align = align,
            spaceBeforePt = beforePt,
            spaceAfterPt = afterPt,
            lineSpacingMultiple = lineMult
        )
    }

    /** Writes table column grid widths via typed XMLBeans `CT_TblGrid` (no DOM Level 3 dependency). */
    fun writeTableGridWidths(tbl: XWPFTable, weights: List<Float>, contentWidthTwips: Int) {
        if (weights.isEmpty() || contentWidthTwips <= 0) return
        val sum = weights.sum().takeIf { it > 0f } ?: return
        runCatching {
            val ctTbl = tbl.ctTbl ?: return
            val tblGrid = ctTbl.tblGrid ?: ctTbl.addNewTblGrid()
            while (tblGrid.sizeOfGridColArray() > 0) {
                tblGrid.removeGridCol(0)
            }
            weights.forEach { w ->
                val colTwips = ((w / sum) * contentWidthTwips).toInt().coerceAtLeast(360)
                tblGrid.addNewGridCol().w = java.math.BigInteger.valueOf(colTwips.toLong())
            }
            tbl.setWidthType(TableWidthType.DXA)
            tbl.width = contentWidthTwips
        }
    }

    /** Writes cell shading, DXA width, and vertical alignment via pure Apache POI APIs. */
    fun writeCellShadingAndWidth(cell: XWPFTableCell, shadingHex: String, widthTwips: Int, vAlign: String) {
        runCatching {
            if (widthTwips > 0) {
                cell.setWidthType(TableWidthType.DXA)
                cell.setWidth(widthTwips.toString())
            }
            val cleanShd = parseColorHex(shadingHex)
            if (cleanShd.isNotEmpty()) {
                cell.color = cleanShd
            }
            cell.verticalAlignment = when (vAlign.lowercase(Locale.ROOT)) {
                "center" -> XWPFTableCell.XWPFVertAlign.CENTER
                "bottom" -> XWPFTableCell.XWPFVertAlign.BOTTOM
                else -> XWPFTableCell.XWPFVertAlign.TOP
            }
        }
    }

    /** Writes table-level borders cleanly via public Apache POI `XWPFTable.set*Border`. */
    fun writeTableBorders(tbl: XWPFTable, borders: DocxCellBorders) {
        runCatching {
            val edge = borders.top ?: borders.bottom ?: borders.left ?: borders.right
            val sz = ((edge?.widthPt ?: 0.5f) * 8f).toInt().coerceIn(2, 24)
            val color = parseColorHex(edge?.colorHex.orEmpty()).ifBlank { "334155" }
            val borderType = if (edge?.isVisible == false) XWPFTable.XWPFBorderType.NONE else XWPFTable.XWPFBorderType.SINGLE
            tbl.setTopBorder(borderType, sz, 0, color)
            tbl.setBottomBorder(borderType, sz, 0, color)
            tbl.setLeftBorder(borderType, sz, 0, color)
            tbl.setRightBorder(borderType, sz, 0, color)
            tbl.setInsideHBorder(borderType, sz, 0, color)
            tbl.setInsideVBorder(borderType, sz, 0, color)
        }
    }

    /** Extracts `(widthPt, heightPt)` from a drawing/pict element's EMU extent if available. */
    fun extractPictureSizePt(runEl: Element?): Pair<Float, Float>? {
        if (runEl == null) return null
        val queue = ArrayDeque<Node>()
        queue.add(runEl)
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            if (cur.nodeType == Node.ELEMENT_NODE && localNameOf(cur) == "extent") {
                val el = cur as Element
                val cx = attr(el, "cx").toLongOrNull()
                val cy = attr(el, "cy").toLongOrNull()
                if (cx != null && cy != null && cx > 0L && cy > 0L) {
                    return (cx / 12700f) to (cy / 12700f)
                }
            }
            val ch = cur.childNodes
            for (i in 0 until ch.length) queue.add(ch.item(i))
        }
        return null
    }
}
