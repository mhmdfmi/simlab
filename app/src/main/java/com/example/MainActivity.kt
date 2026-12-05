package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AccessRequest
import com.example.data.model.UserProfile
import com.example.data.repository.AccessBackendClient
import com.example.data.repository.AppPreferences
import com.example.data.repository.SimlabRepositories
import com.example.ui.components.AppAutoUpdateHost
import com.example.ui.components.AppPinLockScreen
import com.example.ui.navigation.BannedAccountScreen
import com.example.ui.navigation.SimlabAppShell
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.AuthSyncLoadingScreen
import com.example.ui.screens.PendingApprovalScreen
import com.example.ui.screens.RejectedAccountScreen
import com.example.ui.screens.TamperedAppScreen
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.SimlabTheme
import com.example.util.AppIntegrityGuard
import com.example.util.AppUpdater
import com.example.util.configureAppCheck
import com.example.worker.LabReminderNotificationDispatcher
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

data class NotificationTapRoute(
    val openNotifications: Boolean = false,
    val notificationId: String = "",
    val entityType: String = ""
)

private sealed interface AppGateStage {
    data object Tampered : AppGateStage
    data object Unauthenticated : AppGateStage
    data class Loading(val uid: String) : AppGateStage
    data class Pending(val uid: String) : AppGateStage
    data class Rejected(val uid: String) : AppGateStage
    data class Banned(val uid: String) : AppGateStage
    data class Active(val uid: String) : AppGateStage
}

class MainActivity : FragmentActivity() {
    private var notificationTapRoute by mutableStateOf(NotificationTapRoute())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        notificationTapRoute = extractNotificationRoute(intent)

        val repositories = SimlabRepositories(this)

        setContent {
            val loadedAppPrefs by repositories.appPreferencesRepository
                .observePreferences()
                .map<AppPreferences, AppPreferences?> { it }
                .collectAsStateWithLifecycle(initialValue = null)
            val appPrefs = loadedAppPrefs ?: AppPreferences()

            SimlabTheme(
                themeMode = appPrefs.themeMode,
                colorPalette = appPrefs.colorPalette,
                uiDisplayStyle = appPrefs.uiDisplayStyle,
                language = appPrefs.language,
                reduceMotionEnabled = appPrefs.reduceMotionEnabled,
                hapticFeedbackEnabled = appPrefs.hapticFeedbackEnabled
            ) {
                SimlabApp(
                    repositories = repositories,
                    appPreferences = appPrefs,
                    appPreferencesLoaded = loadedAppPrefs != null,
                    notificationTapRoute = notificationTapRoute,
                    onConsumedNotificationRoute = { notificationTapRoute = NotificationTapRoute() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val parsed = extractNotificationRoute(intent)
        if (parsed.openNotifications) {
            notificationTapRoute = parsed
        }
    }

    private fun extractNotificationRoute(intent: Intent?): NotificationTapRoute {
        if (intent == null) return NotificationTapRoute()
        val navDest = intent.getStringExtra(LabReminderNotificationDispatcher.EXTRA_NAVIGATE_DESTINATION).orEmpty()
        val notifId = intent.getStringExtra(LabReminderNotificationDispatcher.EXTRA_NOTIFICATION_ID).orEmpty()
        val entityType = intent.getStringExtra(LabReminderNotificationDispatcher.EXTRA_ENTITY_TYPE).orEmpty()
        val isFromNotification = navDest == LabReminderNotificationDispatcher.NAV_DEST_NOTIFICATIONS ||
            notifId.isNotBlank() ||
            intent.hasExtra("google.message_id")
        return if (isFromNotification) {
            NotificationTapRoute(
                openNotifications = true,
                notificationId = notifId,
                entityType = entityType
            )
        } else {
            NotificationTapRoute()
        }
    }
}

@Composable
fun SimlabApp(
    repositories: SimlabRepositories,
    appPreferences: AppPreferences = AppPreferences(),
    appPreferencesLoaded: Boolean = true,
    notificationTapRoute: NotificationTapRoute = NotificationTapRoute(),
    onConsumedNotificationRoute: () -> Unit = {}
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val integrityStatus = remember { AppIntegrityGuard.verifyAppSigningIntegrity(context) }
    val appUpdater = remember { AppUpdater() }
    var manualUpdateCheckTrigger by remember { mutableIntStateOf(0) }

    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    var justSignedIn by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val nextUser = auth.currentUser
            if (currentUser == null && nextUser != null) {
                justSignedIn = true
            }
            currentUser = nextUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val activeUid = currentUser?.uid
    var syncedProfile by remember(activeUid) { mutableStateOf<UserProfile?>(null) }
    var syncCompleted by remember(activeUid) { mutableStateOf(false) }
    var wasEverResolved by remember(activeUid) { mutableStateOf(false) }
    var isRefreshingApproval by remember(activeUid) { mutableStateOf(false) }
    var isExpiringSelf by remember(activeUid) { mutableStateOf(false) }
    var pendingStatusMessage by remember(activeUid) { mutableStateOf<String?>(null) }
    var showBannedLogoutConfirm by remember(activeUid) { mutableStateOf(false) }

    val observedProfile by remember(activeUid) {
        if (activeUid != null) repositories.authRepository.observeUserProfile(activeUid) else flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    val ownAccessRequest by remember(activeUid) {
        if (activeUid != null) repositories.userRepository.observeOwnAccessRequest(activeUid) else flowOf<AccessRequest?>(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(activeUid) {
        if (activeUid != null) {
            syncedProfile = repositories.authRepository.syncUserProfile()
            syncCompleted = true
        }
    }

    LaunchedEffect(observedProfile, syncedProfile) {
        if (observedProfile != null || syncedProfile != null) {
            wasEverResolved = true
        }
    }

    val resolvedProfile: UserProfile? = when {
        observedProfile != null -> observedProfile
        !wasEverResolved -> syncedProfile
        syncCompleted -> null
        else -> syncedProfile
    }

    val gateStage: AppGateStage = when {
        !integrityStatus.isTrusted -> AppGateStage.Tampered
        activeUid == null -> AppGateStage.Unauthenticated
        !syncCompleted && resolvedProfile == null -> AppGateStage.Loading(activeUid)
        resolvedProfile == null || resolvedProfile.isRejected -> AppGateStage.Rejected(activeUid)
        resolvedProfile.banned -> AppGateStage.Banned(activeUid)
        resolvedProfile.isPendingApproval -> AppGateStage.Pending(activeUid)
        else -> AppGateStage.Active(activeUid)
    }

    var initialPinResolved by remember(activeUid) { mutableStateOf(false) }
    var isPinUnlocked by remember(activeUid) { mutableStateOf(false) }
    var lastBackgroundAtMs by remember(activeUid) { mutableLongStateOf(appPreferences.lastBackgroundAtMs) }

    LaunchedEffect(activeUid, appPreferencesLoaded) {
        if (activeUid != null && appPreferencesLoaded && !initialPinResolved) {
            isPinUnlocked = !appPreferences.hasConfiguredPin
            lastBackgroundAtMs = appPreferences.lastBackgroundAtMs
            initialPinResolved = true
        }
    }

    DisposableEffect(
        lifecycleOwner,
        activeUid,
        appPreferences.hasConfiguredPin,
        appPreferences.lockOnBackground,
        appPreferences.pinTimeoutSeconds
    ) {
        val observer = LifecycleEventObserver { _, event ->
            val canLock = activeUid != null && appPreferences.hasConfiguredPin && appPreferences.lockOnBackground
            if (!canLock) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val now = System.currentTimeMillis()
                    lastBackgroundAtMs = now
                    if (appPreferences.pinTimeoutSeconds <= 0) {
                        isPinUnlocked = false
                    }
                    coroutineScope.launch {
                        repositories.appPreferencesRepository.setLastBackgroundAtMs(now)
                    }
                }
                Lifecycle.Event.ON_START -> {
                    val timeoutMs = appPreferences.pinTimeoutSeconds.coerceAtLeast(0) * 1000L
                    val bgAt = if (lastBackgroundAtMs > 0L) lastBackgroundAtMs else appPreferences.lastBackgroundAtMs
                    if (timeoutMs == 0L || (bgAt > 0L && (System.currentTimeMillis() - bgAt) >= timeoutMs)) {
                        isPinUnlocked = false
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val performSignOut: () -> Unit = {
        repositories.authRepository.signOut(
            credentialManager = credentialManager,
            scope = coroutineScope,
            context = context,
            onComplete = {
                justSignedIn = false
                currentUser = null
            }
        )
    }

    val sessionRevoked by remember(activeUid, appPreferences.deviceSessionId, gateStage) {
        if (gateStage is AppGateStage.Active && activeUid != null && appPreferences.deviceSessionId.isNotBlank()) {
            repositories.securitySessionRepository.observeIsCurrentSessionRevoked(
                userId = activeUid,
                sessionId = appPreferences.deviceSessionId
            )
        } else {
            flowOf(false)
        }
    }.collectAsStateWithLifecycle(initialValue = false)

    LaunchedEffect(sessionRevoked) {
        if (sessionRevoked) {
            Toast.makeText(
                context,
                SimlabStrings.pick(
                    lang,
                    "Sesi perangkat ini telah diakhiri dari perangkat lain.",
                    "This device session was terminated from another device."
                ),
                Toast.LENGTH_LONG
            ).show()
            performSignOut()
        }
    }

    AnimatedContent(
        targetState = gateStage,
        transitionSpec = {
            if (appPreferences.reduceMotionEnabled) {
                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            } else {
                (fadeIn(tween(260)) + scaleIn(initialScale = 0.98f, animationSpec = tween(260))) togetherWith
                    fadeOut(tween(180))
            }
        },
        label = "auth_shell_transition"
    ) { stage ->
        when (stage) {
            AppGateStage.Tampered -> {
                TamperedAppScreen(reason = integrityStatus.reason)
            }
            AppGateStage.Unauthenticated -> {
                AuthScreen(
                    authRepository = repositories.authRepository,
                    systemConfigRepository = repositories.systemConfigRepository,
                    onAuthSuccess = {
                        justSignedIn = true
                        currentUser = Firebase.auth.currentUser
                    }
                )
            }
            is AppGateStage.Loading -> {
                AuthSyncLoadingScreen(email = currentUser?.email.orEmpty())
            }
            is AppGateStage.Rejected -> {
                RejectedAccountScreen(
                    userEmail = resolvedProfile?.email?.ifBlank { null } ?: currentUser?.email.orEmpty(),
                    reason = ownAccessRequest?.rejectionReason,
                    onSignOut = performSignOut
                )
            }
            is AppGateStage.Banned -> {
                val bannedProfile = resolvedProfile ?: UserProfile(
                    id = stage.uid,
                    email = currentUser?.email.orEmpty(),
                    banned = true
                )
                BannedAccountScreen(
                    userProfile = bannedProfile,
                    showLogoutConfirm = showBannedLogoutConfirm,
                    onShowLogoutConfirm = { showBannedLogoutConfirm = it },
                    onConfirmLogout = performSignOut
                )
            }
            is AppGateStage.Pending -> {
                val profile = resolvedProfile
                val expiresAtMs = (ownAccessRequest?.expiresAtMs?.takeIf { it > 0L }
                    ?: profile?.expiresAtMs?.takeIf { it > 0L }
                    ?: 0L)
                PendingApprovalScreen(
                    userEmail = profile?.email?.ifBlank { null } ?: currentUser?.email.orEmpty(),
                    userName = profile?.name?.ifBlank { null } ?: currentUser?.displayName.orEmpty(),
                    expiresAtMs = expiresAtMs,
                    isRefreshing = isRefreshingApproval,
                    isExpiring = isExpiringSelf,
                    statusMessage = pendingStatusMessage,
                    onRefreshStatus = {
                        if (!isRefreshingApproval && !isExpiringSelf) {
                            coroutineScope.launch {
                                isRefreshingApproval = true
                                pendingStatusMessage = null
                                val refreshed = repositories.authRepository.syncUserProfile()
                                syncedProfile = refreshed
                                isRefreshingApproval = false
                                pendingStatusMessage = when {
                                    refreshed == null || refreshed.isRejected ->
                                        SimlabStrings.pick(
                                            lang,
                                            "Permintaan akses tidak ditemukan atau telah dibatalkan.",
                                            "Access request not found or has been cancelled."
                                        )
                                    refreshed.isActiveApproved ->
                                        SimlabStrings.pick(
                                            lang,
                                            "Akses disetujui! Memuat aplikasi...",
                                            "Access approved! Loading application..."
                                        )
                                    else ->
                                        SimlabStrings.pick(
                                            lang,
                                            "Masih menunggu persetujuan Creator Web.",
                                            "Still waiting for Creator Web approval."
                                        )
                                }
                            }
                        }
                    },
                    onExpiredAutoCleanup = {
                        if (!isExpiringSelf) {
                            coroutineScope.launch {
                                isExpiringSelf = true
                                AccessBackendClient.expireSelfRequest(context, repositories.db)
                                isExpiringSelf = false
                                performSignOut()
                            }
                        }
                    },
                    onSignOut = performSignOut
                )
            }
            is AppGateStage.Active -> {
                key(stage.uid) {
                    val showPinLock = appPreferences.hasConfiguredPin && (!initialPinResolved || !isPinUnlocked)
                    Box(modifier = Modifier.fillMaxSize()) {
                        SimlabAppShell(
                            userId = stage.uid,
                            justSignedIn = justSignedIn,
                            initialNotificationRoute = notificationTapRoute,
                            onConsumedInitialNotificationRoute = onConsumedNotificationRoute,
                            onLoginLogged = { justSignedIn = false },
                            repositories = repositories,
                            appPreferences = appPreferences,
                            onCheckAppUpdates = { manualUpdateCheckTrigger++ },
                            onSignOutComplete = {
                                justSignedIn = false
                                currentUser = null
                            }
                        )
                        if (showPinLock) {
                            AppPinLockScreen(
                                userEmail = resolvedProfile?.email?.ifBlank { null } ?: currentUser?.email.orEmpty(),
                                biometricUnlockEnabled = appPreferences.biometricUnlockEnabled,
                                pinLockedUntilMs = appPreferences.pinLockedUntilMs,
                                onVerifyPin = { pin -> repositories.appPreferencesRepository.verifyPin(pin) },
                                onVerifyPinDetailed = { pin -> repositories.appPreferencesRepository.verifyPinDetailed(pin) },
                                onUnlocked = {
                                    lastBackgroundAtMs = 0L
                                    isPinUnlocked = true
                                    coroutineScope.launch {
                                        repositories.appPreferencesRepository.setLastBackgroundAtMs(0L)
                                    }
                                },
                                onSignOutRequested = {
                                    isPinUnlocked = true
                                    performSignOut()
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    AppAutoUpdateHost(
        appUpdater = appUpdater,
        autoCheckEnabled = integrityStatus.isTrusted,
        manualCheckTrigger = manualUpdateCheckTrigger
    )
}
