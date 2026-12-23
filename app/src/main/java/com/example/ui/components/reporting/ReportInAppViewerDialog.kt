package com.example.ui.components.reporting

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
import com.example.report.shared.CellAlign
import com.example.report.shared.CellParagraph
import com.example.report.renderers.DocxExtractedPreview
import com.example.report.renderers.DocxFallbackNode
import com.example.report.renderers.DocxXmlExtractor
import com.example.report.shared.InstalledDocumentViewer
import com.example.report.shared.Orientation
import com.example.report.shared.ReportBlock
import com.example.report.shared.ReportCell
import com.example.report.shared.ReportDocument
import com.example.report.shared.ReportFormat
import com.example.report.shared.ReportPalette
import com.example.report.shared.RowStyle
import com.example.report.shared.SignerMode
import com.example.report.shared.TableRow
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.documents.DeliveryActionKind
import com.example.ui.components.documents.viewer.DocumentLaunchRequest
import com.example.ui.components.documents.viewer.DocumentSourceType
import com.example.ui.components.documents.viewer.DocumentViewerFileHelper
import com.example.ui.components.documents.viewer.UniversalDocumentViewerDialog

internal val ViewerCanvasBackdrop = Color(0xFFE2E8F0)
internal val PaperBackground = Color.White
internal val PaperBorder = Color(0xFFCBD5E1)
internal val TableGridBorder = Color(0xFF94A3B8)

@Composable
fun ReportInAppViewerDialog(
    file: File,
    format: ReportFormat,
    docNo: String,
    document: ReportDocument?,
    externalViewers: List<InstalledDocumentViewer>,
    onShare: () -> Unit,
    onOpenExternal: (InstalledDocumentViewer?) -> Unit,
    onDismiss: () -> Unit,
    verificationCode: String = "",
    isVerificationPending: Boolean = false,
    needsDeviceSave: Boolean = false,
    onDeviceSaveConfirmed: (() -> Unit)? = null,
    onDeliveryConfirmed: ((DeliveryActionKind, String) -> Unit)? = null,
    onDiscardPendingVerification: (suspend () -> Unit)? = null
) {
    val _unusedShare = onShare
    val _unusedOpen = onOpenExternal
    val unifiedRequest = remember(
        file.absolutePath,
        format,
        docNo,
        document,
        externalViewers,
        verificationCode,
        isVerificationPending,
        needsDeviceSave,
        _unusedShare,
        _unusedOpen
    ) {
        DocumentLaunchRequest(
            id = "report_${file.absolutePath}_${file.lastModified()}",
            title = docNo.ifBlank { file.nameWithoutExtension },
            fileName = file.name,
            mimeType = DocumentViewerFileHelper.guessMimeType(file.name),
            fileSizeLabel = DocumentViewerFileHelper.formatSize(file.length()),
            sourceType = DocumentSourceType.LOCAL_FILE,
            allowExport = true,
            allowOverwrite = true,
            allowUpload = true,
            localFile = file,
            reportDocument = document,
            externalViewers = externalViewers,
            isFromExport = true,
            verificationCode = verificationCode,
            isVerificationPending = isVerificationPending,
            needsDeviceSave = needsDeviceSave,
            onDeviceSaveConfirmed = onDeviceSaveConfirmed,
            onDeliveryConfirmed = onDeliveryConfirmed,
            onDiscardPendingVerification = onDiscardPendingVerification
        )
    }
    UniversalDocumentViewerDialog(
        request = unifiedRequest,
        onDismiss = onDismiss
    )
}

@Suppress("unused")
@Composable
private fun LegacyReportInAppViewerDialog(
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
internal fun ViewerErrorState(message: String) {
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


