package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.Lab
import com.example.data.model.LabNotification
import com.example.data.model.UserProfile
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

class LabNotificationRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val notifCollection = db.collection("lab_notifications")
    private val labsCollection = db.collection("labs")

    fun observeTeamNotifications(
        userProfile: UserProfile?,
        labs: List<Lab> = emptyList()
    ): Flow<List<LabNotification>> {
        if (userProfile == null || userProfile.banned) return flowOf(emptyList())

        if (userProfile.isPermanentCreatorWeb) {
            return notifCollection
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(MAX_VISIBLE_NOTIFICATIONS.toLong())
                .snapshots()
                .map { snap ->
                    snap.toObjects(LabNotification::class.java)
                        .filter { it.actorId != userProfile.id }
                        .distinctBy { it.id }
                }
                .catch { error ->
                    Log.w("LabNotifRepo", "Gagal memantau notifikasi creator: ${error.message}")
                    emit(emptyList())
                }
        }

        val queryKeys = LabNotification.buildUserFirestoreTargetKeys(userProfile, labs)
        if (queryKeys.isEmpty()) return flowOf(emptyList())

        val flows = queryKeys.chunked(10).map { chunk ->
            notifCollection
                .whereArrayContainsAny("targetKeys", chunk)
                .snapshots()
                .map { snap -> snap.toObjects(LabNotification::class.java) }
                .catch { error ->
                    Log.w("LabNotifRepo", "Gagal memantau notifikasi lab ($chunk): ${error.message}")
                    emit(emptyList())
                }
        }

        return combine(flows) { arrays ->
            arrays.flatMap { it.asIterable() }
                .filter { notif ->
                    notif.actorId != userProfile.id &&
                        userProfile.hasLabScope(notif.labId)
                }
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                .take(MAX_VISIBLE_NOTIFICATIONS)
        }
    }

    suspend fun publishFromAudit(
        actorId: String,
        actorName: String,
        actorRole: String,
        rawAction: String,
        entityType: String,
        entityId: String,
        labId: String,
        details: String,
        majorId: String = "",
        majorCode: String = ""
    ) {
        val cleanActorId = actorId.trim()
        val cleanLab = LabNotification.sanitizeTopicSegment(labId)
        val normalizedAction = LabNotification.normalizeMutationAction(rawAction) ?: return
        if (
            cleanActorId.isBlank() ||
            cleanActorId == "system-seed" ||
            cleanLab.isBlank() ||
            cleanLab == "ALL" ||
            cleanLab == "GLOBAL"
        ) {
            return
        }

        try {
            val labSnap = runCatching { labsCollection.document(cleanLab).get().await() }.getOrNull()
            val labObj = labSnap?.toObject(Lab::class.java)
            val resolvedLabName = labObj?.name?.ifBlank { cleanLab } ?: cleanLab

            var resolvedMajorId = majorId.trim()
            var resolvedMajorCode = majorCode.trim()
            if (resolvedMajorId.isBlank() && resolvedMajorCode.isBlank()) {
                val actorSnap = runCatching { db.collection("users").document(cleanActorId).get().await() }.getOrNull()
                resolvedMajorId = actorSnap?.getString("assignedMajorId").orEmpty()
                resolvedMajorCode = actorSnap?.getString("assignedMajorCode").orEmpty()
            }
            if (resolvedMajorId.isBlank()) resolvedMajorId = labObj?.effectiveMajorId().orEmpty()
            if (resolvedMajorCode.isBlank()) resolvedMajorCode = labObj?.effectiveMajorCode().orEmpty()

            val (topicKey, targetKeys) = LabNotification.resolveTargetTopicAndKeys(
                labCode = cleanLab,
                lab = labObj,
                actorMajorCode = resolvedMajorCode,
                actorMajorId = resolvedMajorId
            )

            val conciseSummary = details.trim().take(240).ifBlank {
                "${normalizedAction.lowercase()} data pada $resolvedLabName"
            }

            val ref = notifCollection.document()
            ref.set(
                mapOf(
                    "actorId" to cleanActorId,
                    "actorName" to actorName.trim().ifBlank { "Pengelola Lab" }.take(100),
                    "actorRole" to actorRole.trim().ifBlank { "staf_lab" },
                    "action" to normalizedAction,
                    "entityType" to entityType.trim().ifBlank { "DATA" }.take(60),
                    "entityId" to entityId.trim().take(128),
                    "entityTitle" to conciseSummary.take(100),
                    "summary" to conciseSummary,
                    "labId" to cleanLab,
                    "labName" to resolvedLabName.take(100),
                    "majorId" to resolvedMajorId.take(128),
                    "majorCode" to resolvedMajorCode.take(20),
                    "topicKey" to topicKey,
                    "targetKeys" to targetKeys,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: Exception) {
            Log.w("LabNotifRepo", "Lewati publikasi notifikasi tim (${e.message})")
        }
    }

    suspend fun registerFcmToken(userId: String, token: String, subscribedTopics: Set<String> = emptySet()) {
        val cleanUid = userId.trim()
        val cleanToken = token.trim()
        if (cleanUid.isBlank() || cleanToken.isBlank()) return
        runCatching {
            val tokenDocId = sha256Hex(cleanToken).take(32)
            db.collection("users")
                .document(cleanUid)
                .collection("fcmTokens")
                .document(tokenDocId)
                .set(
                    mapOf(
                        "token" to cleanToken,
                        "topics" to subscribedTopics.toList(),
                        "platform" to "android",
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
        }.onFailure { e ->
            Log.w("LabNotifRepo", "Gagal mendaftarkan token FCM: ${e.message}")
        }
    }

    suspend fun unregisterFcmToken(userId: String, token: String) {
        val cleanUid = userId.trim()
        val cleanToken = token.trim()
        if (cleanUid.isBlank() || cleanToken.isBlank()) return
        runCatching {
            val tokenDocId = sha256Hex(cleanToken).take(32)
            db.collection("users")
                .document(cleanUid)
                .collection("fcmTokens")
                .document(tokenDocId)
                .delete()
                .await()
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_VISIBLE_NOTIFICATIONS = 60
    }
}
