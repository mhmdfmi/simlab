package com.example.ui.screens.master

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.CategoryRepository
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.launch

private fun CategoryScope.labelFor(lang: AppLanguage): String = when (this) {
    CategoryScope.INVENTORY -> SimlabStrings.pick(lang, "Inventaris", "Inventory")
    CategoryScope.CONSUMABLE -> SimlabStrings.pick(lang, "Bahan Habis Pakai", "Consumables")
    CategoryScope.PROCUREMENT -> SimlabStrings.pick(lang, "Pengadaan", "Procurement")
}

@Composable
fun CategoriesManagementScreen(
    currentUserProfile: UserProfile?,
    categoryRepository: CategoryRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val allCategories by categoryRepository.observeCategories().collectAsStateWithLifecycle(initialValue = emptyList())
    val isCreator = currentUserProfile?.canManageCategories == true

    var selectedScope by remember { mutableStateOf(CategoryScope.INVENTORY) }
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
                    contentDescription = SimlabStrings.pick(lang, "Akses Dibatasi", "Access Restricted"),
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(48.dp)
                )
                Text(
                    text = SimlabStrings.pick(lang, "Akses Khusus Creator Web", "Web Creator Access Only"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = SimlabStrings.pick(lang, "Menu ini khusus Creator Web.", "This menu is restricted to Web Creator."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val scopedCategories = remember(allCategories, selectedScope) {
        allCategories.filter { it.effectiveScope() == selectedScope }
    }
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = primary,
                contentColor = onPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("fab_add_category")
            ) {
                Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Tambah Kategori", "Add Category"))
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

            SimlabPageHeader(
                title = SimlabStrings.pick(lang, "Master Data Kategori", "Master Category Data"),
                subtitle = SimlabStrings.pick(
                    lang,
                    "Kelola kategori Inventaris, Bahan Habis Pakai, dan Pengadaan secara terpisah",
                    "Manage separated Inventory, Consumable, and Procurement categories"
                ),
                leadingIcon = Icons.Default.Category
            )

            Spacer(modifier = Modifier.height(10.dp))

            TabRow(
                selectedTabIndex = selectedScope.ordinal,
                modifier = Modifier.clip(RoundedCornerShape(12.dp))
            ) {
                CategoryScope.entries.forEach { scopeItem ->
                    val scopeCount = allCategories.count { it.effectiveScope() == scopeItem }
                    Tab(
                        selected = selectedScope == scopeItem,
                        onClick = { selectedScope = scopeItem },
                        modifier = Modifier.testTag("tab_category_scope_${scopeItem.code.lowercase()}"),
                        text = {
                            Text(
                                text = "${scopeItem.labelFor(lang)} ($scopeCount)",
                                fontSize = 11.5.sp,
                                fontWeight = if (selectedScope == scopeItem) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            BoxWithConstraints(modifier = Modifier.weight(1f)) {
                val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 290.dp, maxColumns = 2)
                val isCompact = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "categories_stats") {
                        val stats = remember(scopedCategories.size, allCategories.size, selectedScope, primary, lang) {
                            listOf(
                                SimlabMiniStatItem(
                                    title = selectedScope.labelFor(lang).uppercase(),
                                    value = "${scopedCategories.size}",
                                    subtitle = SimlabStrings.pick(lang, "Kategori aktif", "Active categories"),
                                    icon = Icons.Default.Category,
                                    accentColor = primary
                                ),
                                SimlabMiniStatItem(
                                    title = SimlabStrings.pick(lang, "TOTAL MASTER", "TOTAL MASTER"),
                                    value = "${allCategories.size}",
                                    subtitle = SimlabStrings.pick(lang, "3 Domain Terpisah", "3 Separated Scopes"),
                                    icon = Icons.Default.Lock,
                                    accentColor = Color(0xFF0284C7)
                                )
                            )
                        }
                        SimlabUniformStatGrid(stats = stats)
                    }

                    if (scopedCategories.isEmpty()) {
                        item(key = "categories_empty") {
                            SimlabEmptyState(
                                icon = Icons.Default.Category,
                                title = SimlabStrings.pick(
                                    lang,
                                    "Belum Ada Kategori ${selectedScope.labelFor(lang)}",
                                    "No ${selectedScope.labelFor(lang)} Categories Yet"
                                ),
                                subtitle = SimlabStrings.pick(
                                    lang,
                                    "Tambahkan kategori khusus ${selectedScope.labelFor(lang)} agar tidak tercampur dengan modul lain.",
                                    "Add dedicated ${selectedScope.labelFor(lang)} categories to keep modules cleanly separated."
                                ),
                                actionLabel = SimlabStrings.pick(lang, "Tambah Kategori", "Add Category"),
                                onActionClick = { showAddDialog = true }
                            )
                        }
                    } else {
                        simlabAdaptiveGridRows(
                            items = scopedCategories,
                            columns = columns,
                            isCompact = isCompact,
                            keyPrefix = "cat_${selectedScope.code.lowercase()}",
                            keySelector = { it.id.ifBlank { "${it.scope}_${it.name}" } },
                            contentType = "category_card"
                        ) { category, _ ->
                            CategoryItemCard(
                                category = category,
                                onEdit = { categoryToEdit = category },
                                onDelete = { categoryToDelete = category },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }

                    item(key = "categories_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditCategoryDialog(
            initialCategory = null,
            scope = selectedScope,
            onDismiss = { showAddDialog = false },
            onSave = { name, description ->
                coroutineScope.launch {
                    val res = categoryRepository.addCategory(name, description, selectedScope)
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
                            details = "Menambahkan kategori ${selectedScope.code}: $normalized"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Kategori $normalized berhasil ditambahkan", "Category $normalized added"),
                            Toast.LENGTH_SHORT
                        ).show()
                        showAddDialog = false
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Gagal menambah kategori: ${res.exceptionOrNull()?.message}",
                                "Failed to add category: ${SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)}"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    categoryToEdit?.let { editing ->
        val editScope = editing.effectiveScope()
        AddEditCategoryDialog(
            initialCategory = editing,
            scope = editScope,
            onDismiss = { categoryToEdit = null },
            onSave = { name, description ->
                coroutineScope.launch {
                    val res = categoryRepository.updateCategory(editing.id, name, description, editScope)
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
                            details = "Memperbarui kategori (${editScope.code}) ${editing.name} -> $normalized"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Kategori $normalized berhasil diperbarui", "Category $normalized updated"),
                            Toast.LENGTH_SHORT
                        ).show()
                        categoryToEdit = null
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Gagal memperbarui kategori: ${res.exceptionOrNull()?.message}",
                                "Failed to update category: ${SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)}"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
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
                            details = "Menghapus kategori (${deleting.effectiveScope().code}): ${deleting.name}"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Kategori ${deleting.name} berhasil dihapus", "Category ${deleting.name} deleted"),
                            Toast.LENGTH_SHORT
                        ).show()
                        categoryToDelete = null
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(
                                res.exceptionOrNull()?.message,
                                lang,
                                "Gagal menghapus kategori",
                                "Failed to delete category"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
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
    val lang = LocalAppLanguage.current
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SimlabStatusBadge(
                        text = category.name.uppercase(),
                        variant = BadgeVariant.INFO
                    )
                    SimlabStatusBadge(
                        text = category.effectiveScope().labelFor(lang),
                        variant = BadgeVariant.NEUTRAL
                    )
                }
                if (category.description.isNotBlank()) {
                    Text(
                        text = category.description,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(
                    onClick = onEdit,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_edit_category_${category.name}")
                ) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = SimlabStrings.pick(lang, "Ubah Kategori", "Edit Category"),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_delete_category_${category.name}")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = SimlabStrings.pick(lang, "Hapus Kategori", "Delete Category"),
                        tint = Color(0xFFEF4444)
                    )
                }
            }
        }
    }
}

@Composable
private fun AddEditCategoryDialog(
    initialCategory: AssetCategory?,
    scope: CategoryScope,
    onDismiss: () -> Unit,
    onSave: (name: String, description: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var name by remember { mutableStateOf(initialCategory?.name ?: "") }
    var description by remember { mutableStateOf(initialCategory?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isEdit = initialCategory != null
    val scopeLabel = scope.labelFor(lang)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEdit) {
                    SimlabStrings.pick(lang, "Ubah Kategori $scopeLabel", "Edit $scopeLabel Category")
                } else {
                    SimlabStrings.pick(lang, "Tambah Kategori $scopeLabel", "Add $scopeLabel Category")
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SimlabStatusBadge(
                    text = "${SimlabStrings.pick(lang, "Modul", "Scope")}: $scopeLabel",
                    variant = BadgeVariant.INFO
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.uppercase()
                        validationError = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "Nama Kategori (Huruf Kapital)", "Category Name (Uppercase)")) },
                    placeholder = {
                        Text(
                            when (scope) {
                                CategoryScope.INVENTORY -> SimlabStrings.pick(lang, "mis. JARINGAN, SERVER, LAPTOP", "e.g., NETWORK, SERVER, LAPTOP")
                                CategoryScope.CONSUMABLE -> SimlabStrings.pick(lang, "mis. KABEL & KONEKTOR, PASTA TERMAL", "e.g., CABLES & CONNECTORS")
                                CategoryScope.PROCUREMENT -> SimlabStrings.pick(lang, "mis. PERANGKAT JARINGAN, INFRASTRUKTUR", "e.g., NETWORKING, INFRASTRUCTURE")
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_category_name")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Keterangan / Cakupan", "Description / Scope")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "Keterangan singkat penggunaan kategori...", "Short description of category usage...")) },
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
                        validationError = SimlabStrings.pick(lang, "Nama kategori tidak boleh kosong.", "Category name cannot be empty.")
                        return@Button
                    }
                    if (trimmed.length > 60) {
                        validationError = SimlabStrings.pick(lang, "Nama kategori maksimal 60 karakter.", "Category name must be at most 60 characters.")
                        return@Button
                    }
                    onSave(trimmed, description)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("btn_save_category")
            ) {
                Text(
                    if (isEdit) SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                    else SimlabStrings.pick(lang, "Simpan Kategori", "Save Category")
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

@Composable
private fun DeleteCategoryConfirmDialog(
    category: AssetCategory,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val scopeLabel = category.effectiveScope().labelFor(lang)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                SimlabStrings.pick(lang, "Hapus Kategori \"${category.name}\"?", "Delete Category \"${category.name}\"?"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                SimlabStrings.pick(
                    lang,
                    "Kategori \"${category.name}\" pada modul $scopeLabel akan dihapus dari pilihan dropdown. Jika masih ada data yang menggunakan kategori ini, penghapusan akan ditolak otomatis.",
                    "Category \"${category.name}\" in $scopeLabel will be removed from dropdown options. Deletion will be blocked automatically if any record still uses it."
                )
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text(SimlabStrings.delete(lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}
