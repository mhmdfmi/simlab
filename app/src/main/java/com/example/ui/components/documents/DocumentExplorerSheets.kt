package com.example.ui.components.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.LabDocument
import com.example.data.model.shared.Lab
import com.example.ui.components.shared.ConditionFilterChip
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.DocumentFileTypeFilter
import com.example.util.RecordSortUtils

/**
 * Label kategori ringkas untuk baris berkas agar informasi tetap mudah dipindai.
 */
fun DocumentCategory.shortLabelFor(lang: AppLanguage): String = when (this) {
    DocumentCategory.SOP -> "SOP"
    DocumentCategory.BERITA_ACARA -> SimlabStrings.pick(lang, "Berita Acara", "Minutes")
    DocumentCategory.PANDUAN -> SimlabStrings.pick(lang, "Panduan", "Guide")
    DocumentCategory.TATA_TERTIB -> SimlabStrings.pick(lang, "Tata Tertib", "Rules")
}

/**
 * Warna aksen adaptif untuk subfolder agar kontras tetap jelas di mode terang maupun gelap.
 */
@Composable
fun rememberSubfolderAccentColor(): Color {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (isDark) Color(0xFFA78BFA) else Color(0xFF7C3AED)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DocumentFilterSheet(
    isPermanentCreator: Boolean,
    scopedLabs: List<Lab>,
    defaultLabFilter: String,
    activeLabFilter: String,
    selectedCategoryFilter: String?,
    selectedFileTypeFilter: DocumentFileTypeFilter,
    docs: List<LabDocument>,
    currentFolderId: String,
    folderById: Map<String, DocumentFolder>,
    searchQuery: String,
    folderHasLoaded: Boolean,
    onApply: (labFilter: String, categoryFilter: String?, fileTypeFilter: DocumentFileTypeFilter) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var draftLabFilter by remember(activeLabFilter) { mutableStateOf(activeLabFilter) }
    var draftCategoryFilter by remember(selectedCategoryFilter) { mutableStateOf(selectedCategoryFilter) }
    var draftFileTypeFilter by remember(selectedFileTypeFilter) { mutableStateOf(selectedFileTypeFilter) }

    val draftLabDocs = remember(docs, draftLabFilter) {
        if (draftLabFilter == "ALL" || draftLabFilter.isBlank()) {
            docs
        } else {
            docs.filter { it.labId == draftLabFilter }
        }
    }
    val categoryCounts = remember(draftLabDocs) {
        draftLabDocs.groupingBy { it.category }.eachCount()
    }
    val liveMatchCount = remember(
        draftLabDocs,
        draftCategoryFilter,
        draftFileTypeFilter,
        currentFolderId,
        folderById,
        searchQuery,
        folderHasLoaded
    ) {
        val isResultMode = searchQuery.isNotBlank() ||
            draftCategoryFilter != null ||
            draftFileTypeFilter != DocumentFileTypeFilter.ALL
        draftLabDocs.count { doc ->
            val matchCat = draftCategoryFilter == null || doc.category == draftCategoryFilter
            val matchFolder = when {
                isResultMode -> currentFolderId.isBlank() ||
                    getFolderBreadcrumbs(doc.folderId, folderById).any { it.id == currentFolderId }
                currentFolderId.isBlank() -> doc.folderId.isBlank() ||
                    (folderHasLoaded && doc.folderId !in folderById)
                else -> doc.folderId == currentFolderId
            }
            val matchType = RecordSortUtils.matchesDocumentFileType(doc, draftFileTypeFilter)
            val matchSearch = searchQuery.isBlank() ||
                doc.title.contains(searchQuery, ignoreCase = true) ||
                doc.description.contains(searchQuery, ignoreCase = true) ||
                doc.labId.contains(searchQuery, ignoreCase = true) ||
                doc.fileName.contains(searchQuery, ignoreCase = true) ||
                doc.folderName.contains(searchQuery, ignoreCase = true)
            matchCat && matchFolder && matchType && matchSearch
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = SimlabStrings.pick(lang, "Filter", "Filter"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                TextButton(
                    onClick = {
                        draftLabFilter = defaultLabFilter
                        draftCategoryFilter = null
                        draftFileTypeFilter = DocumentFileTypeFilter.ALL
                    },
                    modifier = Modifier.testTag("btn_reset_doc_filters")
                ) {
                    Text(
                        text = SimlabStrings.pick(lang, "Reset", "Reset"),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (isPermanentCreator || scopedLabs.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = SimlabStrings.labRoom(lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isPermanentCreator || scopedLabs.size > 1) {
                                ConditionFilterChip(
                                    label = SimlabStrings.pick(lang, "Semua", "All"),
                                    isSelected = draftLabFilter == "ALL" || draftLabFilter.isBlank(),
                                    onClick = { draftLabFilter = "ALL" }
                                )
                            }
                            scopedLabs.forEach { lab ->
                                ConditionFilterChip(
                                    label = lab.name,
                                    isSelected = draftLabFilter == lab.code,
                                    onClick = { draftLabFilter = lab.code }
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Kategori", "Category"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ConditionFilterChip(
                            label = SimlabStrings.pick(lang, "Semua", "All"),
                            isSelected = draftCategoryFilter == null,
                            onClick = { draftCategoryFilter = null }
                        )
                        DocumentCategory.entries.forEach { category ->
                            ConditionFilterChip(
                                label = category.shortLabelFor(lang),
                                count = categoryCounts[category.code] ?: 0,
                                isSelected = draftCategoryFilter == category.code,
                                onClick = { draftCategoryFilter = category.code }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Tipe berkas", "File type"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DocumentFileTypeFilter.entries.forEach { fileType ->
                            ConditionFilterChip(
                                label = fileType.labelFor(lang),
                                isSelected = draftFileTypeFilter == fileType,
                                onClick = { draftFileTypeFilter = fileType }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = { onApply(draftLabFilter, draftCategoryFilter, draftFileTypeFilter) },
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_apply_doc_filters")
            ) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Tampilkan $liveMatchCount berkas",
                        "Show $liveMatchCount file(s)"
                    ),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentActionSheet(
    doc: LabDocument,
    allowExport: Boolean,
    canManage: Boolean,
    onPreview: () -> Unit,
    onDownload: () -> Unit,
    onShowDetail: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val primary = MaterialTheme.colorScheme.primary
    val error = MaterialTheme.colorScheme.error

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = doc.title,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = listOfNotNull(
                            if (doc.labId == "ALL") SimlabStrings.allLabRooms(lang) else doc.labId.ifBlank { null },
                            doc.documentCategory.shortLabelFor(lang),
                            doc.fileSize.ifBlank { null }
                        ).joinToString(" • "),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            )

            ExplorerSheetActionRow(
                icon = Icons.Default.Visibility,
                label = SimlabStrings.pick(lang, "Pratinjau", "Preview"),
                tint = primary,
                testTag = "btn_sheet_preview_doc_${doc.id}",
                onClick = {
                    onDismiss()
                    onPreview()
                }
            )
            if (allowExport) {
                ExplorerSheetActionRow(
                    icon = Icons.Default.Download,
                    label = SimlabStrings.pick(lang, "Unduh", "Download"),
                    tint = primary,
                    testTag = "btn_sheet_download_doc_${doc.id}",
                    onClick = {
                        onDismiss()
                        onDownload()
                    }
                )
            }
            ExplorerSheetActionRow(
                icon = Icons.Default.Info,
                label = SimlabStrings.pick(lang, "Detail", "Details"),
                tint = MaterialTheme.colorScheme.onSurface,
                testTag = "btn_sheet_detail_doc_${doc.id}",
                onClick = {
                    onDismiss()
                    onShowDetail()
                }
            )
            if (canManage) {
                ExplorerSheetActionRow(
                    icon = Icons.Default.Edit,
                    label = SimlabStrings.pick(lang, "Edit", "Edit"),
                    tint = MaterialTheme.colorScheme.onSurface,
                    testTag = "btn_sheet_edit_doc_${doc.id}",
                    onClick = {
                        onDismiss()
                        onEdit()
                    }
                )
                ExplorerSheetActionRow(
                    icon = Icons.Default.Delete,
                    label = SimlabStrings.delete(lang),
                    tint = error,
                    testTag = "btn_sheet_delete_doc_${doc.id}",
                    onClick = {
                        onDismiss()
                        onDelete()
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderActionSheet(
    folder: DocumentFolder,
    childFolderCount: Int,
    docCount: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isSubfolder = folder.parentFolderId.isNotBlank()
    val accent = if (isSubfolder) rememberSubfolderAccentColor() else MaterialTheme.colorScheme.primary
    val hasContent = childFolderCount > 0 || docCount > 0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Folder,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = folder.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (hasContent) {
                            SimlabStrings.pick(
                                lang,
                                "$childFolderCount subfolder • $docCount dokumen",
                                "$childFolderCount subfolder(s) • $docCount doc(s)"
                            )
                        } else {
                            SimlabStrings.pick(lang, "Kosong", "Empty")
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 6.dp),
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
            )

            ExplorerSheetActionRow(
                icon = Icons.Default.Edit,
                label = SimlabStrings.pick(lang, "Edit", "Edit"),
                tint = MaterialTheme.colorScheme.onSurface,
                testTag = "btn_edit_user_folder_${folder.name}",
                onClick = {
                    onDismiss()
                    onEdit()
                }
            )
            ExplorerSheetActionRow(
                icon = Icons.Default.Delete,
                label = SimlabStrings.delete(lang),
                tint = MaterialTheme.colorScheme.error,
                testTag = "btn_delete_user_folder_${folder.name}",
                onClick = {
                    onDismiss()
                    onDelete()
                }
            )
        }
    }
}

@Composable
private fun ExplorerSheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = tint
        )
    }
}
