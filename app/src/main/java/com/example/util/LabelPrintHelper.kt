package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.model.Asset
import com.example.data.model.Lab
import com.example.data.repository.AppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import java.io.FileOutputStream
import kotlin.math.ceil

object LabelPrintHelper {

    const val DEFAULT_COLUMNS = 2
    const val DEFAULT_ROWS = 5
    const val LABELS_PER_PAGE = DEFAULT_COLUMNS * DEFAULT_ROWS

    tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    fun totalLabelPages(itemCount: Int, perPage: Int = LABELS_PER_PAGE): Int {
        if (itemCount <= 0 || perPage <= 0) return 0
        return ceil(itemCount.toDouble() / perPage.toDouble()).toInt()
    }

    fun <T> paginateLabels(items: List<T>, perPage: Int = LABELS_PER_PAGE): List<List<T>> {
        if (items.isEmpty() || perPage <= 0) return emptyList()
        return items.chunked(perPage)
    }

    fun printAssetLabels(
        context: Context,
        assets: List<Asset>,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        jobName: String? = null
    ): Result<Int> = runCatching {
        require(assets.isNotEmpty()) {
            SimlabStrings.pick(
                language,
                "Tidak ada data aset untuk dicetak.",
                "No asset records available to print."
            )
        }
        val activity = context.findActivity()
            ?: error(
                SimlabStrings.pick(
                    language,
                    "Pencetakan hanya dapat dijalankan dari layar aktif aplikasi.",
                    "Printing must be started from an active app screen."
                )
            )
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error(
                SimlabStrings.pick(
                    language,
                    "Layanan cetak perangkat tidak tersedia.",
                    "Device print service is unavailable."
                )
            )

        val resolvedJobName = jobName?.takeIf { it.isNotBlank() }
            ?: SimlabStrings.pick(
                language,
                "Label QR Inventaris SIMLAB (${assets.size} Aset)",
                "SIMLAB Inventory QR Labels (${assets.size} Assets)"
            )
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val pages = paginateLabels(assets, LABELS_PER_PAGE)
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            fileName = "simlab_inventory_labels_${assets.size}.pdf",
            onDrawLabel = { canvas, rect, asset ->
                drawAssetLabelOnPdfCanvas(
                    canvas = canvas,
                    rect = rect,
                    asset = asset,
                    schoolName = schoolName,
                    language = language
                )
            },
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "Label QR Inventaris • ${schoolName.ifBlank { "SIMLAB" }}",
                "Inventory QR Labels • ${schoolName.ifBlank { "SIMLAB" }}"
            ),
            totalItems = assets.size,
            language = language
        )
        printManager.print(resolvedJobName, adapter, attributes)
        pages.size
    }

    fun printLabLabels(
        context: Context,
        labs: List<Lab>,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        jobName: String? = null
    ): Result<Int> = runCatching {
        require(labs.isNotEmpty()) {
            SimlabStrings.pick(
                language,
                "Tidak ada data Ruang Lab untuk dicetak.",
                "No Lab Room records available to print."
            )
        }
        val activity = context.findActivity()
            ?: error(
                SimlabStrings.pick(
                    language,
                    "Pencetakan hanya dapat dijalankan dari layar aktif aplikasi.",
                    "Printing must be started from an active app screen."
                )
            )
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error(
                SimlabStrings.pick(
                    language,
                    "Layanan cetak perangkat tidak tersedia.",
                    "Device print service is unavailable."
                )
            )

        val resolvedJobName = jobName?.takeIf { it.isNotBlank() }
            ?: SimlabStrings.pick(
                language,
                "Label QR Ruang Lab SIMLAB (${labs.size} Lab)",
                "SIMLAB Lab Room QR Labels (${labs.size} Rooms)"
            )
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        val pages = paginateLabels(labs, LABELS_PER_PAGE)
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            fileName = "simlab_room_labels_${labs.size}.pdf",
            onDrawLabel = { canvas, rect, lab ->
                drawLabLabelOnPdfCanvas(
                    canvas = canvas,
                    rect = rect,
                    lab = lab,
                    schoolName = schoolName,
                    language = language
                )
            },
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "Label QR Ruang Lab • ${schoolName.ifBlank { "SIMLAB" }}",
                "Lab Room QR Labels • ${schoolName.ifBlank { "SIMLAB" }}"
            ),
            totalItems = labs.size,
            language = language
        )
        printManager.print(resolvedJobName, adapter, attributes)
        pages.size
    }

    private class MultiLabelPdfPrintAdapter<T>(
        private val pages: List<List<T>>,
        private val fileName: String,
        private val pageHeaderTitle: String,
        private val totalItems: Int,
        private val language: AppLanguage,
        private val onDrawLabel: (canvas: Canvas, rect: RectF, item: T) -> Unit
    ) : PrintDocumentAdapter() {

        private var pageWidthPt = 595
        private var pageHeightPt = 842

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }

            val mediaSize = newAttributes.mediaSize
            if (mediaSize != null && mediaSize.widthMils > 0 && mediaSize.heightMils > 0) {
                // Convert mils (1/1000 inch) to PostScript points (72 pt/inch)
                pageWidthPt = ((mediaSize.widthMils * 72f) / 1000f).toInt().coerceAtLeast(320)
                pageHeightPt = ((mediaSize.heightMils * 72f) / 1000f).toInt().coerceAtLeast(420)
            } else {
                pageWidthPt = 595
                pageHeightPt = 842
            }

            val info = PrintDocumentInfo.Builder(fileName)
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(pages.size.coerceAtLeast(1))
                .build()
            callback.onLayoutFinished(info, newAttributes != oldAttributes)
        }

        override fun onWrite(
            pageRanges: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val document = PdfDocument()
            try {
                val writtenPages = mutableListOf<PageRange>()
                pages.forEachIndexed { pageIndex, itemsOnPage ->
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    if (!isPageInRange(pageIndex, pageRanges)) return@forEachIndexed

                    val pageInfo = PdfDocument.PageInfo.Builder(pageWidthPt, pageHeightPt, pageIndex + 1).create()
                    val page = document.startPage(pageInfo)
                    drawPageGrid(
                        canvas = page.canvas,
                        pageWidth = pageWidthPt.toFloat(),
                        pageHeight = pageHeightPt.toFloat(),
                        pageIndex = pageIndex,
                        totalPages = pages.size,
                        items = itemsOnPage
                    )
                    document.finishPage(page)
                    writtenPages.add(PageRange(pageIndex, pageIndex))
                }

                FileOutputStream(destination.fileDescriptor).use { out ->
                    document.writeTo(out)
                }
                val resultRanges = if (writtenPages.isEmpty()) {
                    arrayOf(PageRange.ALL_PAGES)
                } else {
                    writtenPages.toTypedArray()
                }
                callback.onWriteFinished(resultRanges)
            } catch (t: Throwable) {
                callback.onWriteFailed(t.message ?: "Failed to render print PDF")
            } finally {
                document.close()
            }
        }

        private fun drawPageGrid(
            canvas: Canvas,
            pageWidth: Float,
            pageHeight: Float,
            pageIndex: Int,
            totalPages: Int,
            items: List<T>
        ) {
            canvas.drawColor(Color.WHITE)

            val outerMarginX = 24f
            val topHeaderHeight = 28f
            val outerMarginTop = 20f
            val outerMarginBottom = 22f
            val colGap = 12f
            val rowGap = 10f

            val pageHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 9.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val metaText = "$pageHeaderTitle  •  ${
                SimlabStrings.pick(
                    language,
                    "Total $totalItems label • Hal ${pageIndex + 1}/$totalPages",
                    "Total $totalItems labels • Page ${pageIndex + 1}/$totalPages"
                )
            }"
            canvas.drawText(metaText, outerMarginX, outerMarginTop + 12f, pageHeaderPaint)

            val contentTop = outerMarginTop + topHeaderHeight
            val usableWidth = (pageWidth - outerMarginX * 2f - colGap * (DEFAULT_COLUMNS - 1)).coerceAtLeast(100f)
            val usableHeight = (pageHeight - contentTop - outerMarginBottom - rowGap * (DEFAULT_ROWS - 1)).coerceAtLeast(100f)
            val cellWidth = usableWidth / DEFAULT_COLUMNS.toFloat()
            val cellHeight = usableHeight / DEFAULT_ROWS.toFloat()

            items.forEachIndexed { idx, item ->
                val row = idx / DEFAULT_COLUMNS
                val col = idx % DEFAULT_COLUMNS
                val left = outerMarginX + col * (cellWidth + colGap)
                val top = contentTop + row * (cellHeight + rowGap)
                val rect = RectF(left, top, left + cellWidth, top + cellHeight)
                onDrawLabel(canvas, rect, item)
            }
        }

        private fun isPageInRange(pageIndex: Int, ranges: Array<out PageRange>): Boolean {
            if (ranges.isEmpty()) return true
            return ranges.any { range ->
                range == PageRange.ALL_PAGES || (pageIndex >= range.start && pageIndex <= range.end)
            }
        }
    }

    private fun drawAssetLabelOnPdfCanvas(
        canvas: Canvas,
        rect: RectF,
        asset: Asset,
        schoolName: String,
        language: AppLanguage
    ) {
        val accent = Color.parseColor("#0F766E")
        val cardRadius = 8f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = 1.4f
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, borderPaint)

        val padding = 8f
        val headerHeight = (rect.height() * 0.20f).coerceIn(18f, 26f)
        val headerRect = RectF(
            rect.left + padding,
            rect.top + padding,
            rect.right - padding,
            rect.top + padding + headerHeight
        )
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accent
        }
        canvas.drawRoundRect(headerRect, 5f, 5f, headerPaint)

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerText = "${SimlabStrings.pick(language, "INVENTARIS", "INVENTORY")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase()}"
        canvas.drawText(
            headerText.take(36),
            headerRect.left + 7f,
            headerRect.centerY() + 3f,
            headerTextPaint
        )

        val bodyTop = headerRect.bottom + 7f
        val bodyBottom = rect.bottom - padding
        val qrSize = (bodyBottom - bodyTop).coerceAtMost(rect.width() * 0.34f).coerceAtLeast(48f)
        val qrLeft = rect.left + padding
        val qrTop = bodyTop + ((bodyBottom - bodyTop - qrSize) / 2f).coerceAtLeast(0f)
        val qrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)

        val qrBitmap = QrCodeUtils.generateQrBitmap(QrCodeUtils.encodeAssetQrPayload(asset), 256)
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, null, qrRect, null)
            qrBitmap.recycle()
        }

        val textLeft = qrRect.right + 9f
        val textWidth = (rect.right - padding - textLeft).toInt().coerceAtLeast(40)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 10.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(asset.code.ifBlank { "-" }.take(22), textLeft, bodyTop + 10f, codePaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeName = asset.name.ifBlank { SimlabStrings.pick(language, "Aset Lab", "Lab Asset") }
        val nameLayout = StaticLayout.Builder.obtain(safeName, 0, safeName.length, namePaint, textWidth)
            .setMaxLines(2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(textLeft, bodyTop + 15f)
        nameLayout.draw(canvas)
        canvas.restore()

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 7.6f
        }
        val labLine = "Lab ${asset.labId} • ${asset.categoryName.ifBlank { SimlabStrings.asset(language) }}"
        canvas.drawText(labLine.take(30), textLeft, bodyBottom - 20f, metaPaint)

        val brandModel = listOf(asset.brand, asset.model)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { SimlabStrings.unitCount(asset.totalStock, language) }
        canvas.drawText(brandModel.take(30), textLeft, bodyBottom - 10f, metaPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 6.5f
        }
        canvas.drawText("SIMLAB QR • ${asset.assetStatus.labelFor(language)}".take(34), textLeft, bodyBottom - 1f, footerPaint)
    }

    private fun drawLabLabelOnPdfCanvas(
        canvas: Canvas,
        rect: RectF,
        lab: Lab,
        schoolName: String,
        language: AppLanguage
    ) {
        val accent = Color.parseColor("#0369A1")
        val cardRadius = 8f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = 1.4f
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, borderPaint)

        val padding = 8f
        val headerHeight = (rect.height() * 0.20f).coerceIn(18f, 26f)
        val headerRect = RectF(
            rect.left + padding,
            rect.top + padding,
            rect.right - padding,
            rect.top + padding + headerHeight
        )
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accent
        }
        canvas.drawRoundRect(headerRect, 5f, 5f, headerPaint)

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerText = "${SimlabStrings.pick(language, "RUANG LAB", "LAB ROOM")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase()}"
        canvas.drawText(
            headerText.take(36),
            headerRect.left + 7f,
            headerRect.centerY() + 3f,
            headerTextPaint
        )

        val bodyTop = headerRect.bottom + 7f
        val bodyBottom = rect.bottom - padding
        val qrSize = (bodyBottom - bodyTop).coerceAtMost(rect.width() * 0.34f).coerceAtLeast(48f)
        val qrLeft = rect.left + padding
        val qrTop = bodyTop + ((bodyBottom - bodyTop - qrSize) / 2f).coerceAtLeast(0f)
        val qrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)

        val qrBitmap = QrCodeUtils.generateQrBitmap(QrCodeUtils.encodeLabQrPayload(lab), 256)
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, null, qrRect, null)
            qrBitmap.recycle()
        }

        val textLeft = qrRect.right + 9f
        val textWidth = (rect.right - padding - textLeft).toInt().coerceAtLeast(40)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(lab.code.ifBlank { "-" }.take(20), textLeft, bodyTop + 10f, codePaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeName = lab.name.ifBlank { SimlabStrings.labRoom(language) }
        val nameLayout = StaticLayout.Builder.obtain(safeName, 0, safeName.length, namePaint, textWidth)
            .setMaxLines(2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(textLeft, bodyTop + 15f)
        nameLayout.draw(canvas)
        canvas.restore()

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 7.6f
        }
        val locLine = "${lab.effectiveMajorCode()} • ${lab.location.ifBlank { "-" }} (${lab.capacity})"
        canvas.drawText(locLine.take(30), textLeft, bodyBottom - 20f, metaPaint)

        val picLine = "PIC: ${lab.picName.ifBlank { "-" }}"
        canvas.drawText(picLine.take(30), textLeft, bodyBottom - 10f, metaPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 6.5f
        }
        canvas.drawText(
            SimlabStrings.pick(language, "Pindai QR untuk Peminjaman Lab", "Scan QR for Lab Booking").take(34),
            textLeft,
            bodyBottom - 1f,
            footerPaint
        )
    }
}
