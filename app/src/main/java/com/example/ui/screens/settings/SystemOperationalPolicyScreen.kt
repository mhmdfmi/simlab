package com.example.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.booking.KbmExclusionManagementDialog
import com.example.ui.components.settings.SchoolCalendarSyncCard
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.booking.canManageKbmExclusions
import com.example.ui.components.booking.canModifyKbmExclusionRule
import com.example.ui.components.booking.formatKbmExclusionScopeLabel
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import com.example.ui.theme.shortLabelFor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import java.util.Calendar

@OptIn(ExperimentalLayoutApi::class)

@Composable
fun SystemOperationalPolicyScreen(
    currentUserProfile: UserProfile?,
    operationalPolicy: SystemOperationalPolicy,
    systemPoliciesRepository: SystemPoliciesRepository,
    auditRepository: AuditRepository,
    labs: List<Lab> = emptyList(),
    majors: List<SchoolMajor> = emptyList(),
    kbmExclusionRepository: KbmExclusionRepository? = null,
    kbmExclusions: List<KbmExclusion> = emptyList(),
    isReadOnlyMaintenance: Boolean = false,
    holidayCacheRepository: com.example.data.repository.governance.HolidayCacheRepository? = null,
    backendBaseUrl: String = ""
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val haptic = rememberAppHaptic()
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val isPermanentCreator = currentUserProfile?.isPermanentCreatorWeb == true && currentUserProfile.banned != true
    val canAccessScreen = isPermanentCreator ||
        (currentUserProfile != null &&
            currentUserProfile.isActiveApproved &&
            currentUserProfile.userRole in setOf(UserRole.KEPALA_LAB_TIK, UserRole.STAF_LAB))

    if (!canAccessScreen) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = localizedText(
                    "Akses ditolak. Kebijakan Lab & Tanpa KBM hanya untuk Creator Web Permanen, Kepala Lab, dan Staf Lab.",
                    "Access denied. Lab Policy & No-KBM is restricted to Permanent Creator Web, Head of Lab, and Lab Staff."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    val scopedLabs = remember(labs, currentUserProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(currentUserProfile, labs)
    }
    val canEditTanpaKbm = canManageKbmExclusions(currentUserProfile) &&
        !isReadOnlyMaintenance &&
        kbmExclusionRepository != null

    var showKbmExclusionDialog by remember { mutableStateOf(false) }

    var maxLoanDaysText by remember(operationalPolicy.maxLoanDurationDays) {
        mutableStateOf(operationalPolicy.maxLoanDurationDays.toString())
    }
    var minStockText by remember(operationalPolicy.defaultConsumableMinStock) {
        mutableStateOf(operationalPolicy.defaultConsumableMinStock.toString())
    }
    var requireApproval by remember(operationalPolicy.requireApprovalForLoans) {
        mutableStateOf(operationalPolicy.requireApprovalForLoans)
    }
    var autoApproveSameDay by remember(operationalPolicy.autoApproveSameDayLoans) {
        mutableStateOf(operationalPolicy.autoApproveSameDayLoans)
    }
    var holidays by remember(operationalPolicy.holidays) {
        mutableStateOf(operationalPolicy.holidays)
    }
    var calendarSyncConfig by remember(operationalPolicy.calendarSyncConfig) {
        mutableStateOf(operationalPolicy.calendarSyncConfig)
    }
    val holidayCacheByYear by com.example.domain.shared.GlobalHolidayCacheStore.documents.collectAsStateWithLifecycle()
    var isSyncingHolidayApi by remember { mutableStateOf(false) }
    var holidayApiSyncMessage by remember { mutableStateOf("") }
    var specialDayOverrides by remember(operationalPolicy.specialDayOverrides) {
        mutableStateOf(operationalPolicy.specialDayOverrides)
    }
    var procModesByMajor by remember(operationalPolicy.procurementApprovalModesByMajor, majors) {
        val initial = buildMap {
            putAll(operationalPolicy.procurementApprovalModesByMajor)
            majors.forEach { major ->
                val key = major.code.trim().uppercase().ifBlank { major.id.trim() }
                if (key.isNotBlank() && !containsKey(key)) {
                    put(key, operationalPolicy.resolveProcurementApprovalMode(major.id, major.code))
                }
            }
            if (majors.isEmpty() && !containsKey("DEFAULT")) {
                put("DEFAULT", operationalPolicy.resolveProcurementApprovalMode())
            }
        }
        mutableStateOf(initial)
    }
    var autoPassProc24h by remember(operationalPolicy.autoPassProcurementAfter24h) {
        mutableStateOf(operationalPolicy.autoPassProcurementAfter24h)
    }

    var isSaving by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = localizedText("Kebijakan Lab & Tanpa KBM", "Lab Policy & No-KBM"),
            subtitle = localizedText(
                "Atur rentang tanggal Tanpa KBM, aturan peminjaman, persetujuan pengajuan & hari libur lab",
                "Manage No-KBM date ranges, loan limits, procurement approvals & lab holidays"
            ),
            leadingIcon = Icons.Default.EventBusy,
            trailingContent = {
                SimlabStatusBadge(
                    text = if (isPermanentCreator) "Creator Web" else currentUserProfile?.userRole?.shortName.orEmpty(),
                    variant = if (isPermanentCreator) BadgeVariant.PURPLE else BadgeVariant.INFO
                )
            }
        )

        // Hari Tanpa KBM Card (Creator Web Permanen, Kepala Lab, Staf Lab)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, StatusAmberText.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.EventBusy,
                        contentDescription = null,
                        tint = StatusAmberText,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = localizedText("Hari Tanpa KBM (Event / Rapor)", "No-KBM Dates (Events / Report Day)"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                val activeCount = kbmExclusions.count { it.isActive }
                SimlabStatusBadge(
                    text = localizedText("$activeCount Aktif", "$activeCount Active"),
                    variant = if (activeCount > 0) BadgeVariant.WARNING else BadgeVariant.INFO
                )
            }

            Text(
                text = localizedText(
                    "Tandai rentang tanggal masuk sekolah tanpa KBM (mis. pembagian rapor, classmeeting, atau ujian) per Sekolah, Jurusan, atau Ruang Lab. Jadwal KBM Tetap otomatis disembunyikan di Jadwal & Laporan Semester tanpa menghapus data master.",
                    "Mark school-open dates without classes (e.g. report card day, events, exams) by School, Major, or Lab Room. Regular KBM sessions are automatically hidden from Schedules & Semester Reports without deleting master KBM."
                ),
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = { showKbmExclusionDialog = true },
                enabled = canEditTanpaKbm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusAmberText,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_open_tanpa_kbm_manager")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = localizedText("Kelola / Tambah Rentang Tanpa KBM", "Manage / Add No-KBM Range"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.5.sp
                )
            }

            if (kbmExclusions.isEmpty()) {
                Text(
                    text = localizedText("Belum ada aturan Tanpa KBM tersimpan.", "No No-KBM rules configured yet."),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                kbmExclusions.take(6).forEach { rule ->
                    val canModify = canModifyKbmExclusionRule(currentUserProfile, rule) && !isReadOnlyMaintenance
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (rule.isActive) StatusAmberBg.copy(alpha = 0.6f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            )
                            .border(
                                1.dp,
                                if (rule.isActive) StatusAmberText.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.25f),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = rule.title,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${rule.startDateIso} s.d. ${rule.endDateIso} • ${formatKbmExclusionScopeLabel(rule)}",
                                fontSize = 10.5.sp,
                                color = if (rule.isActive) StatusAmberText else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (kbmExclusionRepository != null) {
                            Switch(
                                checked = rule.isActive,
                                enabled = canModify,
                                onCheckedChange = { checked ->
                                    coroutineScope.launch {
                                        val res = kbmExclusionRepository.toggleActive(rule.id, checked)
                                        if (res.isFailure) {
                                            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Error", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("switch_policy_tanpa_kbm_${rule.id}")
                            )
                        }
                    }
                }
                if (kbmExclusions.size > 6) {
                    Text(
                        text = localizedText(
                            "+${kbmExclusions.size - 6} aturan lainnya tersedia di Kelola Tanpa KBM.",
                            "+${kbmExclusions.size - 6} more rules available in Manage No-KBM."
                        ),
                        fontSize = 10.5.sp,
                        color = primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (!isPermanentCreator) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = localizedText("Ringkasan Kebijakan Global", "Global Policy Summary"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    SimlabStatusBadge(text = localizedText("Baca Saja", "Read-Only"), variant = BadgeVariant.INFO)
                }
                val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
                val effectiveHolidayCount = remember(operationalPolicy, currentYear) {
                    SchoolCalendarResolver.effectiveHolidaysPreview(operationalPolicy, currentYear).size
                }
                Text(
                    text = localizedText(
                        "• Maksimal durasi pinjam: ${operationalPolicy.maxLoanDurationDays} hari\n" +
                            "• Wajib persetujuan peminjaman: ${if (operationalPolicy.requireApprovalForLoans) "Ya" else "Tidak"}\n" +
                            "• Stok minimum default BHP: ${operationalPolicy.defaultConsumableMinStock}\n" +
                            "• Libur penuh efektif ($currentYear): $effectiveHolidayCount tanggal\n" +
                            "• Override tanggal manual: ${operationalPolicy.specialDayOverrides.size} tanggal\n" +
                            "Pengaturan kebijakan global diubah oleh Creator Web Permanen.",
                        "• Max loan duration: ${operationalPolicy.maxLoanDurationDays} days\n" +
                            "• Loan approval required: ${if (operationalPolicy.requireApprovalForLoans) "Yes" else "No"}\n" +
                            "• Default consumable min stock: ${operationalPolicy.defaultConsumableMinStock}\n" +
                            "• Effective full holidays ($currentYear): $effectiveHolidayCount dates\n" +
                            "• Manual date overrides: ${operationalPolicy.specialDayOverrides.size} dates\n" +
                            "Global policy switches are managed by Permanent Creator Web."
                    ),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 17.sp
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = localizedText("Aturan Peminjaman & Stok Default", "Loan & Default Stock Rules"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OutlinedTextField(
                    value = maxLoanDaysText,
                    onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) maxLoanDaysText = it },
                    label = { Text(localizedText("Durasi Peminjaman Maksimal (1–30 Hari)", "Max Loan Duration (1–30 Days)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("input_policy_max_loan_days")
                )

                OutlinedTextField(
                    value = minStockText,
                    onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) minStockText = it },
                    label = { Text(localizedText("Batas Minimum Default BHP (0–500)", "Default Consumable Min Stock (0–500)")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("input_policy_default_min_stock")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = localizedText("Wajib Persetujuan Kepala Lab/Kaprog", "Require Approval for Loans"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Peminjaman ruang & alat memerlukan verifikasi admin lab",
                                "Lab & equipment bookings require lab admin confirmation"
                            ),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = requireApproval,
                        onCheckedChange = { requireApproval = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_policy_require_approval")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = localizedText("Otomatis Setujui Pinjaman Hari yang Sama", "Auto-Approve Same-Day Loans"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Khusus peminjaman singkat yang selesai pada hari yang sama",
                                "Applies to short loans returned within the same day"
                            ),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoApproveSameDay,
                        onCheckedChange = { autoApproveSameDay = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_policy_auto_same_day")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = localizedText(
                        "Kebijakan Pengajuan Alat & Bahan per Jurusan",
                        "Procurement Approval Policy by Major"
                    ),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Atur alur persetujuan untuk setiap jurusan. Pengajuan yang sudah berjalan tetap memakai mode saat pertama kali dikirim.",
                        "Set approval workflow per major. In-flight requests retain the mode captured when submitted."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val majorEntries = remember(majors, procModesByMajor, lang) {
                    if (majors.isNotEmpty()) {
                        majors.mapNotNull { major ->
                            val key = major.code.trim().uppercase().ifBlank { major.id.trim() }
                            if (key.isBlank()) null
                            else key to "${major.code.ifBlank { key }} — ${major.name.ifBlank { key }}"
                        }
                    } else {
                        listOf("DEFAULT" to SimlabStrings.pick(lang, "Default Semua Jurusan", "Default All Majors"))
                    }
                }

                majorEntries.forEachIndexed { idx, (majorKey, majorTitle) ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    val selectedMode = procModesByMajor[majorKey]
                        ?: operationalPolicy.resolveProcurementApprovalMode(majorCode = majorKey)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = majorTitle,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            ProcurementApprovalMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = selectedMode == mode,
                                    onClick = {
                                        procModesByMajor = procModesByMajor.toMutableMap().apply {
                                            put(majorKey, mode)
                                        }
                                    },
                                    label = { Text(mode.shortLabelFor(lang), fontSize = 11.5.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = primary,
                                        selectedLabelColor = onPrimary
                                    ),
                                    modifier = Modifier.testTag("chip_proc_mode_${majorKey.lowercase()}_${mode.code.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = when (selectedMode) {
                                ProcurementApprovalMode.REQUIRED_BOTH -> localizedText(
                                    "Kepala Lab & Kaprog wajib setuju -> Creator Web menyaring.",
                                    "Both Lab Head & Program Head must approve -> Creator Web screens."
                                )
                                ProcurementApprovalMode.EITHER_ONE -> localizedText(
                                    "Salah satu cukup untuk Disetujui; penolakan tetap menang jika ada yang menolak.",
                                    "Either approval reaches Approved; any rejection immediately rejects."
                                )
                                ProcurementApprovalMode.NONE -> localizedText(
                                    "Langsung berstatus final/selesai saat diajukan tanpa approval & tanpa penyaringan Creator.",
                                    "Immediately finalizes on submit without approval or Creator screening."
                                )
                            },
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = localizedText(
                                "Auto-Lolos Penyaringan Creator 24 Jam",
                                "Auto-Pass Creator Screening After 24h"
                            ),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Cron harian server mengubah pengajuan Disetujui (>24 jam tanpa screening Creator Web) menjadi Tersaring dan mencatatnya di Audit Trail.",
                                "Daily server cron promotes Approved requests (>24h without Creator screening) to Screened and writes a system Audit Trail entry."
                            ),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoPassProc24h,
                        onCheckedChange = { autoPassProc24h = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_policy_proc_auto_24h")
                    )
                }
            }

            SchoolCalendarSyncCard(
                basePolicy = operationalPolicy,
                syncConfig = calendarSyncConfig,
                overrides = specialDayOverrides,
                legacyHolidays = holidays,
                onSyncConfigChange = { calendarSyncConfig = it },
                onOverridesChange = { specialDayOverrides = it },
                onLegacyHolidaysChange = { holidays = it },
                holidayCacheByYear = holidayCacheByYear,
                isSyncingApi = isSyncingHolidayApi,
                apiSyncMessage = holidayApiSyncMessage,
                canForceRefreshApi = isPermanentCreator && holidayCacheRepository != null,
                onRefreshApiClick = { targetYear ->
                    val repo = holidayCacheRepository ?: return@SchoolCalendarSyncCard
                    val resolvedUrl = com.example.data.repository.governance.PushDispatcherConfig.resolveWithBuildDefault(backendBaseUrl)
                    coroutineScope.launch {
                        isSyncingHolidayApi = true
                        holidayApiSyncMessage = ""
                        repo.syncYearFromServer(
                            backendBaseUrl = resolvedUrl,
                            year = targetYear,
                            forceRefresh = true
                        ).onSuccess { doc ->
                            holidayApiSyncMessage = when {
                                doc.cacheStatus == "stale_fallback" ->
                                    "API sedang tidak tersedia; menampilkan cache lama ${doc.providerDisplayLabel} (${doc.holidays.size} tanggal)."
                                doc.warning.isNotBlank() ->
                                    "Berhasil disinkronkan via fallback ${doc.providerDisplayLabel} (${doc.holidays.size} tanggal)."
                                else ->
                                    "Berhasil disinkronkan dari ${doc.providerDisplayLabel} (${doc.holidays.size} tanggal)."
                            }
                            Toast.makeText(context, holidayApiSyncMessage, Toast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                            holidayApiSyncMessage = err.message ?: "Gagal menyinkronkan kalender libur."
                            Toast.makeText(context, holidayApiSyncMessage, Toast.LENGTH_LONG).show()
                        }
                        isSyncingHolidayApi = false
                    }
                }
            )

            Button(
                onClick = {
                    haptic(HapticFeedbackType.LongPress)
                    val maxDays = (maxLoanDaysText.toIntOrNull() ?: 7).coerceIn(1, 30)
                    val minStock = (minStockText.toIntOrNull() ?: 5).coerceIn(0, 500)
                    val nextPolicy = operationalPolicy.copy(
                        maxLoanDurationDays = maxDays,
                        requireApprovalForLoans = requireApproval,
                        autoApproveSameDayLoans = autoApproveSameDay,
                        defaultConsumableMinStock = minStock,
                        holidays = holidays,
                        calendarSyncConfig = calendarSyncConfig,
                        specialDayOverrides = specialDayOverrides,
                        procurementApprovalModesByMajor = procModesByMajor,
                        autoPassProcurementAfter24h = autoPassProc24h,
                        updatedByName = currentUserProfile?.name.orEmpty()
                    )
                    coroutineScope.launch {
                        isSaving = true
                        val res = systemPoliciesRepository.updateOperationalPolicy(
                            policy = nextPolicy,
                            actorId = currentUserProfile?.id.orEmpty(),
                            actorName = currentUserProfile?.name?.ifBlank { currentUserProfile.email }.orEmpty(),
                            context = context
                        )
                        isSaving = false
                        res.onSuccess { saved ->
                            val modesSummary = saved.procurementApprovalModesByMajor.entries
                                .joinToString(", ") { "${it.key}=${it.value.code}" }
                                .ifBlank { "DEFAULT=REQUIRED_BOTH" }
                            auditRepository.logActivity(
                                actorId = currentUserProfile?.id.orEmpty(),
                                actorName = currentUserProfile?.name?.ifBlank { "Creator Web" }.orEmpty(),
                                actorRole = currentUserProfile?.role.orEmpty(),
                                action = "UPDATE_OPERATIONAL_POLICY",
                                entityType = "SYSTEM_CONFIG",
                                entityId = "operational_policy",
                                labId = "GLOBAL",
                                details = "Memperbarui kebijakan pinjam maks ${saved.maxLoanDurationDays} hari, min BHP ${saved.defaultConsumableMinStock}, ${saved.holidays.size} libur lama, ${saved.specialDayOverrides.size} override kalender (Muh=${saved.calendarSyncConfig.syncMuhammadiyahCalendar}), mode pengajuan($modesSummary), Auto24h=${saved.autoPassProcurementAfter24h}"
                            )
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Kebijakan operasional disimpan!", "Operational policy saved!"),
                                Toast.LENGTH_SHORT
                            ).show()
                        }.onFailure { err ->
                            Toast.makeText(
                                context,
                                SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan kebijakan.", "Failed to save policy."),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_save_operational_policy")
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = onPrimary, strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(SimlabStrings.save(lang), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showKbmExclusionDialog && kbmExclusionRepository != null) {
        KbmExclusionManagementDialog(
            userProfile = currentUserProfile,
            scopedLabs = scopedLabs,
            majors = majors,
            exclusions = kbmExclusions,
            kbmExclusionRepository = kbmExclusionRepository,
            auditRepository = auditRepository,
            onDismiss = { showKbmExclusionDialog = false }
        )
    }
}
