package com.example.data.repository

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

object FirestoreProvider {
    @Volatile
    private var firestoreInstance: FirebaseFirestore? = null

    fun getFirestore(context: Context): FirebaseFirestore {
        return firestoreInstance ?: synchronized(this) {
            firestoreInstance ?: run {
                val dbId = context.applicationContext.getString(R.string.firestore_database_id)
                FirebaseFirestore.getInstance(dbId).also { firestoreInstance = it }
            }
        }
    }

    suspend fun clearLocalPersistenceCache(context: Context) {
        val current = getFirestore(context)
        try {
            current.terminate().await()
        } catch (_: Exception) {
        }
        try {
            current.clearPersistence().await()
        } catch (_: Exception) {
        }
        synchronized(this) {
            firestoreInstance = null
        }
    }

    suspend fun resetNetworkAndWait(context: Context) {
        val current = getFirestore(context)
        runCatching { current.disableNetwork().await() }
        runCatching { current.enableNetwork().await() }
    }

    val auth: FirebaseAuth
        get() = Firebase.auth

    fun currentUserId(): String? = auth.currentUser?.uid

    fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Pengguna harus masuk terlebih dahulu.")
    }
}
