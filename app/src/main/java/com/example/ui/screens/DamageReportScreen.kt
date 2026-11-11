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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.ReportProblem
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
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.DamageSeverity
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.repository.DamageReportRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.TableHeaderCell
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale

enum class ReportViewMode {
    TABLE,
    CARD
}

@Composable
fun DamageReportScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    damageReportRepository: DamageReportRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedStatusFilter by remember { mutableStateOf<String?>(null) }
    var viewMode by remember { mutableStateOf(ReportViewMode.TABLE) }

    // Dialog states
    var showCreateDialog by remember { mutableStateOf(false) }
    var reportToViewDetail by remember { mutableStateOf<DamageReport?>(null) }
    var reportToUpdateAction by remember { mutableStateOf<DamageReport?>(null) }

    val reports by damageReportRepository.observeReports(selectedLabId).collectAsState(initial = emptyList())

    val filteredReports = reports.filter { report ->
        val matchesQuery = searchQuery.isBlank() ||
                report.assetName.contains(searchQuery, ignoreCase = true) ||
                report.description.contains(searchQuery, ignoreCase = true) ||
                report.reporterName.contains(searchQuery, ignoreCase = true) ||
                report.id.contains(searchQuery, ignoreCase = true)

        val matchesStatus = selectedStatusFilter == null || report.status == selectedStatusFilter
        matchesQuery && matchesStatus
    }

    // Metric counts
    val totalCount = reports.size
    val pendingCount = reports.count { it.status == DamageReportStatus.PENDING.code }
    val inRepairCount = reports.count { it.status == DamageReportStatus.IN_REPAIR.code || it.status == DamageReportStatus.VERIFIED.code }
    val resolvedCount = reports.count { it.status == DamageReportStatus.RESOLVED.code }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = Color(0xFFDC2626),
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("fab_add_report")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Catat Kerusakan")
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
                text = "Laporan Kerusakan & Kendala Lab",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Pencatatan investigasi, tingkat urgensi (severity), dan tindak lanjut perbaikan sarana lab",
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
                ReportStatMiniCard(
                    title = "Total Laporan",
                    value = totalCount.toString(),
                    icon = Icons.Default.ReportProblem,
                    tint = Color(0xFFEF4444),
                    bgTint = Color(0x20EF4444)
                )
                ReportStatMiniCard(
                    title = "Menunggu Verifikasi",
                    value = pendingCount.toString(),
                    icon = Icons.Default.HourglassTop,
                    tint = Color(0xFFF59E0B),
                    bgTint = Color(0x20F59E0B)
                )
                ReportStatMiniCard(
                    title = "Dalam Perbaikan",
                    value = inRepairCount.toString(),
                    icon = Icons.Default.Construction,
                    tint = Color(0xFF8B5CF6),
                    bgTint = Color(0x208B5CF6)
                )
                ReportStatMiniCard(
                    title = "Selesai Diperbaiki",
                    value = resolvedCount.toString(),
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
                placeholder = "Cari nama alat/komponen, deskripsi kendala, atau pelapor..."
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
                    label = "Semua Laporan ($totalCount)",
                    isSelected = selectedStatusFilter == null,
                    onClick = { selectedStatusFilter = null }
                )
                ConditionFilterChip(
                    label = "Baru / Menunggu ($pendingCount)",
                    isSelected = selectedStatusFilter == DamageReportStatus.PENDING.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.PENDING.code) null else DamageReportStatus.PENDING.code
                    }
                )
                ConditionFilterChip(
                    label = "Diverifikasi",
                    isSelected = selectedStatusFilter == DamageReportStatus.VERIFIED.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.VERIFIED.code) null else DamageReportStatus.VERIFIED.code
                    }
                )
                ConditionFilterChip(
                    label = "Dalam Perbaikan ($inRepairCount)",
                    isSelected = selectedStatusFilter == DamageReportStatus.IN_REPAIR.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.IN_REPAIR.code) null else DamageReportStatus.IN_REPAIR.code
                    }
                )
                ConditionFilterChip(
                    label = "Selesai ($resolvedCount)",
                    isSelected = selectedStatusFilter == DamageReportStatus.RESOLVED.code,
                    onClick = {
                        selectedStatusFilter = if (selectedStatusFilter == DamageReportStatus.RESOLVED.code) null else DamageReportStatus.RESOLVED.code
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
                        text = "Menampilkan ${filteredReports.size} Laporan",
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
                            ExcelExportHelper.exportDamageReports(
                                context = context,
                                reports = filteredReports,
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
                            .background(if (viewMode == ReportViewMode.TABLE) TealDark else Color.Transparent)
                            .clickable { viewMode = ReportViewMode.TABLE }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewList,
                                contentDescription = "Mode Tabel",
                                tint = if (viewMode == ReportViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Tabel",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == ReportViewMode.TABLE) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (viewMode == ReportViewMode.CARD) TealDark else Color.Transparent)
                            .clickable { viewMode = ReportViewMode.CARD }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(
                                imageVector = Icons.Default.ViewAgenda,
                                contentDescription = "Mode Kartu",
                                tint = if (viewMode == ReportViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Kartu",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (viewMode == ReportViewMode.CARD) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredReports.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.ReportProblem,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Tidak ada laporan kerusakan yang sesuai filter.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp
                        )
                    }
                }
            } else {
                if (viewMode == ReportViewMode.TABLE) {
                    // Modern Scrollable Data Table
                    ReportDataTable(
                        reports = filteredReports,
                        userProfile = userProfile,
                        modifier = Modifier.weight(1f),
                        onViewDetail = { reportToViewDetail = it },
                        onUpdateStatus = { report, nextStatus, defaultAction ->
                            coroutineScope.launch {
                                damageReportRepository.updateReportStatus(report.id, nextStatus, defaultAction)
                                Toast.makeText(context, "Status diperbarui ke ${nextStatus.displayName}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                } else {
                    // Card List Mode
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredReports, key = { it.id }) { report ->
                            DamageReportItemCard(
                                report = report,
                                canAct = userProfile?.hasLabScope(report.labId) == true,
                                onViewDetail = { reportToViewDetail = report },
                                onUpdateStatus = { nextStatus, action ->
                                    coroutineScope.launch {
                                        damageReportRepository.updateReportStatus(report.id, nextStatus, action)
                                        Toast.makeText(context, "Status laporan diperbarui", Toast.LENGTH_SHORT).show()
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

    // Dialog Tambah Laporan Kerusakan
    if (showCreateDialog) {
        CreateDamageReportDialog(
            labs = labs,
            defaultLabId = if (selectedLabId != "ALL" && selectedLabId.isNotBlank()) selectedLabId else "TKJ1",
            userProfile = userProfile,
            onDismiss = { showCreateDialog = false },
            onSubmit = { newReport ->
                coroutineScope.launch {
                    val result = damageReportRepository.createReport(newReport)
                    if (result.isSuccess) {
                        Toast.makeText(context, "Laporan kerusakan berhasil dicatat!", Toast.LENGTH_SHORT).show()
                        showCreateDialog = false
                    } else {
                        Toast.makeText(context, "Gagal mencatat laporan", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Dialog Detail Laporan Kerusakan
    reportToViewDetail?.let { report ->
        ReportDetailDialog(
            report = report,
            onDismiss = { reportToViewDetail = null }
        )
    }
}

@Composable
fun ReportStatMiniCard(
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
 * Modern Responsive Data Table for Damage Reports
 */
@Composable
fun ReportDataTable(
    reports: List<DamageReport>,
    userProfile: UserProfile?,
    modifier: Modifier = Modifier,
    onViewDetail: (DamageReport) -> Unit,
    onUpdateStatus: (DamageReport, DamageReportStatus, String) -> Unit
) {
    val horizontalScrollState = rememberScrollState()
    val dateFormat = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale("id", "ID")) }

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
                TableHeaderCell(text = "KOMPONEN / ALAT", width = 190.dp)
                TableHeaderCell(text = "URGENSI", width = 110.dp)
                TableHeaderCell(text = "STATUS", width = 140.dp)
                TableHeaderCell(text = "PELAPOR & TANGGAL", width = 180.dp)
                TableHeaderCell(text = "TINDAK LANJUT / SOLUSI", width = 200.dp)
                TableHeaderCell(text = "AKSI", width = 180.dp)
            }

            // Table Data Rows
            LazyColumn(modifier = Modifier.fillMaxSize()) {
                itemsIndexed(reports, key = { _, item -> item.id }) { index, report ->
                    val rowBg = if (index % 2 == 0) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                    }

                    val canAct = userProfile?.hasLabScope(report.labId) == true

                    val severityVariant = when (report.damageSeverity) {
                        DamageSeverity.LOW -> BadgeVariant.INFO
                        DamageSeverity.MEDIUM -> BadgeVariant.WARNING
                        DamageSeverity.HIGH -> BadgeVariant.DANGER
                        DamageSeverity.CRITICAL -> BadgeVariant.DANGER
                    }

                    val statusVariant = when (report.reportStatus) {
                        DamageReportStatus.PENDING -> BadgeVariant.WARNING
                        DamageReportStatus.VERIFIED -> BadgeVariant.INFO
                        DamageReportStatus.IN_REPAIR -> BadgeVariant.PURPLE
                        DamageReportStatus.RESOLVED -> BadgeVariant.SUCCESS
                        DamageReportStatus.REJECTED -> BadgeVariant.DANGER
                    }

                    val dateStr = report.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "-"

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
                                    .background(Color(0x20DC2626))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = report.id.takeLast(8).uppercase(),
                                    color = Color(0xFFEF4444),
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
                                    text = report.labName.ifBlank { report.labId },
                                    color = TealLight,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Komponen / Alat
                        Column(modifier = Modifier.width(190.dp).padding(end = 10.dp)) {
                            Text(
                                text = report.assetName.ifBlank { "Sarana Lab" },
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = report.description,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Urgensi
                        Box(modifier = Modifier.width(110.dp)) {
                            SimlabStatusBadge(
                                text = report.damageSeverity.displayName,
                                variant = severityVariant
                            )
                        }

                        // Status Badge
                        Box(modifier = Modifier.width(140.dp)) {
                            SimlabStatusBadge(
                                text = report.reportStatus.displayName,
                                variant = statusVariant
                            )
                        }

                        // Pelapor & Tanggal
                        Column(modifier = Modifier.width(180.dp).padding(end = 8.dp)) {
                            Text(
                                text = report.reporterName,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = dateStr,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }

                        // Tindak Lanjut
                        Box(modifier = Modifier.width(200.dp).padding(end = 10.dp)) {
                            Text(
                                text = report.actionTaken.ifBlank { "Menunggu penanganan" },
                                color = if (report.actionTaken.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Aksi
                        Row(
                            modifier = Modifier.width(180.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (canAct && report.reportStatus != DamageReportStatus.RESOLVED) {
                                when (report.reportStatus) {
                                    DamageReportStatus.PENDING -> {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0x2014B8A6))
                                                .clickable { onUpdateStatus(report, DamageReportStatus.VERIFIED, "Sudah diverifikasi pengelola") }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Default.Check, contentDescription = "Verifikasi", tint = TealLight, modifier = Modifier.size(13.dp))
                                                Text("Verifikasi", color = TealLight, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    DamageReportStatus.VERIFIED -> {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0x20F59E0B))
                                                .clickable { onUpdateStatus(report, DamageReportStatus.IN_REPAIR, "Sedang diperbaiki teknisi") }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Default.Construction, contentDescription = "Perbaiki", tint = Color(0xFFF59E0B), modifier = Modifier.size(13.dp))
                                                Text("Mulai Servis", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    DamageReportStatus.IN_REPAIR -> {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0x2010B981))
                                                .clickable { onUpdateStatus(report, DamageReportStatus.RESOLVED, "Perbaikan selesai, alat berfungsi normal") }
                                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Icon(Icons.Default.DoneAll, contentDescription = "Selesai", tint = Color(0xFF10B981), modifier = Modifier.size(13.dp))
                                                Text("Selesai", color = Color(0xFF10B981), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    else -> {}
                                }
                            }

                            // Detail View Icon
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .clickable { onViewDetail(report) },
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
fun DamageReportItemCard(
    report: DamageReport,
    canAct: Boolean,
    onViewDetail: () -> Unit,
    onUpdateStatus: (DamageReportStatus, String) -> Unit
) {
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy • HH:mm", Locale("id", "ID")) }
    val dateStr = report.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Waktu lapor"

    val severityVariant = when (report.damageSeverity) {
        DamageSeverity.LOW -> BadgeVariant.INFO
        DamageSeverity.MEDIUM -> BadgeVariant.WARNING
        DamageSeverity.HIGH -> BadgeVariant.DANGER
        DamageSeverity.CRITICAL -> BadgeVariant.DANGER
    }

    val statusVariant = when (report.reportStatus) {
        DamageReportStatus.PENDING -> BadgeVariant.WARNING
        DamageReportStatus.VERIFIED -> BadgeVariant.INFO
        DamageReportStatus.IN_REPAIR -> BadgeVariant.PURPLE
        DamageReportStatus.RESOLVED -> BadgeVariant.SUCCESS
        DamageReportStatus.REJECTED -> BadgeVariant.DANGER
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
                        .background(Color(0x20DC2626), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = "${report.labName.ifBlank { report.labId }} • Urgensi ${report.damageSeverity.displayName}",
                        color = Color(0xFFEF4444),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                SimlabStatusBadge(
                    text = report.reportStatus.displayName,
                    variant = statusVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "Komponen / Alat: ${report.assetName.ifBlank { "Sarana Lab" }}",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = report.description,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Dicatat oleh: ${report.reporterName} • $dateStr",
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                fontSize = 10.sp
            )

            if (report.actionTaken.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tindak lanjut: ${report.actionTaken}",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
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

                if (canAct && report.reportStatus != DamageReportStatus.RESOLVED) {
                    Spacer(modifier = Modifier.width(6.dp))
                    if (report.reportStatus == DamageReportStatus.PENDING) {
                        Button(
                            onClick = { onUpdateStatus(DamageReportStatus.VERIFIED, "Sudah dicek fisik oleh pengelola") },
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Verifikasi", fontSize = 11.sp)
                        }
                    } else if (report.reportStatus == DamageReportStatus.VERIFIED) {
                        Button(
                            onClick = { onUpdateStatus(DamageReportStatus.IN_REPAIR, "Sedang diperbaiki teknisi") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF59E0B)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.Construction, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Mulai Perbaikan", fontSize = 11.sp)
                        }
                    } else if (report.reportStatus == DamageReportStatus.IN_REPAIR) {
                        Button(
                            onClick = { onUpdateStatus(DamageReportStatus.RESOLVED, "Perbaikan selesai, alat kembali berfungsi normal") },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Tandai Selesai", fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReportDetailDialog(
    report: DamageReport,
    onDismiss: () -> Unit
) {
    val fullDateFormat = remember { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm 'WIB'", Locale("id", "ID")) }
    val dateStr = report.createdAt?.toDate()?.let { fullDateFormat.format(it) } ?: "-"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFEF4444))
                Text("Detail Laporan Kerusakan", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(label = "ID Laporan", value = report.id)
                DetailRow(label = "Laboratorium", value = report.labName.ifBlank { report.labId })
                DetailRow(label = "Komponen / Alat", value = report.assetName.ifBlank { "Sarana Lab" })
                DetailRow(label = "Tingkat Urgensi", value = report.damageSeverity.displayName)
                DetailRow(label = "Status Investigasi", value = report.reportStatus.displayName)
                DetailRow(label = "Nama Pelapor", value = report.reporterName)
                DetailRow(label = "Waktu Lapor", value = dateStr)
                DetailRow(label = "Tindak Lanjut", value = report.actionTaken.ifBlank { "Belum ada tindakan" })

                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(10.dp)
                ) {
                    Column {
                        Text("Deskripsi Kerusakan:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(report.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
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
fun CreateDamageReportDialog(
    labs: List<Lab>,
    defaultLabId: String,
    userProfile: UserProfile?,
    onDismiss: () -> Unit,
    onSubmit: (DamageReport) -> Unit
) {
    var selectedLabCode by remember { mutableStateOf(defaultLabId) }
    var assetName by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var severity by remember { mutableStateOf(DamageSeverity.MEDIUM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Laporan Kerusakan", fontWeight = FontWeight.Bold) },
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

                // Urgensi Selector
                Text("Tingkat Urgensi Kerusakan:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DamageSeverity.entries.forEach { sev ->
                        ConditionFilterChip(
                            label = sev.displayName,
                            isSelected = severity == sev,
                            onClick = { severity = sev }
                        )
                    }
                }

                OutlinedTextField(
                    value = assetName,
                    onValueChange = { assetName = it },
                    label = { Text("Nama Barang / Komponen Bermasalah") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi Kerusakan / Kendala") },
                    placeholder = { Text("Jelaskan gejala, nomor PC, atau dampak kerusakan...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val labName = labs.firstOrNull { it.code == selectedLabCode }?.name ?: selectedLabCode
                    val report = DamageReport(
                        labId = selectedLabCode,
                        labName = labName,
                        assetName = assetName.ifBlank { "Sarana Lab" },
                        reporterName = userProfile?.name ?: "Pengelola Lab",
                        description = description.ifBlank { "Perlu pengecekan kondisi fisik" },
                        severity = severity.code,
                        status = DamageReportStatus.PENDING.code,
                        reportedBy = userProfile?.id ?: ""
                    )
                    onSubmit(report)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
            ) {
                Text("Kirim Laporan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
