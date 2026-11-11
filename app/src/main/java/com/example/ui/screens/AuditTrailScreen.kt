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
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.data.model.AuditLog
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.DetailRow
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.ExcelExportHelper
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun AuditTrailScreen(
    selectedLabId: String,
    auditRepository: AuditRepository,
    userProfile: UserProfile?
) {
    val context = LocalContext.current
    var selectedActionFilter by remember { mutableStateOf<String?>(null) }
    var selectedLogForDetail by remember { mutableStateOf<AuditLog?>(null) }

    val auditLogs by auditRepository.observeAuditLogs(selectedLabId).collectAsState(initial = emptyList())
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy • HH:mm:ss", Locale("id", "ID")) }

    val filteredLogs = auditLogs.filter { log ->
        selectedActionFilter == null || log.action.contains(selectedActionFilter!!, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // Title and Export Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Riwayat Aktivitas & Audit Trail",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Rekam jejak setiap aksi penting pengelola laboratorium secara transparan (PRD F08)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = {
                    val result = ExcelExportHelper.exportAuditLogsToExcel(
                        context = context,
                        logs = filteredLogs,
                        labFilter = selectedLabId,
                        actorName = userProfile?.name ?: "Pengelola Lab"
                    )
                    if (result.isSuccess) {
                        Toast.makeText(context, "Mengekspor riwayat audit ke Excel...", Toast.LENGTH_SHORT).show()
                    }
                },
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF10B981)),
                modifier = Modifier.testTag("btn_export_audit_excel")
            ) {
                Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Ekspor Excel", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Filter Action Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConditionFilterChip(
                label = "Semua Aksi",
                count = auditLogs.size,
                isSelected = selectedActionFilter == null,
                onClick = { selectedActionFilter = null }
            )
            listOf("CREATE", "UPDATE", "DELETE", "APPROVE", "REJECT", "SEED").forEach { action ->
                val count = auditLogs.count { it.action.contains(action, ignoreCase = true) }
                ConditionFilterChip(
                    label = action,
                    count = count,
                    isSelected = selectedActionFilter == action,
                    onClick = { selectedActionFilter = action }
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (filteredLogs.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.History,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Belum ada catatan aktivitas pada kategori ini.",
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
                        text = "Menampilkan ${filteredLogs.size} Log Aktivitas",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                items(filteredLogs, key = { it.id }) { log ->
                    AuditItemCard(
                        log = log,
                        dateFormat = dateFormat,
                        onClick = { selectedLogForDetail = log }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(60.dp))
                }
            }
        }
    }

    selectedLogForDetail?.let { log ->
        val dateStr = log.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "-"
        AlertDialog(
            onDismissRequest = { selectedLogForDetail = null },
            title = { Text("Rincian Log Audit", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DetailRow("ID Log", log.id)
                    DetailRow("Nama Aktor", log.actorName)
                    DetailRow("Peran Aktor", log.actorRole)
                    DetailRow("Jenis Aksi", log.action)
                    DetailRow("Entitas", log.entityType)
                    DetailRow("Laboratorium", log.labId.ifBlank { "Semua Lab" })
                    DetailRow("Waktu Kejadian", dateStr)
                    DetailRow("Rincian Perubahan", log.details)
                }
            },
            confirmButton = {
                Button(
                    onClick = { selectedLogForDetail = null },
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark)
                ) {
                    Text("Tutup")
                }
            }
        )
    }
}

@Composable
fun AuditItemCard(
    log: AuditLog,
    dateFormat: SimpleDateFormat,
    onClick: () -> Unit
) {
    val dateStr = log.createdAt?.toDate()?.let { dateFormat.format(it) } ?: "Waktu aktivitas"

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = TealDark,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = log.actorName,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    SimlabStatusBadge(
                        text = log.actorRole,
                        variant = BadgeVariant.PURPLE
                    )
                }

                if (log.labId.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x200F766E), RoundedCornerShape(6.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = log.labId,
                            color = TealLight,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = log.details,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Aksi: ${log.action}",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = dateStr,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 10.sp
                )
            }
        }
    }
}
