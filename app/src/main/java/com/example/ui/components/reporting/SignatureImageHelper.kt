package com.example.ui.components.reporting

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.example.data.repository.reporting.ReportSignatureRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Decodes and scales an image URI selected via Android Photo Picker into a PNG signature asset
 * compliant with ReportSignatureRepository limits (<= 60 KB, <= 600x300 px, valid Base64 bounds).
 */
suspend fun encodeSignatureImageFromUri(
    context: Context,
    uri: Uri
): Result<EncodedSignaturePng> = withContext(Dispatchers.IO) {
    try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: return@withContext Result.failure(IllegalStateException("Berkas gambar tanda tangan tidak dapat dibuka."))

        if (bytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Berkas gambar tanda tangan kosong atau rusak."))
        }

        val decodeMaxSide = 480
        val rawBitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val origW = info.size.width
                    val origH = info.size.height
                    val maxOrig = max(origW, origH)
                    if (maxOrig > decodeMaxSide && origW > 0 && origH > 0) {
                        val scale = decodeMaxSide.toFloat() / maxOrig.toFloat()
                        decoder.setTargetSize(
                            (origW * scale).roundToInt().coerceAtLeast(1),
                            (origH * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        } ?: run {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Berkas yang dipilih bukan gambar yang valid."))
            }
            var sampleSize = 1
            val maxSide = max(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxSide / (sampleSize * 2) >= decodeMaxSide) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        }

        if (rawBitmap == null) {
            return@withContext Result.failure(IllegalArgumentException("Gambar tanda tangan gagal dibaca atau format tidak didukung."))
        }

        try {
            val boxes = listOf(
                400 to 200,
                340 to 170,
                280 to 140,
                220 to 110,
                160 to 80
            )
            val baos = ByteArrayOutputStream()
            for ((boxW, boxH) in boxes) {
                val scale = min(
                    1f,
                    min(boxW.toFloat() / rawBitmap.width.toFloat(), boxH.toFloat() / rawBitmap.height.toFloat())
                )
                val targetW = (rawBitmap.width * scale).roundToInt().coerceIn(20, ReportSignatureRepository.MAX_WIDTH_PX)
                val targetH = (rawBitmap.height * scale).roundToInt().coerceIn(20, ReportSignatureRepository.MAX_HEIGHT_PX)
                val scaled = if (targetW != rawBitmap.width || targetH != rawBitmap.height) {
                    Bitmap.createScaledBitmap(rawBitmap, targetW, targetH, true)
                } else {
                    rawBitmap
                }
                baos.reset()
                scaled.compress(Bitmap.CompressFormat.PNG, 100, baos)
                if (scaled !== rawBitmap) {
                    scaled.recycle()
                }
                val pngBytes = baos.toByteArray()
                val base64Len = Base64.encodeToString(pngBytes, Base64.NO_WRAP).length
                if (
                    pngBytes.isNotEmpty() &&
                    pngBytes.size <= ReportSignatureRepository.MAX_PNG_BYTES &&
                    base64Len in ReportSignatureRepository.MIN_BASE64_CHARS..ReportSignatureRepository.MAX_BASE64_CHARS
                ) {
                    return@withContext Result.success(
                        EncodedSignaturePng(
                            pngBytes = pngBytes,
                            widthPx = targetW,
                            heightPx = targetH
                        )
                    )
                }
            }
            Result.failure(
                IllegalArgumentException("Ukuran gambar tanda tangan melebihi batas 60 KB setelah kompresi. Gunakan PNG atau gambar yang lebih sederhana.")
            )
        } finally {
            rawBitmap.recycle()
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
