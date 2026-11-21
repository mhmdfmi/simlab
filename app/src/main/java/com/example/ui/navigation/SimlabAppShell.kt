package com.example.ui.navigation

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.BuildConfig
import com.example.application.ReminderSyncCoordinator
import com.example.application.SimlabAppViewModel
import com.example.application.SimlabAppViewModelFactory
import com.example.data.model.UserProfile
import com.example.data.repository.SimlabRepositories
import com.example.ui.components.BadgeVariant
import com.example.ui.components.LogoutConfirmDialog
import com.example.ui.components.SchoolLogoImage
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.worker.LabReminderNotificationDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

@Composable
fun SimlabAppShell(
    userId: String,
    justSignedIn: Boolean,
    onLoginLogged: () -> Unit,
    repositories: SimlabRepositories,
    onSignOutComplete: () -> Unit
) {
    val context = LocalContext.current
    var syncedProfile by remember { mutableStateOf<UserProfile?>(null) }
    val observedProfile by repositories.authRepository.observeUserProfile(userId).collectAsState(initial = null)
    val userProfile = observedProfile ?: syncedProfile

    val profileStateFlow = remember { MutableStateFlow<UserProfile?>(null) }
    LaunchedEffect(userProfile) { profileStateFlow.value = userProfile }

    val appViewModel: SimlabAppViewModel = viewModel(
        key = "simlab_vm_$userId",
        factory = SimlabAppViewModelFactory(
            userProfileFlow = profileStateFlow,
            labRepository = repositories.labRepository,
            schoolAcademicRepository = repositories.schoolAcademicRepository,
            schoolPersonnelRepository = repositories.schoolPersonnelRepository,
            systemConfigRepository = repositories.systemConfigRepository,
            inventoryRepository = repositories.inventoryRepository,
            bookingRepository = repositories.bookingRepository,
            loanRepository = repositories.loanRepository,
            reminderPreferencesRepository = repositories.reminderPreferencesRepository
        )
    )
    val uiState by appViewModel.uiState.collectAsState()

    var currentDestination by remember { mutableStateOf(SimlabNavDestination.DASHBOARD) }
    var subScreenReturnTarget by remember { mutableStateOf(SimlabNavDestination.SETTINGS) }
    var selectedLabId by remember { mutableStateOf("ALL") }
    var showBannedLogoutConfirm by remember { mutableStateOf(false) }
    var requestedNotificationPerm by remember { mutableStateOf(false) }
    var notificationsPermitted by remember(context) {
        mutableStateOf(LabReminderNotificationDispatcher.canPostNotifications(context))
    }

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val cachedSchoolLogo = remember { repositories.systemConfigRepository.getCachedSchoolLogoBase64(context) }
    val schoolLogoBase64 by repositories.systemConfigRepository.observeSchoolLogoBase64(context)
        .collectAsState(initial = cachedSchoolLogo)

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationsPermitted = granted && LabReminderNotificationDispatcher.canPostNotifications(context)
        if (granted && uiState.reminderPreferences.remindersEnabled) {
            val sent = LabReminderNotificationDispatcher.dispatchSummaryNotifications(
                context = context,
                summary = uiState.reminderSummary,
                sentKeys = uiState.reminderPreferences.sentReminderKeys
            )
            if (sent.isNotEmpty()) appViewModel.markRemindersSent(sent)
            ReminderSyncCoordinator.schedulePeriodicAndCheckNow(context, true)
        }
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
                sentKeys = uiState.reminderPreferences.sentReminderKeys
            )
            if (sent.isNotEmpty()) appViewModel.markRemindersSent(sent)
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
        val profile = repositories.authRepository.syncUserProfile()
        syncedProfile = profile
        if (profile != null && !profile.banned) {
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
                    onComplete = onSignOutComplete
                )
            }
        )
        return
    }

    val navigateBack: () -> Unit = {
        currentDestination = when (currentDestination) {
            SimlabNavDestination.PROFILE,
            SimlabNavDestination.SYSTEM_SETTINGS -> SimlabNavDestination.SETTINGS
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
                        onBack = navigateBack,
                        onOpenDrawer = { coroutineScope.launch { drawerState.open() } },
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
                                appViewModel = appViewModel,
                                repositories = repositories,
                                onSelectLab = { selectedLabId = it },
                                onNavigate = { currentDestination = it },
                                onNavigateWithReturn = { dest, returnTarget ->
                                    subScreenReturnTarget = returnTarget
                                    currentDestination = dest
                                },
                                onSignOutComplete = onSignOutComplete
                            )
                        }
                    }
                }
            }
        }
    }
}
