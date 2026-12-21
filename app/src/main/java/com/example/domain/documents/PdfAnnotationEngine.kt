package com.example.domain.documents

import android.content.Context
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
import android.util.Log
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.hypot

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

    /**
     * Removes the top-most annotation intersecting `(xRatio, yRatio)` within [radiusRatio].
     * Pushes removed item onto the redo stack so Undo/Redo stays consistent.
     */
    fun eraseNear(
        pageIndex: Int,
        xRatio: Float,
        yRatio: Float,
        radiusRatio: Float = 0.045f
    ): PdfAnnotationDocument {
        val current = byPage[pageIndex].orEmpty()
        if (current.isEmpty()) return this
        val hitIndex = current.indexOfLast { ann ->
            when (ann) {
                is PdfPageAnnotation.Stroke -> ann.points.any { pt ->
                    hypot((pt.x - xRatio).toDouble(), (pt.y - yRatio).toDouble()) <= radiusRatio + ann.widthRatio
                }
                is PdfPageAnnotation.TextNote -> {
                    hypot((ann.xRatio - xRatio).toDouble(), (ann.yRatio - yRatio).toDouble()) <= radiusRatio * 1.6
                }
            }
        }
        if (hitIndex < 0) return this
        val removed = current[hitIndex]
        val remaining = current.toMutableList().apply { removeAt(hitIndex) }
        val nextByPage = byPage.toMutableMap().apply {
            if (remaining.isEmpty()) remove(pageIndex) else put(pageIndex, remaining)
        }
        val nextRedo = redoByPage.toMutableMap().apply {
            put(pageIndex, redoByPage[pageIndex].orEmpty() + removed)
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
 * PDF Annotation Exporter using **PdfBox-Android** as primary vector engine
 * (preserves original crisp PDF text, links, and metadata) with safe fallback to
 * native Android `PdfRenderer` + `PdfDocument` flattening when required.
 */
object PdfAnnotationEngine {

    private const val TAG = "PdfAnnotationEngine"
    private const val MAX_RENDER_WIDTH_PX = 1654
    private const val MAX_RENDER_HEIGHT_PX = 2339
    private val pdfBoxInitialized = AtomicBoolean(false)

    fun ensurePdfBoxInitialized(context: Context) {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            runCatching {
                PDFBoxResourceLoader.init(context.applicationContext)
            }.onFailure {
                pdfBoxInitialized.set(false)
                Log.w(TAG, "PDFBoxResourceLoader init failed: ${it.message}")
            }
        }
    }

    /**
     * Converts normalized top-down `(0..1, 0..1)` screen coordinates into PDF bottom-up
     * page coordinates accounting for page `CropBox`/`MediaBox` origin and rotation.
     */
    internal fun normalizedToPdfPoint(
        nx: Float,
        ny: Float,
        boxX: Float,
        boxY: Float,
        boxW: Float,
        boxH: Float,
        rotationDeg: Int
    ): Pair<Float, Float> {
        val x = nx.coerceIn(0f, 1f)
        val y = ny.coerceIn(0f, 1f)
        return when (((rotationDeg % 360) + 360) % 360) {
            90 -> Pair(boxX + (1f - y) * boxW, boxY + (1f - x) * boxH)
            180 -> Pair(boxX + (1f - x) * boxW, boxY + y * boxH)
            270 -> Pair(boxX + y * boxW, boxY + x * boxH)
            else -> Pair(boxX + x * boxW, boxY + (1f - y) * boxH)
        }
    }

    suspend fun flattenAnnotatedPdf(
        sourcePdfFile: File,
        outputPdfFile: File,
        annotations: PdfAnnotationDocument,
        context: Context? = null
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            require(sourcePdfFile.exists() && sourcePdfFile.isFile) {
                "Berkas PDF sumber tidak ditemukan."
            }
            if (context != null) {
                val pdfBoxResult = runCatching {
                    ensurePdfBoxInitialized(context)
                    saveWithPdfBox(sourcePdfFile, outputPdfFile, annotations)
                }
                if (pdfBoxResult.isSuccess) {
                    return@runCatching pdfBoxResult.getOrThrow()
                }
                Log.w(TAG, "PdfBox save failed, falling back to native PdfDocument: ${pdfBoxResult.exceptionOrNull()?.message}")
            }
            saveWithAndroidPdfDocument(sourcePdfFile, outputPdfFile, annotations)
        }
    }

    private fun saveWithPdfBox(
        sourcePdfFile: File,
        outputPdfFile: File,
        annotations: PdfAnnotationDocument
    ): File {
        PDDocument.load(sourcePdfFile).use { pdDoc ->
            val totalPages = pdDoc.numberOfPages
            require(totalPages > 0) { "Berkas PDF tidak memiliki halaman." }

            for (idx in 0 until totalPages) {
                val pageAnnotations = annotations.annotationsForPage(idx)
                if (pageAnnotations.isEmpty()) continue
                val page: PDPage = pdDoc.getPage(idx)
                val box = page.cropBox ?: page.mediaBox
                val boxX = box.lowerLeftX
                val boxY = box.lowerLeftY
                val boxW = box.width.coerceAtLeast(1f)
                val boxH = box.height.coerceAtLeast(1f)
                val rot = page.rotation

                PDPageContentStream(
                    pdDoc,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    for (ann in pageAnnotations) {
                        when (ann) {
                            is PdfPageAnnotation.Stroke -> {
                                if (ann.points.size < 2) continue
                                val r = AndroidColor.red(ann.colorArgb) / 255f
                                val g = AndroidColor.green(ann.colorArgb) / 255f
                                val b = AndroidColor.blue(ann.colorArgb) / 255f
                                cs.saveGraphicsState()
                                val gs = PDExtendedGraphicsState().apply {
                                    strokingAlphaConstant = if (ann.isHighlighter) 0.38f else 1.0f
                                }
                                cs.setGraphicsStateParameters(gs)
                                cs.setStrokingColor(r, g, b)
                                cs.setLineWidth((ann.widthRatio * boxW).coerceAtLeast(1.2f))
                                cs.setLineCapStyle(1) // Round cap
                                cs.setLineJoinStyle(1) // Round join
                                val first = normalizedToPdfPoint(
                                    ann.points.first().x,
                                    ann.points.first().y,
                                    boxX, boxY, boxW, boxH, rot
                                )
                                cs.moveTo(first.first, first.second)
                                for (i in 1 until ann.points.size) {
                                    val pt = normalizedToPdfPoint(
                                        ann.points[i].x,
                                        ann.points[i].y,
                                        boxX, boxY, boxW, boxH, rot
                                    )
                                    cs.lineTo(pt.first, pt.second)
                                }
                                cs.stroke()
                                cs.restoreGraphicsState()
                            }
                            is PdfPageAnnotation.TextNote -> {
                                val r = AndroidColor.red(ann.colorArgb) / 255f
                                val g = AndroidColor.green(ann.colorArgb) / 255f
                                val b = AndroidColor.blue(ann.colorArgb) / 255f
                                val fontSize = (ann.fontSizeRatio * boxW).coerceIn(8f, 24f)
                                val safeText = sanitizeWinAnsi(ann.text)
                                val lines = wrapPdfText(safeText, fontSize, (boxW * 0.45f).coerceAtLeast(60f))
                                val maxLineW = lines.maxOfOrNull {
                                    runCatching { PDType1Font.HELVETICA_BOLD.getStringWidth(it) / 1000f * fontSize }.getOrDefault(it.length * fontSize * 0.55f)
                                } ?: 24f
                                val lineH = fontSize * 1.25f
                                val padX = 5f
                                val padY = 4f
                                val totalH = lines.size * lineH + padY * 2f
                                val anchor = normalizedToPdfPoint(ann.xRatio, ann.yRatio, boxX, boxY, boxW, boxH, rot)
                                val rectX = anchor.first.coerceIn(boxX + 4f, (boxX + boxW - maxLineW - padX * 2f - 4f).coerceAtLeast(boxX + 4f))
                                val rectY = (anchor.second - totalH).coerceIn(boxY + 4f, (boxY + boxH - totalH - 4f).coerceAtLeast(boxY + 4f))

                                cs.saveGraphicsState()
                                val gs = PDExtendedGraphicsState().apply {
                                    nonStrokingAlphaConstant = 0.90f
                                }
                                cs.setGraphicsStateParameters(gs)
                                cs.setNonStrokingColor(255f / 255f, 251f / 255f, 235f / 255f)
                                cs.addRect(rectX, rectY, maxLineW + padX * 2f, totalH)
                                cs.fill()
                                cs.setStrokingColor(r, g, b)
                                cs.setLineWidth(0.9f)
                                cs.addRect(rectX, rectY, maxLineW + padX * 2f, totalH)
                                cs.stroke()
                                cs.setNonStrokingColor(r, g, b)
                                cs.beginText()
                                cs.setFont(PDType1Font.HELVETICA_BOLD, fontSize)
                                var textY = rectY + totalH - padY - fontSize
                                for ((lineIdx, line) in lines.withIndex()) {
                                    if (lineIdx == 0) {
                                        cs.newLineAtOffset(rectX + padX, textY)
                                    } else {
                                        cs.newLineAtOffset(0f, -lineH)
                                    }
                                    cs.showText(line)
                                    textY -= lineH
                                }
                                cs.endText()
                                cs.restoreGraphicsState()
                            }
                        }
                    }
                }
            }
            outputPdfFile.parentFile?.mkdirs()
            pdDoc.save(outputPdfFile)
        }
        return outputPdfFile
    }

    private fun sanitizeWinAnsi(input: String): String =
        input.replace('\r', ' ').map { ch ->
            if (ch.code in 0x20..0x7E || ch.code in 0xA0..0xFF || ch == '\n') ch else '?'
        }.joinToString("")

    private fun wrapPdfText(text: String, fontSize: Float, maxWidth: Float): List<String> {
        val result = mutableListOf<String>()
        val estCharsPerLine = (maxWidth / (fontSize * 0.56f)).toInt().coerceAtLeast(8)
        for (rawLine in text.split('\n')) {
            val words = rawLine.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            var current = StringBuilder()
            for (word in words) {
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (candidate.length <= estCharsPerLine) {
                    current = StringBuilder(candidate)
                } else {
                    if (current.isNotEmpty()) result += current.toString()
                    current = StringBuilder(word.take(estCharsPerLine))
                }
            }
            if (current.isNotEmpty()) result += current.toString()
        }
        return result.ifEmpty { listOf("") }
    }

    private fun saveWithAndroidPdfDocument(
        sourcePdfFile: File,
        outputPdfFile: File,
        annotations: PdfAnnotationDocument
    ): File {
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
            return outputPdfFile
        } finally {
            pdfDoc.close()
            runCatching { pfd.close() }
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
