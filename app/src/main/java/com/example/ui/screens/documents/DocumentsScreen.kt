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
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.access.UserProfile
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.documents.LabDocument
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.documents.DocumentListState
import com.example.data.repository.documents.DocumentPolicyRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.documents.FolderListState
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.shared.FirestoreProvider
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.documents.AccessibleFolderCard
import com.example.ui.components.documents.DocumentActionSheet
import com.example.ui.components.documents.DocumentFilterSheet
import com.example.ui.components.documents.DocumentItemCard
import com.example.ui.components.documents.DocumentsDialogHost
import com.example.ui.components.documents.DocumentsErrorBanner
import com.example.ui.components.documents.DocumentsFilterChipRow
import com.example.ui.components.documents.FolderActionSheet
import com.example.ui.components.documents.FolderBreadcrumbBar
import com.example.ui.components.documents.buildFolderPathLabel
import com.example.ui.components.documents.getFolderBreadcrumbs
import com.example.ui.components.documents.shortLabelFor
import com.example.ui.components.documents.viewer.DocumentViewerBus
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabEqualHeightRow
import com.example.ui.components.shared.SimlabOperationalListScaffold
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.components.shared.SimlabSpeedDialAction
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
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

    val defaultLabFilter = remember(isPermanentCreator, selectedLabId, scopedLabs) {
        if (isPermanentCreator) {
            "ALL"
        } else {
            selectedLabId.takeIf { it != "ALL" && it.isNotBlank() && scopedLabs.any { lab -> lab.code == it } }
                ?: scopedLabs.firstOrNull()?.code
                ?: "__NO_LAB__"
        }
    }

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

    var speedDialExpanded by remember { mutableStateOf(false) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var docActionTarget by remember { mutableStateOf<LabDocument?>(null) }
    var folderActionTarget by remember { mutableStateOf<DocumentFolder?>(null) }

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

    // Gunakan folderById agar perubahan filter tidak melempar pengguna keluar dari folder yang masih dapat diakses.
    LaunchedEffect(folderState.hasLoaded, folderById) {
        if (folderState.hasLoaded && !selectedFolderFilter.isNullOrBlank() && selectedFolderFilter !in folderById) {
            selectedFolderFilter = null
        }
    }

    val currentOpenFolder = remember(selectedFolderFilter, folderById) {
        selectedFolderFilter?.takeIf { it.isNotBlank() }?.let { folderById[it] }
    }
    val currentId = selectedFolderFilter.orEmpty()
    val isResultMode = debouncedSearchQuery.isNotBlank() ||
        selectedCategoryFilter != null ||
        selectedFileTypeFilter != DocumentFileTypeFilter.ALL

    val breadcrumbs = remember(selectedFolderFilter, folderById) {
        selectedFolderFilter?.takeIf { it.isNotBlank() }?.let { getFolderBreadcrumbs(it, folderById) } ?: emptyList()
    }

    // Prioritas tombol Back: 1) tutup sheet (ditangani ModalBottomSheet) / speed dial, 2) bersihkan pencarian, 3) naik satu folder, 4) keluar.
    BackHandler(enabled = speedDialExpanded || rawSearchQuery.isNotBlank() || currentId.isNotBlank()) {
        when {
            speedDialExpanded -> speedDialExpanded = false
            rawSearchQuery.isNotBlank() -> {
                rawSearchQuery = ""
                debouncedSearchQuery = ""
            }
            currentId.isNotBlank() -> {
                val parentId = currentOpenFolder?.parentFolderId?.trim()?.takeIf { it.isNotBlank() && it in folderById }
                selectedFolderFilter = parentId
            }
        }
    }

    val displayedFolders = remember(visibleFolders, visibleFolderIds, folderById, currentId, debouncedSearchQuery, isResultMode) {
        if (isResultMode && debouncedSearchQuery.isBlank()) {
            emptyList()
        } else {
            val base = when {
                isResultMode -> if (currentId.isBlank()) {
                    visibleFolders
                } else {
                    visibleFolders.filter { folder ->
                        folder.id != currentId && getFolderBreadcrumbs(folder.id, folderById).any { it.id == currentId }
                    }
                }
                currentId.isBlank() -> visibleFolders.filter { it.parentFolderId.isBlank() || it.parentFolderId !in visibleFolderIds }
                else -> visibleFolders.filter { it.parentFolderId == currentId }
            }
            if (debouncedSearchQuery.isBlank()) {
                base
            } else {
                base.filter {
                    it.name.contains(debouncedSearchQuery, ignoreCase = true) ||
                        it.description.contains(debouncedSearchQuery, ignoreCase = true)
                }
            }
        }
    }

    val filteredDocs = remember(
        docs,
        selectedCategoryFilter,
        currentId,
        selectedFileTypeFilter,
        selectedSortOption,
        debouncedSearchQuery,
        folderState.hasLoaded,
        folderById,
        isResultMode
    ) {
        val filtered = docs.filter { doc ->
            val matchCategory = selectedCategoryFilter == null || doc.category == selectedCategoryFilter
            val matchFolder = when {
                isResultMode -> currentId.isBlank() ||
                    getFolderBreadcrumbs(doc.folderId, folderById).any { it.id == currentId }
                currentId.isBlank() -> doc.folderId.isBlank() ||
                    (folderState.hasLoaded && doc.folderId !in folderById)
                else -> doc.folderId == currentId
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

    val activeLabChipLabel = if (activeLabFilter != defaultLabFilter && activeLabFilter.isNotBlank()) {
        if (activeLabFilter == "ALL") {
            SimlabStrings.allLabRooms(lang)
        } else {
            scopedLabs.firstOrNull { it.code == activeLabFilter }?.name ?: activeLabFilter
        }
    } else null
    val activeCategoryChipLabel = selectedCategoryFilter?.let { code ->
        DocumentCategory.fromCode(code).shortLabelFor(lang)
    }
    val activeFileTypeChipLabel = selectedFileTypeFilter
        .takeIf { it != DocumentFileTypeFilter.ALL }
        ?.labelFor(lang)
    val activeFilterCount = listOf(activeLabChipLabel, activeCategoryChipLabel, activeFileTypeChipLabel).count { it != null }

    val docSuffix = if (docState.hasMore) "+" else ""
    val toolbarCountText = remember(displayedFolders.size, filteredDocs.size, docSuffix, currentOpenFolder, lang) {
        val docText = SimlabStrings.pick(lang, "${filteredDocs.size}$docSuffix berkas", "${filteredDocs.size}$docSuffix file(s)")
        when {
            displayedFolders.isNotEmpty() -> {
                val folderLabel = if (currentOpenFolder != null) {
                    SimlabStrings.pick(lang, "${displayedFolders.size} subfolder", "${displayedFolders.size} subfolder(s)")
                } else {
                    SimlabStrings.pick(lang, "${displayedFolders.size} folder", "${displayedFolders.size} folder(s)")
                }
                "$folderLabel • $docText"
            }
            else -> docText
        }
    }

    val speedDialActions = buildList {
        if (isCreatorWeb) {
            add(
                SimlabSpeedDialAction(
                    label = SimlabStrings.pick(lang, "Kelola Akses", "Manage Access"),
                    icon = Icons.Default.FolderShared,
                    accentColor = Color(0xFF1D4ED8),
                    testTag = "btn_manage_doc_settings",
                    onClick = onNavigateToDocumentManagement
                )
            )
        }
        add(
            SimlabSpeedDialAction(
                label = SimlabStrings.pick(lang, "Buka File", "Open File"),
                icon = Icons.Default.FileOpen,
                accentColor = Color(0xFF0284C7),
                testTag = "btn_open_device_file",
                onClick = { openDeviceFileLauncher.launch(arrayOf("*/*")) }
            )
        )
        if (canCreateContent) {
            add(
                SimlabSpeedDialAction(
                    label = if (currentOpenFolder != null) {
                        SimlabStrings.pick(lang, "Subfolder", "Subfolder")
                    } else {
                        SimlabStrings.pick(lang, "Folder Baru", "New Folder")
                    },
                    icon = Icons.Default.CreateNewFolder,
                    accentColor = MaterialTheme.colorScheme.primary,
                    testTag = "btn_add_folder_user",
                    onClick = { showCreateFolderDialog = true }
                )
            )
        }
    }

    val triggerDownload: (LabDocument) -> Unit = { target ->
        if (isDownloadingId == null) {
            coroutineScope.launch {
                isDownloadingId = target.id
                DocumentUriTransferHelper.downloadAndOpenFile(
                    context = context,
                    documentRepository = documentRepository,
                    doc = target,
                    onDownloaded = {
                        coroutineScope.launch {
                            auditRepository.logActivity(
                                actorId = userProfile?.id.orEmpty(),
                                actorName = userProfile?.name ?: "Pengelola Lab",
                                actorRole = userProfile?.role ?: "staf_lab",
                                action = "DOWNLOAD_DOCUMENT",
                                entityType = "DOCUMENT",
                                entityId = target.id,
                                labId = target.labId,
                                details = "Mengunduh dokumen '${target.title}' (${target.fileName})"
                            )
                        }
                    }
                )
                isDownloadingId = null
            }
        }
    }

    val combinedError = folderState.errorMessage ?: docState.errorMessage
    val isInitialLoading = !folderState.hasLoaded || !docState.hasLoaded
    val nowMs = remember(filteredDocs) { System.currentTimeMillis() }
    val listState = rememberSimlabLookaheadLazyListState()

    SimlabOperationalListScaffold(
        headerTitle = SimlabStrings.pick(lang, "Dokumen & SOP Ruang Lab", "Lab Room Documents & SOPs"),
        headerSubtitle = if (!isPermanentCreator && !activeMajorLabel.isNullOrBlank()) {
            SimlabStrings.pick(lang, "Jurusan $activeMajorLabel", "$activeMajorLabel Major")
        } else null,
        headerIcon = Icons.Default.Description,
        stats = emptyList(),
        searchQuery = rawSearchQuery,
        onSearchQueryChange = { rawSearchQuery = it },
        searchPlaceholder = SimlabStrings.pick(lang, "Cari folder atau dokumen...", "Search folders or documents..."),
        searchTestTag = "input_search_docs",
        countText = toolbarCountText,
        sortContent = {
            SimlabSortMenuChip(
                options = DocumentSortOption.entries,
                selectedOption = selectedSortOption,
                optionLabel = { it.labelFor(lang) },
                onSelect = { selectedSortOption = it },
                testTag = "btn_sort_documents"
            )
        },
        filterChipsContent = {
            DocumentsFilterChipRow(
                activeFilterCount = activeFilterCount,
                activeLabChipLabel = activeLabChipLabel,
                activeCategoryChipLabel = activeCategoryChipLabel,
                activeFileTypeChipLabel = activeFileTypeChipLabel,
                onOpenFilterSheet = { showFilterSheet = true },
                onClearLabFilter = { activeLabFilter = defaultLabFilter },
                onClearCategoryFilter = { selectedCategoryFilter = null },
                onClearFileTypeFilter = { selectedFileTypeFilter = DocumentFileTypeFilter.ALL }
            )
        },
        topTabsContent = if (currentOpenFolder != null) {
            {
                FolderBreadcrumbBar(
                    breadcrumbs = breadcrumbs,
                    onNavigateRoot = { selectedFolderFilter = null },
                    onNavigateFolder = { selectedFolderFilter = it.id }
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
        } else null,
        speedDialActions = speedDialActions,
        speedDialExpanded = speedDialExpanded,
        onSpeedDialExpandedChange = { speedDialExpanded = it },
        speedDialToggleTag = "fab_speed_dial_documents",
        mainFab = if (canCreateContent) {
            {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_doc")
                ) {
                    Icon(
                        Icons.Default.Add,
                        contentDescription = SimlabStrings.pick(lang, "Tambah Dokumen", "Add Document")
                    )
                }
            }
        } else null
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 285.dp, maxColumns = 2)
            val isCompactCard = (if (columns > 1) (maxWidth - 8.dp) / columns else maxWidth) < 340.dp
            val folderRows = remember(displayedFolders, columns) { displayedFolders.chunked(columns) }
            val docRows = remember(filteredDocs, columns) { filteredDocs.chunked(columns) }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("documents_scroll_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (combinedError != null) {
                    item(key = "docs_error_banner", contentType = "error") {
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
                    item(key = "docs_loading_skeleton", contentType = "skeleton") {
                        DocumentsLoadingSkeletonList(reduceMotion = reduceMotion)
                    }
                } else if (displayedFolders.isEmpty() && filteredDocs.isEmpty()) {
                    item(key = "docs_empty_state", contentType = "empty") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            SimlabEmptyState(
                                icon = if (isResultMode) Icons.Default.SearchOff else Icons.Default.Folder,
                                title = when {
                                    isResultMode -> SimlabStrings.pick(lang, "Tidak Ada Hasil", "No Matching Results")
                                    currentOpenFolder != null -> SimlabStrings.pick(lang, "Folder Kosong", "Empty Folder")
                                    else -> SimlabStrings.pick(lang, "Belum Ada Dokumen", "No Documents Yet")
                                },
                                subtitle = when {
                                    isResultMode -> SimlabStrings.pick(
                                        lang,
                                        "Coba ubah kata kunci pencarian atau filter yang aktif.",
                                        "Try adjusting your search query or active filters."
                                    )
                                    currentOpenFolder != null && canCreateContent -> SimlabStrings.pick(
                                        lang,
                                        "Tekan + untuk menambah dokumen atau menu aksi untuk membuat subfolder.",
                                        "Tap + to add a document or open actions to create a subfolder."
                                    )
                                    currentOpenFolder != null -> SimlabStrings.pick(
                                        lang,
                                        "Belum ada isi di dalam folder ini.",
                                        "No items inside this folder yet."
                                    )
                                    canCreateContent -> SimlabStrings.pick(
                                        lang,
                                        "Tekan + untuk mengunggah dokumen pertama.",
                                        "Tap + to upload the first document."
                                    )
                                    else -> SimlabStrings.pick(
                                        lang,
                                        "Belum ada dokumen yang tersedia.",
                                        "No documents available yet."
                                    )
                                }
                            )
                            if (isResultMode) {
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        rawSearchQuery = ""
                                        debouncedSearchQuery = ""
                                        selectedCategoryFilter = null
                                        selectedFileTypeFilter = DocumentFileTypeFilter.ALL
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_clear_doc_filters")
                                ) {
                                    Text(
                                        text = SimlabStrings.pick(lang, "Hapus filter", "Clear filters"),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                } else {
                    if (displayedFolders.isNotEmpty()) {
                        items(
                            items = folderRows,
                            key = { row -> "fld_row_" + row.joinToString("_") { it.id.ifBlank { it.name } } },
                            contentType = { "folder_row" }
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
                                        onMoreClick = { folderActionTarget = folder },
                                        isCompact = compact,
                                        modifier = Modifier.fillMaxHeight()
                                    )
                                }
                            }
                        }
                    }

                    if (filteredDocs.isNotEmpty()) {
                        items(
                            items = docRows,
                            key = { row -> "doc_row_" + row.joinToString("_") { it.id.ifBlank { it.title + it.labId } } },
                            contentType = { "doc_row" }
                        ) { rowDocs ->
                            Box(modifier = if (reduceMotion) Modifier else Modifier.animateItem()) {
                                SimlabEqualHeightRow(rowItems = rowDocs, columns = columns, isCompact = isCompactCard) { doc, compact ->
                                    val resolvedFolderLabel = folderLabelById[doc.folderId] ?: doc.folderName
                                    val allowDocExport = folderById[doc.folderId]?.allowExport ?: true
                                    DocumentItemCard(
                                        doc = doc,
                                        folderLabel = resolvedFolderLabel,
                                        showFolderPath = isResultMode,
                                        allowExport = allowDocExport,
                                        nowMs = nowMs,
                                        canManage = doc.canUserModify(userProfile, labs) && !isReadOnlyMaintenance,
                                        isDownloading = isDownloadingId == doc.id,
                                        isCompact = compact,
                                        onClick = { docDetailToShow = doc },
                                        onPreview = { docPreviewToShow = doc },
                                        onMoreClick = { docActionTarget = doc },
                                        onDownload = { triggerDownload(doc) },
                                        onEdit = { docToEdit = doc },
                                        onDelete = { docToDelete = doc }
                                    )
                                }
                            }
                        }
                    }
                }

                // Tetap tampilkan Muat lebih banyak meskipun folder aktif tampak kosong agar berkas di halaman berikutnya terjangkau.
                if (docState.hasMore) {
                    item(key = "load_more_docs", contentType = "load_more") {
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
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                item(key = "bottom_spacer_docs", contentType = "spacer") {
                    Spacer(modifier = Modifier.height(104.dp))
                }
            }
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
            currentFolderId = currentId,
            folderById = folderById,
            searchQuery = debouncedSearchQuery,
            folderHasLoaded = folderState.hasLoaded,
            onApply = { lab, category, fileType ->
                activeLabFilter = lab
                selectedCategoryFilter = category
                selectedFileTypeFilter = fileType
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    docActionTarget?.let { target ->
        val allowDocExport = folderById[target.folderId]?.allowExport ?: true
        val canManageDoc = target.canUserModify(userProfile, labs) && !isReadOnlyMaintenance
        DocumentActionSheet(
            doc = target,
            allowExport = allowDocExport,
            canManage = canManageDoc,
            onPreview = { docPreviewToShow = target },
            onDownload = { triggerDownload(target) },
            onShowDetail = { docDetailToShow = target },
            onEdit = { docToEdit = target },
            onDelete = { docToDelete = target },
            onDismiss = { docActionTarget = null }
        )
    }

    folderActionTarget?.let { target ->
        FolderActionSheet(
            folder = target,
            childFolderCount = childFolderCounts[target.id] ?: 0,
            docCount = folderDocCounts[target.id] ?: 0,
            onEdit = { folderToEdit = target },
            onDelete = { folderToDelete = target },
            onDismiss = { folderActionTarget = null }
        )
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        repeat(4) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(72.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = pulseAlpha))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            )
        }
    }
}
