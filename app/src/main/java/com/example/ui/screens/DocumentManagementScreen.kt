package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.example.data.repository.UserRepository
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.AdminFolderFormDialog
import com.example.ui.components.CreateDocDialog
import com.example.ui.components.EditDocDialog
import com.example.ui.components.FileManagementTab
import com.example.ui.components.FolderAccessManagementTab
import com.example.ui.components.MoveFileFolderDialog
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabStatChip
import com.example.ui.components.UploadPolicySettingsTab
import com.example.ui.theme.TealDark
import com.example.util.DocumentUriTransferHelper
import kotlinx.coroutines.launch
import java.util.Locale

private enum class DocMgmtTab(val title: String) {
    FOLDERS("Folder & Akses"),
    FILES("Manajemen File"),
    POLICY("Ekstensi & Kapasitas")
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
                Icon(Icons.Default.Lock, contentDescription = "Akses Dibatasi", tint = Color(0xFFEF4444), modifier = Modifier.size(48.dp))
                Text("Akses Khusus Creator Web", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    "Menu Manajemen File, Folder Dokumen, Ekstensi File, dan Kapasitas Upload hanya dapat diakses oleh pengguna dengan peran Creator Web.",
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
    val rawFolders by foldersFlow.collectAsState(initial = emptyList())
    val folders = remember(rawFolders, currentUserProfile, labs) {
        MultiMajorScopePolicy.filterScopedFolders(rawFolders, currentUserProfile, labs)
    }

    val uploadPolicyFlow = remember(documentPolicyRepository) { documentPolicyRepository.observeUploadPolicy() }
    val uploadPolicy by uploadPolicyFlow.collectAsState(initial = DocumentUploadPolicy())
    val usersFlow = remember(userRepository) { userRepository.observeAllUsers() }
    val allUsers by usersFlow.collectAsState(initial = emptyList())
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
    val docState by docsFlow.collectAsState(initial = DocumentListState())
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

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            when (activeTab) {
                DocMgmtTab.FOLDERS -> FloatingActionButton(
                    onClick = { showCreateFolderDialog = true },
                    containerColor = TealDark,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_doc_folder")
                ) { Icon(Icons.Default.CreateNewFolder, contentDescription = "Tambah Folder") }

                DocMgmtTab.FILES -> FloatingActionButton(
                    onClick = { showUploadFileDialog = true },
                    containerColor = TealDark,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_admin_upload_file")
                ) { Icon(Icons.Default.UploadFile, contentDescription = "Unggah File Dokumen") }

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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FolderShared, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Manajemen File & Folder Dokumen", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    val majorText = majors.firstOrNull { it.id == currentUserProfile?.assignedMajorId }?.code
                        ?: currentUserProfile?.assignedMajorCode?.takeIf { it.isNotBlank() }
                    Text(
                        text = if (!isPermanentCreator && !majorText.isNullOrBlank()) {
                            "Atur folder & file jurusan $majorText sesuai penugasan lab Anda"
                        } else {
                            "Atur folder, hak akses pengguna, ekstensi file, & kapasitas maksimal (Khusus Creator Web)"
                        },
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SimlabStatChip(title = "FOLDER", value = "${folders.size}", subtitle = "${allDocs.size} file tersimpan", icon = Icons.Default.Folder, iconTint = TealDark, iconBgColor = Color(0x200F766E), modifier = Modifier.weight(1f))
                SimlabStatChip(title = "MAKS. UPLOAD", value = uploadPolicy.maxFileSizeLabel, subtitle = "${uploadPolicy.normalizedExtensions.size} ekstensi aktif", icon = Icons.Default.Storage, iconTint = Color(0xFF0284C7), iconBgColor = Color(0x200284C7), modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DocMgmtTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) TealDark else MaterialTheme.colorScheme.surface)
                            .border(1.dp, if (selected) TealDark else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable { activeTab = tab }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("tab_doc_mgmt_${tab.name.lowercase()}")
                    ) {
                        Text(tab.title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            when (activeTab) {
                DocMgmtTab.FOLDERS -> FolderAccessManagementTab(
                    currentUserProfile = currentUserProfile,
                    labs = labs,
                    folders = folders,
                    docs = allDocs,
                    users = allUsers,
                    onEditFolder = { folderToEdit = it },
                    onDeleteFolder = { folderToDelete = it },
                    onOpenFolderFiles = { folder -> selectedFolderFilter = folder.id; activeTab = DocMgmtTab.FILES },
                    modifier = Modifier.weight(1f)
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
                                DocumentUriTransferHelper.downloadAndOpenFile(context, documentRepository, doc)
                                isDownloadingId = null
                            }
                        }
                    },
                    onMoveFolder = { docToMove = it },
                    onEdit = { docToEdit = it },
                    onDelete = { docToDelete = it },
                    modifier = Modifier.weight(1f)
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
                                Toast.makeText(context, "Kebijakan upload dokumen disimpan!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Gagal menyimpan: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showCreateFolderDialog) {
        AdminFolderFormDialog(
            initialFolder = null,
            allFolders = folders,
            labs = scopedLabs,
            canChooseAllLabs = isPermanentCreator,
            allLabsLabel = if (isPermanentCreator) "Semua Lab (Global)" else "Semua Lab ${currentUserProfile?.assignedMajorCode.orEmpty()}".trim(),
            currentUserProfile = currentUserProfile,
            users = allUsers,
            onDismiss = { showCreateFolderDialog = false },
            onSave = { name, desc, labScope, folderCategory, parentId, roles, userIds ->
                val resolvedScope = MultiMajorScopePolicy.resolveRecordScopeMetadata(labScope, labs, currentUserProfile, preferGlobalShared = isPermanentCreator)
                coroutineScope.launch {
                    val res = documentPolicyRepository.addFolder(
                        name = name, description = desc, labId = labScope, category = folderCategory,
                        allowedRoles = roles, allowedUserIds = userIds,
                        actorId = currentUserProfile?.id ?: "", actorName = currentUserProfile?.name ?: "Creator Web",
                        parentFolderId = parentId, actorProfile = currentUserProfile,
                        majorId = resolvedScope.majorId, majorCode = resolvedScope.majorCode, scopeType = resolvedScope.scopeType
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "", actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web", action = "CREATE_DOCUMENT_FOLDER",
                            entityType = "DOCUMENT_FOLDER", entityId = res.getOrDefault(""), labId = labScope,
                            details = "Membuat folder dokumen '$name' (Lab: $labScope, Kategori: $folderCategory, Roles: ${roles.joinToString(",")}, Khusus: ${userIds.size} user)"
                        )
                        Toast.makeText(context, "Folder '$name' berhasil dibuat!", Toast.LENGTH_SHORT).show()
                        showCreateFolderDialog = false
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal membuat folder.", Toast.LENGTH_LONG).show()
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
            allLabsLabel = if (isPermanentCreator) "Semua Lab (Global)" else "Semua Lab ${currentUserProfile?.assignedMajorCode.orEmpty()}".trim(),
            currentUserProfile = currentUserProfile,
            users = allUsers,
            onDismiss = { folderToEdit = null },
            onSave = { name, desc, labScope, folderCategory, parentId, roles, userIds ->
                val resolvedScope = MultiMajorScopePolicy.resolveRecordScopeMetadata(labScope, labs, currentUserProfile, preferGlobalShared = isPermanentCreator)
                coroutineScope.launch {
                    val res = documentPolicyRepository.updateFolder(
                        folderId = editing.id, name = name, description = desc, labId = labScope, category = folderCategory,
                        allowedRoles = roles, allowedUserIds = userIds, parentFolderId = parentId, actorProfile = currentUserProfile,
                        majorId = resolvedScope.majorId, majorCode = resolvedScope.majorCode, scopeType = resolvedScope.scopeType
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "", actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web", action = "UPDATE_DOCUMENT_FOLDER",
                            entityType = "DOCUMENT_FOLDER", entityId = editing.id, labId = labScope,
                            details = "Memperbarui folder '$name' & izin akses (Lab: $labScope, Kategori: $folderCategory, Roles: ${roles.joinToString(",")}, Khusus: ${userIds.size} user)"
                        )
                        Toast.makeText(context, "Folder '$name' & izin akses diperbarui!", Toast.LENGTH_SHORT).show()
                        folderToEdit = null
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal memperbarui folder.", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    folderToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = "Hapus Folder '${deleting.name}'?",
            message = "Folder akan dihapus secara permanen. Jika masih ada subfolder atau dokumen di dalamnya, pindahkan atau hapus terlebih dahulu.",
            confirmText = "Hapus", accentColor = Color(0xFFDC2626), confirmButtonTag = "btn_confirm_admin_delete_folder",
            onConfirm = {
                coroutineScope.launch {
                    val res = documentPolicyRepository.deleteFolder(deleting.id, currentUserProfile)
                    if (res.isSuccess) {
                        auditRepository.logActivity(currentUserProfile?.id ?: "", currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_DOCUMENT_FOLDER", "DOCUMENT_FOLDER", deleting.id, deleting.labId, "Menghapus folder dokumen '${deleting.name}'")
                        Toast.makeText(context, "Folder '${deleting.name}' dihapus", Toast.LENGTH_SHORT).show()
                        if (selectedFolderFilter == deleting.id) selectedFolderFilter = null
                        folderToDelete = null
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menghapus folder.", Toast.LENGTH_LONG).show()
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
                    Toast.makeText(context, "Berkas '${savedDoc.title}' berhasil diunggah!", Toast.LENGTH_SHORT).show()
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
                    Toast.makeText(context, "Berkas diperbarui!", Toast.LENGTH_SHORT).show()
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
                        Toast.makeText(context, "Berkas dipindahkan ke '${targetName.ifBlank { "Umum" }}'", Toast.LENGTH_SHORT).show()
                        docToMove = null
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal memindahkan berkas", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    docToDelete?.let { doc ->
        SimlabConfirmDialog(
            title = "Hapus File Dokumen?",
            message = "Anda yakin ingin menghapus berkas '${doc.title}' (${doc.fileName}) secara permanen?",
            confirmText = "Hapus", accentColor = Color(0xFFDC2626), confirmButtonTag = "btn_confirm_admin_delete_doc",
            onConfirm = {
                coroutineScope.launch {
                    val res = documentRepository.deleteDocument(doc.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(currentUserProfile?.id ?: "", currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_DOCUMENT", "DOCUMENT", doc.id, doc.labId, "Menghapus dokumen '${doc.title}' melalui Manajemen File")
                        Toast.makeText(context, "Berkas dihapus", Toast.LENGTH_SHORT).show()
                        docToDelete = null
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menghapus berkas.", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { docToDelete = null }
        )
    }
}
