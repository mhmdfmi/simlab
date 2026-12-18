package com.example.ui.components.documents

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.data.model.access.UserProfile
import com.example.data.repository.documents.DocumentRepository
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.util.DocumentUriTransferHelper
import com.example.util.PickedDocumentMeta
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ConditionFilterChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateDocDialog(
    labs: List<Lab>,
    defaultLabId: String,
    folders: List<DocumentFolder> = emptyList(),
    defaultFolderId: String = "",
    uploadPolicy: DocumentUploadPolicy = DocumentUploadPolicy(),
    userProfile: UserProfile?,
    documentRepository: DocumentRepository,
    onDismiss: () -> Unit,
    onUploaded: (LabDocument, String) -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedLabId by remember {
        mutableStateOf(
            defaultLabId.takeIf { it.isNotBlank() && it != "__NO_LAB__" && it != "ALL" }
                ?: labs.firstOrNull()?.code.orEmpty()
        )
    }
    var selectedFolderId by remember {
        mutableStateOf(
            if (folders.any { it.id == defaultFolderId && (it.labId == "ALL" || it.labId == selectedLabId) }) {
                defaultFolderId
            } else {
                ""
            }
        )
    }
    var selectedCategory by remember { mutableStateOf(DocumentCategory.SOP) }
    var reviewPresetMonths by remember { mutableStateOf(0) } // 0 = no limit, 3, 6, 12

    val folderById = remember(folders) { folders.associateBy { it.id } }
    val availableFolders = remember(folders, selectedLabId) {
        folders.filter { it.labId == "ALL" || it.labId == selectedLabId }
    }
    LaunchedEffect(availableFolders) {
        if (selectedFolderId.isNotBlank() && availableFolders.none { it.id == selectedFolderId }) {
            selectedFolderId = ""
        }
    }
    val chosenFolder = availableFolders.firstOrNull { it.id == selectedFolderId }
    val lockedFolderCategory = chosenFolder
        ?.takeIf { it.category.isNotBlank() && it.category != DocumentFolder.CATEGORY_ALL }
        ?.let { DocumentCategory.fromCode(it.category) }
    LaunchedEffect(lockedFolderCategory) {
        if (lockedFolderCategory != null) {
            selectedCategory = lockedFolderCategory
        }
    }

    var pickedMeta by remember { mutableStateOf<PickedDocumentMeta?>(null) }
    var isReadingFile by remember { mutableStateOf(false) }
    var isUploading by remember { mutableStateOf(false) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isReadingFile = true
                errorBanner = null
                val previousFile = pickedMeta?.tempFile
                val readResult = DocumentUriTransferHelper.copyUriToSafeTempFile(context, uri, uploadPolicy)
                isReadingFile = false
                readResult.onSuccess { meta ->
                    previousFile?.delete()
                    pickedMeta = meta
                    if (title.isBlank()) {
                        title = meta.fileName.substringBeforeLast(".")
                    }
                    Toast.makeText(context, SimlabStrings.pick(lang, "Berkas siap: ${meta.fileName} (${meta.fileSizeLabel})", "File ready: ${meta.fileName} (${meta.fileSizeLabel})"), Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    errorBanner = SimlabStrings.localizeMessage(err.message, lang, "Gagal membaca berkas.", "Failed to read file.")
                    Toast.makeText(context, errorBanner, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isUploading) {
                pickedMeta?.tempFile?.delete()
                onDismiss()
            }
        },
        title = { Text(SimlabStrings.pick(lang, "Unggah Dokumen Ruang Lab", "Upload Lab Room Document"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (pickedMeta != null) Color(0x1510B981) else Color(0x150F766E))
                        .border(
                            1.dp,
                            if (pickedMeta != null) Color(0xFF10B981) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            RoundedCornerShape(12.dp)
                        )
                        .clickable(enabled = !isReadingFile && !isUploading) {
                            try {
                                openDocumentLauncher.launch(arrayOf("*/*"))
                            } catch (e: Exception) {
                                errorBanner = SimlabStrings.pick(
                                    lang,
                                    "Pemilih berkas tidak tersedia pada perangkat ini: ${e.message}",
                                    "File picker unavailable on this device: ${e.message}"
                                )
                            }
                        }
                        .padding(14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isReadingFile) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = TealDark)
                        } else {
                            Icon(
                                imageVector = if (pickedMeta != null) Icons.Default.Check else Icons.Default.AttachFile,
                                contentDescription = null,
                                tint = if (pickedMeta != null) Color(0xFF10B981) else TealDark
                            )
                        }
                        Column {
                            Text(
                                text = when {
                                    isReadingFile -> SimlabStrings.pick(lang, "Membaca berkas...", "Reading file...")
                                    pickedMeta != null -> pickedMeta!!.fileName
                                    else -> SimlabStrings.pick(lang, "Pilih Berkas dari HP (Maks. ${uploadPolicy.maxFileSizeLabel})", "Select File from Device (Max ${uploadPolicy.maxFileSizeLabel})")
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (pickedMeta != null) Color(0xFF10B981) else TealDark
                            )
                            Text(
                                text = if (pickedMeta != null) {
                                    SimlabStrings.pick(lang, "Ukuran: ${pickedMeta!!.fileSizeLabel} • Siap diunggah", "Size: ${pickedMeta!!.fileSizeLabel} • Ready to upload")
                                } else {
                                    SimlabStrings.pick(lang, "Ekstensi: ${uploadPolicy.allowedExtensionsSummary}", "Extensions: ${uploadPolicy.allowedExtensionsSummary}")
                                },
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                if (errorBanner != null) {
                    Text(
                        text = errorBanner!!,
                        color = Color(0xFFEF4444),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(SimlabStrings.pick(lang, "Judul Dokumen / SOP", "Document / SOP Title")) },
                    singleLine = true,
                    enabled = !isUploading,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(SimlabStrings.pick(lang, "Ruang Lab Terkait:", "Related Lab Room:"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    labs.forEach { lab ->
                        ConditionFilterChip(
                            label = lab.name,
                            count = null,
                            isSelected = selectedLabId == lab.code,
                            onClick = { if (!isUploading) selectedLabId = lab.code }
                        )
                    }
                }

                Text(SimlabStrings.pick(lang, "Folder Tujuan:", "Destination Folder:"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConditionFilterChip(
                        label = SimlabStrings.pick(lang, "Umum (Tanpa Folder)", "General (No Folder)"),
                        count = null,
                        isSelected = selectedFolderId.isBlank(),
                        onClick = { if (!isUploading) selectedFolderId = "" }
                    )
                    availableFolders.forEach { folder ->
                        ConditionFilterChip(
                            label = buildFolderPathLabel(folder, folderById),
                            count = null,
                            isSelected = selectedFolderId == folder.id,
                            onClick = { if (!isUploading) selectedFolderId = folder.id }
                        )
                    }
                }

                Text(SimlabStrings.pick(lang, "Kategori Dokumen:", "Document Category:"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                if (lockedFolderCategory != null) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Mengikuti kategori folder '${chosenFolder?.name.orEmpty()}': ${lockedFolderCategory.labelFor(lang)}",
                            "Inherits folder '${chosenFolder?.name.orEmpty()}' category: ${lockedFolderCategory.labelFor(lang)}"
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TealDark
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val displayedCats = if (lockedFolderCategory != null) listOf(lockedFolderCategory) else DocumentCategory.entries
                    displayedCats.forEach { cat ->
                        ConditionFilterChip(
                            label = cat.labelFor(lang),
                            count = null,
                            isSelected = selectedCategory == cat,
                            onClick = { if (!isUploading && lockedFolderCategory == null) selectedCategory = cat }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Keterangan Singkat Berkas", "Short File Description")) },
                    enabled = !isUploading,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    SimlabStrings.pick(lang, "Jadwal Peninjauan Ulang (SOP):", "Review Schedule (SOP):"),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        0 to SimlabStrings.pick(lang, "Tanpa Batas", "No Limit"),
                        3 to SimlabStrings.pick(lang, "3 Bulan", "3 Months"),
                        6 to SimlabStrings.pick(lang, "6 Bulan", "6 Months"),
                        12 to SimlabStrings.pick(lang, "1 Tahun", "1 Year")
                    ).forEach { (months, label) ->
                        ConditionFilterChip(
                            label = label,
                            count = null,
                            isSelected = reviewPresetMonths == months,
                            onClick = { if (!isUploading) reviewPresetMonths = months }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isReadingFile && !isUploading && selectedLabId.isNotBlank(),
                onClick = {
                    val meta = pickedMeta
                    val targetFolder = availableFolders.firstOrNull { it.id == selectedFolderId }
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(selectedLabId, labs, userProfile)
                    val computedReviewDueAtMs = if (reviewPresetMonths > 0) {
                        System.currentTimeMillis() + reviewPresetMonths.toLong() * 30L * 24L * 60L * 60L * 1000L
                    } else {
                        0L
                    }
                    val doc = LabDocument(
                        labId = selectedLabId,
                        majorId = scopeMeta.majorId,
                        majorCode = scopeMeta.majorCode,
                        scopeType = scopeMeta.scopeType,
                        folderId = selectedFolderId,
                        folderName = targetFolder?.name.orEmpty(),
                        title = title.ifBlank { meta?.fileName ?: SimlabStrings.pick(lang, "Dokumen SOP Baru", "New SOP Document") },
                        category = selectedCategory.code,
                        description = description.ifBlank { SimlabStrings.pick(lang, "Dokumen resmi ruang lab", "Official lab room document") },
                        fileName = meta?.fileName ?: "dokumen_lab.pdf",
                        fileSize = meta?.fileSizeLabel ?: "Template",
                        mimeType = meta?.mimeType ?: "application/pdf",
                        fileContentBase64 = "",
                        fileSizeBytes = meta?.fileSizeBytes ?: 0L,
                        reviewDueAtMs = computedReviewDueAtMs,
                        isDummyData = false,
                        uploadedBy = userProfile?.id ?: "",
                        uploadedByName = userProfile?.name ?: "Pengelola Lab"
                    )
                    scope.launch {
                        isUploading = true
                        errorBanner = null
                        val res = try {
                            documentRepository.addDocumentFromFile(doc, meta?.tempFile)
                        } finally {
                            meta?.tempFile?.delete()
                        }
                        isUploading = false
                        if (res.isSuccess) {
                            onUploaded(doc, res.getOrDefault(""))
                        } else {
                            errorBanner = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mengunggah dokumen.", "Failed to upload document.")
                            Toast.makeText(context, errorBanner, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                if (isUploading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(SimlabStrings.pick(lang, "Mengunggah...", "Uploading..."))
                } else {
                    Text(SimlabStrings.save(lang))
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isUploading,
                onClick = {
                    pickedMeta?.tempFile?.delete()
                    onDismiss()
                }
            ) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
