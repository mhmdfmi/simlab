package com.example.ui.components.reporting

import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.reporting.ReportVerificationRecord
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.inventory.LabShiftLogRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.governance.ReportSignatoryPerson
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.reporting.ReportVerificationRepository
import com.example.data.repository.inventory.StockOpnameRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.shared.AccessPolicy
import com.example.domain.procurement.ProcurementWorkflow
import com.example.report.shared.LoadedSignatureAsset
import com.example.report.shared.ReportFileHelper
import com.example.report.shared.ReportFormat
import com.example.report.shared.ReportType
import com.example.report.shared.ResolvedSigner
import com.example.report.shared.SignerKey
import com.example.report.shared.SignerOption
import com.example.report.shared.SignerOptions
import com.example.report.shared.SignerResolver
import com.example.report.shared.defaultSignerOptions
import com.example.ui.components.documents.ChosenComponentTracker
import com.example.ui.components.documents.DeliveryActionKind
import com.example.ui.components.documents.DeliveryConfirmationDialog
import com.example.ui.components.documents.DocumentExitConfirmationDialog
import com.example.ui.components.documents.PendingDeliveryPrompt
import com.example.ui.components.documents.viewer.DocumentViewerFileHelper
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.util.ExcelExportHelper
import com.example.util.QrCodeUtils
import com.example.util.ScheduleTimeUtils
import kotlinx.coroutines.launch
import com.example.ui.components.shared.MaterialCalendarDatePickerModal

private enum class PostReportExitAction {
    CLOSE_DIALOG,
    ADJUST_OPTIONS
}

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
    bookingRepository: BookingRepository? = null,
    maintenanceRepository: MaintenanceRepository? = null,
    loanRepository: LoanRepository? = null,
    damageReportRepository: DamageReportRepository? = null,
    stockOpnameRepository: StockOpnameRepository? = null,
    labShiftLogRepository: LabShiftLogRepository? = null,
    systemConfigRepository: SystemConfigRepository? = null,
    kbmExclusionRepository: KbmExclusionRepository? = null,
    initialMonth: Int? = null,
    initialYear: Int? = null,
    initialStartDateIso: String? = null,
    initialEndDateIso: String? = null,
    initialCombinedTypes: Set<ReportType>? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val reduceMotion = LocalReduceMotion.current
    val scope = rememberCoroutineScope()

    val generatorDeps = remember(
        inventoryRepository,
        consumableRepository,
        workstationRepository,
        maintenanceRepository,
        bookingRepository,
        loanRepository,
        damageReportRepository,
        stockOpnameRepository,
        labShiftLogRepository,
        systemConfigRepository,
        kbmExclusionRepository
    ) {
        ReportGeneratorDependencies(
            inventoryRepository = inventoryRepository,
            consumableRepository = consumableRepository,
            workstationRepository = workstationRepository,
            maintenanceRepository = maintenanceRepository,
            bookingRepository = bookingRepository,
            loanRepository = loanRepository,
            damageReportRepository = damageReportRepository,
            stockOpnameRepository = stockOpnameRepository,
            labShiftLogRepository = labShiftLogRepository,
            systemConfigRepository = systemConfigRepository,
            kbmExclusionRepository = kbmExclusionRepository
        )
    }

    val operableLabs = remember(labs, userProfile) {
        labs.filter { it.isActive && AccessPolicy.canOperateLab(userProfile, it) }
            .ifEmpty { labs.filter { AccessPolicy.canOperateLab(userProfile, it) } }
            .sortedBy { it.code }
    }
    val allowedLabCodes = remember(userProfile, operableLabs) {
        if (userProfile?.isPermanentCreatorWeb == true) null
        else operableLabs.map { it.code.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
    }
    val sortedRequests = remember(requests) {
        requests.sortedByDescending {
            it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
        }
    }

    val todayIso = remember { ScheduleTimeUtils.todayIsoDate() }
    val defaultSemesterRange = remember(todayIso) { ScheduleTimeUtils.defaultSemesterRange(todayIso) }
    val (currentYearDefault, currentMonthZeroDefault) = remember(todayIso) {
        ScheduleTimeUtils.yearMonthFromIsoDate(todayIso)
    }

    var selectedType by remember(initialType) { mutableStateOf(initialType) }
    var selectedLabCode by remember(initialLab, operableLabs, initialType) {
        val preselected = initialLab?.takeIf { target ->
            operableLabs.any { it.code.equals(target.code, true) }
        }?.code
        val defaultCode = when {
            preselected != null -> preselected
            initialType == ReportType.INVENTORY -> operableLabs.firstOrNull()?.code.orEmpty()
            operableLabs.size > 1 -> "ALL"
            else -> operableLabs.firstOrNull()?.code.orEmpty()
        }
        mutableStateOf(defaultCode)
    }
    var selectedRequestId by remember(initialRequest, sortedRequests) {
        mutableStateOf(initialRequest?.id ?: sortedRequests.firstOrNull()?.id.orEmpty())
    }

    val supportedIndividualTypes = remember(generatorDeps) {
        ReportType.INDIVIDUAL_TYPES.filter { generatorDeps.supportsReportType(it) }
    }
    var selectedCombinedTypes by remember(initialCombinedTypes, supportedIndividualTypes, sortedRequests) {
        val defaultSet = initialCombinedTypes?.filter { it in supportedIndividualTypes }?.toSet()
            ?: supportedIndividualTypes.filter { it != ReportType.PROCUREMENT || sortedRequests.isNotEmpty() }.toSet()
        mutableStateOf(defaultSet)
    }

    var includeConsumables by remember { mutableStateOf(true) }
    var includeWorkstations by remember { mutableStateOf(true) }
    var selectedMonth by remember(initialMonth) {
        mutableIntStateOf((initialMonth ?: (currentMonthZeroDefault + 1)).coerceIn(1, 12))
    }
    var selectedYear by remember(initialYear) {
        mutableIntStateOf(initialYear ?: currentYearDefault)
    }
    var startDateIso by remember(initialStartDateIso) {
        mutableStateOf(initialStartDateIso ?: defaultSemesterRange.first)
    }
    var endDateIso by remember(initialEndDateIso) {
        mutableStateOf(initialEndDateIso ?: defaultSemesterRange.second)
    }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    var selectedFormat by remember { mutableStateOf(ReportFormat.PDF) }

    val signerOptionsState = remember {
        mutableStateMapOf<SignerKey, SignerOption>().apply { putAll(defaultSignerOptions()) }
    }
    val loadedSignatures = remember { mutableStateMapOf<String, LoadedSignatureAsset>() }
    var isLoadingSignatures by remember { mutableStateOf(false) }
    var isGenerating by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    val trackerPrompt by ChosenComponentTracker.pendingPrompt.collectAsStateWithLifecycle()
    var generatedArtifact by remember { mutableStateOf<GeneratedReportArtifact?>(null) }
    var showInAppViewer by remember { mutableStateOf(false) }
    var isSavingArtifact by remember { mutableStateOf(false) }
    var isHandlingExit by remember { mutableStateOf(false) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    var pendingExitAction by remember { mutableStateOf(PostReportExitAction.CLOSE_DIALOG) }
    var lastBackPressMs by remember { mutableLongStateOf(0L) }
    var activeDeliveryPrompt by remember { mutableStateOf<PendingDeliveryPrompt?>(null) }

    val saveReportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(
            generatedArtifact?.let { DocumentViewerFileHelper.guessMimeType(it.file.name) } ?: "application/pdf"
        )
    ) { targetUri ->
        val artifact = generatedArtifact
        if (targetUri != null && artifact != null) {
            scope.launch {
                isSavingArtifact = true
                val writeRes = DocumentViewerFileHelper.writeFileToUri(context, artifact.file, targetUri)
                if (writeRes.isSuccess) {
                    val code = artifact.verificationCode
                    if (artifact.verificationRegistered && code.isNotBlank() && reportVerificationRepository != null) {
                        reportVerificationRepository.confirmDelivery(
                            verificationCode = code,
                            savedToDevice = true,
                            deliveryTarget = ReportVerificationRecord.TARGET_DEVICE_STORAGE
                        ).onFailure { err ->
                            Toast.makeText(context, err.message ?: "Gagal memperbarui status verifikasi.", Toast.LENGTH_LONG).show()
                        }
                    }
                    generatedArtifact = artifact.copy(
                        verificationStatus = ReportVerificationRecord.STATUS_ACTIVE,
                        savedToDevice = true,
                        deliveryTarget = ReportVerificationRecord.TARGET_DEVICE_STORAGE
                    )
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "Laporan tersimpan & kode verifikasi aktif.", "Report saved & verification code activated."),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        writeRes.exceptionOrNull()?.message ?: SimlabStrings.pick(lang, "Gagal menyimpan laporan.", "Failed to save report."),
                        Toast.LENGTH_LONG
                    ).show()
                }
                isSavingArtifact = false
            }
        }
    }

    fun requestPostReportExit(action: PostReportExitAction) {
        pendingExitAction = action
        showExitConfirmDialog = true
    }

    fun currentArtifactRequestTag(artifact: GeneratedReportArtifact): String {
        return if (artifact.verificationCode.isNotBlank()) "print_${artifact.verificationCode}" else "print_${artifact.file.name}"
    }

    DisposableEffect(lifecycleOwner, generatedArtifact?.verificationCode, showInAppViewer) {
        val observer = LifecycleEventObserver { _, event ->
            val artifact = generatedArtifact
            if (event == Lifecycle.Event.ON_RESUME && artifact != null && !showInAppViewer) {
                val pending = ChosenComponentTracker.pendingPrompt.value
                if (pending != null && pending.requestTag == currentArtifactRequestTag(artifact)) {
                    activeDeliveryPrompt = pending
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(trackerPrompt, generatedArtifact?.verificationCode, showInAppViewer) {
        val artifact = generatedArtifact
        val pending = trackerPrompt
        if (pending != null && artifact != null && !showInAppViewer &&
            pending.requestTag == currentArtifactRequestTag(artifact) &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        ) {
            activeDeliveryPrompt = pending
        }
    }

    BackHandler(enabled = generatedArtifact != null && !showInAppViewer && !isGenerating) {
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs <= 2000L) {
            lastBackPressMs = 0L
            requestPostReportExit(PostReportExitAction.CLOSE_DIALOG)
        } else {
            lastBackPressMs = now
            Toast.makeText(
                context,
                SimlabStrings.pick(lang, "Tekan kembali sekali lagi untuk keluar", "Press back again to exit"),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val currentUserId = userProfile?.id.orEmpty()
    val activeLab = remember(selectedLabCode, operableLabs) {
        if (selectedLabCode.isBlank() || selectedLabCode.equals("ALL", ignoreCase = true)) null
        else operableLabs.firstOrNull { it.code.equals(selectedLabCode, ignoreCase = true) }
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
                ReportType.PROCUREMENT -> activeRequest?.majorId.orEmpty()
                else -> effectiveLab?.effectiveMajorId().orEmpty()
            }.ifBlank { userProfile.assignedMajorId.trim() }
            val targetMajorCode = when (selectedType) {
                ReportType.PROCUREMENT -> activeRequest?.majorCode.orEmpty()
                else -> effectiveLab?.effectiveMajorCode().orEmpty()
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

    LaunchedEffect(currentUserId, selectedType, effectiveSignatory) {
        val fallback = SignerResolver.defaultOptionsForReport(selectedType, effectiveSignatory)
        val saved = appPreferencesRepository.getReportSignerOptions(currentUserId, selectedType, fallback)
        signerOptionsState.clear()
        signerOptionsState.putAll(saved)
    }

    val targetMajorIdForSigners = remember(effectiveLab, activeRequest, userProfile, selectedType) {
        when (selectedType) {
            ReportType.PROCUREMENT -> activeRequest?.majorId.orEmpty()
            else -> effectiveLab?.effectiveMajorId().orEmpty()
        }.ifBlank { userProfile?.assignedMajorId?.trim().orEmpty() }
    }
    val targetMajorCodeForSigners = remember(effectiveLab, activeRequest, userProfile, selectedType) {
        when (selectedType) {
            ReportType.PROCUREMENT -> activeRequest?.majorCode.orEmpty()
            else -> effectiveLab?.effectiveMajorCode().orEmpty()
        }.ifBlank { userProfile?.assignedMajorCode?.trim().orEmpty() }
    }

    val candidateUids = remember(
        selectedType,
        selectedCombinedTypes,
        effectiveLab,
        activeRequest,
        effectiveSignatory,
        targetMajorIdForSigners,
        targetMajorCodeForSigners
    ) {
        val overriddenSig = SignerResolver.applyPerReportOverrides(
            reportType = selectedType,
            signatory = effectiveSignatory,
            majorId = targetMajorIdForSigners,
            majorCode = targetMajorCodeForSigners
        )
        val kaprogUid = (
            SignerResolver.resolveKaprogPerson(overriddenSig, targetMajorIdForSigners, targetMajorCodeForSigners)
                ?: overriddenSig.kaprogSignatories["DEFAULT"]
                ?: overriddenSig.kaprogSignatories.values.firstOrNull()
            )?.uid.orEmpty()

        val uids = mutableListOf<String>()
        effectiveLab?.picUserId?.trim()?.takeIf { it.isNotBlank() }?.let { uids.add(it) }
        overriddenSig.headOfLabUid.trim().takeIf { it.isNotBlank() }?.let { uids.add(it) }
        kaprogUid.trim().takeIf { it.isNotBlank() }?.let { uids.add(it) }

        if (selectedType == ReportType.PROCUREMENT ||
            (selectedType == ReportType.COMBINED && ReportType.PROCUREMENT in selectedCombinedTypes)
        ) {
            activeRequest?.let { req ->
                req.createdBy.trim().takeIf { it.isNotBlank() }?.let { uids.add(it) }
                req.approvals[ProcurementWorkflow.STAGE_KEPALA_LAB]?.byUid?.trim()?.takeIf { it.isNotBlank() }?.let { uids.add(it) }
                req.approvals[ProcurementWorkflow.STAGE_KAPROG]?.byUid?.trim()?.takeIf { it.isNotBlank() }?.let { uids.add(it) }
            }
        }
        uids.distinct()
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
        generalInfo.timeZoneId,
        targetMajorIdForSigners,
        targetMajorCodeForSigners
    ) {
        when (selectedType) {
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
            else -> SignerResolver.resolveForReportType(
                reportType = selectedType,
                lab = effectiveLab,
                signatory = effectiveSignatory,
                options = currentOptions,
                signaturesByUid = loadedSignatures.toMap(),
                majorIdFallback = targetMajorIdForSigners,
                majorCodeFallback = targetMajorCodeForSigners
            )
        }
    }

    val includesInventory = selectedType == ReportType.INVENTORY ||
        (selectedType == ReportType.COMBINED && ReportType.INVENTORY in selectedCombinedTypes)
    val includesProcurement = selectedType == ReportType.PROCUREMENT ||
        (selectedType == ReportType.COMBINED && ReportType.PROCUREMENT in selectedCombinedTypes)
    val includesMaintenance = selectedType == ReportType.MAINTENANCE ||
        (selectedType == ReportType.COMBINED && ReportType.MAINTENANCE in selectedCombinedTypes)
    val includesLabBooking = selectedType == ReportType.LAB_BOOKING ||
        (selectedType == ReportType.COMBINED && ReportType.LAB_BOOKING in selectedCombinedTypes)
    val includesDateRange = selectedType.requiresDateRange() ||
        (selectedType == ReportType.COMBINED && selectedCombinedTypes.any { it.requiresDateRange() })

    val dateRangeError = remember(includesLabBooking, includesDateRange, startDateIso, endDateIso) {
        when {
            !includesDateRange -> null
            includesLabBooking -> ScheduleTimeUtils.validateSemesterRange(startDateIso, endDateIso)
            startDateIso.isNotBlank() && endDateIso.isNotBlank() && endDateIso < startDateIso ->
                "Tanggal selesai harus sama atau lebih besar dari tanggal mulai."
            else -> null
        }
    }

    val canGenerate = when (selectedType) {
        ReportType.INVENTORY -> activeLab != null || operableLabs.isNotEmpty()
        ReportType.PROCUREMENT -> activeRequest != null
        ReportType.COMBINED -> selectedCombinedTypes.isNotEmpty() &&
            (!includesProcurement || activeRequest != null) &&
            dateRangeError == null &&
            (activeLab != null || operableLabs.isNotEmpty())
        else -> generatorDeps.supportsReportType(selectedType) &&
            dateRangeError == null &&
            (activeLab != null || operableLabs.isNotEmpty())
    } && !isGenerating

    AlertDialog(
        onDismissRequest = {
            if (isGenerating || isSavingArtifact || isHandlingExit) return@AlertDialog
            if (generatedArtifact != null) {
                requestPostReportExit(PostReportExitAction.CLOSE_DIALOG)
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isGenerating && generatedArtifact == null,
            dismissOnClickOutside = !isGenerating && generatedArtifact == null,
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
                    GeneratedReportResultView(
                        artifact = artifact,
                        context = context,
                        lang = lang,
                        onOpenInAppViewer = { showInAppViewer = true },
                        onSaveToDevice = { saveReportLauncher.launch(artifact.file.name) },
                        isBusy = isSavingArtifact || isHandlingExit
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!lockTargetType) {
                            ReportTypeSelectorSection(
                                selectedType = selectedType,
                                isGenerating = isGenerating,
                                supportsType = { generatorDeps.supportsReportType(it) },
                                lang = lang,
                                onSelectType = { newType ->
                                    selectedType = newType
                                    if (newType != ReportType.INVENTORY && selectedLabCode.isBlank()) {
                                        selectedLabCode = if (operableLabs.size > 1) "ALL" else operableLabs.firstOrNull()?.code.orEmpty()
                                    }
                                }
                            )
                        }

                        if (selectedType == ReportType.COMBINED) {
                            CombinedReportSectionsSelector(
                                availableTypes = supportedIndividualTypes,
                                selectedTypes = selectedCombinedTypes,
                                hasProcurementRequests = sortedRequests.isNotEmpty(),
                                isGenerating = isGenerating,
                                lang = lang,
                                onToggleType = { t ->
                                    selectedCombinedTypes = if (t in selectedCombinedTypes) {
                                        selectedCombinedTypes - t
                                    } else {
                                        selectedCombinedTypes + t
                                    }
                                },
                                onToggleAll = {
                                    val selectable = supportedIndividualTypes.filter {
                                        it != ReportType.PROCUREMENT || sortedRequests.isNotEmpty()
                                    }.toSet()
                                    selectedCombinedTypes = if (selectable.isNotEmpty() && selectable.all { it in selectedCombinedTypes }) {
                                        emptySet()
                                    } else {
                                        selectable
                                    }
                                }
                            )
                        }

                        if (selectedType != ReportType.PROCUREMENT) {
                            ReportLabScopeSelector(
                                operableLabs = operableLabs,
                                selectedLabCode = selectedLabCode,
                                allowAllScope = selectedType != ReportType.INVENTORY || selectedLabCode.equals("ALL", ignoreCase = true) || operableLabs.size > 1,
                                isGenerating = isGenerating,
                                lang = lang,
                                onSelectLabCode = { selectedLabCode = it }
                            )
                        }

                        if (includesInventory) {
                            Text(
                                text = SimlabStrings.pick(lang, "Isi Laporan Inventaris", "Inventory Report Contents"),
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
                                        text = SimlabStrings.pick(lang, "B. Daftar Bahan Habis Pakai (BHP)", "B. Consumables List (BHP)"),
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
                                        text = SimlabStrings.pick(lang, "Lampiran A. Daftar Unit Workstation", "Appendix A. Workstation Units"),
                                        fontSize = 12.5.sp
                                    )
                                }
                            }
                        }

                        if (includesMaintenance) {
                            ReportMonthYearSelector(
                                selectedMonth = selectedMonth,
                                selectedYear = selectedYear,
                                isGenerating = isGenerating,
                                lang = lang,
                                onMonthChange = { selectedMonth = it },
                                onYearChange = { selectedYear = it }
                            )
                        }

                        if (includesDateRange) {
                            ReportDateRangeSelector(
                                startDateIso = startDateIso,
                                endDateIso = endDateIso,
                                isSemesterConstrained = includesLabBooking,
                                rangeError = dateRangeError,
                                todayIso = todayIso,
                                isGenerating = isGenerating,
                                lang = lang,
                                onApplyPresetRange = { s, e ->
                                    startDateIso = s
                                    endDateIso = e
                                },
                                onPickStartDate = { showStartDatePicker = true },
                                onPickEndDate = { showEndDatePicker = true }
                            )
                        }

                        if (includesProcurement) {
                            ReportProcurementRequestSelector(
                                requests = sortedRequests,
                                activeRequest = activeRequest,
                                canSwitchRequest = !lockTargetType || initialRequest == null,
                                isGenerating = isGenerating,
                                lang = lang,
                                onSelectRequest = { selectedRequestId = it.id }
                            )
                        }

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

                        if (selectedType == ReportType.PROCUREMENT) {
                            OutlinedButton(
                                enabled = !isGenerating && activeRequest != null,
                                onClick = {
                                    val req = activeRequest ?: return@OutlinedButton
                                    val actor = userProfile?.name.orEmpty().ifBlank { userProfile?.email.orEmpty().ifBlank { "Lab Manager" } }
                                    ExcelExportHelper.exportProcurementRequest(
                                        context = context,
                                        request = req,
                                        actorName = actor,
                                        language = lang
                                    ).onSuccess {
                                        Toast.makeText(
                                            context,
                                            SimlabStrings.pick(lang, "Ekspor Excel (.xlsx) berhasil.", "Excel (.xlsx) export succeeded."),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }.onFailure { err ->
                                        errorMessage = SimlabStrings.localizeMessage(err.message, lang)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_export_procurement_excel_from_print")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = SimlabStrings.pick(lang, "Ekspor Excel (.xlsx)", "Export Excel (.xlsx)"),
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        HorizontalDivider()

                        ReportSignerControlsSection(
                            resolvedSigners = resolvedSigners,
                            isLoadingSignatures = isLoadingSignatures,
                            isGenerating = isGenerating,
                            reduceMotion = reduceMotion,
                            lang = lang,
                            onUpdateOption = { key, transform ->
                                val prev = signerOptionsState[key] ?: SignerOption()
                                signerOptionsState[key] = transform(prev)
                            }
                        )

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
                                val verificationCode = ReportVerificationRepository.generateVerificationCode()
                                val signerSummary = buildSignerSummary(resolvedSigners)

                                val expectedDocNo = computeExpectedDocNo(
                                    type = selectedType,
                                    labCode = effectiveLab?.code,
                                    activeRequest = activeRequest,
                                    selectedMonth = selectedMonth,
                                    selectedYear = selectedYear,
                                    nowMs = nowMs,
                                    timeZoneId = generalInfo.timeZoneId
                                )
                                val verifyQrBytes = generateQrPngBytes(
                                    QrCodeUtils.encodeDocQrPayload(verificationCode, expectedDocNo),
                                    320
                                )

                                val spec = buildReportSpec(
                                    params = ReportBuildRequestParams(
                                        targetType = selectedType,
                                        effectiveLab = effectiveLab,
                                        activeRequest = activeRequest,
                                        allLabs = labs,
                                        allowedLabCodes = allowedLabCodes,
                                        majors = majors,
                                        generalInfo = generalInfo,
                                        logoBytes = logoBytes,
                                        selectedFormat = selectedFormat,
                                        currentOptions = currentOptions,
                                        resolvedSigners = resolvedSigners,
                                        nowMs = nowMs,
                                        printedByName = actor.name.ifBlank { actor.email },
                                        verificationCode = verificationCode,
                                        verifyQrBytes = verifyQrBytes,
                                        includeConsumables = includeConsumables,
                                        includeWorkstations = includeWorkstations,
                                        selectedMonth = selectedMonth,
                                        selectedYear = selectedYear,
                                        startDateIso = startDateIso,
                                        endDateIso = endDateIso,
                                        combinedTypes = selectedCombinedTypes,
                                        operationalPolicy = SystemPoliciesRepository.getCachedOperationalPolicyStatic(context)
                                    ),
                                    deps = generatorDeps
                                )

                                val file = ReportFileHelper.generateReportFile(context, spec.document, spec.fileName, selectedFormat)
                                val sha256 = ReportVerificationRepository.computeSha256Hex(file)
                                val regRes = reportVerificationRepository?.registerVerification(
                                    ReportVerificationRecord(
                                        id = verificationCode,
                                        verificationCode = verificationCode,
                                        docNo = spec.docNo,
                                        reportType = spec.type.code,
                                        format = selectedFormat.name,
                                        fileName = file.name,
                                        fileSha256 = sha256,
                                        labId = spec.labId,
                                        labName = spec.labName,
                                        majorId = spec.majorId,
                                        majorCode = spec.majorCode,
                                        title = spec.title,
                                        issuedByUid = actor.id,
                                        issuedByName = actor.name.ifBlank { actor.email },
                                        issuedByRole = actor.role,
                                        issuedAtMs = nowMs,
                                        signerSummary = signerSummary,
                                        itemCount = spec.itemCount,
                                        verificationStatus = ReportVerificationRecord.STATUS_PENDING
                                    )
                                )
                                logReportAudit(
                                    auditRepository = auditRepository,
                                    actor = actor,
                                    typeLabel = spec.typeLabel,
                                    format = selectedFormat,
                                    docNo = spec.docNo,
                                    verificationCode = verificationCode,
                                    labId = spec.labId,
                                    majorId = spec.majorId,
                                    majorCode = spec.majorCode,
                                    resolvedSigners = resolvedSigners
                                )
                                GeneratedReportArtifact(
                                    file = file,
                                    format = selectedFormat,
                                    docNo = spec.docNo,
                                    document = spec.document,
                                    verificationCode = verificationCode,
                                    verificationRegistered = regRes?.isSuccess == true,
                                    verificationError = regRes?.exceptionOrNull()?.message,
                                    verificationStatus = ReportVerificationRecord.STATUS_PENDING
                                )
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
                    enabled = !isSavingArtifact && !isHandlingExit,
                    onClick = { requestPostReportExit(PostReportExitAction.ADJUST_OPTIONS) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(SimlabStrings.pick(lang, "Ubah Pengaturan", "Adjust Options"))
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isGenerating && !isSavingArtifact && !isHandlingExit,
                onClick = {
                    if (generatedArtifact != null) {
                        requestPostReportExit(PostReportExitAction.CLOSE_DIALOG)
                    } else {
                        onDismiss()
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(
                    if (generatedArtifact != null) SimlabStrings.close(lang) else SimlabStrings.cancel(lang)
                )
            }
        }
    )

    if (showStartDatePicker) {
        MaterialCalendarDatePickerModal(startDateIso, { showStartDatePicker = false }) { chosenIso, _, _, _ ->
            startDateIso = chosenIso
            if (endDateIso < chosenIso) endDateIso = chosenIso
            showStartDatePicker = false
        }
    }
    if (showEndDatePicker) {
        MaterialCalendarDatePickerModal(endDateIso, { showEndDatePicker = false }) { chosenIso, _, _, _ ->
            endDateIso = chosenIso
            showEndDatePicker = false
        }
    }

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
                ReportFileHelper.shareReport(
                    context = context,
                    file = viewerArtifact.file,
                    format = viewerArtifact.format,
                    subject = viewerArtifact.docNo,
                    language = lang,
                    verificationCode = viewerArtifact.verificationCode,
                    requestTag = currentArtifactRequestTag(viewerArtifact)
                ).onFailure { err ->
                    Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                }
            },
            onOpenExternal = { selectedViewer ->
                ReportFileHelper.openInExternalViewer(
                    context = context,
                    file = viewerArtifact.file,
                    format = viewerArtifact.format,
                    targetPackageName = selectedViewer?.packageName,
                    language = lang,
                    verificationCode = viewerArtifact.verificationCode,
                    requestTag = currentArtifactRequestTag(viewerArtifact)
                ).onFailure { err ->
                    Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                }
            },
            verificationCode = viewerArtifact.verificationCode,
            isVerificationPending = viewerArtifact.verificationRegistered && !viewerArtifact.isConfirmedActive,
            needsDeviceSave = !viewerArtifact.isConfirmedActive,
            onDeviceSaveConfirmed = {
                val cur = generatedArtifact ?: return@ReportInAppViewerDialog
                generatedArtifact = cur.copy(
                    verificationStatus = ReportVerificationRecord.STATUS_ACTIVE,
                    savedToDevice = true,
                    deliveryTarget = ReportVerificationRecord.TARGET_DEVICE_STORAGE
                )
                if (cur.verificationRegistered && cur.verificationCode.isNotBlank() && reportVerificationRepository != null) {
                    scope.launch {
                        reportVerificationRepository.confirmDelivery(
                            verificationCode = cur.verificationCode,
                            savedToDevice = true,
                            deliveryTarget = ReportVerificationRecord.TARGET_DEVICE_STORAGE
                        ).onFailure { err ->
                            Toast.makeText(context, err.message ?: "Gagal memperbarui status verifikasi.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
            onDeliveryConfirmed = { kind, target ->
                val cur = generatedArtifact ?: return@ReportInAppViewerDialog
                val isShare = kind == DeliveryActionKind.SHARE
                generatedArtifact = cur.copy(
                    verificationStatus = ReportVerificationRecord.STATUS_ACTIVE,
                    sharedConfirmed = cur.sharedConfirmed || isShare,
                    openedExternally = cur.openedExternally || !isShare,
                    deliveryTarget = target
                )
                if (cur.verificationRegistered && cur.verificationCode.isNotBlank() && reportVerificationRepository != null) {
                    scope.launch {
                        reportVerificationRepository.confirmDelivery(
                            verificationCode = cur.verificationCode,
                            sharedConfirmed = isShare,
                            openedExternally = !isShare,
                            deliveryTarget = target
                        ).onFailure { err ->
                            Toast.makeText(context, err.message ?: "Gagal memperbarui status verifikasi.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            },
            onDiscardPendingVerification = {
                val cur = generatedArtifact
                if (cur != null && cur.verificationRegistered && !cur.isConfirmedActive && cur.verificationCode.isNotBlank()) {
                    reportVerificationRepository?.deletePendingVerification(cur.verificationCode)
                }
                showInAppViewer = false
                generatedArtifact = null
                onDismiss()
            },
            onDismiss = { showInAppViewer = false }
        )
    }

    val exitArtifact = generatedArtifact
    if (showExitConfirmDialog && exitArtifact != null) {
        val needsSave = !exitArtifact.isConfirmedActive
        val hasPending = exitArtifact.verificationRegistered && !exitArtifact.isConfirmedActive
        DocumentExitConfirmationDialog(
            isDirty = false,
            needsDeviceSave = needsSave,
            hasPendingVerification = hasPending,
            isOfficialVerifiedReport = exitArtifact.verificationCode.isNotBlank(),
            isBusy = isHandlingExit || isSavingArtifact,
            onCancel = { showExitConfirmDialog = false },
            onSaveAction = {
                showExitConfirmDialog = false
                saveReportLauncher.launch(exitArtifact.file.name)
            },
            onConfirmExit = {
                val action = pendingExitAction
                scope.launch {
                    isHandlingExit = true
                    if (hasPending && exitArtifact.verificationCode.isNotBlank()) {
                        reportVerificationRepository?.deletePendingVerification(exitArtifact.verificationCode)
                            ?.onFailure { err ->
                                Toast.makeText(context, err.message ?: "Gagal menghapus draf verifikasi.", Toast.LENGTH_SHORT).show()
                            }
                    }
                    isHandlingExit = false
                    showExitConfirmDialog = false
                    showInAppViewer = false
                    when (action) {
                        PostReportExitAction.ADJUST_OPTIONS -> generatedArtifact = null
                        PostReportExitAction.CLOSE_DIALOG -> {
                            generatedArtifact = null
                            onDismiss()
                        }
                    }
                }
            }
        )
    }

    val deliveryPrompt = activeDeliveryPrompt
    if (deliveryPrompt != null && exitArtifact != null) {
        DeliveryConfirmationDialog(
            prompt = deliveryPrompt,
            isBusy = isSavingArtifact,
            onNotYet = {
                activeDeliveryPrompt = null
                ChosenComponentTracker.clearPrompt()
            },
            onConfirm = {
                val formattedTarget = ChosenComponentTracker.formatDeliveryTargetForStorage(
                    deliveryPrompt.targetLabel,
                    deliveryPrompt.targetPackage
                )
                val isShare = deliveryPrompt.kind == DeliveryActionKind.SHARE
                activeDeliveryPrompt = null
                ChosenComponentTracker.clearPrompt()
                generatedArtifact = exitArtifact.copy(
                    verificationStatus = ReportVerificationRecord.STATUS_ACTIVE,
                    sharedConfirmed = exitArtifact.sharedConfirmed || isShare,
                    openedExternally = exitArtifact.openedExternally || !isShare,
                    deliveryTarget = formattedTarget
                )
                if (exitArtifact.verificationRegistered && exitArtifact.verificationCode.isNotBlank() && reportVerificationRepository != null) {
                    scope.launch {
                        reportVerificationRepository.confirmDelivery(
                            verificationCode = exitArtifact.verificationCode,
                            sharedConfirmed = isShare,
                            openedExternally = !isShare,
                            deliveryTarget = formattedTarget
                        ).onFailure { err ->
                            Toast.makeText(context, err.message ?: "Gagal memperbarui status verifikasi.", Toast.LENGTH_LONG).show()
                        }
                    }
                }
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Status verifikasi diaktifkan (ACTIVE).", "Verification status activated (ACTIVE)."),
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
    }
}
