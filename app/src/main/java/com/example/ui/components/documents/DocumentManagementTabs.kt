package com.example.ui.components.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.categoryDisplayLabelFor
import com.example.ui.theme.shortLabelFor
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FolderAccessManagementTab(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    folders: List<DocumentFolder>,
    docs: List<LabDocument>,
    users: List<UserProfile>,
    onEditFolder: (DocumentFolder) -> Unit,
    onDeleteFolder: (DocumentFolder) -> Unit,
    onOpenFolderFiles: (DocumentFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    if (folders.isEmpty()) {
        Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SimlabEmptyState(
                icon = Icons.Default.Folder,
                title = SimlabStrings.pick(lang, "Belum Ada Folder", "No Folders Yet"),
                subtitle = SimlabStrings.pick(lang, "Ketuk + untuk membuat folder baru.", "Tap + to create a new folder.")
            )
        }
        return
    }

    val folderById = remember(folders) { folders.associateBy { it.id } }
    val docCountByFolder = remember(docs) {
        docs.filter { it.folderId.isNotBlank() }.groupingBy { it.folderId }.eachCount()
    }
    val subCountByFolder = remember(folders) {
        folders.filter { it.parentFolderId.isNotBlank() }.groupingBy { it.parentFolderId }.eachCount()
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 310.dp, maxColumns = 2)
        val isCompactCard = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            simlabAdaptiveGridRows(
                items = folders,
                columns = columns,
                isCompact = isCompactCard,
                keyPrefix = "adm_fld",
                keySelector = { it.id.ifBlank { it.name } },
                contentType = "admin_folder_card"
            ) { folder, compact ->
                AdminFolderCard(
                    folder = folder,
                    folderById = folderById,
                    canModifyFolder = folder.canUserModify(currentUserProfile, labs),
                    fileCount = docCountByFolder[folder.id] ?: 0,
                    subCount = subCountByFolder[folder.id] ?: 0,
                    users = users,
                    isCompact = compact,
                    onOpen = { onOpenFolderFiles(folder) },
                    onEdit = { onEditFolder(folder) },
                    onDelete = { onDeleteFolder(folder) }
                )
            }
            item(key = "adm_fld_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminFolderCard(
    folder: DocumentFolder,
    folderById: Map<String, DocumentFolder>,
    canModifyFolder: Boolean,
    fileCount: Int,
    subCount: Int,
    users: List<UserProfile>,
    isCompact: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val pathLabel = remember(folder, folderById) { buildFolderPathLabel(folder, folderById) }
    val roleLabels = remember(folder.allowedRoles, lang) { folder.allowedRoles.map { UserRole.fromCode(it).shortLabelFor(lang) } }
    val specialUserNames = remember(folder.allowedUserIds, users) {
        folder.allowedUserIds.mapNotNull { uidOrEmail ->
            users.firstOrNull { it.id == uidOrEmail || it.email.equals(uidOrEmail, ignoreCase = true) }?.name
                ?: uidOrEmail.takeIf { it.contains("@") }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onOpen() }
            .padding(if (isCompact) 12.dp else 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = pathLabel,
                                fontSize = if (isCompact) 13.sp else 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "$subCount sub • $fileCount berkas • Oleh ${folder.createdByName.ifBlank { "Creator" }}",
                                    "$subCount sub • $fileCount file(s) • By ${folder.createdByName.ifBlank { "Creator" }}"
                                ),
                                fontSize = 10.5.sp,
                                color = primary,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (canModifyFolder) {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("btn_edit_folder_${folder.name}")
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Ubah Folder & Akses", "Edit Folder & Access"), tint = primary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("btn_delete_folder_${folder.name}")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Folder", "Delete Folder"), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                            }
                        }
                    } else {
                        Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Lock, contentDescription = SimlabStrings.pick(lang, "Baca Saja", "Read Only"), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                if (folder.description.isNotBlank()) {
                    Text(
                        text = folder.description,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val labScopeBadge = if (folder.labId == "ALL") {
                        if (folder.majorCode.isNotBlank() && folder.majorCode != Lab.SHARED_MAJOR_CODE) {
                            SimlabStrings.pick(lang, "Semua Ruang Lab ${folder.majorCode}", "All ${folder.majorCode} Lab Rooms")
                        } else {
                            SimlabStrings.allLabRooms(lang)
                        }
                    } else {
                        folder.labId
                    }
                    SimlabStatusBadge(text = labScopeBadge, variant = BadgeVariant.INFO)
                    SimlabStatusBadge(
                        text = folder.categoryDisplayLabelFor(lang),
                        variant = if (folder.category == DocumentFolder.CATEGORY_ALL || folder.category.isBlank()) BadgeVariant.NEUTRAL else BadgeVariant.WARNING
                    )
                    Icon(Icons.Default.Group, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp).align(Alignment.CenterVertically))
                    roleLabels.forEach { label ->
                        SimlabStatusBadge(text = label, variant = BadgeVariant.INFO)
                    }
                    if (folder.allowedUserIds.isNotEmpty()) {
                        SimlabStatusBadge(text = SimlabStrings.pick(lang, "+${folder.allowedUserIds.size} Akun", "+${folder.allowedUserIds.size} Accounts"), variant = BadgeVariant.PURPLE)
                    }
                }
            }

            if (specialUserNames.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = SimlabStrings.pick(lang, "Akses khusus: ${specialUserNames.joinToString(", ")}", "Special access: ${specialUserNames.joinToString(", ")}"),
                    fontSize = 10.sp,
                    color = Color(0xFF7C3AED),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileManagementTab(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    folders: List<DocumentFolder>,
    docs: List<LabDocument>,
    selectedFolderFilter: String?,
    onFolderFilterChanged: (String?) -> Unit,
    searchQuery: String,
    onSearchQueryChanged: (String) -> Unit,
    isDownloadingId: String?,
    onDownload: (LabDocument) -> Unit,
    onMoveFolder: (LabDocument) -> Unit,
    onEdit: (LabDocument) -> Unit,
    onDelete: (LabDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val docCountByFolder = remember(docs) {
        docs.filter { it.folderId.isNotBlank() }.groupingBy { it.folderId }.eachCount()
    }
    val unfiledCount = remember(docs) { docs.count { it.folderId.isBlank() } }

    val filteredDocs = remember(docs, selectedFolderFilter, searchQuery) {
        docs.filter { doc ->
            val matchFolder = when (selectedFolderFilter) {
                null -> true
                "" -> doc.folderId.isBlank()
                else -> doc.folderId == selectedFolderFilter
            }
            val matchSearch = searchQuery.isBlank() ||
                doc.title.contains(searchQuery, ignoreCase = true) ||
                doc.fileName.contains(searchQuery, ignoreCase = true) ||
                doc.labId.contains(searchQuery, ignoreCase = true) ||
                doc.folderName.contains(searchQuery, ignoreCase = true)
            matchFolder && matchSearch
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        SimlabSearchFilterBar(
            query = searchQuery,
            onQueryChanged = onSearchQueryChanged,
            placeholder = SimlabStrings.pick(lang, "Cari berkas, judul, atau folder...", "Search files, titles, or folders...")
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(label = SimlabStrings.pick(lang, "Semua Folder", "All Folders"), count = docs.size, isSelected = selectedFolderFilter == null, onClick = { onFolderFilterChanged(null) })
            ConditionFilterChip(label = SimlabStrings.pick(lang, "Umum", "General"), count = unfiledCount, isSelected = selectedFolderFilter == "", onClick = { onFolderFilterChanged("") })
            folders.forEach { folder ->
                ConditionFilterChip(label = folder.name, count = docCountByFolder[folder.id] ?: 0, isSelected = selectedFolderFilter == folder.id, onClick = { onFolderFilterChanged(folder.id) })
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filteredDocs.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                SimlabEmptyState(
                    icon = Icons.Default.FolderOpen,
                    title = SimlabStrings.pick(lang, "Berkas Kosong", "No Files Found"),
                    subtitle = SimlabStrings.pick(lang, "Tidak ada berkas yang cocok.", "No matching files found."),
                    actionLabel = if (selectedFolderFilter != null || searchQuery.isNotBlank()) SimlabStrings.pick(lang, "Reset Filter", "Reset Filters") else null,
                    onActionClick = {
                        onFolderFilterChanged(null)
                        onSearchQueryChanged("")
                    }
                )
            }
        } else {
            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                val isCompactCard = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

                LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    simlabAdaptiveGridRows(
                        items = filteredDocs,
                        columns = columns,
                        isCompact = isCompactCard,
                        keyPrefix = "adm_file",
                        keySelector = { it.id.ifBlank { it.title + it.fileName } },
                        contentType = "admin_file_card"
                    ) { doc, compact ->
                        AdminFileCard(
                            doc = doc,
                            canModifyDoc = doc.canUserModify(currentUserProfile, labs),
                            isDownloading = isDownloadingId == doc.id,
                            anyDownloading = isDownloadingId != null,
                            isCompact = compact,
                            onDownload = { onDownload(doc) },
                            onMoveFolder = { onMoveFolder(doc) },
                            onEdit = { onEdit(doc) },
                            onDelete = { onDelete(doc) }
                        )
                    }
                    item(key = "adm_file_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminFileCard(
    doc: LabDocument,
    canModifyDoc: Boolean,
    isDownloading: Boolean,
    anyDownloading: Boolean,
    isCompact: Boolean,
    onDownload: () -> Unit,
    onMoveFolder: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val extBadge = doc.fileExtension.uppercase().ifBlank { "FILE" }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                    FlowRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SimlabStatusBadge(text = extBadge, variant = BadgeVariant.INFO)
                        SimlabStatusBadge(text = doc.labId.ifBlank { "ALL" }, variant = BadgeVariant.SUCCESS)
                        SimlabStatusBadge(text = doc.folderName.ifBlank { SimlabStrings.pick(lang, "Umum", "General") }, variant = BadgeVariant.PURPLE)
                    }
                    Text(doc.fileSize, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Text(doc.title, fontSize = if (isCompact) 12.5.sp else 13.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${doc.fileName} • ${SimlabStrings.pick(lang, "Oleh", "By")} ${doc.uploadedByName.ifBlank { SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager") }}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canModifyDoc) {
                    OutlinedButton(onClick = onMoveFolder, shape = RoundedCornerShape(8.dp), modifier = Modifier.height(36.dp)) {
                        Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.pick(lang, "Pindah", "Move"), fontSize = 11.sp)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }
                IconButton(onClick = onDownload, enabled = !anyDownloading, modifier = Modifier.size(44.dp)) {
                    if (isDownloading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = primary)
                    } else {
                        Icon(Icons.Default.Download, contentDescription = SimlabStrings.pick(lang, "Unduh", "Download"), tint = primary, modifier = Modifier.size(18.dp))
                    }
                }
                if (canModifyDoc) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Edit Berkas", "Edit File"), tint = primary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Berkas", "Delete File"), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
