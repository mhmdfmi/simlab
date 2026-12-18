package com.example.data.repository.access

import android.content.Context
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.access.LoginHistoryEntry
import com.example.data.model.access.UserSession
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class SecuritySessionRepository(
    private val db: FirebaseFirestore,
    private val appContext: Context
) {
    private fun deviceDisplayName(): String {
        val mfg = Build.MANUFACTURER.orEmpty().trim().replaceFirstChar { it.uppercase() }
        val mdl = Build.MODEL.orEmpty().trim()
        return when {
            mdl.isBlank() && mfg.isBlank() -> "Perangkat Android"
            mdl.startsWith(mfg, ignoreCase = true) -> mdl
            mfg.isBlank() -> mdl
            else -> "$mfg $mdl"
        }.take(160)
    }

    private fun osVersionLabel(): String {
        val release = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" }
        return "Android $release (API ${Build.VERSION.SDK_INT})".take(80)
    }

    private fun appVersionLabel(): String = "v${BuildConfig.VERSION_NAME}".take(40)

    suspend fun recordLoginAndUpsertSession(
        userId: String,
        sessionId: String,
        recordNewHistory: Boolean
    ): Result<Unit> {
        if (userId.isBlank() || sessionId.isBlank()) {
            return Result.failure(IllegalArgumentException("UID atau Session ID tidak valid."))
        }
        return try {
            val nowMs = System.currentTimeMillis()
            val device = deviceDisplayName()
            val osVer = osVersionLabel()
            val appVer = appVersionLabel()

            val userRef = db.collection("users").document(userId)
            val sessionRef = userRef.collection("sessions").document(sessionId)

            val sessionPayload = mapOf(
                "sessionId" to sessionId,
                "deviceName" to device,
                "osVersion" to osVer,
                "appVersion" to appVer,
                "lastActiveMs" to nowMs,
                "isActive" to true,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            sessionRef.set(sessionPayload, SetOptions.merge()).await()

            if (recordNewHistory) {
                val entryId = "hist_${nowMs}_${UUID.randomUUID().toString().take(8)}"
                val historyRef = userRef.collection("login_history").document(entryId)
                val historyPayload = mapOf(
                    "sessionId" to sessionId,
                    "deviceName" to device,
                    "osVersion" to osVer,
                    "appVersion" to appVer,
                    "provider" to "Google",
                    "timestampMs" to nowMs,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                historyRef.set(historyPayload).await()

                userRef.update(
                    mapOf(
                        "lastLoginAtMs" to nowMs,
                        "lastLoginDevice" to device,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                // Ensure lastLoginAtMs is populated at least once if blank on profile
                val snap = runCatching { userRef.get().await() }.getOrNull()
                val existingLast = snap?.getLong("lastLoginAtMs") ?: 0L
                if (existingLast <= 0L) {
                    runCatching {
                        userRef.update(
                            mapOf(
                                "lastLoginAtMs" to nowMs,
                                "lastLoginDevice" to device,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("SecuritySessionRepo", "Gagal mencatat sesi/riwayat login: ${e.message}")
            Result.failure(e)
        }
    }

    fun observeRecentLoginHistory(userId: String, limit: Int = 5): Flow<List<LoginHistoryEntry>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return db.collection("users")
            .document(userId)
            .collection("login_history")
            .orderBy("timestampMs", Query.Direction.DESCENDING)
            .limit(limit.toLong())
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(LoginHistoryEntry::class.java)?.copy(id = doc.id)
                }
            }
            .catch { err ->
                Log.w("SecuritySessionRepo", "Gagal memantau riwayat login: ${err.message}")
                emit(emptyList())
            }
    }

    fun observeSessions(userId: String): Flow<List<UserSession>> {
        if (userId.isBlank()) return flowOf(emptyList())
        return db.collection("users")
            .document(userId)
            .collection("sessions")
            .orderBy("lastActiveMs", Query.Direction.DESCENDING)
            .limit(20)
            .snapshots()
            .map { snapshot ->
                snapshot.documents.mapNotNull { doc ->
                    doc.toObject(UserSession::class.java)?.copy(id = doc.id)
                }
            }
            .catch { err ->
                Log.w("SecuritySessionRepo", "Gagal memantau sesi aktif: ${err.message}")
                emit(emptyList())
            }
    }

    /**
     * Memantau apakah sesi perangkat saat ini masih ada/aktif di cloud.
     * Mengembalikan `true` hanya jika dokumen sesi secara eksplisit terhapus setelah pernah terverifikasi ada,
     * atau ditandai `isActive == false`.
     */
    fun observeIsCurrentSessionRevoked(userId: String, sessionId: String): Flow<Boolean> {
        if (userId.isBlank() || sessionId.isBlank()) return flowOf(false)
        var seenExisting = false
        return db.collection("users")
            .document(userId)
            .collection("sessions")
            .document(sessionId)
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    seenExisting = true
                    snap.getBoolean("isActive") == false
                } else {
                    seenExisting
                }
            }
            .catch {
                emit(false)
            }
    }

    suspend fun revokeSession(userId: String, sessionId: String): Result<Unit> {
        if (userId.isBlank() || sessionId.isBlank()) {
            return Result.failure(IllegalArgumentException("UID atau Session ID tidak valid."))
        }
        return try {
            db.collection("users")
                .document(userId)
                .collection("sessions")
                .document(sessionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("SecuritySessionRepo", "Gagal mengakhiri sesi $sessionId", e)
            Result.failure(e)
        }
    }

    suspend fun revokeOtherSessions(userId: String, currentSessionId: String): Result<Int> {
        if (userId.isBlank()) {
            return Result.failure(IllegalArgumentException("UID tidak valid."))
        }
        return try {
            val col = db.collection("users").document(userId).collection("sessions")
            val snap = col.get().await()
            val targets = snap.documents.filter { it.id != currentSessionId }
            if (targets.isEmpty()) return Result.success(0)
            val batch = db.batch()
            targets.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(targets.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("SecuritySessionRepo", "Gagal mengakhiri semua sesi lain", e)
            Result.failure(e)
        }
    }
}
