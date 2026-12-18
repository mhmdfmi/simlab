package com.example.ui.components.documents

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.documents.LabDocument
import com.example.data.repository.documents.DocumentRepository
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.util.DocumentUriTransferHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import com.example.ui.components.shared.SecureScreenEffect

private enum class PreviewFormat {
    PDF,
    IMAGE,
    TEXT,
    UNSUPPORTED
}

private fun detectPreviewFormat(doc: LabDocument): PreviewFormat {
    val ext = doc.fileExtension.lowercase()
    val mime = doc.mimeType.lowercase()
    return when {
        ext == "pdf" || mime == "application/pdf" -> PreviewFormat.PDF
        ext in setOf("jpg", "jpeg", "png", "webp", "bmp", "gif") || mime.startsWith("image/") -> PreviewFormat.IMAGE
        ext in setOf("txt", "csv", "json", "xml", "log", "md") || mime.startsWith("text/") -> PreviewFormat.TEXT
        else -> PreviewFormat.UNSUPPORTED
    }
}

private class SafePdfRendererHolder(
    private val fileDescriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    val pageCount: Int = renderer.pageCount
    private val mutex = Mutex()
    @Volatile
    private var closed = false

    suspend fun renderPage(pageIndex: Int, targetMaxWidthPx: Int = 1080): Bitmap? = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (closed || pageIndex < 0 || pageIndex >= renderer.pageCount) return@withLock null
            renderer.openPage(pageIndex).use { page ->
                val rawWidth = page.width.coerceAtLeast(1)
                val rawHeight = page.height.coerceAtLeast(1)
                val scale = if (rawWidth > targetMaxWidthPx) {
                    targetMaxWidthPx.toFloat() / rawWidth.toFloat()
                } else {
                    (targetMaxWidthPx.toFloat() / rawWidth.toFloat()).coerceAtMost(2.0f)
                }
                val bmpW = (rawWidth * scale).toInt().coerceIn(64, targetMaxWidthPx)
                val bmpH = (rawHeight * scale).toInt().coerceIn(64, 2400)
                val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(AndroidColor.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmap
            }
        }
    }

    suspend fun closeSafely() {
        mutex.withLock {
            if (!closed) {
                closed = true
                runCatching { renderer.close() }
                runCatching { fileDescriptor.close() }
            }
        }
    }

    fun closeBlockingFallback() {
        if (!closed) {
            closed = true
            runCatching { renderer.close() }
            runCatching { fileDescriptor.close() }
        }
    }
}

private fun decodeSampledImage(file: File, maxDimPx: Int = 1280): Bitmap? {
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
    val rawW = boundsOpts.outWidth
    val rawH = boundsOpts.outHeight
    if (rawW <= 0 || rawH <= 0) return null
    var sampleSize = 1
    while ((rawW / sampleSize) > maxDimPx || (rawH / sampleSize) > maxDimPx) {
        sampleSize *= 2
    }
    val decodeOpts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(file.absolutePath, decodeOpts)
}

@Composable
fun DocumentPreviewDialog(
    doc: LabDocument,
    allowExport: Boolean,
    documentRepository: DocumentRepository,
    isDownloading: Boolean = false,
    onDownload: (LabDocument) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val format = remember(doc.id, doc.fileName, doc.mimeType) { detectPreviewFormat(doc) }

    SecureScreenEffect(enabled = true)

    var isLoadingFile by remember(doc.id) { mutableStateOf(true) }
    var loadError by remember(doc.id) { mutableStateOf<String?>(null) }
    var previewFile by remember(doc.id) { mutableStateOf<File?>(null) }
    var pdfHolder by remember(doc.id) { mutableStateOf<SafePdfRendererHolder?>(null) }
    var imageBitmap by remember(doc.id) { mutableStateOf<Bitmap?>(null) }
    var textSnippet by remember(doc.id) { mutableStateOf<String?>(null) }

    LaunchedEffect(doc.id) {
        isLoadingFile = true
        loadError = null
        pdfHolder?.closeSafely()
        pdfHolder = null
        imageBitmap?.recycle()
        imageBitmap = null
        textSnippet = null
        previewFile?.let { DocumentUriTransferHelper.cleanupTempFile(it) }
        previewFile = null

        val result = DocumentUriTransferHelper.downloadDocumentToPreviewFile(context, documentRepository, doc)
        if (result.isFailure) {
            isLoadingFile = false
            loadError = result.exceptionOrNull()?.message
                ?: SimlabStrings.pick(lang, "Gagal mengunduh pratinjau dokumen.", "Failed to load document preview.")
            return@LaunchedEffect
        }

        val file = result.getOrThrow()
        previewFile = file

        try {
            when (format) {
                PreviewFormat.PDF -> {
                    val holder = withContext(Dispatchers.IO) {
                        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                        val renderer = PdfRenderer(pfd)
                        SafePdfRendererHolder(pfd, renderer)
                    }
                    pdfHolder = holder
                }
                PreviewFormat.IMAGE -> {
                    val bmp = withContext(Dispatchers.IO) { decodeSampledImage(file) }
                    if (bmp == null) {
                        loadError = SimlabStrings.pick(lang, "Gambar tidak dapat didekode.", "Unable to decode image.")
                    } else {
                        imageBitmap = bmp
                    }
                }
                PreviewFormat.TEXT -> {
                    val content = withContext(Dispatchers.IO) {
                        val bytes = file.inputStream().use { input ->
                            val buf = ByteArray(32 * 1024)
                            val read = input.read(buf)
                            if (read <= 0) ByteArray(0) else buf.copyOf(read)
                        }
                        val decoded = String(bytes, StandardCharsets.UTF_8)
                        if (file.length() > 32 * 1024) {
                            decoded + "\n\n... (" + SimlabStrings.pick(lang, "terpotong pada 32 KB pratinjau", "truncated at 32 KB preview") + ")"
                        } else {
                            decoded
                        }
                    }
                    textSnippet = content
                }
                PreviewFormat.UNSUPPORTED -> Unit
            }
        } catch (t: Throwable) {
            loadError = SimlabStrings.localizeMessage(
                t.message,
                lang,
                "Berkas tidak dapat dibuka di pratinjau internal.",
                "File cannot be opened in internal preview."
            )
        } finally {
            isLoadingFile = false
        }
    }

    DisposableEffect(doc.id) {
        onDispose {
            pdfHolder?.closeBlockingFallback()
            pdfHolder = null
            imageBitmap?.recycle()
            imageBitmap = null
            DocumentUriTransferHelper.cleanupTempFile(previewFile)
            previewFile = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(min = 320.dp, max = 720.dp)
                .testTag("dialog_document_preview"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${doc.fileName} • ${doc.fileSize}" + if (!allowExport) {
                                " • " + SimlabStrings.pick(lang, "Ekspor dibatasi", "Export restricted")
                            } else "",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(40.dp)) {
                        Icon(Icons.Default.Close, contentDescription = SimlabStrings.close(lang))
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .heightIn(min = 240.dp, max = 560.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoadingFile -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                CircularProgressIndicator(color = TealDark, modifier = Modifier.size(28.dp))
                                Text(
                                    text = SimlabStrings.pick(lang, "Memuat pratinjau dokumen...", "Loading document preview..."),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        loadError != null -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(32.dp))
                                Text(
                                    text = SimlabStrings.localizeMessage(loadError, lang),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        format == PreviewFormat.PDF && pdfHolder != null -> {
                            val holder = pdfHolder!!
                            Column(modifier = Modifier.fillMaxSize()) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Pratinjau PDF terproteksi (${holder.pageCount} halaman)",
                                        "Protected PDF preview (${holder.pageCount} pages)"
                                    ),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TealDark,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                        .padding(horizontal = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(
                                        count = holder.pageCount,
                                        key = { pageIdx -> "${doc.id}_page_$pageIdx" }
                                    ) { pageIdx ->
                                        PdfPagePreviewItem(holder = holder, pageIndex = pageIdx)
                                    }
                                }
                            }
                        }
                        format == PreviewFormat.IMAGE && imageBitmap != null -> {
                            val bmp = imageBitmap!!
                            val imgBitmap = remember(bmp) { bmp.asImageBitmap() }
                            Image(
                                bitmap = imgBitmap,
                                contentDescription = doc.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(8.dp)
                            )
                        }
                        format == PreviewFormat.TEXT && textSnippet != null -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = textSnippet!!,
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        else -> {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(24.dp)
                            ) {
                                Icon(
                                    imageVector = if (allowExport) Icons.Default.Description else Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = TealDark,
                                    modifier = Modifier.size(36.dp)
                                )
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Format .${doc.fileExtension.uppercase().ifBlank { "FILE" }} belum mendukung pratinjau langsung.",
                                        ".${doc.fileExtension.uppercase().ifBlank { "FILE" }} format does not support in-app preview."
                                    ),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (!allowExport) {
                                    Text(
                                        text = SimlabStrings.pick(
                                            lang,
                                            "Folder ini membatasi unduh/ekspor ke aplikasi lain.",
                                            "This folder restricts downloads/exports to external apps."
                                        ),
                                        fontSize = 11.5.sp,
                                        color = Color(0xFFB45309)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(SimlabStrings.close(lang))
                    }
                    if (allowExport) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            enabled = !isDownloading,
                            onClick = { onDownload(doc) },
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            modifier = Modifier.testTag("btn_preview_download_${doc.id}")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(SimlabStrings.pick(lang, "Unduh / Bagikan", "Download / Share"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPagePreviewItem(
    holder: SafePdfRendererHolder,
    pageIndex: Int
) {
    val lang = LocalAppLanguage.current
    val renderedBitmap by produceState<Bitmap?>(initialValue = null, holder, pageIndex) {
        value = holder.renderPage(pageIndex)
    }
    DisposableEffect(renderedBitmap) {
        val current = renderedBitmap
        onDispose {
            if (current != null && !current.isRecycled) {
                current.recycle()
            }
        }
    }

    val bmp = renderedBitmap
    if (bmp == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = TealDark)
        }
    } else {
        val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
        val ratio = (bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)).coerceIn(0.4f, 2.5f)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color.White)
        ) {
            Image(
                bitmap = imageBitmap,
                contentDescription = SimlabStrings.pick(lang, "Halaman ${pageIndex + 1}", "Page ${pageIndex + 1}"),
                contentScale = ContentScale.FillWidth,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
            )
            Text(
                text = SimlabStrings.pick(lang, "Halaman ${pageIndex + 1}", "Page ${pageIndex + 1}"),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
