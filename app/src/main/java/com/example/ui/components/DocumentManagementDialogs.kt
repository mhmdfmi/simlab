package com.example.ui.components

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
import com.example.data.model.DocumentCategory
import com.example.data.model.DocumentFolder
import com.example.data.model.Lab
import com.example.data.model.LabDocument
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.TealDark

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminFolderFormDialog(
    initialFolder: DocumentFolder?,
    allFolders: List<DocumentFolder>,
    labs: List<Lab>,
    canChooseAllLabs: Boolean,
    allLabsLabel: String = "Semua Lab (ALL)",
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
        allowedUserIds: List<String>
    ) -> Unit
) {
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
                text = if (initialFolder == null) "Buat Folder Dokumen Baru" else "Ubah Folder & Izin Akses",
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
                    label = { Text("Nama Folder") },
                    placeholder = { Text("mis. SOP Praktikum, Arsip Rahasia") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_folder_name")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi Folder") },
                    placeholder = { Text("Keterangan isi & tujuan folder") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectableParents.isNotEmpty()) {
                    Text("Induk Folder (Opsional):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ConditionFilterChip(label = "Utama (Root)", isSelected = parentFolderId.isBlank(), onClick = { parentFolderId = "" })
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

                Text("Scope Laboratorium Folder:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (selectedParent != null && selectedParent.labId != "ALL") {
                    Text("Mengikuti lab folder induk: ${selectedParent.labId}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (canChooseAllLabs) {
                            ConditionFilterChip(label = allLabsLabel, isSelected = labScope == "ALL", onClick = { labScope = "ALL" })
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

                Text("Relasi Kategori Dokumen Folder:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (selectedParent != null && selectedParent.category.isNotBlank() && selectedParent.category != DocumentFolder.CATEGORY_ALL) {
                    Text("Mengikuti kategori folder induk: ${selectedParent.categoryDisplayLabel()}", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                } else {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ConditionFilterChip(label = "Semua Kategori", isSelected = folderCategory == DocumentFolder.CATEGORY_ALL, onClick = { folderCategory = DocumentFolder.CATEGORY_ALL })
                        DocumentCategory.entries.forEach { cat ->
                            ConditionFilterChip(label = cat.displayName, isSelected = folderCategory == cat.code, onClick = { folderCategory = cat.code })
                        }
                    }
                }

                HorizontalDivider()
                Text("Siapa Saja yang Boleh Mengakses (Peran/Role):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                            Text(role.displayName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            if (isCreatorRole) {
                                Text("Selalu memiliki akses penuh", fontSize = 10.sp, color = TealDark)
                            }
                        }
                    }
                }

                if (nonCreatorUsers.isNotEmpty()) {
                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.People, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                        Text("Izin Akun Pengguna Spesifik (Opsional):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Text("Centang akun tertentu jika hanya pengguna spesifik tersebut yang diizinkan mengakses folder.", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                                Text("${targetUser.userRole.shortName} • ${targetUser.email}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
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
                        validationError = "Nama folder wajib diisi."
                        return@Button
                    }
                    if (trimmed.length > 80) {
                        validationError = "Nama folder maksimal 80 karakter."
                        return@Button
                    }
                    if (labScope.isBlank()) {
                        validationError = "Pilih laboratorium tujuan folder terlebih dahulu."
                        return@Button
                    }
                    onSave(trimmed, description, labScope, folderCategory, parentFolderId, allowedRoles.toList(), allowedUserIds.toList())
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_folder")
            ) {
                Text(if (initialFolder == null) "Buat Folder" else "Simpan Pengaturan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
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
        title = { Text("Pindahkan ke Folder", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Pilih folder tujuan yang sesuai Lab (${doc.labId}) & Kategori (${doc.documentCategory.displayName}) untuk '${doc.title}':",
                    fontSize = 12.sp
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ConditionFilterChip(label = "Umum (Tanpa Folder)", isSelected = selectedFolderId.isBlank(), onClick = { selectedFolderId = "" })
                    compatibleFolders.forEach { folder ->
                        ConditionFilterChip(
                            label = "${buildFolderPathLabel(folder, folderById)} (${folder.labId} • ${folder.categoryDisplayLabel()})",
                            isSelected = selectedFolderId == folder.id,
                            onClick = { selectedFolderId = folder.id }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirmMove(selectedFolderId, selectedFolderName) }, colors = ButtonDefaults.buttonColors(containerColor = TealDark)) {
                Text("Pindahkan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
