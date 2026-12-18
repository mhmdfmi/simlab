package com.example.ui.components.reporting

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class EncodedSignaturePng(
    val pngBytes: ByteArray,
    val widthPx: Int,
    val heightPx: Int
)

private val SIGNATURE_INK_COLOR = Color(0xFF16235F)
private const val SIGNATURE_INK_COLOR_INT = 0xFF16235F.toInt()

@Composable
fun SignaturePadDialog(
    isSavingExternal: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (EncodedSignaturePng) -> Unit
) {
    val lang = LocalAppLanguage.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val strokeWidthPx = with(density) { 4.dp.toPx() }

    val strokes = remember { mutableStateListOf<List<Offset>>() }
    var currentStroke by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isEncoding by remember { mutableStateOf(false) }

    val busy = isEncoding || isSavingExternal

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Draw,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = SimlabStrings.pick(lang, "Gambar Tanda Tangan", "Draw Signature"),
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Goreskan tanda tangan Anda pada kotak transparan di bawah ini menggunakan jari atau stylus.",
                        "Draw your signature inside the transparent box below using your finger or stylus."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 16.sp
                )

                val padDesc = SimlabStrings.pick(
                    lang,
                    "Kanvas tanda tangan",
                    "Signature drawing canvas"
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(
                            1.5.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.7f),
                            RoundedCornerShape(12.dp)
                        )
                        .onSizeChanged { canvasSize = it }
                        .semantics { contentDescription = padDesc }
                        .testTag("canvas_signature_pad")
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(busy) {
                                if (busy) return@pointerInput
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    down.consume()
                                    validationError = null
                                    val pts = mutableListOf(down.position)
                                    currentStroke = pts.toList()
                                    var pointerId = down.id
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == pointerId }
                                            ?: event.changes.firstOrNull()
                                            ?: break
                                        pointerId = change.id
                                        if (!change.pressed) {
                                            change.consume()
                                            break
                                        }
                                        val pos = Offset(
                                            x = change.position.x.coerceIn(0f, size.width.toFloat()),
                                            y = change.position.y.coerceIn(0f, size.height.toFloat())
                                        )
                                        if (pts.lastOrNull() != pos) {
                                            pts.add(pos)
                                            currentStroke = pts.toList()
                                        }
                                        change.consume()
                                    }
                                    if (pts.isNotEmpty()) {
                                        strokes.add(pts.toList())
                                    }
                                    currentStroke = emptyList()
                                }
                            }
                    ) {
                        val cellPx = 12.dp.toPx()
                        val cols = ceil(size.width / cellPx).toInt()
                        val rows = ceil(size.height / cellPx).toInt()
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                val tileColor = if ((r + c) % 2 == 0) Color(0xFFFAFAFA) else Color(0xFFECEFF4)
                                drawRect(
                                    color = tileColor,
                                    topLeft = Offset(c * cellPx, r * cellPx),
                                    size = androidx.compose.ui.geometry.Size(cellPx, cellPx)
                                )
                            }
                        }

                        val allVisible = strokes + listOfNotNull(currentStroke.takeIf { it.isNotEmpty() })
                        allVisible.forEach { pts ->
                            if (pts.size == 1) {
                                drawCircle(
                                    color = SIGNATURE_INK_COLOR,
                                    radius = strokeWidthPx / 2f,
                                    center = pts.first()
                                )
                            } else if (pts.size > 1) {
                                val path = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    for (i in 1 until pts.size) {
                                        lineTo(pts[i].x, pts[i].y)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = SIGNATURE_INK_COLOR,
                                    style = Stroke(
                                        width = strokeWidthPx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }

                    if (strokes.isEmpty() && currentStroke.isEmpty()) {
                        Text(
                            text = SimlabStrings.pick(lang, "Tanda tangan di sini", "Sign here"),
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = {
                        strokes.clear()
                        currentStroke = emptyList()
                        validationError = null
                    },
                    enabled = !busy && (strokes.isNotEmpty() || currentStroke.isNotEmpty()),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_signature_clear")
                ) {
                    Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Hapus Coretan", "Clear Ink"),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    val snapshot = strokes.map { it.toList() }
                    val totalPoints = snapshot.sumOf { it.size }
                    if (totalPoints < 30) {
                        validationError = SimlabStrings.pick(
                            lang,
                            "Coretan terlalu sedikit. Gambar tanda tangan yang lebih jelas.",
                            "Stroke is too short. Please draw a clearer signature."
                        )
                        return@Button
                    }
                    var minX = Float.MAX_VALUE
                    var minY = Float.MAX_VALUE
                    var maxX = -Float.MAX_VALUE
                    var maxY = -Float.MAX_VALUE
                    snapshot.forEach { stroke ->
                        stroke.forEach { pt ->
                            if (pt.x < minX) minX = pt.x
                            if (pt.y < minY) minY = pt.y
                            if (pt.x > maxX) maxX = pt.x
                            if (pt.y > maxY) maxY = pt.y
                        }
                    }
                    val boxW = maxX - minX
                    val boxH = maxY - minY
                    if (boxW < 40f || boxH < 20f) {
                        validationError = SimlabStrings.pick(
                            lang,
                            "Ukuran tanda tangan terlalu kecil. Buat coretan yang lebih lebar.",
                            "Signature area is too small. Please draw a larger signature."
                        )
                        return@Button
                    }
                    isEncoding = true
                    validationError = null
                    coroutineScope.launch {
                        val encoded = withContext(Dispatchers.Default) {
                            encodeSignatureStrokesToPng(
                                strokes = snapshot,
                                strokeWidthPx = strokeWidthPx,
                                minX = minX,
                                minY = minY,
                                maxX = maxX,
                                maxY = maxY
                            )
                        }
                        isEncoding = false
                        if (encoded == null) {
                            validationError = SimlabStrings.pick(
                                lang,
                                "Gagal memproses gambar tanda tangan.",
                                "Failed to process signature image."
                            )
                        } else if (encoded.pngBytes.size > ReportSignatureRepository.MAX_PNG_BYTES) {
                            validationError = SimlabStrings.pick(
                                lang,
                                "Ukuran gambar melebihi batas 60 KB. Coba gambar lebih ringkas.",
                                "Signature image exceeds 60 KB limit. Try a simpler stroke."
                            )
                        } else {
                            onSave(encoded)
                        }
                    }
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_signature_save")
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(SimlabStrings.save(lang), fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !busy,
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_signature_cancel")
            ) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}

private fun encodeSignatureStrokesToPng(
    strokes: List<List<Offset>>,
    strokeWidthPx: Float,
    minX: Float,
    minY: Float,
    maxX: Float,
    maxY: Float
): EncodedSignaturePng? {
    val marginPx = 8f
    val maxOutWidth = 400f
    val maxOutHeight = 200f
    val strokePad = strokeWidthPx * 0.6f
    val rawContentWidth = max(1f, (maxX - minX) + strokePad * 2f)
    val rawContentHeight = max(1f, (maxY - minY) + strokePad * 2f)

    val innerMaxW = maxOutWidth - marginPx * 2f
    val innerMaxH = maxOutHeight - marginPx * 2f
    val scale = min(1f, min(innerMaxW / rawContentWidth, innerMaxH / rawContentHeight))

    val outW = (rawContentWidth * scale + marginPx * 2f).roundToInt().coerceIn(20, 400)
    val outH = (rawContentHeight * scale + marginPx * 2f).roundToInt().coerceIn(20, 200)

    val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    return try {
        val canvas = AndroidCanvas(bitmap)
        canvas.drawColor(AndroidColor.TRANSPARENT)

        val offsetX = (-minX + strokePad) * scale + marginPx
        val offsetY = (-minY + strokePad) * scale + marginPx

        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = SIGNATURE_INK_COLOR_INT
            style = AndroidPaint.Style.STROKE
            strokeCap = AndroidPaint.Cap.ROUND
            strokeJoin = AndroidPaint.Join.ROUND
            strokeWidth = max(2.5f, strokeWidthPx * scale)
        }
        val dotPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = SIGNATURE_INK_COLOR_INT
            style = AndroidPaint.Style.FILL
        }

        strokes.forEach { pts ->
            if (pts.size == 1) {
                val p = pts.first()
                canvas.drawCircle(
                    p.x * scale + offsetX,
                    p.y * scale + offsetY,
                    paint.strokeWidth / 2f,
                    dotPaint
                )
            } else if (pts.size > 1) {
                val path = AndroidPath()
                path.moveTo(pts.first().x * scale + offsetX, pts.first().y * scale + offsetY)
                for (i in 1 until pts.size) {
                    path.lineTo(pts[i].x * scale + offsetX, pts[i].y * scale + offsetY)
                }
                canvas.drawPath(path, paint)
            }
        }

        val baos = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, baos)
        EncodedSignaturePng(
            pngBytes = baos.toByteArray(),
            widthPx = outW,
            heightPx = outH
        )
    } catch (_: Exception) {
        null
    } finally {
        bitmap.recycle()
    }
}
