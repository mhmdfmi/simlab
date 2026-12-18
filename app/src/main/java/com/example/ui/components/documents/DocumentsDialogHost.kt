package com.example.ui.components.documents

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.documents.DocumentPolicyRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.util.DocumentUriTransferHelper
import kotlinx.coroutines.launch
import com.example.ui.components.shared.SimlabConfirmDialog

@Composable
fun DocumentsDialogHost(
    userProfile: UserProfile?,
    labs: List<Lab>,
    scopedLabs: List<Lab>,
    accessibleFolders: List<DocumentFolder>,
    visibleFolders: List<DocumentFolder>,
    folderById: Map<String, DocumentFolder>,
    currentOpenFolder: DocumentFolder?,
    activeLabFilter: String,
    selectedFolderFilter: String?,
    uploadPolicy: DocumentUploadPolicy,
    isPermanentCreator: Boolean,
    canChooseAllLabs: Boolean,
    showCreateFolderDialog: Boolean,
    folderToEdit: DocumentFolder?,
    folderToDelete: DocumentFolder?,
    showAddDialog: Boolean,
    docToEdit: LabDocument?,
    docToDelete: LabDocument?,
    docDetailToShow: LabDocument?,
    isDownloadingId: String?,
    onDownloadingIdChange: (String?) -> Unit,
    onSelectedFolderFilterChange: (String?) -> Unit,
    onDismissCreateFolder: () -> Unit,
    onDismissEditFolder: () -> Unit,
    onDismissDeleteFolder: () -> Unit,
    onDismissAddDoc: () -> Unit,
    onDismissEditDoc: () -> Unit,
    onDismissDeleteDoc: () -> Unit,
    onDismissDetail: () -> Unit,
    documentRepository: DocumentRepository,
    documentPolicyRepository: DocumentPolicyRepository,
    auditRepository: AuditRepository,
    docPreviewToShow: LabDocument? = null,
    onOpenPreview: (LabDocument) -> Unit = {},
    onDismissPreview: () -> Unit = {}
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val scopeAllLabel = if (isPermanentCreator) {
        SimlabStrings.pick(lang, "Semua Ruang Lab (Global)", "All Lab Rooms (Global)")
    } else {
        SimlabStrings.pick(
            lang,
            "Semua Ruang Lab ${userProfile?.assignedMajorCode.orEmpty()}".trim(),
            "All ${userProfile?.assignedMajorCode.orEmpty()} Lab Rooms".trim()
        )
    }

    if (showCreateFolderDialog) {
        val defaultFolderLab = when {
            currentOpenFolder != null && currentOpenFolder.labId != "ALL" -> currentOpenFolder.labId
            activeLabFilter != "ALL" && scopedLabs.any { it.code == activeLabFilter } -> activeLabFilter
            else -> scopedLabs.firstOrNull()?.code.orEmpty()
        }
        UserFolderFormDialog(
            initialFolder = null,
            defaultParentFolder = currentOpenFolder,
            availableParentFolders = visibleFolders,
            labs = scopedLabs,
            canChooseAllLabs = canChooseAllLabs,
            defaultLabId = defaultFolderLab,
            allLabsLabel = scopeAllLabel,
            onDismiss = onDismissCreateFolder,
            onSave = { name, desc, labScope, folderCategory, parentId, roles, allowExport ->
                val resolvedScope = MultiMajorScopePolicy.resolveRecordScopeMetadata(labScope, labs, userProfile, preferGlobalShared = isPermanentCreator)
                coroutineScope.launch {
                    val res = documentPolicyRepository.addFolder(
                        name = name,
                        description = desc,
                        labId = labScope,
                        category = folderCategory,
                        allowedRoles = roles,
                        allowedUserIds = emptyList(),
                        actorId = userProfile?.id ?: "",
                        actorName = userProfile?.name ?: "Pengelola Lab",
                        parentFolderId = parentId,
                        actorProfile = userProfile,
                        majorId = resolvedScope.majorId,
                        majorCode = resolvedScope.majorCode,
                        scopeType = resolvedScope.scopeType,
                        allowExport = allowExport
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id ?: "",
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "CREATE_DOCUMENT_FOLDER",
                            entityType = "DOCUMENT_FOLDER",
                            entityId = res.getOrDefault(""),
                            labId = labScope,
                            details = "Membuat folder dokumen '$name' (Lab: $labScope, Kategori: $folderCategory" +
                                (if (parentId.isNotBlank()) ", Induk: ${folderById[parentId]?.name ?: parentId}" else "") + ")"
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Folder '$name' berhasil dibuat!", "Folder '$name' created!"), Toast.LENGTH_SHORT).show()
                        onDismissCreateFolder()
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal membuat folder.", "Failed to create folder."), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    folderToEdit?.let { editing ->
        UserFolderFormDialog(
            initialFolder = editing,
            defaultParentFolder = folderById[editing.parentFolderId],
            availableParentFolders = accessibleFolders,
            labs = scopedLabs,
            canChooseAllLabs = canChooseAllLabs,
            defaultLabId = editing.labId,
            allLabsLabel = scopeAllLabel,
            onDismiss = onDismissEditFolder,
            onSave = { name, desc, labScope, folderCategory, parentId, roles, allowExport ->
                val resolvedScope = MultiMajorScopePolicy.resolveRecordScopeMetadata(labScope, labs, userProfile, preferGlobalShared = isPermanentCreator)
                coroutineScope.launch {
                    val res = documentPolicyRepository.updateFolder(
                        folderId = editing.id,
                        name = name,
                        description = desc,
                        labId = labScope,
                        category = folderCategory,
                        allowedRoles = roles,
                        allowedUserIds = editing.allowedUserIds,
                        parentFolderId = parentId,
                        actorProfile = userProfile,
                        majorId = resolvedScope.majorId,
                        majorCode = resolvedScope.majorCode,
                        scopeType = resolvedScope.scopeType,
                        allowExport = allowExport
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id ?: "",
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "UPDATE_DOCUMENT_FOLDER",
                            entityType = "DOCUMENT_FOLDER",
                            entityId = editing.id,
                            labId = labScope,
                            details = "Memperbarui folder '$name' (Lab: $labScope, Kategori: $folderCategory)"
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Folder '$name' diperbarui!", "Folder '$name' updated!"), Toast.LENGTH_SHORT).show()
                        onDismissEditFolder()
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
                "Anda yakin ingin menghapus folder '${deleting.name}' secara permanen? Pastikan tidak ada subfolder atau dokumen di dalamnya.",
                "Are you sure you want to permanently delete folder '${deleting.name}'? Make sure it contains no subfolders or documents."
            ),
            confirmText = SimlabStrings.pick(lang, "Hapus Folder", "Delete Folder"),
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_delete_folder",
            onConfirm = {
                coroutineScope.launch {
                    val res = documentPolicyRepository.deleteFolder(deleting.id, userProfile)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id ?: "",
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "DELETE_DOCUMENT_FOLDER",
                            entityType = "DOCUMENT_FOLDER",
                            entityId = deleting.id,
                            labId = deleting.labId,
                            details = "Menghapus folder dokumen '${deleting.name}'"
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Folder '${deleting.name}' dihapus", "Folder '${deleting.name}' deleted"), Toast.LENGTH_SHORT).show()
                        if (selectedFolderFilter == deleting.id) {
                            onSelectedFolderFilterChange(deleting.parentFolderId.takeIf { it.isNotBlank() })
                        }
                        onDismissDeleteFolder()
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menghapus folder.", "Failed to delete folder."), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = onDismissDeleteFolder
        )
    }

    if (showAddDialog) {
        val defaultUploadLab = when {
            currentOpenFolder != null && currentOpenFolder.labId != "ALL" && scopedLabs.any { it.code == currentOpenFolder.labId } ->
                currentOpenFolder.labId
            activeLabFilter != "ALL" && scopedLabs.any { it.code == activeLabFilter } ->
                activeLabFilter
            else -> scopedLabs.firstOrNull()?.code ?: labs.firstOrNull()?.code.orEmpty()
        }
        CreateDocDialog(
            labs = scopedLabs,
            defaultLabId = defaultUploadLab,
            folders = accessibleFolders,
            defaultFolderId = selectedFolderFilter.orEmpty(),
            uploadPolicy = uploadPolicy,
            userProfile = userProfile,
            documentRepository = documentRepository,
            onDismiss = onDismissAddDoc,
            onUploaded = { savedDoc, newDocId ->
                coroutineScope.launch {
                    auditRepository.logActivity(
                        actorId = userProfile?.id ?: "",
                        actorName = userProfile?.name ?: "Pengelola Lab",
                        actorRole = userProfile?.role ?: "staf_lab",
                        action = "CREATE_DOCUMENT",
                        entityType = "DOCUMENT",
                        entityId = newDocId,
                        labId = savedDoc.labId,
                        details = "Mengunggah dokumen '${savedDoc.title}' (${savedDoc.category}, ${savedDoc.fileSize}) ke Lab ${savedDoc.labId}" +
                            if (savedDoc.folderName.isNotBlank()) " [Folder: ${savedDoc.folderName}]" else ""
                    )
                    Toast.makeText(context, SimlabStrings.pick(lang, "Dokumen '${savedDoc.title}' berhasil disimpan!", "Document '${savedDoc.title}' saved!"), Toast.LENGTH_SHORT).show()
                    onDismissAddDoc()
                }
            }
        )
    }

    docToEdit?.let { doc ->
        val editableLabs = (scopedLabs + labs.filter { it.code == doc.labId }).distinctBy { it.code }
        EditDocDialog(
            doc = doc,
            labs = editableLabs,
            folders = accessibleFolders,
            uploadPolicy = uploadPolicy,
            documentRepository = documentRepository,
            userProfile = userProfile,
            onDismiss = onDismissEditDoc,
            onUpdated = { updatedDoc ->
                coroutineScope.launch {
                    auditRepository.logActivity(
                        actorId = userProfile?.id ?: "",
                        actorName = userProfile?.name ?: "Pengelola Lab",
                        actorRole = userProfile?.role ?: "staf_lab",
                        action = "UPDATE_DOCUMENT",
                        entityType = "DOCUMENT",
                        entityId = updatedDoc.id,
                        labId = updatedDoc.labId,
                        details = "Memperbarui dokumen '${updatedDoc.title}' (${updatedDoc.category})" +
                            if (updatedDoc.folderName.isNotBlank()) " [Folder: ${updatedDoc.folderName}]" else ""
                    )
                    Toast.makeText(context, SimlabStrings.pick(lang, "Dokumen '${updatedDoc.title}' berhasil diperbarui!", "Document '${updatedDoc.title}' updated!"), Toast.LENGTH_SHORT).show()
                    onDismissEditDoc()
                }
            }
        )
    }

    docToDelete?.let { doc ->
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Dokumen?", "Delete Document?"),
            message = SimlabStrings.pick(
                lang,
                "Anda yakin ingin menghapus '${doc.title}' (${doc.fileName}) secara permanen? Tindakan ini tidak dapat dibatalkan.",
                "Are you sure you want to permanently delete '${doc.title}' (${doc.fileName})? This action cannot be undone."
            ),
            confirmText = SimlabStrings.delete(lang),
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_delete_doc",
            onConfirm = {
                coroutineScope.launch {
                    val res = documentRepository.deleteDocument(doc.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile?.id ?: "",
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "DELETE_DOCUMENT",
                            entityType = "DOCUMENT",
                            entityId = doc.id,
                            labId = doc.labId,
                            details = "Menghapus dokumen '${doc.title}' dari Lab ${doc.labId}"
                        )
                        Toast.makeText(context, SimlabStrings.pick(lang, "Dokumen dihapus", "Document deleted"), Toast.LENGTH_SHORT).show()
                    } else {
                        val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menghapus dokumen.", "Failed to delete document.")
                        Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    }
                    onDismissDeleteDoc()
                }
            },
            onDismiss = onDismissDeleteDoc
        )
    }

    val triggerDownload: (LabDocument) -> Unit = { target ->
        if (isDownloadingId == null) {
            coroutineScope.launch {
                onDownloadingIdChange(target.id)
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
                onDownloadingIdChange(null)
            }
        }
    }

    docDetailToShow?.let { doc ->
        val allowDocExport = folderById[doc.folderId]?.allowExport ?: true
        DocumentDetailDialog(
            doc = doc,
            allowExport = allowDocExport,
            onDismiss = onDismissDetail,
            onPreview = { target ->
                onDismissDetail()
                onOpenPreview(target)
            },
            onDownload = { target ->
                onDismissDetail()
                triggerDownload(target)
            }
        )
    }

    docPreviewToShow?.let { doc ->
        val allowDocExport = folderById[doc.folderId]?.allowExport ?: true
        DocumentPreviewDialog(
            doc = doc,
            allowExport = allowDocExport,
            documentRepository = documentRepository,
            isDownloading = isDownloadingId == doc.id,
            onDownload = { target -> triggerDownload(target) },
            onDismiss = onDismissPreview
        )
    }
}
