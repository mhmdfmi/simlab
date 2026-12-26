package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.NotificationTapRoute
import com.example.application.ReminderSyncCoordinator
import com.example.application.SimlabAppViewModel
import com.example.application.SimlabAppViewModelFactory
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.ui.components.shared.BookingQrTicketDialog
import com.example.ui.components.shared.LoanQrTicketDialog
import com.example.ui.components.shared.LocalSchoolCalendarContext
import com.example.ui.components.shared.MaintenanceModeGlobalBanner
import com.example.ui.components.shared.SchoolCalendarUiContext
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.shared.SimlabRepositories
import com.example.data.repository.governance.SystemMaintenanceMode
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.components.inventory.AssetQuickActionSheet
import com.example.ui.components.inventory.AssetTimelineSheet
import com.example.util.ParsedAssetQr
import com.example.ui.components.documents.DocumentVerificationDialog
import com.example.ui.components.documents.viewer.DocumentViewerBus
import com.example.ui.components.documents.viewer.UniversalDocumentViewerDialog
import com.example.ui.components.inventory.LabQuickActionSheet
import com.example.ui.components.inventory.QrScannerDialog
import com.example.ui.theme.localizedText
import com.example.worker.FcmTopicSyncManager
import com.example.worker.LabReminderNotificationDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SimlabAppShell(
    userId: String,
    justSignedIn: Boolean,
    initialNotificationRoute: NotificationTapRoute = NotificationTapRoute(),
    onConsumedInitialNotificationRoute: () -> Unit = {},
    onLoginLogged: () -> Unit,
    repositories: SimlabRepositories,
    appPreferences: AppPreferences = AppPreferences(),
    onCheckAppUpdates: () -> Unit = {},
    onSignOutComplete: () -> Unit
) {
    val context = LocalContext.current
    var syncedProfile by remember(userId, repositories) {
        mutableStateOf(repositories.authRepository.getCachedUserProfile(userId))
    }
    val observedProfile by repositories.authRepository.observeUserProfile(userId)
        .collectAsStateWithLifecycle(initialValue = null)
    val userProfile = observedProfile ?: syncedProfile

    val profileStateFlow = remember { MutableStateFlow<UserProfile?>(null) }
    LaunchedEffect(userProfile) { profileStateFlow.value = userProfile }

    val viewModelFactory = remember(userId, repositories, profileStateFlow) {
        SimlabAppViewModelFactory(
            appContext = context.applicationContext,
            userProfileFlow = profileStateFlow,
            labRepository = repositories.labRepository,
            schoolAcademicRepository = repositories.schoolAcademicRepository,
            schoolPersonnelRepository = repositories.schoolPersonnelRepository,
            systemConfigRepository = repositories.systemConfigRepository,
            inventoryRepository = repositories.inventoryRepository,
            bookingRepository = repositories.bookingRepository,
            loanRepository = repositories.loanRepository,
            damageReportRepository = repositories.damageReportRepository,
            categoryRepository = repositories.categoryRepository,
            reminderPreferencesRepository = repositories.reminderPreferencesRepository,
            labNotificationRepository = repositories.labNotificationRepository,
            securitySessionRepository = repositories.securitySessionRepository,
            stockOpnameRepository = repositories.stockOpnameRepository,
            maintenanceRepository = repositories.maintenanceRepository,
            workstationRepository = repositories.workstationRepository,
            consumableRepository = repositories.consumableRepository,
            labShiftLogRepository = repositories.labShiftLogRepository,
            globalAnnouncementRepository = repositories.globalAnnouncementRepository,
            systemPoliciesRepository = repositories.systemPoliciesRepository,
            procurementRepository = repositories.procurementRepository,
            kbmExclusionRepository = repositories.kbmExclusionRepository
        )
    }
    val appViewModel: SimlabAppViewModel = viewModel(
        key = "simlab_vm_${userId}_${repositories.firestoreGeneration}",
        factory = viewModelFactory
    )
    val uiState by appViewModel.uiState.collectAsStateWithLifecycle()

    var currentDestination by remember {
        mutableStateOf(
            if (initialNotificationRoute.openNotifications) SimlabNavDestination.NOTIFICATIONS else SimlabNavDestination.DASHBOARD
        )
    }
    var subScreenReturnTarget by remember { mutableStateOf(SimlabNavDestination.SETTINGS) }
    var selectedLabId by remember { mutableStateOf("ALL") }
    var startupStartPageApplied by remember(userId) { mutableStateOf(false) }
    var startupDefaultLabApplied by remember(userId) { mutableStateOf(false) }
    var showBannedLogoutConfirm by remember { mutableStateOf(false) }
    var isBannedSigningOut by remember(userId) { mutableStateOf(false) }
    var requestedNotificationPerm by remember { mutableStateOf(false) }
    var notificationsPermitted by remember(context) {
        mutableStateOf(LabReminderNotificationDispatcher.canPostNotifications(context))
    }
    var showGlobalQrScanner by remember { mutableStateOf(false) }
    var scannedDocQrRaw by remember { mutableStateOf<String?>(null) }
    var scannedAssetForQuickAction by remember { mutableStateOf<Asset?>(null) }
    var scannedAssetUnitInfo by remember { mutableStateOf<ParsedAssetQr?>(null) }
    var scannedLabForQuickAction by remember { mutableStateOf<Lab?>(null) }
    var scannedLoanForTicket by remember { mutableStateOf<EquipmentLoan?>(null) }
    var scannedBookingForTicket by remember { mutableStateOf<LabBooking?>(null) }
    var prefilledLoanAsset by remember { mutableStateOf<Asset?>(null) }
    var prefilledReportAsset by remember { mutableStateOf<Asset?>(null) }
    var prefilledMaintenanceAsset by remember { mutableStateOf<Asset?>(null) }
    var prefilledBookingLab by remember { mutableStateOf<Lab?>(null) }
    var highlightedInventoryAssetId by remember { mutableStateOf<String?>(null) }
    var timelineAsset by remember { mutableStateOf<Asset?>(null) }

    LaunchedEffect(initialNotificationRoute) {
        if (initialNotificationRoute.openNotifications) {
            if (initialNotificationRoute.notificationId.isNotBlank()) {
                appViewModel.markNotificationsRead(listOf(initialNotificationRoute.notificationId))
            }
            currentDestination = SimlabNavDestination.NOTIFICATIONS
            onConsumedInitialNotificationRoute()
        }
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val cachedSchoolLogo by produceState(initialValue = "", repositories, context) {
        value = withContext(Dispatchers.IO) {
            repositories.systemConfigRepository.getCachedSchoolLogoBase64(context)
        }
    }
    val observedSchoolLogo by repositories.systemConfigRepository.observeSchoolLogoBase64(context)
        .collectAsStateWithLifecycle(initialValue = "")
    val schoolLogoBase64 = observedSchoolLogo.ifBlank { cachedSchoolLogo }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsPermitted = granted && LabReminderNotificationDispatcher.canPostNotifications(context)
        if (granted && uiState.reminderPreferences.remindersEnabled) {
            val sent = LabReminderNotificationDispatcher.dispatchSummaryNotifications(
                context = context,
                summary = uiState.reminderSummary,
                sentKeys = uiState.reminderPreferences.sentReminderKeys,
                preferences = uiState.reminderPreferences
            )
            if (sent.isNotEmpty()) appViewModel.markRemindersSent(sent)
            ReminderSyncCoordinator.schedulePeriodicAndCheckNow(context, true)
        }
    }

    LaunchedEffect(uiState.reminderPreferences.channelVersion) {
        LabReminderNotificationDispatcher.ensureNotificationChannels(
            context = context,
            preferences = uiState.reminderPreferences
        )
    }

    val fcmSyncSignature = remember(userProfile, uiState.allLabs) {
        if (userProfile == null) {
            null
        } else {
            val labsSig = uiState.allLabs.joinToString("|") { "${it.id}:${it.majorId}:${it.isSharedRoom}" }
            "${userProfile.id}:${userProfile.role}:${userProfile.assignedMajorId}:${userProfile.assignedMajorCode}:${userProfile.assignedLabIds.joinToString(",")}:${userProfile.banned}:$labsSig"
        }
    }
    LaunchedEffect(fcmSyncSignature) {
        if (fcmSyncSignature == null) return@LaunchedEffect
        val profile = userProfile ?: return@LaunchedEffect
        FcmTopicSyncManager.syncSubscriptions(
            context = context,
            user = profile,
            labs = uiState.allLabs,
            db = repositories.db
        )
    }

    LaunchedEffect(uiState.reminderPreferences.remindersEnabled) {
        val enabled = uiState.reminderPreferences.remindersEnabled
        ReminderSyncCoordinator.schedulePeriodicAndCheckNow(context, enabled)
        notificationsPermitted = LabReminderNotificationDispatcher.canPostNotifications(context)
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !requestedNotificationPerm &&
            enabled &&
            !LabReminderNotificationDispatcher.hasNotificationPermissionGrant(context)
        ) {
            requestedNotificationPerm = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(uiState.reminderPreferences.remindersEnabled, uiState.nextReminderTriggerDelayMs) {
        ReminderSyncCoordinator.scheduleWindowWakeup(
            context = context,
            enabled = uiState.reminderPreferences.remindersEnabled,
            delayMillis = uiState.nextReminderTriggerDelayMs
        )
    }

    LaunchedEffect(
        notificationsPermitted,
        uiState.reminderPreferences.remindersEnabled,
        uiState.reminderSummary,
        uiState.reminderPreferences.sentReminderKeys
    ) {
        if (
            notificationsPermitted &&
            uiState.reminderPreferences.remindersEnabled &&
            uiState.reminderSummary.hasAnyAlert
        ) {
            val sent = LabReminderNotificationDispatcher.dispatchSummaryNotifications(
                context = context,
                summary = uiState.reminderSummary,
                sentKeys = uiState.reminderPreferences.sentReminderKeys,
                preferences = uiState.reminderPreferences
            )
            if (sent.isNotEmpty()) appViewModel.markRemindersSent(sent)
        }
    }

    // Stream push real-time untuk notifikasi baru saat aplikasi terbuka (tanpa polling)
    LaunchedEffect(
        notificationsPermitted,
        uiState.teamNotifications,
        uiState.reminderPreferences.remindersEnabled,
        uiState.reminderPreferences.teamActivityEnabled,
        uiState.reminderPreferences.dispatchedNotificationKeys
    ) {
        val prefs = uiState.reminderPreferences
        if (!notificationsPermitted || !prefs.remindersEnabled || !prefs.teamActivityEnabled) {
            return@LaunchedEffect
        }
        val nowMs = System.currentTimeMillis()
        uiState.teamNotifications
            .filter { notif ->
                val createdMs = notif.createdAt?.toDate()?.time ?: return@filter false
                val ageMs = nowMs - createdMs
                notif.id.isNotBlank() &&
                    notif.actorId != userId &&
                    ageMs in -60_000L..900_000L &&
                    notif.id !in prefs.dispatchedNotificationKeys &&
                    !notif.isReadForUser(
                        userId = userId,
                        localReadTimestamps = prefs.readNotificationTimestamps,
                        localReadIds = prefs.readNotificationIds,
                        markAllReadBeforeMs = prefs.markAllReadBeforeMs
                    )
            }
            .take(3)
            .forEach { notif ->
                val posted = LabReminderNotificationDispatcher.dispatchTeamActivityNotification(
                    context = context,
                    notification = notif,
                    preferences = prefs
                )
                if (posted) {
                    appViewModel.markNotificationDispatched(notif.id)
                }
            }
    }

    LaunchedEffect(userProfile, appPreferences.defaultStartDestination, initialNotificationRoute.openNotifications) {
        val profile = userProfile ?: return@LaunchedEffect
        if (!startupStartPageApplied && !initialNotificationRoute.openNotifications) {
            startupStartPageApplied = true
            val preferred = SimlabNavDestination.entries.firstOrNull {
                it.name.equals(appPreferences.defaultStartDestination, ignoreCase = true)
            }
            val allowedStartSet = setOf(
                SimlabNavDestination.DASHBOARD,
                SimlabNavDestination.ANALYTICS,
                SimlabNavDestination.INVENTORY,
                SimlabNavDestination.CONSUMABLES,
                SimlabNavDestination.BOOKING,
                SimlabNavDestination.LOAN,
                SimlabNavDestination.SCHEDULE,
                SimlabNavDestination.SHIFT_LOGBOOK,
                SimlabNavDestination.DOCUMENTS,
                SimlabNavDestination.REPORTS,
                SimlabNavDestination.PROCUREMENT,
                SimlabNavDestination.STOCK_OPNAME,
                SimlabNavDestination.MAINTENANCE,
                SimlabNavDestination.AUDIT,
                SimlabNavDestination.OFFICIAL_REPORTS
            )
            if (
                preferred != null &&
                preferred in allowedStartSet &&
                AccessPolicy.canSee(preferred, profile)
            ) {
                currentDestination = preferred
            }
        }
    }

    LaunchedEffect(userProfile, uiState.scopedLabs, uiState.allLabs, appPreferences.defaultLabId) {
        val profile = userProfile ?: return@LaunchedEffect
        if (!profile.hasGlobalLabAccess) {
            val allowedCodes = uiState.scopedLabs.map { it.code }.ifEmpty {
                profile.assignedLabIds.filter { it.isNotBlank() && it != "ALL" }.distinct()
            }
            if (!startupDefaultLabApplied && allowedCodes.isNotEmpty()) {
                startupDefaultLabApplied = true
                val prefLab = appPreferences.defaultLabId
                val matched = allowedCodes.firstOrNull { it.equals(prefLab, ignoreCase = true) }
                if (matched != null) {
                    selectedLabId = matched
                    return@LaunchedEffect
                }
            }
            val fallback = allowedCodes.firstOrNull() ?: "__NO_LAB__"
            if (selectedLabId == "ALL" || selectedLabId.isBlank() || selectedLabId !in allowedCodes) {
                selectedLabId = fallback
            }
        } else if (!startupDefaultLabApplied && uiState.allLabs.isNotEmpty()) {
            startupDefaultLabApplied = true
            val prefLab = appPreferences.defaultLabId
            selectedLabId = if (prefLab.equals("ALL", ignoreCase = true)) {
                "ALL"
            } else {
                uiState.allLabs.firstOrNull { it.code.equals(prefLab, ignoreCase = true) }?.code ?: "ALL"
            }
        }
    }

    LaunchedEffect(userId, repositories) {
        repositories.reminderPreferencesRepository.setActiveUserId(userId)
        val profile = repositories.authRepository.syncUserProfile()
        syncedProfile = profile
        if (profile != null && profile.isActiveApproved) {
            com.example.data.repository.shared.CloudSyncMonitor.onAuthenticatedSessionStarted(context, profile.id)
            ReminderSyncCoordinator.schedulePeriodicCloudSync(context, true)
            repositories.bootstrapCoordinator.onAuthenticatedSession(
                profile = profile,
                justSignedIn = justSignedIn,
                onLoginLogged = onLoginLogged
            )
        }
    }

    if (userProfile?.banned == true) {
        BannedAccountScreen(
            userProfile = userProfile,
            showLogoutConfirm = showBannedLogoutConfirm,
            isSigningOut = isBannedSigningOut,
            onShowLogoutConfirm = { showBannedLogoutConfirm = it },
            onConfirmLogout = {
                if (isBannedSigningOut) return@BannedAccountScreen
                isBannedSigningOut = true
                repositories.authRepository.signOut(
                    credentialManager = CredentialManager.create(context),
                    scope = coroutineScope,
                    context = context,
                    onComplete = {
                        isBannedSigningOut = false
                        showBannedLogoutConfirm = false
                        onSignOutComplete()
                    }
                )
            }
        )
        return
    }

    val isReadOnlyMaintenance = uiState.maintenanceMode.enabled &&
        uiState.maintenanceMode.readOnlyForNonCreator &&
        userProfile?.isPermanentCreatorWeb != true

    val navigateBack: () -> Unit = {
        currentDestination = when (currentDestination) {
            SimlabNavDestination.NOTIFICATION_SOUND,
            SimlabNavDestination.NOTIFICATION_REMINDERS,
            SimlabNavDestination.NOTIFICATION_QUIET_HOURS,
            SimlabNavDestination.NOTIFICATION_DIAGNOSTICS -> SimlabNavDestination.NOTIFICATION_SETTINGS
            SimlabNavDestination.NOTIFICATION_SETTINGS ->
                if (subScreenReturnTarget == SimlabNavDestination.NOTIFICATIONS) {
                    subScreenReturnTarget = SimlabNavDestination.SETTINGS
                    SimlabNavDestination.NOTIFICATIONS
                } else {
                    SimlabNavDestination.SETTINGS
                }
            SimlabNavDestination.STORAGE_SYNC ->
                if (subScreenReturnTarget == SimlabNavDestination.DASHBOARD) {
                    subScreenReturnTarget = SimlabNavDestination.SETTINGS
                    SimlabNavDestination.DASHBOARD
                } else {
                    SimlabNavDestination.SETTINGS
                }
            SimlabNavDestination.ABOUT_GUIDES,
            SimlabNavDestination.LEGAL_POLICIES,
            SimlabNavDestination.PROFILE,
            SimlabNavDestination.SECURITY_SETTINGS,
            SimlabNavDestination.PREFERENCES_SETTINGS,
            SimlabNavDestination.SYSTEM_SETTINGS -> SimlabNavDestination.SETTINGS
            SimlabNavDestination.SYSTEM_GENERAL_INFO,
            SimlabNavDestination.SYSTEM_NUMBERING_QR,
            SimlabNavDestination.SYSTEM_MAINTENANCE_MODE,
            SimlabNavDestination.SYSTEM_REPORT_SIGNATORY,
            SimlabNavDestination.BACKUP_RESTORE,
            SimlabNavDestination.DATA_HEALTH,
            SimlabNavDestination.BULK_IMPORT,
            SimlabNavDestination.GLOBAL_ANNOUNCEMENTS,
            SimlabNavDestination.SECURITY_AUDIT_RADAR -> SimlabNavDestination.SYSTEM_SETTINGS
            SimlabNavDestination.NOTIFICATIONS,
            SimlabNavDestination.SYSTEM_OPERATIONAL_POLICY,
            SimlabNavDestination.ROOMS,
            SimlabNavDestination.CATEGORIES,
            SimlabNavDestination.DOCUMENT_MANAGEMENT,
            SimlabNavDestination.SCHOOL_PERSONNEL,
            SimlabNavDestination.SCHOOL_CLASSES_MAJORS,
            SimlabNavDestination.SCHOOL_SUBJECTS -> subScreenReturnTarget
            else -> SimlabNavDestination.DASHBOARD
        }
    }

    if (currentDestination != SimlabNavDestination.DASHBOARD) {
        BackHandler { navigateBack() }
    }

    val drawerItems = remember { SimlabNavDestination.entries.filter { it.inDrawer } }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            SimlabDrawerContent(
                userProfile = userProfile,
                schoolLogoBase64 = schoolLogoBase64,
                drawerItems = drawerItems,
                currentDestination = currentDestination,
                generalInfo = uiState.generalInfo,
                onSelectDestination = { dest ->
                    currentDestination = dest
                    coroutineScope.launch { drawerState.close() }
                }
            )
        }
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                contentWindowInsets = WindowInsets.safeDrawing,
                topBar = {
                    SimlabTopBar(
                        currentDestination = currentDestination,
                        userProfile = userProfile,
                        unreadNotificationCount = uiState.unreadNotificationCount,
                        onBack = navigateBack,
                        onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
                        onOpenNotifications = {
                            if (currentDestination != SimlabNavDestination.NOTIFICATIONS) {
                                subScreenReturnTarget = currentDestination
                                currentDestination = SimlabNavDestination.NOTIFICATIONS
                            }
                        },
                        onOpenSettings = { currentDestination = SimlabNavDestination.SETTINGS }
                    )
                },
                bottomBar = {
                    if (!useNavRail) {
                        SimlabBottomNavBar(
                            currentDestination = currentDestination,
                            onNavigate = { currentDestination = it },
                            userProfile = userProfile
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        SimlabNavigationRail(
                            currentDestination = currentDestination,
                            onNavigate = { currentDestination = it },
                            modifier = Modifier.fillMaxHeight(),
                            userProfile = userProfile
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (uiState.maintenanceMode.enabled) {
                            MaintenanceModeGlobalBanner(
                                maintenanceMode = uiState.maintenanceMode,
                                isReadOnly = isReadOnlyMaintenance,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 1040.dp)
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .widthIn(max = 1040.dp)
                        ) {
                            val activeUid = userProfile?.id.orEmpty()
                            val apiHolidayCache by remember(repositories.holidayCacheRepository, activeUid) {
                                if (activeUid.isNotBlank()) {
                                    repositories.holidayCacheRepository.observeAllowedYearCaches()
                                } else {
                                    kotlinx.coroutines.flow.flowOf(emptyMap())
                                }
                            }.collectAsStateWithLifecycle(initialValue = com.example.domain.shared.GlobalHolidayCacheStore.documents.value)
                            val resolvedHolidayBackendUrl = remember(uiState.pushConfig.endpointUrl) {
                                com.example.data.repository.governance.PushDispatcherConfig.resolveWithBuildDefault(
                                    uiState.pushConfig.endpointUrl
                                )
                            }
                            LaunchedEffect(activeUid, resolvedHolidayBackendUrl) {
                                if (activeUid.isBlank()) return@LaunchedEffect
                                if (!com.example.data.repository.governance.PushDispatcherConfig.isAllowedBackendUrl(resolvedHolidayBackendUrl)) {
                                    return@LaunchedEffect
                                }
                                val allowedYears = com.example.domain.shared.SchoolCalendarYearBounds.allowedYears()
                                allowedYears.forEach { yr ->
                                    val cached = com.example.domain.shared.GlobalHolidayCacheStore.documents.value[yr]
                                    val needsWarm = cached == null ||
                                        com.example.domain.shared.SchoolCalendarYearBounds.isCacheOlderThanDays(cached.updatedAt, 7L)
                                    if (needsWarm) {
                                        repositories.holidayCacheRepository.syncYearFromServer(
                                            backendBaseUrl = resolvedHolidayBackendUrl,
                                            year = yr,
                                            forceRefresh = false
                                        )
                                    }
                                }
                            }
                            val calendarUiContext = remember(
                                uiState.operationalPolicy,
                                uiState.sharedKbmExclusions,
                                apiHolidayCache
                            ) {
                                SchoolCalendarUiContext(
                                    policy = uiState.operationalPolicy,
                                    kbmExclusions = uiState.sharedKbmExclusions,
                                    apiHolidayCache = apiHolidayCache
                                )
                            }
                            CompositionLocalProvider(LocalSchoolCalendarContext provides calendarUiContext) {
                                SimlabNavRouter(
                                    currentDestination = currentDestination,
                                    subScreenReturnTarget = subScreenReturnTarget,
                                    selectedLabId = selectedLabId,
                                    userProfile = userProfile,
                                    uiState = uiState,
                                    appPreferences = appPreferences,
                                    isReadOnlyMaintenance = isReadOnlyMaintenance,
                                    appViewModel = appViewModel,
                                    repositories = repositories,
                                    onSelectLab = { selectedLabId = it },
                                    onNavigate = { nextDest ->
                                        if (nextDest == SimlabNavDestination.STORAGE_SYNC && currentDestination == SimlabNavDestination.DASHBOARD) {
                                            subScreenReturnTarget = SimlabNavDestination.DASHBOARD
                                        }
                                        currentDestination = nextDest
                                    },
                                    onNavigateWithReturn = { dest, returnTarget ->
                                        subScreenReturnTarget = returnTarget
                                        currentDestination = dest
                                    },
                                    onOpenQrScanner = { showGlobalQrScanner = true },
                                    highlightedInventoryAssetId = highlightedInventoryAssetId,
                                    onConsumeHighlightedInventoryAsset = { highlightedInventoryAssetId = null },
                                    prefilledLoanAsset = prefilledLoanAsset,
                                    onConsumePrefilledLoanAsset = { prefilledLoanAsset = null },
                                    prefilledReportAsset = prefilledReportAsset,
                                    onConsumePrefilledReportAsset = { prefilledReportAsset = null },
                                    prefilledMaintenanceAsset = prefilledMaintenanceAsset,
                                    onConsumePrefilledMaintenanceAsset = { prefilledMaintenanceAsset = null },
                                    prefilledBookingLab = prefilledBookingLab,
                                    onConsumePrefilledBookingLab = { prefilledBookingLab = null },
                                    onCheckAppUpdates = onCheckAppUpdates,
                                    onSignOutComplete = onSignOutComplete,
                                    sharedSchoolLogoBase64 = schoolLogoBase64
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGlobalQrScanner) {
        val scopedAssets = remember(uiState.sharedAssets, userProfile, uiState.allLabs) {
            MultiMajorScopePolicy.filterScopedAssets(uiState.sharedAssets, userProfile, uiState.allLabs)
        }
        val scopedLabs = remember(uiState.allLabs, userProfile) {
            MultiMajorScopePolicy.scopedLabsForUser(userProfile, uiState.allLabs)
        }
        val scopedLoans = remember(uiState.sharedLoans, userProfile, uiState.allLabs) {
            MultiMajorScopePolicy.filterScopedLoans(uiState.sharedLoans, userProfile, uiState.allLabs)
        }
        val scopedBookings = remember(uiState.sharedBookings, userProfile, uiState.allLabs) {
            MultiMajorScopePolicy.filterScopedBookings(uiState.sharedBookings, userProfile, uiState.allLabs)
        }
        QrScannerDialog(
            assets = scopedAssets,
            labs = scopedLabs,
            loans = scopedLoans,
            bookings = scopedBookings,
            loanCodePrefix = uiState.numberingQrPolicy.loanCodePrefix,
            bookingCodePrefix = uiState.numberingQrPolicy.bookingCodePrefix,
            onDismiss = { showGlobalQrScanner = false },
            onDocumentQrDetected = { rawDocQr ->
                showGlobalQrScanner = false
                scannedDocQrRaw = rawDocQr
            },
            onLabFound = { lab, _ ->
                showGlobalQrScanner = false
                scannedLabForQuickAction = lab
            },
            onLoanFound = { loan, _, _ ->
                showGlobalQrScanner = false
                scannedLoanForTicket = loan
            },
            onBookingFound = { booking, _, _ ->
                showGlobalQrScanner = false
                scannedBookingForTicket = booking
            },
            onAssetUnitFound = { asset, parsed, _ ->
                showGlobalQrScanner = false
                scannedAssetUnitInfo = parsed
                scannedAssetForQuickAction = asset
            },
            onAssetFound = { asset, _ ->
                showGlobalQrScanner = false
                scannedAssetUnitInfo = null
                scannedAssetForQuickAction = asset
            }
        )
    }

    scannedLoanForTicket?.let { loan ->
        LoanQrTicketDialog(
            loan = loan,
            schoolName = uiState.generalInfo.schoolName,
            numberingQrPolicy = uiState.numberingQrPolicy,
            reportSignatory = uiState.reportSignatory,
            onDismiss = { scannedLoanForTicket = null }
        )
    }

    scannedBookingForTicket?.let { booking ->
        BookingQrTicketDialog(
            booking = booking,
            schoolName = uiState.generalInfo.schoolName,
            numberingQrPolicy = uiState.numberingQrPolicy,
            reportSignatory = uiState.reportSignatory,
            onDismiss = { scannedBookingForTicket = null }
        )
    }

    val activeDocVerifyQuery = scannedDocQrRaw
    if (activeDocVerifyQuery != null) {
        DocumentVerificationDialog(
            reportVerificationRepository = repositories.reportVerificationRepository,
            initialQuery = activeDocVerifyQuery,
            onDismiss = { scannedDocQrRaw = null }
        )
    }

    val quickLab = scannedLabForQuickAction
    if (quickLab != null) {
        LabQuickActionSheet(
            lab = quickLab,
            canBookLab = userProfile?.isActiveApproved == true && !isReadOnlyMaintenance && AccessPolicy.canSee(SimlabNavDestination.BOOKING, userProfile),
            canViewSchedule = AccessPolicy.canSee(SimlabNavDestination.SCHEDULE, userProfile),
            canViewInventory = AccessPolicy.canSee(SimlabNavDestination.INVENTORY, userProfile),
            onDismiss = { scannedLabForQuickAction = null },
            onBookLab = { target ->
                scannedLabForQuickAction = null
                selectedLabId = target.code
                prefilledBookingLab = target
                currentDestination = SimlabNavDestination.BOOKING
            },
            onOpenSchedule = { target ->
                scannedLabForQuickAction = null
                selectedLabId = target.code
                currentDestination = SimlabNavDestination.SCHEDULE
            },
            onOpenInventory = { target ->
                scannedLabForQuickAction = null
                selectedLabId = target.code
                currentDestination = SimlabNavDestination.INVENTORY
            }
        )
    }

    val quickAsset = scannedAssetForQuickAction
    if (quickAsset != null) {
        AssetQuickActionSheet(
            asset = quickAsset,
            activeLoans = uiState.sharedLoans,
            canOperate = userProfile?.isActiveApproved == true && !isReadOnlyMaintenance,
            canScheduleMaintenance = !isReadOnlyMaintenance && AccessPolicy.canAct(
                action = AccessAction.MANAGE_MAINTENANCE,
                userProfile = userProfile,
                targetLabId = quickAsset.labId,
                labs = uiState.allLabs
            ),
            inOpnameMode = false,
            scannedUnitInfo = scannedAssetUnitInfo,
            onDismiss = {
                scannedAssetForQuickAction = null
                scannedAssetUnitInfo = null
            },
            onBorrowAsset = { target ->
                scannedAssetForQuickAction = null
                scannedAssetUnitInfo = null
                prefilledLoanAsset = target
                currentDestination = SimlabNavDestination.LOAN
            },
            onReportDamage = { target ->
                scannedAssetForQuickAction = null
                scannedAssetUnitInfo = null
                prefilledReportAsset = target
                currentDestination = SimlabNavDestination.REPORTS
            },
            onScheduleMaintenance = { target ->
                scannedAssetForQuickAction = null
                scannedAssetUnitInfo = null
                prefilledMaintenanceAsset = target
                currentDestination = SimlabNavDestination.MAINTENANCE
            },
            onViewDetail = { target ->
                scannedAssetForQuickAction = null
                scannedAssetUnitInfo = null
                highlightedInventoryAssetId = target.id
                currentDestination = SimlabNavDestination.INVENTORY
            },
            onOpenTimeline = { target ->
                scannedAssetForQuickAction = null
                scannedAssetUnitInfo = null
                timelineAsset = target
            }
        )
    }

    val activeTimelineAsset = timelineAsset
    if (activeTimelineAsset != null) {
        val timelineAllowedLabs = remember(userProfile) {
            if (userProfile?.isPermanentCreatorWeb == true) null else userProfile?.assignedLabIds ?: emptyList()
        }
        val timelineAuditLogs by repositories.auditRepository
            .observeAuditLogs(
                labIdFilter = activeTimelineAsset.labId,
                allowedLabIds = timelineAllowedLabs
            )
            .collectAsStateWithLifecycle(initialValue = emptyList())
        AssetTimelineSheet(
            asset = activeTimelineAsset,
            loans = uiState.sharedLoans,
            reports = uiState.sharedReports,
            maintenanceTasks = uiState.sharedMaintenanceTasks,
            workstations = uiState.sharedWorkstations,
            auditLogs = timelineAuditLogs,
            opnameSessions = uiState.sharedOpnameSessions,
            onDismiss = { timelineAsset = null }
        )
    }

    val activeViewerRequest by DocumentViewerBus.activeRequest.collectAsStateWithLifecycle()
    val pendingExternalUri by DocumentViewerBus.pendingExternalIntentUri.collectAsStateWithLifecycle()
    DisposableEffect(Unit) {
        DocumentViewerBus.isHostMounted = true
        onDispose { DocumentViewerBus.isHostMounted = false }
    }
    LaunchedEffect(pendingExternalUri) {
        val uri = pendingExternalUri ?: return@LaunchedEffect
        DocumentViewerBus.consumePendingExternalUri()
        DocumentViewerBus.openExternalUri(context, uri, allowWriteBack = true)
    }
    val viewerReq = activeViewerRequest
    if (viewerReq != null) {
        val viewerAllowedLabs = remember(userProfile) {
            if (userProfile?.isPermanentCreatorWeb == true) null else userProfile?.assignedLabIds ?: emptyList()
        }
        val viewerFolders by remember(repositories.documentPolicyRepository, userProfile, viewerAllowedLabs, uiState.allLabs) {
            repositories.documentPolicyRepository.observeAccessibleFolders(
                userProfile, viewerAllowedLabs ?: emptyList(), uiState.allLabs
            )
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        val viewerUploadPolicy by repositories.documentPolicyRepository
            .observeUploadPolicy()
            .collectAsStateWithLifecycle(initialValue = com.example.data.model.documents.DocumentUploadPolicy())
        UniversalDocumentViewerDialog(
            request = viewerReq,
            userProfile = userProfile,
            labs = uiState.allLabs,
            folders = viewerFolders,
            uploadPolicy = viewerUploadPolicy,
            documentRepository = viewerReq.documentRepository ?: repositories.documentRepository,
            auditRepository = repositories.auditRepository,
            onDismiss = { DocumentViewerBus.dismiss() }
        )
    }
}
