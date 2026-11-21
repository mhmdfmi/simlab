package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentFolder
import com.example.data.model.DocumentUploadPolicy
import com.example.data.model.Lab
import com.example.data.model.LabDocument
import com.example.ui.theme.TealDark

@Composable
fun DocumentsHeaderSection(
    isPermanentCreator: Boolean,
    activeMajorLabel: String?,
    canCreateContent: Boolean,
    isCreatorWeb: Boolean,
    currentOpenFolder: DocumentFolder?,
    uploadPolicy: DocumentUploadPolicy,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    scopedLabs: List<Lab>,
    activeLabFilter: String,
    onSelectLabFilter: (String) -> Unit,
    docs: List<LabDocument>,
    visibleFolders: List<DocumentFolder>,
    folderById: Map<String, DocumentFolder>,
    selectedFolderFilter: String?,
    onSelectFolderFilter: (String?) -> Unit,
    breadcrumbs: List<DocumentFolder>,
    selectedCategoryFilter: String?,
    onSelectCategoryFilter: (String?) -> Unit,
    onCreateFolderClick: () -> Unit,
    onNavigateToDocumentManagement: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "Dokumen & SOP Laboratorium",
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = if (!isPermanentCreator && !activeMajorLabel.isNullOrBlank()) {
                "Arsip & SOP Jurusan $activeMajorLabel. Folder/file pengguna lain bersifat baca saja."
            } else {
                "Pusat berkas & folder per lab. Folder/file buatan pengguna lain hanya dapat dibaca atau diunduh."
            },
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canCreateContent) {
                OutlinedButton(
                    onClick = onCreateFolderClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("btn_add_folder_user")
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (currentOpenFolder != null) "Buat Subfolder" else "Buat Folder Baru",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TealDark
                    )
                }
            }
            if (isCreatorWeb) {
                OutlinedButton(
                    onClick = onNavigateToDocumentManagement,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).testTag("btn_manage_doc_settings")
                ) {
                    Icon(Icons.Default.FolderShared, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pengaturan Akses & Ekstensi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TealDark, maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x120284C7))
                .border(1.dp, Color(0x350284C7), RoundedCornerShape(10.dp))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Aturan Upload: Maks. ${uploadPolicy.maxFileSizeLabel} (Batas Sistem 8 MB) • Ekstensi: ${uploadPolicy.allowedExtensionsSummary}",
                fontSize = 10.sp,
                color = Color(0xFF0369A1),
                fontWeight = FontWeight.Medium,
                lineHeight = 14.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text("Cari folder, judul dokumen, panduan, atau SOP...", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = "Hapus Pencarian")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_search_docs"),
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isPermanentCreator) {
                ConditionFilterChip(
                    label = "Semua Lab",
                    count = null,
                    isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(),
                    onClick = { onSelectLabFilter("ALL") }
                )
            } else if (scopedLabs.size > 1) {
                ConditionFilterChip(
                    label = "Semua Lab Saya",
                    count = null,
                    isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(),
                    onClick = { onSelectLabFilter("ALL") }
                )
            }
            scopedLabs.forEach { lab ->
                ConditionFilterChip(
                    label = lab.name,
                    count = null,
                    isSelected = activeLabFilter == lab.code,
                    onClick = { onSelectLabFilter(lab.code) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = "Semua Folder",
                count = docs.size,
                isSelected = selectedFolderFilter == null,
                onClick = { onSelectFolderFilter(null) }
            )
            ConditionFilterChip(
                label = "Umum",
                count = docs.count { it.folderId.isBlank() },
                isSelected = selectedFolderFilter == "",
                onClick = { onSelectFolderFilter("") }
            )
            visibleFolders.forEach { folder ->
                ConditionFilterChip(
                    label = buildFolderPathLabel(folder, folderById),
                    count = docs.count { it.folderId == folder.id },
                    isSelected = selectedFolderFilter == folder.id,
                    onClick = { onSelectFolderFilter(folder.id) }
                )
            }
        }

        if (currentOpenFolder != null) {
            Spacer(modifier = Modifier.height(8.dp))
            FolderBreadcrumbBar(
                breadcrumbs = breadcrumbs,
                onNavigateRoot = { onSelectFolderFilter(null) },
                onNavigateFolder = { onSelectFolderFilter(it.id) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = "Semua Kategori",
                count = docs.size,
                isSelected = selectedCategoryFilter == null,
                onClick = { onSelectCategoryFilter(null) }
            )
            DocumentCategory.entries.forEach { cat ->
                ConditionFilterChip(
                    label = cat.displayName,
                    count = docs.count { it.category == cat.code },
                    isSelected = selectedCategoryFilter == cat.code,
                    onClick = { onSelectCategoryFilter(cat.code) }
                )
            }
        }
    }
}

@Composable
fun DocumentsErrorBanner(
    errorMessage: String,
    isRecovering: Boolean,
    onRecoverClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x18EF4444))
            .border(1.dp, Color(0x45EF4444), RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("banner_docs_error")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Gagal Memuat Folder / Dokumen", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
            }
            Text(errorMessage, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = onRecoverClick,
                enabled = !isRecovering,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("btn_recover_docs_cache")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRecovering) "Memuat Ulang..." else "Pulihkan Cache & Muat Ulang",
                    fontSize = 12.sp
                )
            }
        }
    }
}
