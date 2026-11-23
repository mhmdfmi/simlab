package com.example.data.repository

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
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AuthRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val auth: FirebaseAuth = Firebase.auth
    private val usersCollection = db.collection("users")

    private val _currentUserProfile = MutableStateFlow<UserProfile?>(null)
    val currentUserProfile: Flow<UserProfile?> = _currentUserProfile.asStateFlow()

    fun observeUserProfile(userId: String): Flow<UserProfile?> {
        return usersCollection.document(userId).snapshots()
            .map { snapshot ->
                snapshot.toObject(UserProfile::class.java)?.also {
                    _currentUserProfile.value = it
                }
            }
            .catch { error ->
                Log.w("AuthRepo", "Gagal memantau profil pengguna: ${error.message}")
                emit(_currentUserProfile.value)
            }
    }

    suspend fun syncUserProfile(): UserProfile? = withContext(Dispatchers.IO + NonCancellable) {
        val user = auth.currentUser ?: return@withContext null
        try {
            val docRef = usersCollection.document(user.uid)
            val snapshot = try {
                docRef.get(com.google.firebase.firestore.Source.SERVER).await()
            } catch (e: Exception) {
                docRef.get().await()
            }

            val creatorEmails = setOf("muhamadfahmi3240@gmail.com", "who.am.i1636@gmail.com")
            val normalizedEmail = user.email?.trim()?.lowercase() ?: ""
            val isCreatorEmail = creatorEmails.any { it.equals(normalizedEmail, ignoreCase = true) }

            val profile: UserProfile
            if (snapshot.exists()) {
                val existing = snapshot.toObject(UserProfile::class.java)
                if (isCreatorEmail && (
                        existing?.role != UserRole.CREATOR_WEB.code ||
                            !existing.isSystemOwner ||
                            existing.banned ||
                            existing.assignedMajorId != "ALL"
                        )
                ) {
                    profile = (existing ?: UserProfile(
                        id = user.uid,
                        email = normalizedEmail,
                        name = user.displayName ?: "Creator Web"
                    )).copy(
                        role = UserRole.CREATOR_WEB.code,
                        isSystemOwner = true,
                        banned = false,
                        assignedMajorId = "ALL",
                        assignedMajorCode = "ALL",
                        assignedLabIds = existing?.assignedLabIds?.takeIf { it.isNotEmpty() } ?: listOf("ALL")
                    )
                    docRef.update(
                        mapOf(
                            "role" to profile.role,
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
                        name = user.displayName ?: "Pengelola Lab"
                    )
                }
            } else {
                // Periksa apakah akun email ini sudah didaftarkan terlebih dahulu oleh Creator Web Permanen
                val preDocById = if (normalizedEmail.isNotBlank()) {
                    try {
                        val snapById = usersCollection.document(normalizedEmail.replace("/", "_")).get().await()
                        if (snapById.exists()) snapById else null
                    } catch (_: Exception) {
                        null
                    }
                } else null

                val preDoc = preDocById ?: run {
                    var preQuery = usersCollection.whereEqualTo("email", normalizedEmail).limit(1).get().await()
                    if (preQuery.isEmpty && !user.email.isNullOrBlank() && user.email != normalizedEmail) {
                        preQuery = usersCollection.whereEqualTo("email", user.email).limit(1).get().await()
                    }
                    if (!preQuery.isEmpty) preQuery.documents.first() else null
                }
                val preProfile = preDoc?.toObject(UserProfile::class.java)

                val initialRole = when {
                    isCreatorEmail -> UserRole.CREATOR_WEB.code
                    preProfile != null -> preProfile.role
                    else -> UserRole.STAF_LAB.code
                }
                val initialMajorId = when {
                    isCreatorEmail -> "ALL"
                    preProfile != null -> preProfile.assignedMajorId
                    else -> ""
                }
                val initialMajorCode = when {
                    isCreatorEmail -> "ALL"
                    preProfile != null -> preProfile.assignedMajorCode
                    else -> ""
                }
                val initialAssignedLabs = when {
                    isCreatorEmail -> listOf("ALL")
                    preProfile != null && preProfile.assignedLabIds.isNotEmpty() -> preProfile.assignedLabIds
                    else -> emptyList()
                }
                val initialName = preProfile?.name?.ifBlank { user.displayName ?: "" }
                    ?.ifBlank { if (isCreatorEmail) "Creator Web" else "Pengelola Lab" }
                    ?: (user.displayName?.ifBlank { null } ?: if (isCreatorEmail) "Creator Web" else "Pengelola Lab")

                profile = UserProfile(
                    id = user.uid,
                    email = normalizedEmail,
                    name = initialName,
                    role = initialRole,
                    assignedMajorId = initialMajorId,
                    assignedMajorCode = initialMajorCode,
                    assignedLabIds = initialAssignedLabs,
                    phone = preProfile?.phone ?: "",
                    position = preProfile?.position ?: "",
                    nipNim = preProfile?.nipNim ?: "",
                    username = preProfile?.username ?: "",
                    address = preProfile?.address ?: "",
                    avatarBase64 = preProfile?.avatarBase64 ?: "",
                    banned = preDoc?.getBoolean("banned") ?: (preProfile?.banned ?: false),
                    isSystemOwner = isCreatorEmail || (preDoc?.getBoolean("isSystemOwner") ?: (preProfile?.isSystemOwner == true))
                )

                val payload = mapOf(
                    "email" to profile.email,
                    "name" to profile.name,
                    "role" to profile.role,
                    "assignedMajorId" to profile.assignedMajorId,
                    "assignedMajorCode" to profile.assignedMajorCode,
                    "assignedLabIds" to profile.assignedLabIds,
                    "phone" to profile.phone,
                    "position" to profile.position,
                    "nipNim" to profile.nipNim,
                    "username" to profile.username,
                    "address" to profile.address,
                    "avatarBase64" to profile.avatarBase64,
                    "banned" to profile.banned,
                    "isSystemOwner" to profile.isSystemOwner,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()

                // Hapus document temporary jika memiliki ID berbeda
                if (preDoc != null && preDoc.id != user.uid) {
                    try {
                        preDoc.reference.delete().await()
                    } catch (e: Exception) {
                        Log.w("AuthRepo", "Gagal membersihkan pre-registered doc: ${e.message}")
                    }
                }
            }
            _currentUserProfile.value = profile
            profile
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AuthRepo", "Gagal sinkronisasi user profile", e)
            null
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        name: String,
        phone: String,
        position: String,
        nipNim: String = "",
        username: String = "",
        address: String = "",
        avatarBase64: String = ""
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val updates = mutableMapOf<String, Any>(
                "name" to name.trim(),
                "phone" to phone.trim(),
                "position" to position.trim(),
                "nipNim" to nipNim.trim(),
                "username" to username.trim(),
                "address" to address.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (avatarBase64.isNotBlank()) {
                updates["avatarBase64"] = avatarBase64
            }
            usersCollection.document(userId).update(updates).await()
            _currentUserProfile.value = _currentUserProfile.value?.copy(
                name = name.trim(),
                phone = phone.trim(),
                position = position.trim(),
                nipNim = nipNim.trim(),
                username = username.trim(),
                address = address.trim(),
                avatarBase64 = if (avatarBase64.isNotBlank()) avatarBase64 else (_currentUserProfile.value?.avatarBase64 ?: "")
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("AuthRepo", "Gagal memperbarui profil pengguna", e)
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
        scope.launch {
            withContext(NonCancellable) {
                try {
                    if (context != null) {
                        val uid = auth.currentUser?.uid
                        com.example.worker.FcmTopicSyncManager.clearSubscriptionsBeforeSignOut(
                            context = context.applicationContext,
                            userId = uid,
                            db = db
                        )
                    }
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Gagal membersihkan credential state: ${e.message}")
                } finally {
                    auth.signOut()
                    _currentUserProfile.value = null
                    onComplete()
                }
            }
        }
    }
}
