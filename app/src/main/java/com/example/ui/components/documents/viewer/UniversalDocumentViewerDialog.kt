package com.example.ui.components.documents.viewer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.access.UserProfile
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.documents.LabDocument
import com.example.data.model.shared.Lab
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.governance.AuditRepository
import com.example.domain.documents.DocxEditableDocument
import com.example.domain.documents.DocxEditableEngine
import com.example.domain.documents.PdfAnnotationDocument
import com.example.domain.documents.PdfAnnotationEngine
import com.example.domain.documents.ExcelPoiHelper
import com.example.domain.documents.SpreadsheetCodec
import com.example.domain.documents.SpreadsheetWorkbook
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.documents.ChosenComponentTracker
import com.example.ui.components.documents.DeliveryConfirmationDialog
import com.example.ui.components.documents.DocumentExitConfirmationDialog
import com.example.ui.components.documents.PendingDeliveryPrompt
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SecureScreenEffect
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.util.DocumentUriTransferHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.UUID

private enum class ViewerMode {
    PREVIEW, EDIT
}

@Composable
fun UniversalDocumentViewerDialog(
    request: DocumentLaunchRequest,
    onDismiss: () -> Unit,
    userProfile: UserProfile? = null,
    labs: List<Lab> = emptyList(),
    folders: List<DocumentFolder> = emptyList(),
    uploadPolicy: DocumentUploadPolicy = DocumentUploadPolicy(),
    documentRepository: DocumentRepository? = request.documentRepository,
    auditRepository: AuditRepository? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val format = remember(request.id, request.fileName, request.mimeType) {
        DocumentViewerFileHelper.detectFormat(request.fileName, request.mimeType)
    }
    val isEditable = remember(format) { DocumentViewerFileHelper.isEditableFormat(format) }
    val badgeLabel = remember(format, request.fileExtension) {
        DocumentViewerFileHelper.formatBadgeLabel(format, request.fileExtension)
    }

    SecureScreenEffect(enabled = !request.allowExport)

    var isLoading by remember(request.id) { mutableStateOf(true) }
    var isSaving by remember(request.id) { mutableStateOf(false) }
    var loadError by remember(request.id) { mutableStateOf<String?>(null) }
    var workingFile by remember(request.id) { mutableStateOf<File?>(null) }
    var ownsTempFile by remember(request.id) { mutableStateOf(false) }

    var workbook by remember(request.id) { mutableStateOf<SpreadsheetWorkbook?>(null) }
    var docxDoc by remember(request.id) { mutableStateOf<DocxEditableDocument?>(null) }
    var textContent by remember(request.id) { mutableStateOf<String?>(null) }
    var textTooLarge by remember(request.id) { mutableStateOf(false) }
    var pdfHolder by remember(request.id) { mutableStateOf<ManagedPdfRenderer?>(null) }
    var pdfAnnotations by remember(request.id) { mutableStateOf(PdfAnnotationDocument()) }
    var imageBitmap by remember(request.id) { mutableStateOf<Bitmap?>(null) }

    var viewerMode by remember(request.id) { mutableStateOf(ViewerMode.PREVIEW) }
    var layoutMode by remember(request.id) { mutableStateOf(DocumentLayoutMode.CONTINUOUS_VERTICAL) }
    var readingMode by remember(request.id) { mutableStateOf(DocumentReadingMode.NORMAL) }
    val zoomController = rememberDocumentZoomController(resetKey = request.id)
    var currentPageIdx by remember(request.id) { mutableStateOf(0) }
    var totalPagesCount by remember(request.id) { mutableStateOf(0) }
    var showPagePill by remember(request.id) { mutableStateOf(false) }
    var pageChangeNonce by remember(request.id) { mutableStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    val trackerPrompt by ChosenComponentTracker.pendingPrompt.collectAsStateWithLifecycle()

    var isDirty by remember(request.id) { mutableStateOf(false) }
    var hasSavedOrConfirmedDevice by remember(request.id) { mutableStateOf(!request.needsDeviceSave) }
    var lastBackPressMs by remember(request.id) { mutableLongStateOf(0L) }
    var showViewSettingsSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSaveOptionsDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var isHandlingExit by remember { mutableStateOf(false) }
    var activeDeliveryPrompt by remember(request.id) { mutableStateOf<PendingDeliveryPrompt?>(null) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showUploadDialog by remember { mutableStateOf(false) }
    var pendingSaveFileForUpload by remember { mutableStateOf<File?>(null) }

    DisposableEffect(lifecycleOwner, request.id) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val pending = ChosenComponentTracker.pendingPrompt.value
                if (pending != null && pending.requestTag == request.id) {
                    activeDeliveryPrompt = pending
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(trackerPrompt, request.id) {
        val pending = trackerPrompt
        if (pending != null && pending.requestTag == request.id && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            activeDeliveryPrompt = pending
        }
    }

    LaunchedEffect(pageChangeNonce, totalPagesCount) {
        if (totalPagesCount > 0 && (format == DocumentFormatKind.PDF || format == DocumentFormatKind.DOCX)) {
            showPagePill = true
            delay(2000L)
            showPagePill = false
        }
    }

    LaunchedEffect(request.id) {
        isLoading = true
        loadError = null
        pdfHolder?.closeSafely()
        pdfHolder = null
        imageBitmap?.recycle()
        imageBitmap = null
        if (ownsTempFile) DocumentUriTransferHelper.cleanupTempFile(workingFile)
        workingFile = null
        ownsTempFile = false

        val resolvedFileResult: Result<Pair<File, Boolean>> = when (request.sourceType) {
            DocumentSourceType.LOCAL_FILE -> {
                val f = request.localFile
                if (f != null && f.exists()) Result.success(f to false)
                else Result.failure(IllegalStateException(SimlabStrings.pick(lang, "Berkas lokal tidak ditemukan.", "Local file not found.")))
            }
            DocumentSourceType.EXTERNAL_URI -> {
                val uri = request.externalUri
                if (uri != null) {
                    DocumentViewerFileHelper.copyUriToTempFile(context, uri, request.fileName)
                        .map { it to true }
                } else {
                    Result.failure(IllegalStateException(SimlabStrings.pick(lang, "URI berkas tidak valid.", "Invalid file URI.")))
                }
            }
            DocumentSourceType.CLOUD_LAB_DOC -> {
                val doc = request.cloudDoc
                val repo = documentRepository
                if (doc != null && repo != null) {
                    DocumentUriTransferHelper.downloadDocumentToPreviewFile(context, repo, doc)
                        .map { it to true }
                } else {
                    Result.failure(IllegalStateException(SimlabStrings.pick(lang, "Repositori dokumen tidak tersedia.", "Document repository unavailable.")))
                }
            }
        }

        if (resolvedFileResult.isFailure) {
            loadError = resolvedFileResult.exceptionOrNull()?.message
                ?: SimlabStrings.pick(lang, "Gagal memuat dokumen.", "Failed to load document.")
            isLoading = false
            return@LaunchedEffect
        }

        val (file, isTemp) = resolvedFileResult.getOrThrow()
        workingFile = file
        ownsTempFile = isTemp

        try {
            when (format) {
                DocumentFormatKind.SPREADSHEET_XLSX -> {
                    workbook = withContext(Dispatchers.IO) { ExcelPoiHelper.readXlsxFile(file) }
                }
                DocumentFormatKind.SPREADSHEET_CSV -> {
                    workbook = withContext(Dispatchers.IO) { SpreadsheetCodec.readCsvFile(file) }
                }
                DocumentFormatKind.DOCX -> {
                    docxDoc = withContext(Dispatchers.IO) {
                        DocxEditableEngine.ensureAndroidStaxConfigured()
                        DocxEditableEngine.parseFile(file)
                    }
                }
                DocumentFormatKind.PDF -> {
                    PdfAnnotationEngine.ensurePdfBoxInitialized(context)
                    pdfHolder = ManagedPdfRenderer.open(file)
                }
                DocumentFormatKind.IMAGE -> {
                    val bmp = withContext(Dispatchers.IO) { decodeSampledBitmap(file, 1920) }
                    if (bmp == null) {
                        loadError = SimlabStrings.pick(lang, "Gambar tidak dapat didekode.", "Unable to decode image.")
                    } else {
                        imageBitmap = bmp
                    }
                }
                DocumentFormatKind.TEXT -> {
                    val (loaded, tooBig) = withContext(Dispatchers.IO) {
                        val size = file.length()
                        if (size > DocumentViewerFileHelper.MAX_EDITABLE_TEXT_BYTES) {
                            val chunk = file.inputStream().use { input ->
                                val buf = ByteArray(128 * 1024)
                                val r = input.read(buf)
                                if (r <= 0) ByteArray(0) else buf.copyOf(r)
                            }
                            String(chunk, StandardCharsets.UTF_8) to true
                        } else {
                            file.readText(StandardCharsets.UTF_8) to false
                        }
                    }
                    textContent = loaded
                    textTooLarge = tooBig
                }
                DocumentFormatKind.LEGACY_OFFICE,
                DocumentFormatKind.UNSUPPORTED -> Unit
            }
        } catch (t: Throwable) {
            runCatching {
                Log.e("UniversalDocViewer", "Failed opening $format file=${request.fileName}", t)
            }
            val code = t::class.java.simpleName.ifBlank { "Error" }
            val friendly = SimlabStrings.localizeMessage(
                t.message,
                lang,
                "Berkas tidak dapat dibuka di viewer internal.",
                "File cannot be opened in the internal viewer."
            )
            loadError = if (friendly.contains(code, ignoreCase = true)) friendly else "$friendly [$code]"
        } finally {
            isLoading = false
        }
    }

    DisposableEffect(request.id) {
        onDispose {
            pdfHolder?.closeBlockingFallback()
            pdfHolder = null
            imageBitmap?.recycle()
            imageBitmap = null
            if (ownsTempFile) {
                DocumentUriTransferHelper.cleanupTempFile(workingFile)
            }
            DocumentUriTransferHelper.cleanupTempFile(pendingSaveFileForUpload)
        }
    }

    suspend fun materializeCurrentFile(): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.cacheDir, "documents").apply { if (!exists()) mkdirs() }
            val ext = DocumentViewerFileHelper.saveExtensionFor(format, request.fileName)
            val tempOut = File(outDir, "edited_${UUID.randomUUID()}.$ext")
            when (format) {
                DocumentFormatKind.SPREADSHEET_XLSX -> {
                    val wb = workbook ?: error("Workbook belum dimuat.")
                    ExcelPoiHelper.writeXlsxFile(wb, tempOut)
                    tempOut
                }
                DocumentFormatKind.SPREADSHEET_CSV -> {
                    val wb = workbook ?: error("Data CSV belum dimuat.")
                    val delim = if (request.fileName.endsWith(".tsv", true)) '\t' else ','
                    SpreadsheetCodec.writeCsvFile(wb, tempOut, delim)
                    tempOut
                }
                DocumentFormatKind.DOCX -> {
                    val doc = docxDoc ?: error("Dokumen DOCX belum dimuat.")
                    DocxEditableEngine.writeFile(doc, tempOut)
                    tempOut
                }
                DocumentFormatKind.TEXT -> {
                    val txt = textContent ?: error("Teks belum dimuat.")
                    tempOut.writeText(txt, StandardCharsets.UTF_8)
                    tempOut
                }
                DocumentFormatKind.PDF -> {
                    val src = workingFile ?: error("Berkas PDF sumber tidak tersedia.")
                    if (!pdfAnnotations.hasAnyAnnotations) {
                        src.copyTo(tempOut, overwrite = true)
                        tempOut
                    } else {
                        PdfAnnotationEngine.flattenAnnotatedPdf(src, tempOut, pdfAnnotations, context = context).getOrThrow()
                    }
                }
                else -> workingFile ?: error("Berkas tidak tersedia.")
            }
        }
    }

    val createDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            DocumentViewerFileHelper.guessMimeType(
                DocumentViewerFileHelper.suggestEditedFileName(request.fileName, format)
            )
        )
    ) { targetUri ->
        if (targetUri != null) {
            scope.launch {
                isSaving = true
                val mat = materializeCurrentFile()
                if (mat.isFailure) {
                    Toast.makeText(context, mat.exceptionOrNull()?.message ?: "Gagal menyimpan berkas.", Toast.LENGTH_LONG).show()
                    isSaving = false
                    return@launch
                }
                val outFile = mat.getOrThrow()
                val writeRes = DocumentViewerFileHelper.writeFileToUri(context, outFile, targetUri)
                outFile.delete()
                isSaving = false
                if (writeRes.isSuccess) {
                    isDirty = false
                    hasSavedOrConfirmedDevice = true
                    request.onDeviceSaveConfirmed?.invoke()
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "Salinan berkas berhasil disimpan.", "File copy saved successfully."),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        writeRes.exceptionOrNull()?.message ?: SimlabStrings.pick(lang, "Gagal menulis berkas.", "Failed to write file."),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    fun requestCloseFromButton() {
        showExitDialog = true
    }

    fun handleBackPress() {
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs <= 2000L) {
            lastBackPressMs = 0L
            showExitDialog = true
        } else {
            lastBackPressMs = now
            Toast.makeText(
                context,
                SimlabStrings.pick(lang, "Tekan kembali sekali lagi untuk keluar", "Press back again to exit"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    BackHandler(enabled = true) { handleBackPress() }

    Dialog(
        onDismissRequest = { requestCloseFromButton() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dialog_universal_document_viewer"),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
            ) {
                // Top Toolbar
                Surface(
                    tonalElevation = 3.dp,
                    shadowElevation = 2.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { requestCloseFromButton() },
                            modifier = Modifier.testTag("btn_universal_viewer_close")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = SimlabStrings.close(lang))
                        }

                        Icon(
                            imageVector = when (format) {
                                DocumentFormatKind.SPREADSHEET_XLSX,
                                DocumentFormatKind.SPREADSHEET_CSV -> Icons.Default.TableChart
                                DocumentFormatKind.PDF -> Icons.Default.PictureAsPdf
                                else -> Icons.Default.Description
                            },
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
                                    text = request.title.ifBlank { request.fileName },
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (isDirty) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(MaterialTheme.colorScheme.tertiary, CircleShape)
                                            .testTag("viewer_unsaved_dot")
                                    )
                                }
                                SimlabStatusBadge(
                                    text = badgeLabel,
                                    variant = if (isDirty) BadgeVariant.WARNING else BadgeVariant.INFO,
                                    fontSize = 9.5.sp
                                )
                            }
                            Text(
                                text = buildString {
                                    append(request.fileName)
                                    if (request.fileSizeLabel.isNotBlank()) {
                                        append(" • ")
                                        append(request.fileSizeLabel)
                                    }
                                    if (isDirty) {
                                        append(" • ")
                                        append(SimlabStrings.pick(lang, "Belum disimpan", "Unsaved"))
                                    }
                                },
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (isEditable && !isLoading && loadError == null && !(format == DocumentFormatKind.TEXT && textTooLarge)) {
                            FilterChip(
                                selected = viewerMode == ViewerMode.EDIT,
                                onClick = {
                                    viewerMode = if (viewerMode == ViewerMode.PREVIEW) ViewerMode.EDIT else ViewerMode.PREVIEW
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = when {
                                            viewerMode == ViewerMode.EDIT -> Icons.Default.Visibility
                                            format == DocumentFormatKind.PDF -> Icons.Default.Draw
                                            else -> Icons.Default.Edit
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = when {
                                            viewerMode == ViewerMode.EDIT -> SimlabStrings.pick(lang, "Baca", "View")
                                            format == DocumentFormatKind.PDF -> SimlabStrings.pick(lang, "Anotasi", "Annotate")
                                            else -> SimlabStrings.edit(lang)
                                        },
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_universal_toggle_mode")
                            )
                        }

                        if (format == DocumentFormatKind.PDF ||
                            format == DocumentFormatKind.DOCX ||
                            format == DocumentFormatKind.SPREADSHEET_XLSX ||
                            format == DocumentFormatKind.SPREADSHEET_CSV
                        ) {
                            IconButton(
                                onClick = { showViewSettingsSheet = true },
                                modifier = Modifier.testTag("btn_universal_view_settings")
                            ) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = SimlabStrings.pick(lang, "Pengaturan tampilan halaman", "Page view settings")
                                )
                            }
                        }

                        if (isEditable && isDirty && !isSaving) {
                            IconButton(
                                onClick = { showSaveOptionsDialog = true },
                                modifier = Modifier.testTag("btn_universal_save")
                            ) {
                                Icon(
                                    Icons.Default.Save,
                                    contentDescription = SimlabStrings.save(lang),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { showOverflowMenu = true },
                                modifier = Modifier.testTag("btn_universal_menu")
                            ) {
                                Icon(Icons.Default.MoreVert, contentDescription = SimlabStrings.pick(lang, "Menu dokumen", "Document menu"))
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                if (request.allowExport && isEditable) {
                                    DropdownMenuItem(
                                        text = { Text(SimlabStrings.pick(lang, "Simpan / Ekspor...", "Save / Export...")) },
                                        leadingIcon = { Icon(Icons.Default.SaveAs, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showSaveOptionsDialog = true
                                        }
                                    )
                                }
                                if (request.allowUpload && documentRepository != null && userProfile != null && labs.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text(SimlabStrings.pick(lang, "Unggah ke Dokumen Lab", "Upload to Lab Documents")) },
                                        leadingIcon = { Icon(Icons.Default.CloudUpload, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            scope.launch {
                                                isSaving = true
                                                val mat = materializeCurrentFile()
                                                isSaving = false
                                                if (mat.isSuccess) {
                                                    pendingSaveFileForUpload?.delete()
                                                    pendingSaveFileForUpload = mat.getOrThrow()
                                                    showUploadDialog = true
                                                } else {
                                                    Toast.makeText(context, mat.exceptionOrNull()?.message ?: "Gagal menyiapkan berkas.", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        }
                                    )
                                }
                                if (request.allowExport) {
                                    DropdownMenuItem(
                                        text = { Text(SimlabStrings.pick(lang, "Bagikan", "Share")) },
                                        leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            scope.launch {
                                                val target = if (isDirty) {
                                                    materializeCurrentFile().getOrNull()
                                                } else workingFile
                                                if (target != null && target.exists()) {
                                                    DocumentViewerFileHelper.shareFile(
                                                        context = context,
                                                        file = target,
                                                        title = request.title,
                                                        mimeType = request.mimeType,
                                                        lang = lang,
                                                        verificationCode = request.verificationCode,
                                                        requestTag = request.id
                                                    ).onFailure { Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_LONG).show() }
                                                }
                                            }
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(SimlabStrings.pick(lang, "Buka di Aplikasi Lain", "Open in Another App")) },
                                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            scope.launch {
                                                val target = if (isDirty) {
                                                    materializeCurrentFile().getOrNull()
                                                } else workingFile
                                                if (target != null && target.exists()) {
                                                    DocumentViewerFileHelper.openExternal(
                                                        context = context,
                                                        file = target,
                                                        mimeType = request.mimeType,
                                                        targetPackageName = null,
                                                        lang = lang,
                                                        verificationCode = request.verificationCode,
                                                        requestTag = request.id
                                                    ).onFailure { Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_LONG).show() }
                                                }
                                            }
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    text = { Text(SimlabStrings.pick(lang, "Info Dokumen", "Document Info")) },
                                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        showInfoDialog = true
                                    }
                                )
                            }
                        }
                    }
                }

                // Body Content
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> {
                            Column(
                                modifier = Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator()
                                Text(
                                    SimlabStrings.pick(lang, "Membuka dokumen...", "Opening document..."),
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        loadError != null -> {
                            Column(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(40.dp))
                                Text(
                                    text = SimlabStrings.localizeMessage(loadError, lang),
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        (format == DocumentFormatKind.SPREADSHEET_XLSX || format == DocumentFormatKind.SPREADSHEET_CSV) && workbook != null -> {
                            SpreadsheetViewerEditor(
                                workbook = workbook!!,
                                isEditMode = viewerMode == ViewerMode.EDIT,
                                zoomController = zoomController,
                                onWorkbookChange = { nextWb ->
                                    val changedContent = nextWb.sheets != workbook?.sheets
                                    workbook = nextWb
                                    if (changedContent) isDirty = true
                                }
                            )
                        }
                        format == DocumentFormatKind.DOCX && docxDoc != null -> {
                            DocxViewerEditor(
                                document = docxDoc!!,
                                isEditMode = viewerMode == ViewerMode.EDIT,
                                layoutMode = layoutMode,
                                readingMode = readingMode,
                                zoomController = zoomController,
                                onPageInfoChanged = { pageIdx, total ->
                                    if (currentPageIdx != pageIdx || totalPagesCount != total) {
                                        currentPageIdx = pageIdx
                                        totalPagesCount = total
                                        pageChangeNonce++
                                    }
                                },
                                onDocumentChange = { nextDoc ->
                                    docxDoc = nextDoc
                                    isDirty = true
                                }
                            )
                        }
                        format == DocumentFormatKind.PDF && pdfHolder != null -> {
                            PdfViewerAnnotator(
                                pdfHolder = pdfHolder!!,
                                annotations = pdfAnnotations,
                                isAnnotateMode = viewerMode == ViewerMode.EDIT,
                                layoutMode = layoutMode,
                                readingMode = readingMode,
                                zoomController = zoomController,
                                onPageInfoChanged = { pageIdx, total ->
                                    if (currentPageIdx != pageIdx || totalPagesCount != total) {
                                        currentPageIdx = pageIdx
                                        totalPagesCount = total
                                        pageChangeNonce++
                                    }
                                },
                                onAnnotationsChange = { nextAnn ->
                                    pdfAnnotations = nextAnn
                                    isDirty = nextAnn.hasAnyAnnotations
                                }
                            )
                        }
                        format == DocumentFormatKind.TEXT && textContent != null -> {
                            TextViewerEditor(
                                text = textContent!!,
                                isEditMode = viewerMode == ViewerMode.EDIT,
                                isReadOnlyTooLarge = textTooLarge,
                                onTextChange = {
                                    textContent = it
                                    isDirty = true
                                }
                            )
                        }
                        format == DocumentFormatKind.IMAGE && imageBitmap != null -> {
                            ZoomableImageViewer(
                                bitmap = imageBitmap!!,
                                contentDescription = request.title
                            )
                        }
                        else -> {
                            UnsupportedFormatFallbackView(
                                fileName = request.fileName,
                                fileExtension = request.fileExtension,
                                fileSizeLabel = request.fileSizeLabel,
                                isLegacyOffice = format == DocumentFormatKind.LEGACY_OFFICE,
                                allowExport = request.allowExport,
                                onOpenExternal = {
                                    val target = workingFile ?: return@UnsupportedFormatFallbackView
                                    DocumentViewerFileHelper.openExternal(
                                        context = context,
                                        file = target,
                                        mimeType = request.mimeType,
                                        targetPackageName = null,
                                        lang = lang,
                                        verificationCode = request.verificationCode,
                                        requestTag = request.id
                                    ).onFailure { Toast.makeText(context, it.message ?: "Error", Toast.LENGTH_LONG).show() }
                                }
                            )
                        }
                    }

                    if ((format == DocumentFormatKind.PDF || format == DocumentFormatKind.DOCX) && totalPagesCount > 0) {
                        FloatingPageIndicatorPill(
                            visible = showPagePill,
                            currentPageOneBased = currentPageIdx + 1,
                            totalPages = totalPagesCount,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = if (viewerMode == ViewerMode.EDIT) 112.dp else 20.dp)
                        )
                    }

                    if (isSaving) {
                        Surface(
                            color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                }
            }
        }
    }

    if (showViewSettingsSheet) {
        val activeDocx = docxDoc
        DocumentViewSettingsSheet(
            showLayoutAndReadingOptions = format == DocumentFormatKind.PDF || format == DocumentFormatKind.DOCX,
            layoutMode = layoutMode,
            onLayoutModeChange = { layoutMode = it },
            readingMode = readingMode,
            onReadingModeChange = { readingMode = it },
            currentScale = zoomController.scale,
            onZoomPresetSelected = { preset -> zoomController.setZoomPreset(preset) },
            showPaperSizeOptions = format == DocumentFormatKind.DOCX && activeDocx != null,
            paperSize = activeDocx?.paperSize ?: com.example.domain.documents.DocxPaperSize.ORIGINAL,
            onPaperSizeChange = { nextSize ->
                docxDoc?.let { current ->
                    if (current.paperSize != nextSize) {
                        docxDoc = current.copy(paperSize = nextSize)
                        isDirty = true
                    }
                }
            },
            isLandscape = activeDocx?.isLandscape ?: false,
            onLandscapeChange = { nextLandscape ->
                docxDoc?.let { current ->
                    if (current.isLandscape != nextLandscape) {
                        docxDoc = current.copy(isLandscape = nextLandscape)
                        isDirty = true
                    }
                }
            },
            onDismiss = { showViewSettingsSheet = false }
        )
    }

    if (showSaveOptionsDialog) {
        AlertDialog(
            onDismissRequest = { showSaveOptionsDialog = false },
            title = { Text(SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (request.allowExport) {
                        Button(
                            onClick = {
                                showSaveOptionsDialog = false
                                val suggested = DocumentViewerFileHelper.suggestEditedFileName(request.fileName, format)
                                createDocLauncher.launch(suggested)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_save_as_copy")
                        ) {
                            Icon(Icons.Default.SaveAs, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(SimlabStrings.pick(lang, "Simpan Salinan Baru (Save As)", "Save As New Copy"))
                        }
                    }
                    if (request.allowOverwrite && (request.sourceType == DocumentSourceType.LOCAL_FILE || request.externalUri != null)) {
                        OutlinedButton(
                            onClick = {
                                showSaveOptionsDialog = false
                                scope.launch {
                                    isSaving = true
                                    val mat = materializeCurrentFile()
                                    if (mat.isFailure) {
                                        Toast.makeText(context, mat.exceptionOrNull()?.message ?: "Error", Toast.LENGTH_LONG).show()
                                        isSaving = false
                                        return@launch
                                    }
                                    val editedTemp = mat.getOrThrow()
                                    val writeRes = when {
                                        request.sourceType == DocumentSourceType.LOCAL_FILE && request.localFile != null -> {
                                            DocumentViewerFileHelper.replaceLocalFileAtomically(request.localFile, editedTemp).map { Unit }
                                        }
                                        request.externalUri != null -> {
                                            DocumentViewerFileHelper.writeFileToUri(context, editedTemp, request.externalUri)
                                        }
                                        else -> Result.failure(IllegalStateException("Target tulis tidak tersedia."))
                                    }
                                    editedTemp.delete()
                                    isSaving = false
                                    if (writeRes.isSuccess) {
                                        isDirty = false
                                        Toast.makeText(
                                            context,
                                            SimlabStrings.pick(lang, "Berkas berhasil ditimpa.", "File overwritten successfully."),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context,
                                            SimlabStrings.pick(
                                                lang,
                                                "Tidak dapat menimpa berkas sumber. Gunakan 'Save As'.",
                                                "Cannot overwrite source file. Please use 'Save As'."
                                            ),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_save_overwrite")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(SimlabStrings.pick(lang, "Timpa Berkas Lokal", "Overwrite Local File"))
                        }
                    }
                    if (request.allowUpload && documentRepository != null && userProfile != null && labs.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                showSaveOptionsDialog = false
                                scope.launch {
                                    isSaving = true
                                    val mat = materializeCurrentFile()
                                    isSaving = false
                                    if (mat.isSuccess) {
                                        pendingSaveFileForUpload?.delete()
                                        pendingSaveFileForUpload = mat.getOrThrow()
                                        showUploadDialog = true
                                    } else {
                                        Toast.makeText(context, mat.exceptionOrNull()?.message ?: "Error", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_save_upload_cloud")
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(SimlabStrings.pick(lang, "Unggah ke Dokumen Lab", "Upload to Lab Documents"))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showSaveOptionsDialog = false }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }

    if (showExitDialog) {
        val needsDeviceSaveNow = request.needsDeviceSave && !hasSavedOrConfirmedDevice
        val hasPendingVerificationNow = request.isVerificationPending && !hasSavedOrConfirmedDevice
        DocumentExitConfirmationDialog(
            isDirty = isDirty,
            needsDeviceSave = needsDeviceSaveNow,
            hasPendingVerification = hasPendingVerificationNow,
            isOfficialVerifiedReport = request.verificationCode.isNotBlank(),
            isBusy = isHandlingExit || isSaving,
            onCancel = { showExitDialog = false },
            onSaveAction = {
                showExitDialog = false
                if (isDirty) {
                    showSaveOptionsDialog = true
                } else {
                    val suggested = DocumentViewerFileHelper.suggestEditedFileName(request.fileName, format)
                    createDocLauncher.launch(suggested)
                }
            },
            onConfirmExit = {
                val discardCallback = request.onDiscardPendingVerification
                if (hasPendingVerificationNow && discardCallback != null) {
                    scope.launch {
                        isHandlingExit = true
                        discardCallback()
                        isHandlingExit = false
                        showExitDialog = false
                        onDismiss()
                    }
                } else {
                    showExitDialog = false
                    onDismiss()
                }
            }
        )
    }

    val deliveryPrompt = activeDeliveryPrompt
    if (deliveryPrompt != null) {
        DeliveryConfirmationDialog(
            prompt = deliveryPrompt,
            isBusy = isSaving,
            onNotYet = {
                activeDeliveryPrompt = null
                ChosenComponentTracker.clearPrompt()
            },
            onConfirm = {
                val formattedTarget = ChosenComponentTracker.formatDeliveryTargetForStorage(
                    deliveryPrompt.targetLabel,
                    deliveryPrompt.targetPackage
                )
                activeDeliveryPrompt = null
                ChosenComponentTracker.clearPrompt()
                hasSavedOrConfirmedDevice = true
                request.onDeliveryConfirmed?.invoke(deliveryPrompt.kind, formattedTarget)
            }
        )
    }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text(SimlabStrings.pick(lang, "Informasi Dokumen", "Document Info")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${SimlabStrings.pick(lang, "Judul", "Title")}: ${request.title}", fontSize = 12.5.sp)
                    Text("${SimlabStrings.pick(lang, "Berkas", "File")}: ${request.fileName}", fontSize = 12.5.sp)
                    Text("${SimlabStrings.pick(lang, "Format", "Format")}: $badgeLabel (${request.mimeType})", fontSize = 12.5.sp)
                    if (request.fileSizeLabel.isNotBlank()) {
                        Text("${SimlabStrings.pick(lang, "Ukuran", "Size")}: ${request.fileSizeLabel}", fontSize = 12.5.sp)
                    }
                    Text(
                        "${SimlabStrings.pick(lang, "Zoom", "Zoom")}: " + SimlabStrings.pick(
                            lang,
                            "Cubit 2 jari (100%–400%) atau ketuk dua kali. Batas zoom out terkunci pas lebar kertas.",
                            "Pinch with 2 fingers (100%–400%) or double-tap. Zoom-out is locked to paper width."
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) { Text(SimlabStrings.close(lang)) }
            }
        )
    }

    if (showUploadDialog && pendingSaveFileForUpload != null && documentRepository != null && userProfile != null) {
        val fileToUpload = pendingSaveFileForUpload!!
        val scopedLabs = remember(labs, userProfile) { MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs) }
        var uploadTitle by remember { mutableStateOf(request.title.ifBlank { request.fileName.substringBeforeLast('.') }) }
        var selectedLabCode by remember { mutableStateOf(scopedLabs.firstOrNull()?.code ?: labs.firstOrNull()?.code.orEmpty()) }
        var selectedCategory by remember { mutableStateOf(DocumentCategory.PANDUAN) }
        val uploadFileName = remember(request.fileName, format) {
            DocumentViewerFileHelper.suggestEditedFileName(request.fileName, format)
        }
        val sizeAllowed = uploadPolicy.isSizeAllowed(fileToUpload.length())
        val extAllowed = uploadPolicy.isExtensionAllowed(uploadFileName)

        AlertDialog(
            onDismissRequest = { showUploadDialog = false },
            title = { Text(SimlabStrings.pick(lang, "Unggah ke Dokumen Lab", "Upload to Lab Documents")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uploadTitle,
                        onValueChange = { uploadTitle = it },
                        label = { Text(SimlabStrings.pick(lang, "Judul Dokumen", "Document Title")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "$uploadFileName • ${DocumentViewerFileHelper.formatSize(fileToUpload.length())}",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!extAllowed || !sizeAllowed) {
                        Text(
                            text = when {
                                !extAllowed -> SimlabStrings.pick(lang, "Ekstensi berkas tidak diizinkan kebijakan unggah.", "File extension not permitted by upload policy.")
                                else -> SimlabStrings.pick(lang, "Ukuran berkas melebihi batas (${uploadPolicy.maxFileSizeLabel}).", "File exceeds limit (${uploadPolicy.maxFileSizeLabel}).")
                            },
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 11.5.sp
                        )
                    }
                    if (scopedLabs.isNotEmpty()) {
                        Text(SimlabStrings.pick(lang, "Lab Tujuan:", "Target Lab:"), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            scopedLabs.take(4).forEach { lab ->
                                FilterChip(
                                    selected = selectedLabCode == lab.code,
                                    onClick = { selectedLabCode = lab.code },
                                    label = { Text(lab.code, fontSize = 11.sp) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    }
                    Text(SimlabStrings.pick(lang, "Kategori:", "Category:"), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DocumentCategory.entries.take(2).forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.code, fontSize = 10.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        DocumentCategory.entries.drop(2).forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat.code, fontSize = 10.sp) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = uploadTitle.isNotBlank() && selectedLabCode.isNotBlank() && extAllowed && sizeAllowed && !isSaving,
                    onClick = {
                        scope.launch {
                            isSaving = true
                            val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(
                                selectedLabCode, labs, userProfile, preferGlobalShared = userProfile.isPermanentCreatorWeb
                            )
                            val targetFolder = folders.firstOrNull { it.labId == selectedLabCode || it.labId == "ALL" }
                            val mime = DocumentViewerFileHelper.guessMimeType(uploadFileName)
                            val docModel = LabDocument(
                                labId = selectedLabCode,
                                majorId = scopeMeta.majorId,
                                majorCode = scopeMeta.majorCode,
                                scopeType = scopeMeta.scopeType,
                                folderId = targetFolder?.id.orEmpty(),
                                folderName = targetFolder?.name.orEmpty(),
                                title = uploadTitle.trim(),
                                category = selectedCategory.code,
                                description = SimlabStrings.pick(lang, "Diunggah dari Viewer Dokumen SIMLAB", "Uploaded from SIMLAB Document Viewer"),
                                fileName = uploadFileName,
                                fileSize = DocumentViewerFileHelper.formatSize(fileToUpload.length()),
                                mimeType = mime,
                                fileSizeBytes = fileToUpload.length(),
                                uploadedBy = userProfile.id,
                                uploadedByName = userProfile.name.ifBlank { userProfile.email }
                            )
                            val res = documentRepository.addDocumentFromFile(docModel, fileToUpload)
                            isSaving = false
                            if (res.isSuccess) {
                                isDirty = false
                                showUploadDialog = false
                                auditRepository?.logActivity(
                                    actorId = userProfile.id,
                                    actorName = userProfile.name,
                                    actorRole = userProfile.role,
                                    action = "UPLOAD_DOCUMENT_FROM_VIEWER",
                                    entityType = "DOCUMENT",
                                    entityId = res.getOrDefault(""),
                                    labId = selectedLabCode,
                                    details = "Mengunggah '$uploadTitle' ($uploadFileName) dari viewer internal"
                                )
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Dokumen berhasil diunggah ke Lab $selectedLabCode.", "Document uploaded to Lab $selectedLabCode."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mengunggah dokumen.", "Failed to upload document."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    }
                ) { Text(SimlabStrings.pick(lang, "Unggah", "Upload")) }
            },
            dismissButton = {
                TextButton(onClick = { showUploadDialog = false }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }
}

private fun decodeSampledBitmap(file: File, maxDimPx: Int = 1920): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while ((bounds.outWidth / sample) > maxDimPx || (bounds.outHeight / sample) > maxDimPx) {
        sample *= 2
    }
    return BitmapFactory.decodeFile(
        file.absolutePath,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
    )
}
