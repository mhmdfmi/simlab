package com.example.ui.components.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.LabDocument
import com.example.data.model.shared.Lab
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.DocumentFileTypeFilter
import com.example.util.DocumentSortOption

/**
 * Satu baris chip Filter ringkas: chip pemicu Filter (dengan jumlah aktif)
 * diikuti chip filter aktif yang dapat ditutup langsung.
 */
@Composable
fun RowScope.DocumentsFilterChipRow(
    activeFilterCount: Int,
    activeLabChipLabel: String?,
    activeCategoryChipLabel: String?,
    activeFileTypeChipLabel: String?,
    onOpenFilterSheet: () -> Unit,
    onClearLabFilter: () -> Unit,
    onClearCategoryFilter: () -> Unit,
    onClearFileTypeFilter: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val hasActiveFilters = activeFilterCount > 0

    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(if (hasActiveFilters) primary else MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (hasActiveFilters) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                shape = RoundedCornerShape(999.dp)
            )
            .semantics { selected = hasActiveFilters }
            .clickable(onClick = onOpenFilterSheet)
            .padding(horizontal = 13.dp, vertical = 7.dp)
            .testTag("btn_filter_documents"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Tune,
            contentDescription = null,
            tint = if (hasActiveFilters) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = if (hasActiveFilters) {
                SimlabStrings.pick(lang, "Filter ($activeFilterCount)", "Filter ($activeFilterCount)")
            } else {
                SimlabStrings.pick(lang, "Filter", "Filter")
            },
            color = if (hasActiveFilters) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.5.sp,
            fontWeight = if (hasActiveFilters) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            softWrap = false
        )
    }

    if (!activeLabChipLabel.isNullOrBlank()) {
        ActiveFilterDismissChip(
            label = activeLabChipLabel,
            onDismiss = onClearLabFilter,
            testTag = "chip_clear_doc_lab"
        )
    }
    if (!activeCategoryChipLabel.isNullOrBlank()) {
        ActiveFilterDismissChip(
            label = activeCategoryChipLabel,
            onDismiss = onClearCategoryFilter,
            testTag = "chip_clear_doc_category"
        )
    }
    if (!activeFileTypeChipLabel.isNullOrBlank()) {
        ActiveFilterDismissChip(
            label = activeFileTypeChipLabel,
            onDismiss = onClearFileTypeFilter,
            testTag = "chip_clear_doc_filetype"
        )
    }
}

@Composable
private fun ActiveFilterDismissChip(
    label: String,
    onDismiss: () -> Unit,
    testTag: String
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(primary.copy(alpha = 0.14f))
            .border(1.dp, primary.copy(alpha = 0.55f), RoundedCornerShape(999.dp))
            .clickable(
                onClickLabel = SimlabStrings.pick(lang, "Hapus filter $label", "Remove filter $label"),
                onClick = onDismiss
            )
            .padding(start = 12.dp, end = 9.dp, top = 7.dp, bottom = 7.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = label,
            color = primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
        Icon(
            imageVector = Icons.Default.Close,
            contentDescription = SimlabStrings.pick(lang, "Hapus filter $label", "Remove filter $label"),
            tint = primary,
            modifier = Modifier.size(13.dp)
        )
    }
}

/**
 * Header ringkas Documents untuk pemakaian mandiri atau pengujian komponen:
 * menampilkan judul, pencarian, satu baris chip Filter (membuka bottom sheet),
 * dan baris urutkan.
 */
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
    var showFilterSheet by remember { mutableStateOf(false) }

    val defaultLabFilter = remember(isPermanentCreator, scopedLabs) {
        if (isPermanentCreator) "ALL" else (scopedLabs.firstOrNull()?.code ?: "__NO_LAB__")
    }
    val labChipLabel = if (activeLabFilter != defaultLabFilter && activeLabFilter.isNotBlank()) {
        if (activeLabFilter == "ALL") {
            SimlabStrings.allLabRooms(lang)
        } else {
            scopedLabs.firstOrNull { it.code == activeLabFilter }?.name ?: activeLabFilter
        }
    } else null
    val categoryChipLabel = selectedCategoryFilter?.let { code ->
        DocumentCategory.fromCode(code).shortLabelFor(lang)
    }
    val fileTypeChipLabel = selectedFileTypeFilter
        .takeIf { it != DocumentFileTypeFilter.ALL }
        ?.labelFor(lang)
    val activeFilterCount = listOf(labChipLabel, categoryChipLabel, fileTypeChipLabel).count { it != null }

    Column(modifier = Modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(12.dp))
        SimlabPageHeader(
            title = SimlabStrings.pick(lang, "Dokumen & SOP Ruang Lab", "Lab Room Documents & SOPs"),
            subtitle = if (!isPermanentCreator && !activeMajorLabel.isNullOrBlank()) {
                SimlabStrings.pick(lang, "Jurusan $activeMajorLabel", "$activeMajorLabel Major")
            } else null,
            leadingIcon = Icons.Default.Description
        )

        if (currentOpenFolder != null) {
            Spacer(modifier = Modifier.height(10.dp))
            FolderBreadcrumbBar(
                breadcrumbs = breadcrumbs,
                onNavigateRoot = { onSelectFolderFilter(null) },
                onNavigateFolder = { onSelectFolderFilter(it.id) }
            )
            if (currentOpenFolder.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = currentOpenFolder.description,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        SimlabSearchFilterBar(
            query = searchQuery,
            onQueryChanged = onSearchQueryChange,
            placeholder = SimlabStrings.pick(lang, "Cari folder atau dokumen...", "Search folders or documents..."),
            inputTestTag = "input_search_docs"
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clipToBounds()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            DocumentsFilterChipRow(
                activeFilterCount = activeFilterCount,
                activeLabChipLabel = labChipLabel,
                activeCategoryChipLabel = categoryChipLabel,
                activeFileTypeChipLabel = fileTypeChipLabel,
                onOpenFilterSheet = { showFilterSheet = true },
                onClearLabFilter = { onSelectLabFilter(defaultLabFilter) },
                onClearCategoryFilter = { onSelectCategoryFilter(null) },
                onClearFileTypeFilter = { onSelectFileTypeFilter(DocumentFileTypeFilter.ALL) }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SimlabSortMenuChip(
                options = DocumentSortOption.entries,
                selectedOption = selectedSortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = onSelectSortOption,
                testTag = "btn_sort_documents"
            )
        }
    }

    if (showFilterSheet) {
        DocumentFilterSheet(
            isPermanentCreator = isPermanentCreator,
            scopedLabs = scopedLabs,
            defaultLabFilter = defaultLabFilter,
            activeLabFilter = activeLabFilter,
            selectedCategoryFilter = selectedCategoryFilter,
            selectedFileTypeFilter = selectedFileTypeFilter,
            docs = docs,
            currentFolderId = selectedFolderFilter.orEmpty(),
            folderById = folderById,
            searchQuery = searchQuery,
            folderHasLoaded = true,
            onApply = { lab, category, fileType ->
                onSelectLabFilter(lab)
                onSelectCategoryFilter(category)
                onSelectFileTypeFilter(fileType)
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false }
        )
    }
}

@Composable
fun DocumentsErrorBanner(
    errorMessage: String,
    isRecovering: Boolean,
    onRecoverClick: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val errorColor = MaterialTheme.colorScheme.error
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(errorColor.copy(alpha = 0.12f))
            .border(1.dp, errorColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .padding(14.dp)
            .testTag("banner_docs_error")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = errorColor, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = SimlabStrings.pick(lang, "Gagal Memuat Dokumen", "Failed to Load Documents"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = errorColor
                )
            }
            Text(
                text = SimlabStrings.localizeMessage(errorMessage, lang),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onRecoverClick,
                enabled = !isRecovering,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("btn_recover_docs_cache")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRecovering) {
                        SimlabStrings.pick(lang, "Memuat Ulang...", "Refreshing...")
                    } else {
                        SimlabStrings.refresh(lang)
                    },
                    fontSize = 12.sp
                )
            }
        }
    }
}
