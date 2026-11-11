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
            snapshot.toObjects(UserProfile::class.java).sortedBy { it.name }
        }
    }

    suspend fun updateUserRole(userId: String, newRole: String): Result<Unit> {
        return try {
            usersCollection.document(userId).update(
                mapOf(
                    "role" to newRole,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal memperbarui role pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun updateUserAssignedLabs(userId: String, assignedLabs: List<String>): Result<Unit> {
        return try {
            usersCollection.document(userId).update(
                mapOf(
                    "assignedLabIds" to assignedLabs,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal memperbarui penugasan lab pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun createUser(
        email: String,
        name: String,
        role: String,
        assignedLabIds: List<String>,
        phone: String = "",
        position: String = ""
    ): Result<Unit> {
        return try {
            val trimmedEmail = email.trim().lowercase()
            val existing = usersCollection.whereEqualTo("email", trimmedEmail).limit(1).get().await()
            if (!existing.isEmpty) {
                return Result.failure(Exception("Pengguna dengan email $trimmedEmail sudah terdaftar."))
            }

            val isCreator = role == "creator_web"
            val newUser = hashMapOf(
                "email" to trimmedEmail,
                "name" to name.trim(),
                "role" to role,
                "assignedLabIds" to assignedLabIds,
                "phone" to phone.trim(),
                "position" to position.trim(),
                "banned" to false,
                "isSystemOwner" to isCreator,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            usersCollection.add(newUser).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal menambah pengguna baru", e)
            Result.failure(e)
        }
    }

    suspend fun deleteUser(userId: String): Result<Unit> {
        return try {
            usersCollection.document(userId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal menghapus pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun updateUserDetails(
        userId: String,
        name: String,
        phone: String,
        position: String
    ): Result<Unit> {
        return try {
            usersCollection.document(userId).update(
                mapOf(
                    "name" to name.trim(),
                    "phone" to phone.trim(),
                    "position" to position.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("UserRepo", "Gagal memperbarui rincian pengguna", e)
            Result.failure(e)
        }
    }

    suspend fun toggleUserBan(userId: String, banned: Boolean): Result<Unit> {
        return try {
            usersCollection.document(userId).update(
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
