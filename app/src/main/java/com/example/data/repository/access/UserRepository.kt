package com.example.data.repository.access

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.data.model.access.AccessRequest
import com.example.data.model.access.AddressDetail
import com.example.data.model.access.UserInvitation
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.Firebase
import com.google.firebase.auth.ActionCodeSettings
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.net.URI
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.shared.FirestoreProvider
import com.example.domain.access.ProfileValidation
import com.example.domain.access.UserPosition

class UserRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context? = null
) {
    constructor(context: Context) : this(
        FirestoreProvider.getFirestore(context),
        context.applicationContext
    )

    private val usersCollection = db.collection("users")
    private val invitationsCollection = db.collection("user_invitations")
    private val accessRequestsCollection = db.collection("access_requests")

    fun observeAllUsers(): Flow<List<UserProfile>> {
        return usersCollection.snapshots().map { snapshot ->
            snapshot.toObjects(UserProfile::class.java).sortedWith(
                compareByDescending<UserProfile> { it.isPermanentCreatorWeb }
                    .thenByDescending { it.isSystemOwner }
                    .thenBy { it.name }
            )
        }.safeFirestoreList("UserRepo")
    }

    fun observeUserInvitations(): Flow<List<UserInvitation>> {
        return invitationsCollection.snapshots()
            .map { snapshot ->
                snapshot.toObjects(UserInvitation::class.java)
                    .filter { it.status != UserInvitation.STATUS_COMPLETED }
                    .sortedWith(
                        compareBy<UserInvitation> {
                            when (it.status) {
                                UserInvitation.STATUS_INVITED -> 0
                                else -> 1
                            }
                        }.thenByDescending { it.createdAt?.toDate()?.time ?: it.expiresAtMs }
                    )
            }
            .catch { error ->
                Log.w("UserRepo", "Gagal memantau undangan pengguna: ${error.message}")
                emit(emptyList())
            }
    }

    fun observeAccessRequests(): Flow<List<AccessRequest>> {
        return accessRequestsCollection.snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(AccessRequest::class.java)?.let { req ->
                            if (req.uid.isBlank()) req.copy(uid = doc.id) else req
                        }
                    }.onFailure { err ->
                        Log.e("UserRepo", "Gagal membaca dokumen access_requests/${doc.id}", err)
                    }.getOrNull()
                }
                    .filter { it.status == AccessRequest.STATUS_PENDING }
                    .sortedBy { it.expiresAtMs }
            }
            .catch { error ->
                Log.w("UserRepo", "Gagal memantau antrean persetujuan: ${error.message}")
                emit(emptyList())
            }
    }

    fun observeOwnAccessRequest(uid: String): Flow<AccessRequest?> {
        return accessRequestsCollection.document(uid).snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) {
                    null
                } else {
                    snapshot.toObject(AccessRequest::class.java)?.let { req ->
                        if (req.uid.isBlank()) req.copy(uid = snapshot.id) else req
                    }
                }
            }
            .catch { error ->
                Log.w("UserRepo", "Gagal memantau status permintaan pribadi: ${error.message}")
                emit(null)
            }
    }

    private suspend fun verifyPermanentCreatorOperator(operatorUserId: String, actionLabel: String): Result<UserProfile> {
        if (operatorUserId.isBlank()) {
            return Result.failure(IllegalStateException("Sesi operator tidak valid."))
        }
        val opSnap = usersCollection.document(operatorUserId).get().await().toObject(UserProfile::class.java)
        if (opSnap == null || !opSnap.canManageUsers) {
            return Result.failure(IllegalStateException("Hanya Creator Web Permanen aktif yang dapat $actionLabel."))
        }
        return Result.success(opSnap)
    }

    suspend fun updateUserRole(
        operatorUserId: String,
        targetUser: UserProfile,
        newRole: String,
        defaultAssignedLabs: List<String> = emptyList()
    ): Result<Unit> {
        return try {
            if (targetUser.isPermanentCreatorWeb) {
                return Result.failure(IllegalStateException("Akun Creator Web Permanen terlindungi dan tidak dapat diubah rolenya."))
            }
            if (operatorUserId == targetUser.id) {
                return Result.failure(IllegalStateException("Anda tidak dapat mengubah role akun Anda sendiri."))
            }

            verifyPermanentCreatorOperator(operatorUserId, "mengubah role pengguna")
                .onFailure { return Result.failure(it) }

            val updates = mutableMapOf<String, Any>(
                "role" to newRole,
                "isSystemOwner" to (newRole == "creator_web"),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (newRole.equals("kaprog", ignoreCase = true) && targetUser.assignedLabIds.isEmpty()) {
                val cleanDefaults = defaultAssignedLabs
                    .map { it.trim().uppercase() }
                    .filter { it.isNotBlank() && it != "ALL" }
                    .distinct()
                if (cleanDefaults.isNotEmpty()) {
                    updates["assignedLabIds"] = cleanDefaults
                }
            }

            usersCollection.document(targetUser.id).update(updates).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal memperbarui role pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun updateUserAssignedLabs(
        operatorUserId: String,
        targetUser: UserProfile,
        assignedLabs: List<String>
    ): Result<Unit> {
        return try {
            if (targetUser.isPermanentCreatorWeb) {
                return Result.failure(IllegalStateException("Akun Creator Web Permanen terlindungi dan tidak dapat diubah penugasannya."))
            }
            if (operatorUserId.isBlank()) {
                return Result.failure(IllegalStateException("Sesi operator tidak valid."))
            }
            if (operatorUserId == targetUser.id) {
                return Result.failure(IllegalStateException("Anda tidak dapat mengubah penugasan lab akun Anda sendiri."))
            }

            verifyPermanentCreatorOperator(operatorUserId, "mengubah penugasan lab pengguna lain")
                .onFailure { return Result.failure(it) }

            val cleanLabs = assignedLabs.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
            usersCollection.document(targetUser.id).update(
                mapOf(
                    "assignedLabIds" to cleanLabs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal memperbarui penugasan lab pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun updateUserMajorAndLabs(
        operatorUserId: String,
        targetUser: UserProfile,
        assignedMajorId: String,
        assignedMajorCode: String,
        assignedLabs: List<String>
    ): Result<Unit> {
        return try {
            if (targetUser.isPermanentCreatorWeb) {
                return Result.failure(IllegalStateException("Akun Creator Web Permanen terlindungi dan tidak dapat diubah jurusannya."))
            }
            if (operatorUserId.isBlank()) {
                return Result.failure(IllegalStateException("Sesi operator tidak valid."))
            }
            if (operatorUserId == targetUser.id) {
                return Result.failure(IllegalStateException("Anda tidak dapat mengubah jurusan akun Anda sendiri."))
            }
            verifyPermanentCreatorOperator(operatorUserId, "mengubah jurusan & lab pengguna lain")
                .onFailure { return Result.failure(it) }

            val cleanMajorId = assignedMajorId.trim()
            val cleanMajorCode = assignedMajorCode.trim().uppercase()
            require(cleanMajorId.isNotBlank() && cleanMajorCode.isNotBlank()) {
                "Jurusan utama wajib dipilih untuk pengguna non-permanen."
            }
            val cleanLabs = assignedLabs.map { it.trim().uppercase() }.filter { it.isNotBlank() && it != "ALL" }.distinct()
            usersCollection.document(targetUser.id).update(
                mapOf(
                    "assignedMajorId" to cleanMajorId,
                    "assignedMajorCode" to cleanMajorCode,
                    "assignedLabIds" to cleanLabs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal memperbarui jurusan & penugasan lab pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun createUser(
        email: String,
        name: String,
        role: String,
        assignedLabIds: List<String>,
        phone: String = "",
        position: String = "",
        nipNim: String = "",
        username: String = "",
        address: String = "",
        operatorUserId: String = "",
        assignedMajorId: String = "",
        assignedMajorCode: String = ""
    ): Result<Unit> {
        return try {
            val trimmedEmail = email.trim().lowercase()
            require(trimmedEmail.isNotBlank() && trimmedEmail.contains("@")) { "Format email tidak valid." }
            require(name.trim().isNotBlank()) { "Nama pengguna wajib diisi." }
            if (trimmedEmail == "muhamadfahmi3240@gmail.com" || trimmedEmail == "who.am.i1636@gmail.com") {
                return Result.failure(IllegalStateException("Email Creator Web Permanen sudah terdaftar dan terlindungi."))
            }
            if (operatorUserId.isNotBlank()) {
                verifyPermanentCreatorOperator(operatorUserId, "menambah akun pengguna baru")
                    .onFailure { return Result.failure(it) }
            }

            val preRegDocId = trimmedEmail.replace("/", "_")
            val existingById = usersCollection.document(preRegDocId).get().await()
            val existing = usersCollection.whereEqualTo("email", trimmedEmail).limit(1).get().await()
            if (existingById.exists() || !existing.isEmpty) {
                return Result.failure(Exception("Pengguna dengan email $trimmedEmail sudah terdaftar."))
            }

            val isCreator = role == "creator_web"
            val cleanLabs = assignedLabIds.map { it.trim().uppercase() }.filter { it.isNotBlank() && it != "ALL" }.distinct()
            val newUser = hashMapOf(
                "email" to trimmedEmail,
                "name" to name.trim(),
                "role" to role,
                "status" to UserProfile.STATUS_ACTIVE,
                "assignedMajorId" to assignedMajorId.trim(),
                "assignedMajorCode" to assignedMajorCode.trim().uppercase(),
                "assignedLabIds" to cleanLabs,
                "phone" to phone.trim(),
                "position" to position.trim(),
                "nipNim" to nipNim.trim(),
                "username" to username.trim(),
                "address" to address.trim(),
                "avatarBase64" to "",
                "banned" to false,
                "isSystemOwner" to isCreator,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            usersCollection.document(preRegDocId).set(newUser).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal menambah pengguna baru", e)
            Result.failure(e)
        }
    }

    suspend fun deleteUser(operatorUserId: String, targetUser: UserProfile): Result<Unit> {
        return try {
            if (targetUser.isPermanentCreatorWeb) {
                return Result.failure(IllegalStateException("Akun Creator Web Permanen terlindungi dan tidak dapat dihapus."))
            }
            if (operatorUserId == targetUser.id) {
                return Result.failure(IllegalStateException("Anda tidak dapat menghapus akun Anda sendiri."))
            }
            verifyPermanentCreatorOperator(operatorUserId, "menghapus akun pengguna")
                .onFailure { return Result.failure(it) }
            usersCollection.document(targetUser.id).delete().await()
            val cleanEmail = targetUser.email.trim().lowercase()
            if (cleanEmail.isNotBlank()) {
                val legacyId = cleanEmail.replace("/", "_")
                if (legacyId != targetUser.id) {
                    runCatching { usersCollection.document(legacyId).delete().await() }
                }
                runCatching {
                    val invitesByEmail = invitationsCollection.whereEqualTo("email", cleanEmail).get().await()
                    for (doc in invitesByEmail.documents) {
                        doc.reference.delete().await()
                    }
                }
            }
            runCatching {
                val invitesByUid = invitationsCollection.whereEqualTo("claimedUid", targetUser.id).get().await()
                for (doc in invitesByUid.documents) {
                    doc.reference.delete().await()
                }
            }
            runCatching { accessRequestsCollection.document(targetUser.id).delete().await() }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal menghapus pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun updateUserDetails(
        operatorUserId: String,
        targetUser: UserProfile,
        name: String,
        phone: String,
        position: String,
        nipNim: String = "",
        username: String = "",
        addressDetail: AddressDetail? = null
    ): Result<Unit> {
        return try {
            if (targetUser.isPermanentCreatorWeb && operatorUserId != targetUser.id) {
                return Result.failure(IllegalStateException("Informasi akun Creator Web Permanen terlindungi dan tidak dapat diubah oleh pihak lain."))
            }
            if (operatorUserId != targetUser.id) {
                verifyPermanentCreatorOperator(operatorUserId, "mengubah profil pengguna lain")
                    .onFailure { return Result.failure(it) }
            }
            val validation = ProfileValidation.validateProfile(
                name = name,
                phone = phone,
                nipNim = nipNim,
                position = position,
                addressDetail = addressDetail,
                isEnglish = false
            )
            val clean = when (validation) {
                is ProfileValidation.ValidationResult.Valid -> validation.profile
                is ProfileValidation.ValidationResult.Invalid -> {
                    return Result.failure(IllegalArgumentException(validation.firstError))
                }
            }
            usersCollection.document(targetUser.id).update(
                mapOf(
                    "name" to clean.name,
                    "phone" to clean.phone,
                    "position" to UserPosition.normalizeOrBlank(clean.position),
                    "nipNim" to clean.nipNim,
                    "username" to username.trim(),
                    "address" to clean.address,
                    "addressDetail" to clean.addressDetail.toFirestoreMap(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal memperbarui rincian pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun toggleUserBan(operatorUserId: String, targetUser: UserProfile, banned: Boolean): Result<Unit> {
        return try {
            if (targetUser.isPermanentCreatorWeb) {
                return Result.failure(IllegalStateException("Akun Creator Web Permanen tidak dapat dinonaktifkan."))
            }
            if (operatorUserId == targetUser.id) {
                return Result.failure(IllegalStateException("Anda tidak dapat menonaktifkan akun Anda sendiri."))
            }
            verifyPermanentCreatorOperator(operatorUserId, "mengaktifkan/menonaktifkan pengguna lain")
                .onFailure { return Result.failure(it) }
            usersCollection.document(targetUser.id).update(
                mapOf(
                    "banned" to banned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal mengubah status blokir pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun createInvitationAndSendLink(
        email: String,
        role: String,
        assignedMajorId: String,
        assignedMajorCode: String,
        assignedLabIds: List<String>,
        positionHint: String = "",
        operatorUserId: String,
        operatorName: String,
        vercelBaseUrl: String,
        sendEmailViaFirebase: Boolean = true
    ): Result<UserInvitation> {
        return try {
            val trimmedEmail = email.trim().lowercase()
            require(trimmedEmail.isNotBlank() && trimmedEmail.contains("@") && trimmedEmail.contains(".")) {
                "Format alamat email Google tidak valid."
            }
            if (trimmedEmail == "muhamadfahmi3240@gmail.com" || trimmedEmail == "who.am.i1636@gmail.com") {
                return Result.failure(IllegalStateException("Email Creator Web Permanen sudah terdaftar dan terlindungi."))
            }
            verifyPermanentCreatorOperator(operatorUserId, "mengundang pengguna baru")
                .onFailure { return Result.failure(it) }

            val cleanMajorId = assignedMajorId.trim()
            val cleanMajorCode = assignedMajorCode.trim().uppercase()
            require(cleanMajorId.isNotBlank() && cleanMajorCode.isNotBlank()) {
                "Jurusan utama wajib dipilih."
            }
            val cleanBase = PushDispatcherConfig.normalizeUrl(vercelBaseUrl)
            require(cleanBase.startsWith("https://", ignoreCase = true)) {
                "URL server Vercel belum valid. Pastikan VERCEL_BACKEND_URL / Pengaturan Sistem sudah diisi dengan https://..."
            }
            val cleanLabs = assignedLabIds
                .map { it.trim().uppercase() }
                .filter { it.isNotBlank() && it != "ALL" }
                .distinct()
            val normalizedPosition = UserPosition.normalizeOrBlank(positionHint)
            if (positionHint.isNotBlank() && normalizedPosition !in UserPosition.ALL_OPTIONS) {
                return Result.failure(
                    IllegalArgumentException("Jabatan tidak valid. Pilih Staff Lab, Kepala Laboratorium, atau Kepala Program.")
                )
            }

            if (sendEmailViaFirebase) {
                val ctx = appContext
                    ?: return Result.failure(
                        IllegalStateException("Konteks aplikasi tidak tersedia untuk menghubungi server undangan Vercel.")
                    )
                return AccessBackendClient.createAndSendInvitation(
                    context = ctx,
                    db = db,
                    email = trimmedEmail,
                    role = role,
                    assignedMajorId = cleanMajorId,
                    assignedMajorCode = cleanMajorCode,
                    assignedLabIds = cleanLabs,
                    positionHint = normalizedPosition,
                    operatorName = operatorName.ifBlank { "Creator Web" },
                    baseUrl = cleanBase
                )
            }

            val existingUserSnap = usersCollection.whereEqualTo("email", trimmedEmail).limit(1).get().await()
            val existingUser = existingUserSnap.documents.firstOrNull()?.toObject(UserProfile::class.java)
            if (existingUser != null && existingUser.isActiveApproved) {
                return Result.failure(IllegalStateException("Pengguna dengan email $trimmedEmail sudah aktif terdaftar."))
            }

            // Hapus tiket undangan aktif sebelumnya untuk email yang sama agar hanya ada 1 tiket aktif
            val previousInvites = invitationsCollection
                .whereEqualTo("email", trimmedEmail)
                .whereEqualTo("status", UserInvitation.STATUS_INVITED)
                .get()
                .await()
            for (prevDoc in previousInvites.documents) {
                prevDoc.reference.delete().await()
            }

            val inviteDocRef = invitationsCollection.document()
            val inviteId = inviteDocRef.id
            val encodedEmail = Uri.encode(trimmedEmail)
            val inviteUrl = "$cleanBase/invite?inviteId=$inviteId&email=$encodedEmail"
            val nowMs = System.currentTimeMillis()
            val expiresAtMs = nowMs + UserInvitation.INVITE_VALIDITY_MS

            val invitation = UserInvitation(
                id = inviteId,
                email = trimmedEmail,
                role = role,
                assignedMajorId = cleanMajorId,
                assignedMajorCode = cleanMajorCode,
                assignedLabIds = cleanLabs,
                positionHint = normalizedPosition,
                status = UserInvitation.STATUS_INVITED,
                invitedByUid = operatorUserId,
                invitedByName = operatorName.ifBlank { "Creator Web" },
                inviteUrl = inviteUrl,
                claimedUid = "",
                expiresAtMs = expiresAtMs
            )

            val payload = hashMapOf(
                "email" to invitation.email,
                "role" to invitation.role,
                "assignedMajorId" to invitation.assignedMajorId,
                "assignedMajorCode" to invitation.assignedMajorCode,
                "assignedLabIds" to invitation.assignedLabIds,
                "positionHint" to invitation.positionHint,
                "status" to invitation.status,
                "invitedByUid" to invitation.invitedByUid,
                "invitedByName" to invitation.invitedByName,
                "inviteUrl" to invitation.inviteUrl,
                "claimedUid" to "",
                "expiresAtMs" to invitation.expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            inviteDocRef.set(payload).await()
            Result.success(invitation)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal membuat undangan pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun resendInvitationLink(
        operatorUserId: String,
        invitation: UserInvitation
    ): Result<Unit> {
        return try {
            verifyPermanentCreatorOperator(operatorUserId, "mengirim ulang undangan")
                .onFailure { return Result.failure(it) }
            if (invitation.status != UserInvitation.STATUS_INVITED) {
                return Result.failure(IllegalStateException("Hanya undangan berstatus Menunggu yang dapat dikirim ulang."))
            }
            if (!invitation.inviteUrl.startsWith("https://", ignoreCase = true)) {
                return Result.failure(IllegalStateException("Tautan undangan tidak valid."))
            }

            val ctx = appContext
                ?: return Result.failure(
                    IllegalStateException("Konteks aplikasi tidak tersedia untuk menghubungi server undangan Vercel.")
                )
            AccessBackendClient.resendInvitation(
                context = ctx,
                db = db,
                inviteId = invitation.id
            )
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal mengirim ulang email undangan", e)
            Result.failure(
                IllegalStateException(
                    "Gagal mengirim ulang tautan undangan: ${e.localizedMessage ?: e.message ?: "kesalahan tidak diketahui"}"
                )
            )
        }
    }

    private suspend fun dispatchInviteEmail(trimmedEmail: String, inviteUrl: String): Result<Unit> {
        return try {
            val actionCodeSettings = ActionCodeSettings.newBuilder()
                .setUrl(inviteUrl)
                .setHandleCodeInApp(true)
                .build()
            Firebase.auth.sendSignInLinkToEmail(trimmedEmail, actionCodeSettings).await()
            Result.success(Unit)
        } catch (authEx: Exception) {
            Log.w("UserRepo", "Client sendSignInLinkToEmail gagal: ${authEx.message}", authEx)
            val fallbackRes = appContext?.let { ctx ->
                AccessBackendClient.sendInviteEmailFallback(
                    context = ctx,
                    db = db,
                    email = trimmedEmail,
                    continueUrl = inviteUrl
                )
            }
            if (fallbackRes != null && fallbackRes.isSuccess) {
                Log.i("UserRepo", "Undangan berhasil dikirim melalui fallback server Vercel.")
                return Result.success(Unit)
            }
            val errorCode = (authEx as? FirebaseAuthException)?.errorCode
            val rawMessage = authEx.localizedMessage ?: authEx.message
            val formatted = formatFirebaseInviteSendError(
                errorCode = errorCode,
                rawMessage = rawMessage,
                fallbackMessage = fallbackRes?.exceptionOrNull()?.message,
                inviteUrl = inviteUrl
            )
            Result.failure(IllegalStateException(formatted))
        }
    }

    suspend fun revokeInvitation(
        operatorUserId: String,
        inviteId: String
    ): Result<Unit> {
        return try {
            verifyPermanentCreatorOperator(operatorUserId, "mencabut undangan pengguna")
                .onFailure { return Result.failure(it) }
            invitationsCollection.document(inviteId).update(
                mapOf(
                    "status" to UserInvitation.STATUS_REVOKED,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal mencabut undangan", e)
            Result.failure(e)
        }
    }

    companion object {
        fun formatFirebaseInviteSendError(
            errorCode: String?,
            rawMessage: String?,
            fallbackMessage: String? = null,
            inviteUrl: String = ""
        ): String {
            val cleanCode = errorCode.orEmpty().trim()
            val cleanRaw = rawMessage.orEmpty().trim()
            val cleanFallback = fallbackMessage.orEmpty().trim()
            val combinedUpper = "$cleanCode $cleanRaw $cleanFallback".uppercase()
            val host = runCatching { URI(inviteUrl.trim()).host.orEmpty() }
                .getOrDefault("")
                .ifBlank { "domain server Vercel Anda" }

            val primaryHint = when {
                combinedUpper.contains("OPERATION_NOT_ALLOWED") ||
                    combinedUpper.contains("OPERATION IS NOT ALLOWED") -> {
                    "Metode Email Link (passwordless sign-in) belum diaktifkan di Firebase Console. " +
                        "Buka Authentication -> Sign-in method -> Email/Password -> aktifkan 'Email link (passwordless sign-in)' lalu Simpan."
                }
                combinedUpper.contains("UNAUTHORIZED_DOMAIN") ||
                    combinedUpper.contains("UNAUTHORIZED DOMAIN") ||
                    combinedUpper.contains("INVALID_CONTINUE_URI") ||
                    combinedUpper.contains("DOMAIN NOT ALLOWLISTED") ||
                    combinedUpper.contains("ALLOWLIST") -> {
                    "Domain '$host' belum ditambahkan ke Firebase Console -> Authentication -> Settings -> Authorized domains."
                }
                combinedUpper.contains("APP_NOT_AUTHORIZED") ||
                    combinedUpper.contains("APP IS NOT AUTHORIZED") -> {
                    "Aplikasi Android ini belum terotorisasi di Firebase Console (SHA-1/SHA-256 sertifikat belum terdaftar atau dibatasi API key). " +
                        "Pastikan endpoint fallback Vercel sudah ter-deploy atau daftarkan SHA-1/SHA-256 APK."
                }
                combinedUpper.contains("MISSING A VALID APP IDENTIFIER") ||
                    combinedUpper.contains("PLAY INTEGRITY") ||
                    combinedUpper.contains("RECAPTCHA") -> {
                    "Pemeriksaan Play Integrity / reCAPTCHA gagal pada perangkat ini. " +
                        "Pastikan backend Vercel terbaru sudah ter-deploy agar pengiriman email dapat berjalan melalui server."
                }
                combinedUpper.contains("QUOTA_EXCEEDED") ||
                    combinedUpper.contains("TOO_MANY_REQUESTS") ||
                    combinedUpper.contains("TOO_MANY_ATTEMPTS") -> {
                    "Kuota pengiriman email Firebase Authentication sedang dibatasi sementara. Coba lagi beberapa menit lagi."
                }
                combinedUpper.contains("API_KEY") ||
                    combinedUpper.contains("API KEY") -> {
                    "API Key Firebase tidak valid atau dibatasi aksesnya."
                }
                else -> {
                    "Gagal mengirim email undangan via Firebase Authentication."
                }
            }

            val details = mutableListOf(primaryHint)
            if (cleanFallback.isNotBlank()) {
                details.add("• Fallback server Vercel: $cleanFallback")
            }
            if (cleanRaw.isNotBlank()) {
                val codeLabel = if (cleanCode.isNotBlank()) " ($cleanCode)" else ""
                details.add("• Pesan Firebase Auth$codeLabel: $cleanRaw")
            } else if (cleanCode.isNotBlank()) {
                details.add("• Kode Firebase Auth: $cleanCode")
            }
            return details.joinToString("\n")
        }
    }
}
