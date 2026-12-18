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
import androidx.compose.material.icons.filled.CreateNewFolder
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
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.model.access.UserRole
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.categoryDisplayLabelFor
import com.example.ui.theme.labelFor
import com.example.ui.components.shared.ConditionFilterChip

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserFolderFormDialog(
    initialFolder: DocumentFolder?,
    defaultParentFolder: DocumentFolder?,
    availableParentFolders: List<DocumentFolder>,
    labs: List<Lab>,
    canChooseAllLabs: Boolean,
    defaultLabId: String,
    allLabsLabel: String = "",
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        description: String,
        labScope: String,
        category: String,
        parentFolderId: String,
        allowedRoles: List<String>,
        allowExport: Boolean
    ) -> Unit
) {
    val lang = LocalAppLanguage.current
    val resolvedAllLabsLabel = allLabsLabel.ifBlank { SimlabStrings.allLabRooms(lang) }
    val folderById = remember(availableParentFolders) { availableParentFolders.associateBy { it.id } }
    var name by remember { mutableStateOf(initialFolder?.name ?: "") }
    var description by remember { mutableStateOf(initialFolder?.description ?: "") }
    var selectedParentId by remember {
        mutableStateOf(initialFolder?.parentFolderId ?: defaultParentFolder?.id.orEmpty())
    }
    val selectedParent = availableParentFolders.firstOrNull { it.id == selectedParentId }

    val fallbackLab = labs.firstOrNull()?.code.orEmpty()
    val initialLab = remember(initialFolder, defaultParentFolder, labs, defaultLabId, canChooseAllLabs) {
        val candidate = when {
            initialFolder != null -> initialFolder.labId
            defaultParentFolder != null && defaultParentFolder.labId != "ALL" -> defaultParentFolder.labId
            defaultLabId.isNotBlank() && defaultLabId != "__NO_LAB__" && (defaultLabId != "ALL" || canChooseAllLabs) -> defaultLabId
            else -> fallbackLab.ifBlank { if (canChooseAllLabs) "ALL" else "" }
        }
        if (!canChooseAllLabs && candidate == "ALL") {
            fallbackLab
        } else {
            candidate
        }
    }
    var labScope by remember { mutableStateOf(initialLab) }

    val initialCategory = remember(initialFolder, defaultParentFolder) {
        when {
            initialFolder != null -> initialFolder.category.ifBlank { DocumentFolder.CATEGORY_ALL }
            defaultParentFolder != null && defaultParentFolder.category != DocumentFolder.CATEGORY_ALL -> defaultParentFolder.category
            else -> DocumentFolder.CATEGORY_ALL
        }
    }
    var folderCategory by remember { mutableStateOf(initialCategory) }

    LaunchedEffect(selectedParent) {
        if (selectedParent != null && selectedParent.labId != "ALL") {
            labScope = selectedParent.labId
        } else if (!canChooseAllLabs && labScope == "ALL") {
            labScope = fallbackLab
        }
        if (selectedParent != null && selectedParent.category.isNotBlank() && selectedParent.category != DocumentFolder.CATEGORY_ALL) {
            folderCategory = selectedParent.category
        }
    }

    var allowedRoles by remember {
        mutableStateOf(
            (initialFolder?.allowedRoles ?: listOf("creator_web", "kaprog", "kepala_lab_tik", "staf_lab"))
                .map { it.lowercase() }
                .toSet() + "creator_web"
        )
    }
    var allowExport by remember(initialFolder?.id) {
        mutableStateOf(initialFolder?.allowExport ?: true)
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectableParents = remember(availableParentFolders, initialFolder) {
        if (initialFolder == null) availableParentFolders
        else availableParentFolders.filter { candidate ->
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null, tint = TealDark, modifier = Modifier.size(20.dp))
                Text(
                    text = when {
                        initialFolder != null -> SimlabStrings.pick(lang, "Ubah Folder", "Edit Folder")
                        selectedParent != null -> SimlabStrings.pick(lang, "Buat Subfolder Baru", "Create New Subfolder")
                        else -> SimlabStrings.pick(lang, "Buat Folder Dokumen Baru", "Create New Document Folder")
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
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
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Modul Praktikum, Arsip Kegiatan", "e.g. Lab Modules, Activity Archive")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_doc_folder_name")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Deskripsi Singkat (Opsional)", "Short Description (Optional)")) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (selectableParents.isNotEmpty()) {
                    Text(SimlabStrings.pick(lang, "Lokasi / Induk Folder:", "Location / Parent Folder:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ConditionFilterChip(
                            label = SimlabStrings.pick(lang, "Folder Utama (Root)", "Main Folder (Root)"),
                            isSelected = selectedParentId.isBlank(),
                            onClick = { selectedParentId = "" }
                        )
                        selectableParents.forEach { parent ->
                            ConditionFilterChip(
                                label = buildFolderPathLabel(parent, folderById),
                                isSelected = selectedParentId == parent.id,
                                onClick = { selectedParentId = parent.id }
                            )
                        }
                    }
                }

                Text(SimlabStrings.pick(lang, "Cakupan Ruang Lab Folder:", "Folder Lab Room Scope:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (selectedParent != null && selectedParent.labId != "ALL") {
                    Text(
                        text = SimlabStrings.pick(lang, "Mengikuti ruang lab folder induk: ${selectedParent.labId}", "Inherits parent folder lab room: ${selectedParent.labId}"),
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
                        if (canChooseAllLabs) {
                            ConditionFilterChip(
                                label = resolvedAllLabsLabel,
                                isSelected = labScope == "ALL",
                                onClick = { labScope = "ALL" }
                            )
                        }
                        labs.forEach { lab ->
                            ConditionFilterChip(
                                label = "${lab.name} (${lab.effectiveMajorCode()})",
                                isSelected = labScope == lab.code,
                                onClick = { labScope = lab.code }
                            )
                        }
                    }
                }

                Text(SimlabStrings.pick(lang, "Kategori Dokumen Folder:", "Folder Document Category:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (selectedParent != null && selectedParent.category.isNotBlank() && selectedParent.category != DocumentFolder.CATEGORY_ALL) {
                    Text(
                        text = SimlabStrings.pick(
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
                        ConditionFilterChip(
                            label = SimlabStrings.pick(lang, "Semua Kategori", "All Categories"),
                            isSelected = folderCategory == DocumentFolder.CATEGORY_ALL,
                            onClick = { folderCategory = DocumentFolder.CATEGORY_ALL }
                        )
                        DocumentCategory.entries.forEach { cat ->
                            ConditionFilterChip(
                                label = cat.labelFor(lang),
                                isSelected = folderCategory == cat.code,
                                onClick = { folderCategory = cat.code }
                            )
                        }
                    }
                }

                HorizontalDivider()

                Text(SimlabStrings.pick(lang, "Siapa Saja yang Boleh Membaca/Mengakses:", "Who Can Read / Access:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Anda sebagai pembuat selalu dapat mengakses, mengubah, & menghapus folder ini. Pengguna lain pada cakupan jurusan yang sama hanya dapat membaca jika diberi akses.",
                        "As the creator, you can always access, edit, & delete this folder. Other users in the same major scope can read if granted access."
                    ),
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 14.sp
                )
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
                        Text(
                            text = role.labelFor(lang),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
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
                        modifier = Modifier.testTag("checkbox_user_folder_allow_export")
                    )
                    Column {
                        Text(
                            text = SimlabStrings.pick(lang, "Izinkan unduh / ekspor ke aplikasi lain", "Allow download / export to other apps"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = SimlabStrings.pick(lang, "Jika dimatikan, berkas hanya bisa dipratinjau di dalam aplikasi.", "If disabled, files can only be previewed inside the app."),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = Color(0xFFEF4444),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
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
                        validationError = SimlabStrings.pick(lang, "Pilih ruang lab terlebih dahulu.", "Please select a lab room first.")
                        return@Button
                    }
                    onSave(trimmed, description.trim(), labScope, folderCategory, selectedParentId, allowedRoles.toList(), allowExport)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_user_folder")
            ) {
                Text(
                    if (initialFolder == null) SimlabStrings.pick(lang, "Simpan Folder", "Save Folder")
                    else SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
