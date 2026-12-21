package com.example.data.repository.notification

import android.content.Context
import android.util.Log
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabNotification
import com.example.data.model.access.UserProfile
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import com.example.data.repository.shared.FirestoreProvider

class LabNotificationRepository(
    private val db: FirebaseFirestore,
    context: Context? = null
) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context), context.applicationContext)

    private val appContext: Context? = context?.applicationContext
    private val notifCollection = db.collection("lab_notifications")
    private val labsCollection = db.collection("labs")

    private suspend fun getDocCacheFirst(ref: DocumentReference): DocumentSnapshot? {
        val cached = runCatching { ref.get(Source.CACHE).await() }.getOrNull()
        if (cached != null && cached.exists()) return cached
        return runCatching { ref.get().await() }.getOrNull()
    }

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
                        .filter { notif ->
                            notif.actorId != userProfile.id && (
                                notif.audienceRole.isBlank() ||
                                    notif.audienceRole.equals(LabNotification.AUDIENCE_FILTER, ignoreCase = true) ||
                                    LabNotification.CREATOR_GLOBAL_TOPIC in notif.targetKeys
                                )
                        }
                        .distinctBy { it.id }
                }
                .catch { error ->
                    Log.w("LabNotifRepo", "Gagal memantau notifikasi creator: ${error.message}")
                    emit(emptyList())
                }
        }

        val queryKeys = LabNotification.buildUserFirestoreTargetKeys(userProfile, labs)
        if (queryKeys.isEmpty()) return flowOf(emptyList())

        val personalKey = LabNotification.buildPersonalUserTopic(userProfile.id)
        val flows = queryKeys.chunked(10).map { chunk ->
            notifCollection
                .whereArrayContainsAny("targetKeys", chunk)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(MAX_VISIBLE_NOTIFICATIONS.toLong())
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
                    notif.actorId != userProfile.id && (
                        (personalKey != null && personalKey in notif.targetKeys) ||
                            userProfile.hasLabScope(notif.labId)
                        )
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
        val cleanEntityType = entityType.trim().uppercase().ifBlank { "DATA" }
        val normalizedAction = LabNotification.normalizeMutationAction(rawAction) ?: return
        val cleanLab = LabNotification.sanitizeTopicSegment(labId)

        if (cleanActorId.isBlank() || cleanActorId == "system-seed") return

        val isPersonalUserMutation = cleanEntityType == "USER" &&
            entityId.isNotBlank() &&
            !entityId.contains("@") &&
            !entityId.contains("/")

        if (cleanLab.isBlank() || cleanLab == "ALL" || (cleanLab == "GLOBAL" && !isPersonalUserMutation)) {
            return
        }

        val effectiveLabId = if (cleanLab == "GLOBAL") "GLOBAL" else cleanLab
        val targetUserIds = if (isPersonalUserMutation && entityId.trim() != cleanActorId) {
            listOf(entityId.trim())
        } else {
            emptyList()
        }

        try {
            val (labObj, actorSnap) = coroutineScope {
                val labDeferred = if (effectiveLabId != "GLOBAL") {
                    async { getDocCacheFirst(labsCollection.document(effectiveLabId))?.toObject(Lab::class.java) }
                } else {
                    null
                }
                val actorDeferred = if (majorId.isBlank() && majorCode.isBlank()) {
                    async { getDocCacheFirst(db.collection("users").document(cleanActorId)) }
                } else {
                    null
                }
                Pair(labDeferred?.await(), actorDeferred?.await())
            }

            val resolvedLabName = when {
                effectiveLabId == "GLOBAL" -> "Administrasi Akun"
                !labObj?.name.isNullOrBlank() -> labObj!!.name
                else -> effectiveLabId
            }

            var resolvedMajorId = majorId.trim()
            var resolvedMajorCode = majorCode.trim()
            if (resolvedMajorId.isBlank() && resolvedMajorCode.isBlank()) {
                resolvedMajorId = actorSnap?.getString("assignedMajorId").orEmpty()
                resolvedMajorCode = actorSnap?.getString("assignedMajorCode").orEmpty()
            }
            if (resolvedMajorId.isBlank()) resolvedMajorId = labObj?.effectiveMajorId().orEmpty()
            if (resolvedMajorCode.isBlank()) resolvedMajorCode = labObj?.effectiveMajorCode().orEmpty()

            val (topicKey, targetKeys) = LabNotification.resolveTargetTopicAndKeys(
                labCode = effectiveLabId,
                lab = labObj,
                actorMajorCode = resolvedMajorCode,
                actorMajorId = resolvedMajorId,
                entityType = cleanEntityType,
                targetUserIds = targetUserIds
            )
            if (targetKeys.isEmpty()) return

            val conciseSummary = details.trim().take(240).ifBlank {
                "${normalizedAction.lowercase()} data pada $resolvedLabName"
            }

            val ref = notifCollection.document()
            val notifId = ref.id
            ref.set(
                mapOf(
                    "actorId" to cleanActorId,
                    "actorName" to actorName.trim().ifBlank { "Pengelola Lab" }.take(100),
                    "actorRole" to actorRole.trim().ifBlank { "staf_lab" },
                    "action" to normalizedAction,
                    "entityType" to cleanEntityType.take(60),
                    "entityId" to entityId.trim().take(128),
                    "entityTitle" to conciseSummary.take(100),
                    "summary" to conciseSummary,
                    "labId" to effectiveLabId,
                    "labName" to resolvedLabName.take(100),
                    "majorId" to resolvedMajorId.take(128),
                    "majorCode" to resolvedMajorCode.take(20),
                    "topicKey" to topicKey,
                    "targetKeys" to targetKeys,
                    "targetUserIds" to targetUserIds,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            appContext?.let { ctx ->
                withContext(NonCancellable) {
                    val outcome = PushDispatcherClient.dispatchNotification(ctx, notifId, db)
                    if (outcome is PushDispatchResult.RetryableFailure) {
                        ReminderSyncCoordinator.enqueuePushDispatch(ctx, notifId)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("LabNotifRepo", "Lewati publikasi notifikasi tim (${e.message})")
        }
    }

    suspend fun registerFcmToken(
        userId: String,
        token: String,
        subscribedTopics: Set<String> = emptySet()
    ): Boolean {
        val cleanUid = userId.trim()
        val cleanToken = token.trim()
        if (cleanUid.isBlank() || cleanToken.length < 20) return false
        return runCatching {
            val tokenDocId = sha256Hex(cleanToken).take(32)
            db.collection("users")
                .document(cleanUid)
                .collection("fcmTokens")
                .document(tokenDocId)
                .set(
                    mapOf(
                        "token" to cleanToken,
                        "topics" to subscribedTopics.toList().take(32),
                        "platform" to "android",
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                .await()
            true
        }.onFailure { e ->
            Log.w("LabNotifRepo", "Gagal mendaftarkan token FCM: ${e.message}")
        }.getOrDefault(false)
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

    suspend fun markNotificationsReadRemote(
        userId: String,
        notificationIds: Collection<String>,
        readAtMs: Long = System.currentTimeMillis()
    ) {
        val cleanUid = userId.trim()
        if (cleanUid.isBlank()) return
        val cleanIds = notificationIds
            .map { it.trim() }
            .filter { it.isNotBlank() && !it.startsWith("rem_") }
            .distinct()
            .take(MAX_VISIBLE_NOTIFICATIONS)
        if (cleanIds.isEmpty()) return

        val safeReadAtMs = readAtMs.coerceAtLeast(1L)
        cleanIds.forEach { notifId ->
            runCatching {
                val ref = notifCollection.document(notifId)
                db.runTransaction { tx ->
                    val snap = tx.get(ref)
                    if (!snap.exists()) return@runTransaction null
                    val existingFirst = snap.getLong("firstReadAtMs") ?: 0L
                    val existingUserRead = snap.getLong("readBy.$cleanUid") ?: 0L
                    if (existingUserRead > 0L && existingFirst > 0L) {
                        return@runTransaction null
                    }
                    val updates = mutableMapOf<String, Any>(
                        "readBy.$cleanUid" to safeReadAtMs
                    )
                    if (existingFirst <= 0L) {
                        updates["firstReadAtMs"] = safeReadAtMs
                    }
                    tx.update(ref, updates)
                    null
                }.await()
            }.onFailure { err ->
                Log.w("LabNotifRepo", "Lewati update readBy untuk $notifId (${err.message})")
            }
        }
    }

    /**
     * Menghapus notifikasi tim yang lebih tua dari [retentionDays] secara bertahap (batched delete)
     * agar ruang penyimpanan Firestore Spark dan kuota baca listener tetap hemat.
     */
    suspend fun purgeExpiredNotifications(
        retentionDays: Int = DEFAULT_RETENTION_DAYS,
        batchLimit: Long = CLEANUP_BATCH_LIMIT
    ): Result<Int> {
        return try {
            val safeDays = retentionDays.coerceIn(7, 365)
            val safeLimit = batchLimit.coerceIn(1L, 300L)
            val cutoffMs = System.currentTimeMillis() - (safeDays.toLong() * 86_400_000L)
            val cutoff = com.google.firebase.Timestamp(java.util.Date(cutoffMs))
            val expired = notifCollection
                .whereLessThan("createdAt", cutoff)
                .limit(safeLimit)
                .get()
                .await()
            if (expired.isEmpty) return Result.success(0)
            val batch = db.batch()
            for (doc in expired.documents) {
                batch.delete(doc.reference)
            }
            batch.commit().await()
            Result.success(expired.size())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("LabNotifRepo", "Gagal membersihkan notifikasi kedaluwarsa", e)
            Result.failure(e)
        }
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val MAX_VISIBLE_NOTIFICATIONS = 40
        const val DEFAULT_RETENTION_DAYS = 60
        const val CLEANUP_BATCH_LIMIT = 200L
    }
}
