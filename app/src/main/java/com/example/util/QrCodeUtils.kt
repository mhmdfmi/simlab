package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.data.model.inventory.Asset
import com.example.data.model.shared.Lab
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

data class ParsedAssetQr(
    val assetId: String? = null,
    val assetCode: String? = null,
    val labId: String? = null,
    val raw: String = ""
)

data class ParsedLabQr(
    val labCode: String? = null,
    val labName: String? = null,
    val majorCode: String? = null,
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
    const val DOC_QR_PREFIX = "SIMLAB:DOC:"
    private val VERIFY_CODE_REGEX = Regex("^SLV-[A-Z0-9]{6,16}$")

    fun encodeAssetQrPayload(asset: Asset): String {
        val safeId = asset.id.trim()
        val safeCode = asset.code.trim()
        val safeLab = asset.labId.trim()
        return "$QR_PREFIX$safeId|$safeCode|$safeLab"
    }

    fun encodeLabQrPayload(lab: Lab): String {
        val safeCode = lab.code.trim().uppercase()
        val safeName = lab.name.trim()
        val safeMajor = lab.effectiveMajorCode()
        return "$LAB_QR_PREFIX$safeCode|$safeName|$safeMajor"
    }

    fun encodeDocQrPayload(verificationCode: String, docNo: String): String {
        val safeCode = verificationCode.trim().uppercase()
        val safeDocNo = docNo.trim()
        return "$DOC_QR_PREFIX$safeCode|$safeDocNo"
    }

    fun parseDocQrPayload(raw: String): ParsedDocQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedDocQr(raw = "")
        if (trimmed.startsWith(DOC_QR_PREFIX, ignoreCase = true)) {
            val body = trimmed.substring(DOC_QR_PREFIX.length)
            val parts = body.split("|")
            val code = parts.getOrNull(0)?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }
            val docNo = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            return ParsedDocQr(
                verificationCode = code,
                docNo = docNo,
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

    fun isLabQr(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.startsWith(LAB_QR_PREFIX, ignoreCase = true)
    }

    fun isAssetQr(raw: String): Boolean {
        val trimmed = raw.trim()
        return trimmed.startsWith(QR_PREFIX, ignoreCase = true)
    }

    fun parseQrPayload(raw: String): ParsedAssetQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedAssetQr(raw = "")
        if (trimmed.startsWith(QR_PREFIX, ignoreCase = true)) {
            val body = trimmed.substring(QR_PREFIX.length)
            val parts = body.split("|")
            val assetId = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() }
            val assetCode = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
            val labId = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() }
            return ParsedAssetQr(
                assetId = assetId,
                assetCode = assetCode,
                labId = labId,
                raw = trimmed
            )
        }
        return ParsedAssetQr(
            assetId = null,
            assetCode = trimmed,
            labId = null,
            raw = trimmed
        )
    }

    fun parseLabQrPayload(raw: String): ParsedLabQr {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ParsedLabQr(raw = "")
        if (trimmed.startsWith(LAB_QR_PREFIX, ignoreCase = true)) {
            val body = trimmed.substring(LAB_QR_PREFIX.length)
            val parts = body.split("|")
            return ParsedLabQr(
                labCode = parts.getOrNull(0)?.trim()?.takeIf { it.isNotEmpty() },
                labName = parts.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() },
                majorCode = parts.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() },
                raw = trimmed
            )
        }
        return ParsedLabQr(
            labCode = trimmed,
            labName = null,
            majorCode = null,
            raw = trimmed
        )
    }

    fun findMatchingAsset(raw: String, assets: List<Asset>): Asset? {
        val parsed = parseQrPayload(raw)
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

    fun generatePrintableAssetLabelBitmap(
        asset: Asset,
        schoolName: String = "SIMLAB",
        qrBitmap: Bitmap? = null
    ): Bitmap {
        val width = 960
        val height = 420
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.parseColor("#0F766E")
            strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(12f, 12f, width - 12f, height - 12f), 24f, 24f, borderPaint)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#0F766E")
        }
        canvas.drawRoundRect(RectF(24f, 24f, width - 24f, 92f), 16f, 16f, headerPaint)

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerTitle = "INVENTARIS • ${schoolName.ifBlank { "SIMLAB" }.uppercase()}"
        canvas.drawText(headerTitle.take(44), 44f, 68f, headerTextPaint)

        val resolvedQr = qrBitmap ?: generateQrBitmap(encodeAssetQrPayload(asset), 290)
        if (resolvedQr != null) {
            val qrRect = RectF(36f, 114f, 326f, 404f)
            canvas.drawBitmap(resolvedQr, null, qrRect, null)
        }

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F766E")
            textSize = 34f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(asset.code.ifBlank { "-" }, 356f, 152f, codePaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeName = asset.name.ifBlank { "Aset Lab" }
        val nameLayout = StaticLayout.Builder.obtain(
            safeName,
            0,
            safeName.length,
            namePaint,
            width - 392
        ).setMaxLines(2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(356f, 174f)
        nameLayout.draw(canvas)
        canvas.restore()

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val labCategory = "Lab ${asset.labId} • ${asset.categoryName.ifBlank { "Perangkat Lab" }}"
        canvas.drawText(labCategory.take(45), 356f, 294f, metaPaint)

        val brandModel = listOf(asset.brand, asset.model)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { "Milik Inventaris Laboratorium" }
        canvas.drawText(brandModel.take(48), 356f, 332f, metaPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 19f
        }
        canvas.drawText("Pindai QR dengan aplikasi SIMLAB untuk aksi cepat & opname", 356f, 382f, footerPaint)

        return bitmap
    }

    fun generatePrintableLabLabelBitmap(
        lab: Lab,
        schoolName: String = "SIMLAB",
        qrBitmap: Bitmap? = null
    ): Bitmap {
        val width = 960
        val height = 420
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE)

        val accentColor = Color.parseColor("#0369A1")
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeWidth = 6f
        }
        canvas.drawRoundRect(RectF(12f, 12f, width - 12f, height - 12f), 24f, 24f, borderPaint)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }
        canvas.drawRoundRect(RectF(24f, 24f, width - 24f, 92f), 16f, 16f, headerPaint)

        val headerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerTitle = "RUANG LAB • ${schoolName.ifBlank { "SIMLAB" }.uppercase()}"
        canvas.drawText(headerTitle.take(44), 44f, 68f, headerTextPaint)

        val resolvedQr = qrBitmap ?: generateQrBitmap(encodeLabQrPayload(lab), 290)
        if (resolvedQr != null) {
            val qrRect = RectF(36f, 114f, 326f, 404f)
            canvas.drawBitmap(resolvedQr, null, qrRect, null)
        }

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentColor
            textSize = 36f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(lab.code.ifBlank { "-" }, 356f, 152f, codePaint)

        val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 30f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val safeName = lab.name.ifBlank { "Ruang Laboratorium" }
        val nameLayout = StaticLayout.Builder.obtain(
            safeName,
            0,
            safeName.length,
            namePaint,
            width - 392
        ).setMaxLines(2)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        canvas.save()
        canvas.translate(356f, 174f)
        nameLayout.draw(canvas)
        canvas.restore()

        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 23f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val scopeLoc = "${lab.effectiveMajorCode()} • ${lab.location.ifBlank { "Area Lab" }} (${lab.capacity} Kursi)"
        canvas.drawText(scopeLoc.take(46), 356f, 294f, metaPaint)

        val picLine = "PIC: ${lab.picName.ifBlank { "Pengelola Lab" }}"
        canvas.drawText(picLine.take(46), 356f, 332f, metaPaint)

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 19f
        }
        canvas.drawText("Pindai QR dengan SIMLAB untuk peminjaman ruang lab otomatis", 356f, 382f, footerPaint)

        return bitmap
    }

    fun shareQrLabelBitmap(
        context: Context,
        asset: Asset,
        schoolName: String = "SIMLAB"
    ): Result<Unit> {
        return runCatching {
            val labelBitmap = generatePrintableAssetLabelBitmap(asset, schoolName)
            val cacheFolder = File(context.cacheDir, "qr_labels").apply { mkdirs() }
            val safeCode = asset.code.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "asset" }
            val outFile = File(cacheFolder, "label_${safeCode}_${asset.id.take(6)}.png")
            FileOutputStream(outFile).use { stream ->
                labelBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Label QR Aset ${asset.code} - ${asset.name}")
                putExtra(Intent.EXTRA_TEXT, "Label QR Inventaris ${asset.name} (${asset.code}) - Lab ${asset.labId}")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Bagikan Label QR Aset")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }
    }

    fun shareLabQrLabelBitmap(
        context: Context,
        lab: Lab,
        schoolName: String = "SIMLAB"
    ): Result<Unit> {
        return runCatching {
            val labelBitmap = generatePrintableLabLabelBitmap(lab, schoolName)
            val cacheFolder = File(context.cacheDir, "qr_labels").apply { mkdirs() }
            val safeCode = lab.code.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "lab" }
            val outFile = File(cacheFolder, "label_lab_${safeCode}.png")
            FileOutputStream(outFile).use { stream ->
                labelBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Label QR Ruang Lab ${lab.code} - ${lab.name}")
                putExtra(Intent.EXTRA_TEXT, "Label QR Ruang Lab ${lab.name} (${lab.code}) - Pindai untuk Peminjaman Lab")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Bagikan Label QR Ruang Lab")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }
    }
}
