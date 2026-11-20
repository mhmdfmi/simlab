package com.example.ui.screens

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentFolder
import com.example.data.model.DocumentUploadPolicy
import com.example.data.model.Lab
import com.example.data.model.LabDocument
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AuditRepository
import com.example.data.repository.DocumentListState
import com.example.data.repository.DocumentPolicyRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.FolderListState
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.AccessibleFolderCard
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DocumentItemCard
import com.example.ui.components.DocumentsDialogHost
import com.example.ui.components.FolderBreadcrumbBar
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.buildFolderPathLabel
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.getFolderBreadcrumbs
import com.example.ui.theme.TealDark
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
    majors: List<SchoolMajor> = emptyList()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val isPermanentCreator = userProfile?.isPermanentCreatorWeb == true
    val isCreatorWeb = userProfile?.canManageDocumentSettings == true
    val isKaprog = userProfile?.userRole == UserRole.KAPROG

    val scopedLabs = remember(labs, userProfile) { MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs) }
    val allowedLabIds = remember(labs, userProfile) { MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs) }
    val canCreateContent = userProfile != null && !userProfile.banned && scopedLabs.isNotEmpty()
    val canChooseAllLabs = isPermanentCreator || (isKaprog && !userProfile?.assignedMajorId.isNullOrBlank())

    var activeLabFilter by remember(selectedLabId) { mutableStateOf(selectedLabId) }
    LaunchedEffect(selectedLabId, scopedLabs, isPermanentCreator) {
        if (!isPermanentCreator && (activeLabFilter == "ALL" || activeLabFilter.isBlank() || scopedLabs.none { it.code == activeLabFilter })) {
            activeLabFilter = if (isKaprog && !userProfile?.assignedMajorId.isNullOrBlank()) {
                "ALL"
            } else {
                scopedLabs.firstOrNull()?.code ?: "__NO_LAB__"
            }
        }
    }
    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var selectedFolderFilter by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }

    var showAddDialog by remember { mutableStateOf(false) }
    var docToEdit by remember { mutableStateOf<LabDocument?>(null) }
    var docToDelete by remember { mutableStateOf<LabDocument?>(null) }
    var docDetailToShow by remember { mutableStateOf<LabDocument?>(null) }
    var isDownloadingId by remember { mutableStateOf<String?>(null) }

    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderToEdit by remember { mutableStateOf<DocumentFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<DocumentFolder?>(null) }

    val foldersFlow = remember(documentPolicyRepository, userProfile, allowedLabIds, labs) {
        documentPolicyRepository.observeAccessibleFoldersState(userProfile, allowedLabIds ?: emptyList(), labs)
    }
    val folderState by foldersFlow.collectAsState(initial = FolderListState())
    val accessibleFolders = remember(folderState.folders, userProfile, labs) {
        MultiMajorScopePolicy.filterScopedFolders(folderState.folders, userProfile, labs)
    }
    val uploadPolicyFlow = remember(documentPolicyRepository) { documentPolicyRepository.observeUploadPolicy() }
    val uploadPolicy by uploadPolicyFlow.collectAsState(initial = DocumentUploadPolicy())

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
        userProfile?.assignedMajorId
    ) {
        documentRepository.observeDocumentsState(
            labIdFilter = activeLabFilter,
            allowedLabIds = allowedLabIds,
            accessibleFolderIds = accessibleFolderIdsParam,
            availableLabCodes = availableLabCodes,
            userMajorId = userProfile?.assignedMajorId
        )
    }
    val docState by docsFlow.collectAsState(initial = DocumentListState())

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

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (canCreateContent) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = TealDark,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_doc")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Dokumen")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))
            Text("Dokumen & SOP Laboratorium", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            val activeMajorLabel = remember(majors, userProfile) {
                majors.firstOrNull { it.id == userProfile?.assignedMajorId }?.name
                    ?: userProfile?.assignedMajorCode?.takeIf { it.isNotBlank() }
            }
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
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canCreateContent) {
                    OutlinedButton(onClick = { showCreateFolderDialog = true }, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f).testTag("btn_add_folder_user")) {
                        Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (currentOpenFolder != null) "Buat Subfolder" else "Buat Folder Baru", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                    }
                }
                if (isCreatorWeb) {
                    OutlinedButton(onClick = onNavigateToDocumentManagement, shape = RoundedCornerShape(10.dp), modifier = Modifier.weight(1f).testTag("btn_manage_doc_settings")) {
                        Icon(Icons.Default.FolderShared, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pengaturan Akses & Ekstensi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = TealDark, maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(Color(0x120284C7))
                    .border(1.dp, Color(0x350284C7), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Aturan Upload: Maks. ${uploadPolicy.maxFileSizeLabel} (Batas Sistem 8 MB) • Ekstensi: ${uploadPolicy.allowedExtensionsSummary}",
                    fontSize = 10.sp, color = Color(0xFF0369A1), fontWeight = FontWeight.Medium, lineHeight = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = searchQuery, onValueChange = { searchQuery = it },
                placeholder = { Text("Cari folder, judul dokumen, panduan, atau SOP...", fontSize = 12.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
                trailingIcon = { if (searchQuery.isNotEmpty()) IconButton(onClick = { searchQuery = "" }) { Icon(Icons.Default.Clear, contentDescription = "Hapus Pencarian") } },
                singleLine = true, modifier = Modifier.fillMaxWidth().testTag("input_search_docs"), shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isPermanentCreator || (isKaprog && !userProfile?.assignedMajorId.isNullOrBlank())) {
                    ConditionFilterChip(
                        label = if (isPermanentCreator) "Semua Lab" else "Semua Lab ${userProfile?.assignedMajorCode.orEmpty()}",
                        count = null, isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(), onClick = { activeLabFilter = "ALL" }
                    )
                }
                scopedLabs.forEach { lab ->
                    ConditionFilterChip(label = lab.name, count = null, isSelected = activeLabFilter == lab.code, onClick = { activeLabFilter = lab.code })
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConditionFilterChip(label = "Semua Folder", count = docs.size, isSelected = selectedFolderFilter == null, onClick = { selectedFolderFilter = null })
                ConditionFilterChip(label = "Umum", count = docs.count { it.folderId.isBlank() }, isSelected = selectedFolderFilter == "", onClick = { selectedFolderFilter = "" })
                visibleFolders.forEach { folder ->
                    ConditionFilterChip(label = buildFolderPathLabel(folder, folderById), count = docs.count { it.folderId == folder.id }, isSelected = selectedFolderFilter == folder.id, onClick = { selectedFolderFilter = folder.id })
                }
            }

            if (currentOpenFolder != null) {
                Spacer(modifier = Modifier.height(8.dp))
                FolderBreadcrumbBar(breadcrumbs = breadcrumbs, onNavigateRoot = { selectedFolderFilter = null }, onNavigateFolder = { selectedFolderFilter = it.id })
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConditionFilterChip(label = "Semua Kategori", count = docs.size, isSelected = selectedCategoryFilter == null, onClick = { selectedCategoryFilter = null })
                DocumentCategory.entries.forEach { cat ->
                    ConditionFilterChip(label = cat.displayName, count = docs.count { it.category == cat.code }, isSelected = selectedCategoryFilter == cat.code, onClick = { selectedCategoryFilter = cat.code })
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            if (docState.errorMessage != null) {
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0x18EF4444))
                        .border(1.dp, Color(0x45EF4444), RoundedCornerShape(14.dp)).padding(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gagal Memuat Daftar Dokumen", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                        }
                        Text(docState.errorMessage ?: "Terjadi kendala saat sinkronisasi dokumen.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(
                            onClick = {
                                coroutineScope.launch {
                                    FirestoreProvider.clearLocalPersistenceCache(context)
                                    Toast.makeText(context, "Cache lokal dibersihkan, memuat ulang...", Toast.LENGTH_SHORT).show()
                                    (context as? Activity)?.recreate()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark), shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pulihkan Cache & Muat Ulang", fontSize = 12.sp)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (displayedFolders.isEmpty() && filteredDocs.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(48.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (currentOpenFolder != null) "Folder '${currentOpenFolder.name}' belum memiliki subfolder atau dokumen." else "Tidak ada folder atau dokumen yang sesuai kriteria pencarian.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp
                        )
                    }
                }
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 285.dp, maxColumns = 2)
                    val isCompactCard = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp
                    val folderRows = remember(displayedFolders, columns) { displayedFolders.chunked(columns) }
                    val docRows = remember(filteredDocs, columns) { filteredDocs.chunked(columns) }

                    LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (displayedFolders.isNotEmpty()) {
                            item(key = "hdr_folders") {
                                Text(
                                    text = if (currentOpenFolder != null) "Subfolder di '${currentOpenFolder.name}' (${displayedFolders.size})" else "Folder Dokumen (${displayedFolders.size})",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                            itemsIndexed(folderRows, key = { rowIdx, row -> "fld_row_${rowIdx}_" + row.joinToString("_") { it.id.ifBlank { it.name } } }) { _, rowFolders ->
                                SimlabEqualHeightRow(rowItems = rowFolders, columns = columns, isCompact = isCompactCard) { folder, compact ->
                                    AccessibleFolderCard(
                                        folder = folder,
                                        childFolderCount = visibleFolders.count { it.parentFolderId == folder.id },
                                        docCount = docs.count { it.folderId == folder.id },
                                        canModify = folder.canUserModify(userProfile, labs),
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

                        item(key = "hdr_docs") {
                            Text(
                                text = if (currentOpenFolder != null) "Dokumen di '${currentOpenFolder.name}' (${filteredDocs.size})" else "Menampilkan ${filteredDocs.size} Dokumen",
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (filteredDocs.isEmpty()) {
                            item(key = "empty_docs") {
                                Text("Belum ada berkas dokumen pada tampilan ini.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(vertical = 8.dp))
                            }
                        } else {
                            itemsIndexed(docRows, key = { idx, row -> "doc_row_${idx}_" + row.joinToString("_") { it.id.ifBlank { it.title + it.labId } } }) { _, rowDocs ->
                                SimlabEqualHeightRow(rowItems = rowDocs, columns = columns, isCompact = isCompactCard) { doc, compact ->
                                    val resolvedFolderLabel = doc.folderId.takeIf { it.isNotBlank() }?.let { fid -> folderById[fid]?.let { buildFolderPathLabel(it, folderById) } } ?: doc.folderName
                                    DocumentItemCard(
                                        doc = doc.copy(folderName = resolvedFolderLabel),
                                        canManage = doc.canUserModify(userProfile, labs),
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
                        item(key = "bottom_spacer_docs") { Spacer(modifier = Modifier.height(84.dp)) }
                    }
                }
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
