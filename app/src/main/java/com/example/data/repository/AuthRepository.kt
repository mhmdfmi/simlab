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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AuthRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val auth: FirebaseAuth = Firebase.auth
    private val usersCollection = db.collection("users")

    private val _currentUserProfile = MutableStateFlow<UserProfile?>(null)
    val currentUserProfile: Flow<UserProfile?> = _currentUserProfile.asStateFlow()

    suspend fun syncUserProfile(): UserProfile? = withContext(Dispatchers.IO + NonCancellable) {
        val user = auth.currentUser ?: return@withContext null
        try {
            val docRef = usersCollection.document(user.uid)
            val snapshot = docRef.get().await()

            val creatorEmails = setOf("muhamadfahmi3240@gmail.com", "who.am.i1636@gmail.com")
            val isCreatorEmail = creatorEmails.any { it.equals(user.email, ignoreCase = true) }

            val profile: UserProfile
            if (snapshot.exists()) {
                val existing = snapshot.toObject(UserProfile::class.java)
                if (isCreatorEmail && (existing?.role != UserRole.CREATOR_WEB.code || !existing.isSystemOwner)) {
                    profile = (existing ?: UserProfile(
                        id = user.uid,
                        email = user.email ?: "",
                        name = user.displayName ?: "Creator Web"
                    )).copy(
                        role = UserRole.CREATOR_WEB.code,
                        isSystemOwner = true,
                        assignedLabIds = listOf("TKJ1", "TKJ2", "TKJ3", "TIK", "SRV")
                    )
                    docRef.update(
                        mapOf(
                            "role" to profile.role,
                            "isSystemOwner" to true,
                            "assignedLabIds" to profile.assignedLabIds,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                } else {
                    profile = existing ?: UserProfile(
                        id = user.uid,
                        email = user.email ?: "",
                        name = user.displayName ?: "Pengelola Lab"
                    )
                }
            } else {
                // Periksa apakah akun email ini sudah didaftarkan terlebih dahulu oleh Creator Web
                val preQuery = usersCollection.whereEqualTo("email", user.email).limit(1).get().await()
                val preDoc = if (!preQuery.isEmpty) preQuery.documents.first() else null
                val preProfile = preDoc?.toObject(UserProfile::class.java)

                val initialRole = when {
                    isCreatorEmail -> UserRole.CREATOR_WEB.code
                    preProfile != null -> preProfile.role
                    else -> UserRole.STAF_LAB.code
                }
                val initialAssignedLabs = when {
                    isCreatorEmail -> listOf("TKJ1", "TKJ2", "TKJ3", "TIK", "SRV")
                    preProfile != null && preProfile.assignedLabIds.isNotEmpty() -> preProfile.assignedLabIds
                    else -> listOf("TKJ1")
                }
                val initialName = user.displayName?.ifBlank { preProfile?.name }
                    ?: (preProfile?.name ?: (if (isCreatorEmail) "Creator Web" else "Pengelola Lab"))

                profile = UserProfile(
                    id = user.uid,
                    email = user.email ?: "",
                    name = initialName,
                    role = initialRole,
                    assignedLabIds = initialAssignedLabs,
                    phone = preProfile?.phone ?: "",
                    position = preProfile?.position ?: "",
                    banned = preProfile?.banned ?: false,
                    isSystemOwner = isCreatorEmail || preProfile?.isSystemOwner == true
                )

                val payload = mapOf(
                    "email" to profile.email,
                    "name" to profile.name,
                    "role" to profile.role,
                    "assignedLabIds" to profile.assignedLabIds,
                    "phone" to profile.phone,
                    "position" to profile.position,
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
        position: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            usersCollection.document(userId).update(
                mapOf(
                    "name" to name.trim(),
                    "phone" to phone.trim(),
                    "position" to position.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            _currentUserProfile.value = _currentUserProfile.value?.copy(
                name = name.trim(),
                phone = phone.trim(),
                position = position.trim()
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
        onCancelled: () -> Unit,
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
                    }
                    onSuccess()
                } else {
                    onError("Tipe kredensial tidak sesuai.")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w("Auth", "Google Sign-In dibatalkan pengguna: ${e.message}")
                onCancelled()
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
        onComplete: () -> Unit
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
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
