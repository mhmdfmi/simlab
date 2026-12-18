package com.example.ui.components.documents

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.categoryDisplayLabelFor
import com.example.ui.theme.labelFor
import com.example.ui.theme.shortLabelFor
import com.example.ui.components.shared.ConditionFilterChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminFolderFormDialog(
    initialFolder: DocumentFolder?,
    allFolders: List<DocumentFolder>,
    labs: List<Lab>,
    canChooseAllLabs: Boolean,
    allLabsLabel: String = "",
    currentUserProfile: UserProfile?,
    users: List<UserProfile>,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        description: String,
        labScope: String,
        category: String,
        parentFolderId: String,
        allowedRoles: List<String>,
        allowedUserIds: List<String>,
        allowExport: Boolean
    ) -> Unit
) {
    val lang = LocalAppLanguage.current
    val resolvedAllLabsLabel = allLabsLabel.ifBlank { SimlabStrings.allLabRooms(lang) }
    val folderById = remember(allFolders) { allFolders.associateBy { it.id } }
    var name by remember { mutableStateOf(initialFolder?.name ?: "") }
    var description by remember { mutableStateOf(initialFolder?.description ?: "") }
    var parentFolderId by remember { mutableStateOf(initialFolder?.parentFolderId ?: "") }
    val initialLab = initialFolder?.labId?.ifBlank { if (canChooseAllLabs) "ALL" else labs.firstOrNull()?.code.orEmpty() }
        ?: if (canChooseAllLabs) "ALL" else (labs.firstOrNull()?.code.orEmpty())
    var labScope by remember {
        mutableStateOf(
            if (!canChooseAllLabs && initialLab == "ALL") labs.firstOrNull()?.code.orEmpty() else initialLab
        )
    }
    var folderCategory by remember {
        mutableStateOf(initialFolder?.let { DocumentFolder.normalizeCategory(it.category) } ?: DocumentFolder.CATEGORY_ALL)
    }
    var allowedRoles by remember {
        mutableStateOf(
            (initialFolder?.allowedRoles ?: listOf("creator_web", "kaprog", "kepala_lab_tik", "staf_lab"))
                .map { it.lowercase() }
                .toSet() + "creator_web"
        )
    }
    var allowedUserIds by remember { mutableStateOf(initialFolder?.allowedUserIds?.toSet() ?: emptySet()) }
    var allowExport by remember(initialFolder?.id) { mutableStateOf(initialFolder?.allowExport ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val nonCreatorUsers = remember(users, currentUserProfile) {
        users.filter { candidate ->
            !candidate.isCreatorWeb && !candidate.banned && (
                currentUserProfile?.isPermanentCreatorWeb == true ||
                    currentUserProfile?.assignedMajorId.isNullOrBlank() ||
                    candidate.assignedMajorId == currentUserProfile?.assignedMajorId
                )
        }
    }

    val selectableParents = remember(allFolders, initialFolder, folderById) {
        if (initialFolder == null) allFolders
        else allFolders.filter { candidate ->
            if (candidate.id == initialFolder.id) return@filter false
            var cur = candidate.parentFolderId
            val seen = mutableSetOf<String>()
            while (cur.isNotBlank() && seen.add(cur)) {
                if (cur == initialFolder.id) return@filter false
                cur = folderById[cur]?.parentFolderId.orEmpty()
            }
            true
        }
    }
    val selectedParent = folderById[parentFolderId]

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialFolder == null) {
                    SimlabStrings.pick(lang, "Buat Folder Dokumen Baru", "Create New Document Folder")
                } else {
                    SimlabStrings.pick(lang, "Ubah Folder & Izin Akses", "Edit Folder & Access Permissions")
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        validationError = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "Nama Folder", "Folder Name")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. SOP Praktikum, Arsip Rahasia", "e.g. Lab SOPs, Restricted Archive")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_folder_name")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Deskripsi Folder", "Folder Description")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "Keterangan isi & tujuan folder", "Folder contents & purpose description")) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectableParents.isNotEmpty()) {
                    Text(SimlabStrings.pick(lang, "Induk Folder (Opsional):", "Parent Folder (Optional):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ConditionFilterChip(label = SimlabStrings.pick(lang, "Utama (Root)", "Main (Root)"), isSelected = parentFolderId.isBlank(), onClick = { parentFolderId = "" })
                        selectableParents.forEach { parent ->
                            ConditionFilterChip(
                                label = buildFolderPathLabel(parent, folderById),
                                isSelected = parentFolderId == parent.id,
                                onClick = {
                                    parentFolderId = parent.id
                                    if (parent.labId != "ALL") labScope = parent.labId
                                    if (parent.category.isNotBlank() && parent.category != DocumentFolder.CATEGORY_ALL) {
                                        folderCategory = DocumentFolder.normalizeCategory(parent.category)
                                    }
                                }
                            )
                        }
                    }
                }

                Text(SimlabStrings.pick(lang, "Cakupan Ruang Lab Folder:", "Folder Lab Room Scope:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (selectedParent != null && selectedParent.labId != "ALL") {
                    Text(SimlabStrings.pick(lang, "Mengikuti ruang lab folder induk: ${selectedParent.labId}", "Inherits parent folder lab room: ${selectedParent.labId}"), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canChooseAllLabs) {
                            ConditionFilterChip(label = resolvedAllLabsLabel, isSelected = labScope == "ALL", onClick = { labScope = "ALL" })
                        }
                        labs.forEach { lab ->
                            ConditionFilterChip(
                                label = "${lab.code} (${lab.effectiveMajorCode()})",
                                isSelected = labScope == lab.code,
                                onClick = { labScope = lab.code }
                            )
                        }
                    }
                }

                Text(SimlabStrings.pick(lang, "Relasi Kategori Dokumen Folder:", "Folder Document Category Relation:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (selectedParent != null && selectedParent.category.isNotBlank() && selectedParent.category != DocumentFolder.CATEGORY_ALL) {
                    Text(
                        SimlabStrings.pick(
                            lang,
                            "Mengikuti kategori folder induk: ${selectedParent.categoryDisplayLabelFor(lang)}",
                            "Inherits parent folder category: ${selectedParent.categoryDisplayLabelFor(lang)}"
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TealDark
                    )
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ConditionFilterChip(label = SimlabStrings.pick(lang, "Semua Kategori", "All Categories"), isSelected = folderCategory == DocumentFolder.CATEGORY_ALL, onClick = { folderCategory = DocumentFolder.CATEGORY_ALL })
                        DocumentCategory.entries.forEach { cat ->
                            ConditionFilterChip(label = cat.labelFor(lang), isSelected = folderCategory == cat.code, onClick = { folderCategory = cat.code })
                        }
                    }
                }

                HorizontalDivider()
                Text(SimlabStrings.pick(lang, "Siapa Saja yang Boleh Mengakses (Peran/Role):", "Who Can Access (Roles):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                UserRole.entries.forEach { role ->
                    val isCreatorRole = role == UserRole.CREATOR_WEB
                    val checked = isCreatorRole || (role.code in allowedRoles)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(enabled = !isCreatorRole) {
                                allowedRoles = if (checked) allowedRoles - role.code else allowedRoles + role.code
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            enabled = !isCreatorRole,
                            onCheckedChange = {
                                if (!isCreatorRole) {
                                    allowedRoles = if (checked) allowedRoles - role.code else allowedRoles + role.code
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = TealDark)
                        )
                        Column {
                            Text(role.labelFor(lang), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            if (isCreatorRole) {
                                Text(SimlabStrings.pick(lang, "Selalu memiliki akses penuh", "Always has full access"), fontSize = 10.sp, color = TealDark)
                            }
                        }
                    }
                }

                if (nonCreatorUsers.isNotEmpty()) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.People, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                        Text(SimlabStrings.pick(lang, "Izin Akun Pengguna Spesifik (Opsional):", "Specific User Permissions (Optional):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        SimlabStrings.pick(
                            lang,
                            "Centang akun tertentu jika hanya pengguna spesifik tersebut yang diizinkan mengakses folder.",
                            "Check specific accounts if only selected users should be allowed to access this folder."
                        ),
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    nonCreatorUsers.forEach { targetUser ->
                        val userKey = targetUser.id.ifBlank { targetUser.email.lowercase() }
                        val checked = userKey in allowedUserIds || targetUser.email.lowercase() in allowedUserIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    allowedUserIds = if (checked) allowedUserIds - userKey - targetUser.email.lowercase() else allowedUserIds + userKey
                                }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = {
                                    allowedUserIds = if (checked) allowedUserIds - userKey - targetUser.email.lowercase() else allowedUserIds + userKey
                                },
                                colors = CheckboxDefaults.colors(checkedColor = TealDark)
                            )
                            Column {
                                Text(targetUser.name, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${targetUser.userRole.shortLabelFor(lang)} • ${targetUser.email}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { allowExport = !allowExport }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = allowExport,
                        onCheckedChange = { allowExport = it },
                        colors = CheckboxDefaults.colors(checkedColor = TealDark),
                        modifier = Modifier.testTag("checkbox_admin_folder_allow_export")
                    )
                    Column {
                        Text(
                            text = SimlabStrings.pick(lang, "Izinkan unduh / ekspor ke aplikasi lain", "Allow download / export to other apps"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = SimlabStrings.pick(lang, "Nonaktifkan untuk membatasi berkas agar hanya bisa dipratinjau di dalam SIMLAB.", "Disable to restrict files to in-app preview only."),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (validationError != null) {
                    Text(validationError!!, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Nama folder wajib diisi.", "Folder name is required.")
                        return@Button
                    }
                    if (trimmed.length > 80) {
                        validationError = SimlabStrings.pick(lang, "Nama folder maksimal 80 karakter.", "Folder name cannot exceed 80 characters.")
                        return@Button
                    }
                    if (labScope.isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Pilih ruang lab tujuan folder terlebih dahulu.", "Please select a destination lab room first.")
                        return@Button
                    }
                    onSave(trimmed, description, labScope, folderCategory, parentFolderId, allowedRoles.toList(), allowedUserIds.toList(), allowExport)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_folder")
            ) {
                Text(if (initialFolder == null) SimlabStrings.pick(lang, "Buat Folder", "Create Folder") else SimlabStrings.pick(lang, "Simpan Pengaturan", "Save Settings"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoveFileFolderDialog(
    doc: LabDocument,
    folders: List<DocumentFolder>,
    onDismiss: () -> Unit,
    onConfirmMove: (targetFolderId: String, targetFolderName: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val compatibleFolders = remember(folders, doc.labId, doc.category) {
        folders.filter { folder ->
            (folder.labId == "ALL" || folder.labId == doc.labId) && folder.matchesCategory(doc.category)
        }
    }
    val folderById = remember(folders) { folders.associateBy { it.id } }
    var selectedFolderId by remember(compatibleFolders, doc.folderId) {
        mutableStateOf(if (doc.folderId.isNotBlank() && compatibleFolders.any { it.id == doc.folderId }) doc.folderId else "")
    }
    val selectedFolderName = compatibleFolders.firstOrNull { it.id == selectedFolderId }?.name.orEmpty()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(SimlabStrings.pick(lang, "Pindahkan ke Folder", "Move to Folder"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    SimlabStrings.pick(
                        lang,
                        "Pilih folder tujuan yang sesuai Ruang Lab (${doc.labId}) & Kategori (${doc.documentCategory.labelFor(lang)}) untuk '${doc.title}':",
                        "Choose a destination folder matching Lab Room (${doc.labId}) & Category (${doc.documentCategory.labelFor(lang)}) for '${doc.title}':"
                    ),
                    fontSize = 12.sp
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConditionFilterChip(label = SimlabStrings.pick(lang, "Umum (Tanpa Folder)", "General (No Folder)"), isSelected = selectedFolderId.isBlank(), onClick = { selectedFolderId = "" })
                    compatibleFolders.forEach { folder ->
                        ConditionFilterChip(
                            label = "${buildFolderPathLabel(folder, folderById)} (${folder.labId} • ${folder.categoryDisplayLabelFor(lang)})",
                            isSelected = selectedFolderId == folder.id,
                            onClick = { selectedFolderId = folder.id }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirmMove(selectedFolderId, selectedFolderName) }, colors = ButtonDefaults.buttonColors(containerColor = TealDark)) {
                Text(SimlabStrings.pick(lang, "Pindahkan", "Move"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
