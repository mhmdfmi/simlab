package com.example.util

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import java.text.SimpleDateFormat
import java.util.Locale

internal data class HeaderFitResult(
    val fontSize: Float,
    val wrappedLines: Int
)

/**
 * Pure sizing math for label header titles so long school names never clip
 * regardless of preset width or whether a school logo is displayed.
 */
internal fun computeHeaderFitResult(
    text: String,
    availableWidth: Float,
    maxTextSize: Float,
    minTextSize: Float,
    measureWidth: (Float) -> Float
): HeaderFitResult {
    if (text.isBlank() || availableWidth <= 0f) {
        return HeaderFitResult(fontSize = maxTextSize, wrappedLines = 1)
    }
    var size = maxTextSize
    while (size >= minTextSize) {
        if (measureWidth(size) <= availableWidth) {
            return HeaderFitResult(fontSize = size, wrappedLines = 1)
        }
        size -= 0.35f * (maxTextSize / 8f).coerceAtLeast(1f)
    }
    return HeaderFitResult(fontSize = minTextSize, wrappedLines = 2)
}

/**
 * Single rendering engine shared by Compose label previews, PNG sharing, and A4 PDF printing.
 * All geometry derives proportionally from [rect] so headers, logos, QR codes, and unit badges
 * stay sharp and untruncated across every label size and preset.
 */
object UnifiedLabelRenderer {

    const val PREVIEW_WIDTH_PX = 960
    const val PREVIEW_HEIGHT_PX = 440

    private val COLOR_ASSET = Color.parseColor("#0F766E")
    private val COLOR_LAB = Color.parseColor("#0369A1")
    private val COLOR_LOAN = Color.parseColor("#4338CA")
    private val COLOR_BOOKING = Color.parseColor("#047857")
    private val COLOR_TEXT_PRIMARY = Color.parseColor("#0F172A")
    private val COLOR_TEXT_SECONDARY = Color.parseColor("#334155")
    private val COLOR_TEXT_MUTED = Color.parseColor("#64748B")

    fun createAssetUnitLabelBitmap(
        target: AssetUnitQrTarget,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        showConditionBadge: Boolean = true,
        logoBitmap: Bitmap? = null,
        qrBitmap: Bitmap? = null,
        width: Int = PREVIEW_WIDTH_PX,
        height: Int = PREVIEW_HEIGHT_PX
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val inset = width * 0.012f
        drawAssetUnitLabel(
            canvas = canvas,
            rect = RectF(inset, inset, width - inset, height - inset),
            target = target,
            schoolName = schoolName,
            language = language,
            compactMode = false,
            showConditionBadge = showConditionBadge,
            logoBitmap = logoBitmap,
            providedQrBitmap = qrBitmap
        )
        return bitmap
    }

    fun createLabLabelBitmap(
        lab: Lab,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        logoBitmap: Bitmap? = null,
        qrBitmap: Bitmap? = null,
        width: Int = PREVIEW_WIDTH_PX,
        height: Int = PREVIEW_HEIGHT_PX
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val inset = width * 0.012f
        drawLabLabel(
            canvas = canvas,
            rect = RectF(inset, inset, width - inset, height - inset),
            lab = lab,
            schoolName = schoolName,
            language = language,
            compactMode = false,
            logoBitmap = logoBitmap,
            providedQrBitmap = qrBitmap
        )
        return bitmap
    }

    fun createLoanTicketBitmap(
        loan: EquipmentLoan,
        uniqueLoanCode: String,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        logoBitmap: Bitmap? = null,
        qrBitmap: Bitmap? = null,
        width: Int = PREVIEW_WIDTH_PX,
        height: Int = PREVIEW_HEIGHT_PX
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val inset = width * 0.012f
        drawLoanTicketLabel(
            canvas = canvas,
            rect = RectF(inset, inset, width - inset, height - inset),
            loan = loan,
            uniqueLoanCode = uniqueLoanCode,
            schoolName = schoolName,
            language = language,
            compactMode = false,
            logoBitmap = logoBitmap,
            providedQrBitmap = qrBitmap
        )
        return bitmap
    }

    fun createLoanUnitLabelBitmap(
        target: LoanUnitQrTarget,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        logoBitmap: Bitmap? = null,
        qrBitmap: Bitmap? = null,
        width: Int = PREVIEW_WIDTH_PX,
        height: Int = PREVIEW_HEIGHT_PX
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val inset = width * 0.012f
        drawLoanUnitLabel(
            canvas = canvas,
            rect = RectF(inset, inset, width - inset, height - inset),
            target = target,
            schoolName = schoolName,
            language = language,
            compactMode = false,
            logoBitmap = logoBitmap,
            providedQrBitmap = qrBitmap
        )
        return bitmap
    }

    fun createBookingTicketBitmap(
        booking: LabBooking,
        uniqueBookingCode: String,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        logoBitmap: Bitmap? = null,
        qrBitmap: Bitmap? = null,
        width: Int = PREVIEW_WIDTH_PX,
        height: Int = PREVIEW_HEIGHT_PX
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)
        val inset = width * 0.012f
        drawBookingTicketLabel(
            canvas = canvas,
            rect = RectF(inset, inset, width - inset, height - inset),
            booking = booking,
            uniqueBookingCode = uniqueBookingCode,
            schoolName = schoolName,
            language = language,
            compactMode = false,
            logoBitmap = logoBitmap,
            providedQrBitmap = qrBitmap
        )
        return bitmap
    }

    fun drawAssetUnitLabel(
        canvas: Canvas,
        rect: RectF,
        target: AssetUnitQrTarget,
        schoolName: String,
        language: AppLanguage,
        compactMode: Boolean = false,
        showConditionBadge: Boolean = true,
        logoBitmap: Bitmap? = null,
        providedQrBitmap: Bitmap? = null
    ) {
        val asset = target.asset
        val s = rect.height() / 130f
        val padding = (if (compactMode) 4.2f else 6.8f) * s
        drawCardShell(canvas, rect, COLOR_ASSET, s, compactMode)

        val headerTitle = "${SimlabStrings.pick(language, "INVENTARIS", "INVENTORY")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase(Locale.ROOT)}"
        val headerBottom = drawHeaderPill(canvas, rect, padding, headerTitle, COLOR_ASSET, logoBitmap, compactMode, s)

        val bodyTop = headerBottom + (if (compactMode) 3.0f else 5.0f) * s
        val bodyBottom = rect.bottom - padding
        val qrRect = drawQrSlot(
            canvas = canvas,
            left = rect.left + padding,
            bodyTop = bodyTop,
            bodyBottom = bodyBottom,
            maxWidth = rect.width() * 0.34f,
            payload = QrCodeUtils.encodeAssetUnitQrPayload(target),
            providedBitmap = providedQrBitmap,
            s = s
        )

        val textLeft = qrRect.right + (if (compactMode) 4.5f else 7.5f) * s
        val textRight = rect.right - padding
        val textWidth = (textRight - textLeft).coerceAtLeast(24f)

        val topRowBottom = drawCodeAndBadgeRow(
            canvas = canvas,
            left = textLeft,
            right = textRight,
            top = bodyTop,
            code = asset.code.ifBlank { "-" },
            badgeText = target.unitBadgeText,
            accent = COLOR_ASSET,
            compactMode = compactMode,
            s = s
        )

        val nameTop = topRowBottom + 2.5f * s
        val nameEnd = drawWrappedText(
            canvas = canvas,
            text = asset.name.ifBlank { SimlabStrings.pick(language, "Aset Lab", "Lab Asset") },
            left = textLeft,
            top = nameTop,
            width = textWidth,
            textSize = (if (compactMode) 6.8f else 8.8f) * s,
            color = COLOR_TEXT_PRIMARY,
            bold = true,
            maxLines = if (compactMode) 1 else 2
        )

        val metaSize = (if (compactMode) 5.5f else 6.9f) * s
        val footerSize = (if (compactMode) 4.8f else 5.8f) * s
        val lineGap = (if (compactMode) 7.0f else 9.0f) * s
        var cursorY = bodyBottom - 1.2f * s

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = footerSize
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        val condEnum = AssetCondition.fromCode(target.conditionCode.ifBlank { asset.condition })
        val footerText = if (showConditionBadge) {
            "ID: ${target.uniqueUnitId} • ${condEnum.labelFor(language)}"
        } else {
            "ID: ${target.uniqueUnitId}"
        }
        drawFittedSingleLineText(canvas, footerText, textLeft, cursorY, textWidth, footerPaint, footerSize * 0.72f)
        cursorY -= lineGap

        if (!compactMode) {
            val brandModel = listOf(asset.brand, asset.model).filter { it.isNotBlank() }.joinToString(" • ")
            val detailMeta = brandModel.ifBlank { SimlabStrings.unitCount(target.safeTotalUnits, language) }
            if (cursorY - metaSize > nameEnd) {
                val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = COLOR_TEXT_SECONDARY
                    textSize = metaSize
                }
                drawFittedSingleLineText(canvas, detailMeta, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
                cursorY -= lineGap
            }
        }

        val labLine = "Lab ${asset.labId} • ${asset.categoryName.ifBlank { SimlabStrings.asset(language) }}"
        if (cursorY - metaSize * 0.8f > nameEnd) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = metaSize
            }
            drawFittedSingleLineText(canvas, labLine, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
            cursorY -= lineGap
        }

        val unitMeta = target.displayUnitMeta
        if (unitMeta.isNotBlank() && cursorY - metaSize * 0.8f > nameEnd - 2f * s) {
            val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_ASSET
                textSize = metaSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            drawFittedSingleLineText(canvas, unitMeta, textLeft, cursorY, textWidth, unitPaint, metaSize * 0.75f)
        }
    }

    fun drawLabLabel(
        canvas: Canvas,
        rect: RectF,
        lab: Lab,
        schoolName: String,
        language: AppLanguage,
        compactMode: Boolean = false,
        logoBitmap: Bitmap? = null,
        providedQrBitmap: Bitmap? = null
    ) {
        val s = rect.height() / 130f
        val padding = (if (compactMode) 4.2f else 6.8f) * s
        drawCardShell(canvas, rect, COLOR_LAB, s, compactMode)

        val headerTitle = "${SimlabStrings.pick(language, "RUANG LAB", "LAB ROOM")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase(Locale.ROOT)}"
        val headerBottom = drawHeaderPill(canvas, rect, padding, headerTitle, COLOR_LAB, logoBitmap, compactMode, s)

        val bodyTop = headerBottom + (if (compactMode) 3.0f else 5.0f) * s
        val bodyBottom = rect.bottom - padding
        val qrRect = drawQrSlot(
            canvas = canvas,
            left = rect.left + padding,
            bodyTop = bodyTop,
            bodyBottom = bodyBottom,
            maxWidth = rect.width() * 0.34f,
            payload = QrCodeUtils.encodeLabQrPayload(lab),
            providedBitmap = providedQrBitmap,
            s = s
        )

        val textLeft = qrRect.right + (if (compactMode) 4.5f else 7.5f) * s
        val textRight = rect.right - padding
        val textWidth = (textRight - textLeft).coerceAtLeast(24f)

        val topRowBottom = drawCodeAndBadgeRow(
            canvas = canvas,
            left = textLeft,
            right = textRight,
            top = bodyTop,
            code = lab.code.ifBlank { "-" },
            badgeText = lab.effectiveMajorCode(),
            accent = COLOR_LAB,
            compactMode = compactMode,
            s = s
        )

        val nameEnd = drawWrappedText(
            canvas = canvas,
            text = lab.name.ifBlank { SimlabStrings.pick(language, "Ruang Laboratorium", "Laboratory Room") },
            left = textLeft,
            top = topRowBottom + 2.5f * s,
            width = textWidth,
            textSize = (if (compactMode) 6.8f else 9.0f) * s,
            color = COLOR_TEXT_PRIMARY,
            bold = true,
            maxLines = if (compactMode) 1 else 2
        )

        val metaSize = (if (compactMode) 5.5f else 6.9f) * s
        val lineGap = (if (compactMode) 7.0f else 9.2f) * s
        var cursorY = bodyBottom - 1.2f * s

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = (if (compactMode) 4.8f else 5.8f) * s
        }
        drawFittedSingleLineText(
            canvas,
            SimlabStrings.pick(language, "Pindai QR untuk peminjaman ruang otomatis", "Scan QR for quick lab booking"),
            textLeft,
            cursorY,
            textWidth,
            footerPaint,
            footerPaint.textSize * 0.72f
        )
        cursorY -= lineGap

        if (!compactMode && cursorY - metaSize > nameEnd) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = metaSize
            }
            drawFittedSingleLineText(
                canvas,
                "PIC: ${lab.picName.ifBlank { SimlabStrings.pick(language, "Pengelola Lab", "Lab Manager") }}",
                textLeft,
                cursorY,
                textWidth,
                metaPaint,
                metaSize * 0.75f
            )
            cursorY -= lineGap
        }

        val locLine = "${lab.location.ifBlank { "Area Lab" }} • ${lab.capacity} ${SimlabStrings.pick(language, "Kursi", "Seats")}"
        if (cursorY - metaSize * 0.8f > nameEnd) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = metaSize
            }
            drawFittedSingleLineText(canvas, locLine, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
        }
    }

    fun drawLoanTicketLabel(
        canvas: Canvas,
        rect: RectF,
        loan: EquipmentLoan,
        uniqueLoanCode: String,
        schoolName: String,
        language: AppLanguage,
        compactMode: Boolean = false,
        logoBitmap: Bitmap? = null,
        providedQrBitmap: Bitmap? = null
    ) {
        val s = rect.height() / 130f
        val padding = (if (compactMode) 4.2f else 6.8f) * s
        drawCardShell(canvas, rect, COLOR_LOAN, s, compactMode)

        val headerTitle = "${SimlabStrings.pick(language, "TIKET PINJAM ALAT", "EQUIPMENT LOAN")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase(Locale.ROOT)}"
        val headerBottom = drawHeaderPill(canvas, rect, padding, headerTitle, COLOR_LOAN, logoBitmap, compactMode, s)

        val bodyTop = headerBottom + (if (compactMode) 3.0f else 5.0f) * s
        val bodyBottom = rect.bottom - padding
        val qrRect = drawQrSlot(
            canvas = canvas,
            left = rect.left + padding,
            bodyTop = bodyTop,
            bodyBottom = bodyBottom,
            maxWidth = rect.width() * 0.34f,
            payload = QrCodeUtils.encodeLoanQrPayload(loan, uniqueLoanCode),
            providedBitmap = providedQrBitmap,
            s = s
        )

        val textLeft = qrRect.right + (if (compactMode) 4.5f else 7.5f) * s
        val textRight = rect.right - padding
        val textWidth = (textRight - textLeft).coerceAtLeast(24f)

        val totalQty = loan.items.sumOf { it.quantity.coerceAtLeast(1) }.coerceAtLeast(1)
        val topRowBottom = drawCodeAndBadgeRow(
            canvas = canvas,
            left = textLeft,
            right = textRight,
            top = bodyTop,
            code = uniqueLoanCode,
            badgeText = "$totalQty Unit",
            accent = COLOR_LOAN,
            compactMode = compactMode,
            s = s
        )

        val borrower = listOf(loan.borrowerName, loan.borrowerClass).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "-" }
        val nameEnd = drawWrappedText(
            canvas = canvas,
            text = borrower,
            left = textLeft,
            top = topRowBottom + 2.5f * s,
            width = textWidth,
            textSize = (if (compactMode) 6.6f else 8.5f) * s,
            color = COLOR_TEXT_PRIMARY,
            bold = true,
            maxLines = if (compactMode) 1 else 2
        )

        val metaSize = (if (compactMode) 5.4f else 6.8f) * s
        val lineGap = (if (compactMode) 6.8f else 9.0f) * s
        var cursorY = bodyBottom - 1.2f * s

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = (if (compactMode) 4.8f else 5.8f) * s
        }
        drawFittedSingleLineText(
            canvas,
            "SIMLAB • ${loan.loanStatus.labelFor(language)}",
            textLeft,
            cursorY,
            textWidth,
            footerPaint,
            footerPaint.textSize * 0.72f
        )
        cursorY -= lineGap

        if (!compactMode && cursorY - metaSize > nameEnd) {
            val locale = if (language == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
            val fmt = SimpleDateFormat("dd MMM yyyy", locale)
            val dateRange = buildString {
                append(loan.loanDate?.toDate()?.let { fmt.format(it) } ?: "-")
                loan.dueDate?.toDate()?.let {
                    append(" → ")
                    append(fmt.format(it))
                }
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = metaSize
            }
            drawFittedSingleLineText(canvas, dateRange, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
            cursorY -= lineGap
        }

        val itemsLine = loan.items.joinToString(", ") { "${it.assetName} (${it.quantity}x)" }
            .ifBlank { loan.labName.ifBlank { loan.labId } }
        if (cursorY - metaSize * 0.8f > nameEnd) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_LOAN
                textSize = metaSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            drawFittedSingleLineText(canvas, itemsLine, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
        }
    }

    fun drawLoanUnitLabel(
        canvas: Canvas,
        rect: RectF,
        target: LoanUnitQrTarget,
        schoolName: String,
        language: AppLanguage,
        compactMode: Boolean = false,
        logoBitmap: Bitmap? = null,
        providedQrBitmap: Bitmap? = null
    ) {
        val loan = target.loan
        val s = rect.height() / 130f
        val padding = (if (compactMode) 4.2f else 6.8f) * s
        drawCardShell(canvas, rect, COLOR_LOAN, s, compactMode)

        val headerTitle = "${SimlabStrings.pick(language, "UNIT PINJAM ALAT", "LOANED UNIT")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase(Locale.ROOT)}"
        val headerBottom = drawHeaderPill(canvas, rect, padding, headerTitle, COLOR_LOAN, logoBitmap, compactMode, s)

        val bodyTop = headerBottom + (if (compactMode) 3.0f else 5.0f) * s
        val bodyBottom = rect.bottom - padding
        val qrRect = drawQrSlot(
            canvas = canvas,
            left = rect.left + padding,
            bodyTop = bodyTop,
            bodyBottom = bodyBottom,
            maxWidth = rect.width() * 0.34f,
            payload = QrCodeUtils.encodeLoanUnitQrPayload(target),
            providedBitmap = providedQrBitmap,
            s = s
        )

        val textLeft = qrRect.right + (if (compactMode) 4.5f else 7.5f) * s
        val textRight = rect.right - padding
        val textWidth = (textRight - textLeft).coerceAtLeast(24f)

        val topRowBottom = drawCodeAndBadgeRow(
            canvas = canvas,
            left = textLeft,
            right = textRight,
            top = bodyTop,
            code = target.uniqueLoanCode,
            badgeText = target.unitBadgeText,
            accent = COLOR_LOAN,
            compactMode = compactMode,
            s = s
        )

        val nameEnd = drawWrappedText(
            canvas = canvas,
            text = target.item.assetName.ifBlank { SimlabStrings.asset(language) },
            left = textLeft,
            top = topRowBottom + 2.5f * s,
            width = textWidth,
            textSize = (if (compactMode) 6.8f else 8.8f) * s,
            color = COLOR_TEXT_PRIMARY,
            bold = true,
            maxLines = if (compactMode) 1 else 2
        )

        val metaSize = (if (compactMode) 5.4f else 6.8f) * s
        val lineGap = (if (compactMode) 6.8f else 9.0f) * s
        var cursorY = bodyBottom - 1.2f * s

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = (if (compactMode) 4.8f else 5.8f) * s
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
        drawFittedSingleLineText(canvas, "ID: ${target.uniqueUnitId}", textLeft, cursorY, textWidth, footerPaint, footerPaint.textSize * 0.7f)
        cursorY -= lineGap

        if (!compactMode && cursorY - metaSize > nameEnd) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = metaSize
            }
            val borrower = listOf(loan.borrowerName, loan.borrowerClass).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "-" }
            drawFittedSingleLineText(canvas, borrower, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
            cursorY -= lineGap
        }

        if (cursorY - metaSize * 0.8f > nameEnd) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_LOAN
                textSize = metaSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val labLine = "Lab ${loan.labId} • ${loan.loanStatus.labelFor(language)}"
            drawFittedSingleLineText(canvas, labLine, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
        }
    }

    fun drawBookingTicketLabel(
        canvas: Canvas,
        rect: RectF,
        booking: LabBooking,
        uniqueBookingCode: String,
        schoolName: String,
        language: AppLanguage,
        compactMode: Boolean = false,
        logoBitmap: Bitmap? = null,
        providedQrBitmap: Bitmap? = null
    ) {
        val s = rect.height() / 130f
        val padding = (if (compactMode) 4.2f else 6.8f) * s
        drawCardShell(canvas, rect, COLOR_BOOKING, s, compactMode)

        val headerTitle = "${SimlabStrings.pick(language, "TIKET BOOKING LAB", "LAB BOOKING TICKET")} • ${schoolName.ifBlank { "SIMLAB" }.uppercase(Locale.ROOT)}"
        val headerBottom = drawHeaderPill(canvas, rect, padding, headerTitle, COLOR_BOOKING, logoBitmap, compactMode, s)

        val bodyTop = headerBottom + (if (compactMode) 3.0f else 5.0f) * s
        val bodyBottom = rect.bottom - padding
        val qrRect = drawQrSlot(
            canvas = canvas,
            left = rect.left + padding,
            bodyTop = bodyTop,
            bodyBottom = bodyBottom,
            maxWidth = rect.width() * 0.34f,
            payload = QrCodeUtils.encodeBookingQrPayload(booking, uniqueBookingCode),
            providedBitmap = providedQrBitmap,
            s = s
        )

        val textLeft = qrRect.right + (if (compactMode) 4.5f else 7.5f) * s
        val textRight = rect.right - padding
        val textWidth = (textRight - textLeft).coerceAtLeast(24f)

        val labBadge = booking.labId.ifBlank { "LAB" }
        val topRowBottom = drawCodeAndBadgeRow(
            canvas = canvas,
            left = textLeft,
            right = textRight,
            top = bodyTop,
            code = uniqueBookingCode,
            badgeText = labBadge,
            accent = COLOR_BOOKING,
            compactMode = compactMode,
            s = s
        )

        val purposeText = booking.purpose.ifBlank { booking.subjectName.ifBlank { booking.labName.ifBlank { "Lab Booking" } } }
        val nameEnd = drawWrappedText(
            canvas = canvas,
            text = purposeText,
            left = textLeft,
            top = topRowBottom + 2.5f * s,
            width = textWidth,
            textSize = (if (compactMode) 6.6f else 8.6f) * s,
            color = COLOR_TEXT_PRIMARY,
            bold = true,
            maxLines = if (compactMode) 1 else 2
        )

        val metaSize = (if (compactMode) 5.4f else 6.8f) * s
        val lineGap = (if (compactMode) 6.8f else 9.0f) * s
        var cursorY = bodyBottom - 1.2f * s

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_TEXT_MUTED
            textSize = (if (compactMode) 4.8f else 5.8f) * s
        }
        drawFittedSingleLineText(
            canvas,
            "SIMLAB • ${booking.bookingStatus.labelFor(language)}",
            textLeft,
            cursorY,
            textWidth,
            footerPaint,
            footerPaint.textSize * 0.72f
        )
        cursorY -= lineGap

        if (!compactMode && cursorY - metaSize > nameEnd) {
            val borrowerLine = listOf(booking.borrowerName, booking.borrowerClass).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "-" }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_TEXT_SECONDARY
                textSize = metaSize
            }
            drawFittedSingleLineText(canvas, borrowerLine, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
            cursorY -= lineGap
        }

        val timeLine = listOf(booking.dateString.ifBlank { booking.dayOfWeek }, booking.lessonHour)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { booking.labName.ifBlank { booking.labId } }
        if (cursorY - metaSize * 0.8f > nameEnd) {
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_BOOKING
                textSize = metaSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            drawFittedSingleLineText(canvas, timeLine, textLeft, cursorY, textWidth, metaPaint, metaSize * 0.75f)
        }
    }

    private fun drawCardShell(canvas: Canvas, rect: RectF, accent: Int, s: Float, compactMode: Boolean) {
        val radius = (if (compactMode) 5f else 8f) * s
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRoundRect(rect, radius, radius, bgPaint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = (if (compactMode) 0.9f else 1.4f) * s
        }
        canvas.drawRoundRect(rect, radius, radius, borderPaint)
    }

    private fun drawHeaderPill(
        canvas: Canvas,
        rect: RectF,
        padding: Float,
        title: String,
        accent: Int,
        logoBitmap: Bitmap?,
        compactMode: Boolean,
        s: Float
    ): Float {
        val baseHeaderHeight = (rect.height() * 0.21f).coerceIn(14f * s, 26f * s)
        val hasLogo = logoBitmap != null && !logoBitmap.isRecycled
        val innerPad = 4.5f * s
        val iconSize = if (hasLogo) (baseHeaderHeight - 5f * s).coerceAtLeast(10f * s) else 0f
        val textLeftOffset = if (hasLogo) innerPad + iconSize + 5f * s else innerPad + 2f * s
        val availableWidth = (rect.width() - padding * 2f - textLeftOffset - innerPad).coerceAtLeast(24f)

        val maxTextSize = (if (compactMode) 6.4f else 8.1f) * s
        val minTextSize = (if (compactMode) 4.4f else 5.2f) * s
        val headerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textSize = maxTextSize
        }

        val fit = computeHeaderFitResult(
            text = title,
            availableWidth = availableWidth,
            maxTextSize = maxTextSize,
            minTextSize = minTextSize,
            measureWidth = { size ->
                headerPaint.textSize = size
                headerPaint.measureText(title)
            }
        )
        headerPaint.textSize = fit.fontSize

        val layout = if (fit.wrappedLines > 1) {
            StaticLayout.Builder.obtain(title, 0, title.length, headerPaint, availableWidth.toInt().coerceAtLeast(16))
                .setMaxLines(2)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setIncludePad(false)
                .build()
        } else {
            null
        }

        val neededHeight = if (layout != null) {
            maxOf(baseHeaderHeight, layout.height + 6f * s)
        } else {
            baseHeaderHeight
        }

        val headerRect = RectF(
            rect.left + padding,
            rect.top + padding,
            rect.right - padding,
            rect.top + padding + neededHeight
        )
        val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accent
        }
        canvas.drawRoundRect(headerRect, 4.5f * s, 4.5f * s, pillPaint)

        if (hasLogo && logoBitmap != null) {
            val iconRect = RectF(
                headerRect.left + innerPad,
                headerRect.centerY() - iconSize / 2f,
                headerRect.left + innerPad + iconSize,
                headerRect.centerY() + iconSize / 2f
            )
            val iconBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            canvas.drawRoundRect(
                RectF(iconRect.left - 1.2f * s, iconRect.top - 1.2f * s, iconRect.right + 1.2f * s, iconRect.bottom + 1.2f * s),
                2.5f * s,
                2.5f * s,
                iconBg
            )
            canvas.drawBitmap(logoBitmap, null, iconRect, null)
        }

        val textStartX = headerRect.left + textLeftOffset
        if (layout != null) {
            canvas.save()
            val textY = headerRect.centerY() - layout.height / 2f
            canvas.translate(textStartX, textY)
            layout.draw(canvas)
            canvas.restore()
        } else {
            val fm = headerPaint.fontMetrics
            val baselineY = headerRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(title, textStartX, baselineY, headerPaint)
        }
        return headerRect.bottom
    }

    private fun drawQrSlot(
        canvas: Canvas,
        left: Float,
        bodyTop: Float,
        bodyBottom: Float,
        maxWidth: Float,
        payload: String,
        providedBitmap: Bitmap?,
        s: Float
    ): RectF {
        val availableHeight = (bodyBottom - bodyTop).coerceAtLeast(24f)
        val qrSize = minOf(availableHeight, maxWidth).coerceAtLeast(24f)
        val qrTop = bodyTop + ((availableHeight - qrSize) / 2f).coerceAtLeast(0f)
        val qrRect = RectF(left, qrTop, left + qrSize, qrTop + qrSize)
        val bitmap = providedBitmap ?: QrCodeUtils.generateQrBitmap(payload, if (s > 2f) 384 else 256)
        if (bitmap != null && !bitmap.isRecycled) {
            canvas.drawBitmap(bitmap, null, qrRect, null)
            if (providedBitmap == null) {
                bitmap.recycle()
            }
        }
        return qrRect
    }

    private fun drawCodeAndBadgeRow(
        canvas: Canvas,
        left: Float,
        right: Float,
        top: Float,
        code: String,
        badgeText: String,
        accent: Int,
        compactMode: Boolean,
        s: Float
    ): Float {
        val rowWidth = (right - left).coerceAtLeast(24f)
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = (if (compactMode) 5.4f else 6.6f) * s
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val badgePadH = (if (compactMode) 3.5f else 5.0f) * s
        val badgePadV = (if (compactMode) 1.6f else 2.2f) * s
        val badgeTextWidth = badgePaint.measureText(badgeText)
        val badgeWidth = (badgeTextWidth + badgePadH * 2f).coerceAtMost(rowWidth * 0.48f)
        val badgeHeight = badgePaint.textSize + badgePadV * 2f + 1.2f * s

        val badgeRect = RectF(right - badgeWidth, top, right, top + badgeHeight)
        val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(32, Color.red(accent), Color.green(accent), Color.blue(accent))
        }
        canvas.drawRoundRect(badgeRect, 3.2f * s, 3.2f * s, badgeBg)

        val badgeBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = (if (compactMode) 0.5f else 0.7f) * s
        }
        canvas.drawRoundRect(badgeRect, 3.2f * s, 3.2f * s, badgeBorder)

        val bFm = badgePaint.fontMetrics
        val badgeBaseline = badgeRect.centerY() - (bFm.ascent + bFm.descent) / 2f
        val innerBadgeW = (badgeRect.width() - badgePadH * 2f).coerceAtLeast(8f)
        drawFittedSingleLineText(canvas, badgeText, badgeRect.left + badgePadH, badgeBaseline, innerBadgeW, badgePaint, badgePaint.textSize * 0.72f)

        val codeMaxW = (badgeRect.left - left - 4f * s).coerceAtLeast(16f)
        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            textSize = (if (compactMode) 6.6f else 8.6f) * s
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val cFm = codePaint.fontMetrics
        val codeBaseline = badgeRect.centerY() - (cFm.ascent + cFm.descent) / 2f
        drawFittedSingleLineText(canvas, code, left, codeBaseline, codeMaxW, codePaint, codePaint.textSize * 0.65f)

        return badgeRect.bottom
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        left: Float,
        top: Float,
        width: Float,
        textSize: Float,
        color: Int,
        bold: Boolean,
        maxLines: Int
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSize
            this.typeface = Typeface.create(Typeface.DEFAULT, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width.toInt().coerceAtLeast(16))
            .setMaxLines(maxLines)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(left, top)
        layout.draw(canvas)
        canvas.restore()
        return top + layout.height
    }

    private fun drawFittedSingleLineText(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        maxWidth: Float,
        paint: Paint,
        minSize: Float
    ) {
        val originalSize = paint.textSize
        var size = originalSize
        while (size > minSize && paint.measureText(text) > maxWidth) {
            size -= 0.25f * (originalSize / 6f).coerceAtLeast(1f)
            paint.textSize = size.coerceAtLeast(minSize)
        }
        canvas.drawText(text, x, baselineY, paint)
        paint.textSize = originalSize
    }
}
