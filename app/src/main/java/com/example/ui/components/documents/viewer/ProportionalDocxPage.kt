package com.example.ui.components.documents.viewer

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.shared.AppLanguage
import com.example.domain.documents.DocxEditableBlock
import com.example.domain.documents.DocxEditableDocument
import com.example.domain.documents.DocxTableCell
import com.example.domain.documents.DocxTextAlign
import com.example.ui.theme.SimlabStrings
import java.util.Locale

internal fun parseDocxHexColor(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return null
    return runCatching { Color(android.graphics.Color.parseColor("#$clean")) }.getOrNull()
}

internal fun mapDocxFontFamily(raw: String): FontFamily {
    val lower = raw.lowercase(Locale.ROOT)
    return when {
        lower.contains("times") || lower.contains("georgia") || lower.contains("cambria") ||
            lower.contains("palatino") || lower.contains("garamond") || lower.contains("serif") && !lower.contains("sans") ->
            FontFamily.Serif
        lower.contains("consolas") || lower.contains("courier") || lower.contains("mono") || lower.contains("menlo") ->
            FontFamily.Monospace
        else -> FontFamily.SansSerif
    }
}

private fun toComposeAlign(align: DocxTextAlign): TextAlign = when (align) {
    DocxTextAlign.LEFT -> TextAlign.Start
    DocxTextAlign.CENTER -> TextAlign.Center
    DocxTextAlign.RIGHT -> TextAlign.End
    DocxTextAlign.JUSTIFY -> TextAlign.Justify
}

/**
 * WPS Office-faithful proportional print sheet for `.docx`.
 *
 * Every font size, margin, line height, indent, table border, column width, and embedded image
 * is scaled strictly from real OOXML **points (`pt`)** to the container width (`scale = widthDp / pageWidthPt`),
 * ensuring identical line breaks, justified blocks, tables, and L-shaped corner margin marks
 * matching the uploaded WPS screenshot across A4, F4, Letter, Legal, A5, and B5.
 */
@Composable
fun ProportionalDocxPage(
    document: DocxEditableDocument,
    pageIndex: Int,
    pageCount: Int,
    blocks: List<DocxEditableBlock>,
    isEditMode: Boolean,
    readingMode: DocumentReadingMode,
    paperBg: Color,
    baseInk: Color,
    headingInk: Color,
    mutedInk: Color,
    selectedBlockId: String?,
    onSelectBlock: (String) -> Unit,
    onUpdateBlock: (String, (DocxEditableBlock) -> DocxEditableBlock) -> Unit,
    lang: AppLanguage,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val (pageWPt, pageHPt) = remember(document.paperSize, document.customWidthTwips, document.customHeightTwips, document.isLandscape) {
        document.resolvedPageSizePt()
    }
    val margins = document.margins
    val contentWPt = (pageWPt - margins.leftPt - margins.rightPt).coerceAtLeast(180f)

    val cropMarkColor = when (readingMode) {
        DocumentReadingMode.DARK -> Color(0xFF475569)
        DocumentReadingMode.SEPIA -> Color(0xFFB59F84)
        DocumentReadingMode.NORMAL -> Color(0xFFBDBDBD)
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .shadow(2.dp, RoundedCornerShape(1.dp))
            .background(paperBg)
            .testTag("docx_proportional_page_$pageIndex")
    ) {
        val availableWidthDp = if (maxWidth.value.isFinite() && maxWidth > 0.dp) maxWidth else 360.dp
        val scaleToDp = (availableWidthDp.value / pageWPt).coerceIn(0.25f, 3.0f)
        val pageHeightDp = (pageHPt * scaleToDp).dp

        fun ptDp(pt: Float): Dp = (pt * scaleToDp).dp
        fun ptSp(pt: Float): TextUnit = with(density) { ((pt * scaleToDp).coerceAtLeast(3.5f)).dp.toSp() }

        val marginTopDp = ptDp(margins.topPt)
        val marginBottomDp = ptDp(margins.bottomPt)
        val marginLeftDp = ptDp(margins.leftPt)
        val marginRightDp = ptDp(margins.rightPt)

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = pageHeightDp)
        ) {
            // WPS-style subtle L-shaped margin crop marks at the 4 corners of the content box
            Canvas(modifier = Modifier.matchParentSize()) {
                val mTop = marginTopDp.toPx()
                val mBottom = (size.height - marginBottomDp.toPx()).coerceAtLeast(mTop + 20f)
                val mLeft = marginLeftDp.toPx()
                val mRight = (size.width - marginRightDp.toPx()).coerceAtLeast(mLeft + 20f)
                val arm = (16f * scaleToDp).coerceIn(7f, 16f).dp.toPx()
                val strokePx = 0.85.dp.toPx()

                // Top-left L
                drawLine(cropMarkColor, Offset(mLeft - arm, mTop), Offset(mLeft, mTop), strokePx)
                drawLine(cropMarkColor, Offset(mLeft, mTop - arm), Offset(mLeft, mTop), strokePx)
                // Top-right L
                drawLine(cropMarkColor, Offset(mRight, mTop), Offset(mRight + arm, mTop), strokePx)
                drawLine(cropMarkColor, Offset(mRight, mTop - arm), Offset(mRight, mTop), strokePx)
                // Bottom-left L
                drawLine(cropMarkColor, Offset(mLeft - arm, mBottom), Offset(mLeft, mBottom), strokePx)
                drawLine(cropMarkColor, Offset(mLeft, mBottom), Offset(mLeft, mBottom + arm), strokePx)
                // Bottom-right L
                drawLine(cropMarkColor, Offset(mRight, mBottom), Offset(mRight + arm, mBottom), strokePx)
                drawLine(cropMarkColor, Offset(mRight, mBottom), Offset(mRight, mBottom + arm), strokePx)
            }

            // Header zone inside top margin
            if (document.headerText.isNotBlank() || document.headerBlocks.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = marginLeftDp,
                            end = marginRightDp,
                            top = ptDp(margins.headerPt.coerceAtMost(margins.topPt * 0.6f))
                        ),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Text(
                        text = document.headerText,
                        color = mutedInk,
                        fontSize = ptSp(8.5f),
                        maxLines = 2
                    )
                }
            }

            // Main print content area
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = marginLeftDp,
                        end = marginRightDp,
                        top = marginTopDp,
                        bottom = marginBottomDp
                    )
            ) {
                if (blocks.isEmpty()) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Halaman kosong. Tambah paragraf dari toolbar bawah.",
                            "Empty page. Add a paragraph from the bottom toolbar."
                        ),
                        color = mutedInk,
                        fontSize = ptSp(11f)
                    )
                } else {
                    blocks.forEach { block ->
                        val isSelected = isEditMode && block.id == selectedBlockId
                        when (block) {
                            is DocxEditableBlock.PageBreak -> {
                                if (isEditMode) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(vertical = ptDp(6f)),
                                        color = mutedInk.copy(alpha = 0.45f)
                                    )
                                }
                            }
                            is DocxEditableBlock.Image -> {
                                ProportionalDocxImage(
                                    block = block,
                                    contentWPt = contentWPt,
                                    scaleToDp = scaleToDp,
                                    isSelected = isSelected,
                                    isEditMode = isEditMode,
                                    onClick = { onSelectBlock(block.id) }
                                )
                            }
                            is DocxEditableBlock.Paragraph -> {
                                ProportionalDocxParagraph(
                                    block = block,
                                    scaleToDp = scaleToDp,
                                    ptDp = ::ptDp,
                                    ptSp = ::ptSp,
                                    readingMode = readingMode,
                                    baseInk = baseInk,
                                    headingInk = headingInk,
                                    isEditMode = isEditMode,
                                    isSelected = isSelected,
                                    onSelect = { onSelectBlock(block.id) },
                                    onTextChange = { nextText ->
                                        onUpdateBlock(block.id) { b ->
                                            (b as DocxEditableBlock.Paragraph).withUpdatedText(nextText)
                                        }
                                    }
                                )
                            }
                            is DocxEditableBlock.Table -> {
                                ProportionalDocxTable(
                                    block = block,
                                    ptDp = ::ptDp,
                                    ptSp = ::ptSp,
                                    readingMode = readingMode,
                                    baseInk = baseInk,
                                    headingInk = headingInk,
                                    mutedInk = mutedInk,
                                    isEditMode = isEditMode,
                                    isSelected = isSelected,
                                    onSelect = { onSelectBlock(block.id) },
                                    onUpdateTable = { transform ->
                                        onUpdateBlock(block.id) { b ->
                                            transform(b as DocxEditableBlock.Table)
                                        }
                                    },
                                    lang = lang
                                )
                            }
                        }
                    }
                }
            }

            // Footer zone inside bottom margin
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(
                        start = marginLeftDp,
                        end = marginRightDp,
                        bottom = ptDp(margins.footerPt.coerceAtMost((margins.bottomPt * 0.55f).coerceAtLeast(10f)))
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = document.footerText,
                    color = mutedInk,
                    fontSize = ptSp(8.5f),
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${pageIndex + 1} / $pageCount",
                    color = mutedInk.copy(alpha = 0.72f),
                    fontSize = ptSp(8.5f),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ProportionalDocxParagraph(
    block: DocxEditableBlock.Paragraph,
    scaleToDp: Float,
    ptDp: (Float) -> Dp,
    ptSp: (Float) -> TextUnit,
    readingMode: DocumentReadingMode,
    baseInk: Color,
    headingInk: Color,
    isEditMode: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onTextChange: (String) -> Unit
) {
    if (block.text.isEmpty() && !isEditMode) {
        Spacer(Modifier.height(ptDp((block.fontSizePt * 0.85f + block.spaceAfterPt).coerceAtLeast(6f))))
        return
    }

    val runs = remember(block.runs, block.text, block.bold, block.italic, block.underline, block.colorHex, block.fontSizePt, block.fontFamily, block.isHeading) {
        block.effectiveRuns()
    }

    val maxPt = remember(runs, block.fontSizePt) {
        runs.maxOfOrNull { it.fontSizePt } ?: block.fontSizePt
    }

    val prefixText = remember(block.listPrefix, block.isBullet, block.text) {
        when {
            block.listPrefix.isNotBlank() && !block.text.trimStart().startsWith(block.listPrefix) -> "${block.listPrefix} "
            block.isBullet && !block.text.trimStart().startsWith("•") -> "• "
            else -> ""
        }
    }

    val annotated = remember(runs, readingMode, baseInk, headingInk, block.isHeading, scaleToDp, prefixText) {
        buildAnnotatedString {
            if (prefixText.isNotEmpty() && !isEditMode) {
                append(prefixText)
            }
            for (r in runs) {
                val parsed = parseDocxHexColor(r.colorHex)
                val resolvedColor = when {
                    readingMode == DocumentReadingMode.DARK && (parsed == null || isDarkNeutral(parsed)) -> baseInk
                    readingMode == DocumentReadingMode.SEPIA && (parsed == null || isDarkNeutral(parsed)) -> baseInk
                    parsed != null -> parsed
                    block.isHeading -> headingInk
                    else -> baseInk
                }
                val bgHighlight = if (r.highlightHex.isNotBlank() && readingMode == DocumentReadingMode.NORMAL) {
                    parseDocxHexColor(r.highlightHex) ?: Color.Unspecified
                } else Color.Unspecified

                val decorations = mutableListOf<TextDecoration>()
                if (r.underline) decorations += TextDecoration.Underline
                if (r.strike) decorations += TextDecoration.LineThrough
                val deco = if (decorations.isEmpty()) TextDecoration.None else TextDecoration.combine(decorations)

                val effectivePt = when {
                    r.isSuperscript || r.isSubscript -> r.fontSizePt * 0.72f
                    else -> r.fontSizePt
                }
                pushStyle(
                    SpanStyle(
                        color = resolvedColor,
                        background = bgHighlight,
                        fontSize = ptSp(effectivePt),
                        fontWeight = if (r.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (r.italic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = deco,
                        fontFamily = mapDocxFontFamily(r.fontFamily.ifBlank { block.fontFamily }),
                        baselineShift = when {
                            r.isSuperscript -> BaselineShift.Superscript
                            r.isSubscript -> BaselineShift.Subscript
                            else -> BaselineShift.None
                        }
                    )
                )
                append(r.text)
                pop()
            }
        }
    }

    val paragraphStyle = TextStyle(
        color = baseInk,
        fontSize = ptSp(maxPt),
        lineHeight = ptSp(maxPt * block.lineSpacingMultiple.coerceIn(1.0f, 2.5f) * 1.16f),
        textAlign = toComposeAlign(block.align),
        fontFamily = mapDocxFontFamily(block.fontFamily),
        textIndent = if (block.firstLineIndentPt > 0f && block.align != DocxTextAlign.CENTER) {
            TextIndent(firstLine = ptSp(block.firstLineIndentPt))
        } else TextIndent.None
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = ptDp(block.leftIndentPt.coerceAtLeast(0f)),
                end = ptDp(block.rightIndentPt.coerceAtLeast(0f)),
                top = ptDp(block.spaceBeforePt.coerceAtLeast(0f)),
                bottom = ptDp(block.spaceAfterPt.coerceAtLeast(0f))
            )
            .then(
                if (isSelected) {
                    Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.2f), RoundedCornerShape(2.dp))
                        .border(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(2.dp))
                } else Modifier
            ),
        verticalAlignment = Alignment.Top
    ) {
        if (prefixText.isNotEmpty() && isEditMode) {
            Text(text = prefixText, style = paragraphStyle)
        }
        if (isEditMode) {
            BasicTextField(
                value = block.text,
                onValueChange = onTextChange,
                textStyle = paragraphStyle.copy(
                    fontWeight = if (block.bold || block.isHeading) FontWeight.Bold else FontWeight.Normal,
                    fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal,
                    textDecoration = if (block.underline) TextDecoration.Underline else TextDecoration.None,
                    color = parseDocxHexColor(block.colorHex)?.takeUnless {
                        readingMode != DocumentReadingMode.NORMAL && isDarkNeutral(it)
                    } ?: if (block.isHeading) headingInk else baseInk
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { if (it.isFocused) onSelect() }
                    .clickable { onSelect() }
            )
        } else {
            Text(
                text = annotated,
                style = paragraphStyle,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ProportionalDocxTable(
    block: DocxEditableBlock.Table,
    ptDp: (Float) -> Dp,
    ptSp: (Float) -> TextUnit,
    readingMode: DocumentReadingMode,
    baseInk: Color,
    headingInk: Color,
    mutedInk: Color,
    isEditMode: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onUpdateTable: ((DocxEditableBlock.Table) -> DocxEditableBlock.Table) -> Unit,
    lang: AppLanguage
) {
    val colCount = block.effectiveColumnCount()
    val weights = remember(block.columnWeights, colCount) { block.effectiveColumnWeights(colCount) }
    val richRows = remember(block.richRows, block.rows, block.hasHeaderRow) { block.effectiveRichRows() }
    val widthFrac = block.tableWidthPct.coerceIn(0.35f, 1.0f)

    val rowAlignment = when (block.tableAlign) {
        DocxTextAlign.CENTER -> Alignment.CenterHorizontally
        DocxTextAlign.RIGHT -> Alignment.End
        else -> Alignment.Start
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = ptDp(4f)),
        horizontalAlignment = rowAlignment
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(widthFrac)
                .then(
                    if (isSelected) {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.primary)
                    } else Modifier
                )
                .clickable(enabled = isEditMode) { onSelect() }
        ) {
            richRows.forEachIndexed { rIdx, rowCells ->
                Row(modifier = Modifier.fillMaxWidth()) {
                    var colCursor = 0
                    rowCells.forEachIndexed { cIdx, cell ->
                        val span = cell.colSpan.coerceIn(1, (colCount - colCursor).coerceAtLeast(1))
                        val cellWeight = (0 until span).sumOf { off ->
                            weights.getOrElse(colCursor + off) { 1f / colCount }.toDouble()
                        }.toFloat().coerceAtLeast(0.05f)
                        colCursor += span

                        ProportionalDocxTableCellView(
                            cell = cell,
                            weight = cellWeight,
                            ptDp = ptDp,
                            ptSp = ptSp,
                            readingMode = readingMode,
                            baseInk = baseInk,
                            headingInk = headingInk,
                            mutedInk = mutedInk,
                            isEditMode = isEditMode,
                            onSelect = onSelect,
                            onCellTextChange = { nextVal ->
                                onSelect()
                                onUpdateTable { tbl ->
                                    val nextPlain = tbl.rows.toMutableList()
                                    if (rIdx in nextPlain.indices) {
                                        val rowCopy = nextPlain[rIdx].toMutableList()
                                        if (cIdx in rowCopy.indices) {
                                            rowCopy[cIdx] = nextVal
                                            nextPlain[rIdx] = rowCopy
                                        }
                                    }
                                    val nextRich = tbl.effectiveRichRows().toMutableList()
                                    if (rIdx in nextRich.indices) {
                                        val rCopy = nextRich[rIdx].toMutableList()
                                        if (cIdx in rCopy.indices) {
                                            val oldCell = rCopy[cIdx]
                                            val firstP = oldCell.paragraphs.firstOrNull()
                                                ?: DocxEditableBlock.Paragraph(text = nextVal, fontSizePt = 10f, spaceAfterPt = 0f)
                                            rCopy[cIdx] = oldCell.copy(paragraphs = listOf(firstP.withUpdatedText(nextVal)))
                                            nextRich[rIdx] = rCopy
                                        }
                                    }
                                    tbl.copy(rows = nextPlain, richRows = nextRich)
                                }
                            },
                            modifier = Modifier.weight(cellWeight)
                        )
                    }
                    // Pad missing trailing cells to keep table rectangular
                    if (colCursor < colCount) {
                        val remWeight = (colCursor until colCount).sumOf { weights.getOrElse(it) { 1f / colCount }.toDouble() }.toFloat()
                        if (remWeight > 0f) Spacer(Modifier.weight(remWeight))
                    }
                }
            }
        }

        if (isEditMode && isSelected) {
            Row(
                modifier = Modifier.padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        onUpdateTable { tbl ->
                            val newPlainRow = List(colCount) { "" }
                            val templateRow = tbl.effectiveRichRows().lastOrNull()
                            val newRichRow = List(colCount) { idx ->
                                val baseBorders = templateRow?.getOrNull(idx)?.borders
                                    ?: DocxEditableBlock.Table(rows = listOf(newPlainRow)).effectiveRichRows().first().first().borders
                                DocxTableCell(
                                    paragraphs = listOf(DocxEditableBlock.Paragraph(text = "", fontSizePt = 10f, spaceAfterPt = 0f)),
                                    borders = baseBorders
                                )
                            }
                            tbl.copy(rows = tbl.rows + listOf(newPlainRow), richRows = tbl.effectiveRichRows() + listOf(newRichRow))
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(SimlabStrings.pick(lang, "Baris", "Row"), fontSize = 11.sp)
                }
                if (richRows.size > 1) {
                    IconButton(
                        onClick = {
                            onUpdateTable { tbl ->
                                tbl.copy(
                                    rows = if (tbl.rows.size > 1) tbl.rows.dropLast(1) else tbl.rows,
                                    richRows = if (tbl.richRows.size > 1) tbl.richRows.dropLast(1) else tbl.richRows
                                )
                            }
                        }
                    ) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = SimlabStrings.pick(lang, "Hapus baris terakhir", "Remove last row"),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProportionalDocxTableCellView(
    cell: DocxTableCell,
    weight: Float,
    ptDp: (Float) -> Dp,
    ptSp: (Float) -> TextUnit,
    readingMode: DocumentReadingMode,
    baseInk: Color,
    headingInk: Color,
    mutedInk: Color,
    isEditMode: Boolean,
    onSelect: () -> Unit,
    onCellTextChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor = remember(cell.shadingHex, readingMode) {
        val parsed = parseDocxHexColor(cell.shadingHex)
        when {
            parsed == null -> Color.Transparent
            readingMode == DocumentReadingMode.DARK -> Color(0xFF2D3748)
            readingMode == DocumentReadingMode.SEPIA -> Color(0xFFEBDFCA)
            else -> parsed
        }
    }
    val borderFallback = when (readingMode) {
        DocumentReadingMode.DARK -> Color(0xFF64748B)
        DocumentReadingMode.SEPIA -> Color(0xFF8C7558)
        DocumentReadingMode.NORMAL -> Color(0xFF334155)
    }

    val vAlign = when (cell.verticalAlign) {
        "center" -> Alignment.CenterVertically
        "bottom" -> Alignment.Bottom
        else -> Alignment.Top
    }

    Row(
        modifier = modifier
            .background(bgColor)
            .drawBehind {
                val b = cell.borders
                val topEdge = b.top
                if (topEdge != null && topEdge.isVisible) {
                    val c = if (readingMode == DocumentReadingMode.NORMAL) parseDocxHexColor(topEdge.colorHex) ?: borderFallback else borderFallback
                    drawLine(c, Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = (topEdge.widthPt * 1.1f).coerceAtLeast(0.75f))
                }
                val bottomEdge = b.bottom
                if (bottomEdge != null && bottomEdge.isVisible) {
                    val c = if (readingMode == DocumentReadingMode.NORMAL) parseDocxHexColor(bottomEdge.colorHex) ?: borderFallback else borderFallback
                    drawLine(c, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = (bottomEdge.widthPt * 1.1f).coerceAtLeast(0.75f))
                }
                val leftEdge = b.left
                if (leftEdge != null && leftEdge.isVisible) {
                    val c = if (readingMode == DocumentReadingMode.NORMAL) parseDocxHexColor(leftEdge.colorHex) ?: borderFallback else borderFallback
                    drawLine(c, Offset(0f, 0f), Offset(0f, size.height), strokeWidth = (leftEdge.widthPt * 1.1f).coerceAtLeast(0.75f))
                }
                val rightEdge = b.right
                if (rightEdge != null && rightEdge.isVisible) {
                    val c = if (readingMode == DocumentReadingMode.NORMAL) parseDocxHexColor(rightEdge.colorHex) ?: borderFallback else borderFallback
                    drawLine(c, Offset(size.width, 0f), Offset(size.width, size.height), strokeWidth = (rightEdge.widthPt * 1.1f).coerceAtLeast(0.75f))
                }
            }
            .padding(horizontal = ptDp(4f), vertical = ptDp(2.5f)),
        verticalAlignment = vAlign
    ) {
        if (isEditMode) {
            val firstP = cell.paragraphs.firstOrNull()
            BasicTextField(
                value = cell.plainText,
                onValueChange = onCellTextChange,
                textStyle = TextStyle(
                    color = baseInk,
                    fontSize = ptSp(firstP?.fontSizePt ?: 10f),
                    fontWeight = if (firstP?.bold == true) FontWeight.Bold else FontWeight.Normal,
                    textAlign = toComposeAlign(firstP?.align ?: DocxTextAlign.LEFT),
                    lineHeight = ptSp((firstP?.fontSizePt ?: 10f) * 1.18f)
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { if (it.isFocused) onSelect() }
            )
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                cell.paragraphs.forEach { cp ->
                    ProportionalDocxParagraph(
                        block = cp.copy(spaceAfterPt = cp.spaceAfterPt.coerceAtMost(2f)),
                        scaleToDp = 1f,
                        ptDp = ptDp,
                        ptSp = ptSp,
                        readingMode = readingMode,
                        baseInk = baseInk,
                        headingInk = headingInk,
                        isEditMode = false,
                        isSelected = false,
                        onSelect = {},
                        onTextChange = {}
                    )
                }
            }
        }
    }
}

@Composable
private fun ProportionalDocxImage(
    block: DocxEditableBlock.Image,
    contentWPt: Float,
    scaleToDp: Float,
    isSelected: Boolean,
    isEditMode: Boolean,
    onClick: () -> Unit
) {
    val bmp = remember(block.id, block.imageBytes.size) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(block.imageBytes, 0, block.imageBytes.size, bounds)
            var sample = 1
            while ((bounds.outWidth / sample) > 1280 || (bounds.outHeight / sample) > 1280) sample *= 2
            BitmapFactory.decodeByteArray(
                block.imageBytes,
                0,
                block.imageBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
        }.getOrNull()
    }
    if (bmp == null) return
    val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
    val clampedWPt = block.widthPt.coerceIn(16f, contentWPt)
    val ratio = if (block.widthPt > 0f) clampedWPt / block.widthPt else 1f
    val clampedHPt = (block.heightPt * ratio).coerceAtLeast(16f)
    val align = when (block.align) {
        DocxTextAlign.LEFT -> Alignment.CenterStart
        DocxTextAlign.RIGHT -> Alignment.CenterEnd
        else -> Alignment.Center
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = (4f * scaleToDp).dp),
        contentAlignment = align
    ) {
        Image(
            bitmap = imageBitmap,
            contentDescription = block.altText.ifBlank { "Gambar dokumen" },
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .width((clampedWPt * scaleToDp).dp)
                .height((clampedHPt * scaleToDp).dp)
                .then(
                    if (isSelected) Modifier.border(1.dp, MaterialTheme.colorScheme.primary) else Modifier
                )
                .clickable(enabled = isEditMode) { onClick() }
        )
    }
}

private fun isDarkNeutral(color: Color): Boolean {
    val lum = 0.299f * color.red + 0.587f * color.green + 0.114f * color.blue
    return lum < 0.28f
}
