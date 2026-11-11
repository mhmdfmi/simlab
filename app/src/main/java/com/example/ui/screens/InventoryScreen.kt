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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Warning
import com.example.util.ExcelExportHelper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Asset
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.repository.InventoryRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.TableHeaderCell
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch

enum class InventoryViewMode {
    TABLE,
    CARD
}

@Composable
fun InventoryScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    inventoryRepository: InventoryRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val assets by inventoryRepository.observeAssets(selectedLabId).collectAsState(initial = emptyList())

    var searchQuery by remember { mutableStateOf("") }
    var selectedConditionFilter by remember { mutableStateOf<String?>(null) }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var viewMode by remember { mutableStateOf(InventoryViewMode.TABLE) }

    // Dialog states
    var showAddDialog by remember { mutableStateOf(false) }
    var assetToEdit by remember { mutableStateOf<Asset?>(null) }
    var assetToViewDetail by remember { mutableStateOf<Asset?>(null) }
    var assetToDelete by remember { mutableStateOf<Asset?>(null) }

    val filteredAssets = assets.filter { asset ->
        val matchesQuery = searchQuery.isBlank() ||
                asset.name.contains(searchQuery, ignoreCase = true) ||
                asset.code.contains(searchQuery, ignoreCase = true) ||
                asset.brand.contains(searchQuery, ignoreCase = true) ||
                asset.categoryName.contains(searchQuery, ignoreCase = true)

        val matchesCondition = selectedConditionFilter == null || asset.condition == selectedConditionFilter
        val matchesStatus = selectedStatusFilter == null || asset.status == selectedStatusFilter
        matchesQuery && matchesCondition && matchesStatus
    }

    // Metric counts
    val totalCount = assets.size
    val goodCount = assets.count { it.condition == AssetCondition.GOOD.code }
    val repairCount = assets.count {
        it.condition == AssetCondition.MINOR_DAMAGE.code ||
                it.condition == AssetCondition.HEAVY_DAMAGE.code ||
                it.status == AssetStatus.UNDER_REPAIR.code
    }
    val lostOrDisposedCount = assets.count {
        it.condition == AssetCondition.LOST.code ||
                it.status == AssetStatus.DISPOSED.code
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = TealDark,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("fab_add_asset")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah Aset")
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

            // Title Header
            Text(
                text = "Inventaris & Sarana Lab",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tabel pengelolaan aset, kondisi fisik, dan status maintenance",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Stat Summary Cards (Horizontal scroll)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                InventoryStatMiniCard(
                    title = "Total Aset",
                    value = totalCount.toString(),
                    icon = Icons.Default.Inventory2,
                    tint = TealLight,
                    bgTint = Color(0x2014B8A6)
                )
                InventoryStatMiniCard(
                    title = "Kondisi Baik",
                    value = goodCount.toString(),
                    icon = Icons.Default.CheckCircle,
                    tint = Color(0xFF10B981),
                    bgTint = Color(0x2010B981)
                )
                InventoryStatMiniCard(
                    title = "Perlu Perbaikan",
                    value = repairCount.toString(),
                    icon = Icons.Default.Build,
                    tint = Color(0xFFF59E0B),
                    bgTint = Color(0x20F59E0B)
                )
                InventoryStatMiniCard(
                    title = "Hilang / Nonaktif",
                    value = lostOrDisposedCount.toString(),
                    icon = Icons.Default.Warning,
                    tint = Color(0xFFEF4444),
                    bgTint = Color(0x20EF4444)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar
            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = "Cari nama alat, kode, merk, atau kategori..."
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Condition & Status Filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = "Semua (${assets.size})",
                    isSelected = selectedConditionFilter == null && selectedStatusFilter == null,
                    onClick = {
                        selectedConditionFilter = null
                        selectedStatusFilter = null
                    }
                )
                ConditionFilterChip(
                    label = "Baik ($goodCount)",
                    isSelected = selectedConditionFilter == AssetCondition.GOOD.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.GOOD.code) null else AssetCondition.GOOD.code
                    }
                )
                ConditionFilterChip(
                    label = "Rusak Ringan",
                    isSelected = selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.MINOR_DAMAGE.code) null else AssetCondition.MINOR_DAMAGE.code
                    }
                )
                ConditionFilterChip(
                    label = "Rusak Berat",
                    isSelected = selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code,
                    onClick = {
                        selectedConditionFilter = if (selectedConditionFilter == AssetCondition.HEAVY_DAMAGE.code) null else AssetCondition.HEAVY_DAMAGE.code
                    }
                )
                ConditionFilterChip(
                    label = "Maintenance",
                    isSelected = selectedStatusFilter == AssetStatus.UNDER_REPAIR.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == AssetStatus.UNDER_REPAIR.code) null else AssetStatus.UNDER_REPAIR.code
                    }
                )
                ConditionFilterChip(
                    label = "Tersedia",
                    isSelected = selectedStatusFilter == AssetStatus.AVAILABLE.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == AssetStatus.AVAILABLE.code) null else AssetStatus.AVAILABLE.code
                    }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Toolbar Info: Hasil filter & jumlah data
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(TealDark, CircleShape)
                    )
                    Text(
                        text = "Menampilkan ${filteredAssets.size} Aset",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Toolbar Aksi: Tombol Ekspor Excel (Kiri) & Switcher Mode Tampilan Tabel / Kartu (Kanan)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tombol Ekspor Excel (Kiri, luas & terpisah)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x1810B981))
                        .border(1.dp, Color(0xFF10B981).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .clickable {
                            ExcelExportHelper.exportInventory(
                                context = context,
                                assets = filteredAssets,
                                labFilter = selectedLabId,
                                actorName = userProfile?.name ?: "Pengelola Lab"
                            )
                            Toast.makeText(context, "Membuka format ekspor Excel...", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Ekspor Excel",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Ekspor Excel",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF10B981)
                        )
                    }
                }

                // Toggle View: Table vs Card (Kanan)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (viewMode == InventoryViewMode.TABLE) TealDark else Color.Transparent)
                            .clickable { viewMode = InventoryViewMode.TABLE }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewList,
                                contentDescription = "Mode Tabel",
                                tint = if (viewMode == InventoryViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Tabel",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == InventoryViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (viewMode == InventoryViewMode.CARD) TealDark else Color.Transparent)
                            .clickable { viewMode = InventoryViewMode.CARD }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewAgenda,
                                contentDescription = "Mode Kartu",
                                tint = if (viewMode == InventoryViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Kartu",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == InventoryViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

        Spacer(modifier = Modifier.height(6.dp))

            if (filteredAssets.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Inventory2,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tidak ada aset yang sesuai kriteria pencarian.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                if (viewMode == InventoryViewMode.TABLE) {
                    // Modern Scrollable Data Table
                    InventoryDataTable(
                        assets = filteredAssets,
                        modifier = Modifier.weight(1f),
                        onEditAsset = { assetToEdit = it },
                        onViewDetail = { assetToViewDetail = it },
                        onDeleteAsset = { assetToDelete = it }
                    )
                } else {
                    // Card List Mode
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredAssets, key = { it.id.ifBlank { it.code } }) { asset ->
                            AssetItemCardWithActions(
                                asset = asset,
                                onEdit = { assetToEdit = asset },
                                onViewDetail = { assetToViewDetail = asset },
                                onDelete = { assetToDelete = asset }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.height(70.dp))
                        }
                    }
                }
            }
        }
    }

    // Dialog Tambah Aset
    if (showAddDialog) {
        AddAssetDialog(
            labs = labs,
            defaultLabId = if (selectedLabId != "ALL" && selectedLabId.isNotBlank()) selectedLabId else "TKJ1",
            onDismiss = { showAddDialog = false },
            onSave = { newAsset ->
                coroutineScope.launch {
                    val result = inventoryRepository.addAsset(newAsset, userProfile?.name ?: "Pengelola")
                    if (result.isSuccess) {
                        Toast.makeText(context, "Aset ${newAsset.name} berhasil ditambahkan", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Gagal menambah aset: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                    showAddDialog = false
                }
            }
        )
    }

    // Dialog Ubah / Edit Aset (Memperbaiki alat rusak, maintenance, update stok, dsb.)
    assetToEdit?.let { asset ->
        EditAssetDialog(
            asset = asset,
            labs = labs,
            onDismiss = { assetToEdit = null },
            onSave = { updatedAsset ->
                coroutineScope.launch {
                    val result = inventoryRepository.updateAsset(updatedAsset)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Perubahan aset ${updatedAsset.code} berhasil disimpan", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Gagal memperbarui: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                    assetToEdit = null
                }
            }
        )
    }

    // Dialog Detail Aset & QR Code
    assetToViewDetail?.let { asset ->
        AssetDetailDialog(
            asset = asset,
            onDismiss = { assetToViewDetail = null },
            onEdit = {
                val target = asset
                assetToViewDetail = null
                assetToEdit = target
            }
        )
    }

    // Dialog Konfirmasi Hapus Aset
    assetToDelete?.let { asset ->
        DeleteAssetConfirmDialog(
            asset = asset,
            onDismiss = { assetToDelete = null },
            onConfirmDelete = {
                coroutineScope.launch {
                    val result = inventoryRepository.deleteAsset(asset.id)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Aset ${asset.code} berhasil dihapus", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Gagal menghapus: ${result.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                    assetToDelete = null
                }
            }
        )
    }
}

@Composable
fun InventoryStatMiniCard(
    title: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    bgTint: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(text = title, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/**
 * Modern Responsive Data Table for Inventory Assets
 */
@Composable
fun InventoryDataTable(
    assets: List<Asset>,
    modifier: Modifier = Modifier,
    onEditAsset: (Asset) -> Unit,
    onViewDetail: (Asset) -> Unit,
    onDeleteAsset: (Asset) -> Unit
) {
    val horizontalScrollState = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .horizontalScroll(horizontalScrollState)
        ) {
            // Table Header Row
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(text = "KODE", width = 120.dp)
                TableHeaderCell(text = "NAMA & SPESIFIKASI", width = 230.dp)
                TableHeaderCell(text = "LAB", width = 75.dp)
                TableHeaderCell(text = "KATEGORI", width = 110.dp)
                TableHeaderCell(text = "KONDISI", width = 130.dp)
                TableHeaderCell(text = "STATUS", width = 150.dp)
                TableHeaderCell(text = "STOK (TERSEDIA)", width = 130.dp)
                TableHeaderCell(text = "AKSI", width = 150.dp)
            }

            // Table Data Rows
            LazyColumn(
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(assets, key = { _, item -> item.id.ifBlank { item.code } }) { index, asset ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }

                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Kode Aset
                        Box(modifier = Modifier.width(120.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x200284C7))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = asset.code,
                                    color = Color(0xFF0284C7),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        // Nama & Merk/Model
                        Column(modifier = Modifier.width(230.dp).padding(end = 12.dp)) {
                            Text(
                                text = asset.name,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val spec = "${asset.brand} ${asset.model}".trim()
                            if (spec.isNotBlank()) {
                                Text(
                                    text = spec,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Lab
                        Box(modifier = Modifier.width(75.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = asset.labId,
                                    color = TealLight,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Kategori
                        Box(modifier = Modifier.width(110.dp).padding(end = 8.dp)) {
                            Text(
                                text = asset.categoryName.ifBlank { "Alat Lab" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Kondisi Fisik
                        Box(modifier = Modifier.width(130.dp)) {
                            val conditionVariant = when (asset.assetCondition) {
                                AssetCondition.GOOD -> BadgeVariant.SUCCESS
                                AssetCondition.MINOR_DAMAGE -> BadgeVariant.WARNING
                                AssetCondition.HEAVY_DAMAGE -> BadgeVariant.DANGER
                                AssetCondition.LOST -> BadgeVariant.DANGER
                            }
                            SimlabStatusBadge(
                                text = asset.assetCondition.displayName,
                                variant = conditionVariant
                            )
                        }

                        // Status Operasional
                        Box(modifier = Modifier.width(150.dp)) {
                            val statusVariant = when (asset.assetStatus) {
                                AssetStatus.AVAILABLE -> BadgeVariant.SUCCESS
                                AssetStatus.IN_USE -> BadgeVariant.INFO
                                AssetStatus.UNDER_REPAIR -> BadgeVariant.WARNING
                                AssetStatus.DISPOSED -> BadgeVariant.NEUTRAL
                            }
                            SimlabStatusBadge(
                                text = asset.assetStatus.displayName,
                                variant = statusVariant
                            )
                        }

                        // Stok
                        Box(modifier = Modifier.width(130.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "${asset.availableStock}",
                                    color = if (asset.availableStock > 0) Color(0xFF10B981) else Color(0xFFEF4444),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = " / ${asset.totalStock} unit",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        // Aksi (Edit, Detail, Delete)
                        Row(
                            modifier = Modifier.width(150.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Edit Action Button (Teal filled tonal)
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x2514B8A6))
                                    .clickable { onEditAsset(asset) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Edit Aset",
                                        tint = TealLight,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Ubah",
                                        color = TealLight,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }

                            // Detail View Icon
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { onViewDetail(asset) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Detail",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                            }

                            // Delete Action Icon
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0x15EF4444))
                                    .clickable { onDeleteAsset(asset) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Hapus Aset",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(70.dp))
                }
            }
        }
    }
}

/**
 * Card View with Complete Edit, Detail, and Delete Actions
 */
@Composable
fun AssetItemCardWithActions(
    asset: Asset,
    onEdit: () -> Unit,
    onViewDetail: () -> Unit,
    onDelete: () -> Unit
) {
    val conditionVariant = when (asset.assetCondition) {
        AssetCondition.GOOD -> BadgeVariant.SUCCESS
        AssetCondition.MINOR_DAMAGE -> BadgeVariant.WARNING
        AssetCondition.HEAVY_DAMAGE -> BadgeVariant.DANGER
        AssetCondition.LOST -> BadgeVariant.DANGER
    }

    val statusVariant = when (asset.assetStatus) {
        AssetStatus.AVAILABLE -> BadgeVariant.SUCCESS
        AssetStatus.IN_USE -> BadgeVariant.INFO
        AssetStatus.UNDER_REPAIR -> BadgeVariant.WARNING
        AssetStatus.DISPOSED -> BadgeVariant.NEUTRAL
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                RoundedCornerShape(16.dp)
            )
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x200284C7), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "${asset.labId} • ${asset.code}",
                            color = Color(0xFF0284C7),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SimlabStatusBadge(
                        text = asset.assetCondition.displayName,
                        variant = conditionVariant
                    )
                    SimlabStatusBadge(
                        text = asset.assetStatus.displayName,
                        variant = statusVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = asset.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )

            if (asset.brand.isNotBlank() || asset.model.isNotBlank()) {
                Text(
                    text = "${asset.brand} ${asset.model}".trim(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }

            if (asset.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Catatan: ${asset.notes}",
                    color = Color(0xFFF59E0B),
                    fontSize = 11.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Kategori: ${asset.categoryName.ifBlank { "Alat Praktikum" }}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )

                Text(
                    text = "Stok: ${asset.availableStock} / ${asset.totalStock} Tersedia",
                    color = if (asset.availableStock > 0) Color(0xFF10B981) else Color(0xFFEF4444),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onViewDetail,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Detail", fontSize = 11.sp)
                }

                Spacer(modifier = Modifier.width(8.dp))

                Button(
                    onClick = onEdit,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(13.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ubah / Maintenance", fontSize = 11.sp)
                }

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Hapus",
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/**
 * Edit Asset Dialog (Allows modifying Condition, Status, Stocks, Maintenance notes)
 */
@Composable
fun EditAssetDialog(
    asset: Asset,
    labs: List<Lab>,
    onDismiss: () -> Unit,
    onSave: (Asset) -> Unit
) {
    var code by remember { mutableStateOf(asset.code) }
    var name by remember { mutableStateOf(asset.name) }
    var selectedLabId by remember { mutableStateOf(asset.labId) }
    var categoryName by remember { mutableStateOf(asset.categoryName) }
    var brand by remember { mutableStateOf(asset.brand) }
    var model by remember { mutableStateOf(asset.model) }
    var condition by remember { mutableStateOf(asset.condition) }
    var status by remember { mutableStateOf(asset.status) }
    var totalStockStr by remember { mutableStateOf(asset.totalStock.toString()) }
    var availableStockStr by remember { mutableStateOf(asset.availableStock.toString()) }
    var notes by remember { mutableStateOf(asset.notes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = TealLight)
                Text("Ubah Data Inventaris", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Info Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x2014B8A6))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "Perbarui kondisi fisik, status pemeliharaan (maintenance), atau stok jika ada alat rusak.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Kode & Nama
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Kode Aset") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Barang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Lab Selection Chips
                Text("Lokasi Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val labCodes = if (labs.isNotEmpty()) labs.map { it.code } else listOf("TKJ1", "TKJ2", "TKJ3", "TIK", "SRV")
                    labCodes.forEach { labCode ->
                        ConditionFilterChip(
                            label = labCode,
                            isSelected = selectedLabId == labCode,
                            onClick = { selectedLabId = labCode }
                        )
                    }
                }

                // Brand & Model
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Merk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model / Tipe") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = categoryName,
                    onValueChange = { categoryName = it },
                    label = { Text("Kategori (mis: Jaringan, Tools, Server)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // KONDISI FISIK (GOOD, MINOR_DAMAGE, HEAVY_DAMAGE, LOST)
                Text("Kondisi Fisik Alat:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetCondition.entries.forEach { cond ->
                        val isSelected = condition == cond.code
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSelected) TealDark else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .clickable { condition = cond.code }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = cond.displayName,
                                fontSize = 11.sp,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // STATUS OPERASIONAL (AVAILABLE, IN_USE, UNDER_REPAIR, DISPOSED)
                Text("Status Operasional:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetStatus.entries.forEach { st ->
                        val isSelected = status == st.code
                        val bg = when {
                            isSelected && st == AssetStatus.UNDER_REPAIR -> Color(0xFFF59E0B)
                            isSelected && st == AssetStatus.AVAILABLE -> Color(0xFF10B981)
                            isSelected -> TealDark
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(bg)
                                .clickable {
                                    status = st.code
                                    // Helper: jika masuk UNDER_REPAIR, otomatis kurangi stok tersedia jika perlu
                                    if (st == AssetStatus.UNDER_REPAIR && (availableStockStr.toIntOrNull() ?: 0) > 0) {
                                        val cur = availableStockStr.toIntOrNull() ?: 1
                                        availableStockStr = (cur - 1).coerceAtLeast(0).toString()
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = st.displayName,
                                fontSize = 11.sp,
                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Quick Action for Maintenance / Alat Rusak
                if (status != AssetStatus.UNDER_REPAIR.code) {
                    OutlinedButton(
                        onClick = {
                            status = AssetStatus.UNDER_REPAIR.code
                            condition = AssetCondition.MINOR_DAMAGE.code
                            availableStockStr = "0"
                            if (notes.isBlank()) {
                                notes = "Sedang maintenance / perbaikan."
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFF59E0B))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Set ke Mode Maintenance (Stok Tersedia = 0)", fontSize = 11.sp, color = Color(0xFFF59E0B))
                    }
                }

                // Stok Total & Stok Tersedia
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = totalStockStr,
                        onValueChange = { totalStockStr = it },
                        label = { Text("Total Stok") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = availableStockStr,
                        onValueChange = { availableStockStr = it },
                        label = { Text("Stok Tersedia") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Catatan / Keterangan Kerusakan
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan Kendala / Riwayat Perbaikan") },
                    placeholder = { Text("Contoh: Port WAN 1 rusak tersambar petir, dalam perbaikan teknisi...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tot = totalStockStr.toIntOrNull() ?: asset.totalStock
                    val avail = (availableStockStr.toIntOrNull() ?: asset.availableStock).coerceAtMost(tot)
                    val updated = asset.copy(
                        code = code.ifBlank { asset.code },
                        name = name.ifBlank { asset.name },
                        labId = selectedLabId,
                        categoryName = categoryName,
                        brand = brand,
                        model = model,
                        condition = condition,
                        status = status,
                        totalStock = tot,
                        availableStock = avail,
                        notes = notes
                    )
                    onSave(updated)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

/**
 * Detail Asset & QR Representation Modal
 */
@Composable
fun AssetDetailDialog(
    asset: Asset,
    onDismiss: () -> Unit,
    onEdit: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = TealLight)
                Text("Detail & Spesifikasi Aset", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // QR Code Placeholder
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = "QR Code",
                            modifier = Modifier.size(80.dp),
                            tint = TealLight
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = asset.code,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Asset Details
                DetailRow(label = "Nama Barang", value = asset.name)
                DetailRow(label = "Laboratorium", value = "Lab ${asset.labId}")
                DetailRow(label = "Kategori", value = asset.categoryName.ifBlank { "Alat Lab" })
                DetailRow(label = "Merk & Tipe", value = "${asset.brand} ${asset.model}".ifBlank { "-" })
                DetailRow(label = "Kondisi Fisik", value = asset.assetCondition.displayName)
                DetailRow(label = "Status Operasional", value = asset.assetStatus.displayName)
                DetailRow(label = "Ketersediaan Stok", value = "${asset.availableStock} tersedia dari total ${asset.totalStock} unit")

                if (asset.notes.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0x20F59E0B))
                            .padding(10.dp)
                    ) {
                        Column {
                            Text("Catatan Pemeliharaan:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFF59E0B))
                            Text(asset.notes, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onEdit,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ubah Data Ini")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

/**
 * Delete Asset Confirmation Dialog
 */
@Composable
fun DeleteAssetConfirmDialog(
    asset: Asset,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Hapus Aset Inventaris?", fontWeight = FontWeight.Bold) },
        text = {
            Text("Apakah Anda yakin ingin menghapus aset \"${asset.name}\" (${asset.code}) dari inventaris Lab ${asset.labId}? Tindakan ini akan menghapus data aset dari sistem.")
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

/**
 * Add Asset Dialog with full specifications
 */
@Composable
fun AddAssetDialog(
    labs: List<Lab>,
    defaultLabId: String,
    onDismiss: () -> Unit,
    onSave: (Asset) -> Unit
) {
    var labId by remember { mutableStateOf(defaultLabId) }
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var categoryName by remember { mutableStateOf("Jaringan") }
    var totalStockStr by remember { mutableStateOf("1") }
    var condition by remember { mutableStateOf(AssetCondition.GOOD.code) }
    var status by remember { mutableStateOf(AssetStatus.AVAILABLE.code) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Aset Inventaris", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Lab Selector
                Text("Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val labCodes = if (labs.isNotEmpty()) labs.map { it.code } else listOf("TKJ1", "TKJ2", "TKJ3", "TIK", "SRV")
                    labCodes.forEach { lCode ->
                        ConditionFilterChip(
                            label = lCode,
                            isSelected = labId == lCode,
                            onClick = { labId = lCode }
                        )
                    }
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Kode Aset (mis: AST-TKJ1-005)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Barang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = categoryName,
                    onValueChange = { categoryName = it },
                    label = { Text("Kategori (mis: Jaringan, Tools, Komputer)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Merk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model / Tipe") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = totalStockStr,
                    onValueChange = { totalStockStr = it },
                    label = { Text("Jumlah Stok") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan / Keterangan") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val stock = totalStockStr.toIntOrNull() ?: 1
                    val newAsset = Asset(
                        labId = labId,
                        code = code.ifBlank { "AST-${labId}-${System.currentTimeMillis() % 1000}" },
                        name = name.ifBlank { "Aset Baru" },
                        brand = brand,
                        model = model,
                        categoryName = categoryName,
                        totalStock = stock,
                        availableStock = stock,
                        condition = condition,
                        status = status,
                        notes = notes
                    )
                    onSave(newAsset)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
