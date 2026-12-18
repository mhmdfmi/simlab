package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import android.util.Base64
import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.QrLabelPreset
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.governance.SystemReportSignatory
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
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

    private fun decodeBase64Bitmap(rawBase64: String): Bitmap? {
        val clean = rawBase64.trim()
        if (clean.isBlank()) return null
        val payload = clean.substringAfter("base64,", clean)
        return runCatching {
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun printAssetLabels(
        context: Context,
        assets: List<Asset>,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        jobName: String? = null,
        preset: QrLabelPreset? = null,
        showConditionBadge: Boolean? = null,
        showSchoolLogo: Boolean? = null,
        schoolLogoBase64: String? = null,
        signatory: SystemReportSignatory? = null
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

        val numPolicy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val resolvedPreset = preset ?: numPolicy.resolvedQrPreset
        val resolvedShowCondition = showConditionBadge ?: numPolicy.showConditionBadgeOnQr
        val resolvedShowLogo = showSchoolLogo ?: numPolicy.showSchoolLogoOnQr
        val resolvedLogoBitmap = if (resolvedShowLogo) {
            decodeBase64Bitmap(
                schoolLogoBase64 ?: SystemConfigRepository(context).getCachedSchoolLogoBase64(context)
            )
        } else {
            null
        }
        val resolvedSignatory = signatory ?: SystemPoliciesRepository.getCachedReportSignatoryStatic(context)
        val stampBitmap = if (resolvedSignatory.includeSignatoryInPdf) {
            decodeBase64Bitmap(resolvedSignatory.stampImageBase64)
        } else {
            null
        }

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

        val pages = paginateLabels(assets, resolvedPreset.labelsPerPage)
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            columns = resolvedPreset.columns,
            rows = resolvedPreset.rows,
            fileName = "simlab_inventory_labels_${assets.size}.pdf",
            onDrawLabel = { canvas, rect, asset ->
                drawAssetLabelOnPdfCanvas(
                    canvas = canvas,
                    rect = rect,
                    asset = asset,
                    schoolName = schoolName,
                    language = language,
                    compactMode = resolvedPreset == QrLabelPreset.A4_3X8,
                    showConditionBadge = resolvedShowCondition,
                    logoBitmap = resolvedLogoBitmap
                )
            },
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "Label QR Inventaris • ${schoolName.ifBlank { "SIMLAB" }}",
                "Inventory QR Labels • ${schoolName.ifBlank { "SIMLAB" }}"
            ),
            totalItems = assets.size,
            language = language,
            signatory = resolvedSignatory.takeIf {
                it.includeSignatoryInPdf && (it.headOfLabName.isNotBlank() || stampBitmap != null)
            },
            stampBitmap = stampBitmap,
            onFinishBitmaps = {
                runCatching { resolvedLogoBitmap?.recycle() }
                runCatching { stampBitmap?.recycle() }
            }
        )
        printManager.print(resolvedJobName, adapter, attributes)
        pages.size
    }

    fun printLabLabels(
        context: Context,
        labs: List<Lab>,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        jobName: String? = null,
        preset: QrLabelPreset? = null,
        showSchoolLogo: Boolean? = null,
        schoolLogoBase64: String? = null,
        signatory: SystemReportSignatory? = null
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

        val numPolicy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val resolvedPreset = preset ?: numPolicy.resolvedQrPreset
        val resolvedShowLogo = showSchoolLogo ?: numPolicy.showSchoolLogoOnQr
        val resolvedLogoBitmap = if (resolvedShowLogo) {
            decodeBase64Bitmap(
                schoolLogoBase64 ?: SystemConfigRepository(context).getCachedSchoolLogoBase64(context)
            )
        } else {
            null
        }
        val resolvedSignatory = signatory ?: SystemPoliciesRepository.getCachedReportSignatoryStatic(context)
        val stampBitmap = if (resolvedSignatory.includeSignatoryInPdf) {
            decodeBase64Bitmap(resolvedSignatory.stampImageBase64)
        } else {
            null
        }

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

        val pages = paginateLabels(labs, resolvedPreset.labelsPerPage)
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            columns = resolvedPreset.columns,
            rows = resolvedPreset.rows,
            fileName = "simlab_room_labels_${labs.size}.pdf",
            onDrawLabel = { canvas, rect, lab ->
                drawLabLabelOnPdfCanvas(
                    canvas = canvas,
                    rect = rect,
                    lab = lab,
                    schoolName = schoolName,
                    language = language,
                    compactMode = resolvedPreset == QrLabelPreset.A4_3X8,
                    logoBitmap = resolvedLogoBitmap
                )
            },
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "Label QR Ruang Lab • ${schoolName.ifBlank { "SIMLAB" }}",
                "Lab Room QR Labels • ${schoolName.ifBlank { "SIMLAB" }}"
            ),
            totalItems = labs.size,
            language = language,
            signatory = resolvedSignatory.takeIf {
                it.includeSignatoryInPdf && (it.headOfLabName.isNotBlank() || stampBitmap != null)
            },
            stampBitmap = stampBitmap,
            onFinishBitmaps = {
                runCatching { resolvedLogoBitmap?.recycle() }
                runCatching { stampBitmap?.recycle() }
            }
        )
        printManager.print(resolvedJobName, adapter, attributes)
        pages.size
    }

    private class MultiLabelPdfPrintAdapter<T>(
        private val pages: List<List<T>>,
        private val columns: Int,
        private val rows: Int,
        private val fileName: String,
        private val pageHeaderTitle: String,
        private val totalItems: Int,
        private val language: AppLanguage,
        private val signatory: SystemReportSignatory?,
        private val stampBitmap: Bitmap?,
        private val onFinishBitmaps: () -> Unit,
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
                onFinishBitmaps()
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
            val topHeaderHeight = 26f
            val outerMarginTop = 18f
            val isLastPage = pageIndex == totalPages - 1
            val footerSignatoryReserve = if (isLastPage && signatory != null) 70f else 18f
            val colGap = if (columns >= 3) 8f else 12f
            val rowGap = if (rows >= 8) 6f else 10f

            val pageHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 9.2f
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
            val safeCols = columns.coerceAtLeast(1)
            val safeRows = rows.coerceAtLeast(1)
            val usableWidth = (pageWidth - outerMarginX * 2f - colGap * (safeCols - 1)).coerceAtLeast(100f)
            val usableHeight = (pageHeight - contentTop - footerSignatoryReserve - rowGap * (safeRows - 1)).coerceAtLeast(100f)
            val cellWidth = usableWidth / safeCols.toFloat()
            val cellHeight = usableHeight / safeRows.toFloat()

            items.forEachIndexed { idx, item ->
                val row = idx / safeCols
                val col = idx % safeCols
                val left = outerMarginX + col * (cellWidth + colGap)
                val top = contentTop + row * (cellHeight + rowGap)
                val rect = RectF(left, top, left + cellWidth, top + cellHeight)
                onDrawLabel(canvas, rect, item)
            }

            if (isLastPage && signatory != null) {
                drawSignatoryFooter(
                    canvas = canvas,
                    pageWidth = pageWidth,
                    pageHeight = pageHeight,
                    outerMarginX = outerMarginX,
                    signatory = signatory,
                    stampBitmap = stampBitmap
                )
            }
        }

        private fun drawSignatoryFooter(
            canvas: Canvas,
            pageWidth: Float,
            pageHeight: Float,
            outerMarginX: Float,
            signatory: SystemReportSignatory,
            stampBitmap: Bitmap?
        ) {
            val footerTop = pageHeight - 62f
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 0.8f
            }
            canvas.drawLine(outerMarginX, footerTop, pageWidth - outerMarginX, footerTop, linePaint)

            val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.forLanguageTag("id-ID")).format(Date())
            val city = signatory.signLocationCity.ifBlank { "Cileungsi" }
            val rightX = pageWidth - outerMarginX - 185f

            val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 7.5f
            }
            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 8.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }

            canvas.drawText("$city, $dateStr", rightX, footerTop + 12f, labelPaint)
            canvas.drawText(
                signatory.headOfLabTitle.ifBlank { "Kepala Laboratorium" }.take(34),
                rightX,
                footerTop + 21f,
                labelPaint
            )

            if (stampBitmap != null && !stampBitmap.isRecycled) {
                val stampRect = RectF(rightX - 42f, footerTop + 12f, rightX + 6f, footerTop + 56f)
                val alphaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 215 }
                canvas.drawBitmap(stampBitmap, null, stampRect, alphaPaint)
            }

            if (signatory.headOfLabName.isNotBlank()) {
                canvas.drawText(signatory.headOfLabName.take(34), rightX, footerTop + 47f, namePaint)
            }
            if (signatory.headOfLabNip.isNotBlank()) {
                canvas.drawText("NIP/NBM. ${signatory.headOfLabNip.take(28)}", rightX, footerTop + 56f, labelPaint)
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
        language: AppLanguage,
        compactMode: Boolean = false,
        showConditionBadge: Boolean = true,
        logoBitmap: Bitmap? = null
    ) {
        val accent = Color.parseColor("#0F766E")
        val cardRadius = if (compactMode) 5f else 8f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = if (compactMode) 1.0f else 1.4f
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, borderPaint)

        val padding = if (compactMode) 4.5f else 8f
        val headerHeight = (rect.height() * 0.20f).coerceIn(13f, 25f)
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
        canvas.drawRoundRect(headerRect, 4f, 4f, headerPaint)

        var headerTextLeft = headerRect.left + 5f
        if (logoBitmap != null && !logoBitmap.isRecycled) {
            val iconSize = (headerHeight - 4f).coerceAtLeast(9f)
            val iconRect = RectF(
                headerRect.left + 3f,
                headerRect.centerY() - iconSize / 2f,
                headerRect.left + 3f + iconSize,
                headerRect.centerY() + iconSize / 2f
            )
            canvas.drawBitmap(logoBitmap, null, iconRect, null)
            headerTextLeft = iconRect.right + 4f
        }

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (compactMode) 6.2f else 8.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerText = "${SimlabStrings.pick(language, "INVENTARIS", "INVENTORY")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase()}"
        canvas.drawText(
            headerText.take(if (compactMode) 24 else 34),
            headerTextLeft,
            headerRect.centerY() + (if (compactMode) 2f else 3f),
            headerTextPaint
        )

        val bodyTop = headerRect.bottom + (if (compactMode) 3.5f else 7f)
        val bodyBottom = rect.bottom - padding
        val qrSize = (bodyBottom - bodyTop).coerceAtMost(rect.width() * 0.34f).coerceAtLeast(32f)
        val qrLeft = rect.left + padding
        val qrTop = bodyTop + ((bodyBottom - bodyTop - qrSize) / 2f).coerceAtLeast(0f)
        val qrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)

        val qrBitmap = QrCodeUtils.generateQrBitmap(QrCodeUtils.encodeAssetQrPayload(asset), 256)
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, null, qrRect, null)
            qrBitmap.recycle()
        }

        val textLeft = qrRect.right + (if (compactMode) 5f else 9f)
        val textWidth = (rect.right - padding - textLeft).toInt().coerceAtLeast(32)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = if (compactMode) 7.5f else 10.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(asset.code.ifBlank { "-" }.take(20), textLeft, bodyTop + (if (compactMode) 7f else 10f), codePaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = if (compactMode) 6.8f else 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeName = asset.name.ifBlank { SimlabStrings.pick(language, "Aset Lab", "Lab Asset") }
        val nameLayout = StaticLayout.Builder.obtain(safeName, 0, safeName.length, namePaint, textWidth)
            .setMaxLines(if (compactMode) 1 else 2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(textLeft, bodyTop + (if (compactMode) 9.5f else 15f))
        nameLayout.draw(canvas)
        canvas.restore()

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = if (compactMode) 5.8f else 7.6f
        }
        val labLine = "Lab ${asset.labId} • ${asset.categoryName.ifBlank { SimlabStrings.asset(language) }}"
        canvas.drawText(labLine.take(28), textLeft, bodyBottom - (if (compactMode) 9f else 20f), metaPaint)

        if (!compactMode) {
            val brandModel = listOf(asset.brand, asset.model)
                .filter { it.isNotBlank() }
                .joinToString(" • ")
                .ifBlank { SimlabStrings.unitCount(asset.totalStock, language) }
            canvas.drawText(brandModel.take(30), textLeft, bodyBottom - 10f, metaPaint)
        }

        if (showConditionBadge) {
            val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = if (compactMode) 5.2f else 6.5f
            }
            canvas.drawText(
                "SIMLAB QR • ${asset.assetStatus.labelFor(language)}".take(32),
                textLeft,
                bodyBottom - 1f,
                footerPaint
            )
        }
    }

    private fun drawLabLabelOnPdfCanvas(
        canvas: Canvas,
        rect: RectF,
        lab: Lab,
        schoolName: String,
        language: AppLanguage,
        compactMode: Boolean = false,
        logoBitmap: Bitmap? = null
    ) {
        val accent = Color.parseColor("#0369A1")
        val cardRadius = if (compactMode) 5f else 8f

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = if (compactMode) 1.0f else 1.4f
        }
        canvas.drawRoundRect(rect, cardRadius, cardRadius, borderPaint)

        val padding = if (compactMode) 4.5f else 8f
        val headerHeight = (rect.height() * 0.20f).coerceIn(13f, 25f)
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
        canvas.drawRoundRect(headerRect, 4f, 4f, headerPaint)

        var headerTextLeft = headerRect.left + 5f
        if (logoBitmap != null && !logoBitmap.isRecycled) {
            val iconSize = (headerHeight - 4f).coerceAtLeast(9f)
            val iconRect = RectF(
                headerRect.left + 3f,
                headerRect.centerY() - iconSize / 2f,
                headerRect.left + 3f + iconSize,
                headerRect.centerY() + iconSize / 2f
            )
            canvas.drawBitmap(logoBitmap, null, iconRect, null)
            headerTextLeft = iconRect.right + 4f
        }

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = if (compactMode) 6.2f else 8.0f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerText = "${SimlabStrings.pick(language, "RUANG LAB", "LAB ROOM")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase()}"
        canvas.drawText(
            headerText.take(if (compactMode) 24 else 34),
            headerTextLeft,
            headerRect.centerY() + (if (compactMode) 2f else 3f),
            headerTextPaint
        )

        val bodyTop = headerRect.bottom + (if (compactMode) 3.5f else 7f)
        val bodyBottom = rect.bottom - padding
        val qrSize = (bodyBottom - bodyTop).coerceAtMost(rect.width() * 0.34f).coerceAtLeast(32f)
        val qrLeft = rect.left + padding
        val qrTop = bodyTop + ((bodyBottom - bodyTop - qrSize) / 2f).coerceAtLeast(0f)
        val qrRect = RectF(qrLeft, qrTop, qrLeft + qrSize, qrTop + qrSize)

        val qrBitmap = QrCodeUtils.generateQrBitmap(QrCodeUtils.encodeLabQrPayload(lab), 256)
        if (qrBitmap != null) {
            canvas.drawBitmap(qrBitmap, null, qrRect, null)
            qrBitmap.recycle()
        }

        val textLeft = qrRect.right + (if (compactMode) 5f else 9f)
        val textWidth = (rect.right - padding - textLeft).toInt().coerceAtLeast(32)

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = if (compactMode) 7.8f else 11f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(lab.code.ifBlank { "-" }.take(18), textLeft, bodyTop + (if (compactMode) 7f else 10f), codePaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = if (compactMode) 6.8f else 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeName = lab.name.ifBlank { SimlabStrings.labRoom(language) }
        val nameLayout = StaticLayout.Builder.obtain(safeName, 0, safeName.length, namePaint, textWidth)
            .setMaxLines(if (compactMode) 1 else 2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(textLeft, bodyTop + (if (compactMode) 9.5f else 15f))
        nameLayout.draw(canvas)
        canvas.restore()

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = if (compactMode) 5.8f else 7.6f
        }
        val locLine = "${lab.effectiveMajorCode()} • ${lab.location.ifBlank { "-" }} (${lab.capacity})"
        canvas.drawText(locLine.take(28), textLeft, bodyBottom - (if (compactMode) 9f else 20f), metaPaint)

        if (!compactMode) {
            val picLine = "PIC: ${lab.picName.ifBlank { "-" }}"
            canvas.drawText(picLine.take(30), textLeft, bodyBottom - 10f, metaPaint)
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = if (compactMode) 5.2f else 6.5f
        }
        canvas.drawText(
            SimlabStrings.pick(language, "Pindai QR untuk Peminjaman Lab", "Scan QR for Lab Booking").take(32),
            textLeft,
            bodyBottom - 1f,
            footerPaint
        )
    }
}
