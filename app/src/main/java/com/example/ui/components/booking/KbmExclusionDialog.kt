package com.example.ui.components.booking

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText
import com.example.util.ScheduleTimeUtils
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.shared.PickerTriggerField

fun canManageKbmExclusions(user: UserProfile?): Boolean {
    if (user == null || user.banned || !user.isActiveApproved) return false
    return user.isPermanentCreatorWeb ||
        user.userRole == UserRole.KEPALA_LAB_TIK ||
        user.userRole == UserRole.STAF_LAB
}

fun canModifyKbmExclusionRule(user: UserProfile?, rule: KbmExclusion): Boolean {
    if (!canManageKbmExclusions(user)) return false
    if (user?.isPermanentCreatorWeb == true) return true
    if (rule.resolvedScopeType() == KbmExclusion.SCOPE_SCHOOL) {
        return user?.userRole == UserRole.KEPALA_LAB_TIK || rule.createdBy == user?.id
    }
    if (rule.resolvedScopeType() == KbmExclusion.SCOPE_MAJOR) {
        val assignedMajor = user?.assignedMajorId?.trim().orEmpty()
        return assignedMajor.isBlank() || assignedMajor.equals(rule.majorId, ignoreCase = true)
    }
    return user?.hasLabScope(rule.labId) == true
}

@Composable
fun formatKbmExclusionScopeLabel(rule: KbmExclusion): String {
    return when (rule.resolvedScopeType()) {
        KbmExclusion.SCOPE_SCHOOL -> localizedText("Seluruh Sekolah", "Entire School")
        KbmExclusion.SCOPE_MAJOR -> localizedText(
            "Jurusan ${rule.majorCode.ifBlank { rule.majorId }}",
            "Major ${rule.majorCode.ifBlank { rule.majorId }}"
        )
        else -> rule.labName.ifBlank { rule.labId }
    }
}

@Composable
fun ActiveKbmExclusionBanner(
    exclusions: List<KbmExclusion>,
    onManageClick: (() -> Unit)? = null,
    manageLabel: String? = null,
    modifier: Modifier = Modifier
) {
    if (exclusions.isEmpty()) return
    val first = exclusions.first()
    val extraCount = exclusions.size - 1
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StatusAmberBg)
            .border(1.dp, StatusAmberText.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 9.dp)
            .testTag("banner_active_tanpa_kbm"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Default.EventBusy,
            contentDescription = null,
            tint = StatusAmberText,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = localizedText(
                    "Status Tanpa KBM Aktif: ${first.title}" + if (extraCount > 0) " (+$extraCount lainnya)" else "",
                    "No-KBM Period Active: ${first.title}" + if (extraCount > 0) " (+$extraCount more)" else ""
                ),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = StatusAmberText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = localizedText(
                    "${first.startDateIso} s.d. ${first.endDateIso} • ${formatKbmExclusionScopeLabel(first)} • KBM Tetap disembunyikan di Jadwal & Laporan tanpa menghapus master.",
                    "${first.startDateIso} to ${first.endDateIso} • ${formatKbmExclusionScopeLabel(first)} • Fixed KBM classes hidden from Schedules & Reports without deleting master."
                ),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (onManageClick != null) {
            Text(
                text = manageLabel ?: localizedText("Kebijakan Lab", "Lab Policy"),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = StatusAmberText,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onManageClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("btn_banner_open_tanpa_kbm_policy")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KbmExclusionManagementDialog(
    userProfile: UserProfile?,
    scopedLabs: List<Lab>,
    majors: List<SchoolMajor> = emptyList(),
    exclusions: List<KbmExclusion>,
    kbmExclusionRepository: KbmExclusionRepository,
    auditRepository: AuditRepository,
    defaultDateIso: String = ScheduleTimeUtils.todayIsoDate(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    val isCreator = userProfile?.isPermanentCreatorWeb == true

    val availableMajors = remember(majors, scopedLabs, userProfile, isCreator) {
        val base = if (majors.isNotEmpty()) {
            majors.map { it.id to (it.code.ifBlank { it.name }) }
        } else {
            scopedLabs
                .map { it.effectiveMajorId() to it.effectiveMajorCode() }
                .filter { (id, _) -> id.isNotBlank() && id != Lab.SHARED_MAJOR_ID }
                .distinctBy { it.first }
        }
        val assigned = userProfile?.assignedMajorId?.trim().orEmpty()
        if (isCreator || assigned.isBlank()) base else base.filter { it.first.equals(assigned, ignoreCase = true) }
    }

    var showCreateForm by remember { mutableStateOf(exclusions.isEmpty()) }
    var title by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var selectedScope by remember { mutableStateOf(KbmExclusion.SCOPE_SCHOOL) }
    var selectedMajorId by remember(availableMajors) {
        mutableStateOf(availableMajors.firstOrNull()?.first.orEmpty())
    }
    var majorDropdownExpanded by remember { mutableStateOf(false) }
    var selectedLabId by remember(scopedLabs) {
        mutableStateOf(scopedLabs.firstOrNull()?.code.orEmpty())
    }
    var labDropdownExpanded by remember { mutableStateOf(false) }
    var startDateIso by remember(defaultDateIso) { mutableStateOf(defaultDateIso) }
    var endDateIso by remember(defaultDateIso) { mutableStateOf(defaultDateIso) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedMajorDisplay = availableMajors
        .firstOrNull { it.first.equals(selectedMajorId, ignoreCase = true) }
        ?.second
        ?: userProfile?.assignedMajorCode?.takeIf { it.isNotBlank() }
        ?: localizedText("Pilih Jurusan", "Select Major")

    val selectedLabDisplay = scopedLabs
        .firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }
        ?.let { "${it.name} (${it.code})" }
        ?: localizedText("Pilih Ruang Lab", "Select Lab Room")

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .testTag("dialog_kbm_exclusion_manager"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.EventBusy, contentDescription = null, tint = StatusAmberText)
                Text(
                    text = localizedText("Periode Tanpa KBM", "No-KBM Date Ranges"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = localizedText(
                        "Tandai hari masuk tanpa kegiatan KBM (mis. bagi rapor, classmeeting, atau acara sekolah) agar KBM Tetap tidak tampil di Jadwal maupun tercatat di Laporan Semester tanpa menghapus data master.",
                        "Mark open-school dates without regular classes (e.g., report card day, school events) so fixed KBM sessions are hidden from Schedules & Semester Reports without deleting master KBM."
                    ),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!showCreateForm) {
                    OutlinedButton(
                        onClick = { showCreateForm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_show_add_tanpa_kbm")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = localizedText("Tambah Rentang Tanggal Tanpa KBM", "Add No-KBM Date Range"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = localizedText("Buat Aturan Tanpa KBM", "Create No-KBM Rule"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = TealDark
                        )

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it; errorMsg = null },
                            label = { Text(localizedText("Nama Kegiatan / Kondisi *", "Activity / Reason Title *")) },
                            placeholder = { Text(localizedText("mis. Pembagian Rapor Semester Ganjil", "e.g. Report Card Day")) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_tanpa_kbm_title")
                        )

                        OutlinedTextField(
                            value = reason,
                            onValueChange = { reason = it },
                            label = { Text(localizedText("Keterangan Tambahan (Opsional)", "Additional Notes (Optional)")) },
                            placeholder = { Text(localizedText("mis. Tidak ada KBM di lab terkait", "e.g. No regular classes in lab rooms")) },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Text(
                            text = localizedText("Cakupan Pemberlakuan", "Target Scope"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ConditionFilterChip(
                                label = localizedText("Seluruh Sekolah", "Entire School"),
                                isSelected = selectedScope == KbmExclusion.SCOPE_SCHOOL,
                                onClick = { selectedScope = KbmExclusion.SCOPE_SCHOOL; errorMsg = null }
                            )
                            if (availableMajors.isNotEmpty()) {
                                ConditionFilterChip(
                                    label = localizedText("Per Jurusan", "By Major"),
                                    isSelected = selectedScope == KbmExclusion.SCOPE_MAJOR,
                                    onClick = { selectedScope = KbmExclusion.SCOPE_MAJOR; errorMsg = null }
                                )
                            }
                            if (scopedLabs.isNotEmpty()) {
                                ConditionFilterChip(
                                    label = localizedText("Per Ruang Lab", "By Lab Room"),
                                    isSelected = selectedScope == KbmExclusion.SCOPE_LAB,
                                    onClick = { selectedScope = KbmExclusion.SCOPE_LAB; errorMsg = null }
                                )
                            }
                        }

                        if (selectedScope == KbmExclusion.SCOPE_MAJOR) {
                            ExposedDropdownMenuBox(
                                expanded = majorDropdownExpanded,
                                onExpandedChange = { majorDropdownExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedMajorDisplay,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(localizedText("Pilih Jurusan", "Select Major")) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = majorDropdownExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .testTag("dropdown_tanpa_kbm_major")
                                )
                                ExposedDropdownMenu(
                                    expanded = majorDropdownExpanded,
                                    onDismissRequest = { majorDropdownExpanded = false }
                                ) {
                                    availableMajors.forEach { (id, codeLabel) ->
                                        DropdownMenuItem(
                                            text = { Text(codeLabel) },
                                            onClick = {
                                                majorDropdownExpanded = false
                                                selectedMajorId = id
                                            }
                                        )
                                    }
                                }
                            }
                        } else if (selectedScope == KbmExclusion.SCOPE_LAB) {
                            ExposedDropdownMenuBox(
                                expanded = labDropdownExpanded,
                                onExpandedChange = { labDropdownExpanded = it }
                            ) {
                                OutlinedTextField(
                                    value = selectedLabDisplay,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(localizedText("Cakupan Ruang Lab", "Lab Room Scope")) },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = labDropdownExpanded) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                        .testTag("dropdown_tanpa_kbm_lab")
                                )
                                ExposedDropdownMenu(
                                    expanded = labDropdownExpanded,
                                    onDismissRequest = { labDropdownExpanded = false }
                                ) {
                                    scopedLabs.forEach { lab ->
                                        DropdownMenuItem(
                                            text = { Text("${lab.name} (${lab.code})") },
                                            onClick = {
                                                labDropdownExpanded = false
                                                selectedLabId = lab.code
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PickerTriggerField(
                                label = localizedText("Mulai Tanggal", "Start Date"),
                                valueText = ScheduleTimeUtils.formatIndonesianDate(startDateIso),
                                icon = Icons.Default.DateRange,
                                onClick = { showStartPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_tanpa_kbm_start_date")
                            )
                            PickerTriggerField(
                                label = localizedText("Sampai Tanggal", "End Date"),
                                valueText = ScheduleTimeUtils.formatIndonesianDate(endDateIso),
                                icon = Icons.Default.DateRange,
                                onClick = { showEndPicker = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("btn_tanpa_kbm_end_date")
                            )
                        }

                        if (errorMsg != null) {
                            Text(
                                text = errorMsg.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (exclusions.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { showCreateForm = false; errorMsg = null },
                                    enabled = !isSaving,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text(SimlabStrings.cancel(lang))
                                }
                            }
                            Button(
                                enabled = !isSaving,
                                onClick = {
                                    val cleanTitle = title.trim()
                                    if (cleanTitle.isBlank()) {
                                        errorMsg = SimlabStrings.pick(lang, "Judul kegiatan Tanpa KBM wajib diisi.", "No-KBM title is required.")
                                        return@Button
                                    }
                                    if (endDateIso < startDateIso) {
                                        errorMsg = SimlabStrings.pick(lang, "Tanggal selesai harus sama atau lebih besar dari tanggal mulai.", "End date must be on or after start date.")
                                        return@Button
                                    }
                                    val actor = userProfile
                                    val chosenMajorPair = availableMajors.firstOrNull { it.first.equals(selectedMajorId, ignoreCase = true) }
                                    val targetLab = scopedLabs.firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }

                                    if (selectedScope == KbmExclusion.SCOPE_MAJOR && chosenMajorPair == null) {
                                        errorMsg = SimlabStrings.pick(lang, "Pilih jurusan terlebih dahulu.", "Select a major first.")
                                        return@Button
                                    }
                                    if (selectedScope == KbmExclusion.SCOPE_LAB && targetLab == null) {
                                        errorMsg = SimlabStrings.pick(lang, "Pilih ruang lab terlebih dahulu.", "Select a lab room first.")
                                        return@Button
                                    }

                                    val exclusionPayload = when (selectedScope) {
                                        KbmExclusion.SCOPE_SCHOOL -> KbmExclusion(
                                            title = cleanTitle,
                                            reason = reason.trim(),
                                            scopeType = KbmExclusion.SCOPE_SCHOOL,
                                            labId = "ALL",
                                            labName = "Seluruh Sekolah",
                                            majorId = Lab.SHARED_MAJOR_ID,
                                            majorCode = Lab.SHARED_MAJOR_CODE,
                                            startDateIso = startDateIso,
                                            endDateIso = endDateIso,
                                            isActive = true,
                                            createdBy = actor?.id.orEmpty(),
                                            createdByName = actor?.name?.ifBlank { actor.email }.orEmpty(),
                                            createdRole = actor?.role.orEmpty()
                                        )
                                        KbmExclusion.SCOPE_MAJOR -> {
                                            val majorObj = majors.firstOrNull { it.id.equals(chosenMajorPair!!.first, ignoreCase = true) }
                                            val mCode = majorObj?.code?.ifBlank { chosenMajorPair!!.second } ?: chosenMajorPair!!.second
                                            KbmExclusion(
                                                title = cleanTitle,
                                                reason = reason.trim(),
                                                scopeType = KbmExclusion.SCOPE_MAJOR,
                                                labId = "ALL",
                                                labName = "Semua Lab Jurusan $mCode",
                                                majorId = chosenMajorPair!!.first,
                                                majorCode = mCode,
                                                startDateIso = startDateIso,
                                                endDateIso = endDateIso,
                                                isActive = true,
                                                createdBy = actor?.id.orEmpty(),
                                                createdByName = actor?.name?.ifBlank { actor.email }.orEmpty(),
                                                createdRole = actor?.role.orEmpty()
                                            )
                                        }
                                        else -> KbmExclusion(
                                            title = cleanTitle,
                                            reason = reason.trim(),
                                            scopeType = KbmExclusion.SCOPE_LAB,
                                            labId = targetLab!!.code,
                                            labName = targetLab.name,
                                            majorId = targetLab.effectiveMajorId(),
                                            majorCode = targetLab.effectiveMajorCode(),
                                            startDateIso = startDateIso,
                                            endDateIso = endDateIso,
                                            isActive = true,
                                            createdBy = actor?.id.orEmpty(),
                                            createdByName = actor?.name?.ifBlank { actor.email }.orEmpty(),
                                            createdRole = actor?.role.orEmpty()
                                        )
                                    }

                                    isSaving = true
                                    errorMsg = null
                                    scope.launch {
                                        val res = kbmExclusionRepository.saveExclusion(exclusionPayload)
                                        isSaving = false
                                        if (res.isSuccess) {
                                            auditRepository.logActivity(
                                                actorId = actor?.id.orEmpty(),
                                                actorName = actor?.name ?: "Pengelola Lab",
                                                actorRole = actor?.role ?: "staf_lab",
                                                action = "CREATE_TANPA_KBM_RULE",
                                                entityType = "KBM_EXCLUSION",
                                                entityId = res.getOrDefault(""),
                                                labId = exclusionPayload.labId,
                                                details = "Menambahkan periode Tanpa KBM '$cleanTitle' [$selectedScope] ($startDateIso s.d. $endDateIso)"
                                            )
                                            title = ""
                                            reason = ""
                                            showCreateForm = false
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.pick(lang, "Periode Tanpa KBM disimpan!", "No-KBM range saved!"),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            errorMsg = res.exceptionOrNull()?.message
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_save_tanpa_kbm")
                            ) {
                                Text(
                                    text = if (isSaving) SimlabStrings.pick(lang, "Menyimpan...", "Saving...")
                                    else SimlabStrings.save(lang),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (exclusions.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = localizedText("Daftar Periode Tanpa KBM (${exclusions.size})", "Saved No-KBM Ranges (${exclusions.size})"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    exclusions.forEach { rule ->
                        val canEditRule = canModifyKbmExclusionRule(userProfile, rule)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (rule.isActive) StatusAmberBg.copy(alpha = 0.65f)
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
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${rule.startDateIso} s.d. ${rule.endDateIso} • ${formatKbmExclusionScopeLabel(rule)}",
                                    fontSize = 10.5.sp,
                                    color = if (rule.isActive) StatusAmberText else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (rule.reason.isNotBlank()) {
                                    Text(
                                        text = rule.reason,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Switch(
                                checked = rule.isActive,
                                enabled = canEditRule,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        val res = kbmExclusionRepository.toggleActive(rule.id, checked)
                                        if (res.isFailure) {
                                            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Error", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                modifier = Modifier.testTag("switch_tanpa_kbm_${rule.id}")
                            )
                            if (canEditRule) {
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val res = kbmExclusionRepository.deleteExclusion(rule.id)
                                            if (res.isSuccess) {
                                                auditRepository.logActivity(
                                                    actorId = userProfile?.id.orEmpty(),
                                                    actorName = userProfile?.name ?: "Pengelola Lab",
                                                    actorRole = userProfile?.role ?: "staf_lab",
                                                    action = "DELETE_TANPA_KBM_RULE",
                                                    entityType = "KBM_EXCLUSION",
                                                    entityId = rule.id,
                                                    labId = rule.labId,
                                                    details = "Menghapus periode Tanpa KBM '${rule.title}' (${rule.startDateIso} s.d. ${rule.endDateIso})"
                                                )
                                            } else {
                                                Toast.makeText(context, res.exceptionOrNull()?.message ?: "Error", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    modifier = Modifier.size(40.dp).testTag("btn_delete_tanpa_kbm_${rule.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = localizedText("Hapus Tanpa KBM", "Delete No-KBM"),
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(SimlabStrings.close(lang), fontWeight = FontWeight.Bold)
            }
        }
    )

    if (showStartPicker) {
        MaterialCalendarDatePickerModal(startDateIso, { showStartPicker = false }) { chosenIso, _, _, _ ->
            startDateIso = chosenIso
            if (endDateIso < chosenIso) endDateIso = chosenIso
            errorMsg = null
            showStartPicker = false
        }
    }
    if (showEndPicker) {
        MaterialCalendarDatePickerModal(endDateIso, { showEndPicker = false }) { chosenIso, _, _, _ ->
            endDateIso = chosenIso
            errorMsg = null
            showEndPicker = false
        }
    }
}
