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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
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
import com.example.data.model.DocumentCategory
import com.example.data.model.Lab
import com.example.data.model.LabDocument
import com.example.data.model.UserProfile
import com.example.data.repository.DocumentRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch

@Composable
fun DocumentsScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    documentRepository: DocumentRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var activeLabFilter by remember(selectedLabId) { mutableStateOf(selectedLabId) }
    var selectedCategoryFilter by remember { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var docToDelete by remember { mutableStateOf<LabDocument?>(null) }
    var docDetailToShow by remember { mutableStateOf<LabDocument?>(null) }

    val docs by documentRepository.observeDocuments(activeLabFilter).collectAsState(initial = emptyList())

    val filteredDocs = docs.filter { doc ->
        val matchCategory = selectedCategoryFilter == null || doc.category == selectedCategoryFilter
        val matchSearch = searchQuery.isBlank() ||
                doc.title.contains(searchQuery, ignoreCase = true) ||
                doc.description.contains(searchQuery, ignoreCase = true) ||
                doc.labId.contains(searchQuery, ignoreCase = true)
        matchCategory && matchSearch
    }

    val canManageDocs = userProfile?.isSystemOwner == true ||
            userProfile?.userRole == com.example.data.model.UserRole.KAPROG ||
            userProfile?.userRole == com.example.data.model.UserRole.KEPALA_LAB_TIK

    Scaffold(
        floatingActionButton = {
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "Dokumen & SOP Laboratorium",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Pusat berkas SOP, Berita Acara, Panduan Praktikum, dan Tata Tertib lab (PRD F06)",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari judul dokumen, panduan, atau SOP...", fontSize = 12.sp) },
                leadingIcon = {
                    Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Hapus Pencarian")
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_search_docs"),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Lab Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = "Semua Lab",
                    count = null,
                    isSelected = activeLabFilter == "ALL" || activeLabFilter.isBlank(),
                    onClick = { activeLabFilter = "ALL" }
                )
                labs.forEach { lab ->
                    ConditionFilterChip(
                        label = lab.name,
                        count = null,
                        isSelected = activeLabFilter == lab.code,
                        onClick = { activeLabFilter = lab.code }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = "Semua Kategori",
                    count = docs.size,
                    isSelected = selectedCategoryFilter == null,
                    onClick = { selectedCategoryFilter = null }
                )
                DocumentCategory.entries.forEach { cat ->
                    val catCount = docs.count { it.category == cat.code }
                    ConditionFilterChip(
                        label = cat.displayName,
                        count = catCount,
                        isSelected = selectedCategoryFilter == cat.code,
                        onClick = { selectedCategoryFilter = cat.code }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            if (filteredDocs.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tidak ada dokumen yang sesuai kriteria pencarian.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Text(
                            text = "Menampilkan ${filteredDocs.size} Dokumen",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    items(filteredDocs, key = { it.id }) { doc ->
                        DocumentItemCard(
                            doc = doc,
                            canManage = canManageDocs,
                            onClick = { docDetailToShow = doc },
                            onDownload = {
                                Toast.makeText(context, "Mengunduh ${doc.title} (${doc.fileSize})", Toast.LENGTH_SHORT).show()
                            },
                            onDelete = { docToDelete = doc }
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(60.dp))
                    }
                }
            }
        }
    }

    // Add Dialog
    if (showAddDialog) {
        CreateDocDialog(
            labs = labs,
            defaultLabId = if (activeLabFilter != "ALL" && activeLabFilter.isNotBlank()) activeLabFilter else "TKJ1",
            userProfile = userProfile,
            onDismiss = { showAddDialog = false },
            onSubmit = { newDoc ->
                coroutineScope.launch {
                    val result = documentRepository.addDocument(newDoc)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Dokumen '${newDoc.title}' berhasil disimpan!", Toast.LENGTH_SHORT).show()
                        showAddDialog = false
                    }
                }
            }
        )
    }

    // Delete Confirm Dialog
    docToDelete?.let { doc ->
        AlertDialog(
            onDismissRequest = { docToDelete = null },
            title = { Text("Hapus Dokumen?", fontWeight = FontWeight.Bold) },
            text = { Text("Anda yakin ingin menghapus '${doc.title}'? Tindakan ini tidak dapat dibatalkan.") },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = documentRepository.deleteDocument(doc.id)
                            if (res.isSuccess) {
                                Toast.makeText(context, "Dokumen dihapus", Toast.LENGTH_SHORT).show()
                            }
                            docToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { docToDelete = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // Detail Dialog
    docDetailToShow?.let { doc ->
        AlertDialog(
            onDismissRequest = { docDetailToShow = null },
            title = { Text(doc.title, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("Laboratorium", doc.labId)
                    DetailRow("Kategori", doc.documentCategory.displayName)
                    DetailRow("Ukuran Berkas", doc.fileSize)
                    DetailRow("Pengunggah", doc.uploadedByName)
                    DetailRow("Deskripsi", doc.description)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        Toast.makeText(context, "Mengunduh ${doc.title} (${doc.fileSize})", Toast.LENGTH_SHORT).show()
                        docDetailToShow = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Unduh Berkas")
                }
            },
            dismissButton = {
                TextButton(onClick = { docDetailToShow = null }) {
                    Text("Tutup")
                }
            }
        )
    }
}

@Composable
fun DocumentItemCard(
    doc: LabDocument,
    canManage: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeVariant = when (doc.documentCategory) {
        DocumentCategory.SOP -> BadgeVariant.SUCCESS
        DocumentCategory.BERITA_ACARA -> BadgeVariant.PURPLE
        DocumentCategory.PANDUAN -> BadgeVariant.INFO
        DocumentCategory.TATA_TERTIB -> BadgeVariant.WARNING
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(Color(0x200F766E), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Description, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x200284C7), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = doc.labId,
                            color = Color(0xFF0284C7),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    SimlabStatusBadge(
                        text = doc.documentCategory.displayName,
                        variant = badgeVariant
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = doc.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = doc.description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 2
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Ukuran: ${doc.fileSize} • ${doc.uploadedByName}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        fontSize = 10.sp
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x150F766E))
                                .clickable { onDownload() }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, tint = TealDark, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Unduh", color = TealDark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }

                        if (canManage) {
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Hapus Dokumen", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CreateDocDialog(
    labs: List<Lab>,
    defaultLabId: String,
    userProfile: UserProfile?,
    onDismiss: () -> Unit,
    onSubmit: (LabDocument) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedLabId by remember { mutableStateOf(defaultLabId) }
    var selectedCategory by remember { mutableStateOf(DocumentCategory.SOP) }
    var fileSize by remember { mutableStateOf("1.5 MB") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Unggah Dokumen Lab", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul Dokumen / SOP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Lab selection
                Text("Laboratorium Terkait:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    labs.forEach { lab ->
                        ConditionFilterChip(
                            label = lab.name,
                            count = null,
                            isSelected = selectedLabId == lab.code,
                            onClick = { selectedLabId = lab.code }
                        )
                    }
                }

                // Category selection
                Text("Kategori Dokumen:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DocumentCategory.entries.forEach { cat ->
                        ConditionFilterChip(
                            label = cat.displayName,
                            count = null,
                            isSelected = selectedCategory == cat,
                            onClick = { selectedCategory = cat }
                        )
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Keterangan Singkat Berkas") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val doc = LabDocument(
                        labId = selectedLabId,
                        title = title.ifBlank { "Dokumen SOP Baru" },
                        category = selectedCategory.code,
                        description = description.ifBlank { "Dokumen resmi laboratorium SMK Muhammadiyah 2 Cileungsi" },
                        fileSize = fileSize,
                        uploadedBy = userProfile?.id ?: "",
                        uploadedByName = userProfile?.name ?: "Pengelola Lab"
                    )
                    onSubmit(doc)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Dokumen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
