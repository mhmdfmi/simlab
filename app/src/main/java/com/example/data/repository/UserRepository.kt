package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class UserRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val usersCollection = db.collection("users")

    fun observeAllUsers(): Flow<List<UserProfile>> {
        return usersCollection.snapshots().map { snapshot ->
            snapshot.toObjects(UserProfile::class.java).sortedWith(
                compareByDescending<UserProfile> { it.isPermanentCreatorWeb }
                    .thenByDescending { it.isSystemOwner }
                    .thenBy { it.name }
            )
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
        address: String = ""
    ): Result<Unit> {
        return try {
            if (targetUser.isPermanentCreatorWeb && operatorUserId != targetUser.id) {
                return Result.failure(IllegalStateException("Informasi akun Creator Web Permanen terlindungi dan tidak dapat diubah oleh pihak lain."))
            }
            if (operatorUserId != targetUser.id) {
                verifyPermanentCreatorOperator(operatorUserId, "mengubah profil pengguna lain")
                    .onFailure { return Result.failure(it) }
            }
            usersCollection.document(targetUser.id).update(
                mapOf(
                    "name" to name.trim(),
                    "phone" to phone.trim(),
                    "position" to position.trim(),
                    "nipNim" to nipNim.trim(),
                    "username" to username.trim(),
                    "address" to address.trim(),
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
}
