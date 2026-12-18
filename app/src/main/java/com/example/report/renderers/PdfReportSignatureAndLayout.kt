package com.example.report.renderers

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import com.example.report.shared.CellAlign
import com.example.report.shared.CellParagraph
import com.example.report.shared.ReportBlock
import com.example.report.shared.ReportPalette
import com.example.report.shared.SignerMode
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal object PdfReportSignatureAndLayout {

    // --- SIGNATURE BLOCK ---
    fun measureSignatureBlockHeight(block: ReportBlock.SignatureBlock, contentWidth: Float): Float {
        if (block.columns.isEmpty()) return 0f
        val hasDateLine = block.columns.any { it.dateLine.isNotBlank() }
        val dateH = if (hasDateLine) 15f else 0f
        val colW = if (block.columns.size == 1 && block.singleColumnRightThird) {
            contentWidth / 3f
        } else {
            contentWidth / block.columns.size.toFloat()
        }
        val textW = (colW - 8f).coerceAtLeast(40f)
        var maxHeaderH = 0f
        var maxFooterH = 0f
        for (col in block.columns) {
            val h = buildSingleParagraphLayout(
                text = "${col.preText}\n${col.roleTitle}",
                widthPt = textW,
                fontSizePt = 9.5f,
                bold = false,
                italic = false,
                colorHex = ReportPalette.TEXT_DARK,
                align = CellAlign.CENTER
            ).height.toFloat()
            maxHeaderH = max(maxHeaderH, h)

            val nameH = buildSingleParagraphLayout(
                text = col.nameText,
                widthPt = textW,
                fontSizePt = 9.5f,
                bold = true,
                italic = false,
                colorHex = ReportPalette.TEXT_DARK,
                align = CellAlign.CENTER,
                underline = true
            ).height.toFloat()
            val nipH = buildSingleParagraphLayout(
                text = col.nipText,
                widthPt = textW,
                fontSizePt = 9.0f,
                bold = false,
                italic = false,
                colorHex = ReportPalette.TEXT_DARK,
                align = CellAlign.CENTER
            ).height.toFloat()
            maxFooterH = max(maxFooterH, nameH + 3f + nipH)
        }
        val sigSpaceH = PdfReportRenderer.cm(2.6f)
        return dateH + maxHeaderH + 4f + sigSpaceH + maxFooterH + 4f
    }

    fun drawSignatureBlock(
        canvas: Canvas,
        block: ReportBlock.SignatureBlock,
        bitmaps: Map<String, Bitmap>,
        leftX: Float,
        startY: Float,
        contentWidth: Float
    ) {
        if (block.columns.isEmpty()) return
        val isSingleRight = block.columns.size == 1 && block.singleColumnRightThird
        val colW = if (isSingleRight) contentWidth / 3f else contentWidth / block.columns.size.toFloat()
        val hasDateLine = block.columns.any { it.dateLine.isNotBlank() }
        val dateH = if (hasDateLine) 15f else 0f

        var maxHeaderH = 0f
        val headerLayouts = block.columns.map { col ->
            val lay = buildSingleParagraphLayout(
                text = "${col.preText}\n${col.roleTitle}",
                widthPt = (colW - 8f).coerceAtLeast(40f),
                fontSizePt = 9.5f,
                bold = false,
                italic = false,
                colorHex = ReportPalette.TEXT_DARK,
                align = CellAlign.CENTER
            )
            maxHeaderH = max(maxHeaderH, lay.height.toFloat())
            lay
        }

        val sigSpaceTop = startY + dateH + maxHeaderH + 4f
        val sigSpaceH = PdfReportRenderer.cm(2.6f)
        val nameTop = sigSpaceTop + sigSpaceH

        block.columns.forEachIndexed { idx, col ->
            val colLeft = if (isSingleRight) {
                leftX + contentWidth * (2f / 3f)
            } else {
                leftX + idx * colW
            }

            if (col.dateLine.isNotBlank()) {
                val dateLay = buildSingleParagraphLayout(
                    text = col.dateLine,
                    widthPt = (colW - 8f).coerceAtLeast(40f),
                    fontSizePt = 9.5f,
                    bold = false,
                    italic = false,
                    colorHex = ReportPalette.TEXT_DARK,
                    align = CellAlign.CENTER
                )
                canvas.save()
                canvas.translate(colLeft + 4f, startY)
                dateLay.draw(canvas)
                canvas.restore()
            }

            // Bottom-align pre + roleTitle so jabatan aligns cleanly across columns
            val hdrLay = headerLayouts[idx]
            val hdrY = startY + dateH + (maxHeaderH - hdrLay.height.toFloat())
            canvas.save()
            canvas.translate(colLeft + 4f, hdrY)
            hdrLay.draw(canvas)
            canvas.restore()

            if (col.mode == SignerMode.DIGITAL && col.signatureImageKey != null) {
                val bmp = bitmaps[col.signatureImageKey]
                val maxImgW = min(PdfReportRenderer.cm(3.4f), colW - 10f)
                val maxImgH = PdfReportRenderer.cm(1.7f)
                val imgTop = sigSpaceTop + 6f
                if (bmp != null && !bmp.isRecycled) {
                    val imgLeft = colLeft + (colW - maxImgW) / 2f
                    drawBitmapFitCenter(canvas, bmp, RectF(imgLeft, imgTop, imgLeft + maxImgW, imgTop + maxImgH))
                }
                if (col.captionText.isNotBlank()) {
                    val capLay = buildSingleParagraphLayout(
                        text = col.captionText,
                        widthPt = (colW - 4f).coerceAtLeast(40f),
                        fontSizePt = 7.0f,
                        bold = false,
                        italic = true,
                        colorHex = ReportPalette.TEXT_MUTED,
                        align = CellAlign.CENTER
                    )
                    canvas.save()
                    canvas.translate(colLeft + 2f, imgTop + maxImgH + 2f)
                    capLay.draw(canvas)
                    canvas.restore()
                }
            }

            val nameLay = buildSingleParagraphLayout(
                text = col.nameText,
                widthPt = (colW - 8f).coerceAtLeast(40f),
                fontSizePt = 9.5f,
                bold = true,
                italic = false,
                colorHex = ReportPalette.TEXT_DARK,
                align = CellAlign.CENTER,
                underline = true
            )
            canvas.save()
            canvas.translate(colLeft + 4f, nameTop)
            nameLay.draw(canvas)
            canvas.restore()

            val colNipTop = nameTop + nameLay.height.toFloat() + 3f
            val nipLay = buildSingleParagraphLayout(
                text = col.nipText,
                widthPt = (colW - 8f).coerceAtLeast(40f),
                fontSizePt = 9.0f,
                bold = false,
                italic = false,
                colorHex = ReportPalette.TEXT_DARK,
                align = CellAlign.CENTER
            )
            canvas.save()
            canvas.translate(colLeft + 4f, colNipTop)
            nipLay.draw(canvas)
            canvas.restore()
        }
    }

    // --- VERIFICATION BLOCK ---
    fun measureVerificationBlockHeight(
        block: ReportBlock.VerificationBlock,
        contentWidth: Float
    ): Float {
        val pad = 8f
        val qrSize = PdfReportRenderer.cm(1.8f)
        val textW = (contentWidth - qrSize - pad * 3f).coerceAtLeast(100f)
        val hdrH = buildSingleParagraphLayout("VERIFIKASI KEASLIAN DOKUMEN RESMI", textW, 8.5f, true, false, "#0F766E", CellAlign.LEFT).height
        val codeH = buildSingleParagraphLayout("Kode Verifikasi: ${block.verificationCode}  •  No. Dokumen: ${block.docNo}", textW, 9.0f, true, false, ReportPalette.TEXT_DARK, CellAlign.LEFT).height
        val metaH = buildSingleParagraphLayout("Diterbitkan: ${block.issuedAtText}  •  Oleh: ${block.issuedByText}", textW, 8.0f, false, false, ReportPalette.TEXT_MUTED, CellAlign.LEFT).height
        val capH = buildSingleParagraphLayout(block.captionText, textW, 7.5f, false, true, ReportPalette.TEXT_CONTACT, CellAlign.LEFT).height
        val textTotal = (hdrH + 3 + codeH + 2 + metaH + 2 + capH).toFloat()
        return max(qrSize, textTotal) + pad * 2f + 4f
    }

    fun drawVerificationBlock(
        canvas: Canvas,
        block: ReportBlock.VerificationBlock,
        bitmaps: Map<String, Bitmap>,
        leftX: Float,
        startY: Float,
        contentWidth: Float
    ) {
        val pad = 8f
        val qrSize = PdfReportRenderer.cm(1.8f)
        val textLeft = leftX + pad + qrSize + pad
        val textW = (contentWidth - qrSize - pad * 3f).coerceAtLeast(100f)

        val hdrLay = buildSingleParagraphLayout("VERIFIKASI KEASLIAN DOKUMEN RESMI", textW, 8.5f, true, false, "#0F766E", CellAlign.LEFT)
        val codeLay = buildSingleParagraphLayout("Kode Verifikasi: ${block.verificationCode}  •  No. Dokumen: ${block.docNo}", textW, 9.0f, true, false, ReportPalette.TEXT_DARK, CellAlign.LEFT)
        val metaLay = buildSingleParagraphLayout("Diterbitkan: ${block.issuedAtText}  •  Oleh: ${block.issuedByText}", textW, 8.0f, false, false, ReportPalette.TEXT_MUTED, CellAlign.LEFT)
        val capLay = buildSingleParagraphLayout(block.captionText, textW, 7.5f, false, true, ReportPalette.TEXT_CONTACT, CellAlign.LEFT)

        val textTotalH = hdrLay.height + 3 + codeLay.height + 2 + metaLay.height + 2 + capLay.height
        val boxH = max(qrSize, textTotalH.toFloat()) + pad * 2f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = PdfReportRenderer.parseColor("F8FAFC")
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = PdfReportRenderer.parseColor(ReportPalette.FOOTER_LINE_HEX)
            strokeWidth = 0.8f
        }
        val boxRect = RectF(leftX, startY, leftX + contentWidth, startY + boxH)
        canvas.drawRoundRect(boxRect, 4f, 4f, bgPaint)
        canvas.drawRoundRect(boxRect, 4f, 4f, borderPaint)

        val qrTop = startY + (boxH - qrSize) / 2f
        val qrRect = RectF(leftX + pad, qrTop, leftX + pad + qrSize, qrTop + qrSize)
        val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRect(qrRect, whitePaint)
        canvas.drawRect(qrRect, borderPaint)

        val qrBmp = block.qrImageKey?.let { bitmaps[it] }
        if (qrBmp != null && !qrBmp.isRecycled) {
            drawBitmapFitCenter(canvas, qrBmp, RectF(qrRect.left + 2f, qrRect.top + 2f, qrRect.right - 2f, qrRect.bottom - 2f))
        }

        var ty = startY + ((boxH - textTotalH) / 2f).coerceAtLeast(pad)
        listOf(hdrLay to 3f, codeLay to 2f, metaLay to 2f, capLay to 0f).forEach { (lay, gap) ->
            canvas.save()
            canvas.translate(textLeft, ty)
            lay.draw(canvas)
            canvas.restore()
            ty += lay.height + gap
        }
    }

    // --- FOOTER ---
    fun drawFooter(
        canvas: Canvas,
        leftX: Float,
        rightX: Float,
        footerTopY: Float,
        footerLeftText: String,
        pageNum: Int,
        totalPages: Int
    ) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PdfReportRenderer.parseColor(ReportPalette.FOOTER_LINE_HEX)
            strokeWidth = 0.6f
        }
        canvas.drawLine(leftX, footerTopY, rightX, footerTopY, linePaint)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PdfReportRenderer.parseColor(ReportPalette.TEXT_FOOTER)
            textSize = 7.5f
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val textY = footerTopY + 11f
        canvas.drawText(footerLeftText, leftX, textY, textPaint)

        val rightText = "Halaman $pageNum dari $totalPages"
        val rightW = textPaint.measureText(rightText)
        canvas.drawText(rightText, rightX - rightW, textY, textPaint)
    }

    // --- TEXT & BITMAP HELPERS ---
    fun buildNoteLayout(block: ReportBlock.NoteBlock, widthPt: Float): StaticLayout {
        val ssb = SpannableStringBuilder()
        if (block.boldPrefix.isNotBlank()) {
            val start = ssb.length
            ssb.append(block.boldPrefix)
            val style = if (block.italic) Typeface.BOLD_ITALIC else Typeface.BOLD
            ssb.setSpan(StyleSpan(style), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val startBody = ssb.length
        ssb.append(block.text)
        if (block.italic) {
            ssb.setSpan(StyleSpan(Typeface.ITALIC), startBody, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PdfReportRenderer.parseColor(ReportPalette.TEXT_DARK)
            textSize = block.fontSizePt
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        return StaticLayout.Builder.obtain(ssb, 0, ssb.length, paint, widthPt.roundToInt().coerceAtLeast(10))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.08f)
            .setIncludePad(false)
            .build()
    }

    fun buildParagraphLayout(
        para: CellParagraph,
        widthPt: Float,
        defaultFontSizePt: Float
    ): StaticLayout {
        val ssb = SpannableStringBuilder()
        val firstSize = para.spans.firstOrNull()?.fontSizePt ?: defaultFontSizePt
        for (span in para.spans) {
            val start = ssb.length
            ssb.append(span.text)
            val tfStyle = when {
                span.bold && span.italic -> Typeface.BOLD_ITALIC
                span.bold -> Typeface.BOLD
                span.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (tfStyle != Typeface.NORMAL) {
                ssb.setSpan(StyleSpan(tfStyle), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.underline) {
                ssb.setSpan(UnderlineSpan(), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            ssb.setSpan(ForegroundColorSpan(PdfReportRenderer.parseColor(span.colorHex)), start, ssb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PdfReportRenderer.parseColor(ReportPalette.TEXT_DARK)
            textSize = firstSize
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        val align = when (para.align) {
            CellAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
            CellAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            CellAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        return StaticLayout.Builder.obtain(ssb, 0, ssb.length, paint, widthPt.roundToInt().coerceAtLeast(10))
            .setAlignment(align)
            .setLineSpacing(0f, 1.06f)
            .setIncludePad(false)
            .build()
    }

    fun buildSingleParagraphLayout(
        text: String,
        widthPt: Float,
        fontSizePt: Float,
        bold: Boolean,
        italic: Boolean,
        colorHex: String,
        align: CellAlign,
        underline: Boolean = false
    ): StaticLayout {
        val tfStyle = when {
            bold && italic -> Typeface.BOLD_ITALIC
            bold -> Typeface.BOLD
            italic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = PdfReportRenderer.parseColor(colorHex)
            textSize = fontSizePt
            typeface = Typeface.create(Typeface.SERIF, tfStyle)
            isUnderlineText = underline
        }
        val layoutAlign = when (align) {
            CellAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
            CellAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
            CellAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPt.roundToInt().coerceAtLeast(10))
            .setAlignment(layoutAlign)
            .setLineSpacing(0f, 1.06f)
            .setIncludePad(false)
            .build()
    }

    fun drawBitmapFitCenter(canvas: Canvas, bmp: Bitmap, bounds: RectF) {
        if (bmp.width <= 0 || bmp.height <= 0 || bounds.width() <= 0f || bounds.height() <= 0f) return
        val scale = min(bounds.width() / bmp.width.toFloat(), bounds.height() / bmp.height.toFloat())
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val left = bounds.left + (bounds.width() - drawW) / 2f
        val top = bounds.top + (bounds.height() - drawH) / 2f
        val dst = RectF(left, top, left + drawW, top + drawH)
        canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    }
}
