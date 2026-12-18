package com.example.report.renderers

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.min
import kotlin.math.roundToInt
import com.example.report.shared.CellAlign
import com.example.report.shared.CellParagraph
import com.example.report.shared.Orientation
import com.example.report.shared.ReportBlock
import com.example.report.shared.ReportCell
import com.example.report.shared.ReportDocument
import com.example.report.shared.ReportPalette
import com.example.report.shared.SignerMode
import com.example.report.shared.VerticalAlign

/**
 * Pure-JVM OpenXML (.docx) writer producing Word/LibreOffice/WPS-compatible documents
 * with fixed grid tables, repeating headers, cantSplit/keepNext protection, inline EMU images,
 * and PAGE/NUMPAGES footer fields.
 */
object DocxReportWriter {

    private const val PAGE_SHORT_TWIPS = 11906
    private const val PAGE_LONG_TWIPS = 16838
    private const val TWIPS_PER_CM = 566.9291f
    private const val EMU_PER_CM = 360_000L
    private const val FONT_NAME = "Times New Roman"

    private data class MediaEntry(
        val key: String,
        val rId: String,
        val fileName: String,
        val ext: String,
        val bytes: ByteArray,
        val widthPx: Int,
        val heightPx: Int
    )

    fun writeToBytes(document: ReportDocument): ByteArray {
        val baos = ByteArrayOutputStream()
        write(document, baos)
        return baos.toByteArray()
    }

    fun write(document: ReportDocument, outputStream: OutputStream) {
        val isLandscape = document.orientation == Orientation.LANDSCAPE
        val pageWidthTwips = if (isLandscape) PAGE_LONG_TWIPS else PAGE_SHORT_TWIPS
        val pageHeightTwips = if (isLandscape) PAGE_SHORT_TWIPS else PAGE_LONG_TWIPS
        val leftMarginTwips = cmToTwips(document.marginsCm.leftCm)
        val rightMarginTwips = cmToTwips(document.marginsCm.rightCm)
        val topMarginTwips = cmToTwips(document.marginsCm.topCm)
        val bottomMarginTwips = cmToTwips(document.marginsCm.bottomCm)
        val contentWidthTwips = pageWidthTwips - leftMarginTwips - rightMarginTwips

        val mediaList = mutableListOf<MediaEntry>()
        val mediaByKey = linkedMapOf<String, MediaEntry>()
        var mediaIdx = 1
        var nextDocRelId = 3 // rId1 = styles.xml, rId2 = footer1.xml
        for ((key, bytes) in document.images) {
            if (bytes.isEmpty()) continue
            val isPng = bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            val ext = if (isPng) "png" else "jpg"
            val dims = readImageDimensions(bytes, isPng)
            val entry = MediaEntry(
                key = key,
                rId = "rId${nextDocRelId++}",
                fileName = "image${mediaIdx++}.$ext",
                ext = ext,
                bytes = bytes,
                widthPx = dims.first,
                heightPx = dims.second
            )
            mediaList += entry
            mediaByKey[key] = entry
        }

        val usedExts = mediaList.map { it.ext }.toSet()

        ZipOutputStream(outputStream).use { zip ->
            writeEntry(zip, "[Content_Types].xml", buildContentTypesXml(usedExts))
            writeEntry(zip, "_rels/.rels", buildRootRelsXml())
            writeEntry(zip, "word/styles.xml", buildStylesXml())
            writeEntry(zip, "word/_rels/document.xml.rels", buildDocumentRelsXml(mediaList))
            writeEntry(zip, "word/footer1.xml", buildFooterXml(document.footerLeft, contentWidthTwips))
            writeEntry(
                zip,
                "word/document.xml",
                buildDocumentXml(
                    document = document,
                    contentWidthTwips = contentWidthTwips,
                    pageWidthTwips = pageWidthTwips,
                    pageHeightTwips = pageHeightTwips,
                    topMarginTwips = topMarginTwips,
                    bottomMarginTwips = bottomMarginTwips,
                    leftMarginTwips = leftMarginTwips,
                    rightMarginTwips = rightMarginTwips,
                    isLandscape = isLandscape,
                    mediaByKey = mediaByKey
                )
            )
            for (m in mediaList) {
                zip.putNextEntry(ZipEntry("word/media/${m.fileName}"))
                zip.write(m.bytes)
                zip.closeEntry()
            }
        }
    }

    private fun writeEntry(zip: ZipOutputStream, path: String, content: String) {
        zip.putNextEntry(ZipEntry(path))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun cmToTwips(cmVal: Float): Int = (cmVal * TWIPS_PER_CM).roundToInt()

    internal fun scaleColumnTwips(colWidthsCm: List<Float>, totalContentTwips: Int): IntArray {
        if (colWidthsCm.isEmpty()) return intArrayOf(totalContentTwips)
        val sumCm = colWidthsCm.sum().coerceAtLeast(0.01f)
        val result = IntArray(colWidthsCm.size)
        var assigned = 0
        for (i in colWidthsCm.indices) {
            if (i == colWidthsCm.lastIndex) {
                result[i] = (totalContentTwips - assigned).coerceAtLeast(120)
            } else {
                val w = ((colWidthsCm[i] / sumCm) * totalContentTwips).roundToInt().coerceAtLeast(120)
                result[i] = w
                assigned += w
            }
        }
        return result
    }

    private fun halfPt(pt: Float): Int = (pt * 2f).roundToInt().coerceAtLeast(2)

    private fun cleanColorHex(hex: String): String =
        hex.trim().removePrefix("#").uppercase().padStart(6, '0').take(6)

    private fun escapeXml(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val code = ch.code
            val valid = code == 0x9 || code == 0xA || code == 0xD ||
                (code in 0x20..0xD7FF) || (code in 0xE000..0xFFFD)
            if (!valid) continue
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun buildContentTypesXml(imageExts: Set<String>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""")
        append("""<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""")
        append("""<Default Extension="xml" ContentType="application/xml"/>""")
        if ("png" in imageExts) {
            append("""<Default Extension="png" ContentType="image/png"/>""")
        }
        if ("jpg" in imageExts) {
            append("""<Default Extension="jpg" ContentType="image/jpeg"/>""")
        }
        append("""<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>""")
        append("""<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>""")
        append("""<Override PartName="/word/footer1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"/>""")
        append("</Types>")
    }

    private fun buildRootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun buildDocumentRelsXml(mediaList: List<MediaEntry>): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
        append("""<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>""")
        append("""<Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/footer" Target="footer1.xml"/>""")
        for (m in mediaList) {
            append("""<Relationship Id="${m.rId}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/${m.fileName}"/>""")
        }
        append("</Relationships>")
    }

    private fun buildStylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
<w:docDefaults>
<w:rPrDefault><w:rPr>
<w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/>
<w:sz w:val="19"/><w:szCs w:val="19"/>
<w:color w:val="111111"/>
</w:rPr></w:rPrDefault>
<w:pPrDefault><w:pPr><w:spacing w:before="0" w:after="0" w:line="252" w:lineRule="auto"/></w:pPr></w:pPrDefault>
</w:docDefaults>
<w:style w:type="paragraph" w:default="1" w:styleId="Normal">
<w:name w:val="Normal"/>
</w:style>
</w:styles>"""

    private fun buildFooterXml(footerLeft: String, contentWidthTwips: Int): String {
        val leftW = (contentWidthTwips * 0.72).roundToInt()
        val rightW = contentWidthTwips - leftW
        return buildString {
            append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
            append("""<w:ftr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
            append("""<w:tbl><w:tblPr><w:tblW w:w="$contentWidthTwips" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
            append("""<w:tblBorders>""")
            append("""<w:top w:val="single" w:sz="4" w:space="0" w:color="${ReportPalette.FOOTER_LINE_HEX}"/>""")
            append("""<w:left w:val="none"/><w:bottom w:val="none"/><w:right w:val="none"/><w:insideH w:val="none"/><w:insideV w:val="none"/>""")
            append("""</w:tblBorders>""")
            append("""<w:tblCellMar><w:top w:w="60" w:type="dxa"/><w:left w:w="0" w:type="dxa"/><w:bottom w:w="0" w:type="dxa"/><w:right w:w="0" w:type="dxa"/></w:tblCellMar>""")
            append("""</w:tblPr>""")
            append("""<w:tblGrid><w:gridCol w:w="$leftW"/><w:gridCol w:w="$rightW"/></w:tblGrid>""")
            append("""<w:tr>""")
            append("""<w:tc><w:tcPr><w:tcW w:w="$leftW" w:type="dxa"/></w:tcPr>""")
            append("""<w:p><w:r><w:rPr><w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/><w:sz w:val="15"/><w:szCs w:val="15"/><w:color w:val="666666"/></w:rPr>""")
            append("""<w:t xml:space="preserve">${escapeXml(footerLeft)}</w:t></w:r></w:p></w:tc>""")
            append("""<w:tc><w:tcPr><w:tcW w:w="$rightW" w:type="dxa"/></w:tcPr>""")
            append("""<w:p><w:pPr><w:jc w:val="right"/></w:pPr>""")
            append("""<w:r><w:rPr><w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/><w:sz w:val="15"/><w:szCs w:val="15"/><w:color w:val="666666"/></w:rPr><w:t xml:space="preserve">Halaman </w:t></w:r>""")
            append("""<w:fldSimple w:instr=" PAGE "><w:r><w:rPr><w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/><w:sz w:val="15"/><w:szCs w:val="15"/><w:color w:val="666666"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>""")
            append("""<w:r><w:rPr><w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/><w:sz w:val="15"/><w:szCs w:val="15"/><w:color w:val="666666"/></w:rPr><w:t xml:space="preserve"> dari </w:t></w:r>""")
            append("""<w:fldSimple w:instr=" NUMPAGES "><w:r><w:rPr><w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/><w:sz w:val="15"/><w:szCs w:val="15"/><w:color w:val="666666"/></w:rPr><w:t>1</w:t></w:r></w:fldSimple>""")
            append("""</w:p></w:tc></w:tr></w:tbl>""")
            append("""</w:ftr>""")
        }
    }

    private fun buildDocumentXml(
        document: ReportDocument,
        contentWidthTwips: Int,
        pageWidthTwips: Int,
        pageHeightTwips: Int,
        topMarginTwips: Int,
        bottomMarginTwips: Int,
        leftMarginTwips: Int,
        rightMarginTwips: Int,
        isLandscape: Boolean,
        mediaByKey: Map<String, MediaEntry>
    ): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" """)
        append("""xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" """)
        append("""xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" """)
        append("""xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" """)
        append("""xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture">""")
        append("<w:body>")

        var docPrCounter = 1

        document.blocks.forEachIndexed { idx, block ->
            when (block) {
                is ReportBlock.PageBreakBlock -> {
                    append("""<w:p><w:r><w:br w:type="page"/></w:r></w:p>""")
                }
                is ReportBlock.SpacerBlock -> {
                    val hTwips = cmToTwips(block.heightCm).coerceAtLeast(20)
                    val keepNext = shouldSpacerKeepNext(document.blocks, idx)
                    append("""<w:p><w:pPr>""")
                    if (keepNext) append("<w:keepNext/>")
                    append("""<w:spacing w:before="0" w:after="0" w:line="$hTwips" w:lineRule="exact"/></w:pPr>""")
                    append("""<w:r><w:rPr><w:sz w:val="4"/></w:rPr><w:t></w:t></w:r></w:p>""")
                }
                is ReportBlock.KopBlock -> {
                    appendKop(this, block, contentWidthTwips, mediaByKey) { docPrCounter++ }
                }
                is ReportBlock.TitleBlock -> {
                    appendParagraphText(this, block.title, fontSizePt = 13f, bold = true, align = CellAlign.CENTER, spaceAfterTwips = if (block.subtitle.isNotBlank()) 30 else 40, keepNext = true)
                    if (block.subtitle.isNotBlank()) {
                        appendParagraphText(this, block.subtitle, fontSizePt = 13f, bold = true, align = CellAlign.CENTER, spaceAfterTwips = 40, keepNext = true)
                    }
                }
                is ReportBlock.NoticeBlock -> {
                    appendParagraphText(this, block.text, fontSizePt = block.fontSizePt, italic = block.italic, align = block.align, spaceAfterTwips = 40)
                }
                is ReportBlock.InfoGridBlock -> {
                    appendInfoGrid(this, block, contentWidthTwips)
                }
                is ReportBlock.SectionTitleBlock -> {
                    appendParagraphText(this, block.text, fontSizePt = block.fontSizePt, bold = true, align = CellAlign.LEFT, spaceAfterTwips = 20, keepNext = block.keepWithNext)
                }
                is ReportBlock.NoteBlock -> {
                    appendNoteParagraph(this, block)
                }
                is ReportBlock.TableBlock -> {
                    appendTable(this, block, contentWidthTwips)
                }
                is ReportBlock.SignatureBlock -> {
                    appendSignatureTable(this, block, contentWidthTwips, mediaByKey) { docPrCounter++ }
                }
                is ReportBlock.VerificationBlock -> {
                    appendVerificationBox(this, block, contentWidthTwips, mediaByKey) { docPrCounter++ }
                }
            }
        }

        append("<w:sectPr>")
        append("""<w:footerReference w:type="default" r:id="rId2"/>""")
        if (isLandscape) {
            append("""<w:pgSz w:w="$pageWidthTwips" w:h="$pageHeightTwips" w:orient="landscape"/>""")
        } else {
            append("""<w:pgSz w:w="$pageWidthTwips" w:h="$pageHeightTwips"/>""")
        }
        append("""<w:pgMar w:top="$topMarginTwips" w:right="$rightMarginTwips" w:bottom="$bottomMarginTwips" w:left="$leftMarginTwips" w:header="567" w:footer="680" w:gutter="0"/>""")
        append("</w:sectPr>")
        append("</w:body></w:document>")
    }

    private fun shouldSpacerKeepNext(blocks: List<ReportBlock>, idx: Int): Boolean {
        val prev = blocks.getOrNull(idx - 1)
        val next = blocks.getOrNull(idx + 1)
        val prevKeep = (prev as? ReportBlock.SectionTitleBlock)?.keepWithNext == true ||
            (prev as? ReportBlock.TableBlock)?.keepWithNext == true
        val nextSig = next is ReportBlock.SignatureBlock
        return prevKeep || nextSig
    }

    private fun appendKop(
        sb: StringBuilder,
        block: ReportBlock.KopBlock,
        contentWidthTwips: Int,
        mediaByKey: Map<String, MediaEntry>,
        nextDocPrId: () -> Int
    ) {
        val leftMedia = block.logoImageKey?.let { mediaByKey[it] }
        val rightMedia = block.rightLogoImageKey?.let { mediaByKey[it] }
        sb.append("<w:tbl><w:tblPr>")
        sb.append("""<w:tblW w:w="$contentWidthTwips" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
        sb.append("""<w:tblBorders><w:top w:val="none"/><w:left w:val="none"/><w:bottom w:val="double" w:sz="8" w:space="0" w:color="000000"/><w:right w:val="none"/><w:insideH w:val="none"/><w:insideV w:val="none"/></w:tblBorders>""")
        sb.append("""<w:tblCellMar><w:top w:w="0" w:type="dxa"/><w:bottom w:w="90" w:type="dxa"/><w:left w:w="40" w:type="dxa"/><w:right w:w="40" w:type="dxa"/></w:tblCellMar>""")
        sb.append("</w:tblPr>")

        if (leftMedia != null || rightMedia != null) {
            val sideColW = cmToTwips(2.3f)
            val textColW = contentWidthTwips - sideColW * 2
            sb.append("""<w:tblGrid><w:gridCol w:w="$sideColW"/><w:gridCol w:w="$textColW"/><w:gridCol w:w="$sideColW"/></w:tblGrid>""")
            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")

            // Top-left logo slot (SMK logo)
            sb.append("""<w:tc><w:tcPr><w:tcW w:w="$sideColW" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>""")
            if (leftMedia != null) {
                sb.append("""<w:p><w:pPr><w:jc w:val="center"/></w:pPr>""")
                appendInlineDrawing(sb, leftMedia, maxWCm = 2.1f, maxHCm = 2.1f, docPrId = nextDocPrId())
                sb.append("</w:p>")
            } else {
                appendParagraphText(sb, "", fontSizePt = 9f, align = CellAlign.CENTER)
            }
            sb.append("</w:tc>")

            // Center school & major header text
            sb.append("""<w:tc><w:tcPr><w:tcW w:w="$textColW" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>""")
            appendParagraphText(sb, block.schoolName, fontSizePt = 15f, bold = true, align = CellAlign.CENTER, spaceAfterTwips = 20)
            if (block.unitLine.isNotBlank()) {
                appendParagraphText(sb, block.unitLine, fontSizePt = 11f, bold = true, align = CellAlign.CENTER, spaceAfterTwips = 20)
            }
            if (block.contactLine.isNotBlank()) {
                appendParagraphText(sb, block.contactLine, fontSizePt = 9f, colorHex = ReportPalette.TEXT_CONTACT, align = CellAlign.CENTER, spaceAfterTwips = 0)
            }
            sb.append("</w:tc>")

            // Top-right logo slot (Major logo)
            sb.append("""<w:tc><w:tcPr><w:tcW w:w="$sideColW" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>""")
            if (rightMedia != null) {
                sb.append("""<w:p><w:pPr><w:jc w:val="center"/></w:pPr>""")
                appendInlineDrawing(sb, rightMedia, maxWCm = 2.1f, maxHCm = 2.1f, docPrId = nextDocPrId())
                sb.append("</w:p>")
            } else {
                appendParagraphText(sb, "", fontSizePt = 9f, align = CellAlign.CENTER)
            }
            sb.append("</w:tc></w:tr>")
        } else {
            sb.append("""<w:tblGrid><w:gridCol w:w="$contentWidthTwips"/></w:tblGrid>""")
            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
            sb.append("""<w:tc><w:tcPr><w:tcW w:w="$contentWidthTwips" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>""")
            appendParagraphText(sb, block.schoolName, fontSizePt = 15f, bold = true, align = CellAlign.CENTER, spaceAfterTwips = 20)
            if (block.unitLine.isNotBlank()) {
                appendParagraphText(sb, block.unitLine, fontSizePt = 11f, bold = true, align = CellAlign.CENTER, spaceAfterTwips = 20)
            }
            if (block.contactLine.isNotBlank()) {
                appendParagraphText(sb, block.contactLine, fontSizePt = 9f, colorHex = ReportPalette.TEXT_CONTACT, align = CellAlign.CENTER, spaceAfterTwips = 0)
            }
            sb.append("</w:tc></w:tr>")
        }
        sb.append("</w:tbl>")
    }

    private fun appendInfoGrid(sb: StringBuilder, block: ReportBlock.InfoGridBlock, contentWidthTwips: Int) {
        val colsTwips = scaleColumnTwips(block.colWidthsCm, contentWidthTwips)
        sb.append("<w:tbl><w:tblPr>")
        sb.append("""<w:tblW w:w="$contentWidthTwips" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
        sb.append("""<w:tblBorders><w:top w:val="none"/><w:left w:val="none"/><w:bottom w:val="none"/><w:right w:val="none"/><w:insideH w:val="none"/><w:insideV w:val="none"/></w:tblBorders>""")
        sb.append("""<w:tblCellMar><w:top w:w="25" w:type="dxa"/><w:bottom w:w="25" w:type="dxa"/><w:left w:w="30" w:type="dxa"/><w:right w:w="30" w:type="dxa"/></w:tblCellMar>""")
        sb.append("</w:tblPr>")
        sb.append("<w:tblGrid>")
        for (w in colsTwips) sb.append("""<w:gridCol w:w="$w"/>""")
        sb.append("</w:tblGrid>")

        for (row in block.rows) {
            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
            var cIdx = 0
            for (item in row.items) {
                if (cIdx + 1 >= colsTwips.size) break
                val labelW = colsTwips[cIdx]
                val span = item.valueColSpan.coerceIn(1, colsTwips.size - (cIdx + 1))
                var valW = 0
                for (k in 1..span) valW += colsTwips[cIdx + k]

                sb.append("""<w:tc><w:tcPr><w:tcW w:w="$labelW" w:type="dxa"/><w:vAlign w:val="top"/></w:tcPr>""")
                appendParagraphText(sb, item.label, fontSizePt = block.fontSizePt, bold = true, align = CellAlign.LEFT)
                sb.append("</w:tc>")

                sb.append("""<w:tc><w:tcPr><w:tcW w:w="$valW" w:type="dxa"/>""")
                if (span > 1) sb.append("""<w:gridSpan w:val="$span"/>""")
                sb.append("""<w:vAlign w:val="top"/></w:tcPr>""")
                appendParagraphText(sb, ": ${item.value}", fontSizePt = block.fontSizePt, bold = false, align = CellAlign.LEFT)
                sb.append("</w:tc>")

                cIdx += 1 + span
            }
            sb.append("</w:tr>")
        }
        sb.append("</w:tbl>")
    }

    private fun appendTable(sb: StringBuilder, block: ReportBlock.TableBlock, contentWidthTwips: Int) {
        val colsTwips = scaleColumnTwips(block.colWidthsCm, contentWidthTwips)
        val numCols = colsTwips.size

        sb.append("<w:tbl><w:tblPr>")
        sb.append("""<w:tblW w:w="$contentWidthTwips" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
        sb.append("""<w:tblBorders>""")
        sb.append("""<w:top w:val="single" w:sz="4" w:space="0" w:color="000000"/>""")
        sb.append("""<w:left w:val="single" w:sz="4" w:space="0" w:color="000000"/>""")
        sb.append("""<w:bottom w:val="single" w:sz="4" w:space="0" w:color="000000"/>""")
        sb.append("""<w:right w:val="single" w:sz="4" w:space="0" w:color="000000"/>""")
        sb.append("""<w:insideH w:val="single" w:sz="4" w:space="0" w:color="000000"/>""")
        sb.append("""<w:insideV w:val="single" w:sz="4" w:space="0" w:color="000000"/>""")
        sb.append("</w:tblBorders>")
        sb.append("""<w:tblCellMar><w:top w:w="50" w:type="dxa"/><w:bottom w:w="50" w:type="dxa"/><w:left w:w="90" w:type="dxa"/><w:right w:w="90" w:type="dxa"/></w:tblCellMar>""")
        sb.append("</w:tblPr>")
        sb.append("<w:tblGrid>")
        for (w in colsTwips) sb.append("""<w:gridCol w:w="$w"/>""")
        sb.append("</w:tblGrid>")

        // Header rows with explicit vMerge continuation cells when rowSpan > 1
        if (block.headerRows.isNotEmpty()) {
            val numHRows = block.headerRows.size
            val vMergeFill = Array(numHRows) { arrayOfNulls<ReportCell>(numCols) }
            val occupied = Array(numHRows) { BooleanArray(numCols) }
            val cellStarts = Array(numHRows) { mutableListOf<Triple<Int, Int, ReportCell>>() }

            for (r in 0 until numHRows) {
                var c = 0
                for (cell in block.headerRows[r].cells) {
                    while (c < numCols && occupied[r][c]) c++
                    if (c >= numCols) break
                    val rSpan = cell.rowSpan.coerceIn(1, numHRows - r)
                    val cSpan = cell.colSpan.coerceIn(1, numCols - c)
                    cellStarts[r].add(Triple(c, cSpan, cell))
                    for (rr in r until r + rSpan) {
                        for (cc in c until c + cSpan) occupied[rr][cc] = true
                        if (rr > r) vMergeFill[rr][c] = cell
                    }
                    c += cSpan
                }
            }

            for (r in 0 until numHRows) {
                val hRow = block.headerRows[r]
                sb.append("<w:tr><w:trPr>")
                if (block.repeatHeader) sb.append("<w:tblHeader/>")
                if (hRow.cantSplit) sb.append("<w:cantSplit/>")
                sb.append("</w:trPr>")

                val startByCol = cellStarts[r].associateBy { it.first }
                var c = 0
                while (c < numCols) {
                    val startEntry = startByCol[c]
                    if (startEntry != null) {
                        val (_, cSpan, cell) = startEntry
                        var cellW = 0
                        for (k in 0 until cSpan) cellW += colsTwips[c + k]
                        appendCell(
                            sb = sb,
                            cell = cell,
                            cellWidthTwips = cellW,
                            cSpan = cSpan,
                            vMergeMode = if (cell.rowSpan > 1) "restart" else null,
                            defaultFontSizePt = block.defaultFontSizePt,
                            keepNext = block.keepWithNext || hRow.keepWithNext
                        )
                        c += cSpan
                    } else {
                        val contCell = vMergeFill[r][c]
                        val cSpan = contCell?.colSpan?.coerceIn(1, numCols - c) ?: 1
                        var cellW = 0
                        for (k in 0 until cSpan) cellW += colsTwips[c + k]
                        appendCell(
                            sb = sb,
                            cell = ReportCell(paragraphs = listOf(CellParagraph.plain("")), fillHex = contCell?.fillHex),
                            cellWidthTwips = cellW,
                            cSpan = cSpan,
                            vMergeMode = "continue",
                            defaultFontSizePt = block.defaultFontSizePt,
                            keepNext = block.keepWithNext || hRow.keepWithNext
                        )
                        c += cSpan
                    }
                }
                sb.append("</w:tr>")
            }
        }

        // Data rows
        for (row in block.dataRows) {
            val rowKeepNext = block.keepWithNext || row.keepWithNext
            sb.append("<w:tr><w:trPr>")
            if (row.cantSplit) sb.append("<w:cantSplit/>")
            sb.append("</w:trPr>")

            var cIdx = 0
            for (cell in row.cells) {
                if (cIdx >= numCols) break
                val cSpan = cell.colSpan.coerceIn(1, numCols - cIdx)
                var cellW = 0
                for (k in 0 until cSpan) cellW += colsTwips[cIdx + k]
                appendCell(
                    sb = sb,
                    cell = cell,
                    cellWidthTwips = cellW,
                    cSpan = cSpan,
                    vMergeMode = null,
                    defaultFontSizePt = block.defaultFontSizePt,
                    keepNext = rowKeepNext
                )
                cIdx += cSpan
            }
            sb.append("</w:tr>")
        }

        sb.append("</w:tbl>")
    }

    private fun appendCell(
        sb: StringBuilder,
        cell: ReportCell,
        cellWidthTwips: Int,
        cSpan: Int,
        vMergeMode: String?,
        defaultFontSizePt: Float,
        keepNext: Boolean
    ) {
        sb.append("<w:tc><w:tcPr>")
        sb.append("""<w:tcW w:w="$cellWidthTwips" w:type="dxa"/>""")
        if (cSpan > 1) sb.append("""<w:gridSpan w:val="$cSpan"/>""")
        when (vMergeMode) {
            "restart" -> sb.append("""<w:vMerge w:val="restart"/>""")
            "continue" -> sb.append("""<w:vMerge/>""")
        }
        if (!cell.fillHex.isNullOrBlank()) {
            sb.append("""<w:shd w:val="clear" w:color="auto" w:fill="${cleanColorHex(cell.fillHex)}"/>""")
        }
        val vAlignStr = when (cell.vAlign) {
            VerticalAlign.TOP -> "top"
            VerticalAlign.CENTER -> "center"
            VerticalAlign.BOTTOM -> "bottom"
        }
        sb.append("""<w:vAlign w:val="$vAlignStr"/>""")
        sb.append("</w:tcPr>")

        val paras = cell.paragraphs.ifEmpty { listOf(CellParagraph.plain("")) }
        for (para in paras) {
            appendCellParagraph(sb, para, defaultFontSizePt, keepNext)
        }
        sb.append("</w:tc>")
    }

    private fun appendCellParagraph(
        sb: StringBuilder,
        para: CellParagraph,
        defaultFontSizePt: Float,
        keepNext: Boolean
    ) {
        sb.append("<w:p><w:pPr>")
        if (keepNext) sb.append("<w:keepNext/>")
        val jcVal = when (para.align) {
            CellAlign.LEFT -> "left"
            CellAlign.CENTER -> "center"
            CellAlign.RIGHT -> "right"
        }
        sb.append("""<w:jc w:val="$jcVal"/>""")
        if (para.indentCm > 0f) {
            sb.append("""<w:ind w:left="${cmToTwips(para.indentCm)}"/>""")
        }
        val beforeTwips = (para.spaceBeforePt * 20f).roundToInt()
        val afterTwips = (para.spaceAfterPt * 20f).roundToInt()
        sb.append("""<w:spacing w:before="$beforeTwips" w:after="$afterTwips" w:line="240" w:lineRule="auto"/>""")
        sb.append("</w:pPr>")

        for (span in para.spans) {
            val sz = halfPt(span.fontSizePt ?: defaultFontSizePt)
            val lines = span.text.split('\n')
            lines.forEachIndexed { lineIdx, lineText ->
                sb.append("<w:r><w:rPr>")
                sb.append("""<w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/>""")
                if (span.bold) sb.append("<w:b/>")
                if (span.italic) sb.append("<w:i/>")
                if (span.underline) sb.append("""<w:u w:val="single"/>""")
                sb.append("""<w:color w:val="${cleanColorHex(span.colorHex)}"/>""")
                sb.append("""<w:sz w:val="$sz"/><w:szCs w:val="$sz"/>""")
                sb.append("</w:rPr>")
                if (lineIdx > 0) sb.append("<w:br/>")
                sb.append("""<w:t xml:space="preserve">${escapeXml(lineText)}</w:t></w:r>""")
            }
        }
        sb.append("</w:p>")
    }

    private fun appendSignatureTable(
        sb: StringBuilder,
        block: ReportBlock.SignatureBlock,
        contentWidthTwips: Int,
        mediaByKey: Map<String, MediaEntry>,
        nextDocPrId: () -> Int
    ) {
        if (block.columns.isEmpty()) return
        val isSingleRight = block.columns.size == 1 && block.singleColumnRightThird

        val gridWidths: IntArray
        val colIndices: List<Int>
        if (isSingleRight) {
            val rightW = (contentWidthTwips / 3.0).roundToInt()
            val leftSpacerW = contentWidthTwips - rightW
            gridWidths = intArrayOf(leftSpacerW, rightW)
            colIndices = listOf(1)
        } else {
            val n = block.columns.size
            gridWidths = IntArray(n)
            var sum = 0
            for (i in 0 until n) {
                if (i == n - 1) gridWidths[i] = contentWidthTwips - sum
                else {
                    val w = (contentWidthTwips / n.toDouble()).roundToInt()
                    gridWidths[i] = w
                    sum += w
                }
            }
            colIndices = block.columns.indices.toList()
        }

        sb.append("<w:tbl><w:tblPr>")
        sb.append("""<w:tblW w:w="$contentWidthTwips" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
        sb.append("""<w:tblBorders><w:top w:val="none"/><w:left w:val="none"/><w:bottom w:val="none"/><w:right w:val="none"/><w:insideH w:val="none"/><w:insideV w:val="none"/></w:tblBorders>""")
        sb.append("""<w:tblCellMar><w:top w:w="20" w:type="dxa"/><w:bottom w:w="20" w:type="dxa"/><w:left w:w="40" w:type="dxa"/><w:right w:w="40" w:type="dxa"/></w:tblCellMar>""")
        sb.append("</w:tblPr>")
        sb.append("<w:tblGrid>")
        for (w in gridWidths) sb.append("""<w:gridCol w:w="$w"/>""")
        sb.append("</w:tblGrid>")

        val hasDateLine = block.columns.any { it.dateLine.isNotBlank() }

        // Row 1: Date line (optional)
        if (hasDateLine) {
            sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
            if (isSingleRight) {
                emptyKeepCell(sb, gridWidths[0], keepNext = true)
            }
            block.columns.forEachIndexed { idx, col ->
                val w = gridWidths[colIndices[idx]]
                sb.append("""<w:tc><w:tcPr><w:tcW w:w="$w" w:type="dxa"/></w:tcPr>""")
                appendParagraphText(sb, col.dateLine, fontSizePt = 9.5f, align = CellAlign.CENTER, keepNext = true)
                sb.append("</w:tc>")
            }
            sb.append("</w:tr>")
        }

        // Row 2: Pre label + Role Title (bottom-aligned)
        sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
        if (isSingleRight) {
            emptyKeepCell(sb, gridWidths[0], keepNext = true)
        }
        block.columns.forEachIndexed { idx, col ->
            val w = gridWidths[colIndices[idx]]
            sb.append("""<w:tc><w:tcPr><w:tcW w:w="$w" w:type="dxa"/><w:vAlign w:val="bottom"/></w:tcPr>""")
            appendParagraphText(sb, col.preText, fontSizePt = 9.5f, align = CellAlign.CENTER, keepNext = true)
            appendParagraphText(sb, col.roleTitle, fontSizePt = 9.5f, align = CellAlign.CENTER, keepNext = true)
            sb.append("</w:tc>")
        }
        sb.append("</w:tr>")

        // Row 3: Signature Space (at least 2.6 cm = 1474 twips)
        val sigSpaceTwips = cmToTwips(2.6f)
        sb.append("""<w:tr><w:trPr><w:cantSplit/><w:trHeight w:val="$sigSpaceTwips" w:hRule="atLeast"/></w:trPr>""")
        if (isSingleRight) {
            emptyKeepCell(sb, gridWidths[0], keepNext = true)
        }
        block.columns.forEachIndexed { idx, col ->
            val w = gridWidths[colIndices[idx]]
            val media = col.signatureImageKey?.let { mediaByKey[it] }
            sb.append("""<w:tc><w:tcPr><w:tcW w:w="$w" w:type="dxa"/><w:vAlign w:val="center"/></w:tcPr>""")
            if (col.mode == SignerMode.DIGITAL && media != null) {
                sb.append("""<w:p><w:pPr><w:keepNext/><w:jc w:val="center"/><w:spacing w:before="40" w:after="20"/></w:pPr>""")
                appendInlineDrawing(sb, media, maxWCm = 3.4f, maxHCm = 1.7f, docPrId = nextDocPrId())
                sb.append("</w:p>")
                if (col.captionText.isNotBlank()) {
                    appendParagraphText(
                        sb = sb,
                        text = col.captionText,
                        fontSizePt = 7.0f,
                        italic = true,
                        colorHex = ReportPalette.TEXT_MUTED,
                        align = CellAlign.CENTER,
                        keepNext = true
                    )
                }
            } else {
                appendParagraphText(sb, "", fontSizePt = 9.5f, align = CellAlign.CENTER, keepNext = true)
            }
            sb.append("</w:tc>")
        }
        sb.append("</w:tr>")

        // Row 4: Name (bold underlined) + NIP (no keepNext on final row!)
        sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")
        if (isSingleRight) {
            emptyKeepCell(sb, gridWidths[0], keepNext = false)
        }
        block.columns.forEachIndexed { idx, col ->
            val w = gridWidths[colIndices[idx]]
            sb.append("""<w:tc><w:tcPr><w:tcW w:w="$w" w:type="dxa"/><w:vAlign w:val="top"/></w:tcPr>""")
            appendParagraphText(sb, col.nameText, fontSizePt = 9.5f, bold = true, underline = true, align = CellAlign.CENTER)
            appendParagraphText(sb, col.nipText, fontSizePt = 9.0f, align = CellAlign.CENTER)
            sb.append("</w:tc>")
        }
        sb.append("</w:tr>")

        sb.append("</w:tbl>")
    }

    private fun emptyKeepCell(sb: StringBuilder, widthTwips: Int, keepNext: Boolean) {
        sb.append("""<w:tc><w:tcPr><w:tcW w:w="$widthTwips" w:type="dxa"/></w:tcPr>""")
        appendParagraphText(sb, "", fontSizePt = 9.5f, keepNext = keepNext)
        sb.append("</w:tc>")
    }

    private fun appendVerificationBox(
        sb: StringBuilder,
        block: ReportBlock.VerificationBlock,
        contentWidthTwips: Int,
        mediaByKey: Map<String, MediaEntry>,
        nextDocPrId: () -> Int
    ) {
        val qrMedia = block.qrImageKey?.let { mediaByKey[it] }
        val qrColW = cmToTwips(2.2f)
        val infoColW = contentWidthTwips - qrColW

        sb.append("<w:tbl><w:tblPr>")
        sb.append("""<w:tblW w:w="$contentWidthTwips" w:type="dxa"/><w:tblLayout w:type="fixed"/>""")
        sb.append("""<w:tblBorders>""")
        sb.append("""<w:top w:val="single" w:sz="6" w:space="0" w:color="9AA5B4"/>""")
        sb.append("""<w:left w:val="single" w:sz="6" w:space="0" w:color="9AA5B4"/>""")
        sb.append("""<w:bottom w:val="single" w:sz="6" w:space="0" w:color="9AA5B4"/>""")
        sb.append("""<w:right w:val="single" w:sz="6" w:space="0" w:color="9AA5B4"/>""")
        sb.append("""<w:insideH w:val="none"/><w:insideV w:val="none"/>""")
        sb.append("</w:tblBorders>")
        sb.append("""<w:tblCellMar><w:top w:w="90" w:type="dxa"/><w:bottom w:w="90" w:type="dxa"/><w:left w:w="100" w:type="dxa"/><w:right w:w="100" w:type="dxa"/></w:tblCellMar>""")
        sb.append("</w:tblPr>")
        sb.append("""<w:tblGrid><w:gridCol w:w="$qrColW"/><w:gridCol w:w="$infoColW"/></w:tblGrid>""")

        sb.append("<w:tr><w:trPr><w:cantSplit/></w:trPr>")

        sb.append("""<w:tc><w:tcPr><w:tcW w:w="$qrColW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="F8FAFC"/><w:vAlign w:val="center"/></w:tcPr>""")
        if (qrMedia != null) {
            sb.append("""<w:p><w:pPr><w:jc w:val="center"/></w:pPr>""")
            appendInlineDrawing(sb, qrMedia, maxWCm = 1.8f, maxHCm = 1.8f, docPrId = nextDocPrId())
            sb.append("</w:p>")
        } else {
            appendParagraphText(sb, block.verificationCode, fontSizePt = 8.5f, bold = true, align = CellAlign.CENTER)
        }
        sb.append("</w:tc>")

        sb.append("""<w:tc><w:tcPr><w:tcW w:w="$infoColW" w:type="dxa"/><w:shd w:val="clear" w:color="auto" w:fill="F8FAFC"/><w:vAlign w:val="center"/></w:tcPr>""")
        appendParagraphText(sb, "VERIFIKASI KEASLIAN DOKUMEN RESMI", fontSizePt = 8.5f, bold = true, colorHex = "0F766E", align = CellAlign.LEFT, spaceAfterTwips = 25)
        appendParagraphText(sb, "Kode Verifikasi: ${block.verificationCode}  •  No. Dokumen: ${block.docNo}", fontSizePt = 9.0f, bold = true, colorHex = ReportPalette.TEXT_DARK, align = CellAlign.LEFT, spaceAfterTwips = 20)
        appendParagraphText(sb, "Diterbitkan: ${block.issuedAtText}  •  Oleh: ${block.issuedByText}", fontSizePt = 8.0f, colorHex = ReportPalette.TEXT_MUTED, align = CellAlign.LEFT, spaceAfterTwips = 20)
        appendParagraphText(sb, block.captionText, fontSizePt = 7.5f, italic = true, colorHex = ReportPalette.TEXT_CONTACT, align = CellAlign.LEFT, spaceAfterTwips = 0)
        sb.append("</w:tc>")

        sb.append("</w:tr></w:tbl>")
    }

    private fun appendNoteParagraph(sb: StringBuilder, block: ReportBlock.NoteBlock) {
        val sz = halfPt(block.fontSizePt)
        sb.append("<w:p><w:pPr>")
        if (block.keepWithNext) sb.append("<w:keepNext/>")
        sb.append("""<w:spacing w:before="20" w:after="20" w:line="240" w:lineRule="auto"/>""")
        sb.append("</w:pPr>")
        if (block.boldPrefix.isNotBlank()) {
            sb.append("<w:r><w:rPr>")
            sb.append("""<w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/>""")
            sb.append("<w:b/>")
            if (block.italic) sb.append("<w:i/>")
            sb.append("""<w:sz w:val="$sz"/><w:szCs w:val="$sz"/>""")
            sb.append("""</w:rPr><w:t xml:space="preserve">${escapeXml(block.boldPrefix)}</w:t></w:r>""")
        }
        sb.append("<w:r><w:rPr>")
        sb.append("""<w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/>""")
        if (block.italic) sb.append("<w:i/>")
        sb.append("""<w:sz w:val="$sz"/><w:szCs w:val="$sz"/>""")
        sb.append("""</w:rPr><w:t xml:space="preserve">${escapeXml(block.text)}</w:t></w:r>""")
        sb.append("</w:p>")
    }

    private fun appendParagraphText(
        sb: StringBuilder,
        text: String,
        fontSizePt: Float,
        bold: Boolean = false,
        italic: Boolean = false,
        underline: Boolean = false,
        colorHex: String = ReportPalette.TEXT_DARK,
        align: CellAlign = CellAlign.LEFT,
        spaceAfterTwips: Int = 0,
        keepNext: Boolean = false
    ) {
        val sz = halfPt(fontSizePt)
        val jcVal = when (align) {
            CellAlign.LEFT -> "left"
            CellAlign.CENTER -> "center"
            CellAlign.RIGHT -> "right"
        }
        sb.append("<w:p><w:pPr>")
        if (keepNext) sb.append("<w:keepNext/>")
        sb.append("""<w:jc w:val="$jcVal"/>""")
        sb.append("""<w:spacing w:before="0" w:after="$spaceAfterTwips" w:line="240" w:lineRule="auto"/>""")
        sb.append("</w:pPr>")
        sb.append("<w:r><w:rPr>")
        sb.append("""<w:rFonts w:ascii="$FONT_NAME" w:hAnsi="$FONT_NAME" w:cs="$FONT_NAME"/>""")
        if (bold) sb.append("<w:b/>")
        if (italic) sb.append("<w:i/>")
        if (underline) sb.append("""<w:u w:val="single"/>""")
        sb.append("""<w:color w:val="${cleanColorHex(colorHex)}"/>""")
        sb.append("""<w:sz w:val="$sz"/><w:szCs w:val="$sz"/>""")
        sb.append("</w:rPr>")
        sb.append("""<w:t xml:space="preserve">${escapeXml(text)}</w:t>""")
        sb.append("</w:r></w:p>")
    }

    private fun appendInlineDrawing(
        sb: StringBuilder,
        media: MediaEntry,
        maxWCm: Float,
        maxHCm: Float,
        docPrId: Int
    ) {
        val maxCx = maxWCm * EMU_PER_CM.toDouble()
        val maxCy = maxHCm * EMU_PER_CM.toDouble()
        val pw = media.widthPx.coerceAtLeast(1).toDouble()
        val ph = media.heightPx.coerceAtLeast(1).toDouble()
        val scale = min(maxCx / pw, maxCy / ph)
        val cx = (pw * scale).toLong().coerceAtLeast(100_000L)
        val cy = (ph * scale).toLong().coerceAtLeast(100_000L)

        sb.append("<w:r><w:drawing>")
        sb.append("""<wp:inline distT="0" distB="0" distL="0" distR="0">""")
        sb.append("""<wp:extent cx="$cx" cy="$cy"/>""")
        sb.append("""<wp:effectExtent l="0" t="0" r="0" b="0"/>""")
        sb.append("""<wp:docPr id="$docPrId" name="${escapeXml(media.fileName)}"/>""")
        sb.append("<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>")
        sb.append("""<a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture">""")
        sb.append("<pic:pic><pic:nvPicPr>")
        sb.append("""<pic:cNvPr id="$docPrId" name="${escapeXml(media.fileName)}"/>""")
        sb.append("<pic:cNvPicPr/>")
        sb.append("</pic:nvPicPr><pic:blipFill>")
        sb.append("""<a:blip r:embed="${media.rId}"/>""")
        sb.append("<a:stretch><a:fillRect/></a:stretch>")
        sb.append("</pic:blipFill><pic:spPr>")
        sb.append("""<a:xfrm><a:off x="0" y="0"/><a:ext cx="$cx" cy="$cy"/></a:xfrm>""")
        sb.append("""<a:prstGeom prst="rect"><a:avLst/></a:prstGeom>""")
        sb.append("</pic:spPr></pic:pic>")
        sb.append("</a:graphicData></a:graphic>")
        sb.append("</wp:inline></w:drawing></w:r>")
    }

    private fun readImageDimensions(bytes: ByteArray, isPng: Boolean): Pair<Int, Int> {
        if (isPng && bytes.size >= 24) {
            val w = ((bytes[16].toInt() and 0xFF) shl 24) or
                ((bytes[17].toInt() and 0xFF) shl 16) or
                ((bytes[18].toInt() and 0xFF) shl 8) or
                (bytes[19].toInt() and 0xFF)
            val h = ((bytes[20].toInt() and 0xFF) shl 24) or
                ((bytes[21].toInt() and 0xFF) shl 16) or
                ((bytes[22].toInt() and 0xFF) shl 8) or
                (bytes[23].toInt() and 0xFF)
            if (w > 0 && h > 0) return w to h
        } else if (!isPng && bytes.size > 4 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xD8.toByte()) {
            var pos = 2
            while (pos + 9 < bytes.size) {
                if (bytes[pos] != 0xFF.toByte()) break
                val marker = bytes[pos + 1].toInt() and 0xFF
                if (marker == 0xD9 || marker == 0xDA) break
                val segLen = ((bytes[pos + 2].toInt() and 0xFF) shl 8) or (bytes[pos + 3].toInt() and 0xFF)
                if (segLen < 2) break
                if (marker in listOf(0xC0, 0xC1, 0xC2, 0xC3) && pos + 8 < bytes.size) {
                    val h = ((bytes[pos + 5].toInt() and 0xFF) shl 8) or (bytes[pos + 6].toInt() and 0xFF)
                    val w = ((bytes[pos + 7].toInt() and 0xFF) shl 8) or (bytes[pos + 8].toInt() and 0xFF)
                    if (w > 0 && h > 0) return w to h
                }
                pos += 2 + segLen
            }
        }
        return 400 to 200
    }
}
