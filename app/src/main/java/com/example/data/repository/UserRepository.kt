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
