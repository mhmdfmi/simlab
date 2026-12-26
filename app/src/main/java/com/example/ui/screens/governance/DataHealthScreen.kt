package com.example.ui.screens.governance

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.application.SimlabAppUiState
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.DataGovernanceRepository
import com.example.domain.governance.DataHealthAnalyzer
import com.example.domain.governance.DataHealthIssue
import com.example.domain.governance.DataHealthSeverity
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText
import kotlinx.coroutines.launch

@Composable
fun DataHealthScreen(
    currentUserProfile: UserProfile?,
    uiState: SimlabAppUiState,
    dataGovernanceRepository: DataGovernanceRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        CreatorOnlyAccessGuard()
        return
    }

    var scanVersion by remember { mutableIntStateOf(0) }
    var severityFilter by remember { mutableStateOf<DataHealthSeverity?>(null) }
    var isFixing by remember { mutableStateOf(false) }
    var showFixAllConfirm by remember { mutableStateOf(false) }

    val report = remember(
        uiState.sharedAssets,
        uiState.sharedLoans,
        uiState.sharedMaintenanceTasks,
        uiState.allLabs,
        uiState.majors,
        uiState.sharedWorkstations,
        uiState.sharedProcurementRequests,
        uiState.sharedConsumables,
        uiState.sharedConsumableLogs,
        uiState.sharedReports,
        uiState.sharedBookings,
        uiState.sharedShiftLogs,
        uiState.categories,
        scanVersion
    ) {
        DataHealthAnalyzer.analyze(
            assets = uiState.sharedAssets,
            loans = uiState.sharedLoans,
            maintenanceTasks = uiState.sharedMaintenanceTasks,
            labs = uiState.allLabs,
            majors = uiState.majors,
            workstations = uiState.sharedWorkstations,
            procurementRequests = uiState.sharedProcurementRequests,
            consumables = uiState.sharedConsumables,
            consumableLogs = uiState.sharedConsumableLogs,
            damageReports = uiState.sharedReports,
            bookings = uiState.sharedBookings,
            shiftLogs = uiState.sharedShiftLogs,
            categories = uiState.categories
        )
    }

    val filteredIssues = remember(report.issues, severityFilter) {
        if (severityFilter == null) report.issues
        else report.issues.filter { it.severity == severityFilter }
    }
    val autoFixActions = remember(report.issues) {
        report.issues.mapNotNull { it.fixAction }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            SimlabPageHeader(
                title = SimlabStrings.dataHealth(lang),
                subtitle = localizedText(
                    "Audit otomatis integritas aset, BHP, peminjaman, jadwal, kerusakan, perawatan, pengajuan, dan relasi Ruang Lab/Jurusan.",
                    "Automated integrity scan across assets, consumables, loans, bookings, damage reports, maintenance, procurement, and Lab/Major links."
                ),
                leadingIcon = Icons.Default.HealthAndSafety,
                trailingContent = {
                    OutlinedButton(
                        onClick = { scanVersion++ },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_rescan_data_health")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(localizedText("Pindai", "Scan"), fontSize = 12.sp)
                    }
                }
            )
        }

        item(key = "stats") {
            SimlabUniformStatGrid(
                stats = listOf(
                    SimlabMiniStatItem(
                        title = localizedText("Kritis", "Critical"),
                        value = report.criticalCount.toString(),
                        subtitle = localizedText("Stok tidak sinkron", "Stock mismatch"),
                        icon = Icons.Default.ReportProblem,
                        accentColor = Color(0xFFDC2626)
                    ),
                    SimlabMiniStatItem(
                        title = localizedText("Peringatan", "Warnings"),
                        value = report.warningCount.toString(),
                        subtitle = localizedText("Relasi / Workstation", "Refs / Workstations"),
                        icon = Icons.Default.Warning,
                        accentColor = Color(0xFFD97706)
                    ),
                    SimlabMiniStatItem(
                        title = localizedText("Siap Auto-Fix", "Auto-Fixable"),
                        value = report.autoFixableCount.toString(),
                        subtitle = localizedText("Perbaikan atomik", "Atomic batch repair"),
                        icon = Icons.Default.AutoFixHigh,
                        accentColor = TealDark
                    ),
                    SimlabMiniStatItem(
                        title = localizedText("Total Temuan", "Total Issues"),
                        value = report.issues.size.toString(),
                        subtitle = localizedText("${uiState.sharedAssets.size} aset dipindai", "${uiState.sharedAssets.size} assets scanned"),
                        icon = Icons.Default.HealthAndSafety,
                        accentColor = Color(0xFF0284C7)
                    )
                )
            )
        }

        if (autoFixActions.isNotEmpty()) {
            item(key = "fix_all_bar") {
                Button(
                    onClick = { showFixAllConfirm = true },
                    enabled = !isFixing,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_fix_all_data_health")
                ) {
                    com.example.ui.components.shared.SimlabButtonContent(
                        isLoading = isFixing,
                        loadingText = localizedText("Memperbaiki...", "Fixing..."),
                        indicatorColor = Color.White
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localizedText(
                                "Perbaiki Semua (${autoFixActions.size} Temuan Otomatis)",
                                "Fix All Auto-Fixable (${autoFixActions.size} Issues)"
                            ),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }

        item(key = "filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ConditionFilterChip(
                    label = SimlabStrings.all(lang),
                    count = report.issues.size,
                    isSelected = severityFilter == null,
                    onClick = { severityFilter = null }
                )
                ConditionFilterChip(
                    label = localizedText("Kritis", "Critical"),
                    count = report.criticalCount,
                    isSelected = severityFilter == DataHealthSeverity.CRITICAL,
                    onClick = {
                        severityFilter = if (severityFilter == DataHealthSeverity.CRITICAL) null else DataHealthSeverity.CRITICAL
                    }
                )
                ConditionFilterChip(
                    label = localizedText("Peringatan", "Warning"),
                    count = report.warningCount,
                    isSelected = severityFilter == DataHealthSeverity.WARNING,
                    onClick = {
                        severityFilter = if (severityFilter == DataHealthSeverity.WARNING) null else DataHealthSeverity.WARNING
                    }
                )
                ConditionFilterChip(
                    label = localizedText("Info", "Info"),
                    count = report.issues.count { it.severity == DataHealthSeverity.INFO },
                    isSelected = severityFilter == DataHealthSeverity.INFO,
                    onClick = {
                        severityFilter = if (severityFilter == DataHealthSeverity.INFO) null else DataHealthSeverity.INFO
                    }
                )
            }
        }

        if (filteredIssues.isEmpty()) {
            item(key = "empty") {
                SimlabEmptyState(
                    icon = Icons.Default.CheckCircle,
                    title = localizedText("Database Sehat & Konsisten", "Database Healthy & Consistent"),
                    subtitle = localizedText(
                        "Tidak ada ketidaksesuaian stok, referensi Ruang Lab, atau status perawatan pada pemindaian ini.",
                        "No stock mismatches, broken Lab Room references, or stale maintenance states found."
                    ),
                    accentColor = Color(0xFF10B981)
                )
            }
        } else {
            items(filteredIssues, key = { it.id }) { issue ->
                DataHealthIssueCard(
                    issue = issue,
                    isBusy = isFixing,
                    onFixSingle = {
                        isFixing = true
                        scope.launch {
                            val res = dataGovernanceRepository.applyHealthFix(issue)
                            isFixing = false
                            res.onSuccess {
                                auditRepository.logActivity(
                                    actorId = currentUserProfile.id,
                                    actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                                    actorRole = currentUserProfile.role,
                                    action = "DATA_HEALTH_FIX_SINGLE",
                                    entityType = issue.entityType,
                                    entityId = issue.entityId,
                                    labId = issue.labId.ifBlank { "ALL" },
                                    details = "${issue.titleId} -> ${issue.fixPreviewId}"
                                )
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Perbaikan diterapkan.", "Fix applied."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }.onFailure { err ->
                                Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                )
            }
        }
    }

    if (showFixAllConfirm) {
        SimlabConfirmDialog(
            title = localizedText("Terapkan Perbaikan Massal?", "Apply Batch Health Repair?"),
            message = localizedText(
                "${autoFixActions.size} temuan yang dapat diperbaiki otomatis akan disinkronkan secara atomik ke Cloud Firestore.",
                "${autoFixActions.size} auto-fixable issues will be atomically synced to Cloud Firestore."
            ),
            confirmText = localizedText("Ya, Perbaiki Semua", "Yes, Fix All"),
            dismissText = SimlabStrings.cancel(lang),
            icon = Icons.Default.AutoFixHigh,
            accentColor = TealDark,
            confirmButtonTag = "btn_confirm_fix_all_health",
            onDismiss = { showFixAllConfirm = false },
            onConfirm = {
                showFixAllConfirm = false
                isFixing = true
                scope.launch {
                    val res = dataGovernanceRepository.applyHealthFixes(autoFixActions)
                    isFixing = false
                    res.onSuccess { count ->
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = "DATA_HEALTH_FIX_BATCH",
                            entityType = "SYSTEM_HEALTH",
                            entityId = "batch_fix",
                            labId = "ALL",
                            details = "Menjalankan perbaikan data health massal ($count item diperbaiki)"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "$count temuan berhasil diperbaiki.", "$count issues repaired."),
                            Toast.LENGTH_LONG
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@Composable
private fun DataHealthIssueCard(
    issue: DataHealthIssue,
    isBusy: Boolean,
    onFixSingle: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val (variant, sevLabel, accent) = when (issue.severity) {
        DataHealthSeverity.CRITICAL -> Triple(BadgeVariant.DANGER, localizedText("KRITIS", "CRITICAL"), Color(0xFFDC2626))
        DataHealthSeverity.WARNING -> Triple(BadgeVariant.WARNING, localizedText("PERINGATAN", "WARNING"), Color(0xFFD97706))
        DataHealthSeverity.INFO -> Triple(BadgeVariant.INFO, localizedText("INFO", "INFO"), Color(0xFF0284C7))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = issue.title(lang),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            SimlabStatusBadge(text = sevLabel, variant = variant)
        }
        if (issue.labId.isNotBlank()) {
            Text(
                text = "${SimlabStrings.labRoom(lang)}: ${issue.labId}",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Text(
            text = issue.description(lang),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            lineHeight = 17.sp
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                .padding(horizontal = 10.dp, vertical = 7.dp)
        ) {
            Text(
                text = "${localizedText("Solusi:", "Fix:")} ${issue.fixPreview(lang)}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        if (issue.fixAction != null) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = onFixSingle,
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp).testTag("btn_fix_issue_${issue.id}")
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(localizedText("Perbaiki", "Fix"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
