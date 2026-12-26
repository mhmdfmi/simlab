package com.example.ui.navigation

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.application.ReminderSyncCoordinator
import com.example.application.SimlabAppUiState
import com.example.application.SimlabAppViewModel
import com.example.data.model.inventory.Asset
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.shared.SimlabRepositories
import com.example.domain.legal.LegalInstitutionInfo
import com.example.domain.shared.AccessPolicy
import com.example.domain.reporting.ReportSignatoryLinker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext
import com.example.ui.components.shared.SecureScreenEffect
import com.example.ui.screens.settings.AboutAndGuidesScreen
import com.example.ui.screens.dashboard.AnalyticsScreen
import com.example.ui.screens.governance.AuditTrailScreen
import com.example.ui.screens.governance.BackupRestoreScreen
import com.example.ui.screens.governance.BulkImportScreen
import com.example.ui.screens.master.CategoriesManagementScreen
import com.example.ui.screens.inventory.ConsumablesScreen
import com.example.ui.screens.inventory.DamageReportScreen
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.governance.DataHealthScreen
import com.example.ui.screens.documents.DocumentManagementScreen
import com.example.ui.screens.documents.DocumentsScreen
import com.example.ui.screens.inventory.EquipmentLoanScreen
import com.example.ui.screens.documents.GlobalAnnouncementsScreen
import com.example.ui.screens.inventory.InventoryScreen
import com.example.ui.screens.booking.LabBookingScreen
import com.example.ui.screens.inventory.LabShiftLogScreen
import com.example.ui.screens.inventory.MaintenanceScreen
import com.example.ui.screens.legal.LegalAndPoliciesScreen
import com.example.ui.screens.notification.NotificationCenterScreen
import com.example.ui.screens.notification.NotificationDiagnosticsSubScreen
import com.example.ui.screens.notification.NotificationQuietHoursScreen
import com.example.ui.screens.notification.NotificationScheduleSubScreen
import com.example.ui.screens.notification.NotificationSettingsHubScreen
import com.example.ui.screens.notification.NotificationSoundSubScreen
import com.example.ui.screens.reporting.OfficialReportsScreen
import com.example.ui.screens.settings.PreferencesSettingsScreen
import com.example.ui.screens.procurement.ProcurementScreen
import com.example.ui.screens.access.ProfileScreen
import com.example.ui.screens.master.RoomsManagementScreen
import com.example.ui.screens.booking.ScheduleScreen
import com.example.ui.screens.master.SchoolClassesMajorsManagementScreen
import com.example.ui.screens.master.SchoolPersonnelManagementScreen
import com.example.ui.screens.master.SchoolSubjectsManagementScreen
import com.example.ui.screens.access.SecurityAuditRadarScreen
import com.example.ui.screens.access.SecuritySettingsScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.inventory.StockOpnameScreen
import com.example.ui.screens.settings.StorageAndOfflineSyncScreen
import com.example.ui.screens.settings.SystemGeneralInfoScreen
import com.example.ui.screens.settings.SystemMaintenanceModeScreen
import com.example.ui.screens.settings.SystemNumberingQrPolicyScreen
import com.example.ui.screens.settings.SystemOperationalPolicyScreen
import com.example.ui.screens.reporting.SystemReportSignatoryScreen
import com.example.ui.screens.settings.SystemSettingsScreen
import com.example.ui.screens.access.UserManagementScreen
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion
import com.example.ui.theme.SimlabStrings
import com.example.worker.LabReminderNotificationDispatcher

private val SENSITIVE_CAPTURE_GUARDED_DESTINATIONS = setOf(
    SimlabNavDestination.USERS,
    SimlabNavDestination.BACKUP_RESTORE,
    SimlabNavDestination.AUDIT,
    SimlabNavDestination.PROFILE,
    SimlabNavDestination.SECURITY_SETTINGS,
    SimlabNavDestination.SECURITY_AUDIT_RADAR,
    SimlabNavDestination.DOCUMENTS,
    SimlabNavDestination.DATA_HEALTH,
    SimlabNavDestination.NOTIFICATION_DIAGNOSTICS,
    SimlabNavDestination.SYSTEM_REPORT_SIGNATORY
)

@Composable
fun SimlabNavRouter(
    currentDestination: SimlabNavDestination,
    subScreenReturnTarget: SimlabNavDestination,
    selectedLabId: String,
    userProfile: UserProfile?,
    uiState: SimlabAppUiState,
    appPreferences: AppPreferences = AppPreferences(),
    isReadOnlyMaintenance: Boolean = false,
    appViewModel: SimlabAppViewModel,
    repositories: SimlabRepositories,
    onSelectLab: (String) -> Unit,
    onNavigate: (SimlabNavDestination) -> Unit,
    onNavigateWithReturn: (destination: SimlabNavDestination, returnTarget: SimlabNavDestination) -> Unit,
    onOpenQrScanner: () -> Unit = {},
    highlightedInventoryAssetId: String? = null,
    onConsumeHighlightedInventoryAsset: () -> Unit = {},
    prefilledLoanAsset: Asset? = null,
    onConsumePrefilledLoanAsset: () -> Unit = {},
    prefilledReportAsset: Asset? = null,
    onConsumePrefilledReportAsset: () -> Unit = {},
    prefilledMaintenanceAsset: Asset? = null,
    onConsumePrefilledMaintenanceAsset: () -> Unit = {},
    prefilledBookingLab: com.example.data.model.shared.Lab? = null,
    onConsumePrefilledBookingLab: () -> Unit = {},
    onCheckAppUpdates: () -> Unit = {},
    onSignOutComplete: () -> Unit,
    sharedSchoolLogoBase64: String? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val reduceMotion = LocalReduceMotion.current
    val cachedSchoolLogoFallback by produceState(
        initialValue = "",
        sharedSchoolLogoBase64 == null,
        repositories.systemConfigRepository,
        context
    ) {
        if (sharedSchoolLogoBase64 == null) {
            value = withContext(Dispatchers.IO) {
                repositories.systemConfigRepository.getCachedSchoolLogoBase64(context)
            }
        }
    }
    val schoolLogoFlow = remember(sharedSchoolLogoBase64 == null, repositories.systemConfigRepository, context) {
        if (sharedSchoolLogoBase64 != null) emptyFlow()
        else repositories.systemConfigRepository.observeSchoolLogoBase64(context)
    }
    val observedSchoolLogo by schoolLogoFlow.collectAsStateWithLifecycle(initialValue = "")
    val schoolLogoBase64 = sharedSchoolLogoBase64 ?: observedSchoolLogo.ifBlank { cachedSchoolLogoFallback }

    LaunchedEffect(currentDestination, userProfile, lang) {
        if (
            userProfile != null &&
            currentDestination != SimlabNavDestination.DASHBOARD &&
            !AccessPolicy.canSee(currentDestination, userProfile)
        ) {
            Toast.makeText(
                context,
                SimlabStrings.pick(
                    lang,
                    "Menu ini tidak tersedia untuk peran Anda.",
                    "This screen is not available for your role."
                ),
                Toast.LENGTH_SHORT
            ).show()
            onNavigate(SimlabNavDestination.DASHBOARD)
        }
    }

    val isVerifiedGlobalCreator = userProfile?.hasVerifiedGlobalCreatorToken == true
    val latestUserProfile by rememberUpdatedState(userProfile)
    val latestUiState by rememberUpdatedState(uiState)
    LaunchedEffect(isVerifiedGlobalCreator, repositories) {
        if (!isVerifiedGlobalCreator) return@LaunchedEffect
        combine(
            repositories.userRepository.observeAllUsers(),
            snapshotFlow { Triple(latestUiState.allLabs, latestUiState.majors, latestUiState.reportSignatory) }
        ) { allUsers, (labsSnapshot, majorsSnapshot, sigSnapshot) ->
            Triple(allUsers, labsSnapshot to majorsSnapshot, sigSnapshot)
        }
            .distinctUntilChanged()
            .collect { (allUsers, labsAndMajors, sigSnapshot) ->
                if (allUsers.isEmpty()) return@collect
                val (labsSnapshot, majorsSnapshot) = labsAndMajors
                val actor = latestUserProfile ?: return@collect
                val reconciledSig = ReportSignatoryLinker.reconcileSignatory(
                    current = sigSnapshot,
                    majors = majorsSnapshot,
                    users = allUsers
                )
                if (ReportSignatoryLinker.hasSignatoryChanges(sigSnapshot, reconciledSig)) {
                    repositories.systemPoliciesRepository.updateReportSignatory(
                        signatory = reconciledSig,
                        actorId = actor.id,
                        actorName = actor.name.ifBlank { actor.email },
                        context = context
                    )
                }
                labsSnapshot.forEach { lab ->
                    val reconciledLab = ReportSignatoryLinker.reconcileLabManager(lab, allUsers)
                    if (ReportSignatoryLinker.hasLabManagerChanges(lab, reconciledLab)) {
                        repositories.labRepository.updateLabManagerLink(
                            code = lab.code,
                            picUserId = reconciledLab.picUserId,
                            picName = reconciledLab.picName,
                            picNip = reconciledLab.picNip,
                            picPosition = reconciledLab.picPosition
                        )
                    }
                }
            }
    }

    SecureScreenEffect(
        enabled = appPreferences.screenCaptureProtectionEnabled &&
            currentDestination in SENSITIVE_CAPTURE_GUARDED_DESTINATIONS
    )

    val saveableStateHolder = rememberSaveableStateHolder()
    var activeNonTabRoute by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(currentDestination, reduceMotion) {
        val prevRoute = activeNonTabRoute
        val nextNonTabRoute = if (currentDestination.inBottomNav) null else currentDestination.route
        activeNonTabRoute = nextNonTabRoute
        if (prevRoute != null && prevRoute != nextNonTabRoute) {
            if (!reduceMotion) delay(160L)
            saveableStateHolder.removeState(prevRoute)
        }
    }

    AnimatedContent(
        targetState = currentDestination,
        transitionSpec = {
            if (reduceMotion) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                val switchingTopTabs = initialState.inBottomNav && targetState.inBottomNav
                if (switchingTopTabs) {
                    (fadeIn(tween(durationMillis = 190, easing = FastOutSlowInEasing)) +
                        scaleIn(initialScale = 0.982f, animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(durationMillis = 110))
                } else {
                    (fadeIn(tween(durationMillis = 210, easing = FastOutSlowInEasing)) +
                        slideInVertically(
                            initialOffsetY = { fullHeight -> (fullHeight / 28).coerceIn(14, 48) },
                            animationSpec = tween(durationMillis = 230, easing = FastOutSlowInEasing)
                        ) +
                        scaleIn(initialScale = 0.988f, animationSpec = tween(durationMillis = 210, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(durationMillis = 115))
                }
            }
        },
        label = "simlab_screen_transition"
    ) { dest ->
        saveableStateHolder.SaveableStateProvider(key = dest.route) {
        when (dest) {
            SimlabNavDestination.DASHBOARD -> DashboardScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                onLabSelected = onSelectLab,
                inventoryRepository = repositories.inventoryRepository,
                bookingRepository = repositories.bookingRepository,
                loanRepository = repositories.loanRepository,
                damageReportRepository = repositories.damageReportRepository,
                documentRepository = repositories.documentRepository,
                auditRepository = repositories.auditRepository,
                systemConfigRepository = repositories.systemConfigRepository,
                onNavigate = onNavigate,
                onOpenQrScanner = onOpenQrScanner,
                reminderSummary = uiState.reminderSummary,
                sharedAssets = uiState.sharedAssets,
                sharedBookings = uiState.sharedBookings,
                sharedLoans = uiState.sharedLoans,
                sharedReports = uiState.sharedReports,
                sharedIsDummyCleaned = uiState.isDummyCleaned,
                sharedOperationalHours = uiState.operationalHours,
                sharedGeneralInfo = uiState.generalInfo,
                sharedConsumables = uiState.sharedConsumables,
                sharedAnnouncements = uiState.sharedAnnouncements,
                sharedCloudSyncStatus = uiState.cloudSyncStatus,
                sharedPushConfig = uiState.pushConfig,
                sharedSchoolLogoBase64 = schoolLogoBase64
            )
            SimlabNavDestination.ANALYTICS -> AnalyticsScreen(
                userProfile = userProfile,
                majors = uiState.majors,
                analyticsSummary = uiState.analyticsSummary,
                selectedPeriod = uiState.analyticsPeriod,
                selectedMajorId = uiState.analyticsMajorFilterId,
                onPeriodSelected = { appViewModel.setAnalyticsPeriod(it) },
                onMajorSelected = { appViewModel.setAnalyticsMajorFilter(it) }
            )
            SimlabNavDestination.INVENTORY -> InventoryScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                inventoryRepository = repositories.inventoryRepository,
                categoryRepository = repositories.categoryRepository,
                auditRepository = repositories.auditRepository,
                loanRepository = repositories.loanRepository,
                onNavigateToCategories = {
                    onNavigateWithReturn(SimlabNavDestination.CATEGORIES, SimlabNavDestination.INVENTORY)
                },
                onOpenQrScanner = onOpenQrScanner,
                highlightedAssetId = highlightedInventoryAssetId,
                onConsumeHighlightedAsset = onConsumeHighlightedInventoryAsset,
                schoolName = uiState.generalInfo.schoolName,
                sharedAssets = uiState.sharedAssets,
                sharedLoans = uiState.sharedLoans,
                sharedCategories = uiState.categories,
                sharedWorkstations = uiState.sharedWorkstations,
                workstationRepository = repositories.workstationRepository,
                sharedReports = uiState.sharedReports,
                sharedMaintenanceTasks = uiState.sharedMaintenanceTasks,
                sharedOpnameSessions = uiState.sharedOpnameSessions,
                defaultViewMode = appPreferences.defaultViewMode,
                isReadOnlyMaintenance = isReadOnlyMaintenance,
                numberingQrPolicy = uiState.numberingQrPolicy,
                reportSignatory = uiState.reportSignatory,
                majors = uiState.majors,
                consumableRepository = repositories.consumableRepository,
                reportSignatureRepository = repositories.reportSignatureRepository,
                appPreferencesRepository = repositories.appPreferencesRepository,
                generalInfo = uiState.generalInfo,
                schoolLogoBase64 = schoolLogoBase64,
                reportVerificationRepository = repositories.reportVerificationRepository
            )
            SimlabNavDestination.CONSUMABLES -> ConsumablesScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                consumables = uiState.sharedConsumables,
                consumableLogs = uiState.sharedConsumableLogs,
                consumableRepository = repositories.consumableRepository,
                auditRepository = repositories.auditRepository,
                categories = uiState.categories,
                defaultViewMode = appPreferences.defaultViewMode,
                defaultMinStock = uiState.operationalPolicy.defaultConsumableMinStock,
                isReadOnlyMaintenance = isReadOnlyMaintenance
            )
            SimlabNavDestination.SHIFT_LOGBOOK -> LabShiftLogScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                shiftLogs = uiState.sharedShiftLogs,
                shiftLogRepository = repositories.labShiftLogRepository,
                auditRepository = repositories.auditRepository,
                defaultViewMode = appPreferences.defaultViewMode,
                isReadOnlyMaintenance = isReadOnlyMaintenance
            )
            SimlabNavDestination.BOOKING -> LabBookingScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                bookingRepository = repositories.bookingRepository,
                systemConfigRepository = repositories.systemConfigRepository,
                auditRepository = repositories.auditRepository,
                schoolPersonnel = uiState.personnel,
                schoolClasses = uiState.classes,
                schoolMajors = uiState.majors,
                sharedBookings = uiState.sharedBookings,
                sharedOperationalHours = uiState.operationalHours,
                sharedAssets = uiState.sharedAssets,
                defaultViewMode = appPreferences.defaultViewMode,
                isReadOnlyMaintenance = isReadOnlyMaintenance,
                operationalPolicy = uiState.operationalPolicy,
                kbmExclusionRepository = repositories.kbmExclusionRepository,
                sharedKbmExclusions = uiState.sharedKbmExclusions,
                prefilledLab = prefilledBookingLab,
                onConsumePrefilledLab = onConsumePrefilledBookingLab,
                onOpenOperationalPolicy = if (AccessPolicy.canSee(SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY, userProfile)) {
                    { onNavigateWithReturn(SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY, SimlabNavDestination.BOOKING) }
                } else null,
                schoolName = uiState.generalInfo.schoolName,
                numberingQrPolicy = uiState.numberingQrPolicy,
                reportSignatory = uiState.reportSignatory
            )
            SimlabNavDestination.SCHEDULE -> ScheduleScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                bookingRepository = repositories.bookingRepository,
                systemConfigRepository = repositories.systemConfigRepository,
                auditRepository = repositories.auditRepository,
                schoolPersonnel = uiState.personnel,
                schoolClasses = uiState.classes,
                schoolSubjects = uiState.subjects,
                sharedBookings = uiState.sharedBookings,
                sharedOperationalHours = uiState.operationalHours,
                isReadOnlyMaintenance = isReadOnlyMaintenance,
                kbmExclusionRepository = repositories.kbmExclusionRepository,
                sharedKbmExclusions = uiState.sharedKbmExclusions,
                operationalPolicy = uiState.operationalPolicy,
                onOpenOperationalPolicy = if (AccessPolicy.canSee(SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY, userProfile)) {
                    { onNavigateWithReturn(SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY, SimlabNavDestination.SCHEDULE) }
                } else null
            )
            SimlabNavDestination.LOAN -> EquipmentLoanScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                loanRepository = repositories.loanRepository,
                inventoryRepository = repositories.inventoryRepository,
                auditRepository = repositories.auditRepository,
                schoolPersonnel = uiState.personnel,
                schoolClasses = uiState.classes,
                schoolMajors = uiState.majors,
                sharedLoans = uiState.sharedLoans,
                sharedAssets = uiState.sharedAssets,
                prefilledAsset = prefilledLoanAsset,
                onConsumePrefilledAsset = onConsumePrefilledLoanAsset,
                defaultViewMode = appPreferences.defaultViewMode,
                isReadOnlyMaintenance = isReadOnlyMaintenance,
                operationalPolicy = uiState.operationalPolicy,
                sharedWorkstations = uiState.sharedWorkstations,
                schoolName = uiState.generalInfo.schoolName,
                numberingQrPolicy = uiState.numberingQrPolicy,
                reportSignatory = uiState.reportSignatory
            )
            SimlabNavDestination.DOCUMENTS -> DocumentsScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                documentRepository = repositories.documentRepository,
                documentPolicyRepository = repositories.documentPolicyRepository,
                auditRepository = repositories.auditRepository,
                onNavigateToDocumentManagement = {
                    onNavigateWithReturn(SimlabNavDestination.DOCUMENT_MANAGEMENT, SimlabNavDestination.DOCUMENTS)
                },
                majors = uiState.majors,
                isReadOnlyMaintenance = isReadOnlyMaintenance
            )
            SimlabNavDestination.REPORTS -> DamageReportScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                damageReportRepository = repositories.damageReportRepository,
                auditRepository = repositories.auditRepository,
                sharedReports = uiState.sharedReports,
                sharedAssets = uiState.sharedAssets,
                sharedWorkstations = uiState.sharedWorkstations,
                sharedLoans = uiState.sharedLoans,
                prefilledAsset = prefilledReportAsset,
                onConsumePrefilledAsset = onConsumePrefilledReportAsset,
                defaultViewMode = appPreferences.defaultViewMode,
                isReadOnlyMaintenance = isReadOnlyMaintenance
            )
            SimlabNavDestination.PROCUREMENT -> ProcurementScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                majors = uiState.majors,
                categories = uiState.categories,
                selectedLabId = selectedLabId,
                procurementRepository = repositories.procurementRepository,
                sharedProcurementRequests = uiState.sharedProcurementRequests,
                isReadOnlyMaintenance = isReadOnlyMaintenance,
                generalInfo = uiState.generalInfo,
                reportSignatory = uiState.reportSignatory,
                schoolLogoBase64 = schoolLogoBase64,
                inventoryRepository = repositories.inventoryRepository,
                consumableRepository = repositories.consumableRepository,
                workstationRepository = repositories.workstationRepository,
                reportSignatureRepository = repositories.reportSignatureRepository,
                appPreferencesRepository = repositories.appPreferencesRepository,
                auditRepository = repositories.auditRepository,
                reportVerificationRepository = repositories.reportVerificationRepository,
                operationalPolicy = uiState.operationalPolicy
            )
            SimlabNavDestination.STOCK_OPNAME -> StockOpnameScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                stockOpnameRepository = repositories.stockOpnameRepository,
                inventoryRepository = repositories.inventoryRepository,
                auditRepository = repositories.auditRepository,
                sharedOpnameSessions = uiState.sharedOpnameSessions,
                sharedAssets = uiState.sharedAssets,
                generalInfo = uiState.generalInfo,
                defaultViewMode = appPreferences.defaultViewMode,
                isReadOnlyMaintenance = isReadOnlyMaintenance
            )
            SimlabNavDestination.MAINTENANCE -> MaintenanceScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                selectedLabId = selectedLabId,
                maintenanceRepository = repositories.maintenanceRepository,
                inventoryRepository = repositories.inventoryRepository,
                auditRepository = repositories.auditRepository,
                sharedMaintenanceTasks = uiState.sharedMaintenanceTasks,
                sharedAssets = uiState.sharedAssets,
                sharedWorkstations = uiState.sharedWorkstations,
                prefilledAsset = prefilledMaintenanceAsset,
                onConsumePrefilledAsset = onConsumePrefilledMaintenanceAsset,
                defaultViewMode = appPreferences.defaultViewMode,
                isReadOnlyMaintenance = isReadOnlyMaintenance,
                majors = uiState.majors,
                generalInfo = uiState.generalInfo,
                reportSignatory = uiState.reportSignatory,
                schoolLogoBase64 = schoolLogoBase64,
                consumableRepository = repositories.consumableRepository,
                workstationRepository = repositories.workstationRepository,
                reportSignatureRepository = repositories.reportSignatureRepository,
                appPreferencesRepository = repositories.appPreferencesRepository,
                reportVerificationRepository = repositories.reportVerificationRepository
            )
            SimlabNavDestination.AUDIT -> AuditTrailScreen(
                selectedLabId = selectedLabId,
                auditRepository = repositories.auditRepository,
                userProfile = userProfile,
                defaultViewMode = appPreferences.defaultViewMode
            )
            SimlabNavDestination.OFFICIAL_REPORTS -> OfficialReportsScreen(
                userProfile = userProfile,
                labs = uiState.allLabs,
                majors = uiState.majors,
                selectedLabId = selectedLabId,
                sharedProcurementRequests = uiState.sharedProcurementRequests,
                generalInfo = uiState.generalInfo,
                reportSignatory = uiState.reportSignatory,
                schoolLogoBase64 = schoolLogoBase64,
                inventoryRepository = repositories.inventoryRepository,
                consumableRepository = repositories.consumableRepository,
                workstationRepository = repositories.workstationRepository,
                reportSignatureRepository = repositories.reportSignatureRepository,
                appPreferencesRepository = repositories.appPreferencesRepository,
                auditRepository = repositories.auditRepository,
                reportVerificationRepository = repositories.reportVerificationRepository,
                bookingRepository = repositories.bookingRepository,
                maintenanceRepository = repositories.maintenanceRepository,
                loanRepository = repositories.loanRepository,
                damageReportRepository = repositories.damageReportRepository,
                stockOpnameRepository = repositories.stockOpnameRepository,
                labShiftLogRepository = repositories.labShiftLogRepository,
                systemConfigRepository = repositories.systemConfigRepository,
                kbmExclusionRepository = repositories.kbmExclusionRepository
            )
            SimlabNavDestination.SETTINGS -> {
                SettingsScreen(
                    userProfile = userProfile,
                    authRepository = repositories.authRepository,
                    auditRepository = repositories.auditRepository,
                    onOpenProfile = { onNavigate(SimlabNavDestination.PROFILE) },
                    onOpenNotificationSettings = {
                        onNavigateWithReturn(SimlabNavDestination.NOTIFICATION_SETTINGS, SimlabNavDestination.SETTINGS)
                    },
                    onOpenSecuritySettings = { onNavigate(SimlabNavDestination.SECURITY_SETTINGS) },
                    onOpenPreferencesSettings = { onNavigate(SimlabNavDestination.PREFERENCES_SETTINGS) },
                    onOpenStorageSync = {
                        onNavigateWithReturn(SimlabNavDestination.STORAGE_SYNC, SimlabNavDestination.SETTINGS)
                    },
                    onOpenAboutGuides = {
                        onNavigateWithReturn(SimlabNavDestination.ABOUT_GUIDES, SimlabNavDestination.SETTINGS)
                    },
                    onOpenLegalPolicies = {
                        onNavigateWithReturn(SimlabNavDestination.LEGAL_POLICIES, SimlabNavDestination.SETTINGS)
                    },
                    onOpenOperationalPolicy = {
                        onNavigateWithReturn(SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY, SimlabNavDestination.SETTINGS)
                    },
                    onOpenSystemSettings = { onNavigate(SimlabNavDestination.SYSTEM_SETTINGS) },
                    onSignOutComplete = onSignOutComplete,
                    onCheckAppUpdates = onCheckAppUpdates,
                    reminderPreferences = uiState.reminderPreferences,
                    appPreferences = appPreferences,
                    cloudSyncStatus = uiState.cloudSyncStatus
                )
            }
            SimlabNavDestination.STORAGE_SYNC -> StorageAndOfflineSyncScreen(
                cloudSyncStatus = uiState.cloudSyncStatus,
                generalInfo = uiState.generalInfo
            )
            SimlabNavDestination.ABOUT_GUIDES -> AboutAndGuidesScreen(
                userProfile = userProfile,
                schoolName = uiState.generalInfo.schoolName,
                schoolLogoBase64 = schoolLogoBase64,
                onCheckAppUpdates = onCheckAppUpdates
            )
            SimlabNavDestination.LEGAL_POLICIES -> LegalAndPoliciesScreen(
                userProfile = userProfile,
                institution = LegalInstitutionInfo.fromGeneralInfo(uiState.generalInfo),
                schoolLogoBase64 = schoolLogoBase64
            )
            SimlabNavDestination.NOTIFICATION_SETTINGS -> NotificationSettingsHubScreen(
                userProfile = userProfile,
                preferences = uiState.reminderPreferences,
                pushConfig = uiState.pushConfig,
                onToggleMaster = { appViewModel.updateReminderEnabled(it) },
                onOpenSoundSubMenu = { onNavigate(SimlabNavDestination.NOTIFICATION_SOUND) },
                onOpenRemindersSubMenu = { onNavigate(SimlabNavDestination.NOTIFICATION_REMINDERS) },
                onOpenQuietHoursSubMenu = { onNavigate(SimlabNavDestination.NOTIFICATION_QUIET_HOURS) },
                onOpenDiagnosticsSubMenu = {
                    if (userProfile?.isPermanentCreatorWeb == true) {
                        onNavigate(SimlabNavDestination.NOTIFICATION_DIAGNOSTICS)
                    }
                }
            )
            SimlabNavDestination.NOTIFICATION_SOUND -> {
                val ctx = LocalContext.current
                NotificationSoundSubScreen(
                    preferences = uiState.reminderPreferences,
                    onToggleTeamActivity = { appViewModel.updateTeamActivityEnabled(it) },
                    onToggleSound = { enabled ->
                        appViewModel.updateSoundEnabled(enabled) { updated ->
                            LabReminderNotificationDispatcher.ensureNotificationChannels(ctx, updated)
                        }
                    },
                    onToggleVibration = { enabled ->
                        appViewModel.updateVibrationEnabled(enabled) { updated ->
                            LabReminderNotificationDispatcher.ensureNotificationChannels(ctx, updated)
                        }
                    },
                    onSelectCustomSound = { uri, label ->
                        appViewModel.updateCustomSound(uri, label) { updated ->
                            LabReminderNotificationDispatcher.ensureNotificationChannels(ctx, updated)
                        }
                    }
                )
            }
            SimlabNavDestination.NOTIFICATION_REMINDERS -> NotificationScheduleSubScreen(
                preferences = uiState.reminderPreferences,
                onToggleLoan = { appViewModel.updateLoanReminderEnabled(it) },
                onToggleKbm = { appViewModel.updateKbmReminderEnabled(it) },
                onSelectLeadMinutes = { appViewModel.updateKbmLeadMinutes(it) },
                onToggleMaintenance = { appViewModel.updateMaintenanceReminderEnabled(it) },
                onToggleDamageReport = { appViewModel.updateDamageReportReminderEnabled(it) },
                onToggleConsumableStock = { appViewModel.updateConsumableStockReminderEnabled(it) }
            )
            SimlabNavDestination.NOTIFICATION_QUIET_HOURS -> NotificationQuietHoursScreen(
                preferences = uiState.reminderPreferences,
                operationalPolicy = uiState.operationalPolicy,
                timeZoneId = uiState.generalInfo.timeZoneId,
                onToggleQuietHours = { appViewModel.updateQuietHoursEnabled(it) },
                onUpdateSchedule = { startMin, endMin ->
                    appViewModel.updateQuietHoursSchedule(startMin, endMin)
                },
                onToggleWeekendsAndHolidays = { appViewModel.updateQuietOnWeekendsAndHolidays(it) },
                onToggleBypassSecurityAlerts = { appViewModel.updateBypassQuietForSecurityAlerts(it) }
            )
            SimlabNavDestination.NOTIFICATION_DIAGNOSTICS -> {
                if (userProfile?.isPermanentCreatorWeb == true) {
                    val ctx = LocalContext.current
                    NotificationDiagnosticsSubScreen(
                        userProfile = userProfile,
                        preferences = uiState.reminderPreferences,
                        reminderSummary = uiState.reminderSummary,
                        pushConfig = uiState.pushConfig,
                        onRunReminderCheckNow = { ReminderSyncCoordinator.runImmediateCheck(ctx) }
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.NOTIFICATION_SETTINGS) }
                }
            }
            SimlabNavDestination.SECURITY_SETTINGS -> SecuritySettingsScreen(
                userProfile = userProfile,
                appPreferences = appPreferences,
                appPreferencesRepository = repositories.appPreferencesRepository,
                securitySessionRepository = repositories.securitySessionRepository,
                auditRepository = repositories.auditRepository,
                generalInfo = uiState.generalInfo,
                recentLoginHistory = uiState.recentLoginHistory,
                activeSessions = uiState.activeSessions
            )
            SimlabNavDestination.PREFERENCES_SETTINGS -> PreferencesSettingsScreen(
                appPreferences = appPreferences,
                appPreferencesRepository = repositories.appPreferencesRepository,
                userProfile = userProfile,
                scopedLabs = uiState.scopedLabs
            )
            SimlabNavDestination.SYSTEM_SETTINGS -> {
                if (userProfile?.canManageSystemSettings == true) {
                    SystemSettingsScreen(
                        currentUserProfile = userProfile,
                        systemConfigRepository = repositories.systemConfigRepository,
                        auditRepository = repositories.auditRepository,
                        pushConfig = uiState.pushConfig,
                        reminderPreferences = uiState.reminderPreferences,
                        generalInfo = uiState.generalInfo,
                        maintenanceModeEnabled = uiState.maintenanceMode.enabled,
                        onNavigateToGeneralInfo = {
                            onNavigateWithReturn(SimlabNavDestination.SYSTEM_GENERAL_INFO, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToOperationalPolicy = {
                            onNavigateWithReturn(SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToNumberingQr = {
                            onNavigateWithReturn(SimlabNavDestination.SYSTEM_NUMBERING_QR, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToMaintenanceMode = {
                            onNavigateWithReturn(SimlabNavDestination.SYSTEM_MAINTENANCE_MODE, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToReportSignatory = {
                            onNavigateWithReturn(SimlabNavDestination.SYSTEM_REPORT_SIGNATORY, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToRooms = {
                            onNavigateWithReturn(SimlabNavDestination.ROOMS, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToCategories = {
                            onNavigateWithReturn(SimlabNavDestination.CATEGORIES, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToDocumentManagement = {
                            onNavigateWithReturn(SimlabNavDestination.DOCUMENT_MANAGEMENT, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToPersonnel = {
                            onNavigateWithReturn(SimlabNavDestination.SCHOOL_PERSONNEL, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToClassesMajors = {
                            onNavigateWithReturn(SimlabNavDestination.SCHOOL_CLASSES_MAJORS, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToSubjects = {
                            onNavigateWithReturn(SimlabNavDestination.SCHOOL_SUBJECTS, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToBackupRestore = {
                            onNavigateWithReturn(SimlabNavDestination.BACKUP_RESTORE, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToDataHealth = {
                            onNavigateWithReturn(SimlabNavDestination.DATA_HEALTH, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToBulkImport = {
                            onNavigateWithReturn(SimlabNavDestination.BULK_IMPORT, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToGlobalAnnouncements = {
                            onNavigateWithReturn(SimlabNavDestination.GLOBAL_ANNOUNCEMENTS, SimlabNavDestination.SYSTEM_SETTINGS)
                        },
                        onNavigateToSecurityAuditRadar = {
                            onNavigateWithReturn(SimlabNavDestination.SECURITY_AUDIT_RADAR, SimlabNavDestination.SYSTEM_SETTINGS)
                        }
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.BACKUP_RESTORE -> BackupRestoreScreen(
                currentUserProfile = userProfile,
                uiState = uiState,
                dataGovernanceRepository = repositories.dataGovernanceRepository,
                auditRepository = repositories.auditRepository
            )
            SimlabNavDestination.DATA_HEALTH -> DataHealthScreen(
                currentUserProfile = userProfile,
                uiState = uiState,
                dataGovernanceRepository = repositories.dataGovernanceRepository,
                auditRepository = repositories.auditRepository
            )
            SimlabNavDestination.BULK_IMPORT -> BulkImportScreen(
                currentUserProfile = userProfile,
                labs = uiState.allLabs,
                existingAssets = uiState.sharedAssets,
                categories = uiState.categories,
                dataGovernanceRepository = repositories.dataGovernanceRepository,
                auditRepository = repositories.auditRepository
            )
            SimlabNavDestination.GLOBAL_ANNOUNCEMENTS -> GlobalAnnouncementsScreen(
                currentUserProfile = userProfile,
                labs = uiState.allLabs,
                majors = uiState.majors,
                announcements = uiState.sharedAnnouncements,
                globalAnnouncementRepository = repositories.globalAnnouncementRepository,
                auditRepository = repositories.auditRepository
            )
            SimlabNavDestination.SECURITY_AUDIT_RADAR -> SecurityAuditRadarScreen(
                currentUserProfile = userProfile,
                userRepository = repositories.userRepository,
                auditRepository = repositories.auditRepository
            )
            SimlabNavDestination.SYSTEM_GENERAL_INFO -> {
                if (userProfile?.isPermanentCreatorWeb == true) {
                    SystemGeneralInfoScreen(
                        currentUserProfile = userProfile,
                        generalInfo = uiState.generalInfo,
                        systemConfigRepository = repositories.systemConfigRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY -> {
                if (AccessPolicy.canSee(SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY, userProfile)) {
                    SystemOperationalPolicyScreen(
                        currentUserProfile = userProfile,
                        operationalPolicy = uiState.operationalPolicy,
                        systemPoliciesRepository = repositories.systemPoliciesRepository,
                        auditRepository = repositories.auditRepository,
                        labs = uiState.allLabs,
                        majors = uiState.majors,
                        kbmExclusionRepository = repositories.kbmExclusionRepository,
                        kbmExclusions = uiState.sharedKbmExclusions,
                        isReadOnlyMaintenance = isReadOnlyMaintenance,
                        holidayCacheRepository = repositories.holidayCacheRepository,
                        backendBaseUrl = uiState.pushConfig.normalizedBaseUrl
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.SYSTEM_NUMBERING_QR -> {
                if (userProfile?.isPermanentCreatorWeb == true) {
                    SystemNumberingQrPolicyScreen(
                        currentUserProfile = userProfile,
                        numberingQrPolicy = uiState.numberingQrPolicy,
                        systemPoliciesRepository = repositories.systemPoliciesRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.SYSTEM_MAINTENANCE_MODE -> {
                if (userProfile?.isPermanentCreatorWeb == true) {
                    SystemMaintenanceModeScreen(
                        currentUserProfile = userProfile,
                        maintenanceMode = uiState.maintenanceMode,
                        systemPoliciesRepository = repositories.systemPoliciesRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.SYSTEM_REPORT_SIGNATORY -> {
                if (userProfile?.isPermanentCreatorWeb == true) {
                    SystemReportSignatoryScreen(
                        currentUserProfile = userProfile,
                        reportSignatory = uiState.reportSignatory,
                        systemPoliciesRepository = repositories.systemPoliciesRepository,
                        auditRepository = repositories.auditRepository,
                        majors = uiState.majors,
                        labs = uiState.allLabs,
                        labRepository = repositories.labRepository,
                        userRepository = repositories.userRepository,
                        reportSignatureRepository = repositories.reportSignatureRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.ROOMS -> {
                if (userProfile?.canManageRooms == true) {
                    RoomsManagementScreen(
                        currentUserProfile = userProfile,
                        labs = uiState.allLabs,
                        labRepository = repositories.labRepository,
                        auditRepository = repositories.auditRepository,
                        majors = uiState.majors,
                        schoolName = uiState.generalInfo.schoolName,
                        userRepository = repositories.userRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.CATEGORIES -> {
                if (userProfile?.canManageCategories == true) {
                    CategoriesManagementScreen(
                        currentUserProfile = userProfile,
                        categoryRepository = repositories.categoryRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.DOCUMENT_MANAGEMENT -> {
                if (userProfile?.canManageDocumentSettings == true) {
                    DocumentManagementScreen(
                        currentUserProfile = userProfile,
                        labs = uiState.allLabs,
                        majors = uiState.majors,
                        documentRepository = repositories.documentRepository,
                        documentPolicyRepository = repositories.documentPolicyRepository,
                        userRepository = repositories.userRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.SCHOOL_PERSONNEL -> {
                if (userProfile?.canManageAcademicMaster == true) {
                    SchoolPersonnelManagementScreen(
                        currentUserProfile = userProfile,
                        personnelRepository = repositories.schoolPersonnelRepository,
                        academicRepository = repositories.schoolAcademicRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.SCHOOL_CLASSES_MAJORS -> {
                if (userProfile?.canManageAcademicMaster == true) {
                    SchoolClassesMajorsManagementScreen(
                        currentUserProfile = userProfile,
                        academicRepository = repositories.schoolAcademicRepository,
                        personnelRepository = repositories.schoolPersonnelRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.SCHOOL_SUBJECTS -> {
                if (userProfile?.canManageAcademicMaster == true) {
                    SchoolSubjectsManagementScreen(
                        currentUserProfile = userProfile,
                        academicRepository = repositories.schoolAcademicRepository,
                        personnelRepository = repositories.schoolPersonnelRepository,
                        auditRepository = repositories.auditRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.USERS -> {
                if (userProfile?.canManageUsers == true) {
                    UserManagementScreen(
                        currentUserProfile = userProfile,
                        labs = uiState.allLabs,
                        userRepository = repositories.userRepository,
                        auditRepository = repositories.auditRepository,
                        majors = uiState.majors,
                        systemConfigRepository = repositories.systemConfigRepository
                    )
                } else {
                    LaunchedEffect(Unit) { onNavigate(SimlabNavDestination.DASHBOARD) }
                }
            }
            SimlabNavDestination.NOTIFICATIONS -> NotificationCenterScreen(
                teamNotifications = uiState.teamNotifications,
                reminderSummary = uiState.reminderSummary,
                preferences = uiState.reminderPreferences,
                unreadCount = uiState.unreadNotificationCount,
                onMarkNotificationRead = { id -> appViewModel.markNotificationsRead(listOf(id)) },
                onMarkAllRead = { appViewModel.markAllNotificationsRead() },
                onOpenSettings = {
                    onNavigateWithReturn(SimlabNavDestination.NOTIFICATION_SETTINGS, SimlabNavDestination.NOTIFICATIONS)
                },
                currentUserId = uiState.userProfile?.id.orEmpty(),
                onNavigateEntity = { entityType ->
                    val target = when (entityType.uppercase()) {
                        "ASSET" -> SimlabNavDestination.INVENTORY
                        "CONSUMABLE" -> SimlabNavDestination.CONSUMABLES
                        "LAB_SHIFT_LOG" -> SimlabNavDestination.SHIFT_LOGBOOK
                        "LAB_BOOKING" -> SimlabNavDestination.SCHEDULE
                        "EQUIPMENT_LOAN" -> SimlabNavDestination.LOAN
                        "DAMAGE_REPORT" -> SimlabNavDestination.REPORTS
                        "MAINTENANCE_TASK" -> SimlabNavDestination.MAINTENANCE
                        "STOCK_OPNAME" -> SimlabNavDestination.STOCK_OPNAME
                        "DOCUMENT", "DOCUMENT_FOLDER" -> SimlabNavDestination.DOCUMENTS
                        "PROCUREMENT_REQUEST" -> SimlabNavDestination.PROCUREMENT
                        "REPORT" -> SimlabNavDestination.OFFICIAL_REPORTS
                        else -> null
                    }
                    if (target != null) onNavigate(target)
                }
            )
            SimlabNavDestination.PROFILE -> ProfileScreen(
                userProfile = userProfile,
                authRepository = repositories.authRepository,
                auditRepository = repositories.auditRepository,
                onSignOutComplete = onSignOutComplete,
                labs = uiState.allLabs,
                generalInfo = uiState.generalInfo,
                recentLoginHistory = uiState.recentLoginHistory,
                reportSignatureRepository = repositories.reportSignatureRepository
            )
        }
        }
    }
}
