package com.example.domain.documents

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

data class NormalizedPoint(val x: Float, val y: Float)

sealed interface PdfPageAnnotation {
    val id: String
    val pageIndex: Int
    val colorArgb: Int

    data class Stroke(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        override val colorArgb: Int,
        val points: List<NormalizedPoint>,
        val widthRatio: Float = 0.005f,
        val isHighlighter: Boolean = false
    ) : PdfPageAnnotation

    data class TextNote(
        override val id: String = UUID.randomUUID().toString(),
        override val pageIndex: Int,
        override val colorArgb: Int,
        val xRatio: Float,
        val yRatio: Float,
        val text: String,
        val fontSizeRatio: Float = 0.022f
    ) : PdfPageAnnotation
}

data class PdfAnnotationDocument(
    val byPage: Map<Int, List<PdfPageAnnotation>> = emptyMap(),
    val redoByPage: Map<Int, List<PdfPageAnnotation>> = emptyMap()
) {
    val hasAnyAnnotations: Boolean
        get() = byPage.values.any { it.isNotEmpty() }

    fun annotationsForPage(pageIndex: Int): List<PdfPageAnnotation> =
        byPage[pageIndex].orEmpty()

    fun canUndo(pageIndex: Int): Boolean =
        byPage[pageIndex].orEmpty().isNotEmpty()

    fun canRedo(pageIndex: Int): Boolean =
        redoByPage[pageIndex].orEmpty().isNotEmpty()

    fun addAnnotation(annotation: PdfPageAnnotation): PdfAnnotationDocument {
        val current = byPage[annotation.pageIndex].orEmpty()
        val nextByPage = byPage.toMutableMap().apply {
            put(annotation.pageIndex, current + annotation)
        }
        val nextRedo = redoByPage.toMutableMap().apply {
            remove(annotation.pageIndex)
        }
        return copy(byPage = nextByPage, redoByPage = nextRedo)
    }

    fun undo(pageIndex: Int): PdfAnnotationDocument {
        val current = byPage[pageIndex].orEmpty()
        if (current.isEmpty()) return this
        val popped = current.last()
        val nextByPage = byPage.toMutableMap().apply {
            if (current.size == 1) remove(pageIndex) else put(pageIndex, current.dropLast(1))
        }
        val nextRedo = redoByPage.toMutableMap().apply {
            put(pageIndex, redoByPage[pageIndex].orEmpty() + popped)
        }
        return copy(byPage = nextByPage, redoByPage = nextRedo)
    }

    fun redo(pageIndex: Int): PdfAnnotationDocument {
        val redoStack = redoByPage[pageIndex].orEmpty()
        if (redoStack.isEmpty()) return this
        val restored = redoStack.last()
        val nextRedo = redoByPage.toMutableMap().apply {
            if (redoStack.size == 1) remove(pageIndex) else put(pageIndex, redoStack.dropLast(1))
        }
        val nextByPage = byPage.toMutableMap().apply {
            put(pageIndex, byPage[pageIndex].orEmpty() + restored)
        }
        return copy(byPage = nextByPage, redoByPage = nextRedo)
    }

    fun clearPage(pageIndex: Int): PdfAnnotationDocument {
        if (byPage[pageIndex].isNullOrEmpty()) return this
        val nextByPage = byPage.toMutableMap().apply { remove(pageIndex) }
        val nextRedo = redoByPage.toMutableMap().apply { remove(pageIndex) }
        return copy(byPage = nextByPage, redoByPage = nextRedo)
    }
}

/**
 * Native Android PDF flattening exporter using `PdfRenderer` + `PdfDocument`.
 * Draws original PDF pages cleanly and overlays vector ink/highlighter strokes and wrapped text notes.
 */
object PdfAnnotationEngine {

    private const val MAX_RENDER_WIDTH_PX = 1654
    private const val MAX_RENDER_HEIGHT_PX = 2339

    suspend fun flattenAnnotatedPdf(
        sourcePdfFile: File,
        outputPdfFile: File,
        annotations: PdfAnnotationDocument
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourcePdfFile.exists() && sourcePdfFile.isFile) {
                "Berkas PDF sumber tidak ditemukan."
            }
            val pfd = ParcelFileDescriptor.open(sourcePdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val pdfDoc = PdfDocument()
            try {
                PdfRenderer(pfd).use { renderer ->
                    val pageCount = renderer.pageCount
                    require(pageCount > 0) { "Berkas PDF tidak memiliki halaman." }
                    for (idx in 0 until pageCount) {
                        renderer.openPage(idx).use { page ->
                            val rawW = page.width.coerceAtLeast(1)
                            val rawH = page.height.coerceAtLeast(1)
                            val scale = minOf(
                                MAX_RENDER_WIDTH_PX.toFloat() / rawW.toFloat(),
                                MAX_RENDER_HEIGHT_PX.toFloat() / rawH.toFloat(),
                                2.0f
                            ).coerceAtLeast(0.5f)
                            val bmpW = (rawW * scale).toInt().coerceIn(64, MAX_RENDER_WIDTH_PX)
                            val bmpH = (rawH * scale).toInt().coerceIn(64, MAX_RENDER_HEIGHT_PX)

                            val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                            try {
                                bitmap.eraseColor(AndroidColor.WHITE)
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                                val pageInfo = PdfDocument.PageInfo.Builder(rawW, rawH, idx + 1).create()
                                val outPage = pdfDoc.startPage(pageInfo)
                                val canvas = outPage.canvas
                                val destRect = RectF(0f, 0f, rawW.toFloat(), rawH.toFloat())
                                canvas.drawBitmap(bitmap, null, destRect, null)
                                drawAnnotationsOnCanvas(
                                    canvas = canvas,
                                    pageWidth = rawW.toFloat(),
                                    pageHeight = rawH.toFloat(),
                                    annotations = annotations.annotationsForPage(idx)
                                )
                                pdfDoc.finishPage(outPage)
                            } finally {
                                if (!bitmap.isRecycled) bitmap.recycle()
                            }
                        }
                    }
                }
                outputPdfFile.parentFile?.mkdirs()
                FileOutputStream(outputPdfFile).use { fos ->
                    pdfDoc.writeTo(fos)
                    fos.flush()
                }
                outputPdfFile
            } finally {
                pdfDoc.close()
                runCatching { pfd.close() }
            }
        }
    }

    private fun drawAnnotationsOnCanvas(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        annotations: List<PdfPageAnnotation>
    ) {
        for (ann in annotations) {
            when (ann) {
                is PdfPageAnnotation.Stroke -> {
                    if (ann.points.size < 2) continue
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = ann.colorArgb
                        alpha = if (ann.isHighlighter) 95 else 255
                        style = Paint.Style.STROKE
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = (ann.widthRatio * pageWidth).coerceAtLeast(1.5f)
                    }
                    val path = Path()
                    val first = ann.points.first()
                    path.moveTo(first.x * pageWidth, first.y * pageHeight)
                    for (i in 1 until ann.points.size) {
                        val pt = ann.points[i]
                        path.lineTo(pt.x * pageWidth, pt.y * pageHeight)
                    }
                    canvas.drawPath(path, paint)
                }
                is PdfPageAnnotation.TextNote -> {
                    val x = (ann.xRatio * pageWidth).coerceIn(8f, (pageWidth - 40f).coerceAtLeast(8f))
                    val y = (ann.yRatio * pageHeight).coerceIn(8f, (pageHeight - 24f).coerceAtLeast(8f))
                    val maxTextWidth = (pageWidth - x - 12f).toInt().coerceAtLeast(60)
                    val textSizePx = (ann.fontSizeRatio * pageWidth).coerceIn(9f, 28f)
                    val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = ann.colorArgb
                        textSize = textSizePx
                        isFakeBoldText = true
                    }
                    val layout = StaticLayout.Builder
                        .obtain(ann.text, 0, ann.text.length, textPaint, maxTextWidth)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .build()
                    val padX = 6f
                    val padY = 4f
                    val maxLineW = (0 until layout.lineCount).maxOfOrNull { layout.getLineWidth(it) } ?: 20f
                    val bgRect = RectF(
                        x - padX,
                        y - padY,
                        x + maxLineW + padX,
                        y + layout.height + padY
                    )
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = AndroidColor.argb(230, 255, 251, 235)
                        style = Paint.Style.FILL
                    }
                    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = ann.colorArgb
                        alpha = 180
                        style = Paint.Style.STROKE
                        strokeWidth = 1f
                    }
                    canvas.drawRoundRect(bgRect, 6f, 6f, bgPaint)
                    canvas.drawRoundRect(bgRect, 6f, 6f, borderPaint)
                    canvas.save()
                    canvas.translate(x, y)
                    layout.draw(canvas)
                    canvas.restore()
                }
            }
        }
    }
}
