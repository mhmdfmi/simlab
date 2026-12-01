package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.NotificationTapRoute
import com.example.application.ReminderSyncCoordinator
import com.example.application.SimlabAppViewModel
import com.example.application.SimlabAppViewModelFactory
import com.example.data.model.Asset
import com.example.data.model.UserProfile
import com.example.data.repository.AppPreferences
import com.example.data.repository.SimlabRepositories
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.components.AssetQuickActionSheet
import com.example.ui.components.AssetTimelineSheet
import com.example.ui.components.QrScannerDialog
import com.example.worker.FcmTopicSyncManager
import com.example.worker.LabReminderNotificationDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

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
    var syncedProfile by remember { mutableStateOf<UserProfile?>(null) }
    val observedProfile by repositories.authRepository.observeUserProfile(userId)
        .collectAsStateWithLifecycle(initialValue = null)
    val userProfile = observedProfile ?: syncedProfile

    val profileStateFlow = remember { MutableStateFlow<UserProfile?>(null) }
    LaunchedEffect(userProfile) { profileStateFlow.value = userProfile }

    val appViewModel: SimlabAppViewModel = viewModel(
        key = "simlab_vm_$userId",
        factory = SimlabAppViewModelFactory(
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
            globalAnnouncementRepository = repositories.globalAnnouncementRepository
        )
    )
    val uiState by appViewModel.uiState.collectAsStateWithLifecycle()

    var currentDestination by remember {
        mutableStateOf(
            if (initialNotificationRoute.openNotifications) SimlabNavDestination.NOTIFICATIONS else SimlabNavDestination.DASHBOARD
        )
    }
    var subScreenReturnTarget by remember { mutableStateOf(SimlabNavDestination.SETTINGS) }
    var selectedLabId by remember { mutableStateOf("ALL") }
    var showBannedLogoutConfirm by remember { mutableStateOf(false) }
    var requestedNotificationPerm by remember { mutableStateOf(false) }
    var notificationsPermitted by remember(context) {
        mutableStateOf(LabReminderNotificationDispatcher.canPostNotifications(context))
    }
    var showGlobalQrScanner by remember { mutableStateOf(false) }
    var scannedAssetForQuickAction by remember { mutableStateOf<Asset?>(null) }
    var prefilledLoanAsset by remember { mutableStateOf<Asset?>(null) }
    var prefilledReportAsset by remember { mutableStateOf<Asset?>(null) }
    var prefilledMaintenanceAsset by remember { mutableStateOf<Asset?>(null) }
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
    val credentialManager = remember { CredentialManager.create(context) }
    val cachedSchoolLogo = remember { repositories.systemConfigRepository.getCachedSchoolLogoBase64(context) }
    val schoolLogoBase64 by repositories.systemConfigRepository.observeSchoolLogoBase64(context)
        .collectAsStateWithLifecycle(initialValue = cachedSchoolLogo)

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
                    notif.id !in prefs.readNotificationIds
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

    LaunchedEffect(userProfile, uiState.scopedLabs) {
        val profile = userProfile ?: return@LaunchedEffect
        if (!profile.hasGlobalLabAccess) {
            val allowedCodes = uiState.scopedLabs.map { it.code }.ifEmpty {
                profile.assignedLabIds.filter { it.isNotBlank() && it != "ALL" }.distinct()
            }
            val fallback = allowedCodes.firstOrNull() ?: "__NO_LAB__"
            if (selectedLabId == "ALL" || selectedLabId.isBlank() || selectedLabId !in allowedCodes) {
                selectedLabId = fallback
            }
        }
    }

    LaunchedEffect(userId) {
        repositories.reminderPreferencesRepository.setActiveUserId(userId)
        val profile = repositories.authRepository.syncUserProfile()
        syncedProfile = profile
        if (profile != null && profile.isActiveApproved) {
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
            onShowLogoutConfirm = { showBannedLogoutConfirm = it },
            onConfirmLogout = {
                repositories.authRepository.signOut(
                    credentialManager = credentialManager,
                    scope = coroutineScope,
                    context = context,
                    onComplete = onSignOutComplete
                )
            }
        )
        return
    }

    val navigateBack: () -> Unit = {
        currentDestination = when (currentDestination) {
            SimlabNavDestination.NOTIFICATION_SOUND,
            SimlabNavDestination.NOTIFICATION_REMINDERS,
            SimlabNavDestination.NOTIFICATION_DIAGNOSTICS -> SimlabNavDestination.NOTIFICATION_SETTINGS
            SimlabNavDestination.NOTIFICATION_SETTINGS ->
                if (subScreenReturnTarget == SimlabNavDestination.NOTIFICATIONS) {
                    subScreenReturnTarget = SimlabNavDestination.SETTINGS
                    SimlabNavDestination.NOTIFICATIONS
                } else {
                    SimlabNavDestination.SETTINGS
                }
            SimlabNavDestination.PROFILE,
            SimlabNavDestination.SECURITY_SETTINGS,
            SimlabNavDestination.PREFERENCES_SETTINGS,
            SimlabNavDestination.SYSTEM_SETTINGS -> SimlabNavDestination.SETTINGS
            SimlabNavDestination.SYSTEM_GENERAL_INFO,
            SimlabNavDestination.BACKUP_RESTORE,
            SimlabNavDestination.DATA_HEALTH,
            SimlabNavDestination.BULK_IMPORT,
            SimlabNavDestination.GLOBAL_ANNOUNCEMENTS,
            SimlabNavDestination.SECURITY_AUDIT_RADAR -> SimlabNavDestination.SYSTEM_SETTINGS
            SimlabNavDestination.NOTIFICATIONS -> subScreenReturnTarget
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
                            onNavigate = { currentDestination = it }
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
                            modifier = Modifier.fillMaxHeight()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 1040.dp)
                        ) {
                            SimlabNavRouter(
                                currentDestination = currentDestination,
                                subScreenReturnTarget = subScreenReturnTarget,
                                selectedLabId = selectedLabId,
                                userProfile = userProfile,
                                uiState = uiState,
                                appPreferences = appPreferences,
                                appViewModel = appViewModel,
                                repositories = repositories,
                                onSelectLab = { selectedLabId = it },
                                onNavigate = { currentDestination = it },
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
                                onCheckAppUpdates = onCheckAppUpdates,
                                onSignOutComplete = onSignOutComplete
                            )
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
        QrScannerDialog(
            assets = scopedAssets,
            onDismiss = { showGlobalQrScanner = false },
            onAssetFound = { asset, _ ->
                showGlobalQrScanner = false
                scannedAssetForQuickAction = asset
            }
        )
    }

    val quickAsset = scannedAssetForQuickAction
    if (quickAsset != null) {
        AssetQuickActionSheet(
            asset = quickAsset,
            activeLoans = uiState.sharedLoans,
            canOperate = userProfile?.isActiveApproved == true,
            inOpnameMode = false,
            onDismiss = { scannedAssetForQuickAction = null },
            onBorrowAsset = { target ->
                scannedAssetForQuickAction = null
                prefilledLoanAsset = target
                currentDestination = SimlabNavDestination.LOAN
            },
            onReportDamage = { target ->
                scannedAssetForQuickAction = null
                prefilledReportAsset = target
                currentDestination = SimlabNavDestination.REPORTS
            },
            onScheduleMaintenance = { target ->
                scannedAssetForQuickAction = null
                prefilledMaintenanceAsset = target
                currentDestination = SimlabNavDestination.MAINTENANCE
            },
            onViewDetail = { target ->
                scannedAssetForQuickAction = null
                highlightedInventoryAssetId = target.id
                currentDestination = SimlabNavDestination.INVENTORY
            },
            onOpenTimeline = { target ->
                scannedAssetForQuickAction = null
                timelineAsset = target
            }
        )
    }

    val activeTimelineAsset = timelineAsset
    if (activeTimelineAsset != null) {
        val timelineAuditLogs by repositories.auditRepository
            .observeAuditLogs(labIdFilter = activeTimelineAsset.labId)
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
}
