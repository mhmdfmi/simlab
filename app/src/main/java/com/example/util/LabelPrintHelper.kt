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
import android.util.Base64
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.model.shared.Lab
import com.example.data.repository.governance.QrLabelPreset
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings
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

    private fun resolvePrintManager(context: Context, language: AppLanguage): PrintManager {
        val activity = context.findActivity()
            ?: error(
                SimlabStrings.pick(
                    language,
                    "Pencetakan hanya dapat dijalankan dari layar aktif aplikasi.",
                    "Printing must be started from an active app screen."
                )
            )
        return activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: error(
                SimlabStrings.pick(
                    language,
                    "Layanan cetak perangkat tidak tersedia.",
                    "Device print service is unavailable."
                )
            )
    }

    private fun loadPrintLogoAndSignatory(
        context: Context,
        showSchoolLogo: Boolean?,
        schoolLogoBase64: String?,
        signatory: SystemReportSignatory?
    ): Triple<Bitmap?, SystemReportSignatory, Bitmap?> {
        val numPolicy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val resolvedShowLogo = showSchoolLogo ?: numPolicy.showSchoolLogoOnQr
        val logoBitmap = if (resolvedShowLogo) {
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
        return Triple(logoBitmap, resolvedSignatory, stampBitmap)
    }

    fun printAssetLabels(
        context: Context,
        assets: List<Asset>,
        workstations: List<WorkstationUnit> = emptyList(),
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        jobName: String? = null,
        preset: QrLabelPreset? = null,
        showConditionBadge: Boolean? = null,
        showSchoolLogo: Boolean? = null,
        schoolLogoBase64: String? = null,
        signatory: SystemReportSignatory? = null
    ): Result<Int> {
        val expandedUnits = QrLabelIdentityBuilder.expandAssetsToUnits(assets, workstations)
        return printAssetUnitLabels(
            context = context,
            targets = expandedUnits,
            schoolName = schoolName,
            language = language,
            jobName = jobName,
            preset = preset,
            showConditionBadge = showConditionBadge,
            showSchoolLogo = showSchoolLogo,
            schoolLogoBase64 = schoolLogoBase64,
            signatory = signatory
        )
    }

    fun printAssetUnitLabels(
        context: Context,
        targets: List<AssetUnitQrTarget>,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        jobName: String? = null,
        preset: QrLabelPreset? = null,
        showConditionBadge: Boolean? = null,
        showSchoolLogo: Boolean? = null,
        schoolLogoBase64: String? = null,
        signatory: SystemReportSignatory? = null
    ): Result<Int> = runCatching {
        require(targets.isNotEmpty()) {
            SimlabStrings.pick(language, "Tidak ada label unit aset untuk dicetak.", "No asset unit labels available to print.")
        }
        val printManager = resolvePrintManager(context, language)
        val numPolicy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val resolvedPreset = preset ?: numPolicy.resolvedQrPreset
        val resolvedShowCondition = showConditionBadge ?: numPolicy.showConditionBadgeOnQr
        val (logoBitmap, resolvedSignatory, stampBitmap) = loadPrintLogoAndSignatory(
            context, showSchoolLogo, schoolLogoBase64, signatory
        )

        val resolvedJobName = jobName?.takeIf { it.isNotBlank() }
            ?: SimlabStrings.pick(
                language,
                "Label QR Inventaris SIMLAB (${targets.size} Unit)",
                "SIMLAB Inventory QR Labels (${targets.size} Units)"
            )
        val pages = paginateLabels(targets, resolvedPreset.labelsPerPage)
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            columns = resolvedPreset.columns,
            rows = resolvedPreset.rows,
            fileName = "simlab_inventory_labels_${targets.size}_units.pdf",
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "Label QR Inventaris • ${schoolName.ifBlank { "SIMLAB" }}",
                "Inventory QR Labels • ${schoolName.ifBlank { "SIMLAB" }}"
            ),
            totalItems = targets.size,
            language = language,
            signatory = resolvedSignatory.takeIf { it.includeSignatoryInPdf && (it.headOfLabName.isNotBlank() || stampBitmap != null) },
            stampBitmap = stampBitmap,
            onFinishBitmaps = {
                runCatching { logoBitmap?.recycle() }
                runCatching { stampBitmap?.recycle() }
            },
            onDrawLabel = { canvas, rect, target ->
                UnifiedLabelRenderer.drawAssetUnitLabel(
                    canvas = canvas,
                    rect = rect,
                    target = target,
                    schoolName = schoolName,
                    language = language,
                    compactMode = resolvedPreset == QrLabelPreset.A4_3X8,
                    showConditionBadge = resolvedShowCondition,
                    logoBitmap = logoBitmap
                )
            }
        )
        printManager.print(resolvedJobName, adapter, buildA4Attributes())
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
            SimlabStrings.pick(language, "Tidak ada data Ruang Lab untuk dicetak.", "No Lab Room records available to print.")
        }
        val printManager = resolvePrintManager(context, language)
        val numPolicy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val resolvedPreset = preset ?: numPolicy.resolvedQrPreset
        val (logoBitmap, resolvedSignatory, stampBitmap) = loadPrintLogoAndSignatory(
            context, showSchoolLogo, schoolLogoBase64, signatory
        )

        val resolvedJobName = jobName?.takeIf { it.isNotBlank() }
            ?: SimlabStrings.pick(
                language,
                "Label QR Ruang Lab SIMLAB (${labs.size} Lab)",
                "SIMLAB Lab Room QR Labels (${labs.size} Rooms)"
            )
        val pages = paginateLabels(labs, resolvedPreset.labelsPerPage)
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            columns = resolvedPreset.columns,
            rows = resolvedPreset.rows,
            fileName = "simlab_room_labels_${labs.size}.pdf",
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "Label QR Ruang Lab • ${schoolName.ifBlank { "SIMLAB" }}",
                "Lab Room QR Labels • ${schoolName.ifBlank { "SIMLAB" }}"
            ),
            totalItems = labs.size,
            language = language,
            signatory = resolvedSignatory.takeIf { it.includeSignatoryInPdf && (it.headOfLabName.isNotBlank() || stampBitmap != null) },
            stampBitmap = stampBitmap,
            onFinishBitmaps = {
                runCatching { logoBitmap?.recycle() }
                runCatching { stampBitmap?.recycle() }
            },
            onDrawLabel = { canvas, rect, lab ->
                UnifiedLabelRenderer.drawLabLabel(
                    canvas = canvas,
                    rect = rect,
                    lab = lab,
                    schoolName = schoolName,
                    language = language,
                    compactMode = resolvedPreset == QrLabelPreset.A4_3X8,
                    logoBitmap = logoBitmap
                )
            }
        )
        printManager.print(resolvedJobName, adapter, buildA4Attributes())
        pages.size
    }

    private sealed class LoanPrintableItem {
        data class Ticket(val loan: EquipmentLoan, val uniqueLoanCode: String) : LoanPrintableItem()
        data class Unit(val target: LoanUnitQrTarget) : LoanPrintableItem()
    }

    fun printLoanTicketAndUnits(
        context: Context,
        loan: EquipmentLoan,
        uniqueLoanCode: String,
        includeTicket: Boolean = true,
        selectedUnits: List<LoanUnitQrTarget> = emptyList(),
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        preset: QrLabelPreset? = null,
        showSchoolLogo: Boolean? = null,
        schoolLogoBase64: String? = null,
        signatory: SystemReportSignatory? = null
    ): Result<Int> = runCatching {
        val items = buildList<LoanPrintableItem> {
            if (includeTicket) add(LoanPrintableItem.Ticket(loan, uniqueLoanCode))
            selectedUnits.forEach { add(LoanPrintableItem.Unit(it)) }
        }
        require(items.isNotEmpty()) {
            SimlabStrings.pick(language, "Pilih minimal tiket atau 1 unit untuk dicetak.", "Select at least the ticket or 1 unit to print.")
        }
        val printManager = resolvePrintManager(context, language)
        val numPolicy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val resolvedPreset = preset ?: numPolicy.resolvedQrPreset
        val (logoBitmap, resolvedSignatory, stampBitmap) = loadPrintLogoAndSignatory(
            context, showSchoolLogo, schoolLogoBase64, signatory
        )

        val pages = paginateLabels(items, resolvedPreset.labelsPerPage)
        val jobName = SimlabStrings.pick(
            language,
            "QR Peminjaman $uniqueLoanCode (${items.size} label)",
            "Loan QR $uniqueLoanCode (${items.size} labels)"
        )
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            columns = resolvedPreset.columns,
            rows = resolvedPreset.rows,
            fileName = "simlab_loan_qr_${uniqueLoanCode.lowercase(Locale.ROOT)}.pdf",
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "QR Peminjaman Alat • $uniqueLoanCode",
                "Equipment Loan QR • $uniqueLoanCode"
            ),
            totalItems = items.size,
            language = language,
            signatory = resolvedSignatory.takeIf { it.includeSignatoryInPdf && (it.headOfLabName.isNotBlank() || stampBitmap != null) },
            stampBitmap = stampBitmap,
            onFinishBitmaps = {
                runCatching { logoBitmap?.recycle() }
                runCatching { stampBitmap?.recycle() }
            },
            onDrawLabel = { canvas, rect, item ->
                val compact = resolvedPreset == QrLabelPreset.A4_3X8
                when (item) {
                    is LoanPrintableItem.Ticket -> UnifiedLabelRenderer.drawLoanTicketLabel(
                        canvas, rect, item.loan, item.uniqueLoanCode, schoolName, language, compact, logoBitmap
                    )
                    is LoanPrintableItem.Unit -> UnifiedLabelRenderer.drawLoanUnitLabel(
                        canvas, rect, item.target, schoolName, language, compact, logoBitmap
                    )
                }
            }
        )
        printManager.print(jobName, adapter, buildA4Attributes())
        pages.size
    }

    fun printBookingTickets(
        context: Context,
        targets: List<BookingQrTarget>,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        preset: QrLabelPreset? = null,
        showSchoolLogo: Boolean? = null,
        schoolLogoBase64: String? = null,
        signatory: SystemReportSignatory? = null
    ): Result<Int> = runCatching {
        require(targets.isNotEmpty()) {
            SimlabStrings.pick(language, "Tidak ada tiket booking untuk dicetak.", "No booking tickets available to print.")
        }
        val printManager = resolvePrintManager(context, language)
        val numPolicy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val resolvedPreset = preset ?: numPolicy.resolvedQrPreset
        val (logoBitmap, resolvedSignatory, stampBitmap) = loadPrintLogoAndSignatory(
            context, showSchoolLogo, schoolLogoBase64, signatory
        )

        val pages = paginateLabels(targets, resolvedPreset.labelsPerPage)
        val jobName = SimlabStrings.pick(
            language,
            "Tiket QR Booking Lab (${targets.size} tiket)",
            "Lab Booking QR Tickets (${targets.size} tickets)"
        )
        val adapter = MultiLabelPdfPrintAdapter(
            pages = pages,
            columns = resolvedPreset.columns,
            rows = resolvedPreset.rows,
            fileName = "simlab_booking_qr_${targets.size}.pdf",
            pageHeaderTitle = SimlabStrings.pick(
                language,
                "Tiket QR Peminjaman Lab • ${schoolName.ifBlank { "SIMLAB" }}",
                "Lab Booking QR Tickets • ${schoolName.ifBlank { "SIMLAB" }}"
            ),
            totalItems = targets.size,
            language = language,
            signatory = resolvedSignatory.takeIf { it.includeSignatoryInPdf && (it.headOfLabName.isNotBlank() || stampBitmap != null) },
            stampBitmap = stampBitmap,
            onFinishBitmaps = {
                runCatching { logoBitmap?.recycle() }
                runCatching { stampBitmap?.recycle() }
            },
            onDrawLabel = { canvas, rect, target ->
                UnifiedLabelRenderer.drawBookingTicketLabel(
                    canvas = canvas,
                    rect = rect,
                    booking = target.booking,
                    uniqueBookingCode = target.uniqueBookingCode,
                    schoolName = schoolName,
                    language = language,
                    compactMode = resolvedPreset == QrLabelPreset.A4_3X8,
                    logoBitmap = logoBitmap
                )
            }
        )
        printManager.print(jobName, adapter, buildA4Attributes())
        pages.size
    }

    private fun buildA4Attributes(): PrintAttributes = PrintAttributes.Builder()
        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
        .build()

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
                    drawPageGrid(page.canvas, pageWidthPt.toFloat(), pageHeightPt.toFloat(), pageIndex, pages.size, itemsOnPage)
                    document.finishPage(page)
                    writtenPages.add(PageRange(pageIndex, pageIndex))
                }
                FileOutputStream(destination.fileDescriptor).use { out ->
                    document.writeTo(out)
                }
                callback.onWriteFinished(if (writtenPages.isEmpty()) arrayOf(PageRange.ALL_PAGES) else writtenPages.toTypedArray())
            } catch (t: Throwable) {
                callback.onWriteFailed(t.message ?: "Failed to render print PDF")
            } finally {
                document.close()
            }
        }

        override fun onFinish() {
            onFinishBitmaps()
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
                onDrawLabel(canvas, RectF(left, top, left + cellWidth, top + cellHeight), item)
            }

            if (isLastPage && signatory != null) {
                drawSignatoryFooter(canvas, pageWidth, pageHeight, outerMarginX, signatory, stampBitmap)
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
            canvas.drawText(signatory.headOfLabTitle.ifBlank { "Kepala Laboratorium" }.take(34), rightX, footerTop + 21f, labelPaint)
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
}
