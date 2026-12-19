package com.example.ui.screens.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.domain.shared.AcademicSemesterCalendar
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SchoolLogoImage
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.encodeSchoolLogoFromUri
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.semesterLabelFor
import com.example.ui.theme.timezoneLabelFor
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemGeneralInfoScreen(
    currentUserProfile: UserProfile?,
    generalInfo: SystemGeneralInfo,
    systemConfigRepository: SystemConfigRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "Akses ditolak. Menu Informasi Umum hanya tersedia untuk Creator Web Permanen.",
                    "Access denied. General Info menu is only available to Permanent Creator Web."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        return
    }

    val cachedLogo = remember { systemConfigRepository.getCachedSchoolLogoBase64(context) }
    val schoolLogoBase64 by systemConfigRepository
        .observeSchoolLogoBase64(context)
        .collectAsStateWithLifecycle(initialValue = cachedLogo)

    var pendingLogoBase64 by remember { mutableStateOf<String?>(null) }
    var isProcessingLogo by remember { mutableStateOf(false) }
    var showResetLogoConfirm by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isProcessingLogo = true
                val encodedResult = encodeSchoolLogoFromUri(context, uri)
                isProcessingLogo = false
                encodedResult
                    .onSuccess { encoded ->
                        pendingLogoBase64 = encoded
                    }
                    .onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal memproses file logo.", "Failed to process logo file."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }
    }

    var schoolName by remember { mutableStateOf(generalInfo.schoolName) }
    var appTitle by remember { mutableStateOf(generalInfo.appTitle) }
    var npsn by remember { mutableStateOf(generalInfo.npsn) }
    var principalName by remember { mutableStateOf(generalInfo.principalName) }
    var schoolAddress by remember { mutableStateOf(generalInfo.schoolAddress) }
    var city by remember { mutableStateOf(generalInfo.city) }
    var schoolPhone by remember { mutableStateOf(generalInfo.schoolPhone) }
    var schoolEmail by remember { mutableStateOf(generalInfo.schoolEmail) }
    var academicYear by remember { mutableStateOf(generalInfo.academicYear) }
    var semester by remember { mutableStateOf(generalInfo.semester) }
    var semesterMode by remember { mutableStateOf(AcademicSemesterCalendar.normalizeMode(generalInfo.semesterMode)) }
    var timeZoneId by remember { mutableStateOf(generalInfo.timeZoneId) }
    var isSaving by remember { mutableStateOf(false) }

    val autoResolved = remember(timeZoneId) {
        AcademicSemesterCalendar.resolveNow(timeZoneId = timeZoneId)
    }
    val isAutoSemester = semesterMode == AcademicSemesterCalendar.MODE_AUTO
    val displayedAcademicYear = if (isAutoSemester) autoResolved.academicYear else academicYear
    val displayedSemester = if (isAutoSemester) autoResolved.semester else semester

    LaunchedEffect(generalInfo) {
        if (!isSaving) {
            schoolName = generalInfo.schoolName
            appTitle = generalInfo.appTitle
            npsn = generalInfo.npsn
            principalName = generalInfo.principalName
            schoolAddress = generalInfo.schoolAddress
            city = generalInfo.city
            schoolPhone = generalInfo.schoolPhone
            schoolEmail = generalInfo.schoolEmail
            academicYear = generalInfo.academicYear
            semester = generalInfo.semester
            semesterMode = AcademicSemesterCalendar.normalizeMode(generalInfo.semesterMode)
            timeZoneId = generalInfo.timeZoneId
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = SimlabStrings.pick(lang, "Informasi Umum", "General Info"),
            subtitle = SimlabStrings.pick(
                lang,
                "Logo, identitas sekolah, tahun ajaran & zona waktu",
                "School logo, identity, academic year & time zone"
            ),
            leadingIcon = Icons.Default.Domain,
            trailingContent = {
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
        )

        // Section 1: School Logo & Branding
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = localizedText("Logo Sekolah & Branding", "School Logo & Branding"),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    SimlabStatusBadge(
                        text = if (schoolLogoBase64.isNotBlank()) localizedText("Logo Kustom", "Custom Logo") else localizedText("Default Sistem", "System Default"),
                        variant = if (schoolLogoBase64.isNotBlank()) BadgeVariant.SUCCESS else BadgeVariant.INFO
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(primary.copy(alpha = 0.12f))
                            .border(1.5.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        SchoolLogoImage(
                            logoBase64 = schoolLogoBase64,
                            contentDescription = localizedText("Preview Logo Sekolah", "School Logo Preview"),
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = schoolName.ifBlank { generalInfo.schoolName },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${appTitle.ifBlank { generalInfo.appTitle }} • T.A. $displayedAcademicYear ($displayedSemester) • ${generalInfo.shortZoneTag}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            logoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isProcessingLogo,
                        colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_upload_school_logo")
                    ) {
                        if (isProcessingLogo) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(localizedText("Ubah Logo", "Change Logo"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (schoolLogoBase64.isNotBlank()) {
                        OutlinedButton(
                            onClick = { showResetLogoConfirm = true },
                            enabled = !isProcessingLogo,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_reset_school_logo")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Section 2: School Identity
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.School, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    SimlabStrings.pick(lang, "Identitas Sekolah & Aplikasi", "School & App Identity"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            OutlinedTextField(
                value = schoolName,
                onValueChange = { schoolName = it },
                label = { Text(SimlabStrings.pick(lang, "Nama Sekolah *", "School Name *")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_school_name")
            )
            OutlinedTextField(
                value = appTitle,
                onValueChange = { appTitle = it },
                label = { Text(SimlabStrings.pick(lang, "Nama Singkat Aplikasi", "Short App Title")) },
                placeholder = { Text("SIMLAB") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_app_title")
            )
            OutlinedTextField(
                value = npsn,
                onValueChange = { npsn = it },
                label = { Text(SimlabStrings.pick(lang, "NPSN", "School ID (NPSN)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_npsn")
            )
            OutlinedTextField(
                value = principalName,
                onValueChange = { principalName = it },
                label = { Text(SimlabStrings.pick(lang, "Nama Kepala Sekolah", "Principal Name")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_principal")
            )
            OutlinedTextField(
                value = schoolAddress,
                onValueChange = { schoolAddress = it },
                label = { Text(SimlabStrings.pick(lang, "Alamat Sekolah", "School Address")) },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_address")
            )
            OutlinedTextField(
                value = city,
                onValueChange = { city = it },
                label = { Text(SimlabStrings.pick(lang, "Kota / Kabupaten", "City / Regency")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_city")
            )
            OutlinedTextField(
                value = schoolPhone,
                onValueChange = { schoolPhone = it },
                label = { Text(SimlabStrings.pick(lang, "Telepon Sekolah", "School Phone")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_phone")
            )
            OutlinedTextField(
                value = schoolEmail,
                onValueChange = { schoolEmail = it },
                label = { Text(SimlabStrings.pick(lang, "Email Resmi Sekolah", "Official School Email")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_gen_email")
            )
        }

        // Section 2: Academic Period & System Timezone
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    SimlabStrings.pick(lang, "Periode Akademik & Zona Waktu", "Academic Period & Time Zone"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                SimlabStrings.pick(lang, "Mode Sinkronisasi Semester", "Semester Sync Mode"),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = isAutoSemester,
                    onClick = { semesterMode = AcademicSemesterCalendar.MODE_AUTO },
                    label = {
                        Text(
                            SimlabStrings.pick(lang, "Otomatis (Kalender SMK)", "Auto (School Calendar)"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = primary,
                        selectedLabelColor = onPrimary
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("chip_semester_mode_auto")
                )
                FilterChip(
                    selected = !isAutoSemester,
                    onClick = {
                        if (isAutoSemester) {
                            academicYear = autoResolved.academicYear
                            semester = autoResolved.semester
                        }
                        semesterMode = AcademicSemesterCalendar.MODE_MANUAL
                    },
                    label = {
                        Text(
                            SimlabStrings.pick(lang, "Manual", "Manual"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = primary,
                        selectedLabelColor = onPrimary
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("chip_semester_mode_manual")
                )
            }

            if (isAutoSemester) {
                val isEnglish = lang == com.example.data.repository.shared.AppLanguage.ENGLISH
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(primary.copy(alpha = 0.08f))
                        .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Aktif Otomatis: ${autoResolved.formattedPeriod(false)}",
                            "Auto Active: ${autoResolved.formattedPeriod(true)}"
                        ),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Rentang: ${AcademicSemesterCalendar.formatIsoDateIndonesian(autoResolved.startIso, false)} – ${AcademicSemesterCalendar.formatIsoDateIndonesian(autoResolved.endIso, false)} • Pergantian berikutnya: ${AcademicSemesterCalendar.formatIsoDateIndonesian(autoResolved.nextTransitionIso, false)} (${autoResolved.nextSemester} ${autoResolved.nextAcademicYear})",
                            "Range: ${AcademicSemesterCalendar.formatIsoDateIndonesian(autoResolved.startIso, isEnglish)} – ${AcademicSemesterCalendar.formatIsoDateIndonesian(autoResolved.endIso, isEnglish)} • Next switch: ${AcademicSemesterCalendar.formatIsoDateIndonesian(autoResolved.nextTransitionIso, isEnglish)} (${autoResolved.nextSemester} ${autoResolved.nextAcademicYear})"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 16.sp
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Kalender SMK Muhammadiyah 2 Cileungsi: Ganjil 15 Jul–31 Des, Genap 1 Jan–30 Jun.",
                            "SMK Muhammadiyah 2 Cileungsi calendar: Odd 15 Jul–31 Dec, Even 1 Jan–30 Jun."
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                OutlinedTextField(
                    value = academicYear,
                    onValueChange = { academicYear = it },
                    label = { Text(SimlabStrings.pick(lang, "Tahun Ajaran (Manual)", "Academic Year (Manual)")) },
                    placeholder = { Text("2026/2027") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_gen_academic_year")
                )

                Text(
                    SimlabStrings.pick(lang, "Semester Aktif (Manual)", "Active Semester (Manual)"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SystemGeneralInfo.SUPPORTED_SEMESTERS.forEach { sem ->
                        FilterChip(
                            selected = semester == sem,
                            onClick = { semester = sem },
                            label = { Text(semesterLabelFor(sem, lang), fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = primary,
                                selectedLabelColor = onPrimary
                            ),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("chip_semester_${sem.lowercase()}")
                        )
                    }
                }
            }

            Text(
                SimlabStrings.pick(lang, "Zona Waktu Sistem", "System Time Zone"),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SystemGeneralInfo.SUPPORTED_TIMEZONES.forEach { (tzId, label) ->
                val selected = timeZoneId == tzId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.background)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable { timeZoneId = tzId }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("tz_option_${tzId.replace("/", "_")}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = timezoneLabelFor(tzId, label, lang),
                        fontSize = 12.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    if (selected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = SimlabStrings.pick(lang, "Dipilih", "Selected"),
                            tint = primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        Button(
            onClick = {
                val payload = SystemGeneralInfo(
                    schoolName = schoolName,
                    appTitle = appTitle,
                    npsn = npsn,
                    schoolAddress = schoolAddress,
                    city = city,
                    schoolPhone = schoolPhone,
                    schoolEmail = schoolEmail,
                    principalName = principalName,
                    academicYear = if (isAutoSemester) autoResolved.academicYear else academicYear.trim(),
                    semester = if (isAutoSemester) autoResolved.semester else semester,
                    semesterMode = semesterMode,
                    timeZoneId = timeZoneId,
                    updatedByName = currentUserProfile.name.ifBlank { currentUserProfile.email }
                )
                coroutineScope.launch {
                    isSaving = true
                    val res = systemConfigRepository.updateGeneralInfo(
                        info = payload,
                        actorId = currentUserProfile.id,
                        actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                        context = context
                    )
                    isSaving = false
                    res.onSuccess { saved ->
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = "UPDATE_GENERAL_INFO",
                            entityType = "SYSTEM_CONFIG",
                            entityId = "general_info",
                            labId = "GLOBAL",
                            details = "Memperbarui informasi umum (${saved.schoolName}, ${saved.academicYear} ${saved.semester}, ${saved.shortZoneTag})"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Informasi umum sistem berhasil disimpan!", "System general info saved!"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(
                                err.message,
                                lang,
                                "Gagal menyimpan informasi umum.",
                                "Failed to save general info."
                            ),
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
                .heightIn(min = 50.dp)
                .testTag("btn_save_general_info")
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = onPrimary, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    SimlabStrings.pick(lang, "Simpan Informasi Umum", "Save General Info"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    pendingLogoBase64?.let { newBase64 ->
        val previewBitmap = rememberAsyncBase64ImageBitmap(newBase64)
        AlertDialog(
            onDismissRequest = { if (!isProcessingLogo) pendingLogoBase64 = null },
            title = { Text(localizedText("Simpan Logo Baru?", "Save New Logo?"), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (previewBitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(primary.copy(alpha = 0.1f))
                                .border(1.5.dp, primary, RoundedCornerShape(20.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewBitmap,
                                contentDescription = localizedText("Preview Logo Baru", "New Logo Preview"),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    Text(
                        text = localizedText(
                            "Logo baru akan langsung diterapkan ke seluruh perangkat.",
                            "The new logo will be applied immediately across all devices."
                        ),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            isProcessingLogo = true
                            val res = systemConfigRepository.updateSchoolLogo(
                                logoBase64 = newBase64,
                                actorId = currentUserProfile.id,
                                actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                                context = context
                            )
                            isProcessingLogo = false
                            if (res.isSuccess) {
                                auditRepository.logActivity(
                                    actorId = currentUserProfile.id,
                                    actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                                    actorRole = currentUserProfile.role,
                                    action = "UPDATE_SCHOOL_LOGO",
                                    entityType = "SYSTEM_CONFIG",
                                    entityId = "branding",
                                    labId = "GLOBAL",
                                    details = "Memperbarui logo resmi sekolah pada informasi umum"
                                )
                                pendingLogoBase64 = null
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Logo sekolah tersimpan.", "School logo saved."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menyimpan logo.", "Failed to save logo."),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isProcessingLogo,
                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                    modifier = Modifier.testTag("btn_confirm_save_logo")
                ) {
                    Text(if (isProcessingLogo) SimlabStrings.saving(lang) else localizedText("Simpan Logo", "Save Logo"))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingLogoBase64 = null },
                    enabled = !isProcessingLogo
                ) {
                    Text(SimlabStrings.cancel(lang))
                }
            }
        )
    }

    if (showResetLogoConfirm) {
        SimlabConfirmDialog(
            title = localizedText("Reset Logo Sekolah?", "Reset School Logo?"),
            message = localizedText(
                "Kembalikan logo sekolah ke ikon bawaan sistem?",
                "Restore school logo to the system default icon?"
            ),
            confirmText = localizedText("Reset Default", "Reset Default"),
            dismissText = SimlabStrings.cancel(lang),
            icon = Icons.Default.RestartAlt,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_reset_logo",
            onDismiss = { showResetLogoConfirm = false },
            onConfirm = {
                showResetLogoConfirm = false
                coroutineScope.launch {
                    isProcessingLogo = true
                    val res = systemConfigRepository.resetSchoolLogo(
                        actorId = currentUserProfile.id,
                        actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                        context = context
                    )
                    isProcessingLogo = false
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = "RESET_SCHOOL_LOGO",
                            entityType = "SYSTEM_CONFIG",
                            entityId = "branding",
                            labId = "GLOBAL",
                            details = "Mengembalikan logo sekolah ke ikon bawaan sistem"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Logo dikembalikan ke default.", "Logo restored to default."),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal mereset logo.", "Failed to reset logo."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }
}
