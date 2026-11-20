package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.data.model.AssetCategory
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.CategoryRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabAdaptiveCardGrid
import com.example.ui.components.SimlabStatChip
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch

@Composable
fun CategoriesManagementScreen(
    currentUserProfile: UserProfile?,
    categoryRepository: CategoryRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val categories by categoryRepository.observeCategories().collectAsState(initial = emptyList())
    val isCreator = currentUserProfile?.canManageCategories == true

    var showAddDialog by remember { mutableStateOf(false) }
    var categoryToEdit by remember { mutableStateOf<AssetCategory?>(null) }
    var categoryToDelete by remember { mutableStateOf<AssetCategory?>(null) }

    if (!isCreator) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Akses Dibatasi",
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = "Akses Khusus Creator Web",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Menu CRUD Kategori Aset hanya dapat diakses oleh pengguna dengan peran Creator Web.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = TealDark,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("fab_add_category")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Kategori")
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
                Icon(Icons.Default.Category, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Kelola Kategori Inventaris",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Opsi dropdown kategori aset inventaris lab (Khusus Creator Web)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SimlabStatChip(
                    title = "TOTAL KATEGORI",
                    value = "${categories.size}",
                    subtitle = "Aktif di Dropdown",
                    icon = Icons.Default.Category,
                    iconTint = TealDark,
                    iconBgColor = Color(0x200F766E),
                    modifier = Modifier.weight(1f)
                )
                SimlabStatChip(
                    title = "HAK AKSES CRUD",
                    value = "Creator Web",
                    subtitle = "Tersinkron Cloud",
                    icon = Icons.Default.Lock,
                    iconTint = Color(0xFF0284C7),
                    iconBgColor = Color(0x200284C7),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (categories.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Category,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Belum ada kategori inventaris terdaftar.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                SimlabAdaptiveCardGrid(
                    items = categories,
                    key = { it.id.ifBlank { it.name } },
                    modifier = Modifier.weight(1f),
                    bottomPadding = 84.dp
                ) { category, _ ->
                    CategoryItemCard(
                        category = category,
                        onEdit = { categoryToEdit = category },
                        onDelete = { categoryToDelete = category },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditCategoryDialog(
            initialCategory = null,
            onDismiss = { showAddDialog = false },
            onSave = { name, description ->
                coroutineScope.launch {
                    val res = categoryRepository.addCategory(name, description)
                    if (res.isSuccess) {
                        val normalized = name.trim().uppercase()
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "CREATE_CATEGORY",
                            entityType = "CATEGORY",
                            entityId = res.getOrDefault(""),
                            labId = "GLOBAL",
                            details = "Menambahkan kategori inventaris baru: $normalized"
                        )
                        Toast.makeText(context, "Kategori $normalized berhasil ditambahkan", Toast.LENGTH_SHORT).show()
                        showAddDialog = false
                    } else {
                        Toast.makeText(context, "Gagal menambah kategori: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    categoryToEdit?.let { editing ->
        AddEditCategoryDialog(
            initialCategory = editing,
            onDismiss = { categoryToEdit = null },
            onSave = { name, description ->
                coroutineScope.launch {
                    val res = categoryRepository.updateCategory(editing.id, name, description)
                    if (res.isSuccess) {
                        val normalized = name.trim().uppercase()
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "UPDATE_CATEGORY",
                            entityType = "CATEGORY",
                            entityId = editing.id,
                            labId = "GLOBAL",
                            details = "Memperbarui kategori ${editing.name} -> $normalized"
                        )
                        Toast.makeText(context, "Kategori $normalized berhasil diperbarui", Toast.LENGTH_SHORT).show()
                        categoryToEdit = null
                    } else {
                        Toast.makeText(context, "Gagal memperbarui kategori: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    categoryToDelete?.let { deleting ->
        DeleteCategoryConfirmDialog(
            category = deleting,
            onDismiss = { categoryToDelete = null },
            onConfirmDelete = {
                coroutineScope.launch {
                    val res = categoryRepository.deleteCategory(deleting.id)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "DELETE_CATEGORY",
                            entityType = "CATEGORY",
                            entityId = deleting.id,
                            labId = "GLOBAL",
                            details = "Menghapus kategori inventaris: ${deleting.name}"
                        )
                        Toast.makeText(context, "Kategori ${deleting.name} berhasil dihapus", Toast.LENGTH_SHORT).show()
                        categoryToDelete = null
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menghapus kategori", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun CategoryItemCard(
    category: AssetCategory,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SimlabStatusBadge(
                    text = category.name.uppercase(),
                    variant = BadgeVariant.INFO
                )
                Text(
                    text = category.description.ifBlank { "Kategori perangkat & aset laboratorium" },
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_edit_category_${category.name}")
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Ubah Kategori", tint = TealLight)
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_delete_category_${category.name}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Hapus Kategori", tint = Color(0xFFEF4444))
                }
            }
        }
    }
}

@Composable
private fun AddEditCategoryDialog(
    initialCategory: AssetCategory?,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String) -> Unit
) {
    var name by remember { mutableStateOf(initialCategory?.name ?: "") }
    var description by remember { mutableStateOf(initialCategory?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isEdit = initialCategory != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) "Ubah Kategori Aset" else "Tambah Kategori Aset",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.uppercase()
                        validationError = null
                    },
                    label = { Text("Nama Kategori (Huruf Kapital)") },
                    placeholder = { Text("mis. JARINGAN, SERVER, LAPTOP") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_category_name")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Keterangan / Cakupan Perangkat") },
                    placeholder = { Text("mis. Perangkat router, switch, access point...") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_category_description")
                )
                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        fontSize = 11.sp,
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim().uppercase()
                    if (trimmed.isBlank()) {
                        validationError = "Nama kategori tidak boleh kosong."
                        return@Button
                    }
                    if (trimmed.length > 60) {
                        validationError = "Nama kategori maksimal 60 karakter."
                        return@Button
                    }
                    onSave(trimmed, description)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_category")
            ) {
                Text(if (isEdit) "Simpan Perubahan" else "Simpan Kategori")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun DeleteCategoryConfirmDialog(
    category: AssetCategory,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus Kategori \"${category.name}\"?", fontWeight = FontWeight.Bold) },
        text = {
            Text("Kategori \"${category.name}\" akan dihapus dari pilihan dropdown inventaris. Jika masih ada aset yang menggunakan kategori ini, penghapusan akan ditolak secara otomatis untuk menjaga konsistensi data.")
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text("Hapus")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
