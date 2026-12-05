package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DocumentFolder
import com.example.data.model.DocumentUploadPolicy
import com.example.data.model.Lab
import com.example.data.model.LabDocument
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.DocumentListState
import com.example.data.repository.DocumentPolicyRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.FolderListState
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.AccessibleFolderCard
import com.example.ui.components.DocumentItemCard
import com.example.ui.components.DocumentsDialogHost
import com.example.ui.components.DocumentsErrorBanner
import com.example.ui.components.DocumentsHeaderSection
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.buildFolderPathLabel
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.getFolderBreadcrumbs
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.util.DocumentUriTransferHelper
import kotlinx.coroutines.launch

@Composable
fun DocumentsScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    documentRepository: DocumentRepository,
    documentPolicyRepository: DocumentPolicyRepository,
    auditRepository: AuditRepository,
    onNavigateToDocumentManagement: () -> Unit = {},
    majors: List<SchoolMajor> = emptyList(),
    isReadOnlyMaintenance: Boolean = false
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val isPermanentCreator = userProfile?.isPermanentCreatorWeb == true
    val isCreatorWeb = userProfile?.canManageDocumentSettings == true

    val scopedLabs = remember(labs, userProfile) { MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs) }
    val allowedLabIds = remember(labs, userProfile) { MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs) }
    val canCreateContent = userProfile != null && !userProfile.banned && scopedLabs.isNotEmpty() && !isReadOnlyMaintenance
    val canChooseAllLabs = isPermanentCreator

    var activeLabFilter by remember(selectedLabId) { mutableStateOf(selectedLabId) }
    LaunchedEffect(selectedLabId, scopedLabs, isPermanentCreator) {
        if (!isPermanentCreator && (activeLabFilter == "ALL" || activeLabFilter.isBlank() || scopedLabs.none { it.code == activeLabFilter })) {
            activeLabFilter = scopedLabs.firstOrNull()?.code ?: "__NO_LAB__"
        }
    }
    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var selectedFolderFilter by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isRecoveringCache by remember { mutableStateOf(false) }

    var showAddDialog by remember { mutableStateOf(false) }
    var docToEdit by remember { mutableStateOf<LabDocument?>(null) }
    var docToDelete by remember { mutableStateOf<LabDocument?>(null) }
    var docDetailToShow by remember { mutableStateOf<LabDocument?>(null) }
    var isDownloadingId by remember { mutableStateOf<String?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderToEdit by remember { mutableStateOf<DocumentFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<DocumentFolder?>(null) }

    val foldersFlow = remember(documentPolicyRepository, userProfile, allowedLabIds, labs, reloadNonce) {
        documentPolicyRepository.observeAccessibleFoldersState(userProfile, allowedLabIds ?: emptyList(), labs)
    }
    val folderState by foldersFlow.collectAsStateWithLifecycle(initialValue = FolderListState())
    val accessibleFolders = remember(folderState.folders, userProfile, labs) {
        MultiMajorScopePolicy.filterScopedFolders(folderState.folders, userProfile, labs)
    }
    val uploadPolicyFlow = remember(documentPolicyRepository, reloadNonce) {
        documentPolicyRepository.observeUploadPolicy()
    }
    val uploadPolicy by uploadPolicyFlow.collectAsStateWithLifecycle(initialValue = DocumentUploadPolicy())

    val accessibleFolderIdsParam = remember(isPermanentCreator, accessibleFolders) {
        if (isPermanentCreator) null else accessibleFolders.map { it.id }
    }
    val availableLabCodes = remember(scopedLabs) { scopedLabs.map { it.code } }

    val docsFlow = remember(
        documentRepository,
        activeLabFilter,
        allowedLabIds,
        accessibleFolderIdsParam,
        availableLabCodes,
        userProfile,
        reloadNonce
    ) {
        documentRepository.observeDocumentsState(
            labIdFilter = activeLabFilter,
            allowedLabIds = allowedLabIds,
            accessibleFolderIds = accessibleFolderIdsParam,
            availableLabCodes = availableLabCodes,
            userMajorId = userProfile?.assignedMajorId,
            userProfile = userProfile
        )
    }
    val docState by docsFlow.collectAsStateWithLifecycle(initialValue = DocumentListState())

    val docs = remember(docState.documents, userProfile, labs) {
        MultiMajorScopePolicy.filterScopedDocuments(docState.documents, userProfile, labs)
    }
    val visibleFolders = remember(accessibleFolders, activeLabFilter, selectedCategoryFilter) {
        accessibleFolders.filter { folder ->
            val matchLab = activeLabFilter == "ALL" || activeLabFilter.isBlank() || folder.labId == "ALL" || folder.labId == activeLabFilter
            val matchCat = selectedCategoryFilter == null || folder.matchesCategory(selectedCategoryFilter!!)
            matchLab && matchCat
        }
    }
    val folderById = remember(accessibleFolders) { accessibleFolders.associateBy { it.id } }
    val visibleFolderIds = remember(visibleFolders) { visibleFolders.map { it.id }.toSet() }

    LaunchedEffect(folderState.hasLoaded, visibleFolders) {
        if (folderState.hasLoaded && !selectedFolderFilter.isNullOrBlank() && visibleFolders.none { it.id == selectedFolderFilter }) {
            selectedFolderFilter = null
        }
    }

    val currentOpenFolder = remember(selectedFolderFilter, folderById) {
        selectedFolderFilter?.takeIf { it.isNotBlank() }?.let { folderById[it] }
    }
    BackHandler(enabled = selectedFolderFilter != null) {
        val parentId = currentOpenFolder?.parentFolderId?.trim()?.takeIf { it.isNotBlank() && it in visibleFolderIds }
        selectedFolderFilter = parentId
    }
    val breadcrumbs = remember(selectedFolderFilter, folderById) {
        selectedFolderFilter?.takeIf { it.isNotBlank() }?.let { getFolderBreadcrumbs(it, folderById) } ?: emptyList()
    }

    val displayedFolders = remember(visibleFolders, visibleFolderIds, selectedFolderFilter, searchQuery) {
        val base = when (selectedFolderFilter) {
            null -> if (searchQuery.isNotBlank()) visibleFolders else visibleFolders.filter { it.parentFolderId.isBlank() || it.parentFolderId !in visibleFolderIds }
            "" -> emptyList()
            else -> visibleFolders.filter { it.parentFolderId == selectedFolderFilter }
        }
        if (searchQuery.isBlank()) base else base.filter {
            it.name.contains(searchQuery, ignoreCase = true) || it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    val filteredDocs = remember(docs, selectedCategoryFilter, selectedFolderFilter, searchQuery) {
        docs.filter { doc ->
            val matchCategory = selectedCategoryFilter == null || doc.category == selectedCategoryFilter
            val matchFolder = when (selectedFolderFilter) {
                null -> true
                "" -> doc.folderId.isBlank()
                else -> doc.folderId == selectedFolderFilter
            }
            val matchSearch = searchQuery.isBlank() ||
                doc.title.contains(searchQuery, ignoreCase = true) ||
                doc.description.contains(searchQuery, ignoreCase = true) ||
                doc.labId.contains(searchQuery, ignoreCase = true) ||
                doc.fileName.contains(searchQuery, ignoreCase = true) ||
                doc.folderName.contains(searchQuery, ignoreCase = true)
            matchCategory && matchFolder && matchSearch
        }.distinctBy { it.id }
    }

    val activeMajorLabel = remember(majors, userProfile) {
        majors.firstOrNull { it.id == userProfile?.assignedMajorId }?.name
            ?: userProfile?.assignedMajorCode?.takeIf { it.isNotBlank() }
    }
    val childFolderCounts = remember(visibleFolders) {
        visibleFolders.groupingBy { it.parentFolderId }.eachCount()
    }
    val folderDocCounts = remember(docs) {
        docs.groupingBy { it.folderId }.eachCount()
    }
    val combinedError = folderState.errorMessage ?: docState.errorMessage

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canCreateContent) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_doc")
                ) {
                    Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Tambah Dokumen", "Add Document"))
                }
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 285.dp, maxColumns = 2)
            val isCompactCard = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp
            val folderRows = remember(displayedFolders, columns) { displayedFolders.chunked(columns) }
            val docRows = remember(filteredDocs, columns) { filteredDocs.chunked(columns) }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("documents_scroll_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "docs_header") {
                    DocumentsHeaderSection(
                        isPermanentCreator = isPermanentCreator,
                        activeMajorLabel = activeMajorLabel,
                        canCreateContent = canCreateContent,
                        isCreatorWeb = isCreatorWeb,
                        currentOpenFolder = currentOpenFolder,
                        searchQuery = searchQuery,
                        onSearchQueryChange = { searchQuery = it },
                        scopedLabs = scopedLabs,
                        activeLabFilter = activeLabFilter,
                        onSelectLabFilter = { activeLabFilter = it },
                        docs = docs,
                        visibleFolders = visibleFolders,
                        folderById = folderById,
                        selectedFolderFilter = selectedFolderFilter,
                        onSelectFolderFilter = { selectedFolderFilter = it },
                        breadcrumbs = breadcrumbs,
                        selectedCategoryFilter = selectedCategoryFilter,
                        onSelectCategoryFilter = { selectedCategoryFilter = it },
                        onCreateFolderClick = { showCreateFolderDialog = true },
                        onNavigateToDocumentManagement = onNavigateToDocumentManagement
                    )
                }

                if (combinedError != null) {
                    item(key = "docs_error_banner") {
                        DocumentsErrorBanner(
                            errorMessage = combinedError,
                            isRecovering = isRecoveringCache,
                            onRecoverClick = {
                                if (!isRecoveringCache) {
                                    coroutineScope.launch {
                                        isRecoveringCache = true
                                        FirestoreProvider.resetNetworkAndWait(context)
                                        reloadNonce++
                                        isRecoveringCache = false
                                        Toast.makeText(
                                            context,
                                            SimlabStrings.pick(lang, "Koneksi & stream dokumen dimuat ulang.", "Document connection & stream refreshed."),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            }
                        )
                    }
                }

                if (displayedFolders.isEmpty() && filteredDocs.isEmpty()) {
                    item(key = "docs_empty_state") {
                        SimlabEmptyState(
                            icon = Icons.Default.Folder,
                            title = if (currentOpenFolder != null) SimlabStrings.pick(lang, "Folder Kosong", "Empty Folder") else SimlabStrings.pick(lang, "Belum Ada Dokumen", "No Documents Yet"),
                            subtitle = if (currentOpenFolder != null) SimlabStrings.pick(lang, "Belum ada isi.", "No items in this folder.") else SimlabStrings.pick(lang, "Tidak ada dokumen yang cocok.", "No matching documents found."),
                            modifier = Modifier.padding(vertical = 20.dp)
                        )
                    }
                } else {
                    if (displayedFolders.isNotEmpty()) {
                        item(key = "hdr_folders") {
                            Text(
                                text = if (currentOpenFolder != null) {
                                    SimlabStrings.pick(
                                        lang,
                                        "Subfolder di '${currentOpenFolder.name}' (${displayedFolders.size})",
                                        "Subfolders in '${currentOpenFolder.name}' (${displayedFolders.size})"
                                    )
                                } else {
                                    SimlabStrings.pick(
                                        lang,
                                        "Folder Dokumen (${displayedFolders.size})",
                                        "Document Folders (${displayedFolders.size})"
                                    )
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        itemsIndexed(
                            items = folderRows,
                            key = { rowIdx, row -> "fld_row_${rowIdx}_" + row.joinToString("_") { it.id.ifBlank { it.name } } }
                        ) { _, rowFolders ->
                            Box(modifier = Modifier.animateItem()) {
                                SimlabEqualHeightRow(rowItems = rowFolders, columns = columns, isCompact = isCompactCard) { folder, compact ->
                                    AccessibleFolderCard(
                                        folder = folder,
                                        childFolderCount = childFolderCounts[folder.id] ?: 0,
                                        docCount = folderDocCounts[folder.id] ?: 0,
                                        canModify = folder.canUserModify(userProfile, labs) && !isReadOnlyMaintenance,
                                        isCreatorWeb = isPermanentCreator,
                                        onOpen = { selectedFolderFilter = folder.id },
                                        onEdit = { folderToEdit = folder },
                                        onDelete = { folderToDelete = folder },
                                        isCompact = compact,
                                        modifier = Modifier.fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }

                    item(key = "hdr_docs") {
                        Text(
                            text = if (currentOpenFolder != null) {
                                SimlabStrings.pick(
                                    lang,
                                    "Dokumen di '${currentOpenFolder.name}' (${filteredDocs.size})",
                                    "Documents in '${currentOpenFolder.name}' (${filteredDocs.size})"
                                )
                            } else {
                                SimlabStrings.pick(lang, "${filteredDocs.size} Dokumen", "${filteredDocs.size} Documents")
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (filteredDocs.isEmpty()) {
                        item(key = "empty_docs") {
                            Text(
                                text = SimlabStrings.pick(lang, "Belum ada berkas.", "No files yet."),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = docRows,
                            key = { idx, row -> "doc_row_${idx}_" + row.joinToString("_") { it.id.ifBlank { it.title + it.labId } } }
                        ) { _, rowDocs ->
                            Box(modifier = Modifier.animateItem()) {
                                SimlabEqualHeightRow(rowItems = rowDocs, columns = columns, isCompact = isCompactCard) { doc, compact ->
                                    val resolvedFolderLabel = doc.folderId.takeIf { it.isNotBlank() }
                                        ?.let { fid -> folderById[fid]?.let { buildFolderPathLabel(it, folderById) } }
                                        ?: doc.folderName
                                    DocumentItemCard(
                                        doc = doc.copy(folderName = resolvedFolderLabel),
                                        canManage = doc.canUserModify(userProfile, labs) && !isReadOnlyMaintenance,
                                        isDownloading = isDownloadingId == doc.id,
                                        isCompact = compact,
                                        onClick = { docDetailToShow = doc },
                                        onDownload = {
                                            if (isDownloadingId == null) {
                                                coroutineScope.launch {
                                                    isDownloadingId = doc.id
                                                    DocumentUriTransferHelper.downloadAndOpenFile(context, documentRepository, doc)
                                                    isDownloadingId = null
                                                }
                                            }
                                        },
                                        onEdit = { docToEdit = doc },
                                        onDelete = { docToDelete = doc }
                                    )
                                }
                            }
                        }
                    }
                }
                item(key = "bottom_spacer_docs") { Spacer(modifier = Modifier.height(84.dp)) }
            }
        }
    }

    DocumentsDialogHost(
        userProfile = userProfile, labs = labs, scopedLabs = scopedLabs,
        accessibleFolders = accessibleFolders, visibleFolders = visibleFolders, folderById = folderById,
        currentOpenFolder = currentOpenFolder, activeLabFilter = activeLabFilter, selectedFolderFilter = selectedFolderFilter,
        uploadPolicy = uploadPolicy, isPermanentCreator = isPermanentCreator, canChooseAllLabs = canChooseAllLabs,
        showCreateFolderDialog = showCreateFolderDialog, folderToEdit = folderToEdit, folderToDelete = folderToDelete,
        showAddDialog = showAddDialog, docToEdit = docToEdit, docToDelete = docToDelete, docDetailToShow = docDetailToShow,
        isDownloadingId = isDownloadingId, onDownloadingIdChange = { isDownloadingId = it },
        onSelectedFolderFilterChange = { selectedFolderFilter = it },
        onDismissCreateFolder = { showCreateFolderDialog = false }, onDismissEditFolder = { folderToEdit = null },
        onDismissDeleteFolder = { folderToDelete = null }, onDismissAddDoc = { showAddDialog = false },
        onDismissEditDoc = { docToEdit = null }, onDismissDeleteDoc = { docToDelete = null }, onDismissDetail = { docDetailToShow = null },
        documentRepository = documentRepository, documentPolicyRepository = documentPolicyRepository, auditRepository = auditRepository
    )
}
