package com.example.ui.components.documents.viewer

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.documents.NormalizedPoint
import com.example.domain.documents.PdfAnnotationDocument
import com.example.domain.documents.PdfPageAnnotation
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

enum class PdfAnnotateTool {
    PEN, HIGHLIGHTER, TEXT_NOTE, ERASER
}

/**
 * Thread-safe `PdfRenderer` wrapper backed by a heap-aware `LruCache` so multi-page PDFs
 * stay smooth when scrolling/paging without triggering `OutOfMemoryError`.
 */
class ManagedPdfRenderer(
    private val fileDescriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer
) {
    val pageCount: Int = renderer.pageCount
    private val mutex = Mutex()

    @Volatile
    private var closed = false

    private val cacheSizeKb: Int = run {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemKb / 10).coerceIn(4 * 1024, 32 * 1024)
    }

    private val bitmapCache = object : LruCache<Int, Bitmap>(cacheSizeKb) {
        override fun sizeOf(key: Int, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun renderPage(pageIndex: Int, targetMaxWidthPx: Int = 1440): Bitmap? = withContext(Dispatchers.IO) {
        if (closed || pageIndex !in 0 until pageCount) return@withContext null
        val cached = synchronized(bitmapCache) { bitmapCache.get(pageIndex) }
        if (cached != null && !cached.isRecycled) return@withContext cached

        mutex.withLock {
            if (closed || pageIndex !in 0 until renderer.pageCount) return@withLock null
            val rechecked = synchronized(bitmapCache) { bitmapCache.get(pageIndex) }
            if (rechecked != null && !rechecked.isRecycled) return@withLock rechecked

            renderer.openPage(pageIndex).use { page ->
                val rawW = page.width.coerceAtLeast(1)
                val rawH = page.height.coerceAtLeast(1)
                val scale = (targetMaxWidthPx.toFloat() / rawW.toFloat()).coerceIn(0.6f, 2.2f)
                val bmpW = (rawW * scale).toInt().coerceIn(64, targetMaxWidthPx)
                val bmpH = (rawH * scale).toInt().coerceIn(64, 2400)
                val bmp = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                bmp.eraseColor(AndroidColor.WHITE)
                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                synchronized(bitmapCache) { bitmapCache.put(pageIndex, bmp) }
                bmp
            }
        }
    }

    suspend fun closeSafely() {
        mutex.withLock {
            if (!closed) {
                closed = true
                synchronized(bitmapCache) { bitmapCache.evictAll() }
                runCatching { renderer.close() }
                runCatching { fileDescriptor.close() }
            }
        }
    }

    fun closeBlockingFallback() {
        if (!closed) {
            closed = true
            synchronized(bitmapCache) { bitmapCache.evictAll() }
            runCatching { renderer.close() }
            runCatching { fileDescriptor.close() }
        }
    }

    companion object {
        suspend fun open(file: File): ManagedPdfRenderer = withContext(Dispatchers.IO) {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            ManagedPdfRenderer(pfd, renderer)
        }
    }
}

private val PdfInkSwatches = listOf(
    0xFFDC2626.toInt() to "Merah",
    0xFF0F766E.toInt() to "Teal",
    0xFF2563EB.toInt() to "Biru",
    0xFFFACC15.toInt() to "Kuning",
    0xFF111827.toInt() to "Hitam"
)

internal fun readingModeColorFilter(mode: DocumentReadingMode): ColorFilter? = when (mode) {
    DocumentReadingMode.NORMAL -> null
    DocumentReadingMode.SEPIA -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                0.96f, 0.04f, 0.00f, 0f, 12f,
                0.02f, 0.90f, 0.02f, 0f, 6f,
                0.00f, 0.06f, 0.72f, 0f, -6f,
                0f,    0f,    0f,    1f, 0f
            )
        )
    )
    DocumentReadingMode.DARK -> ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                -0.84f, 0f,     0f,     0f, 224f,
                0f,    -0.84f,  0f,     0f, 224f,
                0f,     0f,    -0.82f,  0f, 228f,
                0f,     0f,     0f,     1f, 0f
            )
        )
    )
}

@Composable
fun PdfViewerAnnotator(
    pdfHolder: ManagedPdfRenderer,
    annotations: PdfAnnotationDocument,
    isAnnotateMode: Boolean,
    onAnnotationsChange: (PdfAnnotationDocument) -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: DocumentLayoutMode = DocumentLayoutMode.CONTINUOUS_VERTICAL,
    readingMode: DocumentReadingMode = DocumentReadingMode.NORMAL,
    zoomController: DocumentZoomController = rememberDocumentZoomController(),
    onPageInfoChanged: ((currentPage: Int, totalPages: Int) -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    var activeTool by remember { mutableStateOf(PdfAnnotateTool.PEN) }
    var activeColorArgb by remember { mutableIntStateOf(PdfInkSwatches.first().first) }
    var strokeThicknessRatio by remember { mutableStateOf(0.005f) }
    var activePageIdx by remember { mutableIntStateOf(0) }
    var pendingTextNoteTarget by remember { mutableStateOf<Triple<Int, Float, Float>?>(null) }
    var pendingNoteText by remember { mutableStateOf("") }

    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(initialPage = activePageIdx.coerceIn(0, (pdfHolder.pageCount - 1).coerceAtLeast(0))) {
        pdfHolder.pageCount
    }

    val visibleVerticalPage by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex.coerceIn(0, (pdfHolder.pageCount - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(layoutMode, visibleVerticalPage, pagerState.currentPage, pdfHolder.pageCount) {
        val reported = if (layoutMode == DocumentLayoutMode.HORIZONTAL_PAGER) {
            pagerState.currentPage
        } else {
            visibleVerticalPage
        }
        activePageIdx = reported
        onPageInfoChanged?.invoke(reported, pdfHolder.pageCount)
    }

    val canvasBg = when (readingMode) {
        DocumentReadingMode.DARK -> MaterialTheme.colorScheme.surfaceContainerLowest
        DocumentReadingMode.SEPIA -> MaterialTheme.colorScheme.surfaceContainer
        DocumentReadingMode.NORMAL -> MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val colorFilter = remember(readingMode) { readingModeColorFilter(readingMode) }

    Column(modifier = modifier.fillMaxSize()) {
        ZoomableDocumentContainer(
            controller = zoomController,
            lockSingleFingerGestures = isAnnotateMode,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(canvasBg)
        ) { currentScale ->
            val enableScroll = currentScale <= 1.01f && !isAnnotateMode
            if (layoutMode == DocumentLayoutMode.HORIZONTAL_PAGER) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = enableScroll,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("pdf_pages_pager")
                ) { pageIdx ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        PdfPageSurfaceItem(
                            pdfHolder = pdfHolder,
                            pageIndex = pageIdx,
                            annotations = annotations.annotationsForPage(pageIdx),
                            isAnnotateMode = isAnnotateMode,
                            activeTool = activeTool,
                            activeColorArgb = activeColorArgb,
                            strokeThicknessRatio = if (activeTool == PdfAnnotateTool.HIGHLIGHTER) {
                                strokeThicknessRatio * 4.5f
                            } else {
                                strokeThicknessRatio
                            },
                            colorFilter = colorFilter,
                            onStrokeFinished = { stroke ->
                                activePageIdx = pageIdx
                                onAnnotationsChange(annotations.addAnnotation(stroke))
                            },
                            onEraseAt = { xRatio, yRatio ->
                                activePageIdx = pageIdx
                                val updated = annotations.eraseNear(pageIdx, xRatio, yRatio)
                                if (updated != annotations) onAnnotationsChange(updated)
                            },
                            onTextTap = { xRatio, yRatio ->
                                activePageIdx = pageIdx
                                pendingNoteText = ""
                                pendingTextNoteTarget = Triple(pageIdx, xRatio, yRatio)
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = enableScroll,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("pdf_pages_list")
                ) {
                    items(
                        count = pdfHolder.pageCount,
                        key = { idx -> "pdf_page_$idx" }
                    ) { pageIdx ->
                        PdfPageSurfaceItem(
                            pdfHolder = pdfHolder,
                            pageIndex = pageIdx,
                            annotations = annotations.annotationsForPage(pageIdx),
                            isAnnotateMode = isAnnotateMode,
                            activeTool = activeTool,
                            activeColorArgb = activeColorArgb,
                            strokeThicknessRatio = if (activeTool == PdfAnnotateTool.HIGHLIGHTER) {
                                strokeThicknessRatio * 4.5f
                            } else {
                                strokeThicknessRatio
                            },
                            colorFilter = colorFilter,
                            onStrokeFinished = { stroke ->
                                activePageIdx = pageIdx
                                onAnnotationsChange(annotations.addAnnotation(stroke))
                            },
                            onEraseAt = { xRatio, yRatio ->
                                activePageIdx = pageIdx
                                val updated = annotations.eraseNear(pageIdx, xRatio, yRatio)
                                if (updated != annotations) onAnnotationsChange(updated)
                            },
                            onTextTap = { xRatio, yRatio ->
                                activePageIdx = pageIdx
                                pendingNoteText = ""
                                pendingTextNoteTarget = Triple(pageIdx, xRatio, yRatio)
                            }
                        )
                    }
                }
            }
        }

        // Contextual Bottom Annotation Toolbar (WPS style)
        if (isAnnotateMode) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("pdf_contextual_toolbar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = activeTool == PdfAnnotateTool.PEN,
                            onClick = { activeTool = PdfAnnotateTool.PEN },
                            leadingIcon = { Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(SimlabStrings.pick(lang, "Pena", "Pen"), fontSize = 11.5.sp) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_pdf_tool_pen")
                        )
                        FilterChip(
                            selected = activeTool == PdfAnnotateTool.HIGHLIGHTER,
                            onClick = {
                                activeTool = PdfAnnotateTool.HIGHLIGHTER
                                if (activeColorArgb == 0xFF111827.toInt()) {
                                    activeColorArgb = 0xFFFACC15.toInt()
                                }
                            },
                            leadingIcon = { Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(SimlabStrings.pick(lang, "Stabilo", "Highlight"), fontSize = 11.5.sp) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_pdf_tool_highlighter")
                        )
                        FilterChip(
                            selected = activeTool == PdfAnnotateTool.ERASER,
                            onClick = { activeTool = PdfAnnotateTool.ERASER },
                            leadingIcon = { Icon(Icons.Default.AutoFixNormal, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(SimlabStrings.pick(lang, "Hapus", "Eraser"), fontSize = 11.5.sp) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_pdf_tool_eraser")
                        )
                        FilterChip(
                            selected = activeTool == PdfAnnotateTool.TEXT_NOTE,
                            onClick = { activeTool = PdfAnnotateTool.TEXT_NOTE },
                            leadingIcon = { Icon(Icons.Default.TextFields, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(SimlabStrings.pick(lang, "Catatan", "Note"), fontSize = 11.5.sp) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_pdf_tool_note")
                        )
                        Spacer(Modifier.width(4.dp))
                        IconButton(
                            enabled = annotations.canUndo(activePageIdx),
                            onClick = { onAnnotationsChange(annotations.undo(activePageIdx)) },
                            modifier = Modifier.testTag("btn_pdf_undo")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = SimlabStrings.pick(lang, "Urungkan", "Undo"))
                        }
                        IconButton(
                            enabled = annotations.canRedo(activePageIdx),
                            onClick = { onAnnotationsChange(annotations.redo(activePageIdx)) },
                            modifier = Modifier.testTag("btn_pdf_redo")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = SimlabStrings.pick(lang, "Ulangi", "Redo"))
                        }
                        IconButton(
                            enabled = annotations.annotationsForPage(activePageIdx).isNotEmpty(),
                            onClick = { onAnnotationsChange(annotations.clearPage(activePageIdx)) },
                            modifier = Modifier.testTag("btn_pdf_clear_page")
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = SimlabStrings.pick(lang, "Hapus semua coretan halaman ini", "Clear all annotations on this page"),
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    if (activeTool != PdfAnnotateTool.ERASER) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PdfInkSwatches.forEach { (argb, label) ->
                                val selected = activeColorArgb == argb
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(
                                            width = if (selected) 3.dp else 1.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .semantics { contentDescription = SimlabStrings.pick(lang, "Warna tinta $label", "Ink color $label") }
                                        .clickable { activeColorArgb = argb }
                                )
                            }
                            if (activeTool == PdfAnnotateTool.PEN || activeTool == PdfAnnotateTool.HIGHLIGHTER) {
                                Spacer(Modifier.width(8.dp))
                                listOf(
                                    0.003f to SimlabStrings.pick(lang, "Tipis", "Thin"),
                                    0.005f to SimlabStrings.pick(lang, "Sedang", "Med"),
                                    0.009f to SimlabStrings.pick(lang, "Tebal", "Bold")
                                ).forEach { (ratio, label) ->
                                    FilterChip(
                                        selected = strokeThicknessRatio == ratio,
                                        onClick = { strokeThicknessRatio = ratio },
                                        label = { Text(label, fontSize = 11.sp) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    pendingTextNoteTarget?.let { (pageIdx, xRatio, yRatio) ->
        AlertDialog(
            onDismissRequest = { pendingTextNoteTarget = null },
            title = { Text(SimlabStrings.pick(lang, "Tambah Catatan di Halaman ${pageIdx + 1}", "Add Note on Page ${pageIdx + 1}")) },
            text = {
                OutlinedTextField(
                    value = pendingNoteText,
                    onValueChange = { pendingNoteText = it },
                    label = { Text(SimlabStrings.pick(lang, "Isi catatan", "Note text")) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_pdf_text_note")
                )
            },
            confirmButton = {
                Button(
                    enabled = pendingNoteText.isNotBlank(),
                    onClick = {
                        onAnnotationsChange(
                            annotations.addAnnotation(
                                PdfPageAnnotation.TextNote(
                                    pageIndex = pageIdx,
                                    colorArgb = activeColorArgb,
                                    xRatio = xRatio,
                                    yRatio = yRatio,
                                    text = pendingNoteText.trim()
                                )
                            )
                        )
                        pendingTextNoteTarget = null
                    }
                ) { Text(SimlabStrings.pick(lang, "Tempel", "Place")) }
            },
            dismissButton = {
                TextButton(onClick = { pendingTextNoteTarget = null }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }
}

@Composable
private fun PdfPageSurfaceItem(
    pdfHolder: ManagedPdfRenderer,
    pageIndex: Int,
    annotations: List<PdfPageAnnotation>,
    isAnnotateMode: Boolean,
    activeTool: PdfAnnotateTool,
    activeColorArgb: Int,
    strokeThicknessRatio: Float,
    colorFilter: ColorFilter?,
    onStrokeFinished: (PdfPageAnnotation.Stroke) -> Unit,
    onEraseAt: (Float, Float) -> Unit,
    onTextTap: (Float, Float) -> Unit
) {
    val lang = LocalAppLanguage.current
    val renderedBitmap by produceState<Bitmap?>(initialValue = null, pdfHolder, pageIndex) {
        value = pdfHolder.renderPage(pageIndex)
    }
    val livePoints = remember { mutableStateListOf<NormalizedPoint>() }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(3.dp, RoundedCornerShape(4.dp))
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
    ) {
        val bmp = renderedBitmap
        if (bmp == null || bmp.isRecycled) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        } else {
            val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
            val ratio = (bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)).coerceIn(0.4f, 2.5f)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(ratio)
                    .then(
                        if (isAnnotateMode) {
                            Modifier.pointerInput(pageIndex, activeTool, activeColorArgb, strokeThicknessRatio) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    when (activeTool) {
                                        PdfAnnotateTool.TEXT_NOTE -> {
                                            var multiTouch = false
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                if (event.changes.count { it.pressed } >= 2) multiTouch = true
                                                if (event.changes.none { it.pressed }) break
                                            }
                                            if (!multiTouch) {
                                                onTextTap(
                                                    (down.position.x / w).coerceIn(0f, 0.95f),
                                                    (down.position.y / h).coerceIn(0f, 0.95f)
                                                )
                                            }
                                        }
                                        PdfAnnotateTool.ERASER -> {
                                            var multiTouch = false
                                            onEraseAt((down.position.x / w).coerceIn(0f, 1f), (down.position.y / h).coerceIn(0f, 1f))
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val pressed = event.changes.count { it.pressed }
                                                if (pressed >= 2) {
                                                    multiTouch = true
                                                    break
                                                }
                                                if (pressed == 0) break
                                                if (!multiTouch) {
                                                    val ch = event.changes.firstOrNull { it.pressed } ?: break
                                                    onEraseAt((ch.position.x / w).coerceIn(0f, 1f), (ch.position.y / h).coerceIn(0f, 1f))
                                                    ch.consume()
                                                }
                                            }
                                        }
                                        PdfAnnotateTool.PEN,
                                        PdfAnnotateTool.HIGHLIGHTER -> {
                                            livePoints.clear()
                                            livePoints += NormalizedPoint(
                                                (down.position.x / w).coerceIn(0f, 1f),
                                                (down.position.y / h).coerceIn(0f, 1f)
                                            )
                                            var cancelledForPinch = false
                                            while (true) {
                                                val event = awaitPointerEvent()
                                                val pressed = event.changes.count { it.pressed }
                                                if (pressed >= 2) {
                                                    cancelledForPinch = true
                                                    livePoints.clear()
                                                    break
                                                }
                                                if (pressed == 0) break
                                                val ch = event.changes.firstOrNull { it.pressed } ?: break
                                                livePoints += NormalizedPoint(
                                                    (ch.position.x / w).coerceIn(0f, 1f),
                                                    (ch.position.y / h).coerceIn(0f, 1f)
                                                )
                                                ch.consume()
                                            }
                                            if (!cancelledForPinch && livePoints.size >= 2) {
                                                onStrokeFinished(
                                                    PdfPageAnnotation.Stroke(
                                                        pageIndex = pageIndex,
                                                        colorArgb = activeColorArgb,
                                                        points = livePoints.toList(),
                                                        widthRatio = strokeThicknessRatio,
                                                        isHighlighter = activeTool == PdfAnnotateTool.HIGHLIGHTER
                                                    )
                                                )
                                            }
                                            livePoints.clear()
                                        }
                                    }
                                }
                            }
                        } else Modifier
                    )
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = SimlabStrings.pick(lang, "Halaman ${pageIndex + 1}", "Page ${pageIndex + 1}"),
                    contentScale = ContentScale.FillBounds,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxSize()
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    annotations.forEach { ann ->
                        if (ann is PdfPageAnnotation.Stroke && ann.points.size >= 2) {
                            val path = Path().apply {
                                moveTo(ann.points.first().x * size.width, ann.points.first().y * size.height)
                                for (i in 1 until ann.points.size) {
                                    lineTo(ann.points[i].x * size.width, ann.points[i].y * size.height)
                                }
                            }
                            drawPath(
                                path = path,
                                color = Color(ann.colorArgb).copy(alpha = if (ann.isHighlighter) 0.38f else 1f),
                                style = Stroke(
                                    width = (ann.widthRatio * size.width).coerceAtLeast(2f),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }
                    }
                    if (livePoints.size >= 2) {
                        val livePath = Path().apply {
                            moveTo(livePoints.first().x * size.width, livePoints.first().y * size.height)
                            for (i in 1 until livePoints.size) {
                                lineTo(livePoints[i].x * size.width, livePoints[i].y * size.height)
                            }
                        }
                        drawPath(
                            path = livePath,
                            color = Color(activeColorArgb).copy(
                                alpha = if (activeTool == PdfAnnotateTool.HIGHLIGHTER) 0.38f else 1f
                            ),
                            style = Stroke(
                                width = (strokeThicknessRatio * size.width).coerceAtLeast(2f),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
                val containerW = constraints.maxWidth.toFloat()
                val containerH = constraints.maxHeight.toFloat()
                annotations.filterIsInstance<PdfPageAnnotation.TextNote>().forEach { note ->
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    x = (note.xRatio * containerW).roundToInt(),
                                    y = (note.yRatio * containerH).roundToInt()
                                )
                            }
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f))
                            .border(1.dp, Color(note.colorArgb), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = note.text,
                            color = Color(note.colorArgb),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
