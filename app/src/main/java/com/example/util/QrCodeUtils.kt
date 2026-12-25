package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import androidx.core.content.FileProvider
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.shared.AppLanguage
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

data class ParsedAssetQr(
    val assetId: String? = null,
    val assetCode: String? = null,
    val labId: String? = null,
    val unitIndex: Int? = null,
    val totalUnits: Int? = null,
    val unitLabel: String? = null,
    val uniqueUnitId: String? = null,
    val raw: String = ""
)

data class ParsedLabQr(
    val labCode: String? = null,
    val labName: String? = null,
    val majorCode: String? = null,
    val raw: String = ""
)

data class ParsedLoanQr(
    val loanId: String? = null,
    val uniqueLoanCode: String? = null,
    val labId: String? = null,
    val raw: String = ""
)

data class ParsedLoanUnitQr(
    val loanId: String? = null,
    val uniqueLoanCode: String? = null,
    val itemIndex: Int? = null,
    val assetId: String? = null,
    val unitIndex: Int? = null,
    val totalUnits: Int? = null,
    val uniqueUnitId: String? = null,
    val raw: String = ""
)

data class ParsedBookingQr(
    val bookingId: String? = null,
    val uniqueBookingCode: String? = null,
    val labId: String? = null,
    val dateString: String? = null,
    val raw: String = ""
)

data class ParsedDocQr(
    val verificationCode: String? = null,
    val docNo: String? = null,
    val raw: String = ""
)

object QrCodeUtils {

    private const val QR_PREFIX = "SIMLAB:AST:"
    private const val LAB_QR_PREFIX = "SIMLAB:LAB:"
    const val LOAN_QR_PREFIX = "SIMLAB:LOAN:"
    const val LOAN_UNIT_QR_PREFIX = "SIMLAB:LOANUNIT:"
    const val BOOKING_QR_PREFIX = "SIMLAB:BKG:"
    const val DOC_QR_PREFIX = "SIMLAB:DOC:"
    private val VERIFY_CODE_REGEX = Regex("^SLV-[A-Z0-9]{6,16}$")
    private val SAFE_FILENAME_REGEX = Regex("[^A-Za-z0-9._-]")
    private val ASSET_UNIT_SUFFIX_REGEX = Regex("^(.*?)-U(\\d+)(?:-(.*))?$", RegexOption.IGNORE_CASE)
    private val LOAN_UNIT_SUFFIX_REGEX = Regex("^(.*?)-I(\\d+)-U(\\d+)$", RegexOption.IGNORE_CASE)

    /**
     * Backward-compatible asset QR encoder that always embeds unit 1/N metadata so
     * every freshly generated QR explicitly identifies its unit number and unique ID.
     */
    fun encodeAssetQrPayload(asset: Asset): String {
        val target = QrLabelIdentityBuilder.expandAssetUnits(asset).first()
        return encodeAssetUnitQrPayload(target)
    }

    fun encodeAssetUnitQrPayload(target: AssetUnitQrTarget): String {
        val asset = target.asset
        val safeId = asset.id.trim().replace("|", "")
        val safeCode = asset.code.trim().replace("|", "")
        val safeLab = asset.labId.trim().replace("|", "")
        val safeUnitLabel = target.unitLabel.trim().replace("|", "")
        val safeUniqueUnitId = target.uniqueUnitId.trim().replace("|", "")
        return "$QR_PREFIX$safeId|$safeCode|$safeLab|${target.safeUnitIndex}|${target.safeTotalUnits}|$safeUnitLabel|$safeUniqueUnitId"
    }

    fun encodeLabQrPayload(lab: Lab): String {
        val safeCode = lab.code.trim().uppercase().replace("|", "")
        val safeName = lab.name.trim().replace("|", "")
        val safeMajor = lab.effectiveMajorCode().replace("|", "")
        return "$LAB_QR_PREFIX$safeCode|$safeName|$safeMajor"
    }

    fun encodeLoanQrPayload(loan: EquipmentLoan, uniqueLoanCode: String): String {
        val safeId = loan.id.trim().replace("|", "")
        val safeCode = uniqueLoanCode.trim().replace("|", "")
        val safeLab = loan.labId.trim().replace("|", "")
        return "$LOAN_QR_PREFIX$safeId|$safeCode|$safeLab"
    }

    fun encodeLoanUnitQrPayload(target: LoanUnitQrTarget): String {
        val safeLoanId = target.loan.id.trim().replace("|", "")
        val safeLoanCode = target.uniqueLoanCode.trim().replace("|", "")
        val safeAssetId = target.item.assetId.trim().replace("|", "")
        val safeUniqueId = target.uniqueUnitId.trim().replace("|", "")
        return "$LOAN_UNIT_QR_PREFIX$safeLoanId|$safeLoanCode|${target.itemIndex}|$safeAssetId|${target.safeUnitIndex}|${target.safeTotalUnits}|$safeUniqueId"
    }

    fun encodeBookingQrPayload(booking: LabBooking, uniqueBookingCode: String): String {
        val safeId = booking.id.trim().replace("|", "")
        val safeCode = uniqueBookingCode.trim().replace("|", "")
        val safeLab = booking.labId.trim().replace("|", "")
        val safeDate = booking.dateString.trim().replace("|", "")
        return "$BOOKING_QR_PREFIX$safeId|$safeCode|$safeLab|$safeDate"
    }

    fun encodeDocQrPayload(verificationCode: String, docNo: String): String {
        val safeCode = verificationCode.trim().uppercase().replace("|", "")
        val safeDocNo = docNo.trim().replace("|", "")
        return "$DOC_QR_PREFIX$safeCode|$safeDocNo"
    }

    fun parseDocQrPayload(raw: String): ParsedDocQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedDocQr(raw = "")
        if (trimmed.startsWith(DOC_QR_PREFIX, ignoreCase = true)) {
            val parts = trimmed.substring(DOC_QR_PREFIX.length).split("|")
            return ParsedDocQr(
                verificationCode = parts.getOrNull(0)?.trim()?.uppercase()?.takeIf { it.isNotEmpty() },
                docNo = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() },
                raw = trimmed
            )
        }
        val upper = trimmed.uppercase()
        return if (VERIFY_CODE_REGEX.matches(upper)) {
            ParsedDocQr(verificationCode = upper, docNo = null, raw = trimmed)
        } else {
            ParsedDocQr(verificationCode = null, docNo = trimmed, raw = trimmed)
        }
    }

    fun isDocVerificationQr(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.startsWith(DOC_QR_PREFIX, ignoreCase = true) ||
            VERIFY_CODE_REGEX.matches(trimmed.uppercase())
    }

    fun isLabQr(raw: String): Boolean =
        raw.trim().startsWith(LAB_QR_PREFIX, ignoreCase = true)

    fun isAssetQr(raw: String): Boolean =
        raw.trim().startsWith(QR_PREFIX, ignoreCase = true)

    fun isLoanQr(raw: String): Boolean =
        raw.trim().startsWith(LOAN_QR_PREFIX, ignoreCase = true)

    fun isLoanUnitQr(raw: String): Boolean =
        raw.trim().startsWith(LOAN_UNIT_QR_PREFIX, ignoreCase = true)

    fun isBookingQr(raw: String): Boolean =
        raw.trim().startsWith(BOOKING_QR_PREFIX, ignoreCase = true)

    fun parseQrPayload(raw: String): ParsedAssetQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedAssetQr(raw = "")
        if (trimmed.startsWith(QR_PREFIX, ignoreCase = true)) {
            val parts = trimmed.substring(QR_PREFIX.length).split("|")
            return ParsedAssetQr(
                assetId = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() },
                assetCode = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() },
                labId = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() },
                unitIndex = parts.getOrNull(3)?.trim()?.toIntOrNull(),
                totalUnits = parts.getOrNull(4)?.trim()?.toIntOrNull(),
                unitLabel = parts.getOrNull(5)?.trim()?.takeIf { it.isNotEmpty() },
                uniqueUnitId = parts.getOrNull(6)?.trim()?.takeIf { it.isNotEmpty() },
                raw = trimmed
            )
        }
        if (!trimmed.startsWith("SIMLAB:", ignoreCase = true)) {
            ASSET_UNIT_SUFFIX_REGEX.matchEntire(trimmed)?.let { match ->
                val baseCode = match.groupValues[1].trim().takeIf { it.isNotEmpty() }
                val unitIdx = match.groupValues[2].trim().toIntOrNull()
                val label = match.groupValues[3].trim().takeIf { it.isNotEmpty() }
                if (baseCode != null && unitIdx != null) {
                    return ParsedAssetQr(
                        assetId = null,
                        assetCode = baseCode,
                        labId = null,
                        unitIndex = unitIdx,
                        totalUnits = null,
                        unitLabel = label,
                        uniqueUnitId = trimmed.uppercase(),
                        raw = trimmed
                    )
                }
            }
        }
        return ParsedAssetQr(assetId = null, assetCode = trimmed, labId = null, raw = trimmed)
    }

    fun parseLabQrPayload(raw: String): ParsedLabQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedLabQr(raw = "")
        if (trimmed.startsWith(LAB_QR_PREFIX, ignoreCase = true)) {
            val parts = trimmed.substring(LAB_QR_PREFIX.length).split("|")
            return ParsedLabQr(
                labCode = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() },
                labName = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() },
                majorCode = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() },
                raw = trimmed
            )
        }
        return ParsedLabQr(labCode = trimmed, raw = trimmed)
    }

    fun parseLoanQrPayload(raw: String): ParsedLoanQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedLoanQr(raw = "")
        if (trimmed.startsWith(LOAN_QR_PREFIX, ignoreCase = true)) {
            val parts = trimmed.substring(LOAN_QR_PREFIX.length).split("|")
            return ParsedLoanQr(
                loanId = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() },
                uniqueLoanCode = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() },
                labId = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() },
                raw = trimmed
            )
        }
        return ParsedLoanQr(raw = trimmed)
    }

    fun parseLoanUnitQrPayload(raw: String): ParsedLoanUnitQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedLoanUnitQr(raw = "")
        if (trimmed.startsWith(LOAN_UNIT_QR_PREFIX, ignoreCase = true)) {
            val parts = trimmed.substring(LOAN_UNIT_QR_PREFIX.length).split("|")
            return ParsedLoanUnitQr(
                loanId = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() },
                uniqueLoanCode = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() },
                itemIndex = parts.getOrNull(2)?.trim()?.toIntOrNull(),
                assetId = parts.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() },
                unitIndex = parts.getOrNull(4)?.trim()?.toIntOrNull(),
                totalUnits = parts.getOrNull(5)?.trim()?.toIntOrNull(),
                uniqueUnitId = parts.getOrNull(6)?.trim()?.takeIf { it.isNotEmpty() },
                raw = trimmed
            )
        }
        return ParsedLoanUnitQr(raw = trimmed)
    }

    fun parseBookingQrPayload(raw: String): ParsedBookingQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedBookingQr(raw = "")
        if (trimmed.startsWith(BOOKING_QR_PREFIX, ignoreCase = true)) {
            val parts = trimmed.substring(BOOKING_QR_PREFIX.length).split("|")
            return ParsedBookingQr(
                bookingId = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() },
                uniqueBookingCode = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() },
                labId = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() },
                dateString = parts.getOrNull(3)?.trim()?.takeIf { it.isNotEmpty() },
                raw = trimmed
            )
        }
        return ParsedBookingQr(raw = trimmed)
    }

    fun findMatchingAsset(raw: String, assets: List<Asset>): Asset? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        if (trimmed.startsWith("SIMLAB:", ignoreCase = true) && !isAssetQr(trimmed)) {
            return null
        }
        val parsed = parseQrPayload(trimmed)
        if (parsed.raw.isBlank()) return null

        if (!parsed.assetId.isNullOrBlank()) {
            assets.firstOrNull { it.id.equals(parsed.assetId, ignoreCase = false) }?.let { return it }
        }
        if (!parsed.assetCode.isNullOrBlank()) {
            assets.firstOrNull {
                it.code.equals(parsed.assetCode, ignoreCase = true) &&
                    (parsed.labId.isNullOrBlank() || it.labId.equals(parsed.labId, ignoreCase = true))
            }?.let { return it }
            assets.firstOrNull { it.code.equals(parsed.assetCode, ignoreCase = true) }?.let { return it }
        }
        val query = parsed.raw
        return assets.firstOrNull {
            it.id == query || it.code.equals(query, ignoreCase = true)
        }
    }

    fun findMatchingLab(raw: String, labs: List<Lab>, assets: List<Asset> = emptyList()): Lab? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null

        if (trimmed.startsWith(LAB_QR_PREFIX, ignoreCase = true)) {
            val parsed = parseLabQrPayload(trimmed)
            if (!parsed.labCode.isNullOrBlank()) {
                labs.firstOrNull {
                    it.code.equals(parsed.labCode, ignoreCase = true) ||
                        it.id.equals(parsed.labCode, ignoreCase = true)
                }?.let { return it }
            }
            if (!parsed.labName.isNullOrBlank()) {
                labs.firstOrNull { it.name.equals(parsed.labName, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        if (trimmed.startsWith(QR_PREFIX, ignoreCase = true)) {
            val matchedAsset = findMatchingAsset(trimmed, assets)
            if (matchedAsset != null) {
                labs.firstOrNull { it.code.equals(matchedAsset.labId, ignoreCase = true) }?.let { return it }
            }
            val parsedAsset = parseQrPayload(trimmed)
            if (!parsedAsset.labId.isNullOrBlank()) {
                labs.firstOrNull { it.code.equals(parsedAsset.labId, ignoreCase = true) }?.let { return it }
            }
            return null
        }

        labs.firstOrNull {
            it.code.equals(trimmed, ignoreCase = true) ||
                it.id.equals(trimmed, ignoreCase = true) ||
                it.name.equals(trimmed, ignoreCase = true)
        }?.let { return it }

        if (assets.isNotEmpty()) {
            findMatchingAsset(trimmed, assets)?.let { matchedAsset ->
                labs.firstOrNull { it.code.equals(matchedAsset.labId, ignoreCase = true) }?.let { return it }
            }
        }
        return null
    }

    fun findMatchingLoan(raw: String, loans: List<EquipmentLoan>, prefix: String = "PNJ"): EquipmentLoan? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val targetId: String?
        val targetCode: String?
        when {
            isLoanUnitQr(trimmed) -> {
                val parsed = parseLoanUnitQrPayload(trimmed)
                targetId = parsed.loanId
                targetCode = parsed.uniqueLoanCode
            }
            isLoanQr(trimmed) -> {
                val parsed = parseLoanQrPayload(trimmed)
                targetId = parsed.loanId
                targetCode = parsed.uniqueLoanCode
            }
            !trimmed.startsWith("SIMLAB:", ignoreCase = true) -> {
                targetId = trimmed
                targetCode = LOAN_UNIT_SUFFIX_REGEX.matchEntire(trimmed)?.groupValues?.getOrNull(1)?.trim()
                    ?: trimmed
            }
            else -> return null
        }
        if (!targetId.isNullOrBlank()) {
            loans.firstOrNull { it.id == targetId }?.let { return it }
        }
        if (!targetCode.isNullOrBlank()) {
            loans.firstOrNull {
                QrLabelIdentityBuilder.buildUniqueLoanCode(it, prefix).equals(targetCode, ignoreCase = true)
            }?.let { return it }
        }
        return null
    }

    fun findMatchingBooking(raw: String, bookings: List<LabBooking>, prefix: String = "BKG"): LabBooking? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        val targetId: String?
        val targetCode: String?
        when {
            isBookingQr(trimmed) -> {
                val parsed = parseBookingQrPayload(trimmed)
                targetId = parsed.bookingId
                targetCode = parsed.uniqueBookingCode
            }
            !trimmed.startsWith("SIMLAB:", ignoreCase = true) -> {
                targetId = trimmed
                targetCode = trimmed
            }
            else -> return null
        }
        if (!targetId.isNullOrBlank()) {
            bookings.firstOrNull { it.id == targetId }?.let { return it }
        }
        if (!targetCode.isNullOrBlank()) {
            bookings.firstOrNull {
                QrLabelIdentityBuilder.buildUniqueBookingCode(it, prefix).equals(targetCode, ignoreCase = true)
            }?.let { return it }
        }
        return null
    }

    fun generateQrBitmap(payload: String, sizePx: Int = 512): Bitmap? {
        val safePayload = payload.trim().ifBlank { "SIMLAB" }
        val targetSize = sizePx.coerceIn(128, 2048)
        return runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(
                safePayload,
                BarcodeFormat.QR_CODE,
                targetSize,
                targetSize,
                hints
            )
            val width = matrix.width
            val height = matrix.height
            val pixels = IntArray(width * height)
            for (y in 0 until height) {
                val offset = y * width
                for (x in 0 until width) {
                    pixels[offset + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
                }
            }
            Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
        }.getOrNull()
    }

    fun loadCachedLogoBitmapIfEnabled(context: Context, showLogoOverride: Boolean? = null): Bitmap? {
        val policy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
        val shouldShow = showLogoOverride ?: policy.showSchoolLogoOnQr
        if (!shouldShow) return null
        val rawBase64 = SystemConfigRepository(context).getCachedSchoolLogoBase64(context).trim()
        if (rawBase64.isBlank()) return null
        val payload = rawBase64.substringAfter("base64,", rawBase64)
        return runCatching {
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }

    fun generatePrintableAssetLabelBitmap(
        asset: Asset,
        schoolName: String = "SIMLAB",
        qrBitmap: Bitmap? = null,
        logoBitmap: Bitmap? = null,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Bitmap {
        val target = QrLabelIdentityBuilder.expandAssetUnits(asset).first()
        return UnifiedLabelRenderer.createAssetUnitLabelBitmap(
            target = target,
            schoolName = schoolName,
            language = language,
            logoBitmap = logoBitmap,
            qrBitmap = qrBitmap
        )
    }

    fun generatePrintableLabLabelBitmap(
        lab: Lab,
        schoolName: String = "SIMLAB",
        qrBitmap: Bitmap? = null,
        logoBitmap: Bitmap? = null,
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Bitmap = UnifiedLabelRenderer.createLabLabelBitmap(
        lab = lab,
        schoolName = schoolName,
        language = language,
        logoBitmap = logoBitmap,
        qrBitmap = qrBitmap
    )

    fun shareQrLabelBitmap(
        context: Context,
        asset: Asset,
        schoolName: String = "SIMLAB"
    ): Result<Unit> {
        val target = QrLabelIdentityBuilder.expandAssetUnits(asset).first()
        return shareAssetUnitQrLabelBitmap(context, target, schoolName)
    }

    fun shareAssetUnitQrLabelBitmap(
        context: Context,
        target: AssetUnitQrTarget,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN,
        showConditionBadge: Boolean? = null,
        showSchoolLogo: Boolean? = null
    ): Result<Unit> {
        return runCatching {
            val policy = SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(context)
            val logo = loadCachedLogoBitmapIfEnabled(context, showSchoolLogo ?: policy.showSchoolLogoOnQr)
            val labelBitmap = try {
                UnifiedLabelRenderer.createAssetUnitLabelBitmap(
                    target = target,
                    schoolName = schoolName,
                    language = language,
                    showConditionBadge = showConditionBadge ?: policy.showConditionBadgeOnQr,
                    logoBitmap = logo
                )
            } finally {
                runCatching { logo?.recycle() }
            }
            val safeName = target.uniqueUnitId.replace(SAFE_FILENAME_REGEX, "_").ifBlank { "asset_unit" }
            shareBitmapAsPng(
                context = context,
                bitmap = labelBitmap,
                fileName = "label_${safeName}.png",
                subject = "Label QR ${target.asset.code} (${target.unitBadgeText}) - ${target.asset.name}",
                text = "Label QR ${target.asset.name} (${target.asset.code}) • ${target.unitBadgeText} • ID: ${target.uniqueUnitId}",
                chooserTitle = "Bagikan Label QR Aset"
            )
        }
    }

    fun shareLabQrLabelBitmap(
        context: Context,
        lab: Lab,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Result<Unit> {
        return runCatching {
            val logo = loadCachedLogoBitmapIfEnabled(context)
            val labelBitmap = try {
                generatePrintableLabLabelBitmap(lab, schoolName, logoBitmap = logo, language = language)
            } finally {
                runCatching { logo?.recycle() }
            }
            val safeCode = lab.code.replace(SAFE_FILENAME_REGEX, "_").ifBlank { "lab" }
            shareBitmapAsPng(
                context = context,
                bitmap = labelBitmap,
                fileName = "label_lab_${safeCode}.png",
                subject = "Label QR Ruang Lab ${lab.code} - ${lab.name}",
                text = "Label QR Ruang Lab ${lab.name} (${lab.code}) - Pindai untuk Peminjaman Lab",
                chooserTitle = "Bagikan Label QR Ruang Lab"
            )
        }
    }

    fun shareLoanTicketBitmap(
        context: Context,
        loan: EquipmentLoan,
        uniqueLoanCode: String,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Result<Unit> = runCatching {
        val logo = loadCachedLogoBitmapIfEnabled(context)
        val bitmap = try {
            UnifiedLabelRenderer.createLoanTicketBitmap(
                loan = loan,
                uniqueLoanCode = uniqueLoanCode,
                schoolName = schoolName,
                language = language,
                logoBitmap = logo
            )
        } finally {
            runCatching { logo?.recycle() }
        }
        val safeCode = uniqueLoanCode.replace(SAFE_FILENAME_REGEX, "_").ifBlank { "loan" }
        shareBitmapAsPng(
            context = context,
            bitmap = bitmap,
            fileName = "ticket_loan_${safeCode}.png",
            subject = "Tiket QR Peminjaman Alat $uniqueLoanCode",
            text = "Tiket QR Peminjaman Alat $uniqueLoanCode • ${loan.borrowerName} (${loan.labId})",
            chooserTitle = "Bagikan Tiket QR Pinjaman"
        )
    }

    fun shareLoanUnitLabelBitmap(
        context: Context,
        target: LoanUnitQrTarget,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Result<Unit> = runCatching {
        val logo = loadCachedLogoBitmapIfEnabled(context)
        val bitmap = try {
            UnifiedLabelRenderer.createLoanUnitLabelBitmap(
                target = target,
                schoolName = schoolName,
                language = language,
                logoBitmap = logo
            )
        } finally {
            runCatching { logo?.recycle() }
        }
        val safeCode = target.uniqueUnitId.replace(SAFE_FILENAME_REGEX, "_").ifBlank { "loan_unit" }
        shareBitmapAsPng(
            context = context,
            bitmap = bitmap,
            fileName = "label_loan_unit_${safeCode}.png",
            subject = "Label Unit Pinjaman ${target.item.assetName} (${target.unitBadgeText})",
            text = "Label QR Unit Pinjaman ${target.item.assetName} • ${target.unitBadgeText} • ID: ${target.uniqueUnitId}",
            chooserTitle = "Bagikan Label QR Unit Pinjaman"
        )
    }

    fun shareBookingTicketBitmap(
        context: Context,
        booking: LabBooking,
        uniqueBookingCode: String,
        schoolName: String = "SIMLAB",
        language: AppLanguage = AppLanguage.INDONESIAN
    ): Result<Unit> = runCatching {
        val logo = loadCachedLogoBitmapIfEnabled(context)
        val bitmap = try {
            UnifiedLabelRenderer.createBookingTicketBitmap(
                booking = booking,
                uniqueBookingCode = uniqueBookingCode,
                schoolName = schoolName,
                language = language,
                logoBitmap = logo
            )
        } finally {
            runCatching { logo?.recycle() }
        }
        val safeCode = uniqueBookingCode.replace(SAFE_FILENAME_REGEX, "_").ifBlank { "booking" }
        shareBitmapAsPng(
            context = context,
            bitmap = bitmap,
            fileName = "ticket_booking_${safeCode}.png",
            subject = "Tiket QR Peminjaman Lab $uniqueBookingCode",
            text = "Tiket QR Peminjaman Lab $uniqueBookingCode • ${booking.labName.ifBlank { booking.labId }} (${booking.dateString})",
            chooserTitle = "Bagikan Tiket QR Booking Lab"
        )
    }

    private fun shareBitmapAsPng(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        subject: String,
        text: String,
        chooserTitle: String
    ) {
        val cacheFolder = File(context.cacheDir, "qr_labels").apply { mkdirs() }
        val outFile = File(cacheFolder, fileName)
        FileOutputStream(outFile).use { stream ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
        }
        runCatching { bitmap.recycle() }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
