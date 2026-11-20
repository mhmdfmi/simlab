package com.example.ui.components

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
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentFolder
import com.example.data.model.DocumentUploadPolicy
import com.example.data.model.Lab
import com.example.data.model.LabDocument
import com.example.data.model.UserProfile
import com.example.data.repository.DocumentRepository
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.TealDark
import com.example.util.DocumentUriTransferHelper
import com.example.util.PickedDocumentMeta
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditDocDialog(
    doc: LabDocument,
    labs: List<Lab>,
    folders: List<DocumentFolder> = emptyList(),
    uploadPolicy: DocumentUploadPolicy = DocumentUploadPolicy(),
    documentRepository: DocumentRepository,
    userProfile: UserProfile? = null,
    onDismiss: () -> Unit,
    onUpdated: (LabDocument) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(doc.title) }
    var description by remember { mutableStateOf(doc.description) }
    var selectedLabId by remember { mutableStateOf(doc.labId) }
    var selectedFolderId by remember { mutableStateOf(doc.folderId) }
    var selectedCategory by remember { mutableStateOf(doc.documentCategory) }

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
                    Toast.makeText(context, "Berkas pengganti siap: ${meta.fileName} (${meta.fileSizeLabel})", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    errorBanner = err.message ?: "Gagal membaca berkas."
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
        title = { Text("Edit Dokumen Lab", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val displayName = pickedMeta?.fileName ?: doc.fileName
                val displaySize = pickedMeta?.fileSizeLabel ?: doc.fileSize

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (pickedMeta != null) Color(0x1510B981) else Color(0x150F766E))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable(enabled = !isReadingFile && !isUploading) {
                            try {
                                openDocumentLauncher.launch(arrayOf("*/*"))
                            } catch (e: Exception) {
                                errorBanner = "Pemilih berkas tidak tersedia pada perangkat ini: ${e.message}"
                            }
                        }
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isReadingFile) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = TealDark)
                        } else {
                            Icon(imageVector = Icons.Default.AttachFile, contentDescription = null, tint = TealDark)
                        }
                        Column {
                            Text(
                                text = when {
                                    isReadingFile -> "Membaca berkas..."
                                    pickedMeta != null -> "Berkas Baru: $displayName"
                                    displayName.isNotBlank() -> "Ganti: $displayName"
                                    else -> "Pilih Berkas Baru (Maks. ${uploadPolicy.maxFileSizeLabel})"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TealDark
                            )
                            Text(
                                text = "Ukuran: $displaySize • Ekstensi: ${uploadPolicy.allowedExtensionsSummary}",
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
                    label = { Text("Judul Dokumen") },
                    singleLine = true,
                    enabled = !isUploading,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Laboratorium Terkait:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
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

                Text("Folder Tujuan:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConditionFilterChip(
                        label = "Umum (Tanpa Folder)",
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

                Text("Kategori Dokumen:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                if (lockedFolderCategory != null && chosenFolder != null) {
                    Text(
                        text = "Mengikuti kategori folder '${chosenFolder.name}': ${lockedFolderCategory.displayName}",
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
                            label = cat.displayName,
                            count = null,
                            isSelected = selectedCategory == cat,
                            onClick = { if (!isUploading && lockedFolderCategory == null) selectedCategory = cat }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Keterangan Singkat") },
                    enabled = !isUploading,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isReadingFile && !isUploading,
                onClick = {
                    val meta = pickedMeta
                    val targetFolder = availableFolders.firstOrNull { it.id == selectedFolderId }
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(selectedLabId, labs, userProfile)
                    val updated = doc.copy(
                        title = title.ifBlank { doc.title },
                        description = description.ifBlank { doc.description },
                        labId = selectedLabId,
                        majorId = scopeMeta.majorId,
                        majorCode = scopeMeta.majorCode,
                        scopeType = scopeMeta.scopeType,
                        folderId = selectedFolderId,
                        folderName = targetFolder?.name.orEmpty(),
                        category = selectedCategory.code,
                        fileName = meta?.fileName ?: doc.fileName,
                        fileSize = meta?.fileSizeLabel ?: doc.fileSize,
                        mimeType = meta?.mimeType ?: doc.mimeType,
                        fileSizeBytes = meta?.fileSizeBytes ?: doc.fileSizeBytes
                    )
                    scope.launch {
                        isUploading = true
                        errorBanner = null
                        val res = try {
                            documentRepository.updateDocumentFromFile(updated, meta?.tempFile)
                        } finally {
                            meta?.tempFile?.delete()
                        }
                        isUploading = false
                        if (res.isSuccess) {
                            onUpdated(updated)
                        } else {
                            errorBanner = res.exceptionOrNull()?.message ?: "Gagal memperbarui dokumen."
                            Toast.makeText(context, errorBanner, Toast.LENGTH_LONG).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                if (isUploading) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Menyimpan...")
                } else {
                    Text("Simpan Perubahan")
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
                Text("Batal")
            }
        }
    )
}
