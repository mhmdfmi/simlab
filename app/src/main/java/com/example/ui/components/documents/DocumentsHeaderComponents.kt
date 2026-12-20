package com.example.ui.components.documents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileOpen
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.DocumentFileTypeFilter
import com.example.util.DocumentSortOption
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSortMenuChip

@Composable
fun DocumentsHeaderSection(
    isPermanentCreator: Boolean,
    activeMajorLabel: String?,
    canCreateContent: Boolean,
    isCreatorWeb: Boolean,
    currentOpenFolder: DocumentFolder?,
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
    onNavigateToDocumentManagement: () -> Unit,
    selectedSortOption: DocumentSortOption = DocumentSortOption.NEWEST,
    onSelectSortOption: (DocumentSortOption) -> Unit = {},
    selectedFileTypeFilter: DocumentFileTypeFilter = DocumentFileTypeFilter.ALL,
    onSelectFileTypeFilter: (DocumentFileTypeFilter) -> Unit = {},
    onOpenDeviceFileClick: (() -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val docCountsByFolder = remember(docs) { docs.groupingBy { it.folderId }.eachCount() }
    val docCountsByCategory = remember(docs) { docs.groupingBy { it.category }.eachCount() }
    val unfiledDocCount = remember(docs) { docs.count { it.folderId.isBlank() } }

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(12.dp))
        SimlabPageHeader(
            title = SimlabStrings.pick(lang, "Dokumen & SOP Ruang Lab", "Lab Room Documents & SOPs"),
            subtitle = if (!isPermanentCreator && !activeMajorLabel.isNullOrBlank()) SimlabStrings.pick(lang, "Jurusan $activeMajorLabel", "$activeMajorLabel Major") else null,
            leadingIcon = Icons.Default.Description
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (canCreateContent) {
                OutlinedButton(
                    onClick = onCreateFolderClick,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("btn_add_folder_user")
                ) {
                    Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (currentOpenFolder != null) SimlabStrings.pick(lang, "Subfolder", "Subfolder") else SimlabStrings.pick(lang, "Folder Baru", "New Folder"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (isCreatorWeb) {
                OutlinedButton(
                    onClick = onNavigateToDocumentManagement,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp).testTag("btn_manage_doc_settings")
                ) {
                    Icon(Icons.Default.FolderShared, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Kelola Akses", "Manage Access"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (onOpenDeviceFileClick != null) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenDeviceFileClick,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_open_device_file")
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = SimlabStrings.pick(lang, "Buka File dari Perangkat", "Open File from Device"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            placeholder = { Text(SimlabStrings.pick(lang, "Cari folder atau dokumen...", "Search folders or documents..."), fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Clear, contentDescription = SimlabStrings.pick(lang, "Hapus Pencarian", "Clear Search"))
                    }
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_search_docs"),
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clipToBounds().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isPermanentCreator) {
                ConditionFilterChip(
                    label = SimlabStrings.allLabRooms(lang),
                    count = null,
                    isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(),
                    onClick = { onSelectLabFilter("ALL") }
                )
            } else if (scopedLabs.size > 1) {
                ConditionFilterChip(
                    label = SimlabStrings.allLabRooms(lang),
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
            modifier = Modifier.fillMaxWidth().clipToBounds().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = SimlabStrings.pick(lang, "Semua Folder", "All Folders"),
                count = docs.size,
                isSelected = selectedFolderFilter == null,
                onClick = { onSelectFolderFilter(null) }
            )
            ConditionFilterChip(
                label = SimlabStrings.pick(lang, "Umum", "General"),
                count = unfiledDocCount,
                isSelected = selectedFolderFilter == "",
                onClick = { onSelectFolderFilter("") }
            )
            visibleFolders.forEach { folder ->
                ConditionFilterChip(
                    label = buildFolderPathLabel(folder, folderById),
                    count = docCountsByFolder[folder.id] ?: 0,
                    isSelected = selectedFolderFilter == folder.id,
                    onClick = { onSelectFolderFilter(folder.id) }
                )
            }
        }

        AnimatedVisibility(
            visible = currentOpenFolder != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column {
                Spacer(modifier = Modifier.height(8.dp))
                FolderBreadcrumbBar(
                    breadcrumbs = breadcrumbs,
                    onNavigateRoot = { onSelectFolderFilter(null) },
                    onNavigateFolder = { onSelectFolderFilter(it.id) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clipToBounds().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = SimlabStrings.pick(lang, "Semua Kategori", "All Categories"),
                count = docs.size,
                isSelected = selectedCategoryFilter == null,
                onClick = { onSelectCategoryFilter(null) }
            )
            DocumentCategory.entries.forEach { cat ->
                ConditionFilterChip(
                    label = cat.labelFor(lang),
                    count = docCountsByCategory[cat.code] ?: 0,
                    isSelected = selectedCategoryFilter == cat.code,
                    onClick = { onSelectCategoryFilter(cat.code) }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().clipToBounds().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimlabSortMenuChip(
                options = DocumentSortOption.entries,
                selectedOption = selectedSortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = onSelectSortOption,
                testTag = "btn_sort_documents"
            )
            DocumentFileTypeFilter.entries.forEach { fileType ->
                ConditionFilterChip(
                    label = fileType.labelFor(lang),
                    count = null,
                    isSelected = selectedFileTypeFilter == fileType,
                    onClick = { onSelectFileTypeFilter(fileType) }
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
    val lang = LocalAppLanguage.current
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
                Text(SimlabStrings.pick(lang, "Gagal Memuat Dokumen", "Failed to Load Documents"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
            }
            Text(SimlabStrings.localizeMessage(errorMessage, lang), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = onRecoverClick,
                enabled = !isRecovering,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("btn_recover_docs_cache")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRecovering) SimlabStrings.pick(lang, "Memuat Ulang...", "Refreshing...") else SimlabStrings.refresh(lang),
                    fontSize = 12.sp
                )
            }
        }
    }
}
