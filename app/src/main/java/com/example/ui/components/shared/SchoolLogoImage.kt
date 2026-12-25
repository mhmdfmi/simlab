package com.example.ui.components.shared

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.LruCache
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Cache in-memory ringan untuk menghindari decode Base64 -> Bitmap berulang di Main thread
 * ketika navigasi atau scroll antar item yang memiliki gambar Base64 (logo sekolah, avatar, foto bukti).
 */
object Base64ImageMemoryCache {
    private val cache = object : LruCache<String, ImageBitmap>(36) {}

    internal fun keyFor(base64: String): String {
        val len = base64.length
        if (len <= 96) return "${len}_$base64"
        val midStart = (len / 2) - 12
        val prefix = base64.substring(0, 24)
        val middle = base64.substring(midStart, midStart + 24)
        val suffix = base64.substring(len - 24, len)
        return "${len}_${prefix}_${middle}_${suffix}"
    }

    fun get(base64: String): ImageBitmap? {
        if (base64.isBlank()) return null
        return synchronized(cache) {
            cache.get(keyFor(base64))
        }
    }

    fun put(base64: String, bitmap: ImageBitmap) {
        if (base64.isBlank()) return
        synchronized(cache) {
            cache.put(keyFor(base64), bitmap)
        }
    }
}

/**
 * Mendekode Base64 gambar secara asinkron di background thread dengan dukungan memory cache.
 * Jika sudah ada di cache, langsung dikembalikan tanpa frame delay.
 */
@Composable
fun rememberAsyncBase64ImageBitmap(base64: String): ImageBitmap? {
    val cached = remember(base64) { Base64ImageMemoryCache.get(base64) }
    val imageBitmap by produceState(initialValue = cached, key1 = base64) {
        if (base64.isBlank()) {
            value = null
            return@produceState
        }
        val hit = Base64ImageMemoryCache.get(base64)
        if (hit != null) {
            value = hit
            return@produceState
        }
        val decoded = withContext(Dispatchers.Default) {
            decodeLogoBitmapSafely(base64)?.asImageBitmap()
        }
        if (decoded != null) {
            Base64ImageMemoryCache.put(base64, decoded)
        }
        value = decoded
    }
    return imageBitmap
}

@Composable
fun SchoolLogoImage(
    logoBase64: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop
) {
    val customBitmap = rememberAsyncBase64ImageBitmap(logoBase64)

    Crossfade(
        targetState = customBitmap,
        animationSpec = tween(durationMillis = 180),
        label = "school_logo_crossfade"
    ) { bitmap ->
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.simlab_icon_1794245945925),
                contentDescription = contentDescription,
                modifier = modifier,
                contentScale = contentScale
            )
        }
    }
}

fun decodeLogoBitmapSafely(logoBase64: String): Bitmap? {
    if (logoBase64.isBlank()) return null
    return try {
        val decoded = Base64.decode(logoBase64, Base64.DEFAULT)
        if (decoded.isEmpty()) null
        else BitmapFactory.decodeByteArray(decoded, 0, decoded.size)
    } catch (_: Exception) {
        null
    }
}

suspend fun encodeSchoolLogoFromUri(
    context: Context,
    uri: Uri,
    maxDimensionPx: Int = 512,
    maxBase64Chars: Int = 450_000
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes()
        } ?: return@withContext Result.failure(IllegalStateException("File gambar tidak dapat dibuka."))

        if (bytes.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("File gambar kosong atau rusak."))
        }

        val rawBitmap: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                val source = ImageDecoder.createSource(ByteBuffer.wrap(bytes))
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val origW = info.size.width
                    val origH = info.size.height
                    val maxOrig = max(origW, origH)
                    if (maxOrig > maxDimensionPx && origW > 0 && origH > 0) {
                        val scale = maxDimensionPx.toFloat() / maxOrig.toFloat()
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
            // BitmapFactory.decodeByteArray with inJustDecodeBounds=true intentionally returns null
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                return@withContext Result.failure(IllegalArgumentException("Berkas yang dipilih bukan gambar yang valid."))
            }
            var sampleSize = 1
            val maxSide = max(boundsOpts.outWidth, boundsOpts.outHeight)
            while (maxSide / (sampleSize * 2) >= maxDimensionPx) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        }

        if (rawBitmap == null) {
            return@withContext Result.failure(IllegalArgumentException("Berkas gambar gagal dibaca atau format tidak didukung."))
        }

        val ratio = maxDimensionPx.toFloat() / max(rawBitmap.width, rawBitmap.height).toFloat()
        val targetWidth = if (ratio < 1f) (rawBitmap.width * ratio).roundToInt().coerceAtLeast(1) else rawBitmap.width
        val targetHeight = if (ratio < 1f) (rawBitmap.height * ratio).roundToInt().coerceAtLeast(1) else rawBitmap.height
        val scaledBitmap = if (targetWidth != rawBitmap.width || targetHeight != rawBitmap.height) {
            Bitmap.createScaledBitmap(rawBitmap, targetWidth, targetHeight, true)
        } else {
            rawBitmap
        }

        val baos = ByteArrayOutputStream()
        // Try PNG first to preserve transparent school logo backgrounds
        scaledBitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        var encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        if (encoded.length > maxBase64Chars) {
            var quality = 90
            while (quality >= 40) {
                baos.reset()
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
                if (encoded.length <= maxBase64Chars) break
                quality -= 10
            }
        }

        if (scaledBitmap !== rawBitmap) {
            scaledBitmap.recycle()
        }
        rawBitmap.recycle()

        if (encoded.length > maxBase64Chars) {
            return@withContext Result.failure(
                IllegalArgumentException("Ukuran gambar terlalu besar untuk disimpan. Pilih gambar yang lebih ringkas.")
            )
        }

        Result.success(encoded)
    } catch (e: Exception) {
        Result.failure(e)
    }
}
