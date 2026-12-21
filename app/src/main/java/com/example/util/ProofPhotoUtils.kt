package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object ProofPhotoUtils {
    private val timestampFormat = SimpleDateFormat("dd/MM/yyyy HH:mm:ss 'WIB'", Locale.forLanguageTag("id-ID"))

    fun createCameraTempImageUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { if (!exists()) mkdirs() }
        val file = File(dir, "proof_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    fun compressUriToBase64(
        context: Context,
        uri: Uri,
        maxDimension: Int = 480,
        quality: Int = 68
    ): Result<Pair<String, String>> {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return Result.failure(IllegalArgumentException("Berkas gambar tidak valid atau gagal dibaca."))
            }

            var inSampleSize = 1
            while ((bounds.outWidth / inSampleSize) > maxDimension * 2 ||
                (bounds.outHeight / inSampleSize) > maxDimension * 2
            ) {
                inSampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
            val sampled = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return Result.failure(IllegalStateException("Gagal mendekode foto bukti."))

            val rotationDegrees = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    when (ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                } ?: 0f
            } catch (_: Exception) {
                0f
            }

            val oriented = if (rotationDegrees != 0f) {
                val matrix = Matrix().apply { postRotate(rotationDegrees) }
                Bitmap.createBitmap(sampled, 0, 0, sampled.width, sampled.height, matrix, true).also {
                    if (it !== sampled) sampled.recycle()
                }
            } else {
                sampled
            }

            val maxSide = max(oriented.width, oriented.height)
            val scaled = if (maxSide > maxDimension) {
                val ratio = maxDimension.toFloat() / maxSide.toFloat()
                val targetW = (oriented.width * ratio).toInt().coerceAtLeast(1)
                val targetH = (oriented.height * ratio).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(oriented, targetW, targetH, true).also {
                    if (it !== oriented) oriented.recycle()
                }
            } else {
                oriented
            }

            val out = ByteArrayOutputStream()
            val compressFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Bitmap.CompressFormat.WEBP_LOSSY
            } else {
                @Suppress("DEPRECATION")
                Bitmap.CompressFormat.WEBP
            }
            scaled.compress(compressFormat, quality, out)
            if (!scaled.isRecycled) scaled.recycle()

            val bytes = out.toByteArray()
            val encoded = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val capturedAt = timestampFormat.format(Date())
            Result.success(encoded to capturedAt)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun decodeBase64ToBytes(base64: String): ByteArray? {
        if (base64.isBlank()) return null
        return try {
            Base64.decode(base64, Base64.DEFAULT)
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String): Bitmap? {
        val bytes = decodeBase64ToBytes(base64) ?: return null
        return try {
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }
}
