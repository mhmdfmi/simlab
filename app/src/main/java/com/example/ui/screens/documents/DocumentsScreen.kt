package com.example.ui.screens.documents

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.documents.DocumentListState
import com.example.data.repository.documents.DocumentPolicyRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.documents.FolderListState
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.documents.AccessibleFolderCard
import com.example.ui.components.documents.DocumentItemCard
import com.example.ui.components.documents.DocumentsDialogHost
import com.example.ui.components.documents.DocumentsErrorBanner
import com.example.ui.components.documents.DocumentsHeaderSection
import com.example.ui.components.documents.viewer.DocumentViewerBus
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabEqualHeightRow
import com.example.ui.components.documents.buildFolderPathLabel
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.documents.getFolderBreadcrumbs
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.util.DocumentFileTypeFilter
import com.example.util.DocumentSortOption
import com.example.util.DocumentUriTransferHelper
import com.example.util.RecordSortUtils
import kotlinx.coroutines.delay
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
    val reduceMotion = LocalReduceMotion.current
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
    var selectedSortOption by remember { mutableStateOf(DocumentSortOption.NEWEST) }
    var selectedFileTypeFilter by remember { mutableStateOf(DocumentFileTypeFilter.ALL) }
    var rawSearchQuery by remember { mutableStateOf("") }
    var debouncedSearchQuery by remember { mutableStateOf("") }
    LaunchedEffect(rawSearchQuery) {
        if (rawSearchQuery.isBlank()) {
            debouncedSearchQuery = ""
        } else {
            delay(250)
            debouncedSearchQuery = rawSearchQuery
        }
    }

    var docLimit by remember { mutableLongStateOf(DocumentRepository.DEFAULT_DOC_QUERY_LIMIT) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    var isRecoveringCache by remember { mutableStateOf(false) }

    var showAddDialog by remember { mutableStateOf(false) }
    var docToEdit by remember { mutableStateOf<LabDocument?>(null) }
    var docToDelete by remember { mutableStateOf<LabDocument?>(null) }
    var docDetailToShow by remember { mutableStateOf<LabDocument?>(null) }
    var docPreviewToShow by remember { mutableStateOf<LabDocument?>(null) }
    var isDownloadingId by remember { mutableStateOf<String?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderToEdit by remember { mutableStateOf<DocumentFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<DocumentFolder?>(null) }

    val openDeviceFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            DocumentViewerBus.openExternalUri(context, uri, allowWriteBack = true)
        }
    }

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
        docLimit,
        reloadNonce
    ) {
        documentRepository.observeDocumentsState(
            labIdFilter = activeLabFilter,
            allowedLabIds = allowedLabIds,
            accessibleFolderIds = accessibleFolderIdsParam,
            availableLabCodes = availableLabCodes,
            userMajorId = userProfile?.assignedMajorId,
            userProfile = userProfile,
            limit = docLimit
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
    val folderLabelById = remember(accessibleFolders, folderById) {
        accessibleFolders.associate { it.id to buildFolderPathLabel(it, folderById) }
    }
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

    val displayedFolders = remember(visibleFolders, visibleFolderIds, selectedFolderFilter, debouncedSearchQuery) {
        val base = when (selectedFolderFilter) {
            null -> if (debouncedSearchQuery.isNotBlank()) visibleFolders else visibleFolders.filter { it.parentFolderId.isBlank() || it.parentFolderId !in visibleFolderIds }
            "" -> emptyList()
            else -> visibleFolders.filter { it.parentFolderId == selectedFolderFilter }
        }
        if (debouncedSearchQuery.isBlank()) base else base.filter {
            it.name.contains(debouncedSearchQuery, ignoreCase = true) || it.description.contains(debouncedSearchQuery, ignoreCase = true)
        }
    }

    val filteredDocs = remember(
        docs,
        selectedCategoryFilter,
        selectedFolderFilter,
        selectedFileTypeFilter,
        selectedSortOption,
        debouncedSearchQuery
    ) {
        val filtered = docs.filter { doc ->
            val matchCategory = selectedCategoryFilter == null || doc.category == selectedCategoryFilter
            val matchFolder = when (selectedFolderFilter) {
                null -> true
                "" -> doc.folderId.isBlank()
                else -> doc.folderId == selectedFolderFilter
            }
            val matchFileType = RecordSortUtils.matchesDocumentFileType(doc, selectedFileTypeFilter)
            val matchSearch = debouncedSearchQuery.isBlank() ||
                doc.title.contains(debouncedSearchQuery, ignoreCase = true) ||
                doc.description.contains(debouncedSearchQuery, ignoreCase = true) ||
                doc.labId.contains(debouncedSearchQuery, ignoreCase = true) ||
                doc.fileName.contains(debouncedSearchQuery, ignoreCase = true) ||
                doc.folderName.contains(debouncedSearchQuery, ignoreCase = true)
            matchCategory && matchFolder && matchFileType && matchSearch
        }.distinctBy { it.id }
        RecordSortUtils.sortDocuments(filtered, selectedSortOption)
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
    val isInitialLoading = !folderState.hasLoaded || !docState.hasLoaded
    val nowMs = remember(filteredDocs) { System.currentTimeMillis() }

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
                        searchQuery = rawSearchQuery,
                        onSearchQueryChange = { rawSearchQuery = it },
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
                        onNavigateToDocumentManagement = onNavigateToDocumentManagement,
                        selectedSortOption = selectedSortOption,
                        onSelectSortOption = { selectedSortOption = it },
                        selectedFileTypeFilter = selectedFileTypeFilter,
                        onSelectFileTypeFilter = { selectedFileTypeFilter = it },
                        onOpenDeviceFileClick = {
                            openDeviceFileLauncher.launch(arrayOf("*/*"))
                        }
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

                if (isInitialLoading && displayedFolders.isEmpty() && filteredDocs.isEmpty() && combinedError == null) {
                    item(key = "docs_loading_skeleton") {
                        DocumentsLoadingSkeletonList(reduceMotion = reduceMotion)
                    }
                } else if (displayedFolders.isEmpty() && filteredDocs.isEmpty()) {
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
                        items(
                            items = folderRows,
                            key = { row -> "fld_row_" + row.joinToString("_") { it.id.ifBlank { it.name } } }
                        ) { rowFolders ->
                            Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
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
                        items(
                            items = docRows,
                            key = { row -> "doc_row_" + row.joinToString("_") { it.id.ifBlank { it.title + it.labId } } }
                        ) { rowDocs ->
                            Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
                                SimlabEqualHeightRow(rowItems = rowDocs, columns = columns, isCompact = isCompactCard) { doc, compact ->
                                    val resolvedFolderLabel = folderLabelById[doc.folderId] ?: doc.folderName
                                    val allowDocExport = folderById[doc.folderId]?.allowExport ?: true
                                    DocumentItemCard(
                                        doc = doc,
                                        folderLabel = resolvedFolderLabel,
                                        allowExport = allowDocExport,
                                        nowMs = nowMs,
                                        canManage = doc.canUserModify(userProfile, labs) && !isReadOnlyMaintenance,
                                        isDownloading = isDownloadingId == doc.id,
                                        isCompact = compact,
                                        onClick = { docDetailToShow = doc },
                                        onPreview = { docPreviewToShow = doc },
                                        onDownload = {
                                            if (isDownloadingId == null) {
                                                coroutineScope.launch {
                                                    isDownloadingId = doc.id
                                                    DocumentUriTransferHelper.downloadAndOpenFile(
                                                        context = context,
                                                        documentRepository = documentRepository,
                                                        doc = doc,
                                                        onDownloaded = {
                                                            coroutineScope.launch {
                                                                auditRepository.logActivity(
                                                                    actorId = userProfile?.id.orEmpty(),
                                                                    actorName = userProfile?.name ?: "Pengelola Lab",
                                                                    actorRole = userProfile?.role ?: "staf_lab",
                                                                    action = "DOWNLOAD_DOCUMENT",
                                                                    entityType = "DOCUMENT",
                                                                    entityId = doc.id,
                                                                    labId = doc.labId,
                                                                    details = "Mengunduh dokumen '${doc.title}' (${doc.fileName})"
                                                                )
                                                            }
                                                        }
                                                    )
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
                        if (docState.hasMore) {
                            item(key = "load_more_docs") {
                                OutlinedButton(
                                    onClick = { docLimit += DocumentRepository.DEFAULT_DOC_QUERY_LIMIT },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_load_more_docs")
                                ) {
                                    Text(
                                        text = SimlabStrings.pick(lang, "Muat lebih banyak", "Load more"),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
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
        documentRepository = documentRepository, documentPolicyRepository = documentPolicyRepository, auditRepository = auditRepository,
        docPreviewToShow = docPreviewToShow, onOpenPreview = { docPreviewToShow = it }, onDismissPreview = { docPreviewToShow = null }
    )
}

@Composable
private fun DocumentsLoadingSkeletonList(reduceMotion: Boolean) {
    val pulseAlpha = if (reduceMotion) {
        0.45f
    } else {
        val transition = rememberInfiniteTransition(label = "docs_skeleton_pulse")
        val animated by transition.animateFloat(
            initialValue = 0.28f,
            targetValue = 0.6f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 800),
                repeatMode = RepeatMode.Reverse
            ),
            label = "docs_skeleton_alpha"
        )
        animated
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("docs_loading_skeleton"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulseAlpha))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            )
        }
    }
}

