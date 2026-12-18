package com.example.ui.screens.documents

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.example.data.repository.access.UserRepository
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.documents.AdminFolderFormDialog
import com.example.ui.components.documents.CreateDocDialog
import com.example.ui.components.documents.EditDocDialog
import com.example.ui.components.documents.FileManagementTab
import com.example.ui.components.documents.FolderAccessManagementTab
import com.example.ui.components.documents.MoveFileFolderDialog
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.components.documents.UploadPolicySettingsTab
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.util.DocumentUriTransferHelper
import kotlinx.coroutines.launch
import java.util.Locale

private enum class DocMgmtTab(val titleId: String, val titleEn: String) {
    FOLDERS("Folder & Akses", "Folders & Access"),
    FILES("Manajemen Berkas", "File Management"),
    POLICY("Ekstensi & Kapasitas", "Extensions & Limits");

    fun labelFor(lang: AppLanguage): String = SimlabStrings.pick(lang, titleId, titleEn)
}

@Composable
fun DocumentManagementScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    documentRepository: DocumentRepository,
    documentPolicyRepository: DocumentPolicyRepository,
    userRepository: UserRepository,
    auditRepository: AuditRepository,
    majors: List<SchoolMajor> = emptyList()
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val isCreator = currentUserProfile?.canManageDocumentSettings == true

    if (!isCreator) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Default.Lock, contentDescription = SimlabStrings.pick(lang, "Akses Dibatasi", "Access Restricted"), tint = Color(0xFFEF4444), modifier = Modifier.size(48.dp))
                Text(SimlabStrings.pick(lang, "Akses Khusus Creator Web", "Creator Web Only Access"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    SimlabStrings.pick(lang, "Menu ini khusus Creator Web.", "This menu is reserved for Creator Web."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val isPermanentCreator = currentUserProfile?.isPermanentCreatorWeb == true
    val scopedLabs = remember(labs, currentUserProfile) { MultiMajorScopePolicy.scopedLabsForUser(currentUserProfile, labs) }
    val allowedLabIds = remember(labs, currentUserProfile) { MultiMajorScopePolicy.scopedLabCodesForUser(currentUserProfile, labs) }

    val foldersFlow = remember(documentPolicyRepository, isPermanentCreator, currentUserProfile, allowedLabIds, labs) {
        if (isPermanentCreator) documentPolicyRepository.observeAllFolders()
        else documentPolicyRepository.observeAccessibleFolders(currentUserProfile, allowedLabIds ?: emptyList(), labs)
    }
    val rawFolders by foldersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val folders = remember(rawFolders, currentUserProfile, labs) {
        MultiMajorScopePolicy.filterScopedFolders(rawFolders, currentUserProfile, labs)
    }

    val uploadPolicyFlow = remember(documentPolicyRepository) { documentPolicyRepository.observeUploadPolicy() }
    val uploadPolicy by uploadPolicyFlow.collectAsStateWithLifecycle(initialValue = DocumentUploadPolicy())
    val usersFlow = remember(userRepository) { userRepository.observeAllUsers() }
    val allUsers by usersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val accessibleFolderIds = remember(isPermanentCreator, folders) { if (isPermanentCreator) null else folders.map { it.id } }
    val availableLabCodes = remember(scopedLabs) { scopedLabs.map { it.code } }
    val docsFlow = remember(documentRepository, allowedLabIds, accessibleFolderIds, availableLabCodes, currentUserProfile) {
        documentRepository.observeDocumentsState(
            labIdFilter = "ALL",
            allowedLabIds = allowedLabIds,
            accessibleFolderIds = accessibleFolderIds,
            availableLabCodes = availableLabCodes,
            userMajorId = currentUserProfile?.assignedMajorId,
            userProfile = currentUserProfile
        )
    }
    val docState by docsFlow.collectAsStateWithLifecycle(initialValue = DocumentListState())
    val allDocs = remember(docState.documents, currentUserProfile, labs) {
        MultiMajorScopePolicy.filterScopedDocuments(docState.documents, currentUserProfile, labs)
    }

    var activeTab by remember { mutableStateOf(DocMgmtTab.FOLDERS) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var folderToEdit by remember { mutableStateOf<DocumentFolder?>(null) }
    var folderToDelete by remember { mutableStateOf<DocumentFolder?>(null) }

    var showUploadFileDialog by remember { mutableStateOf(false) }
    var docToEdit by remember { mutableStateOf<LabDocument?>(null) }
    var docToMove by remember { mutableStateOf<LabDocument?>(null) }
    var docToDelete by remember { mutableStateOf<LabDocument?>(null) }
    var isDownloadingId by remember { mutableStateOf<String?>(null) }

    var selectedFolderFilter by remember { mutableStateOf<String?>(null) }
    var fileSearchQuery by remember { mutableStateOf("") }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            when (activeTab) {
                DocMgmtTab.FOLDERS -> FloatingActionButton(
                    onClick = { showCreateFolderDialog = true },
                    containerColor = primary,
                    contentColor = onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_doc_folder")
                ) { Icon(Icons.Default.CreateNewFolder, contentDescription = SimlabStrings.pick(lang, "Tambah Folder", "Add Folder")) }

                DocMgmtTab.FILES -> FloatingActionButton(
                    onClick = { showUploadFileDialog = true },
                    containerColor = primary,
                    contentColor = onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_admin_upload_file")
                ) { Icon(Icons.Default.UploadFile, contentDescription = SimlabStrings.pick(lang, "Unggah Berkas Dokumen", "Upload Document File")) }

                DocMgmtTab.POLICY -> Unit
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
            val majorText = remember(majors, currentUserProfile?.assignedMajorId, currentUserProfile?.assignedMajorCode) {
                majors.firstOrNull { it.id == currentUserProfile?.assignedMajorId }?.code
                    ?: currentUserProfile?.assignedMajorCode?.takeIf { it.isNotBlank() }
            }
            SimlabPageHeader(
                title = SimlabStrings.pick(lang, "Manajemen Berkas & Folder Dokumen", "Document Folder & File Management"),
                subtitle = if (!isPermanentCreator && !majorText.isNullOrBlank()) SimlabStrings.pick(lang, "Jurusan $majorText", "$majorText Major") else null,
                leadingIcon = Icons.Default.FolderShared
            )

            Spacer(modifier = Modifier.height(12.dp))
            val stats = remember(folders.size, allDocs.size, uploadPolicy.maxFileSizeLabel, uploadPolicy.normalizedExtensions.size, primary, lang) {
                listOf(
                    SimlabMiniStatItem(
                        title = SimlabStrings.pick(lang, "FOLDER", "FOLDERS"),
                        value = "${folders.size}",
                        subtitle = SimlabStrings.pick(lang, "${allDocs.size} berkas", "${allDocs.size} files"),
                        icon = Icons.Default.Folder,
                        accentColor = primary
                    ),
                    SimlabMiniStatItem(
                        title = SimlabStrings.pick(lang, "MAKS. UPLOAD", "MAX UPLOAD"),
                        value = uploadPolicy.maxFileSizeLabel,
                        subtitle = SimlabStrings.pick(lang, "${uploadPolicy.normalizedExtensions.size} ekstensi", "${uploadPolicy.normalizedExtensions.size} extensions"),
                        icon = Icons.Default.Storage,
                        accentColor = Color(0xFF0284C7)
                    )
                )
            }
            SimlabUniformStatGrid(stats = stats)

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DocMgmtTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) primary else MaterialTheme.colorScheme.surface,
                        animationSpec = tween(durationMillis = 180),
                        label = "doc_mgmt_tab_bg"
                    )
                    val pillBorder by animateColorAsState(
                        targetValue = if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        animationSpec = tween(durationMillis = 180),
                        label = "doc_mgmt_tab_border"
                    )
                    val pillFg by animateColorAsState(
                        targetValue = if (selected) onPrimary else MaterialTheme.colorScheme.onSurface,
                        animationSpec = tween(durationMillis = 180),
                        label = "doc_mgmt_tab_fg"
                    )
                    Box(
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pillBg)
                            .border(1.dp, pillBorder, RoundedCornerShape(12.dp))
                            .clickable { activeTab = tab }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("tab_doc_mgmt_${tab.name.lowercase()}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(tab.labelFor(lang), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = pillFg)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            AnimatedContent(
                targetState = activeTab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val forward = targetState.ordinal >= initialState.ordinal
                    (slideInHorizontally(tween(220)) { width -> if (forward) width / 8 else -width / 8 } + fadeIn(tween(200)))
                        .togetherWith(
                            slideOutHorizontally(tween(180)) { width -> if (forward) -width / 10 else width / 10 } + fadeOut(tween(150))
                        )
                },
                label = "doc_mgmt_tab_content"
            ) { currentTab ->
                when (currentTab) {
                    DocMgmtTab.FOLDERS -> FolderAccessManagementTab(
                        currentUserProfile = currentUserProfile,
                        labs = labs,
                        folders = folders,
                        docs = allDocs,
                        users = allUsers,
                        onEditFolder = { folderToEdit = it },
                        onDeleteFolder = { folderToDelete = it },
                        onOpenFolderFiles = { folder -> selectedFolderFilter = folder.id; activeTab = DocMgmtTab.FILES },
                        modifier = Modifier.fillMaxSize()
                    )

                    DocMgmtTab.FILES -> FileManagementTab(
                        currentUserProfile = currentUserProfile,
                        labs = labs,
                        folders = folders,
                        docs = allDocs,
                        selectedFolderFilter = selectedFolderFilter,
                        onFolderFilterChanged = { selectedFolderFilter = it },
                        searchQuery = fileSearchQuery,
                        onSearchQueryChanged = { fileSearchQuery = it },
                        isDownloadingId = isDownloadingId,
                        onDownload = { doc ->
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
                                                    actorId = currentUserProfile?.id.orEmpty(),
                                                    actorName = currentUserProfile?.name ?: "Creator Web",
                                                    actorRole = currentUserProfile?.role ?: "creator_web",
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
                        onMoveFolder = { docToMove = it },
                        onEdit = { docToEdit = it },
                        onDelete = { docToDelete = it },
                        modifier = Modifier.fillMaxSize()
                    )

                    DocMgmtTab.POLICY -> UploadPolicySettingsTab(
                        currentPolicy = uploadPolicy,
                        onSavePolicy = { exts, maxMb ->
                            coroutineScope.launch {
                                val res = documentPolicyRepository.updateUploadPolicy(
                                    allowedExtensions = exts,
                                    maxFileSizeMb = maxMb,
                                    actorId = currentUserProfile?.id ?: "",
                                    actorName = currentUserProfile?.name ?: "Creator Web"
                                )
                                if (res.isSuccess) {
                                    auditRepository.logActivity(
                                        actorId = currentUserProfile?.id ?: "",
                                        actorName = currentUserProfile?.name ?: "Creator Web",
                                        actorRole = currentUserProfile?.role ?: "creator_web",
                                        action = "UPDATE_DOCUMENT_POLICY",
                                        entityType = "SYSTEM_CONFIG",
                                        entityId = "document_policy",
                                        labId = "GLOBAL",
                                        details = "Memperbarui kebijakan upload: Maks ${String.format(Locale.US, "%.1f", maxMb)} MB, ekstensi (${exts.joinToString(",")})"
                                    )
                                    Toast.makeText(context, SimlabStrings.pick(lang, "Kebijakan upload dokumen disimpan!", "Document upload policy saved!"), Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menyimpan kebijakan.", "Failed to save policy."), Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    val allLabsScopeLabel = if (isPermanentCreator) {
        SimlabStrings.pick(lang, "Semua Ruang Lab (Global)", "All Lab Rooms (Global)")
    } else {
        SimlabStrings.pick(
            lang,
            "Semua Ruang Lab ${currentUserProfile?.assignedMajorCode.orEmpty()}".trim(),
            "All ${currentUserProfile?.assignedMajorCode.orEmpty()} Lab Rooms".trim()
        )
    }

    if (showCreateFolderDialog) {
        AdminFolderFormDialog(
            initialFolder = null,
            allFolders = folders,
            labs = scopedLabs,
            canChooseAllLabs = isPermanentCreator,
            allLabsLabel = allLabsScopeLabel,
            currentUserProfile = currentUserProfile,
            users = allUsers,
            onDismiss = { showCreateFolderDialog = false },
            onSave = { name, desc, labScope, folderCategory, parentId, roles, userIds, allowExport ->
                val resolvedScope = MultiMajorScopePolicy.resolveRecordScopeMetadata(labScope, labs, currentUserProfile, preferGlobalShared = isPermanentCreator)
                coroutineScope.launch {
                    val res = documentPolicyRepository.addFolder(
                        name = name, description = desc, labId = labScope, category = folderCategory,
                        allowedRoles = roles, allowedUserIds = userIds,
                        actorId = currentUserProfile?.id ?: "", actorName = currentUserProfile?.name ?: "Creator Web",
                        parentFolderId = parentId, actorProfile = currentUserProfile,
                        majorId = resolvedScope.majorId, majorCode = resolvedScope.majorCode, scopeType = resolvedScope.scopeType,
                        allowExport = allowExport
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "", actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web", action = "CREATE_DOCUMENT_FOLDER",
                            entityType = "DOCUMENT_FOLDER", entityId = res.getOrDefault(""), labId = labScope,
                            details = "Membuat folder dokumen '$name' (Lab: $labScope, Kategori: $folderCategory, Roles: ${roles.joinToString(",")}, Khusus: ${userIds.size} user)"
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Folder '$name' berhasil dibuat!", "Folder '$name' created!"), Toast.LENGTH_SHORT).show()
                        showCreateFolderDialog = false
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal membuat folder.", "Failed to create folder."), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    folderToEdit?.let { editing ->
        AdminFolderFormDialog(
            initialFolder = editing,
            allFolders = folders,
            labs = scopedLabs,
            canChooseAllLabs = isPermanentCreator,
            allLabsLabel = allLabsScopeLabel,
            currentUserProfile = currentUserProfile,
            users = allUsers,
            onDismiss = { folderToEdit = null },
            onSave = { name, desc, labScope, folderCategory, parentId, roles, userIds, allowExport ->
                val resolvedScope = MultiMajorScopePolicy.resolveRecordScopeMetadata(labScope, labs, currentUserProfile, preferGlobalShared = isPermanentCreator)
                coroutineScope.launch {
                    val res = documentPolicyRepository.updateFolder(
                        folderId = editing.id, name = name, description = desc, labId = labScope, category = folderCategory,
                        allowedRoles = roles, allowedUserIds = userIds, parentFolderId = parentId, actorProfile = currentUserProfile,
                        majorId = resolvedScope.majorId, majorCode = resolvedScope.majorCode, scopeType = resolvedScope.scopeType,
                        allowExport = allowExport
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "", actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web", action = "UPDATE_DOCUMENT_FOLDER",
                            entityType = "DOCUMENT_FOLDER", entityId = editing.id, labId = labScope,
                            details = "Memperbarui folder '$name' & izin akses (Lab: $labScope, Kategori: $folderCategory, Roles: ${roles.joinToString(",")}, Khusus: ${userIds.size} user)"
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Folder '$name' & izin akses diperbarui!", "Folder '$name' & permissions updated!"), Toast.LENGTH_SHORT).show()
                        folderToEdit = null
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal memperbarui folder.", "Failed to update folder."), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    folderToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Folder '${deleting.name}'?", "Delete Folder '${deleting.name}'?"),
            message = SimlabStrings.pick(
                lang,
                "Folder akan dihapus secara permanen. Jika masih ada subfolder atau dokumen di dalamnya, pindahkan atau hapus terlebih dahulu.",
                "This folder will be permanently deleted. If it still has subfolders or documents, move or delete them first."
            ),
            confirmText = SimlabStrings.delete(lang), accentColor = Color(0xFFDC2626), confirmButtonTag = "btn_confirm_admin_delete_folder",
            onConfirm = {
                coroutineScope.launch {
                    val res = documentPolicyRepository.deleteFolder(deleting.id, currentUserProfile)
                    if (res.isSuccess) {
                        auditRepository.logActivity(currentUserProfile?.id ?: "", currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_DOCUMENT_FOLDER", "DOCUMENT_FOLDER", deleting.id, deleting.labId, "Menghapus folder dokumen '${deleting.name}'")
                        Toast.makeText(context, SimlabStrings.pick(lang, "Folder '${deleting.name}' dihapus", "Folder '${deleting.name}' deleted"), Toast.LENGTH_SHORT).show()
                        if (selectedFolderFilter == deleting.id) selectedFolderFilter = null
                        folderToDelete = null
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menghapus folder.", "Failed to delete folder."), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { folderToDelete = null }
        )
    }

    if (showUploadFileDialog) {
        val initialFolderId = selectedFolderFilter ?: folders.firstOrNull()?.id ?: ""
        CreateDocDialog(
            labs = scopedLabs, defaultLabId = scopedLabs.firstOrNull()?.code.orEmpty(), folders = folders, defaultFolderId = initialFolderId,
            uploadPolicy = uploadPolicy, userProfile = currentUserProfile, documentRepository = documentRepository,
            onDismiss = { showUploadFileDialog = false },
            onUploaded = { savedDoc, newDocId ->
                coroutineScope.launch {
                    auditRepository.logActivity(currentUserProfile?.id ?: "", currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "CREATE_DOCUMENT", "DOCUMENT", newDocId, savedDoc.labId, "Mengunggah file '${savedDoc.fileName}' (${savedDoc.fileSize}) ke folder '${savedDoc.folderName.ifBlank { "Umum" }}'")
                    Toast.makeText(context, SimlabStrings.pick(lang, "Berkas '${savedDoc.title}' berhasil diunggah!", "File '${savedDoc.title}' uploaded!"), Toast.LENGTH_SHORT).show()
                    showUploadFileDialog = false
                }
            }
        )
    }

    docToEdit?.let { doc ->
        val editableLabs = (scopedLabs + labs.filter { it.code == doc.labId }).distinctBy { it.code }
        EditDocDialog(
            doc = doc, labs = editableLabs, folders = folders, uploadPolicy = uploadPolicy,
            documentRepository = documentRepository, userProfile = currentUserProfile,
            onDismiss = { docToEdit = null },
            onUpdated = { updated ->
                coroutineScope.launch {
                    auditRepository.logActivity(currentUserProfile?.id ?: "", currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "UPDATE_DOCUMENT", "DOCUMENT", updated.id, updated.labId, "Memperbarui berkas '${updated.title}' (Folder: ${updated.folderName.ifBlank { "Umum" }})")
                    Toast.makeText(context, SimlabStrings.pick(lang, "Berkas diperbarui!", "File updated!"), Toast.LENGTH_SHORT).show()
                    docToEdit = null
                }
            }
        )
    }

    docToMove?.let { doc ->
        MoveFileFolderDialog(
            doc = doc, folders = folders, onDismiss = { docToMove = null },
            onConfirmMove = { targetId, targetName ->
                coroutineScope.launch {
                    val res = documentRepository.moveDocumentToFolder(doc.id, targetId, targetName)
                    if (res.isSuccess) {
                        auditRepository.logActivity(currentUserProfile?.id ?: "", currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "MOVE_DOCUMENT_FOLDER", "DOCUMENT", doc.id, doc.labId, "Memindahkan '${doc.title}' ke folder '${targetName.ifBlank { "Tanpa Folder (Umum)" }}'")
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Berkas dipindahkan ke '${targetName.ifBlank { "Umum" }}'",
                                "File moved to '${targetName.ifBlank { "General" }}'"
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                        docToMove = null
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal memindahkan berkas.", "Failed to move file."), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    docToDelete?.let { doc ->
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Berkas Dokumen?", "Delete Document File?"),
            message = SimlabStrings.pick(
                lang,
                "Anda yakin ingin menghapus berkas '${doc.title}' (${doc.fileName}) secara permanen?",
                "Are you sure you want to permanently delete file '${doc.title}' (${doc.fileName})?"
            ),
            confirmText = SimlabStrings.delete(lang), accentColor = Color(0xFFDC2626), confirmButtonTag = "btn_confirm_admin_delete_doc",
            onConfirm = {
                coroutineScope.launch {
                    val res = documentRepository.deleteDocument(doc.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(currentUserProfile?.id ?: "", currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_DOCUMENT", "DOCUMENT", doc.id, doc.labId, "Menghapus dokumen '${doc.title}' melalui Manajemen File")
                        Toast.makeText(context, SimlabStrings.pick(lang, "Berkas dihapus", "File deleted"), Toast.LENGTH_SHORT).show()
                        docToDelete = null
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menghapus berkas.", "Failed to delete file."), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { docToDelete = null }
        )
    }
}
