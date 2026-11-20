package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ReminderSummary
import com.example.ui.navigation.SimlabNavDestination
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardReminderBannerCard(
    reminderSummary: ReminderSummary,
    onNavigate: (SimlabNavDestination) -> Unit
) {
    if (!reminderSummary.hasAnyAlert) return
    val hasOverdue = reminderSummary.overdueLoanCount > 0
    val accent = if (hasOverdue) Color(0xFFEF4444) else Color(0xFFF59E0B)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.09f))
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("dashboard_reminder_banner")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text(
                            text = if (hasOverdue) "Pengingat Jatuh Tempo & Jadwal" else "Pengingat Operasional Terdekat",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${reminderSummary.loanAlerts.size} jatuh tempo alat • ${reminderSummary.kbmAlerts.size} KBM segera mulai",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SimlabStatusBadge(
                    text = "${reminderSummary.totalCount} Info",
                    variant = if (hasOverdue) BadgeVariant.DANGER else BadgeVariant.WARNING
                )
            }

            reminderSummary.loanAlerts.take(2).forEach { alert ->
                Text(
                    text = "• Pinjam Alat (${alert.loan.borrowerName}, ${alert.loan.labId}): ${alert.formattedUrgency()}",
                    fontSize = 11.sp,
                    color = if (alert.isOverdue) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface,
                    fontWeight = if (alert.isOverdue) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            reminderSummary.kbmAlerts.take(2).forEach { alert ->
                val title = alert.booking.subjectName.ifBlank { alert.booking.purpose }
                Text(
                    text = "• KBM ${alert.booking.labId} ($title): ${alert.formattedStartCountdown()}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (reminderSummary.loanAlerts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onNavigate(SimlabNavDestination.LOAN) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("btn_reminder_go_loan")
                    ) {
                        Text("Cek Pinjam Alat", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                if (reminderSummary.kbmAlerts.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { onNavigate(SimlabNavDestination.SCHEDULE) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("btn_reminder_go_schedule")
                    ) {
                        Text("Lihat Jadwal KBM", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
fun DashboardInfrastructureMonitorSection(
    deviceModel: String,
    androidVersion: String,
    memoryInfo: String,
    storageInfo: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(Color(0xFF10B981), CircleShape)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "MONITOR PERANGKAT & INFRASTRUKTUR LAB",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = "Status: Online",
                fontSize = 10.sp,
                color = Color(0xFF10B981),
                fontWeight = FontWeight.SemiBold
            )
        }

        SimlabEqualHeightRow(horizontalSpacing = 8.dp) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Perangkat Host", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = deviceModel,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = androidVersion,
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "$memoryInfo • $storageInfo",
                        fontSize = 9.sp,
                        color = TealDark,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Cloud Firestore", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text("Status: Realtime Aktif", fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.SemiBold)
                    Text("Multi-Jurusan Sync", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Isolasi Akses: Aktif", fontSize = 9.sp, color = Color(0xFF0284C7), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun DashboardAnalyticsShortcutCard(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x140284C7))
            .border(1.dp, Color(0xFF0284C7).copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("card_dashboard_analytics_shortcut")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0284C7).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Analytics, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Analitik Utilisasi & Kesehatan Aset",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Grafik pemakaian ruang lab, kondisi aset & tren harian per jurusan",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0284C7).copy(alpha = 0.18f))
                    .padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Grafik", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Buka Analitik", tint = Color(0xFF38BDF8), modifier = Modifier.size(14.dp))
            }
        }
    }
}

@Composable
fun ClearDummyPromptCard(onClickClear: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x10EF4444))
            .border(1.dp, Color(0x30EF4444), RoundedCornerShape(14.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .background(Color(0x20EF4444), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                }
                Column {
                    Text("Pembersihan Data Demo", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFFEF4444))
                    Text(
                        text = "Hapus inventaris, jadwal, peminjaman & laporan dummy. Akun & ruang lab tetap aman.",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Button(
                onClick = onClickClear,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.height(36.dp)
            ) {
                Text("Bersihkan", fontSize = 11.sp)
            }
        }
    }
}

@Composable
fun ClearDummyConfirmationDialog(
    isCleaningDummy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isCleaningDummy) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Warning, contentDescription = null, tint = Color(0xFFEF4444))
                Text("Bersihkan Data Dummy?", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tindakan ini akan menghapus permanen di Cloud Firestore seluruh data dummy pada:", fontSize = 13.sp)
                Text("• Aset & Inventaris barang demo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("• Jadwal Lab & KBM berstatus demo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("• Riwayat Peminjaman Alat demo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("• Laporan Kerusakan & Masalah demo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("• Dokumen & Berkas contoh demo", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = "Catatan: Tombol pembersihan ini hanya digunakan satu kali dan status pembersihan akan sinkron untuk semua akun.",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFEF4444)
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0x1510B981))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "PERLINDUNGAN KEAMANAN: Akun Creator Web permanen, seluruh akun pengguna, serta data ruangan laboratorium TETAP AMAN & TIDAK DIHAPUS.",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = TealLight
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isCleaningDummy,
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
            ) {
                Text(if (isCleaningDummy) "Membersihkan..." else "Ya, Bersihkan Data Dummy")
            }
        },
        dismissButton = {
            TextButton(enabled = !isCleaningDummy, onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
