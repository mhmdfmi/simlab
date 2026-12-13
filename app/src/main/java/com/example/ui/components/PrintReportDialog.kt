package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.util.Base64
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.Lab
import com.example.data.model.ProcurementRequest
import com.example.data.model.ReportVerificationRecord
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.AuditRepository
import com.example.data.repository.ConsumableRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.ReportSignatoryPerson
import com.example.data.repository.ReportSignatureRepository
import com.example.data.repository.ReportVerificationRepository
import com.example.data.repository.SystemGeneralInfo
import com.example.data.repository.SystemReportSignatory
import com.example.data.repository.WorkstationRepository
import com.example.domain.AccessPolicy
import com.example.domain.ProcurementWorkflow
import com.example.report.InventoryReportBuilder
import com.example.report.InventoryReportInput
import com.example.report.LoadedSignatureAsset
import com.example.report.ProcurementReportBuilder
import com.example.report.ProcurementReportInput
import com.example.report.ReportDocument
import com.example.report.ReportFileHelper
import com.example.report.ReportFormat
import com.example.report.ReportPalette
import com.example.report.ReportType
import com.example.report.ResolvedSigner
import com.example.report.SignerKey
import com.example.report.SignerMode
import com.example.report.SignerOption
import com.example.report.SignerOptions
import com.example.report.SignerResolver
import com.example.report.defaultSignerOptions
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.labelFor
import com.example.util.QrCodeUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File

private data class GeneratedReportArtifact(
    val file: File,
    val format: ReportFormat,
    val docNo: String,
    val document: ReportDocument,
    val verificationCode: String = "",
    val verificationRegistered: Boolean = false,
    val verificationError: String? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrintReportDialog(
    initialType: ReportType,
    initialLab: Lab? = null,
    initialRequest: ProcurementRequest? = null,
    lockTargetType: Boolean = false,
    userProfile: UserProfile?,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    generalInfo: SystemGeneralInfo,
    reportSignatory: SystemReportSignatory,
    schoolLogoBase64: String,
    requests: List<ProcurementRequest>,
    inventoryRepository: InventoryRepository,
    consumableRepository: ConsumableRepository,
    workstationRepository: WorkstationRepository,
    reportSignatureRepository: ReportSignatureRepository,
    appPreferencesRepository: AppPreferencesRepository,
    auditRepository: AuditRepository,
    reportVerificationRepository: ReportVerificationRepository? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()

    val operableLabs = remember(labs, userProfile) {
        labs.filter { it.isActive && AccessPolicy.canOperateLab(userProfile, it) }
            .ifEmpty { labs.filter { AccessPolicy.canOperateLab(userProfile, it) } }
            .sortedBy { it.code }
    }
    val sortedRequests = remember(requests) {
        requests.sortedByDescending {
            it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
        }
    }

    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var selectedLabCode by remember(initialLab, operableLabs) {
        mutableStateOf(
            initialLab?.takeIf { target -> operableLabs.any { it.code.equals(target.code, true) } }?.code
                ?: operableLabs.firstOrNull()?.code.orEmpty()
        )
    }
    var selectedRequestId by remember(initialRequest, sortedRequests) {
        mutableStateOf(initialRequest?.id ?: sortedRequests.firstOrNull()?.id.orEmpty())
    }

    var includeConsumables by remember { mutableStateOf(true) }
    var includeWorkstations by remember { mutableStateOf(true) }
    var selectedFormat by remember { mutableStateOf(ReportFormat.PDF) }

    val signerOptionsState = remember {
        mutableStateMapOf<SignerKey, SignerOption>().apply { putAll(defaultSignerOptions()) }
    }
    val loadedSignatures = remember { mutableStateMapOf<String, LoadedSignatureAsset>() }
    var isLoadingSignatures by remember { mutableStateOf(false) }
    var isGenerating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var generatedArtifact by remember { mutableStateOf<GeneratedReportArtifact?>(null) }
    var showInAppViewer by remember { mutableStateOf(false) }

    val currentUserId = userProfile?.id.orEmpty()
    val activeLab = remember(selectedLabCode, operableLabs) {
        operableLabs.firstOrNull { it.code.equals(selectedLabCode, ignoreCase = true) }
    }
    val activeRequest = remember(selectedRequestId, initialRequest, sortedRequests) {
        if (initialRequest != null && initialRequest.id == selectedRequestId) initialRequest
        else sortedRequests.firstOrNull { it.id == selectedRequestId } ?: initialRequest
    }

    val effectiveLab = remember(activeLab, userProfile) {
        val lab = activeLab ?: return@remember null
        if (lab.picUserId.isBlank() &&
            userProfile != null &&
            userProfile.isActiveApproved &&
            !userProfile.banned &&
            userProfile.userRole == UserRole.STAF_LAB &&
            userProfile.assignedLabIds.any { it.equals(lab.code, ignoreCase = true) }
        ) {
            lab.copy(
                picUserId = userProfile.id,
                picName = lab.picName.ifBlank { userProfile.name },
                picNip = lab.picNip.ifBlank { userProfile.nipNim },
                picPosition = lab.picPosition.ifBlank { userProfile.position.ifBlank { "Staf Laboratorium" } }
            )
        } else {
            lab
        }
    }

    val effectiveSignatory = remember(reportSignatory, userProfile, effectiveLab, activeRequest, selectedType) {
        if (userProfile == null || !userProfile.isActiveApproved || userProfile.banned) {
            return@remember reportSignatory
        }
        var next = reportSignatory
        if (next.headOfLabUid.isBlank() && userProfile.userRole == UserRole.KEPALA_LAB_TIK) {
            next = next.copy(
                headOfLabUid = userProfile.id,
                headOfLabName = next.headOfLabName.ifBlank { userProfile.name },
                headOfLabNip = next.headOfLabNip.ifBlank { userProfile.nipNim },
                headOfLabTitle = next.headOfLabTitle.ifBlank { userProfile.position.ifBlank { "Kepala Laboratorium" } }
            )
        }
        if (userProfile.userRole == UserRole.KAPROG) {
            val targetMajorId = when (selectedType) {
                ReportType.INVENTORY -> effectiveLab?.effectiveMajorId().orEmpty()
                ReportType.PROCUREMENT -> activeRequest?.majorId.orEmpty()
            }.ifBlank { userProfile.assignedMajorId.trim() }
            val targetMajorCode = when (selectedType) {
                ReportType.INVENTORY -> effectiveLab?.effectiveMajorCode().orEmpty()
                ReportType.PROCUREMENT -> activeRequest?.majorCode.orEmpty()
            }.ifBlank { userProfile.assignedMajorCode.trim() }
            val matchesMajor =
                (targetMajorId.isNotBlank() && userProfile.assignedMajorId.equals(targetMajorId, ignoreCase = true)) ||
                    (targetMajorCode.isNotBlank() && userProfile.assignedMajorCode.equals(targetMajorCode, ignoreCase = true))
            val existingKaprog = SignerResolver.resolveKaprogPerson(next, targetMajorId, targetMajorCode)
            if (matchesMajor && existingKaprog?.uid.isNullOrBlank()) {
                val mapKey = targetMajorId.ifBlank { userProfile.assignedMajorId.trim() }.ifBlank { targetMajorCode }
                if (mapKey.isNotBlank()) {
                    val updatedMap = next.kaprogSignatories.toMutableMap()
                    updatedMap[mapKey] = ReportSignatoryPerson(
                        uid = userProfile.id,
                        name = existingKaprog?.name.orEmpty().ifBlank { userProfile.name },
                        nip = existingKaprog?.nip.orEmpty().ifBlank { userProfile.nipNim },
                        position = existingKaprog?.position.orEmpty().ifBlank {
                            userProfile.position.ifBlank {
                                "Kepala Program Jurusan ${targetMajorCode.ifBlank { userProfile.assignedMajorCode }}"
                            }
                        }
                    )
                    next = next.copy(kaprogSignatories = updatedMap)
                }
            }
        }
        next
    }

    // Load saved preferences per user + reportType
    LaunchedEffect(currentUserId, selectedType) {
        val saved = appPreferencesRepository.getReportSignerOptions(currentUserId, selectedType)
        signerOptionsState.clear()
        signerOptionsState.putAll(saved)
    }

    // Identify UIDs needed for signature lookup & fetch once
    val candidateUids = remember(selectedType, effectiveLab, activeRequest, effectiveSignatory) {
        when (selectedType) {
            ReportType.INVENTORY -> {
                val lab = effectiveLab
                val kaprogUid = if (lab != null) {
                    SignerResolver.resolveKaprogPerson(effectiveSignatory, lab.effectiveMajorId(), lab.effectiveMajorCode())?.uid.orEmpty()
                } else ""
                listOfNotNull(
                    lab?.picUserId?.trim()?.takeIf { it.isNotBlank() },
                    effectiveSignatory.headOfLabUid.trim().takeIf { it.isNotBlank() },
                    kaprogUid.trim().takeIf { it.isNotBlank() }
                ).distinct()
            }
            ReportType.PROCUREMENT -> {
                val req = activeRequest
                listOfNotNull(
                    req?.createdBy?.trim()?.takeIf { it.isNotBlank() },
                    req?.approvals?.get(ProcurementWorkflow.STAGE_KEPALA_LAB)?.byUid?.trim()?.takeIf { it.isNotBlank() },
                    req?.approvals?.get(ProcurementWorkflow.STAGE_KAPROG)?.byUid?.trim()?.takeIf { it.isNotBlank() }
                ).distinct()
            }
        }
    }

    LaunchedEffect(candidateUids) {
        val missing = candidateUids.filter { it !in loadedSignatures }
        if (missing.isEmpty()) return@LaunchedEffect
        isLoadingSignatures = true
        for (uid in missing) {
            val result = runCatching { reportSignatureRepository.get(uid) }
            val sig = result.getOrNull()
            val bytes = sig?.signatureBase64?.takeIf { it.isNotBlank() }?.let { raw ->
                runCatching { Base64.decode(raw, Base64.DEFAULT) }.getOrNull()
            }
            val failed = result.isFailure || (sig != null && sig.signatureBase64.isNotBlank() && bytes == null)
            loadedSignatures[uid] = LoadedSignatureAsset(
                signature = sig,
                pngBytes = bytes,
                loadFailed = failed
            )
        }
        isLoadingSignatures = false
    }

    val currentOptions: SignerOptions = SignerKey.entries.associateWith {
        signerOptionsState[it] ?: SignerOption()
    }

    val resolvedSigners: List<ResolvedSigner> = remember(
        selectedType,
        effectiveLab,
        activeRequest,
        effectiveSignatory,
        currentOptions,
        loadedSignatures.toMap(),
        generalInfo.timeZoneId
    ) {
        when (selectedType) {
            ReportType.INVENTORY -> {
                val lab = effectiveLab
                if (lab != null) {
                    SignerResolver.resolveForInventory(
                        lab = lab,
                        signatory = effectiveSignatory,
                        options = currentOptions,
                        signaturesByUid = loadedSignatures.toMap()
                    )
                } else {
                    emptyList()
                }
            }
            ReportType.PROCUREMENT -> {
                val req = activeRequest
                if (req != null) {
                    SignerResolver.resolveForProcurement(
                        request = req,
                        signatory = effectiveSignatory,
                        options = currentOptions,
                        signaturesByUid = loadedSignatures.toMap(),
                        timeZoneId = generalInfo.timeZoneId
                    )
                } else {
                    emptyList()
                }
            }
        }
    }

    val canGenerate = when (selectedType) {
        ReportType.INVENTORY -> activeLab != null
        ReportType.PROCUREMENT -> activeRequest != null
    } && !isGenerating

    AlertDialog(
        onDismissRequest = { if (!isGenerating) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isGenerating,
            dismissOnClickOutside = !isGenerating,
            usePlatformDefaultWidth = false
        ),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .testTag("print_report_dialog"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Print,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = SimlabStrings.pick(lang, "Cetak Laporan Resmi", "Print Official Report"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            AnimatedContent(
                targetState = generatedArtifact,
                transitionSpec = {
                    val dur = if (reduceMotion) 0 else 180
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "print_dialog_state"
            ) { artifact ->
                if (artifact != null) {
                    val externalViewers = remember(artifact.file.absolutePath, artifact.format) {
                        ReportFileHelper.detectInstalledViewers(context, artifact.format, artifact.file)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = StatusGreenText,
                            modifier = Modifier.size(48.dp)
                        )
                        Text(
                            text = SimlabStrings.pick(lang, "Laporan Siap Dibaca & Dibagikan", "Report Ready to Read & Share"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = artifact.file.name,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "No. Dokumen: ${artifact.docNo} • ${(artifact.file.length() / 1024L).coerceAtLeast(1)} KB",
                                "Document No: ${artifact.docNo} • ${(artifact.file.length() / 1024L).coerceAtLeast(1)} KB"
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        if (artifact.verificationCode.isNotBlank()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (artifact.verificationRegistered) StatusGreenBg else StatusAmberBg)
                                    .border(
                                        1.dp,
                                        (if (artifact.verificationRegistered) StatusGreenText else StatusAmberText).copy(alpha = 0.45f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (artifact.verificationRegistered) {
                                                Icons.Default.VerifiedUser
                                            } else {
                                                Icons.Default.WarningAmber
                                            },
                                            contentDescription = null,
                                            tint = if (artifact.verificationRegistered) StatusGreenText else StatusAmberText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = "Kode Verifikasi: ${artifact.verificationCode}",
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.testTag("txt_generated_verification_code")
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = SimlabStrings.pick(lang, "Salin Kode Verifikasi", "Copy Verification Code"),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(
                                                    ClipData.newPlainText("Kode Verifikasi SIMLAB", artifact.verificationCode)
                                                )
                                                Toast.makeText(
                                                    context,
                                                    SimlabStrings.pick(lang, "Kode verifikasi disalin", "Verification code copied"),
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                            .testTag("btn_copy_generated_verification_code")
                                    )
                                }
                                Text(
                                    text = when {
                                        artifact.verificationRegistered -> SimlabStrings.pick(
                                            lang,
                                            "Kode & QR verifikasi terdaftar pada server verifikasi dokumen SIMLAB.",
                                            "Verification code & QR registered in SIMLAB document ledger."
                                        )
                                        artifact.verificationError != null -> SimlabStrings.pick(
                                            lang,
                                            "Gagal mendaftarkan verifikasi ke server: ${artifact.verificationError}",
                                            "Failed to register verification on server: ${artifact.verificationError}"
                                        )
                                        else -> SimlabStrings.pick(
                                            lang,
                                            "QR verifikasi disematkan di dokumen.",
                                            "Verification QR embedded in document."
                                        )
                                    },
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = if (externalViewers.isEmpty()) {
                                SimlabStrings.pick(
                                    lang,
                                    "Pembaca internal SIMLAB siap membuka dokumen langsung (tidak ada aplikasi pembaca eksternal terdeteksi).",
                                    "SIMLAB built-in reader is ready to open this document directly (no external viewer app detected)."
                                )
                            } else {
                                val names = externalViewers.take(2).joinToString(", ") { it.appLabel } +
                                    if (externalViewers.size > 2) " +${externalViewers.size - 2}" else ""
                                SimlabStrings.pick(
                                    lang,
                                    "Dibuka langsung di aplikasi • ${externalViewers.size} aplikasi pembaca eksternal terdeteksi ($names).",
                                    "Opens directly in-app • ${externalViewers.size} external viewer app(s) detected ($names)."
                                )
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("txt_detected_external_viewers")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { showInAppViewer = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_open_generated_report")
                            ) {
                                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(SimlabStrings.pick(lang, "Buka", "Open"), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    ReportFileHelper.shareReport(context, artifact.file, artifact.format, artifact.docNo, lang)
                                        .onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                                        }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_share_generated_report")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                Text(SimlabStrings.pick(lang, "Bagikan", "Share"), fontWeight = FontWeight.Bold)
                            }
                        }
                        if (externalViewers.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    ReportFileHelper.openInExternalViewer(context, artifact.file, artifact.format, null, lang)
                                        .onFailure { err ->
                                            Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                                        }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_open_external_viewer")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.size(6.dp))
                                val firstLabel = externalViewers.first().appLabel
                                Text(
                                    text = if (externalViewers.size == 1) {
                                        SimlabStrings.pick(lang, "Buka di $firstLabel", "Open in $firstLabel")
                                    } else {
                                        SimlabStrings.pick(
                                            lang,
                                            "Buka di Aplikasi Lain (${externalViewers.size})",
                                            "Open in External App (${externalViewers.size})"
                                        )
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 1. Report Type
                        if (!lockTargetType) {
                            Text(
                                text = SimlabStrings.pick(lang, "Jenis Dokumen", "Document Type"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedType == ReportType.INVENTORY,
                                    onClick = { if (!isGenerating) selectedType = ReportType.INVENTORY },
                                    label = {
                                        Text(
                                            SimlabStrings.pick(lang, "Laporan Inventaris", "Inventory Report"),
                                            fontSize = 12.sp
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chip_report_type_inventory")
                                )
                                FilterChip(
                                    selected = selectedType == ReportType.PROCUREMENT,
                                    onClick = { if (!isGenerating) selectedType = ReportType.PROCUREMENT },
                                    label = {
                                        Text(
                                            SimlabStrings.pick(lang, "Formulir Pengajuan", "Procurement Form"),
                                            fontSize = 12.sp
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chip_report_type_procurement")
                                )
                            }
                        }

                        // 2. Target Lab / Request
                        if (selectedType == ReportType.INVENTORY) {
                            Text(
                                text = SimlabStrings.pick(lang, "Laboratorium", "Laboratory"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (operableLabs.isEmpty()) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Tidak ada laboratorium dalam akses Anda.",
                                        "No laboratories in your scope."
                                    ),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    operableLabs.forEach { lab ->
                                        FilterChip(
                                            selected = lab.code.equals(selectedLabCode, ignoreCase = true),
                                            onClick = { if (!isGenerating) selectedLabCode = lab.code },
                                            label = { Text("${lab.name} (${lab.code})", fontSize = 12.sp) },
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("chip_report_lab_${lab.code}")
                                        )
                                    }
                                }
                            }

                            // 3. Inventory Content Checkboxes
                            Text(
                                text = SimlabStrings.pick(lang, "Isi Laporan", "Report Contents"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = true, onCheckedChange = null, enabled = false)
                                    Text(
                                        text = SimlabStrings.pick(
                                            lang,
                                            "Daftar aset & rekapitulasi kondisi (wajib)",
                                            "Asset list & condition recap (required)"
                                        ),
                                        fontSize = 12.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isGenerating) { includeConsumables = !includeConsumables }
                                        .testTag("chk_report_include_bhp"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = includeConsumables,
                                        onCheckedChange = { if (!isGenerating) includeConsumables = it }
                                    )
                                    Text(
                                        text = SimlabStrings.pick(
                                            lang,
                                            "B. Daftar Bahan Habis Pakai (BHP)",
                                            "B. Consumables List (BHP)"
                                        ),
                                        fontSize = 12.5.sp
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !isGenerating) { includeWorkstations = !includeWorkstations }
                                        .testTag("chk_report_include_workstations"),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = includeWorkstations,
                                        onCheckedChange = { if (!isGenerating) includeWorkstations = it }
                                    )
                                    Text(
                                        text = SimlabStrings.pick(
                                            lang,
                                            "Lampiran A. Daftar Unit Workstation",
                                            "Appendix A. Workstation Units"
                                        ),
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = SimlabStrings.pick(lang, "Pengajuan Terpilih", "Selected Request"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            val req = activeRequest
                            if (req == null) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Belum ada pengajuan yang dapat dicetak.",
                                        "No procurement requests available to print."
                                    ),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = "${req.requestNo} • ${req.statusEnum.labelFor(lang)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(text = req.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = "${req.labName.ifBlank { req.labId }} • ${req.createdByName}",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // 4. File Format
                        Text(
                            text = SimlabStrings.pick(lang, "Format Dokumen", "Document Format"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedFormat == ReportFormat.PDF,
                                onClick = { if (!isGenerating) selectedFormat = ReportFormat.PDF },
                                leadingIcon = { Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("PDF (.pdf)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("chip_report_format_pdf")
                            )
                            FilterChip(
                                selected = selectedFormat == ReportFormat.DOCX,
                                onClick = { if (!isGenerating) selectedFormat = ReportFormat.DOCX },
                                leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Word (.docx)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("chip_report_format_docx")
                            )
                        }

                        HorizontalDivider()

                        // 5. Signer Switches
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = SimlabStrings.pick(lang, "Blok Tanda Tangan", "Signature Block"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                            if (isLoadingSignatures) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            }
                        }

                        resolvedSigners.forEach { signer ->
                            val roleDisplay = when (signer.key) {
                                SignerKey.PENGELOLA -> SimlabStrings.pick(lang, "Pengelola Lab", "Lab Staff")
                                SignerKey.KEPALA_LAB -> SimlabStrings.pick(lang, "Kepala Lab", "Head of Lab")
                                SignerKey.KAPROG -> SimlabStrings.pick(lang, "Kaprog", "Head of Program")
                            }
                            val cardAlpha by animateFloatAsState(
                                targetValue = if (signer.enabled) 1f else 0.58f,
                                animationSpec = tween(if (reduceMotion) 0 else 180),
                                label = "signer_alpha_${signer.key.name}"
                            )
                            val switchLockedByDedup = signer.autoDisabledReason != null

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .border(
                                        width = 1.dp,
                                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .padding(10.dp)
                                    .alpha(cardAlpha),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = roleDisplay,
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = signer.name.ifBlank { ReportPalette.EMPTY_NAME_PLACEHOLDER },
                                            fontSize = 11.5.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = signer.enabled,
                                        enabled = !isGenerating && !switchLockedByDedup,
                                        onCheckedChange = { checked ->
                                            val prev = signerOptionsState[signer.key] ?: SignerOption()
                                            signerOptionsState[signer.key] = prev.copy(enabled = checked)
                                        },
                                        modifier = Modifier
                                            .semantics { role = Role.Switch }
                                            .testTag("switch_signer_${signer.key.name.lowercase()}")
                                    )
                                }

                                if (signer.autoDisabledReason != null) {
                                    Text(
                                        text = signer.autoDisabledReason,
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = signer.requestedMode == SignerMode.MANUAL,
                                            enabled = signer.enabled && !isGenerating,
                                            onClick = {
                                                val prev = signerOptionsState[signer.key] ?: SignerOption()
                                                signerOptionsState[signer.key] = prev.copy(mode = SignerMode.MANUAL)
                                            },
                                            label = {
                                                Text(
                                                    SimlabStrings.pick(lang, "Manual (Basah)", "Manual (Wet)"),
                                                    fontSize = 11.5.sp
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("mode_manual_${signer.key.name.lowercase()}")
                                        )
                                        FilterChip(
                                            selected = signer.requestedMode == SignerMode.DIGITAL,
                                            enabled = signer.enabled && !isGenerating,
                                            onClick = {
                                                val prev = signerOptionsState[signer.key] ?: SignerOption()
                                                signerOptionsState[signer.key] = prev.copy(mode = SignerMode.DIGITAL)
                                            },
                                            label = {
                                                Text(
                                                    SimlabStrings.pick(lang, "Digital (Gambar)", "Digital (Image)"),
                                                    fontSize = 11.5.sp
                                                )
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("mode_digital_${signer.key.name.lowercase()}")
                                        )
                                    }
                                }

                                if (signer.warning != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.WarningAmber,
                                            contentDescription = null,
                                            tint = StatusAmberText,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = signer.warning,
                                            fontSize = 11.sp,
                                            color = StatusAmberText
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Catatan: Tanda tangan digital adalah gambar, bukan tanda tangan elektronik tersertifikasi.",
                                "Note: Digital signatures are stored images, not certified cryptographic e-signatures."
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (errorMessage != null) {
                            Text(
                                text = errorMessage.orEmpty(),
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (generatedArtifact == null) {
                Button(
                    enabled = canGenerate,
                    onClick = {
                        val actor = userProfile ?: return@Button
                        isGenerating = true
                        errorMessage = null
                        scope.launch {
                            runCatching {
                                appPreferencesRepository.saveReportSignerOptions(
                                    uid = actor.id,
                                    reportType = selectedType,
                                    options = currentOptions
                                )
                                val logoBytes = decodeBase64ImageBytes(schoolLogoBase64)
                                val nowMs = System.currentTimeMillis()
                                val tz = generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
                                val verificationCode = ReportVerificationRepository.generateVerificationCode()
                                val signerSummary = buildSignerSummary(resolvedSigners)

                                when (selectedType) {
                                    ReportType.INVENTORY -> {
                                        val lab = effectiveLab ?: error("Laboratorium tidak ditemukan.")
                                        val majorObj = majors.firstOrNull {
                                            it.id.equals(lab.effectiveMajorId(), true) ||
                                                it.code.equals(lab.effectiveMajorCode(), true)
                                        }
                                        val majorName = majorObj?.name?.trim().orEmpty().ifBlank { lab.effectiveMajorCode() }
                                        val majorLogoBytes = decodeBase64ImageBytes(majorObj?.logoBase64.orEmpty())
                                        val (assets, consumables, workstations) = coroutineScope {
                                            val aDef = async { inventoryRepository.getAssetsForReport(lab.code) }
                                            val cDef = async {
                                                if (includeConsumables) consumableRepository.getConsumablesForReport(lab.code)
                                                else emptyList()
                                            }
                                            val wDef = async {
                                                if (includeWorkstations) workstationRepository.getUnitsForReport(lab.code)
                                                else emptyList()
                                            }
                                            Triple(aDef.await(), cDef.await(), wDef.await())
                                        }
                                        val docNo = InventoryReportBuilder.buildDocNo(lab.code, nowMs, tz)
                                        val fileName = InventoryReportBuilder.buildFileName(lab.code, nowMs, selectedFormat, tz)
                                        val verifyQrBytes = generateQrPngBytes(
                                            QrCodeUtils.encodeDocQrPayload(verificationCode, docNo),
                                            320
                                        )
                                        val doc = InventoryReportBuilder.build(
                                            InventoryReportInput(
                                                generalInfo = generalInfo,
                                                schoolLogoBytes = logoBytes,
                                                majorLogoBytes = majorLogoBytes,
                                                lab = lab,
                                                majorName = majorName,
                                                assets = assets,
                                                consumables = consumables,
                                                workstations = workstations,
                                                includeConsumables = includeConsumables,
                                                includeWorkstations = includeWorkstations,
                                                options = currentOptions,
                                                resolvedSigners = resolvedSigners,
                                                printedAtMs = nowMs,
                                                printedByName = actor.name.ifBlank { actor.email },
                                                verificationCode = verificationCode,
                                                verificationQrBytes = verifyQrBytes
                                            )
                                        )
                                        val file = ReportFileHelper.generateReportFile(context, doc, fileName, selectedFormat)
                                        val sha256 = ReportVerificationRepository.computeSha256Hex(file)
                                        val regRes = reportVerificationRepository?.registerVerification(
                                            ReportVerificationRecord(
                                                id = verificationCode,
                                                verificationCode = verificationCode,
                                                docNo = docNo,
                                                reportType = "INVENTORY",
                                                format = selectedFormat.name,
                                                fileName = file.name,
                                                fileSha256 = sha256,
                                                labId = lab.code,
                                                labName = lab.name,
                                                majorId = lab.effectiveMajorId(),
                                                majorCode = lab.effectiveMajorCode(),
                                                title = "Laporan Inventaris ${lab.name.ifBlank { lab.code }}",
                                                issuedByUid = actor.id,
                                                issuedByName = actor.name.ifBlank { actor.email },
                                                issuedByRole = actor.role,
                                                issuedAtMs = nowMs,
                                                signerSummary = signerSummary,
                                                itemCount = assets.size
                                            )
                                        )
                                        logReportAudit(
                                            auditRepository = auditRepository,
                                            actor = actor,
                                            typeLabel = "Inventaris",
                                            format = selectedFormat,
                                            docNo = docNo,
                                            verificationCode = verificationCode,
                                            labId = lab.code,
                                            majorId = lab.effectiveMajorId(),
                                            majorCode = lab.effectiveMajorCode(),
                                            resolvedSigners = resolvedSigners
                                        )
                                        GeneratedReportArtifact(
                                            file = file,
                                            format = selectedFormat,
                                            docNo = docNo,
                                            document = doc,
                                            verificationCode = verificationCode,
                                            verificationRegistered = regRes?.isSuccess == true,
                                            verificationError = regRes?.exceptionOrNull()?.message
                                        )
                                    }

                                    ReportType.PROCUREMENT -> {
                                        val req = activeRequest ?: error("Pengajuan tidak ditemukan.")
                                        val majorObj = majors.firstOrNull {
                                            it.id.equals(req.majorId, true) ||
                                                it.code.equals(req.majorCode, true)
                                        }
                                        val majorName = majorObj?.name?.trim().orEmpty().ifBlank { req.majorCode }
                                        val majorLogoBytes = decodeBase64ImageBytes(majorObj?.logoBase64.orEmpty())
                                        val docNo = req.requestNo.trim().ifBlank { req.id }
                                        val fileName = ProcurementReportBuilder.buildFileName(docNo, selectedFormat)
                                        val verifyQrBytes = generateQrPngBytes(
                                            QrCodeUtils.encodeDocQrPayload(verificationCode, docNo),
                                            320
                                        )
                                        val doc = ProcurementReportBuilder.build(
                                            ProcurementReportInput(
                                                generalInfo = generalInfo,
                                                schoolLogoBytes = logoBytes,
                                                majorLogoBytes = majorLogoBytes,
                                                request = req,
                                                majorName = majorName,
                                                options = currentOptions,
                                                resolvedSigners = resolvedSigners,
                                                printedAtMs = nowMs,
                                                printedByName = actor.name.ifBlank { actor.email },
                                                verificationCode = verificationCode,
                                                verificationQrBytes = verifyQrBytes
                                            )
                                        )
                                        val file = ReportFileHelper.generateReportFile(context, doc, fileName, selectedFormat)
                                        val sha256 = ReportVerificationRepository.computeSha256Hex(file)
                                        val regRes = reportVerificationRepository?.registerVerification(
                                            ReportVerificationRecord(
                                                id = verificationCode,
                                                verificationCode = verificationCode,
                                                docNo = docNo,
                                                reportType = "PROCUREMENT",
                                                format = selectedFormat.name,
                                                fileName = file.name,
                                                fileSha256 = sha256,
                                                labId = req.labId,
                                                labName = req.labName,
                                                majorId = req.majorId,
                                                majorCode = req.majorCode,
                                                title = req.title.ifBlank { "Formulir Pengajuan $docNo" },
                                                issuedByUid = actor.id,
                                                issuedByName = actor.name.ifBlank { actor.email },
                                                issuedByRole = actor.role,
                                                issuedAtMs = nowMs,
                                                signerSummary = signerSummary,
                                                itemCount = req.items.size
                                            )
                                        )
                                        logReportAudit(
                                            auditRepository = auditRepository,
                                            actor = actor,
                                            typeLabel = "Pengajuan",
                                            format = selectedFormat,
                                            docNo = docNo,
                                            verificationCode = verificationCode,
                                            labId = req.labId,
                                            majorId = req.majorId,
                                            majorCode = req.majorCode,
                                            resolvedSigners = resolvedSigners
                                        )
                                        GeneratedReportArtifact(
                                            file = file,
                                            format = selectedFormat,
                                            docNo = docNo,
                                            document = doc,
                                            verificationCode = verificationCode,
                                            verificationRegistered = regRes?.isSuccess == true,
                                            verificationError = regRes?.exceptionOrNull()?.message
                                        )
                                    }
                                }
                            }.onSuccess { artifact ->
                                generatedArtifact = artifact
                            }.onFailure { err ->
                                errorMessage = SimlabStrings.localizeMessage(err.message, lang)
                            }
                            isGenerating = false
                        }
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_generate_report")
                ) {
                    if (isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(SimlabStrings.pick(lang, "Membuat...", "Generating..."))
                    } else {
                        Text(SimlabStrings.pick(lang, "Buat Laporan", "Create Report"), fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                TextButton(
                    onClick = {
                        showInAppViewer = false
                        generatedArtifact = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(SimlabStrings.pick(lang, "Ubah Pengaturan", "Adjust Options"))
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isGenerating,
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    if (generatedArtifact != null) SimlabStrings.close(lang) else SimlabStrings.cancel(lang)
                )
            }
        }
    )

    val viewerArtifact = generatedArtifact
    if (showInAppViewer && viewerArtifact != null) {
        val viewerApps = remember(viewerArtifact.file.absolutePath, viewerArtifact.format) {
            ReportFileHelper.detectInstalledViewers(context, viewerArtifact.format, viewerArtifact.file)
        }
        ReportInAppViewerDialog(
            file = viewerArtifact.file,
            format = viewerArtifact.format,
            docNo = viewerArtifact.docNo,
            document = viewerArtifact.document,
            externalViewers = viewerApps,
            onShare = {
                ReportFileHelper.shareReport(context, viewerArtifact.file, viewerArtifact.format, viewerArtifact.docNo, lang)
                    .onFailure { err ->
                        Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                    }
            },
            onOpenExternal = { selectedViewer ->
                ReportFileHelper.openInExternalViewer(
                    context = context,
                    file = viewerArtifact.file,
                    format = viewerArtifact.format,
                    targetPackageName = selectedViewer?.packageName,
                    language = lang
                ).onFailure { err ->
                    Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                }
            },
            onDismiss = { showInAppViewer = false }
        )
    }
}

private fun decodeBase64ImageBytes(raw: String): ByteArray? {
    val clean = raw.trim().substringAfter("base64,", raw.trim())
    if (clean.isBlank()) return null
    return runCatching { Base64.decode(clean, Base64.DEFAULT) }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() }
}

private fun generateQrPngBytes(payload: String, sizePx: Int = 320): ByteArray? {
    val bitmap = QrCodeUtils.generateQrBitmap(payload, sizePx) ?: return null
    return ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }.takeIf { it.isNotEmpty() }
}

private fun buildSignerSummary(resolvedSigners: List<ResolvedSigner>): String {
    val enabledSigners = resolvedSigners.filter { it.enabled }
    if (enabledSigners.isEmpty()) return "Tanpa blok tanda tangan"
    return enabledSigners.joinToString("; ") { signer ->
        val role = when (signer.key) {
            SignerKey.PENGELOLA -> "Pengelola"
            SignerKey.KEPALA_LAB -> "Kepala Lab"
            SignerKey.KAPROG -> "Kaprog"
        }
        val mode = if (signer.effectiveMode == SignerMode.DIGITAL) "Digital" else "Manual"
        val person = signer.name.trim().ifBlank { "-" }
        "$role: $person ($mode)"
    }.take(240)
}

private suspend fun logReportAudit(
    auditRepository: AuditRepository,
    actor: UserProfile,
    typeLabel: String,
    format: ReportFormat,
    docNo: String,
    verificationCode: String,
    labId: String,
    majorId: String,
    majorCode: String,
    resolvedSigners: List<ResolvedSigner>
) {
    val hasDigital = resolvedSigners.any { it.enabled && it.effectiveMode == SignerMode.DIGITAL }
    val action = if (hasDigital) "PRINT_REPORT_DIGITAL_SIGNATURE" else "PRINT_REPORT"
    val formatLabel = if (format == ReportFormat.DOCX) "Word" else "PDF"

    fun signerStateLabel(key: SignerKey): String {
        val s = resolvedSigners.firstOrNull { it.key == key }
        return when {
            s == null || !s.enabled -> "mati"
            s.effectiveMode == SignerMode.DIGITAL -> "digital"
            else -> "manual"
        }
    }

    val details = "$typeLabel • $formatLabel • Verifikasi: $verificationCode • TTD: Pengelola=${signerStateLabel(SignerKey.PENGELOLA)}, Kepala Lab=${signerStateLabel(SignerKey.KEPALA_LAB)}, Kaprog=${signerStateLabel(SignerKey.KAPROG)}"
    auditRepository.logActivity(
        actorId = actor.id,
        actorName = actor.name.ifBlank { actor.email },
        actorRole = actor.role,
        action = action,
        entityType = "REPORT",
        entityId = docNo,
        labId = labId,
        details = details,
        majorId = majorId,
        majorCode = majorCode
    )
}
