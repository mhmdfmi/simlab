package com.example.ui.screens.reporting

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.academic.LabRepository
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.governance.ReportTypeSignatoryConfig
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.access.UserRepository
import com.example.domain.reporting.ReportSignatoryLinker
import com.example.report.shared.ReportType
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.reporting.ReportUserPickerDialog
import com.example.ui.components.reporting.SignatoryDigitalSignaturesCard
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.encodeSchoolLogoFromUri
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SystemReportSignatoryScreen(
    currentUserProfile: UserProfile?,
    reportSignatory: SystemReportSignatory,
    systemPoliciesRepository: SystemPoliciesRepository,
    auditRepository: AuditRepository,
    majors: List<SchoolMajor> = emptyList(),
    labs: List<Lab> = emptyList(),
    labRepository: LabRepository? = null,
    userRepository: UserRepository? = null,
    reportSignatureRepository: ReportSignatureRepository? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val haptic = rememberAppHaptic()
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = localizedText(
                    "Akses ditolak. Pengaturan penandatangan & TTD digital hanya untuk Creator Web Permanen.",
                    "Access denied. Report signatory & digital signature settings are restricted to Permanent Creator Web."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    val allUsersFlow = remember(userRepository) {
        userRepository?.observeAllUsers() ?: flowOf(emptyList())
    }
    val allUsers by allUsersFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeUsers = remember(allUsers) { ReportSignatoryLinker.activeApprovedUsers(allUsers) }
    val activeLabs = remember(labs) {
        labs.filter { it.isActive }.ifEmpty { labs }.sortedBy { it.code }
    }

    var headUid by remember(reportSignatory.headOfLabUid) { mutableStateOf(reportSignatory.headOfLabUid) }
    var headName by remember(reportSignatory.headOfLabName) { mutableStateOf(reportSignatory.headOfLabName) }
    var headNip by remember(reportSignatory.headOfLabNip) { mutableStateOf(reportSignatory.headOfLabNip) }
    var headTitle by remember(reportSignatory.headOfLabTitle) { mutableStateOf(reportSignatory.headOfLabTitle) }
    var signCity by remember(reportSignatory.signLocationCity) { mutableStateOf(reportSignatory.signLocationCity) }
    var stampBase64 by remember(reportSignatory.stampImageBase64) { mutableStateOf(reportSignatory.stampImageBase64) }
    var includeInPdf by remember(reportSignatory.includeSignatoryInPdf) { mutableStateOf(reportSignatory.includeSignatoryInPdf) }
    var kaprogMap by remember(reportSignatory.kaprogSignatories) {
        mutableStateOf(reportSignatory.kaprogSignatories)
    }
    var perReportMap by remember(reportSignatory.perReportSignatories) {
        mutableStateOf(reportSignatory.perReportSignatories)
    }
    var selectedReportConfigType by remember { mutableStateOf(ReportType.MAINTENANCE) }
    var labDrafts by remember(activeLabs) {
        mutableStateOf(activeLabs.associateBy { it.code })
    }

    var showPickHeadDialog by remember { mutableStateOf(false) }
    var majorForKaprogPicker by remember { mutableStateOf<SchoolMajor?>(null) }
    var labForStaffPicker by remember { mutableStateOf<Lab?>(null) }
    var reportTypeForHeadPicker by remember { mutableStateOf<ReportType?>(null) }
    var reportTypeForKaprogPicker by remember { mutableStateOf<ReportType?>(null) }
    var isProcessingStamp by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    fun applyAutoLinks() {
        if (activeUsers.isEmpty()) return
        val draftSignatory = SystemReportSignatory(
            headOfLabName = headName,
            headOfLabNip = headNip,
            headOfLabTitle = headTitle,
            signLocationCity = signCity,
            stampImageBase64 = stampBase64,
            includeSignatoryInPdf = includeInPdf,
            headOfLabUid = headUid,
            kaprogSignatories = kaprogMap,
            perReportSignatories = perReportMap
        )
        val reconciledSig = ReportSignatoryLinker.reconcileSignatory(draftSignatory, majors, activeUsers)
        headUid = reconciledSig.headOfLabUid
        headName = reconciledSig.headOfLabName
        headNip = reconciledSig.headOfLabNip
        headTitle = reconciledSig.headOfLabTitle
        kaprogMap = reconciledSig.kaprogSignatories

        labDrafts = labDrafts.mapValues { (_, lab) ->
            ReportSignatoryLinker.reconcileLabManager(lab, activeUsers)
        }
    }

    LaunchedEffect(activeUsers, majors, activeLabs) {
        if (activeUsers.isNotEmpty()) {
            applyAutoLinks()
        }
    }

    val stampBitmap = rememberAsyncBase64ImageBitmap(stampBase64)

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val stampPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isProcessingStamp = true
                val encodedResult = encodeSchoolLogoFromUri(
                    context = context,
                    uri = uri,
                    maxDimensionPx = 420,
                    maxBase64Chars = SystemConfigRepository.MAX_LOGO_BASE64_CHARS
                )
                isProcessingStamp = false
                encodedResult
                    .onSuccess { encoded ->
                        stampBase64 = encoded
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gambar stempel siap disimpan.", "Stamp image ready to save."),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal memproses gambar stempel.", "Failed to process stamp image."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = localizedText("Penandatangan & TTD Digital", "Signatories & Digital Signatures"),
            subtitle = localizedText(
                "Tautan otomatis Pengelola Lab (Staf Lab), Kepala Lab, Kaprog per jurusan & unggah TTD digital",
                "Auto-linked Lab Staff managers, Head of Lab, Kaprog per major & digital signature uploads"
            ),
            leadingIcon = Icons.Default.Verified,
            trailingContent = {
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
        )

        if (activeUsers.isNotEmpty()) {
            OutlinedButton(
                onClick = {
                    applyAutoLinks()
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Semua slot penandatangan disinkronkan dengan akun aktif sesuai role.",
                            "All signatory slots synced with active role accounts."
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_auto_link_signatories")
            ) {
                Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = localizedText("Sinkronkan Otomatis Sesuai Role", "Auto-Link All by Role"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Card 1: Pengelola Lab (STAF_LAB) per Ruang Lab
        if (activeLabs.isNotEmpty()) {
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
                    text = localizedText("Pengelola Lab per Ruang (Peran Staf Lab)", "Lab Managers per Room (Lab Staff Role)"),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Wajib tertaut ke pengguna aktif dengan peran Staf Lab yang ditugaskan di masing-masing lab.",
                        "Must link to an active Lab Staff user assigned to each respective lab room."
                    ),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                activeLabs.forEachIndexed { idx, originalLab ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }
                    val draftLab = labDrafts[originalLab.code] ?: originalLab
                    val linkedStaff = activeUsers.firstOrNull {
                        it.id == draftLab.picUserId && it.userRole == com.example.data.model.access.UserRole.STAF_LAB
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${draftLab.code} • ${draftLab.name}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = primary,
                                modifier = Modifier.weight(1f)
                            )
                            SimlabStatusBadge(
                                text = if (linkedStaff != null) localizedText("Staf Lab Tertaut", "Staff Linked") else localizedText("Belum Tertaut", "Unlinked"),
                                variant = if (linkedStaff != null) BadgeVariant.SUCCESS else BadgeVariant.WARNING,
                                fontSize = 10.sp
                            )
                        }
                        if (linkedStaff != null) {
                            Text(
                                text = localizedText(
                                    "Akun tertaut: ${linkedStaff.name.ifBlank { linkedStaff.email }}",
                                    "Linked account: ${linkedStaff.name.ifBlank { linkedStaff.email }}"
                                ),
                                fontSize = 11.sp,
                                color = primary
                            )
                        }
                        OutlinedTextField(
                            value = draftLab.picName,
                            onValueChange = { v ->
                                labDrafts = labDrafts + (draftLab.code to draftLab.copy(picName = v.take(120)))
                            },
                            label = { Text(localizedText("Nama Pengelola Lab (${draftLab.code})", "Lab Manager Name (${draftLab.code})")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_lab_pic_name_${draftLab.code}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = draftLab.picNip,
                                onValueChange = { v ->
                                    labDrafts = labDrafts + (draftLab.code to draftLab.copy(picNip = v.take(50)))
                                },
                                label = { Text(localizedText("NIP / NBM", "NIP / NBM")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = draftLab.picPosition,
                                onValueChange = { v ->
                                    labDrafts = labDrafts + (draftLab.code to draftLab.copy(picPosition = v.take(80)))
                                },
                                label = { Text(localizedText("Jabatan", "Position")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (userRepository != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { labForStaffPicker = draftLab },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_pick_lab_staff_${draftLab.code}")
                                ) {
                                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = localizedText("Pilih Staf Lab ${draftLab.code}", "Select ${draftLab.code} Lab Staff"),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (draftLab.picUserId.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            labDrafts = labDrafts + (draftLab.code to draftLab.copy(picUserId = ""))
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(localizedText("Lepas", "Unlink"), fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card 2: Kepala Lab (KEPALA_LAB_TIK) & Kota
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Sertakan Blok Tanda Tangan di PDF", "Include Signature Block in PDFs"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Otomatis tampil pada halaman terakhir hasil cetak PDF",
                            "Automatically appears on the bottom of the final printed PDF page"
                        ),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includeInPdf,
                    onCheckedChange = { includeInPdf = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_include_signatory_pdf")
                )
            }

            OutlinedTextField(
                value = headTitle,
                onValueChange = { headTitle = it.take(80) },
                label = { Text(localizedText("Jabatan Kepala Lab", "Head of Lab Title")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_title")
            )

            OutlinedTextField(
                value = headName,
                onValueChange = { headName = it.take(120) },
                label = { Text(localizedText("Nama Lengkap & Gelar Kepala Lab", "Full Name & Academic Titles")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_name")
            )

            OutlinedTextField(
                value = headNip,
                onValueChange = { headNip = it.take(50) },
                label = { Text(localizedText("NIP / NBM / NIY", "Employee ID / NIP / NBM")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_nip")
            )

            if (userRepository != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showPickHeadDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_pick_head_of_lab_user")
                    ) {
                        Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = localizedText("Pilih Akun Kepala Lab", "Select Head of Lab Account"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (headUid.isNotBlank()) {
                        TextButton(
                            onClick = { headUid = "" },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_unlink_head_of_lab")
                        ) {
                            Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedText("Lepas Akun", "Unlink"), fontSize = 11.5.sp)
                        }
                    }
                }
                if (headUid.isNotBlank()) {
                    val linkedUser = activeUsers.firstOrNull { it.id == headUid }
                    Text(
                        text = localizedText(
                            "Akun Kepala Lab tertaut: ${linkedUser?.name?.ifBlank { headUid } ?: headUid}",
                            "Linked Head of Lab account: ${linkedUser?.name?.ifBlank { headUid } ?: headUid}"
                        ),
                        fontSize = 11.sp,
                        color = primary
                    )
                }
            }

            OutlinedTextField(
                value = signCity,
                onValueChange = { signCity = it.take(80) },
                label = { Text(localizedText("Kota / Lokasi Pengesahan", "Signing City / Location")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_city")
            )
        }

        // Card 3: Kaprog per Jurusan (KAPROG)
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
                text = localizedText("Kaprog per Jurusan (Wajib Peran Kaprog)", "Head of Program per Major (Kaprog Role Required)"),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = localizedText(
                    "Setiap jurusan otomatis ditautkan dengan pengguna aktif berrole Kaprog pada jurusan tersebut.",
                    "Each major automatically links to an active Kaprog user assigned to that major."
                ),
                fontSize = 11.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (majors.isEmpty()) {
                Text(
                    text = localizedText("Belum ada data jurusan aktif.", "No active majors yet."),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                majors.forEachIndexed { idx, major ->
                    if (idx > 0) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    }
                    val currentPerson = kaprogMap[major.id] ?: ReportSignatoryPerson(
                        position = "Kepala Program Jurusan ${major.code}"
                    )
                    val linkedKaprog = activeUsers.firstOrNull {
                        it.id == currentPerson.uid && it.userRole == com.example.data.model.access.UserRole.KAPROG
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${major.code} • ${major.name}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = primary
                            )
                            SimlabStatusBadge(
                                text = if (linkedKaprog != null) localizedText("Kaprog Tertaut", "Kaprog Linked") else localizedText("Belum Tertaut", "Unlinked"),
                                variant = if (linkedKaprog != null) BadgeVariant.SUCCESS else BadgeVariant.WARNING,
                                fontSize = 10.sp
                            )
                        }
                        if (linkedKaprog != null) {
                            Text(
                                text = localizedText(
                                    "Akun tertaut: ${linkedKaprog.name.ifBlank { linkedKaprog.email }}",
                                    "Linked account: ${linkedKaprog.name.ifBlank { linkedKaprog.email }}"
                                ),
                                fontSize = 11.sp,
                                color = primary
                            )
                        }
                        OutlinedTextField(
                            value = currentPerson.name,
                            onValueChange = { v ->
                                kaprogMap = kaprogMap + (major.id to currentPerson.copy(name = v.take(120)))
                            },
                            label = { Text(localizedText("Nama Lengkap Kaprog", "Kaprog Full Name")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_kaprog_name_${major.code}")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = currentPerson.nip,
                                onValueChange = { v ->
                                    kaprogMap = kaprogMap + (major.id to currentPerson.copy(nip = v.take(50)))
                                },
                                label = { Text(localizedText("NIP / NBM", "NIP / NBM")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("input_kaprog_nip_${major.code}")
                            )
                            OutlinedTextField(
                                value = currentPerson.position,
                                onValueChange = { v ->
                                    kaprogMap = kaprogMap + (major.id to currentPerson.copy(position = v.take(80)))
                                },
                                label = { Text(localizedText("Jabatan Tertulis", "Written Title")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("input_kaprog_position_${major.code}")
                            )
                        }
                        if (userRepository != null) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { majorForKaprogPicker = major },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_pick_kaprog_user_${major.code}")
                                ) {
                                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = localizedText("Pilih Akun Kaprog ${major.code}", "Select Kaprog ${major.code}"),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (currentPerson.uid.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            kaprogMap = kaprogMap + (major.id to currentPerson.copy(uid = ""))
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(localizedText("Lepas", "Unlink"), fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card 3B: Per-Report Signatory Configuration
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
                    "Pengaturan Penandatangan Per Jenis Laporan",
                    "Per-Report Signatory Settings"
                ),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = localizedText(
                    "Atur pejabat penandatangan bawaan (Aktif/Nonaktif dan akun pengganti opsional) untuk setiap laporan resmi baru, bulanan, maupun gabungan.",
                    "Configure default signer visibility and optional custom accounts per report type."
                ),
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ReportType.entries.forEach { rType ->
                    FilterChip(
                        selected = selectedReportConfigType == rType,
                        onClick = { selectedReportConfigType = rType },
                        label = {
                            Text(
                                text = if (lang == com.example.data.repository.shared.AppLanguage.ENGLISH) rType.titleEn() else rType.titleId(),
                                fontSize = 11.5.sp
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("chip_per_report_${rType.code.lowercase()}")
                    )
                }
            }

            val currentReportCfg = perReportMap[selectedReportConfigType.code] ?: ReportTypeSignatoryConfig()
            fun updateSelectedReportCfg(transform: (ReportTypeSignatoryConfig) -> ReportTypeSignatoryConfig) {
                val updated = transform(currentReportCfg)
                perReportMap = perReportMap + (selectedReportConfigType.code to updated)
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = localizedText("Gunakan Default Sekolah", "Use School Default"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = localizedText(
                                "Aktifkan semua slot sesuai penandatangan utama sekolah.",
                                "Enable all three signer roles using global defaults."
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = currentReportCfg.useDefault,
                        onCheckedChange = { useDef ->
                            updateSelectedReportCfg { it.copy(useDefault = useDef) }
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                        modifier = Modifier.testTag("switch_per_report_use_default")
                    )
                }

                if (!currentReportCfg.useDefault) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = localizedText("Sertakan Pengelola Lab / Staf", "Include Lab Staff"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = currentReportCfg.enablePengelola,
                            onCheckedChange = { checked -> updateSelectedReportCfg { it.copy(enablePengelola = checked) } },
                            modifier = Modifier.testTag("switch_per_report_pengelola")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = localizedText("Sertakan Kepala Lab", "Include Head of Lab"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = currentReportCfg.enableKepalaLab,
                            onCheckedChange = { checked -> updateSelectedReportCfg { it.copy(enableKepalaLab = checked) } },
                            modifier = Modifier.testTag("switch_per_report_kepala")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = localizedText("Sertakan Kaprog", "Include Kaprog"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = currentReportCfg.enableKaprog,
                            onCheckedChange = { checked -> updateSelectedReportCfg { it.copy(enableKaprog = checked) } },
                            modifier = Modifier.testTag("switch_per_report_kaprog")
                        )
                    }

                    if (userRepository != null) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                        if (currentReportCfg.enableKepalaLab) {
                            Text(
                                text = localizedText(
                                    "Kepala Lab Khusus: ${currentReportCfg.headOfLabName.ifBlank { "Ikuti Default (${headName.ifBlank { "-" }})" }}",
                                    "Custom Head of Lab: ${currentReportCfg.headOfLabName.ifBlank { "Follow Default (${headName.ifBlank { "-" }})" }}"
                                ),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { reportTypeForHeadPicker = selectedReportConfigType },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_pick_per_report_head")
                                ) {
                                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(localizedText("Pilih Kepala Lab Khusus", "Pick Custom Head"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                if (currentReportCfg.headOfLabUid.isNotBlank() || currentReportCfg.headOfLabName.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            updateSelectedReportCfg {
                                                it.copy(headOfLabUid = "", headOfLabName = "", headOfLabNip = "", headOfLabTitle = "")
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(SimlabStrings.reset(lang), fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }

                        if (currentReportCfg.enableKaprog) {
                            Text(
                                text = localizedText(
                                    "Kaprog Khusus: ${currentReportCfg.kaprogName.ifBlank { "Ikuti Kaprog Jurusan Lab" }}",
                                    "Custom Kaprog: ${currentReportCfg.kaprogName.ifBlank { "Follow Lab Major Kaprog" }}"
                                ),
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { reportTypeForKaprogPicker = selectedReportConfigType },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_pick_per_report_kaprog")
                                ) {
                                    Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(localizedText("Pilih Kaprog Khusus", "Pick Custom Kaprog"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                if (currentReportCfg.kaprogUid.isNotBlank() || currentReportCfg.kaprogName.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            updateSelectedReportCfg {
                                                it.copy(kaprogUid = "", kaprogName = "", kaprogNip = "", kaprogPosition = "")
                                            }
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text(SimlabStrings.reset(lang), fontSize = 11.5.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Card 4: Creator Web Digital Signature Management for All Roles
        if (reportSignatureRepository != null && userRepository != null) {
            SignatoryDigitalSignaturesCard(
                activeUsers = activeUsers,
                reportSignatureRepository = reportSignatureRepository
            )
        }

        // Card 5: Stamp / Official Seal Image Upload Card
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
                text = localizedText("Gambar Stempel Resmi Sekolah", "Official School Stamp Image"),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (stampBitmap != null) {
                        Image(
                            bitmap = stampBitmap,
                            contentDescription = localizedText("Pratinjau Stempel", "Stamp Preview"),
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text(
                            text = localizedText("Kosong", "Empty"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = localizedText(
                        "Pilih PNG transparan atau foto stempel sekolah yang bersih untuk disematkan di footer PDF.",
                        "Pick a transparent PNG or clean school stamp image to render on PDF footers."
                    ),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        stampPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isProcessingStamp && !isSaving,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_pick_stamp_image")
                ) {
                    if (isProcessingStamp) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = primary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Upload, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Unggah Stempel", "Upload Stamp"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primary)
                    }
                }

                if (stampBase64.isNotBlank()) {
                    OutlinedButton(
                        onClick = { stampBase64 = "" },
                        enabled = !isProcessingStamp && !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_clear_stamp_image")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.reset(lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Button(
            onClick = {
                haptic(HapticFeedbackType.LongPress)
                val next = SystemReportSignatory(
                    headOfLabName = headName.trim(),
                    headOfLabNip = headNip.trim(),
                    headOfLabTitle = headTitle.trim().ifBlank { "Kepala Laboratorium" },
                    signLocationCity = signCity.trim().ifBlank { "Cileungsi, Kab. Bogor" },
                    stampImageBase64 = stampBase64,
                    includeSignatoryInPdf = includeInPdf,
                    updatedByName = currentUserProfile.name,
                    headOfLabUid = headUid.trim(),
                    kaprogSignatories = kaprogMap,
                    perReportSignatories = perReportMap
                )
                coroutineScope.launch {
                    isSaving = true
                    val res = systemPoliciesRepository.updateReportSignatory(
                        signatory = next,
                        actorId = currentUserProfile.id,
                        actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                        context = context
                    )
                    if (labRepository != null) {
                        activeLabs.forEach { orig ->
                            val draft = labDrafts[orig.code] ?: return@forEach
                            if (ReportSignatoryLinker.hasLabManagerChanges(orig, draft)) {
                                labRepository.updateLabManagerLink(
                                    code = draft.code,
                                    picUserId = draft.picUserId,
                                    picName = draft.picName,
                                    picNip = draft.picNip,
                                    picPosition = draft.picPosition
                                )
                            }
                        }
                    }
                    isSaving = false
                    res.onSuccess { saved ->
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = "UPDATE_REPORT_SIGNATORY",
                            entityType = "SYSTEM_CONFIG",
                            entityId = "report_signatory",
                            labId = "GLOBAL",
                            details = "Memperbarui penandatangan laporan (Kepala Lab=${saved.headOfLabName.ifBlank { "-" }}, kaprog=${saved.kaprogSignatories.size})"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Identitas & tautan penandatangan disimpan!", "Signatories & role links saved!"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan identitas laporan.", "Failed to save signatory."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            enabled = !isSaving && !isProcessingStamp,
            colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_save_report_signatory")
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

    labForStaffPicker?.let { targetLab ->
        val primaryStaff = remember(activeUsers, targetLab.code) {
            ReportSignatoryLinker.staffCandidatesForLab(targetLab.code, activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText("Pilih Staf Lab ${targetLab.code}", "Select ${targetLab.code} Lab Staff"),
            primaryUsers = primaryStaff,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada akun aktif berrole Staf Lab yang ditugaskan ke lab ${targetLab.code}. Atur penugasan di Manajemen Pengguna terlebih dahulu.",
                "No active Lab Staff user assigned to lab ${targetLab.code} yet. Assign them in User Management first."
            ),
            onDismiss = { labForStaffPicker = null },
            onSelect = { user ->
                val updated = targetLab.copy(
                    picUserId = user.id,
                    picName = user.name.ifBlank { targetLab.picName },
                    picNip = user.nipNim.ifBlank { targetLab.picNip },
                    picPosition = user.position.ifBlank { targetLab.picPosition.ifBlank { "Staf Laboratorium" } }
                )
                labDrafts = labDrafts + (targetLab.code to updated)
                labForStaffPicker = null
            }
        )
    }

    if (showPickHeadDialog) {
        val primaryHeadUsers = remember(activeUsers) {
            ReportSignatoryLinker.kepalaLabCandidates(activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText("Pilih Akun Kepala Lab", "Select Head of Lab Account"),
            primaryUsers = primaryHeadUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada pengguna aktif dengan peran Kepala Lab. Tetapkan peran Kepala Lab di Manajemen Pengguna terlebih dahulu.",
                "No active users with Head of Lab role yet. Assign the Head of Lab role in User Management first."
            ),
            onDismiss = { showPickHeadDialog = false },
            onSelect = { user ->
                headUid = user.id
                if (user.name.isNotBlank()) headName = user.name
                if (user.nipNim.isNotBlank()) headNip = user.nipNim
                if (user.position.isNotBlank()) headTitle = user.position
                showPickHeadDialog = false
            }
        )
    }

    majorForKaprogPicker?.let { major ->
        val primaryKaprogUsers = remember(activeUsers, major) {
            ReportSignatoryLinker.kaprogCandidatesForMajor(major, activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText("Pilih Kaprog ${major.code}", "Select Kaprog ${major.code}"),
            primaryUsers = primaryKaprogUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada pengguna aktif berrole Kaprog pada jurusan ${major.code}. Tetapkan akun Kaprog jurusan ${major.code} di Manajemen Pengguna terlebih dahulu.",
                "No active Kaprog user assigned to ${major.code} yet. Assign a Kaprog account to ${major.code} in User Management first."
            ),
            onDismiss = { majorForKaprogPicker = null },
            onSelect = { user ->
                val prev = kaprogMap[major.id]
                val nextPerson = ReportSignatoryPerson(
                    uid = user.id,
                    name = user.name.ifBlank { prev?.name.orEmpty() },
                    nip = user.nipNim.ifBlank { prev?.nip.orEmpty() },
                    position = user.position.ifBlank {
                        prev?.position?.ifBlank { "Kepala Program Jurusan ${major.code}" }
                            ?: "Kepala Program Jurusan ${major.code}"
                    }
                )
                kaprogMap = kaprogMap + (major.id to nextPerson)
                majorForKaprogPicker = null
            }
        )
    }

    reportTypeForHeadPicker?.let { rType ->
        val primaryHeadUsers = remember(activeUsers) {
            ReportSignatoryLinker.kepalaLabCandidates(activeUsers)
        }
        ReportUserPickerDialog(
            title = localizedText(
                "Kepala Lab Khusus • ${rType.titleId()}",
                "Custom Head of Lab • ${rType.titleEn()}"
            ),
            primaryUsers = primaryHeadUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada akun aktif berrole Kepala Lab.",
                "No active Head of Lab account found."
            ),
            onDismiss = { reportTypeForHeadPicker = null },
            onSelect = { user ->
                val cur = perReportMap[rType.code] ?: ReportTypeSignatoryConfig(useDefault = false)
                perReportMap = perReportMap + (rType.code to cur.copy(
                    useDefault = false,
                    headOfLabUid = user.id,
                    headOfLabName = user.name.ifBlank { user.email },
                    headOfLabNip = user.nipNim,
                    headOfLabTitle = user.position.ifBlank { "Kepala Laboratorium" }
                ))
                reportTypeForHeadPicker = null
            }
        )
    }

    reportTypeForKaprogPicker?.let { rType ->
        val allKaprogUsers = remember(activeUsers) {
            activeUsers.filter { it.userRole == UserRole.KAPROG }
        }
        ReportUserPickerDialog(
            title = localizedText(
                "Kaprog Khusus • ${rType.titleId()}",
                "Custom Kaprog • ${rType.titleEn()}"
            ),
            primaryUsers = allKaprogUsers,
            strictRoleOnly = true,
            emptyPrimaryHint = localizedText(
                "Belum ada akun aktif berrole Kaprog.",
                "No active Kaprog account found."
            ),
            onDismiss = { reportTypeForKaprogPicker = null },
            onSelect = { user ->
                val cur = perReportMap[rType.code] ?: ReportTypeSignatoryConfig(useDefault = false)
                perReportMap = perReportMap + (rType.code to cur.copy(
                    useDefault = false,
                    kaprogUid = user.id,
                    kaprogName = user.name.ifBlank { user.email },
                    kaprogNip = user.nipNim,
                    kaprogPosition = user.position.ifBlank {
                        "Kepala Program Jurusan ${user.assignedMajorCode.ifBlank { "Lab" }}"
                    }
                ))
                reportTypeForKaprogPicker = null
            }
        )
    }
}
