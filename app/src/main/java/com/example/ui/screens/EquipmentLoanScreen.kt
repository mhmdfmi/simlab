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
import androidx.compose.material.icons.filled.AssignmentReturn
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BorrowerType
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanItem
import com.example.data.model.LoanStatus
import com.example.data.model.UserProfile
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LoanRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.TableHeaderCell
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import com.google.firebase.Timestamp
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class LoanViewMode {
    TABLE,
    CARD
}

@Composable
fun EquipmentLoanScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    loanRepository: LoanRepository,
    inventoryRepository: InventoryRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var viewMode by remember { mutableStateOf(LoanViewMode.TABLE) }

    // Dialog states
    var showCreateDialog by remember { mutableStateOf(false) }
    var loanToViewDetail by remember { mutableStateOf<EquipmentLoan?>(null) }

    val activeLoans by loanRepository.observeActiveLoans(selectedLabId).collectAsState(initial = emptyList())
    val archivedLoans by loanRepository.observeArchivedLoans(selectedLabId).collectAsState(initial = emptyList())
    val availableAssets by inventoryRepository.observeAssets(selectedLabId).collectAsState(initial = emptyList())

    val allLoans = remember(activeLoans, archivedLoans) {
        (activeLoans + archivedLoans).distinctBy { it.id }
    }

    val filteredLoans = allLoans.filter { loan ->
        val matchesQuery = searchQuery.isBlank() ||
                loan.borrowerName.contains(searchQuery, ignoreCase = true) ||
                loan.borrowerClass.contains(searchQuery, ignoreCase = true) ||
                loan.id.contains(searchQuery, ignoreCase = true) ||
                loan.items.any { it.assetName.contains(searchQuery, ignoreCase = true) }

        val matchesStatus = selectedStatusFilter == null || loan.status == selectedStatusFilter
        matchesQuery && matchesStatus
    }

    // Metric counts
    val totalCount = allLoans.size
    val borrowedCount = allLoans.count { it.status == LoanStatus.BORROWED.code }
    val overdueCount = allLoans.count { it.status == LoanStatus.OVERDUE.code }
    val returnedCount = allLoans.count { it.status == LoanStatus.RETURNED.code }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = TealDark,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("fab_add_loan")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Pinjam Alat")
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

            // Title Header (Spacious)
            Text(
                text = "Peminjaman Alat Laboratorium",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Pencatatan sirkulasi peminjaman alat, mutasi stok, dan serah terima kondisi fisik",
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
                LoanStatMiniCard(
                    title = "Total Peminjaman",
                    value = totalCount.toString(),
                    icon = Icons.Default.Handyman,
                    tint = TealLight,
                    bgTint = Color(0x2014B8A6)
                )
                LoanStatMiniCard(
                    title = "Sedang Dipinjam",
                    value = borrowedCount.toString(),
                    icon = Icons.Default.HourglassTop,
                    tint = Color(0xFF0284C7),
                    bgTint = Color(0x200284C7)
                )
                LoanStatMiniCard(
                    title = "Terlambat Kembali",
                    value = overdueCount.toString(),
                    icon = Icons.Default.Warning,
                    tint = Color(0xFFEF4444),
                    bgTint = Color(0x20EF4444)
                )
                LoanStatMiniCard(
                    title = "Sudah Dikembalikan",
                    value = returnedCount.toString(),
                    icon = Icons.Default.CheckCircle,
                    tint = Color(0xFF10B981),
                    bgTint = Color(0x2010B981)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar
            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = "Cari nama peminjam, nama alat, kelas, atau ID..."
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Status Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = "Semua Peminjaman ($totalCount)",
                    isSelected = selectedStatusFilter == null,
                    onClick = { selectedStatusFilter = null }
                )
                ConditionFilterChip(
                    label = "Sedang Dipinjam ($borrowedCount)",
                    isSelected = selectedStatusFilter == LoanStatus.BORROWED.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == LoanStatus.BORROWED.code) null else LoanStatus.BORROWED.code
                    }
                )
                ConditionFilterChip(
                    label = "Terlambat ($overdueCount)",
                    isSelected = selectedStatusFilter == LoanStatus.OVERDUE.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == LoanStatus.OVERDUE.code) null else LoanStatus.OVERDUE.code
                    }
                )
                ConditionFilterChip(
                    label = "Dikembalikan ($returnedCount)",
                    isSelected = selectedStatusFilter == LoanStatus.RETURNED.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == LoanStatus.RETURNED.code) null else LoanStatus.RETURNED.code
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
                        text = "Menampilkan ${filteredLoans.size} Transaksi",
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
                            ExcelExportHelper.exportEquipmentLoans(
                                context = context,
                                loans = filteredLoans,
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
                            .background(if (viewMode == LoanViewMode.TABLE) TealDark else Color.Transparent)
                            .clickable { viewMode = LoanViewMode.TABLE }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewList,
                                contentDescription = "Mode Tabel",
                                tint = if (viewMode == LoanViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Tabel",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == LoanViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (viewMode == LoanViewMode.CARD) TealDark else Color.Transparent)
                            .clickable { viewMode = LoanViewMode.CARD }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewAgenda,
                                contentDescription = "Mode Kartu",
                                tint = if (viewMode == LoanViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Kartu",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == LoanViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredLoans.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Handyman,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tidak ada transaksi peminjaman alat yang sesuai filter.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                if (viewMode == LoanViewMode.TABLE) {
                    // Modern Scrollable Data Table
                    LoanDataTable(
                        loans = filteredLoans,
                        userProfile = userProfile,
                        modifier = Modifier.weight(1f),
                        onViewDetail = { loanToViewDetail = it },
                        onReturn = { loan ->
                            coroutineScope.launch {
                                val result = loanRepository.returnLoan(loan.id, loan.items)
                                if (result.isSuccess) {
                                    Toast.makeText(context, "Pengembalian alat berhasil diproses. Stok dikembalikan.", Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(context, "Gagal memproses pengembalian", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    )
                } else {
                    // Card List Mode
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredLoans, key = { it.id }) { loan ->
                            LoanItemCard(
                                loan = loan,
                                canAct = userProfile?.hasLabScope(loan.labId) == true,
                                onViewDetail = { loanToViewDetail = loan },
                                onReturn = {
                                    coroutineScope.launch {
                                        val result = loanRepository.returnLoan(loan.id, loan.items)
                                        if (result.isSuccess) {
                                            Toast.makeText(context, "Pengembalian alat selesai, stok bertambah.", Toast.LENGTH_SHORT).show()
                                        } else {
                                            Toast.makeText(context, "Gagal memproses pengembalian", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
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

    // Dialog Catat Peminjaman Alat
    if (showCreateDialog) {
        CreateLoanDialog(
            labs = labs,
            defaultLabId = if (selectedLabId != "ALL" && selectedLabId.isNotBlank()) selectedLabId else "TKJ1",
            availableAssets = availableAssets.filter { it.availableStock > 0 },
            userProfile = userProfile,
            onDismiss = { showCreateDialog = false },
            onSubmit = { newLoan ->
                coroutineScope.launch {
                    val res = loanRepository.createLoan(newLoan)
                    if (res.isSuccess) {
                        Toast.makeText(context, "Peminjaman alat berhasil dicatat!", Toast.LENGTH_SHORT).show()
                        showCreateDialog = false
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal mencatat peminjaman", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Dialog Detail Peminjaman Alat
    loanToViewDetail?.let { loan ->
        LoanDetailDialog(
            loan = loan,
            onDismiss = { loanToViewDetail = null }
        )
    }
}

@Composable
fun LoanStatMiniCard(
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
 * Modern Responsive Data Table for Equipment Loans
 */
@Composable
fun LoanDataTable(
    loans: List<EquipmentLoan>,
    userProfile: UserProfile?,
    modifier: Modifier = Modifier,
    onViewDetail: (EquipmentLoan) -> Unit,
    onReturn: (EquipmentLoan) -> Unit
) {
    val horizontalScrollState = rememberScrollState()
    val dateFormat = remember { SimpleDateFormat("dd/MM/yy", Locale("id", "ID")) }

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
                TableHeaderCell(text = "NO / ID", width = 110.dp)
                TableHeaderCell(text = "RUANG LAB", width = 85.dp)
                TableHeaderCell(text = "PEMINJAM", width = 190.dp)
                TableHeaderCell(text = "DAFTAR ALAT & JUMLAH", width = 230.dp)
                TableHeaderCell(text = "TGL PINJAM - KEMBALI", width = 170.dp)
                TableHeaderCell(text = "STATUS", width = 140.dp)
                TableHeaderCell(text = "PETUGAS APPROVAL", width = 130.dp)
                TableHeaderCell(text = "AKSI", width = 160.dp)
            }

            // Table Data Rows
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(loans, key = { _, item -> item.id }) { index, loan ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }

                    val canAct = userProfile?.hasLabScope(loan.labId) == true

                    val statusVariant = when (loan.loanStatus) {
                        LoanStatus.BORROWED -> BadgeVariant.WARNING
                        LoanStatus.RETURNED -> BadgeVariant.SUCCESS
                        LoanStatus.OVERDUE -> BadgeVariant.DANGER
                        LoanStatus.PARTIALLY_RETURNED -> BadgeVariant.INFO
                    }

                    val loanDateStr = loan.loanDate?.toDate()?.let { dateFormat.format(it) } ?: "-"
                    val dueDateStr = loan.dueDate?.toDate()?.let { dateFormat.format(it) } ?: "-"

                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .border(width = 0.5.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // ID
                        Box(modifier = Modifier.width(110.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x200284C7))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = loan.id.takeLast(8).uppercase(),
                                    color = Color(0xFF0284C7),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }

                        // Lab
                        Box(modifier = Modifier.width(85.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0x2014B8A6))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                Text(
                                    text = loan.labName.ifBlank { loan.labId },
                                    color = TealLight,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Peminjam
                        Column(modifier = Modifier.width(190.dp).padding(end = 10.dp)) {
                            Text(
                                text = loan.borrowerName,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${loan.borrowerTypeEnum.displayName} • ${loan.borrowerClass}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Daftar Alat
                        Column(modifier = Modifier.width(230.dp).padding(end = 10.dp)) {
                            val itemsSummary = loan.items.joinToString(", ") { "${it.assetName} (${it.quantity}x)" }
                            Text(
                                text = itemsSummary.ifBlank { "Alat Lab" },
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            val conditionOutStr = loan.items.firstOrNull()?.conditionOut ?: "GOOD"
                            Text(
                                text = "Kondisi Keluar: $conditionOutStr",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp
                            )
                        }

                        // Periode Pinjam
                        Column(modifier = Modifier.width(170.dp).padding(end = 8.dp)) {
                            Text(
                                text = "$loanDateStr s.d. $dueDateStr",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (loan.loanStatus == LoanStatus.RETURNED && loan.returnedAt != null) {
                                val retStr = dateFormat.format(loan.returnedAt.toDate())
                                Text(
                                    text = "Kembali: $retStr",
                                    color = Color(0xFF10B981),
                                    fontSize = 10.sp
                                )
                            }
                        }

                        // Status Badge
                        Box(modifier = Modifier.width(140.dp)) {
                            SimlabStatusBadge(
                                text = loan.loanStatus.displayName,
                                variant = statusVariant
                            )
                        }

                        // Petugas Approval
                        Box(modifier = Modifier.width(130.dp).padding(end = 8.dp)) {
                            Text(
                                text = loan.approvedByName.ifBlank { "-" },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Aksi
                        Row(
                            modifier = Modifier.width(160.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canAct && (loan.loanStatus == LoanStatus.BORROWED || loan.loanStatus == LoanStatus.OVERDUE)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0x2010B981))
                                        .clickable { onReturn(loan) }
                                        .padding(horizontal = 8.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Icon(Icons.Default.AssignmentReturn, contentDescription = "Kembali", tint = Color(0xFF10B981), modifier = Modifier.size(13.dp))
                                        Text("Kembalikan", color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            // Detail View Icon
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { onViewDetail(loan) },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Detail",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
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

@Composable
fun LoanItemCard(
    loan: EquipmentLoan,
    canAct: Boolean,
    onViewDetail: () -> Unit,
    onReturn: () -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale("id", "ID")) }
    val loanDateStr = loan.loanDate?.toDate()?.let { dateFormat.format(it) } ?: "Tanggal Pinjam"
    val dueDateStr = loan.dueDate?.toDate()?.let { dateFormat.format(it) } ?: "Tenggat"

    val statusVariant = when (loan.loanStatus) {
        LoanStatus.BORROWED -> BadgeVariant.WARNING
        LoanStatus.RETURNED -> BadgeVariant.SUCCESS
        LoanStatus.OVERDUE -> BadgeVariant.DANGER
        LoanStatus.PARTIALLY_RETURNED -> BadgeVariant.INFO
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
                Box(
                    modifier = Modifier
                        .background(Color(0x200F766E), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = loan.labName.ifBlank { loan.labId },
                        color = TealLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                SimlabStatusBadge(
                    text = loan.loanStatus.displayName,
                    variant = statusVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Peminjam: ${loan.borrowerName} (${loan.borrowerTypeEnum.displayName} • ${loan.borrowerClass})",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Periode: $loanDateStr s.d. $dueDateStr",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Items list
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0x100F766E), RoundedCornerShape(8.dp))
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Daftar Alat Dipinjam:",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                loan.items.forEach { item ->
                    Text(
                        text = "• ${item.assetName} (${item.quantity} unit) - Kondisi: ${item.conditionOut}",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onViewDetail,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Detail", fontSize = 11.sp)
                }

                if (canAct && (loan.loanStatus == LoanStatus.BORROWED || loan.loanStatus == LoanStatus.OVERDUE)) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onReturn,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(Icons.Default.AssignmentReturn, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Proses Pengembalian", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}

@Composable
fun LoanDetailDialog(
    loan: EquipmentLoan,
    onDismiss: () -> Unit
) {
    val fullDateFormat = remember { SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("id", "ID")) }

    val loanDateStr = loan.loanDate?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val dueDateStr = loan.dueDate?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val retDateStr = loan.returnedAt?.toDate()?.let { fullDateFormat.format(it) } ?: "Belum dikembalikan"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = TealLight)
                Text("Detail Peminjaman Alat", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(label = "ID Peminjaman", value = loan.id)
                DetailRow(label = "Laboratorium", value = loan.labName.ifBlank { loan.labId })
                DetailRow(label = "Peminjam", value = "${loan.borrowerName} (${loan.borrowerTypeEnum.displayName})")
                DetailRow(label = "Kelas / Tingkat", value = loan.borrowerClass)
                DetailRow(label = "Tanggal Pinjam", value = loanDateStr)
                DetailRow(label = "Rencana Kembali", value = dueDateStr)
                DetailRow(label = "Waktu Kembali", value = retDateStr)
                DetailRow(label = "Status", value = loan.loanStatus.displayName)
                DetailRow(label = "Petugas Pengesah", value = loan.approvedByName.ifBlank { "-" })

                Spacer(modifier = Modifier.height(4.dp))
                Text("Daftar Barang & Kondisi:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                loan.items.forEach { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(8.dp)
                    ) {
                        Column {
                            Text(text = item.assetName, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(text = "Jumlah: ${item.quantity} unit", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(text = "Kondisi Keluar: ${item.conditionOut} • Kembali: ${item.conditionIn}", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (loan.notes.isNotBlank()) {
                    DetailRow(label = "Catatan", value = loan.notes)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun CreateLoanDialog(
    labs: List<Lab>,
    defaultLabId: String,
    availableAssets: List<com.example.data.model.Asset>,
    userProfile: UserProfile?,
    onDismiss: () -> Unit,
    onSubmit: (EquipmentLoan) -> Unit
) {
    var borrowerName by remember { mutableStateOf("") }
    var borrowerClass by remember { mutableStateOf("") }
    var selectedLabCode by remember { mutableStateOf(defaultLabId) }
    var selectedAsset by remember { mutableStateOf(availableAssets.firstOrNull()) }
    var quantityStr by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Peminjaman Alat", fontWeight = FontWeight.Bold) },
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
                            isSelected = selectedLabCode == lCode,
                            onClick = { selectedLabCode = lCode }
                        )
                    }
                }

                OutlinedTextField(
                    value = borrowerName,
                    onValueChange = { borrowerName = it },
                    label = { Text("Nama Siswa / Guru") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = borrowerClass,
                    onValueChange = { borrowerClass = it },
                    label = { Text("Kelas (misal: XII TKJ 2)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (availableAssets.isNotEmpty()) {
                    Text(
                        text = "Pilih Alat yang Tersedia:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        availableAssets.forEach { a ->
                            ConditionFilterChip(
                                label = "${a.name} (${a.availableStock})",
                                isSelected = selectedAsset?.id == a.id,
                                onClick = { selectedAsset = a }
                            )
                        }
                    }
                } else {
                    Text("Peringatan: Tidak ada alat dengan stok tersedia di laboratorium ini.", color = Color(0xFFEF4444), fontSize = 11.sp)
                }

                OutlinedTextField(
                    value = quantityStr,
                    onValueChange = { quantityStr = it },
                    label = { Text("Jumlah Unit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Keperluan / Keterangan") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cal = Calendar.getInstance()
                    val loanDate = Timestamp(cal.time)
                    cal.add(Calendar.DAY_OF_YEAR, 3)
                    val dueDate = Timestamp(cal.time)

                    val labName = labs.firstOrNull { it.code == selectedLabCode }?.name ?: selectedLabCode
                    val asset = selectedAsset ?: availableAssets.firstOrNull()

                    val loanItem = LoanItem(
                        assetId = asset?.id ?: "",
                        assetName = asset?.name ?: "Alat Praktikum",
                        quantity = quantityStr.toIntOrNull() ?: 1,
                        conditionOut = "Baik",
                        conditionIn = "Baik"
                    )

                    val loan = EquipmentLoan(
                        labId = selectedLabCode,
                        labName = labName,
                        borrowerType = BorrowerType.STUDENT.code,
                        borrowerName = borrowerName.ifBlank { "Siswa TKJ" },
                        borrowerClass = borrowerClass.ifBlank { "XII TKJ" },
                        loanDate = loanDate,
                        dueDate = dueDate,
                        status = LoanStatus.BORROWED.code,
                        items = listOf(loanItem),
                        notes = notes,
                        createdBy = userProfile?.id ?: "",
                        createdByName = userProfile?.name ?: "Pengelola Lab",
                        approvedBy = userProfile?.id ?: "",
                        approvedByName = userProfile?.name ?: "Pengelola Lab"
                    )
                    onSubmit(loan)
                },
                enabled = availableAssets.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Peminjaman")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
