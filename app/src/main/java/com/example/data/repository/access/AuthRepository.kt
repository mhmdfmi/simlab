package com.example.data.repository.access

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.model.access.AddressDetail
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import com.example.util.CacheStorageManager
import com.example.util.StartupBreadcrumbs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.FirestoreProvider

sealed interface ProfileSyncResult {
    data class Success(val profile: UserProfile) : ProfileSyncResult
    data class Failure(
        val reason: String,
        val firestoreCode: FirebaseFirestoreException.Code? = null,
        val throwable: Throwable? = null
    ) : ProfileSyncResult
    data object Timeout : ProfileSyncResult
}

private class SessionChangedDuringSyncException :
    IllegalStateException("Sesi akun Firebase berubah saat sinkronisasi profil berlangsung.")

private data class VerifiedAuthTokenState(
    val email: String = "",
    val emailVerified: Boolean = false,
    val hasSysadminClaim: Boolean = false,
    val isTokenResolved: Boolean = true
)

class AuthRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context), context.applicationContext)

    private val auth: FirebaseAuth
        get() = Firebase.auth

    @Volatile
    private var activeDb: FirebaseFirestore = db

    private val usersCollection
        get() = activeDb.collection("users")

    private val accessRequestsCollection
        get() = activeDb.collection("access_requests")

    private val _currentUserProfile = MutableStateFlow<UserProfile?>(null)
    val currentUserProfile: Flow<UserProfile?> = _currentUserProfile.asStateFlow()

    private val verifiedTokenStateByUid = ConcurrentHashMap<String, VerifiedAuthTokenState>()

    private val profileCache: UserProfileLocalCache? =
        appContext?.let { UserProfileLocalCache(it) }

    fun getCachedUserProfile(userId: String): UserProfile? {
        if (userId.isBlank()) return null
        val cached = profileCache?.loadProfile(userId) ?: return null
        val currentAuthUser = runCatching { auth.currentUser }.getOrNull()
        val tokenState = verifiedTokenStateByUid[userId] ?: if (currentAuthUser != null && currentAuthUser.uid == userId) {
            val email = currentAuthUser.email.orEmpty().trim().lowercase()
            VerifiedAuthTokenState(
                email = email,
                emailVerified = currentAuthUser.isEmailVerified,
                hasSysadminClaim = false,
                isTokenResolved = email.isNotBlank()
            )
        } else {
            return null
        }
        return cached.withVerifiedAuthState(tokenState)
    }

    private fun mergeLocalLegalConsent(profile: UserProfile): UserProfile {
        val localConsent = profileCache?.getLegalConsent(profile.id) ?: return profile
        return if (localConsent.version > profile.legalAcceptedVersion) {
            profile.copy(
                legalAcceptedVersion = localConsent.version,
                acceptedTermsVersion = localConsent.termsVersion,
                acceptedPrivacyVersion = localConsent.privacyVersion,
                legalAcceptedAtMs = localConsent.acceptedAtMs
            )
        } else {
            profile
        }
    }

    private fun UserProfile.withVerifiedAuthState(tokenState: VerifiedAuthTokenState): UserProfile {
        return copy(
            hasSysadminClaim = tokenState.hasSysadminClaim,
            isAuthTokenVerified = tokenState.isTokenResolved,
            authTokenEmail = tokenState.email,
            isAuthEmailVerified = tokenState.emailVerified
        )
    }

    private suspend fun resolveAuthTokenState(
        user: FirebaseUser,
        forceRefresh: Boolean = false
    ): VerifiedAuthTokenState {
        val tokenResult = runCatching { user.getIdToken(forceRefresh).await() }.getOrNull()
        val tokenEmail = ((tokenResult?.claims?.get("email") as? String) ?: user.email)
            .orEmpty()
            .trim()
            .lowercase()
        val claimEmailVerified = (tokenResult?.claims?.get("email_verified") as? Boolean)
            ?: user.isEmailVerified
        val effectiveEmailVerified = user.isEmailVerified && claimEmailVerified
        val hasSysadmin = effectiveEmailVerified && (tokenResult?.claims?.get("sysadmin") == true)
        val state = VerifiedAuthTokenState(
            email = tokenEmail,
            emailVerified = effectiveEmailVerified,
            hasSysadminClaim = hasSysadmin,
            isTokenResolved = true
        )
        verifiedTokenStateByUid[user.uid] = state
        return state
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        val targetDb = appContext?.let { FirestoreProvider.getFirestore(it) } ?: activeDb
        activeDb = targetDb
        return targetDb.collection("users").document(userId).snapshots()
            .map { snapshot ->
                val currentAuthUser = runCatching { auth.currentUser }.getOrNull()
                if (currentAuthUser == null || currentAuthUser.uid != userId) {
                    null
                } else if (!snapshot.exists()) {
                    _currentUserProfile.value = null
                    profileCache?.clearProfile(userId)
                    null
                } else {
                    val tokenState = verifiedTokenStateByUid[userId]
                        ?: resolveAuthTokenState(currentAuthUser, forceRefresh = false)
                    snapshot.toObject(UserProfile::class.java)
                        ?.let { mergeLocalLegalConsent(it) }
                        ?.withVerifiedAuthState(tokenState)
                        ?.also {
                            _currentUserProfile.value = it
                            profileCache?.saveProfile(it)
                        }
                }
            }
            .catch { error ->
                Log.w("AuthRepo", "Gagal memantau profil pengguna: ${error.message}")
                val activeUid = runCatching { auth.currentUser?.uid }.getOrNull()
                if (activeUid == userId) {
                    emit(_currentUserProfile.value?.takeIf { it.id == userId || it.id.isBlank() })
                } else {
                    emit(null)
                }
            }
    }

    suspend fun syncUserProfileWithResult(
        timeoutMs: Long = DEFAULT_SYNC_TIMEOUT_MS
    ): ProfileSyncResult = withContext(Dispatchers.IO) {
        val initialUser = auth.currentUser
        if (initialUser == null) {
            StartupBreadcrumbs.record("syncUserProfile.no_user")
            return@withContext ProfileSyncResult.Failure(
                reason = "Sesi autentikasi Firebase tidak ditemukan.",
                firestoreCode = FirebaseFirestoreException.Code.UNAUTHENTICATED
            )
        }
        if (_currentUserProfile.value?.id?.takeIf { it.isNotBlank() } != initialUser.uid) {
            _currentUserProfile.value = null
        }
        StartupBreadcrumbs.record("syncUserProfile.start(uid=${initialUser.uid.take(8)})")

        if (appContext != null) {
            activeDb = FirestoreProvider.awaitReadyFirestore(appContext)
        }

        val result = runSyncWithRetries(
            timeoutMs = timeoutMs,
            maxAttempts = 3,
            onBeforeLoop = {
                val needsTokenCheck = verifiedTokenStateByUid[initialUser.uid] == null ||
                    !initialUser.isEmailVerified
                if (needsTokenCheck) {
                    withTimeoutOrNull(2_500L) {
                        runCatching { initialUser.reload().await() }
                    }
                    if (com.example.worker.NetworkConnectivityMonitor.isOnline.value) {
                        withTimeoutOrNull(3_000L) {
                            runCatching { initialUser.getIdToken(true).await() }
                        }
                    }
                }
            },
            onRetryRefreshToken = { attempt, fsEx ->
                Log.w(
                    "AuthRepo",
                    "Sinkronisasi profil percobaan $attempt gagal (${fsEx?.code}), menyegarkan token autentikasi..."
                )
                val user = auth.currentUser
                if (user != null && user.uid == initialUser.uid) {
                    verifiedTokenStateByUid.remove(user.uid)
                    withTimeoutOrNull(2_500L) { runCatching { user.reload().await() } }
                    withTimeoutOrNull(3_000L) { runCatching { user.getIdToken(true).await() } }
                }
            },
            onRetryTerminatedClient = {
                if (appContext != null) {
                    Log.w("AuthRepo", "Klien Firestore lama sudah diterminasi; mengambil instance Firestore baru...")
                    FirestoreProvider.invalidateIfTerminated(activeDb)
                    activeDb = FirestoreProvider.awaitReadyFirestore(appContext)
                }
            },
            attemptBlock = { _ ->
                val user = auth.currentUser
                    ?: throw SessionChangedDuringSyncException()
                if (user.uid != initialUser.uid) {
                    throw SessionChangedDuringSyncException()
                }
                val profile = executeSyncUserProfile(user)
                withContext(NonCancellable) {
                    _currentUserProfile.value = profile
                    profileCache?.saveProfile(profile)
                }
                profile
            }
        )

        when (result) {
            is ProfileSyncResult.Success ->
                StartupBreadcrumbs.record("syncUserProfile.success(role=${result.profile.role})")
            is ProfileSyncResult.Failure ->
                StartupBreadcrumbs.record("syncUserProfile.failure(code=${result.firestoreCode?.name ?: "NONE"})")
            ProfileSyncResult.Timeout ->
                StartupBreadcrumbs.record("syncUserProfile.timeout(${timeoutMs}ms)")
        }
        result
    }

    suspend fun syncUserProfile(): UserProfile? = when (val result = syncUserProfileWithResult()) {
        is ProfileSyncResult.Success -> result.profile
        is ProfileSyncResult.Failure, ProfileSyncResult.Timeout -> null
    }

    companion object {
        const val DEFAULT_SYNC_TIMEOUT_MS = 12_000L

        internal fun unwrapFirestoreException(error: Throwable): FirebaseFirestoreException? {
            var current: Throwable? = error
            while (current != null) {
                if (current is FirebaseFirestoreException) return current
                current = current.cause
            }
            return null
        }

        internal fun isTransientFirestoreCode(code: FirebaseFirestoreException.Code?): Boolean =
            code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                code == FirebaseFirestoreException.Code.UNAUTHENTICATED ||
                code == FirebaseFirestoreException.Code.ABORTED ||
                code == FirebaseFirestoreException.Code.UNAVAILABLE

        internal suspend fun runSyncWithRetries(
            timeoutMs: Long = DEFAULT_SYNC_TIMEOUT_MS,
            maxAttempts: Int = 3,
            onBeforeLoop: suspend () -> Unit = {},
            onRetryRefreshToken: suspend (attempt: Int, fsEx: FirebaseFirestoreException?) -> Unit = { _, _ -> },
            onRetryTerminatedClient: (suspend () -> Unit)? = null,
            attemptBlock: suspend (attempt: Int) -> UserProfile
        ): ProfileSyncResult {
            return try {
                withTimeout(timeoutMs) {
                    onBeforeLoop()
                    for (attempt in 1..maxAttempts) {
                        try {
                            val profile = attemptBlock(attempt)
                            return@withTimeout ProfileSyncResult.Success(profile)
                        } catch (e: TimeoutCancellationException) {
                            throw e
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: SessionChangedDuringSyncException) {
                            Log.w("AuthRepo", "Sesi Firebase berubah saat sinkronisasi profil.", e)
                            return@withTimeout ProfileSyncResult.Failure(
                                reason = e.message ?: "Sesi akun berubah saat sinkronisasi.",
                                firestoreCode = FirebaseFirestoreException.Code.ABORTED,
                                throwable = e
                            )
                        } catch (e: Exception) {
                            val fsEx = unwrapFirestoreException(e)
                            val terminatedClient = FirestoreProvider.isTerminatedClientError(e)
                            if (attempt < maxAttempts && terminatedClient && onRetryTerminatedClient != null) {
                                Log.w("AuthRepo", "Klien Firestore sudah diterminasi (percobaan $attempt/$maxAttempts), mencoba ulang dengan klien baru...")
                                onRetryTerminatedClient()
                                delay(40L)
                                continue
                            }
                            val transient = isTransientFirestoreCode(fsEx?.code)
                            if (attempt < maxAttempts && transient) {
                                onRetryRefreshToken(attempt, fsEx)
                                delay(if (attempt == 1) 60L else 180L)
                                continue
                            }
                            Log.e("AuthRepo", "Gagal sinkronisasi user profile (percobaan $attempt/$maxAttempts)", e)
                            val friendlyReason = when {
                                terminatedClient ->
                                    "Sesi cache database lokal baru saja disegarkan. Ketuk Coba Lagi untuk menyinkronkan profil."
                                fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                                    "Izin akses Firestore ditolak (PERMISSION_DENIED). Pastikan akun/aturan database sesuai."
                                fsEx?.code == FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                                    "Token sesi autentikasi ditolak server (UNAUTHENTICATED). Silakan masuk ulang."
                                fsEx?.code == FirebaseFirestoreException.Code.UNAVAILABLE ->
                                    "Server Firestore tidak dapat dijangkau (UNAVAILABLE). Periksa koneksi internet Anda."
                                else -> fsEx?.localizedMessage
                                    ?: e.localizedMessage
                                    ?: "Gagal menyinkronkan profil pengguna."
                            }
                            return@withTimeout ProfileSyncResult.Failure(
                                reason = friendlyReason,
                                firestoreCode = fsEx?.code,
                                throwable = e
                            )
                        }
                    }
                    ProfileSyncResult.Failure(
                        reason = "Sinkronisasi profil gagal setelah $maxAttempts percobaan."
                    )
                }
            } catch (_: TimeoutCancellationException) {
                Log.e("AuthRepo", "Sinkronisasi profil melebihi batas waktu ${timeoutMs}ms")
                ProfileSyncResult.Timeout
            } catch (e: CancellationException) {
                throw e
            }
        }

        internal suspend fun runBoundedSignOutCleanup(
            stepTimeoutMs: Long = 1_200L,
            clearSubscriptions: suspend () -> Unit = {},
            clearCredentials: suspend () -> Unit = {},
            clearLocalState: suspend () -> Unit = {}
        ) {
            runCatching {
                withTimeoutOrNull(stepTimeoutMs) {
                    runCatching { clearSubscriptions() }
                }
            }
            runCatching { clearLocalState() }
            runCatching {
                withTimeoutOrNull(stepTimeoutMs) {
                    runCatching { clearCredentials() }
                }
            }
        }
    }

    private suspend fun getDocumentServerPreferred(
        docRef: com.google.firebase.firestore.DocumentReference
    ): com.google.firebase.firestore.DocumentSnapshot {
        if (!com.example.worker.NetworkConnectivityMonitor.isOnline.value) {
            return docRef.get().await()
        }
        return try {
            docRef.get(Source.SERVER).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val fsEx = unwrapFirestoreException(e)
            if (fsEx?.code == FirebaseFirestoreException.Code.UNAVAILABLE) {
                docRef.get().await()
            } else {
                throw e
            }
        }
    }

    private suspend fun executeSyncUserProfile(user: FirebaseUser): UserProfile {
        val docRef = usersCollection.document(user.uid)
        val snapshot = getDocumentServerPreferred(docRef)

        val tokenState = resolveAuthTokenState(user, forceRefresh = false)
        val normalizedEmail = tokenState.email
        val isVerifiedPermCreator = tokenState.emailVerified &&
            UserProfile.isPermanentCreatorEmailAddress(normalizedEmail)

            val profile: UserProfile
            if (snapshot.exists()) {
                val existing = snapshot.toObject(UserProfile::class.java)
                if (isVerifiedPermCreator && (
                        existing?.role != UserRole.CREATOR_WEB.code ||
                            !existing.isSystemOwner ||
                            existing.banned ||
                            existing.status != UserProfile.STATUS_ACTIVE ||
                            existing.assignedMajorId != "ALL"
                        )
                ) {
                    profile = (existing ?: UserProfile(
                        id = user.uid,
                        email = normalizedEmail,
                        name = user.displayName ?: "Creator Web"
                    )).copy(
                        role = UserRole.CREATOR_WEB.code,
                        status = UserProfile.STATUS_ACTIVE,
                        isSystemOwner = true,
                        banned = false,
                        assignedMajorId = "ALL",
                        assignedMajorCode = "ALL",
                        assignedLabIds = existing?.assignedLabIds?.takeIf { it.isNotEmpty() } ?: listOf("ALL")
                    )
                    docRef.update(
                        mapOf(
                            "role" to profile.role,
                            "status" to UserProfile.STATUS_ACTIVE,
                            "isSystemOwner" to true,
                            "banned" to false,
                            "assignedMajorId" to "ALL",
                            "assignedMajorCode" to "ALL",
                            "assignedLabIds" to profile.assignedLabIds,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    profile = existing ?: UserProfile(
                        id = user.uid,
                        email = normalizedEmail,
                        name = user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(120) ?: "Pemohon Akses",
                        role = UserProfile.ROLE_PENDING,
                        status = UserProfile.STATUS_PENDING_APPROVAL
                    )
                    val verifiedExisting = profile.withVerifiedAuthState(tokenState)
                    if (!isVerifiedPermCreator && verifiedExisting.isPendingApproval) {
                        ensurePendingAccessRequestExists(user, verifiedExisting)
                    }
                }
            } else if (isVerifiedPermCreator) {
                val creatorName = user.displayName?.ifBlank { null } ?: "Creator Web"
                profile = UserProfile(
                    id = user.uid,
                    email = normalizedEmail,
                    name = creatorName,
                    role = UserRole.CREATOR_WEB.code,
                    status = UserProfile.STATUS_ACTIVE,
                    assignedMajorId = "ALL",
                    assignedMajorCode = "ALL",
                    assignedLabIds = listOf("ALL"),
                    banned = false,
                    isSystemOwner = true
                )
                docRef.set(
                    mapOf(
                        "email" to profile.email,
                        "name" to profile.name,
                        "role" to profile.role,
                        "status" to UserProfile.STATUS_ACTIVE,
                        "assignedMajorId" to "ALL",
                        "assignedMajorCode" to "ALL",
                        "assignedLabIds" to listOf("ALL"),
                        "phone" to "",
                        "position" to "",
                        "nipNim" to "",
                        "username" to "",
                        "address" to "",
                        "avatarBase64" to "",
                        "banned" to false,
                        "isSystemOwner" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                // Cek terlebih dahulu ke server Vercel apakah email ini sudah menuntaskan undangan atau pre-register
                val claimed = if (appContext != null) {
                    AccessBackendClient.claimCompletedInviteByEmail(appContext, activeDb).getOrDefault(false)
                } else {
                    false
                }
                if (claimed) {
                    val claimedSnap = getDocumentServerPreferred(docRef)
                    val claimedProfile = claimedSnap.toObject(UserProfile::class.java)
                        ?.withVerifiedAuthState(tokenState)
                    if (claimedProfile != null) {
                        _currentUserProfile.value = claimedProfile
                        return claimedProfile
                    }
                }

                // Cek dokumen legacy pre-registered dengan docId = normalizedEmail (jika dibuat oleh Creator sebelum sistem undangan).
                // Jangan menelan PERMISSION_DENIED/UNAUTHENTICATED agar retry token propagation dapat berjalan dengan benar.
                val legacyPreDoc = if (normalizedEmail.isNotBlank()) {
                    val snapById = getDocumentServerPreferred(
                        usersCollection.document(normalizedEmail.replace("/", "_"))
                    )
                    if (snapById.exists()) snapById else null
                } else null
                val legacyProfile = legacyPreDoc?.toObject(UserProfile::class.java)
                val isLegacyApproved = legacyProfile != null &&
                    !legacyProfile.banned &&
                    legacyProfile.effectiveStatus == UserProfile.STATUS_ACTIVE &&
                    (legacyProfile.assignedMajorId.isNotBlank() || legacyProfile.assignedLabIds.isNotEmpty())

                if (isLegacyApproved) {
                    profile = legacyProfile!!.copy(
                        id = user.uid,
                        email = normalizedEmail,
                        status = UserProfile.STATUS_ACTIVE
                    )
                    docRef.set(
                        mapOf(
                            "email" to profile.email,
                            "name" to profile.name.ifBlank { user.displayName ?: "Pengelola Lab" },
                            "role" to profile.role,
                            "status" to UserProfile.STATUS_ACTIVE,
                            "assignedMajorId" to profile.assignedMajorId,
                            "assignedMajorCode" to profile.assignedMajorCode,
                            "assignedLabIds" to profile.assignedLabIds,
                            "phone" to profile.phone,
                            "position" to profile.position,
                            "nipNim" to profile.nipNim,
                            "username" to profile.username,
                            "address" to profile.address,
                            "avatarBase64" to profile.avatarBase64,
                            "banned" to false,
                            "isSystemOwner" to profile.isSystemOwner,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                    if (legacyPreDoc.id != user.uid) {
                        runCatching { legacyPreDoc.reference.delete().await() }
                    }
                } else {
                    // Akun asing tanpa undangan -> masuk antrean tunggu 24 jam (Zero-Trust)
                    val nowMs = System.currentTimeMillis()
                    val expiresAtMs = nowMs + UserProfile.APPROVAL_WINDOW_MS
                    val displayName = user.displayName?.trim()?.takeIf { it.isNotBlank() }?.take(120) ?: "Pemohon Akses"
                    val photoUrl = (user.photoUrl?.toString() ?: "").take(500)

                    profile = UserProfile(
                        id = user.uid,
                        email = normalizedEmail,
                        name = displayName,
                        role = UserProfile.ROLE_PENDING,
                        status = UserProfile.STATUS_PENDING_APPROVAL,
                        requestedAtMs = nowMs,
                        expiresAtMs = expiresAtMs,
                        assignedMajorId = "",
                        assignedMajorCode = "",
                        assignedLabIds = emptyList(),
                        banned = false,
                        isSystemOwner = false
                    )

                    val userPayload = mapOf(
                        "email" to normalizedEmail,
                        "name" to displayName,
                        "role" to UserProfile.ROLE_PENDING,
                        "status" to UserProfile.STATUS_PENDING_APPROVAL,
                        "requestedAtMs" to nowMs,
                        "expiresAtMs" to expiresAtMs,
                        "assignedMajorId" to "",
                        "assignedMajorCode" to "",
                        "assignedLabIds" to emptyList<String>(),
                        "phone" to "",
                        "position" to "",
                        "nipNim" to "",
                        "username" to "",
                        "address" to "",
                        "avatarBase64" to "",
                        "banned" to false,
                        "isSystemOwner" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )

                    val requestPayload = mapOf(
                        "uid" to user.uid,
                        "email" to normalizedEmail,
                        "displayName" to displayName,
                        "photoUrl" to photoUrl,
                        "status" to com.example.data.model.access.AccessRequest.STATUS_PENDING,
                        "requestedAtMs" to nowMs,
                        "expiresAtMs" to expiresAtMs,
                        "decidedByUid" to "",
                        "decidedByName" to "",
                        "rejectionReason" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )

                    val existingReqSnap = getDocumentServerPreferred(accessRequestsCollection.document(user.uid))

                    if (existingReqSnap.exists()) {
                        docRef.set(userPayload).await()
                    } else {
                        val batch = activeDb.batch()
                        batch.set(docRef, userPayload)
                        batch.set(accessRequestsCollection.document(user.uid), requestPayload)
                        batch.commit().await()
                    }
                }
            }
            val localConsent = profileCache?.getLegalConsent(user.uid)
            val profileWithConsent = mergeLocalLegalConsent(profile)
            if (
                localConsent != null &&
                localConsent.version > profile.legalAcceptedVersion &&
                profile.isActiveApproved &&
                com.example.worker.NetworkConnectivityMonitor.isOnline.value
            ) {
                runCatching {
                    docRef.update(
                        mapOf(
                            "legalAcceptedVersion" to localConsent.version,
                            "acceptedTermsVersion" to localConsent.termsVersion,
                            "acceptedPrivacyVersion" to localConsent.privacyVersion,
                            "legalAcceptedAtMs" to localConsent.acceptedAtMs,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            val enrichedProfile = profileWithConsent.withVerifiedAuthState(tokenState)
            _currentUserProfile.value = enrichedProfile
            profileCache?.saveProfile(enrichedProfile)
            return enrichedProfile
    }

    private suspend fun ensurePendingAccessRequestExists(
        firebaseUser: com.google.firebase.auth.FirebaseUser,
        profile: UserProfile
    ) {
        val reqRef = accessRequestsCollection.document(firebaseUser.uid)
        val reqSnap = runCatching {
            try {
                reqRef.get(com.google.firebase.firestore.Source.SERVER).await()
            } catch (_: Exception) {
                reqRef.get().await()
            }
        }.getOrNull()
        if (reqSnap != null && reqSnap.exists()) return

        val normalizedEmail = (firebaseUser.email ?: profile.email).trim().lowercase()
        if (normalizedEmail.isBlank()) return
        val nowMs = System.currentTimeMillis()
        val reqAt = profile.requestedAtMs.takeIf { it > 0L } ?: nowMs
        val rawExp = profile.expiresAtMs
        val expAt = if (rawExp > reqAt && rawExp <= reqAt + UserProfile.APPROVAL_WINDOW_MS) {
            rawExp
        } else {
            reqAt + UserProfile.APPROVAL_WINDOW_MS
        }
        val displayName = (profile.name.ifBlank { firebaseUser.displayName ?: "" })
            .trim()
            .ifBlank { "Pemohon Akses" }
            .take(120)
        val photoUrl = (firebaseUser.photoUrl?.toString() ?: "").take(500)

        runCatching {
            reqRef.set(
                mapOf(
                    "uid" to firebaseUser.uid,
                    "email" to normalizedEmail,
                    "displayName" to displayName,
                    "photoUrl" to photoUrl,
                    "status" to com.example.data.model.access.AccessRequest.STATUS_PENDING,
                    "requestedAtMs" to reqAt,
                    "expiresAtMs" to expAt,
                    "decidedByUid" to "",
                    "decidedByName" to "",
                    "rejectionReason" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }.onFailure { err ->
            Log.w("AuthRepo", "Gagal membuat ulang dokumen access_requests/${firebaseUser.uid}: ${err.message}", err)
        }
    }

    suspend fun updateUserAvatar(
        userId: String,
        avatarBase64: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (avatarBase64.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Data foto profil kosong."))
            }
            usersCollection.document(userId).update(
                mapOf(
                    "avatarBase64" to avatarBase64,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (_currentUserProfile.value?.id == userId) {
                _currentUserProfile.value = _currentUserProfile.value?.copy(avatarBase64 = avatarBase64)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AuthRepo", "Gagal memperbarui foto profil pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        name: String,
        phone: String,
        position: String,
        nipNim: String = "",
        username: String = "",
        addressDetail: AddressDetail? = null,
        avatarBase64: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val validation = com.example.domain.access.ProfileValidation.validateProfile(
                name = name,
                phone = phone,
                nipNim = nipNim,
                position = position,
                addressDetail = addressDetail,
                isEnglish = false
            )
            val cleanProfile = when (validation) {
                is com.example.domain.access.ProfileValidation.ValidationResult.Valid -> validation.profile
                is com.example.domain.access.ProfileValidation.ValidationResult.Invalid -> {
                    return@withContext Result.failure(IllegalArgumentException(validation.firstError))
                }
            }

            // Preserve existing immutable username (auto-generated User ID).
            val cachedUsername = if (_currentUserProfile.value?.id == userId) {
                _currentUserProfile.value?.username.orEmpty().trim()
            } else {
                ""
            }
            val existingUsername = cachedUsername.ifBlank {
                runCatching {
                    usersCollection.document(userId).get().await().getString("username").orEmpty().trim()
                }.getOrDefault("")
            }
            val finalUsername = existingUsername.ifBlank { username.trim() }

            val currentUser = auth.currentUser
            val isPermanentCreatorCaller = currentUser != null &&
                currentUser.isEmailVerified &&
                UserProfile.isPermanentCreatorEmailAddress(currentUser.email)

            val updates = mutableMapOf<String, Any>(
                "name" to cleanProfile.name,
                "phone" to cleanProfile.phone,
                "nipNim" to cleanProfile.nipNim,
                "address" to cleanProfile.address,
                "addressDetail" to cleanProfile.addressDetail.toFirestoreMap(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isPermanentCreatorCaller) {
                updates["position"] = com.example.domain.access.UserPosition.normalizeOrBlank(cleanProfile.position)
            }
            if (existingUsername.isBlank() && finalUsername.isNotBlank()) {
                updates["username"] = finalUsername
            }
            if (avatarBase64.isNotBlank()) {
                updates["avatarBase64"] = avatarBase64
            }
            usersCollection.document(userId).update(updates).await()
            if (_currentUserProfile.value?.id == userId) {
                val updatedPos = if (isPermanentCreatorCaller) {
                    com.example.domain.access.UserPosition.normalizeOrBlank(cleanProfile.position)
                } else {
                    _currentUserProfile.value?.position.orEmpty()
                }
                _currentUserProfile.value = _currentUserProfile.value?.copy(
                    name = cleanProfile.name,
                    phone = cleanProfile.phone,
                    position = updatedPos,
                    nipNim = cleanProfile.nipNim,
                    username = finalUsername,
                    address = cleanProfile.address,
                    addressDetail = cleanProfile.addressDetail,
                    avatarBase64 = if (avatarBase64.isNotBlank()) avatarBase64 else (_currentUserProfile.value?.avatarBase64 ?: "")
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AuthRepo", "Gagal memperbarui profil pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun acceptLegalPolicies(
        userId: String,
        version: Int = com.example.domain.legal.SimlabLegalPolicies.CURRENT_LEGAL_VERSION,
        termsVersion: String = com.example.domain.legal.SimlabLegalPolicies.TERMS_VERSION,
        privacyVersion: String = com.example.domain.legal.SimlabLegalPolicies.PRIVACY_VERSION
    ): Result<Long> = withContext(Dispatchers.IO) {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("UID pengguna tidak valid."))
        }
        val acceptedAtMs = System.currentTimeMillis()
        try {
            val updates = mapOf<String, Any>(
                "legalAcceptedVersion" to version,
                "acceptedTermsVersion" to termsVersion,
                "acceptedPrivacyVersion" to privacyVersion,
                "legalAcceptedAtMs" to acceptedAtMs,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            // Always persist locally first so offline users aren't blocked; server sync retries on reconnect.
            profileCache?.saveLegalConsent(
                LocalLegalConsentRecord(
                    uid = cleanUid,
                    version = version,
                    termsVersion = termsVersion,
                    privacyVersion = privacyVersion,
                    acceptedAtMs = acceptedAtMs
                )
            )
            if (com.example.worker.NetworkConnectivityMonitor.isOnline.value) {
                val acked = withTimeoutOrNull(4_000L) {
                    usersCollection.document(cleanUid).update(updates).await()
                    true
                } ?: false
                if (!acked) {
                    Log.w("AuthRepo", "Persetujuan legal tersimpan lokal dan menunggu sinkronisasi server.")
                }
            }
            val current = _currentUserProfile.value
            if (current != null && current.id == cleanUid) {
                val updated = current.copy(
                    legalAcceptedVersion = maxOf(current.legalAcceptedVersion, version),
                    acceptedTermsVersion = termsVersion,
                    acceptedPrivacyVersion = privacyVersion,
                    legalAcceptedAtMs = acceptedAtMs
                )
                _currentUserProfile.value = updated
                profileCache?.saveProfile(updated)
            }
            Result.success(acceptedAtMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AuthRepo", "Gagal sinkronisasi persetujuan legal ke server: ${e.message}")
            val current = _currentUserProfile.value
            if (current != null && current.id == cleanUid) {
                val updated = current.copy(
                    legalAcceptedVersion = maxOf(current.legalAcceptedVersion, version),
                    acceptedTermsVersion = termsVersion,
                    acceptedPrivacyVersion = privacyVersion,
                    legalAcceptedAtMs = acceptedAtMs
                )
                _currentUserProfile.value = updated
                profileCache?.saveProfile(updated)
            }
            Result.failure(e)
        }
    }

    fun signInWithGoogle(
        activity: Activity,
        credentialManager: CredentialManager,
        onSuccess: () -> Unit,
        onError: (String) -> Unit,
        onCancelled: (String?) -> Unit,
        scope: CoroutineScope
    ) {
        val clientId = try {
            activity.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            onError("Konfigurasi Google Sign-In tidak ditemukan.")
            return
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder().addCredentialOption(signInOption).build()

        scope.launch {
            try {
                val result: GetCredentialResponse = credentialManager.getCredential(activity, request)
                val credential = result.credential
                if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
                    val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
                    withContext(NonCancellable) {
                        auth.signInWithCredential(authCredential).await()
                        FirestoreProvider.cancelPendingCacheWipe(activity.applicationContext)
                        withContext(Dispatchers.Main.immediate) {
                            onSuccess()
                        }
                    }
                } else {
                    onError("Tipe kredensial tidak sesuai (${credential.type}).")
                }
            } catch (e: GetCredentialCancellationException) {
                val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
                Log.w("Auth", "Google Sign-In dibatalkan/ditolak: ${detail ?: e.message}", e)
                onCancelled(detail)
            } catch (e: NoCredentialException) {
                Log.w("Auth", "Tidak ada kredensial Google tersedia: ${e.errorMessage ?: e.message}", e)
                onError("Akun Google tidak tersedia di perangkat ini atau Play Services perlu diperbarui.")
            } catch (e: GetCredentialException) {
                Log.e("Auth", "GetCredentialException (${e.type}): ${e.errorMessage ?: e.message}", e)
                onError(e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: e.localizedMessage ?: "Gagal memproses akun Google (${e.type})")
            } catch (e: CancellationException) {
                Log.d("Auth", "Composition scope cancelled during sign-in navigation: ${e.message}")
            } catch (e: Exception) {
                Log.e("Auth", "Google Sign-In gagal", e)
                onError(e.localizedMessage ?: "Gagal masuk dengan Google")
            }
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        context: Context? = null,
        onComplete: () -> Unit
    ) {
        val hadPendingWrites = CloudSyncMonitor.status.value.let {
            it.hasPendingWrites || it.pendingWriteCountEstimate > 0
        }
        CloudSyncMonitor.beginSignOut()
        _currentUserProfile.value = null
        verifiedTokenStateByUid.clear()
        val appCtx = context?.applicationContext
        scope.launch {
            withContext(NonCancellable) {
                val uid = auth.currentUser?.uid
                try {
                    runBoundedSignOutCleanup(
                        stepTimeoutMs = 1_200L,
                        clearSubscriptions = {
                            if (appCtx != null) {
                                com.example.worker.FcmTopicSyncManager.clearSubscriptionsBeforeSignOut(
                                    context = appCtx,
                                    userId = uid,
                                    db = activeDb
                                )
                            }
                        },
                        clearCredentials = {
                            credentialManager.clearCredentialState(ClearCredentialStateRequest())
                        },
                        clearLocalState = {
                            if (appCtx != null) {
                                com.example.application.ReminderSyncCoordinator.schedulePeriodicCloudSync(
                                    context = appCtx,
                                    enabled = false
                                )
                                withContext(Dispatchers.IO) {
                                    runCatching { CacheStorageManager.clearSessionTemporaryCaches(appCtx) }
                                    runCatching { profileCache?.clearAllProfilesPreserveLegal() }
                                }
                            }
                        }
                    )
                } catch (e: Exception) {
                    Log.w("Auth", "Gagal membersihkan credential state: ${e.message}")
                } finally {
                    auth.signOut()
                    if (appCtx != null && !hadPendingWrites) {
                        // Defer SQLite cleanup until next cold launch before Firestore opens
                        // so active handles/WorkManager/AuthScreen never hit SQLITE_READONLY_DBMOVED.
                        FirestoreProvider.markCacheWipeOnNextLaunch(appCtx)
                    }
                    _currentUserProfile.value = null
                    CloudSyncMonitor.onSignedOut()
                    withContext(Dispatchers.Main.immediate) {
                        onComplete()
                    }
                }
            }
        }
    }
}
