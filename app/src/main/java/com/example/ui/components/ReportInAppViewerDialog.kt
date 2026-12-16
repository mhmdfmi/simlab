package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.report.CellAlign
import com.example.report.CellParagraph
import com.example.report.DocxExtractedPreview
import com.example.report.DocxFallbackNode
import com.example.report.DocxXmlExtractor
import com.example.report.InstalledDocumentViewer
import com.example.report.Orientation
import com.example.report.ReportBlock
import com.example.report.ReportCell
import com.example.report.ReportDocument
import com.example.report.ReportFormat
import com.example.report.ReportPalette
import com.example.report.RowStyle
import com.example.report.SignerMode
import com.example.report.TableRow
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

private val PaperBackground = Color(0xFFFFFFFF)
private val PaperBorder = Color(0xFFCBD5E1)
private val TableGridBorder = Color(0xFF94A3B8)
private val ViewerCanvasBackdrop = Color(0xFFE2E8F0)

@Composable
fun ReportInAppViewerDialog(
    file: File,
    format: ReportFormat,
    docNo: String,
    document: ReportDocument?,
    externalViewers: List<InstalledDocumentViewer>,
    onShare: () -> Unit,
    onOpenExternal: (InstalledDocumentViewer?) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    var zoom by remember(file.absolutePath) { mutableFloatStateOf(1f) }
    var showExternalMenu by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose { showExternalMenu = false }
    }

    Dialog(
        onDismissRequest = {
            showExternalMenu = false
            onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dialog_inapp_report_viewer"),
            color = ViewerCanvasBackdrop
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top App Bar
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    showExternalMenu = false
                                    onDismiss()
                                },
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("btn_inapp_viewer_close")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = SimlabStrings.close(lang)
                                )
                            }

                            Icon(
                                imageVector = if (format == ReportFormat.PDF) Icons.Default.PictureAsPdf else Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = docNo.ifBlank { file.name },
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    SimlabStatusBadge(
                                        text = if (format == ReportFormat.PDF) "PDF" else "DOCX",
                                        variant = BadgeVariant.INFO,
                                        fontSize = 9.5.sp
                                    )
                                }
                                Text(
                                    text = "${file.name} • ${(file.length() / 1024L).coerceAtLeast(1)} KB",
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            IconButton(
                                enabled = zoom > 0.75f,
                                onClick = { zoom = (zoom - 0.25f).coerceAtLeast(0.75f) },
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("btn_inapp_viewer_zoom_out")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomOut,
                                    contentDescription = SimlabStrings.pick(lang, "Perkecil", "Zoom out")
                                )
                            }

                            Text(
                                text = "${(zoom * 100f).roundToInt()}%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { zoom = 1f }
                                    .padding(horizontal = 4.dp, vertical = 6.dp)
                            )

                            IconButton(
                                enabled = zoom < 2.5f,
                                onClick = { zoom = (zoom + 0.25f).coerceAtMost(2.5f) },
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("btn_inapp_viewer_zoom_in")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ZoomIn,
                                    contentDescription = SimlabStrings.pick(lang, "Perbesar", "Zoom in")
                                )
                            }

                            IconButton(
                                onClick = onShare,
                                modifier = Modifier
                                    .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                    .testTag("btn_inapp_viewer_share")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = SimlabStrings.pick(lang, "Bagikan", "Share")
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = {
                                        if (externalViewers.isEmpty()) {
                                            onOpenExternal(null)
                                        } else {
                                            showExternalMenu = true
                                        }
                                    },
                                    modifier = Modifier
                                        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("btn_inapp_viewer_external")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                        contentDescription = SimlabStrings.pick(
                                            lang,
                                            "Buka di Aplikasi Eksternal",
                                            "Open in External App"
                                        )
                                    )
                                }
                                DropdownMenu(
                                    expanded = showExternalMenu,
                                    onDismissRequest = { showExternalMenu = false }
                                ) {
                                    externalViewers.forEach { viewer ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(viewer.appLabel, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                                    Text(
                                                        viewer.packageName,
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            },
                                            onClick = {
                                                showExternalMenu = false
                                                coroutineScope.launch {
                                                    delay(90)
                                                    onOpenExternal(viewer)
                                                }
                                            }
                                        )
                                    }
                                    if (externalViewers.size > 1) {
                                        HorizontalDivider()
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    SimlabStrings.pick(lang, "Pilih lewat sistem...", "Choose via system..."),
                                                    fontSize = 12.5.sp
                                                )
                                            },
                                            onClick = {
                                                showExternalMenu = false
                                                coroutineScope.launch {
                                                    delay(90)
                                                    onOpenExternal(null)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        // Detected viewer status strip
                        val statusText = if (externalViewers.isEmpty()) {
                            SimlabStrings.pick(
                                lang,
                                "Pembaca Internal SIMLAB • Tidak ada aplikasi pembaca eksternal terdeteksi di perangkat",
                                "SIMLAB Built-in Reader • No external viewer app detected on device"
                            )
                        } else {
                            val names = externalViewers.take(2).joinToString(", ") { it.appLabel } +
                                if (externalViewers.size > 2) " +${externalViewers.size - 2}" else ""
                            SimlabStrings.pick(
                                lang,
                                "Pembaca Internal SIMLAB • ${externalViewers.size} aplikasi eksternal terdeteksi ($names)",
                                "SIMLAB Built-in Reader • ${externalViewers.size} external viewer app(s) detected ($names)"
                            )
                        }
                        Text(
                            text = statusText,
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                                .testTag("txt_inapp_viewer_status")
                        )
                    }
                }

                // Body
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    when (format) {
                        ReportFormat.PDF -> PdfInAppContent(file = file, zoom = zoom)
                        ReportFormat.DOCX -> DocxInAppContent(file = file, document = document, zoom = zoom)
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfInAppContent(file: File, zoom: Float) {
    val lang = LocalAppLanguage.current
    var pdfPages by remember(file.absolutePath) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var isLoading by remember(file.absolutePath) { mutableStateOf(true) }
    var loadError by remember(file.absolutePath) { mutableStateOf<String?>(null) }

    DisposableEffect(file.absolutePath) {
        onDispose {
            val stale = pdfPages
            pdfPages = emptyList()
            stale.forEach { bmp ->
                runCatching { if (!bmp.isRecycled) bmp.recycle() }
            }
        }
    }

    LaunchedEffect(file.absolutePath) {
        isLoading = true
        loadError = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                if (!file.exists()) error("File PDF tidak ditemukan.")
                val rendered = mutableListOf<Bitmap>()
                var pfd: ParcelFileDescriptor? = null
                var renderer: PdfRenderer? = null
                try {
                    pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                    renderer = PdfRenderer(pfd)
                    val total = renderer.pageCount
                    for (i in 0 until total) {
                        val page = renderer.openPage(i)
                        try {
                            val isLand = page.width > page.height
                            val targetW = if (isLand) {
                                if (total > 25) 1150 else 1400
                            } else {
                                if (total > 25) 850 else 1080
                            }
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW)
                                .roundToInt()
                                .coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            rendered += bmp
                        } finally {
                            page.close()
                        }
                    }
                    rendered
                } finally {
                    runCatching { renderer?.close() }
                    runCatching { pfd?.close() }
                }
            }
        }
        result.fold(
            onSuccess = { bitmaps ->
                pdfPages = bitmaps
                isLoading = false
            },
            onFailure = { err ->
                loadError = err.message ?: "Gagal memuat file PDF."
                isLoading = false
            }
        )
    }

    when {
        isLoading -> {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator()
                    Text(
                        text = SimlabStrings.pick(lang, "Merender halaman PDF...", "Rendering PDF pages..."),
                        fontSize = 12.5.sp,
                        color = Color(0xFF334155)
                    )
                }
            }
        }
        loadError != null -> {
            ViewerErrorState(message = loadError.orEmpty())
        }
        pdfPages.isEmpty() -> {
            ViewerErrorState(
                message = SimlabStrings.pick(lang, "Dokumen PDF tidak memiliki halaman.", "PDF document has no pages.")
            )
        }
        else -> {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val basePageWidth = (maxWidth - 24.dp).coerceAtLeast(260.dp)
                val targetWidth = basePageWidth * zoom
                val hScroll = rememberScrollState()
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .horizontalScroll(hScroll)
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    itemsIndexed(pdfPages) { index, bmp ->
                        val ratio = (bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()).coerceAtLeast(0.2f)
                        Column(
                            modifier = Modifier.width(targetWidth),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(ratio)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(PaperBackground)
                                    .border(1.dp, PaperBorder, RoundedCornerShape(4.dp))
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = SimlabStrings.pick(
                                        lang,
                                        "Halaman ${index + 1} dari ${pdfPages.size}",
                                        "Page ${index + 1} of ${pdfPages.size}"
                                    ),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Halaman ${index + 1} dari ${pdfPages.size}",
                                    "Page ${index + 1} of ${pdfPages.size}"
                                ),
                                fontSize = 11.sp,
                                color = Color(0xFF334155)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocxInAppContent(
    file: File,
    document: ReportDocument?,
    zoom: Float
) {
    val lang = LocalAppLanguage.current
    var fallbackPreview by remember(file.absolutePath) { mutableStateOf<DocxExtractedPreview?>(null) }
    var isLoadingFallback by remember(file.absolutePath) { mutableStateOf(document == null) }
    var fallbackError by remember(file.absolutePath) { mutableStateOf<String?>(null) }

    LaunchedEffect(file.absolutePath, document == null) {
        if (document != null) return@LaunchedEffect
        isLoadingFallback = true
        fallbackError = null
        val res = withContext(Dispatchers.IO) {
            runCatching { DocxXmlExtractor.extractPreview(file) }
        }
        res.fold(
            onSuccess = {
                fallbackPreview = it
                isLoadingFallback = false
            },
            onFailure = {
                fallbackError = it.message ?: "Gagal membaca isi file Word (.docx)."
                isLoadingFallback = false
            }
        )
    }

    if (document == null) {
        when {
            isLoadingFallback -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator()
                        Text(
                            text = SimlabStrings.pick(lang, "Membaca dokumen Word (.docx)...", "Reading Word (.docx) document..."),
                            fontSize = 12.5.sp,
                            color = Color(0xFF334155)
                        )
                    }
                }
            }
            fallbackError != null -> ViewerErrorState(message = fallbackError.orEmpty())
            else -> {
                val preview = fallbackPreview ?: DocxExtractedPreview()
                DocxFallbackPaperView(preview = preview, zoom = zoom)
            }
        }
        return
    }

    val decodedImages = remember(document.images) {
        buildMap<String, ImageBitmap> {
            document.images.forEach { (key, bytes) ->
                if (bytes.isNotEmpty()) {
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let { bmp ->
                        put(key, bmp.asImageBitmap())
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val baseSheetWidth = if (document.orientation == Orientation.LANDSCAPE) {
            maxOf(maxWidth - 24.dp, 540.dp)
        } else {
            (maxWidth - 24.dp).coerceAtLeast(320.dp)
        }
        val targetWidth = baseSheetWidth * zoom
        val hScroll = rememberScrollState()

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(hScroll)
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .width(targetWidth)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PaperBackground)
                        .border(1.dp, PaperBorder, RoundedCornerShape(4.dp))
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    document.blocks.forEach { block ->
                        when (block) {
                            is ReportBlock.KopBlock -> {
                                val logo = block.logoImageKey?.let { decodedImages[it] }
                                val rightLogo = block.rightLogoImageKey?.let { decodedImages[it] }
                                val hasAnyLogo = logo != null || rightLogo != null
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (hasAnyLogo) {
                                        Box(
                                            modifier = Modifier.size(46.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (logo != null) {
                                                Image(
                                                    bitmap = logo,
                                                    contentDescription = "Logo Sekolah",
                                                    modifier = Modifier.size(46.dp),
                                                    contentScale = ContentScale.Fit
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = block.schoolName,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Serif,
                                            color = Color(0xFF111111),
                                            textAlign = TextAlign.Center
                                        )
                                        if (block.unitLine.isNotBlank()) {
                                            Text(
                                                text = block.unitLine,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                fontFamily = FontFamily.Serif,
                                                color = Color(0xFF111111),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                        if (block.contactLine.isNotBlank()) {
                                            Text(
                                                text = block.contactLine,
                                                fontSize = 9.sp,
                                                fontFamily = FontFamily.Serif,
                                                color = Color(0xFF555555),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                    if (hasAnyLogo) {
                                        Box(
                                            modifier = Modifier.size(46.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (rightLogo != null) {
                                                Image(
                                                    bitmap = rightLogo,
                                                    contentDescription = "Logo Jurusan",
                                                    modifier = Modifier.size(46.dp),
                                                    contentScale = ContentScale.Fit
                                                )
                                            }
                                        }
                                    }
                                }
                                HorizontalDivider(thickness = 2.dp, color = Color(0xFF111111))
                                HorizontalDivider(thickness = 0.75.dp, color = Color(0xFF111111))
                            }

                            is ReportBlock.TitleBlock -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = block.title,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Serif,
                                        color = Color(0xFF111111),
                                        textAlign = TextAlign.Center
                                    )
                                    if (block.subtitle.isNotBlank()) {
                                        Text(
                                            text = block.subtitle,
                                            fontSize = 10.5.sp,
                                            fontFamily = FontFamily.Serif,
                                            color = Color(0xFF334155),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }

                            is ReportBlock.NoticeBlock -> {
                                Text(
                                    text = block.text,
                                    fontSize = 9.5.sp,
                                    fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal,
                                    fontFamily = FontFamily.Serif,
                                    color = Color(0xFF475569),
                                    textAlign = toTextAlign(block.align),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            is ReportBlock.InfoGridBlock -> {
                                val weights = normalizeWeights(block.colWidthsCm)
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(0.75.dp, TableGridBorder)
                                ) {
                                    block.rows.forEachIndexed { rIdx, infoRow ->
                                        if (rIdx > 0) HorizontalDivider(thickness = 0.5.dp, color = TableGridBorder)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                        ) {
                                            var colIdx = 0
                                            infoRow.items.forEach { item ->
                                                val labelW = weights.getOrElse(colIdx) { 0.15f }
                                                colIdx++
                                                val spanCount = item.valueColSpan.coerceAtLeast(1)
                                                val valW = (0 until spanCount).sumOf { off ->
                                                    weights.getOrElse(colIdx + off) { 0.25f }.toDouble()
                                                }.toFloat().coerceAtLeast(0.1f)
                                                colIdx += spanCount

                                                Box(
                                                    modifier = Modifier
                                                        .weight(labelW)
                                                        .fillMaxHeight()
                                                        .background(Color(0xFFF3F6FA))
                                                        .border(0.5.dp, TableGridBorder)
                                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = item.label,
                                                        fontSize = 9.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        fontFamily = FontFamily.Serif,
                                                        color = Color(0xFF111111)
                                                    )
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .weight(valW)
                                                        .fillMaxHeight()
                                                        .border(0.5.dp, TableGridBorder)
                                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                                ) {
                                                    Text(
                                                        text = item.value,
                                                        fontSize = 9.5.sp,
                                                        fontFamily = FontFamily.Serif,
                                                        color = Color(0xFF111111)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            is ReportBlock.SectionTitleBlock -> {
                                Text(
                                    text = block.text,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Serif,
                                    color = Color(0xFF111111),
                                    modifier = Modifier.padding(top = 4.dp)
                                )
                            }

                            is ReportBlock.TableBlock -> {
                                ReportTablePreview(block = block)
                            }

                            is ReportBlock.NoteBlock -> {
                                Text(
                                    text = buildAnnotatedString {
                                        if (block.boldPrefix.isNotBlank()) {
                                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                                append(block.boldPrefix)
                                            }
                                        }
                                        withStyle(
                                            SpanStyle(
                                                fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal
                                            )
                                        ) {
                                            append(block.text)
                                        }
                                    },
                                    fontSize = 9.sp,
                                    fontFamily = FontFamily.Serif,
                                    color = Color(0xFF334155)
                                )
                            }

                            is ReportBlock.SignatureBlock -> {
                                val cols = block.columns
                                val padLeftTwoCols = cols.size == 1 && block.singleColumnRightThird
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (padLeftTwoCols) {
                                        Spacer(modifier = Modifier.weight(2f))
                                    }
                                    cols.forEach { col ->
                                        val sigBitmap = col.signatureImageKey?.let { decodedImages[it] }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            horizontalAlignment = Alignment.Start
                                        ) {
                                            Text(
                                                text = col.dateLine.ifBlank { " " },
                                                fontSize = 9.5.sp,
                                                fontFamily = FontFamily.Serif,
                                                color = Color(0xFF111111)
                                            )
                                            if (col.preText.isNotBlank()) {
                                                Text(
                                                    text = col.preText,
                                                    fontSize = 9.5.sp,
                                                    fontFamily = FontFamily.Serif,
                                                    color = Color(0xFF111111)
                                                )
                                            }
                                            Text(
                                                text = col.roleTitle,
                                                fontSize = 9.5.sp,
                                                fontFamily = FontFamily.Serif,
                                                color = Color(0xFF111111)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(48.dp)
                                                    .padding(vertical = 4.dp),
                                                contentAlignment = Alignment.CenterStart
                                            ) {
                                                if (col.mode == SignerMode.DIGITAL && sigBitmap != null) {
                                                    Image(
                                                        bitmap = sigBitmap,
                                                        contentDescription = "TTD ${col.nameText}",
                                                        modifier = Modifier.fillMaxHeight(),
                                                        contentScale = ContentScale.Fit
                                                    )
                                                }
                                            }
                                            if (col.captionText.isNotBlank()) {
                                                Text(
                                                    text = col.captionText,
                                                    fontSize = 7.5.sp,
                                                    fontStyle = FontStyle.Italic,
                                                    fontFamily = FontFamily.Serif,
                                                    color = Color(0xFF64748B)
                                                )
                                            }
                                            Text(
                                                text = col.nameText,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                textDecoration = TextDecoration.Underline,
                                                fontFamily = FontFamily.Serif,
                                                color = Color(0xFF111111)
                                            )
                                            Text(
                                                text = col.nipText,
                                                fontSize = 8.5.sp,
                                                fontFamily = FontFamily.Serif,
                                                color = Color(0xFF334155)
                                            )
                                        }
                                    }
                                }
                            }

                            is ReportBlock.VerificationBlock -> {
                                val qrBitmap = block.qrImageKey?.let { decodedImages[it] }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(Color(0xFFF8FAFC))
                                        .border(0.75.dp, TableGridBorder, RoundedCornerShape(4.dp))
                                        .padding(8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (qrBitmap != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(56.dp)
                                                .background(Color.White)
                                                .border(0.5.dp, PaperBorder)
                                                .padding(2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Image(
                                                bitmap = qrBitmap,
                                                contentDescription = "QR Verifikasi ${block.verificationCode}",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Fit
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "VERIFIKASI KEASLIAN DOKUMEN RESMI",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Serif,
                                            color = Color(0xFF0F766E)
                                        )
                                        Text(
                                            text = "Kode Verifikasi: ${block.verificationCode}  •  No. Dokumen: ${block.docNo}",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            fontFamily = FontFamily.Serif,
                                            color = Color(0xFF111111)
                                        )
                                        Text(
                                            text = "Diterbitkan: ${block.issuedAtText}  •  Oleh: ${block.issuedByText}",
                                            fontSize = 8.sp,
                                            fontFamily = FontFamily.Serif,
                                            color = Color(0xFF475569)
                                        )
                                        Text(
                                            text = block.captionText,
                                            fontSize = 7.5.sp,
                                            fontStyle = FontStyle.Italic,
                                            fontFamily = FontFamily.Serif,
                                            color = Color(0xFF64748B)
                                        )
                                    }
                                }
                            }

                            is ReportBlock.SpacerBlock -> {
                                Spacer(modifier = Modifier.height((block.heightCm * 20f).coerceAtLeast(4f).dp))
                            }

                            ReportBlock.PageBreakBlock -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = PaperBorder)
                                    Text(
                                        text = SimlabStrings.pick(lang, "Pemisah Halaman", "Page Break"),
                                        fontSize = 9.5.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    HorizontalDivider(modifier = Modifier.weight(1f), color = PaperBorder)
                                }
                            }
                        }
                    }

                    if (document.footerLeft.isNotBlank()) {
                        HorizontalDivider(color = PaperBorder, modifier = Modifier.padding(top = 8.dp))
                        Text(
                            text = document.footerLeft,
                            fontSize = 8.5.sp,
                            fontFamily = FontFamily.Serif,
                            color = Color(0xFF64748B)
                        )
                    }
                }
            }
        }
    }
}

private data class HeaderPlacedCell(
    val rowIdx: Int,
    val colStart: Int,
    val rowSpan: Int,
    val colSpan: Int,
    val cell: ReportCell
)

@Composable
private fun ReportTablePreview(block: ReportBlock.TableBlock) {
    val numCols = block.colWidthsCm.size.coerceAtLeast(1)
    val weights = remember(block.colWidthsCm) { normalizeWeights(block.colWidthsCm) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .border(0.75.dp, TableGridBorder)
    ) {
        if (block.headerRows.isNotEmpty()) {
            HeaderGridLayout(
                headerRows = block.headerRows,
                numCols = numCols,
                weights = weights
            )
        }
        block.dataRows.forEach { dataRow ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
            ) {
                var colCursor = 0
                dataRow.cells.forEach { cell ->
                    if (colCursor >= numCols) return@forEach
                    val span = cell.colSpan.coerceIn(1, numCols - colCursor)
                    val w = (0 until span).sumOf { off ->
                        weights.getOrElse(colCursor + off) { 1f / numCols }.toDouble()
                    }.toFloat().coerceAtLeast(0.01f)
                    colCursor += span

                    ReportCellBox(
                        cell = cell,
                        rowStyle = dataRow.style,
                        modifier = Modifier
                            .weight(w)
                            .fillMaxHeight()
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderGridLayout(
    headerRows: List<TableRow>,
    numCols: Int,
    weights: List<Float>
) {
    val placed = remember(headerRows, numCols) {
        val nRows = headerRows.size
        val occupied = Array(nRows) { BooleanArray(numCols) }
        buildList {
            for (r in 0 until nRows) {
                var c = 0
                for (cell in headerRows[r].cells) {
                    while (c < numCols && occupied[r][c]) c++
                    if (c >= numCols) break
                    val rSpan = cell.rowSpan.coerceIn(1, nRows - r)
                    val cSpan = cell.colSpan.coerceIn(1, numCols - c)
                    for (rr in r until r + rSpan) {
                        for (cc in c until c + cSpan) {
                            occupied[rr][cc] = true
                        }
                    }
                    add(HeaderPlacedCell(r, c, rSpan, cSpan, cell))
                    c += cSpan
                }
            }
        }
    }

    Layout(
        content = {
            placed.forEach { item ->
                ReportCellBox(
                    cell = item.cell,
                    rowStyle = headerRows[item.rowIdx].style,
                    defaultFillHex = ReportPalette.HEADER_FILL_HEX
                )
            }
        },
        modifier = Modifier.fillMaxWidth()
    ) { measurables, constraints ->
        val totalW = if (constraints.hasBoundedWidth) constraints.maxWidth else 1000
        val weightSum = weights.sum().coerceAtLeast(0.01f)
        val colOffsets = IntArray(numCols + 1)
        var accW = 0f
        for (c in 0 until numCols) {
            colOffsets[c] = accW.roundToInt()
            accW += (weights.getOrElse(c) { 1f / numCols } / weightSum) * totalW
        }
        colOffsets[numCols] = totalW

        val nRows = headerRows.size
        val rowHeights = IntArray(nRows) { 0 }

        // Pass 1: measure natural height for each cell with exact width
        val naturalHeights = IntArray(placed.size)
        placed.forEachIndexed { idx, p ->
            val cellW = (colOffsets[p.colStart + p.colSpan] - colOffsets[p.colStart]).coerceAtLeast(1)
            val placeable = measurables[idx].measure(
                Constraints(minWidth = cellW, maxWidth = cellW, minHeight = 0, maxHeight = Constraints.Infinity)
            )
            naturalHeights[idx] = placeable.height
            if (p.rowSpan == 1) {
                rowHeights[p.rowIdx] = max(rowHeights[p.rowIdx], placeable.height)
            }
        }

        // Pass 2: expand spanned rows if needed
        placed.forEachIndexed { idx, p ->
            if (p.rowSpan > 1) {
                var spanSum = 0
                for (rr in p.rowIdx until p.rowIdx + p.rowSpan) spanSum += rowHeights[rr]
                val needed = naturalHeights[idx]
                if (needed > spanSum) {
                    rowHeights[p.rowIdx + p.rowSpan - 1] += (needed - spanSum)
                }
            }
        }

        val rowOffsets = IntArray(nRows + 1)
        for (r in 0 until nRows) {
            rowOffsets[r + 1] = rowOffsets[r] + rowHeights[r]
        }
        val totalH = rowOffsets[nRows].coerceAtLeast(1)

        // Pass 3: re-measure at exact fixed width & height so backgrounds & borders align cleanly
        val finalPlaceables = placed.mapIndexed { idx, p ->
            val cellW = (colOffsets[p.colStart + p.colSpan] - colOffsets[p.colStart]).coerceAtLeast(1)
            val cellH = (rowOffsets[p.rowIdx + p.rowSpan] - rowOffsets[p.rowIdx]).coerceAtLeast(1)
            measurables[idx].measure(Constraints.fixed(cellW, cellH))
        }

        layout(totalW, totalH) {
            finalPlaceables.forEachIndexed { idx, placeable ->
                val p = placed[idx]
                placeable.placeRelative(colOffsets[p.colStart], rowOffsets[p.rowIdx])
            }
        }
    }
}

@Composable
private fun ReportCellBox(
    cell: ReportCell,
    rowStyle: RowStyle,
    modifier: Modifier = Modifier,
    defaultFillHex: String? = null
) {
    val fillColor = resolveFillColor(cell.fillHex ?: defaultFillHex, rowStyle)
    Box(
        modifier = modifier
            .background(fillColor)
            .border(0.5.dp, TableGridBorder)
            .padding(horizontal = 5.dp, vertical = 4.dp),
        contentAlignment = when (cell.align) {
            CellAlign.CENTER -> Alignment.Center
            CellAlign.RIGHT -> Alignment.CenterEnd
            CellAlign.LEFT -> Alignment.CenterStart
        }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            cell.paragraphs.forEach { p ->
                Text(
                    text = paragraphToAnnotatedString(p, rowStyle),
                    fontSize = (p.spans.firstOrNull()?.fontSizePt ?: 9f).sp,
                    lineHeight = ((p.spans.firstOrNull()?.fontSizePt ?: 9f) + 2.5f).sp,
                    fontFamily = FontFamily.Serif,
                    textAlign = toTextAlign(p.align),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
private fun DocxFallbackPaperView(preview: DocxExtractedPreview, zoom: Float) {
    val lang = LocalAppLanguage.current
    if (preview.nodes.isEmpty()) {
        ViewerErrorState(
            message = SimlabStrings.pick(lang, "Dokumen Word tidak memiliki konten teks.", "Word document contains no text.")
        )
        return
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val baseWidth = if (preview.isLandscape) maxOf(maxWidth - 24.dp, 540.dp) else (maxWidth - 24.dp).coerceAtLeast(320.dp)
        val targetWidth = baseWidth * zoom
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .width(targetWidth)
                        .clip(RoundedCornerShape(4.dp))
                        .background(PaperBackground)
                        .border(1.dp, PaperBorder, RoundedCornerShape(4.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    preview.nodes.forEach { node ->
                        when (node) {
                            is DocxFallbackNode.Paragraph -> {
                                Text(
                                    text = node.text,
                                    fontSize = if (node.bold) 11.5.sp else 10.sp,
                                    fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                                    fontFamily = FontFamily.Serif,
                                    color = Color(0xFF111111)
                                )
                            }
                            is DocxFallbackNode.Table -> {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(0.75.dp, TableGridBorder)
                                ) {
                                    node.rows.forEachIndexed { rIdx, row ->
                                        val isHeader = rIdx == 0
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(IntrinsicSize.Min)
                                        ) {
                                            row.forEach { cellText ->
                                                Box(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .fillMaxHeight()
                                                        .background(if (isHeader) Color(0xFFDCE3EE) else PaperBackground)
                                                        .border(0.5.dp, TableGridBorder)
                                                        .padding(5.dp)
                                                ) {
                                                    Text(
                                                        text = cellText,
                                                        fontSize = 9.sp,
                                                        fontWeight = if (isHeader) FontWeight.Bold else FontWeight.Normal,
                                                        fontFamily = FontFamily.Serif,
                                                        color = Color(0xFF111111)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewerErrorState(message: String) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(PaperBackground)
                .border(1.dp, PaperBorder, RoundedCornerShape(14.dp))
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = message,
                fontSize = 13.sp,
                color = Color(0xFF1E293B),
                textAlign = TextAlign.Center
            )
        }
    }
}

private fun normalizeWeights(colWidthsCm: List<Float>): List<Float> {
    if (colWidthsCm.isEmpty()) return listOf(1f)
    val sum = colWidthsCm.sum().coerceAtLeast(0.01f)
    return colWidthsCm.map { (it / sum).coerceAtLeast(0.02f) }
}

private fun toTextAlign(align: CellAlign): TextAlign = when (align) {
    CellAlign.LEFT -> TextAlign.Start
    CellAlign.CENTER -> TextAlign.Center
    CellAlign.RIGHT -> TextAlign.End
}

private fun parseColorOrDefault(hex: String?, defaultColor: Color): Color {
    if (hex.isNullOrBlank()) return defaultColor
    return runCatching {
        val clean = if (hex.startsWith("#")) hex else "#$hex"
        Color(android.graphics.Color.parseColor(clean))
    }.getOrDefault(defaultColor)
}

private fun resolveFillColor(explicitHex: String?, rowStyle: RowStyle): Color {
    if (!explicitHex.isNullOrBlank()) {
        return parseColorOrDefault(explicitHex, PaperBackground)
    }
    return when (rowStyle) {
        RowStyle.BANNER -> parseColorOrDefault(ReportPalette.BANNER_FILL_HEX, Color(0xFF8496B0))
        RowStyle.PARENT -> parseColorOrDefault(ReportPalette.PARENT_FILL_HEX, Color(0xFFF3F6FA))
        RowStyle.MUTED -> parseColorOrDefault(ReportPalette.MUTED_FILL_HEX, Color(0xFFF3F3F3))
        RowStyle.TOTAL -> parseColorOrDefault(ReportPalette.HEADER_FILL_HEX, Color(0xFFDCE3EE))
        RowStyle.NORMAL -> PaperBackground
    }
}

private fun paragraphToAnnotatedString(paragraph: CellParagraph, rowStyle: RowStyle) = buildAnnotatedString {
    val defaultInk = if (rowStyle == RowStyle.BANNER) Color.White else Color(0xFF111111)
    paragraph.spans.forEach { span ->
        val ink = parseColorOrDefault(span.colorHex, defaultInk)
        withStyle(
            SpanStyle(
                color = ink,
                fontWeight = if (span.bold || rowStyle == RowStyle.TOTAL || rowStyle == RowStyle.BANNER) {
                    FontWeight.Bold
                } else {
                    FontWeight.Normal
                },
                fontStyle = if (span.italic) FontStyle.Italic else FontStyle.Normal,
                textDecoration = if (span.underline) TextDecoration.Underline else TextDecoration.None
            )
        ) {
            append(span.text)
        }
    }
}
