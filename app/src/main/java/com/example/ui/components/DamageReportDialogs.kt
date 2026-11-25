package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.DamageSeverity
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.domain.MultiMajorScopePolicy
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ReportDetailDialog(
    report: DamageReport,
    canDelete: Boolean = false,
    onDelete: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val fullDateFormat = remember { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID")) }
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
            TextButton(onClick = onDismiss) { Text("Tutup") }
        },
        dismissButton = {
            if (canDelete) {
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFFEF4444))
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Hapus Laporan")
                }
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
    val labCodes = remember(labs) { labs.map { it.code } }
    var selectedLabCode by remember {
        mutableStateOf(
            if (defaultLabId.isNotBlank() && labCodes.contains(defaultLabId)) defaultLabId else labCodes.firstOrNull().orEmpty()
        )
    }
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
                Text("Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (labCodes.isEmpty()) {
                    Text("Belum ada ruangan lab dalam cakupan Anda.", color = Color(0xFFEF4444), fontSize = 11.sp)
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        labCodes.forEach { lCode ->
                            ConditionFilterChip(
                                label = lCode,
                                isSelected = selectedLabCode == lCode,
                                onClick = { selectedLabCode = lCode }
                            )
                        }
                    }
                }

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
                    placeholder = { Text("Jelaskan gejala, nomor unit, atau dampak kerusakan...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = selectedLabCode.isNotBlank(),
                onClick = {
                    val matchedLab = labs.firstOrNull { it.code.equals(selectedLabCode, ignoreCase = true) }
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(
                        labId = selectedLabCode,
                        labs = labs,
                        actor = userProfile
                    )
                    onSubmit(
                        DamageReport(
                            labId = selectedLabCode,
                            labName = matchedLab?.name ?: selectedLabCode,
                            majorId = scopeMeta.majorId,
                            majorCode = scopeMeta.majorCode,
                            assetName = assetName.ifBlank { "Sarana Lab" },
                            reporterName = userProfile?.name ?: "Pengelola Lab",
                            description = description.ifBlank { "Perlu pengecekan kondisi fisik" },
                            severity = severity.code,
                            status = DamageReportStatus.PENDING.code,
                            reportedBy = userProfile?.id.orEmpty()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626))
            ) {
                Text("Kirim Laporan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
