package com.example.ui.screens.reporting

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.access.UserProfile
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.repository.access.UserRepository
import com.example.data.repository.academic.LabRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.ReportTypeSignatoryConfig
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.domain.reporting.ReportSignatoryLinker
import com.example.report.shared.ReportType
import com.example.ui.components.reporting.SignatoryDigitalSignaturesCard
import com.example.ui.components.shared.BadgeVariant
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
    var kaprogMap by remember(reportSignatory.kaprogSignatories) { mutableStateOf(reportSignatory.kaprogSignatories) }
    var perReportMap by remember(reportSignatory.perReportSignatories) { mutableStateOf(reportSignatory.perReportSignatories) }
    var selectedReportConfigType by remember { mutableStateOf(ReportType.MAINTENANCE) }
    var labDrafts by remember(activeLabs) { mutableStateOf(activeLabs.associateBy { it.code }) }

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

    val currentReportCfg = perReportMap[selectedReportConfigType.code] ?: ReportTypeSignatoryConfig()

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

        if (activeLabs.isNotEmpty()) {
            LabManagersSignatoryCard(
                activeLabs = activeLabs,
                labDrafts = labDrafts,
                activeUsers = activeUsers,
                hasUserRepository = userRepository != null,
                onLabDraftChange = { updated -> labDrafts = labDrafts + (updated.code to updated) },
                onPickLabStaff = { lab -> labForStaffPicker = lab }
            )
        }

        HeadOfLabSignatoryCard(
            includeInPdf = includeInPdf,
            headTitle = headTitle,
            headName = headName,
            headNip = headNip,
            headUid = headUid,
            signCity = signCity,
            activeUsers = activeUsers,
            hasUserRepository = userRepository != null,
            onIncludeInPdfChange = { includeInPdf = it },
            onHeadTitleChange = { headTitle = it },
            onHeadNameChange = { headName = it },
            onHeadNipChange = { headNip = it },
            onSignCityChange = { signCity = it },
            onPickHeadUser = { showPickHeadDialog = true },
            onUnlinkHeadUser = { headUid = "" }
        )

        KaprogSignatoriesCard(
            majors = majors,
            kaprogMap = kaprogMap,
            activeUsers = activeUsers,
            hasUserRepository = userRepository != null,
            onKaprogChange = { majorId, person -> kaprogMap = kaprogMap + (majorId to person) },
            onPickKaprog = { major -> majorForKaprogPicker = major }
        )

        PerReportSignatoryCard(
            lang = lang,
            selectedReportConfigType = selectedReportConfigType,
            currentReportCfg = currentReportCfg,
            defaultHeadName = headName,
            hasUserRepository = userRepository != null,
            onSelectReportType = { selectedReportConfigType = it },
            onUpdateConfig = { transform ->
                perReportMap = perReportMap + (selectedReportConfigType.code to transform(currentReportCfg))
            },
            onPickCustomHead = { reportTypeForHeadPicker = it },
            onPickCustomKaprog = { reportTypeForKaprogPicker = it }
        )

        if (reportSignatureRepository != null && userRepository != null) {
            SignatoryDigitalSignaturesCard(
                activeUsers = activeUsers,
                reportSignatureRepository = reportSignatureRepository
            )
        }

        SchoolStampUploadCard(
            lang = lang,
            stampBitmap = stampBitmap,
            stampBase64 = stampBase64,
            isProcessingStamp = isProcessingStamp,
            isSaving = isSaving,
            onUploadClick = {
                stampPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onClearClick = { stampBase64 = "" }
        )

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
            com.example.ui.components.shared.SimlabButtonContent(
                isLoading = isSaving,
                loadingText = localizedText("Menyimpan...", "Saving..."),
                indicatorColor = onPrimary
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(SimlabStrings.save(lang), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    SignatoryPickerDialogs(
        activeUsers = activeUsers,
        labForStaffPicker = labForStaffPicker,
        showPickHeadDialog = showPickHeadDialog,
        majorForKaprogPicker = majorForKaprogPicker,
        reportTypeForHeadPicker = reportTypeForHeadPicker,
        reportTypeForKaprogPicker = reportTypeForKaprogPicker,
        kaprogMap = kaprogMap,
        perReportMap = perReportMap,
        onDismissLabStaff = { labForStaffPicker = null },
        onSelectLabStaff = { targetLab, user ->
            val updated = targetLab.copy(
                picUserId = user.id,
                picName = user.name.ifBlank { targetLab.picName },
                picNip = user.nipNim.ifBlank { targetLab.picNip },
                picPosition = user.position.ifBlank { targetLab.picPosition.ifBlank { "Staf Laboratorium" } }
            )
            labDrafts = labDrafts + (targetLab.code to updated)
            labForStaffPicker = null
        },
        onDismissHead = { showPickHeadDialog = false },
        onSelectHead = { user ->
            headUid = user.id
            if (user.name.isNotBlank()) headName = user.name
            if (user.nipNim.isNotBlank()) headNip = user.nipNim
            if (user.position.isNotBlank()) headTitle = user.position
            showPickHeadDialog = false
        },
        onDismissMajorKaprog = { majorForKaprogPicker = null },
        onSelectMajorKaprog = { major, nextPerson ->
            kaprogMap = kaprogMap + (major.id to nextPerson)
            majorForKaprogPicker = null
        },
        onDismissPerReportHead = { reportTypeForHeadPicker = null },
        onSelectPerReportHead = { rType, nextCfg ->
            perReportMap = perReportMap + (rType.code to nextCfg)
            reportTypeForHeadPicker = null
        },
        onDismissPerReportKaprog = { reportTypeForKaprogPicker = null },
        onSelectPerReportKaprog = { rType, nextCfg ->
            perReportMap = perReportMap + (rType.code to nextCfg)
            reportTypeForKaprogPicker = null
        }
    )
}
