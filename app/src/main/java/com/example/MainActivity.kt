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
import androidx.compose.runtime.produceState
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
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.access.AccessRequest
import com.example.data.model.access.UserProfile
import com.example.data.repository.access.AccessBackendClient
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.ClientVersionPolicy
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.access.ProfileSyncResult
import com.example.data.repository.shared.SimlabRepositories
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.ui.components.shared.AppAutoUpdateHost
import com.example.ui.components.access.AppPinLockScreen
import com.example.ui.components.documents.viewer.DocumentViewerBus
import com.example.ui.navigation.BannedAccountScreen
import com.example.ui.navigation.SimlabAppShell
import com.example.ui.screens.access.AuthScreen
import com.example.ui.screens.access.AuthSyncDiagnosticsScreen
import com.example.ui.screens.access.AuthSyncLoadingScreen
import com.example.ui.screens.access.ClientUpdateRequiredScreen
import com.example.ui.screens.access.CrashReportScreen
import com.example.ui.screens.access.PendingApprovalScreen
import com.example.ui.screens.access.RejectedAccountScreen
import com.example.ui.screens.access.TamperedAppScreen
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.domain.legal.LegalInstitutionInfo
import com.example.domain.legal.SimlabLegalPolicies
import com.example.ui.screens.legal.MandatoryLegalConsentScreen
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.SimlabTheme
import com.example.util.AppIntegrityGuard
import com.example.util.AppIntegrityStatus
import com.example.util.AppUpdater
import com.example.util.CacheStorageManager
import com.example.util.CrashReportSummary
import com.example.util.LocalCrashRecorder
import com.example.util.StartupBreadcrumbs
import com.example.util.configureAppCheck
import com.example.worker.LabReminderNotificationDispatcher
import com.example.worker.NetworkConnectivityMonitor
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class NotificationTapRoute(
    val openNotifications: Boolean = false,
    val notificationId: String = "",
    val entityType: String = ""
)

private sealed interface AppGateStage {
    data object CrashReport : AppGateStage
    data object Tampered : AppGateStage
    data object UpdateRequired : AppGateStage
    data object Unauthenticated : AppGateStage
    data class Loading(val uid: String) : AppGateStage
    data class SyncDiagnostics(val uid: String) : AppGateStage
    data class Pending(val uid: String) : AppGateStage
    data class LegalConsentRequired(val uid: String) : AppGateStage
    data class Rejected(val uid: String) : AppGateStage
    data class Banned(val uid: String) : AppGateStage
    data class Active(val uid: String) : AppGateStage
}

private data class MainActivityStartupState(
    val repositories: SimlabRepositories,
    val integrityStatus: AppIntegrityStatus,
    val initialCrashReport: CrashReportSummary?,
    val initialClientPolicy: ClientVersionPolicy,
    val initialUid: String?,
    val initialCachedProfile: UserProfile?,
    val initialSchoolLogoBase64: String,
    val initialGeneralInfo: SystemGeneralInfo?
)

class MainActivity : FragmentActivity() {
    private var notificationTapRoute by mutableStateOf(NotificationTapRoute())
    private var appCheckConfigured = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        StartupBreadcrumbs.record("MainActivity.onCreate")
        enableEdgeToEdge()
        notificationTapRoute = extractNotificationRoute(intent)
        handleIncomingDocumentIntent(intent)

        setContent {
            val dbGeneration by FirestoreProvider.instanceGeneration.collectAsStateWithLifecycle()
            val appContext = remember { applicationContext }
            val appPreferencesRepository = remember { AppPreferencesRepository(appContext) }
            val loadedAppPrefs by appPreferencesRepository
                .observePreferences()
                .map<AppPreferences, AppPreferences?> { it }
                .collectAsStateWithLifecycle(initialValue = null)
            val appPrefs = loadedAppPrefs ?: AppPreferences()
            val startupState by produceState<MainActivityStartupState?>(
                initialValue = null,
                key1 = dbGeneration
            ) {
                value = withContext(Dispatchers.IO) {
                    if (!appCheckConfigured) {
                        configureAppCheck(appContext, intent)
                        appCheckConfigured = true
                    }
                    val repos = SimlabRepositories(appContext)
                    val integrity = AppIntegrityGuard.verifyAppSigningIntegrity(appContext)
                    val crash = LocalCrashRecorder.readLastCrash(appContext)
                    val clientPolicy = repos.systemConfigRepository.getCachedClientPolicy(appContext)
                    var cachedGeneralInfo: SystemGeneralInfo? = null
                    var cachedLogoBase64 = ""
                    var initialUid: String? = null
                    var initialCachedProfile: UserProfile? = null
                    // Pre-warm SharedPreferences & FirebaseAuth caches off Main Thread
                    runCatching {
                        if (repos.systemConfigRepository.hasCachedGeneralInfo(appContext)) {
                            cachedGeneralInfo = repos.systemConfigRepository.getCachedGeneralInfo(appContext)
                        }
                        repos.systemConfigRepository.getCachedPushDispatcherConfig(appContext)
                        cachedLogoBase64 = repos.systemConfigRepository.getCachedSchoolLogoBase64(appContext)
                        SystemPoliciesRepository.getCachedOperationalPolicyStatic(appContext)
                        SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(appContext)
                        SystemPoliciesRepository.getCachedMaintenanceModeStatic(appContext)
                        SystemPoliciesRepository.getCachedReportSignatoryStatic(appContext)
                        val authUser = Firebase.auth.currentUser
                        initialUid = authUser?.uid
                        if (!initialUid.isNullOrBlank()) {
                            initialCachedProfile = repos.authRepository.getCachedUserProfile(initialUid!!)
                        }
                    }
                    MainActivityStartupState(
                        repositories = repos,
                        integrityStatus = integrity,
                        initialCrashReport = crash,
                        initialClientPolicy = clientPolicy,
                        initialUid = initialUid,
                        initialCachedProfile = initialCachedProfile,
                        initialSchoolLogoBase64 = cachedLogoBase64,
                        initialGeneralInfo = cachedGeneralInfo
                    )
                }
            }

            SimlabTheme(
                themeMode = appPrefs.themeMode,
                colorPalette = appPrefs.colorPalette,
                uiDisplayStyle = appPrefs.uiDisplayStyle,
                language = appPrefs.language,
                reduceMotionEnabled = appPrefs.reduceMotionEnabled,
                hapticFeedbackEnabled = appPrefs.hapticFeedbackEnabled
            ) {
                val ready = startupState
                if (ready == null) {
                    AuthSyncLoadingScreen(
                        email = "",
                        reduceMotionEnabled = appPrefs.reduceMotionEnabled
                    )
                } else {
                    SimlabApp(
                        repositories = ready.repositories,
                        appPreferences = appPrefs,
                        appPreferencesLoaded = loadedAppPrefs != null,
                        notificationTapRoute = notificationTapRoute,
                        onConsumedNotificationRoute = { notificationTapRoute = NotificationTapRoute() },
                        preloadedIntegrityStatus = ready.integrityStatus,
                        preloadedCrashReport = ready.initialCrashReport,
                        preloadedClientPolicy = ready.initialClientPolicy,
                        preloadedUid = ready.initialUid,
                        preloadedCachedProfile = ready.initialCachedProfile,
                        preloadedSchoolLogoBase64 = ready.initialSchoolLogoBase64,
                        preloadedGeneralInfo = ready.initialGeneralInfo
                    )
                }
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
        handleIncomingDocumentIntent(intent)
    }

    private fun handleIncomingDocumentIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data ?: return
            DocumentViewerBus.enqueueExternalUri(uri)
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
    onConsumedNotificationRoute: () -> Unit = {},
    preloadedIntegrityStatus: AppIntegrityStatus? = null,
    preloadedCrashReport: CrashReportSummary? = null,
    preloadedClientPolicy: ClientVersionPolicy? = null,
    preloadedUid: String? = null,
    preloadedCachedProfile: UserProfile? = null,
    preloadedSchoolLogoBase64: String = "",
    preloadedGeneralInfo: SystemGeneralInfo? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val integrityStatus = remember(preloadedIntegrityStatus) {
        preloadedIntegrityStatus ?: AppIntegrityGuard.verifyAppSigningIntegrity(context)
    }
    val appUpdater = remember { AppUpdater() }
    var manualUpdateCheckTrigger by remember { mutableIntStateOf(0) }

    var pendingCrashReport by remember(preloadedCrashReport) {
        mutableStateOf(preloadedCrashReport ?: LocalCrashRecorder.readLastCrash(context))
    }
    var clientPolicy by remember(preloadedClientPolicy) {
        mutableStateOf(preloadedClientPolicy ?: repositories.systemConfigRepository.getCachedClientPolicy(context))
    }

    LaunchedEffect(repositories) {
        clientPolicy = repositories.systemConfigRepository.fetchClientPolicyOnce(context)
    }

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
    val initialCachedForUid = remember(activeUid, repositories, preloadedUid, preloadedCachedProfile) {
        when {
            activeUid == null -> null
            preloadedUid == activeUid && preloadedCachedProfile != null -> preloadedCachedProfile
            else -> repositories.authRepository.getCachedUserProfile(activeUid)
        }
    }
    var syncedProfile by remember(activeUid) { mutableStateOf<UserProfile?>(initialCachedForUid) }
    var syncResult by remember(activeUid) { mutableStateOf<ProfileSyncResult?>(null) }
    var syncCompleted by remember(activeUid) { mutableStateOf(false) }
    var syncRetryKey by remember(activeUid) { mutableIntStateOf(0) }
    var wasEverResolved by remember(activeUid) { mutableStateOf(initialCachedForUid != null) }
    var isRefreshingApproval by remember(activeUid) { mutableStateOf(false) }
    var isExpiringSelf by remember(activeUid) { mutableStateOf(false) }
    var pendingStatusMessage by remember(activeUid) { mutableStateOf<String?>(null) }
    var showBannedLogoutConfirm by remember(activeUid) { mutableStateOf(false) }
    var isSigningOut by remember(activeUid) { mutableStateOf(false) }
    var isSubmittingLegal by remember(activeUid) { mutableStateOf(false) }
    var legalErrorMessage by remember(activeUid) { mutableStateOf<String?>(null) }

    val observedSchoolLogoBase64 by remember(repositories) {
        repositories.systemConfigRepository.observeSchoolLogoBase64(context)
    }.collectAsStateWithLifecycle(initialValue = preloadedSchoolLogoBase64)
    val schoolLogoBase64 = observedSchoolLogoBase64.ifBlank { preloadedSchoolLogoBase64 }

    val observedGeneralInfo by remember(activeUid, repositories, context) {
        if (activeUid != null) {
            repositories.systemConfigRepository.observeGeneralInfo(context)
        } else {
            flowOf<SystemGeneralInfo?>(preloadedGeneralInfo)
        }
    }.collectAsStateWithLifecycle(initialValue = preloadedGeneralInfo)
    val effectiveGeneralInfo = observedGeneralInfo ?: preloadedGeneralInfo
    val legalInstitution = remember(effectiveGeneralInfo) {
        LegalInstitutionInfo.fromGeneralInfo(effectiveGeneralInfo)
    }
    val schoolName = remember(effectiveGeneralInfo) {
        effectiveGeneralInfo?.schoolName.orEmpty().trim()
    }

    val isNetworkOnline by NetworkConnectivityMonitor.isOnline.collectAsStateWithLifecycle()

    val observedProfile by remember(activeUid, repositories) {
        if (activeUid != null) repositories.authRepository.observeUserProfile(activeUid) else flowOf(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    val ownAccessRequest by remember(activeUid, repositories) {
        if (activeUid != null) repositories.userRepository.observeOwnAccessRequest(activeUid) else flowOf<AccessRequest?>(null)
    }.collectAsStateWithLifecycle(initialValue = null)

    LaunchedEffect(activeUid, syncRetryKey, repositories) {
        if (activeUid != null) {
            if (!wasEverResolved) {
                syncCompleted = false
            }
            syncResult = null
            val result = repositories.authRepository.syncUserProfileWithResult()
            syncResult = result
            if (result is ProfileSyncResult.Success) {
                syncedProfile = result.profile
            }
            syncCompleted = true
        }
    }

    LaunchedEffect(syncCompleted, observedProfile, syncedProfile) {
        if (observedProfile != null || syncedProfile != null) {
            wasEverResolved = true
        }
    }

    // Prefer live Firestore snapshot; retain cached/synced profile when offline so returning users stay unblocked.
    val resolvedProfile: UserProfile? = when {
        observedProfile != null -> observedProfile
        else -> syncedProfile
    }

    val syncFailedOrTimedOut = syncCompleted &&
        resolvedProfile == null &&
        (syncResult is ProfileSyncResult.Failure || syncResult is ProfileSyncResult.Timeout)

    val gateStage: AppGateStage = when {
        pendingCrashReport != null -> AppGateStage.CrashReport
        !integrityStatus.isTrusted -> AppGateStage.Tampered
        clientPolicy.isUpdateRequired(BuildConfig.VERSION_CODE) -> AppGateStage.UpdateRequired
        activeUid == null -> AppGateStage.Unauthenticated
        !syncCompleted && !wasEverResolved -> AppGateStage.Loading(activeUid)
        syncFailedOrTimedOut -> AppGateStage.SyncDiagnostics(activeUid)
        resolvedProfile == null || resolvedProfile.isRejected -> AppGateStage.Rejected(activeUid)
        resolvedProfile.banned -> AppGateStage.Banned(activeUid)
        resolvedProfile.isPendingApproval -> AppGateStage.Pending(activeUid)
        !resolvedProfile.hasAcceptedCurrentLegal() -> AppGateStage.LegalConsentRequired(activeUid)
        else -> AppGateStage.Active(activeUid)
    }

    LaunchedEffect(gateStage) {
        StartupBreadcrumbs.record("gateStage=${gateStage::class.simpleName}")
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
            if (event == Lifecycle.Event.ON_START &&
                gateStage is AppGateStage.Active &&
                activeUid != null &&
                NetworkConnectivityMonitor.isOnline.value
            ) {
                CloudSyncMonitor.onAppForegrounded(context, activeUid)
                ReminderSyncCoordinator.schedulePeriodicCloudSync(context, true)
            }
            val canLock = activeUid != null && appPreferences.hasConfiguredPin && appPreferences.lockOnBackground
            if (!canLock) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    val now = System.currentTimeMillis()
                    lastBackgroundAtMs = now
                    if (appPreferences.pinTimeoutSeconds <= 0) {
                        isPinUnlocked = false
                        CacheStorageManager.clearSessionTemporaryCaches(context)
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
                        CacheStorageManager.clearSessionTemporaryCaches(context)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val performSignOut: () -> Unit = {
        if (!isSigningOut) {
            isSigningOut = true
            repositories.authRepository.signOut(
                credentialManager = CredentialManager.create(context),
                scope = coroutineScope,
                context = context,
                onComplete = {
                    isSigningOut = false
                    showBannedLogoutConfirm = false
                    justSignedIn = false
                    currentUser = null
                }
            )
        }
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
            AppGateStage.CrashReport -> {
                pendingCrashReport?.let { report ->
                    CrashReportScreen(
                        crashSummary = report,
                        onContinue = {
                            LocalCrashRecorder.clearLastCrash(context)
                            pendingCrashReport = null
                        }
                    )
                }
            }
            AppGateStage.Tampered -> {
                TamperedAppScreen(integrityStatus = integrityStatus)
            }
            AppGateStage.UpdateRequired -> {
                ClientUpdateRequiredScreen(policy = clientPolicy)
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
                AuthSyncLoadingScreen(
                    email = currentUser?.email.orEmpty(),
                    schoolLogoBase64 = schoolLogoBase64,
                    schoolName = schoolName,
                    reduceMotionEnabled = appPreferences.reduceMotionEnabled
                )
            }
            is AppGateStage.SyncDiagnostics -> {
                AuthSyncDiagnosticsScreen(
                    uid = stage.uid,
                    email = currentUser?.email.orEmpty(),
                    isEmailVerified = currentUser?.isEmailVerified == true,
                    firestoreDatabaseId = context.getString(R.string.firestore_database_id),
                    isOnline = isNetworkOnline,
                    syncResult = syncResult,
                    isSigningOut = isSigningOut,
                    onRetry = { syncRetryKey++ },
                    onSignOut = performSignOut
                )
            }
            is AppGateStage.Rejected -> {
                RejectedAccountScreen(
                    userEmail = resolvedProfile?.email?.ifBlank { null } ?: currentUser?.email.orEmpty(),
                    reason = ownAccessRequest?.rejectionReason,
                    isSigningOut = isSigningOut,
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
                    isSigningOut = isSigningOut,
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
                    isSigningOut = isSigningOut,
                    statusMessage = pendingStatusMessage,
                    onRefreshStatus = {
                        if (!isRefreshingApproval && !isExpiringSelf) {
                            coroutineScope.launch {
                                isRefreshingApproval = true
                                pendingStatusMessage = null
                                val refreshResult = repositories.authRepository.syncUserProfileWithResult()
                                syncResult = refreshResult
                                val refreshed = (refreshResult as? ProfileSyncResult.Success)?.profile
                                if (refreshed != null) {
                                    syncedProfile = refreshed
                                }
                                isRefreshingApproval = false
                                pendingStatusMessage = when (refreshResult) {
                                    ProfileSyncResult.Timeout ->
                                        SimlabStrings.pick(
                                            lang,
                                            "Waktu pemeriksaan habis. Periksa koneksi internet lalu coba lagi.",
                                            "Verification timed out. Check your internet connection and try again."
                                        )
                                    is ProfileSyncResult.Failure ->
                                        SimlabStrings.localizeMessage(
                                            refreshResult.reason,
                                            lang,
                                            "Gagal memeriksa status akun ke server.",
                                            "Failed to check account status with server."
                                        )
                                    is ProfileSyncResult.Success -> when {
                                        refreshResult.profile.isRejected ->
                                            SimlabStrings.pick(
                                                lang,
                                                "Permintaan akses tidak ditemukan atau telah dibatalkan.",
                                                "Access request not found or has been cancelled."
                                            )
                                        refreshResult.profile.isActiveApproved ->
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
            is AppGateStage.LegalConsentRequired -> {
                val profile = resolvedProfile
                MandatoryLegalConsentScreen(
                    userEmail = profile?.email?.ifBlank { null } ?: currentUser?.email.orEmpty(),
                    schoolLogoBase64 = schoolLogoBase64,
                    institution = legalInstitution,
                    isExistingUser = (profile?.lastLoginAtMs ?: 0L) > 0L || (profile?.legalAcceptedVersion ?: 0) > 0,
                    isSubmitting = isSubmittingLegal,
                    isSigningOut = isSigningOut,
                    errorMessage = legalErrorMessage,
                    onAccept = {
                        if (!isSubmittingLegal && !isSigningOut) {
                            coroutineScope.launch {
                                isSubmittingLegal = true
                                legalErrorMessage = null
                                val result = repositories.authRepository.acceptLegalPolicies(stage.uid)
                                isSubmittingLegal = false
                                result.onSuccess { acceptedAtMs ->
                                    val base = resolvedProfile ?: UserProfile(
                                        id = stage.uid,
                                        email = currentUser?.email.orEmpty(),
                                        status = UserProfile.STATUS_ACTIVE
                                    )
                                    syncedProfile = base.copy(
                                        legalAcceptedVersion = maxOf(
                                            base.legalAcceptedVersion,
                                            SimlabLegalPolicies.CURRENT_LEGAL_VERSION
                                        ),
                                        acceptedTermsVersion = SimlabLegalPolicies.TERMS_VERSION,
                                        acceptedPrivacyVersion = SimlabLegalPolicies.PRIVACY_VERSION,
                                        legalAcceptedAtMs = acceptedAtMs
                                    )
                                }.onFailure { err ->
                                    legalErrorMessage = err.message ?: SimlabStrings.pick(
                                        lang,
                                        "Gagal menyimpan persetujuan. Coba lagi.",
                                        "Failed to save consent. Please try again."
                                    )
                                }
                            }
                        }
                    },
                    onSignOut = performSignOut
                )
            }
            is AppGateStage.Active -> {
                LaunchedEffect(stage.uid) {
                    CloudSyncMonitor.onAuthenticatedSessionStarted(context, stage.uid)
                    ReminderSyncCoordinator.schedulePeriodicCloudSync(context, true)
                }
                key(stage.uid, repositories.firestoreGeneration) {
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
