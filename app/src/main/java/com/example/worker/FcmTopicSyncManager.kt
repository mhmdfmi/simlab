package com.example.worker

import android.content.Context
import android.util.Log
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabNotification
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.notification.LabNotificationRepository
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

interface FcmGateway {
    suspend fun subscribeToTopic(topic: String): Result<Unit>
    suspend fun unsubscribeFromTopic(topic: String): Result<Unit>
    suspend fun getToken(): Result<String>
    suspend fun registerToken(userId: String, token: String, subscribedTopics: Set<String>): Boolean
}

data class FcmSyncOutcome(
    val activeTopics: Set<String>,
    val desiredTopics: Set<String>,
    val allTopicsSynced: Boolean,
    val tokenRegistered: Boolean,
    val registeredToken: String = "",
    val lastError: String = ""
) {
    val fullySynced: Boolean
        get() = allTopicsSynced && tokenRegistered
}

object FcmTopicSyncManager {

    private const val TAG = "FcmTopicSync"
    private const val SIX_HOURS_MS = 6L * 60L * 60L * 1000L

    suspend fun syncSubscriptions(
        context: Context,
        user: UserProfile?,
        labs: List<Lab>,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): FcmSyncOutcome {
        val appContext = context.applicationContext
        val prefsRepo = ReminderPreferencesRepository(appContext)
        val prefs = prefsRepo.getPreferencesOnce()

        val targetActiveUid = if (user != null && !user.banned) user.id else ""
        if (prefs.activeUserId != targetActiveUid) {
            prefsRepo.setActiveUserId(targetActiveUid)
        }

        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()
        val notifRepo = LabNotificationRepository(db, appContext)

        val gateway = object : FcmGateway {
            override suspend fun subscribeToTopic(topic: String): Result<Unit> {
                val client = messaging ?: return Result.failure(IllegalStateException("FirebaseMessaging belum tersedia"))
                return runCatching {
                    client.subscribeToTopic(topic).await()
                    Unit
                }
            }

            override suspend fun unsubscribeFromTopic(topic: String): Result<Unit> {
                val client = messaging ?: return Result.failure(IllegalStateException("FirebaseMessaging belum tersedia"))
                return runCatching {
                    client.unsubscribeFromTopic(topic).await()
                    Unit
                }
            }

            @Suppress("DEPRECATION")
            override suspend fun getToken(): Result<String> {
                val client = messaging ?: return Result.failure(IllegalStateException("FirebaseMessaging belum tersedia"))
                return runCatching {
                    client.token.await().trim()
                }
            }

            override suspend fun registerToken(
                userId: String,
                token: String,
                subscribedTopics: Set<String>
            ): Boolean = notifRepo.registerFcmToken(
                userId = userId,
                token = token,
                subscribedTopics = subscribedTopics
            )
        }

        val outcome = performTopicAndTokenSync(
            currentSubscribed = prefs.subscribedFcmTopics,
            pendingToken = prefs.pendingFcmToken,
            lastSubscribedToken = prefs.lastSubscribedFcmToken,
            user = user,
            labs = labs,
            gateway = gateway
        )

        val nowMs = System.currentTimeMillis()
        val nextSyncPending = !outcome.fullySynced
        val nextError = if (outcome.fullySynced) "" else outcome.lastError
        val verifiedTokenToPersist = if (outcome.fullySynced && outcome.registeredToken.isNotBlank()) {
            outcome.registeredToken
        } else {
            null
        }
        val syncStateChanged = prefs.subscribedFcmTopics != outcome.activeTopics ||
            prefs.fcmSyncPending != nextSyncPending ||
            prefs.lastFcmSyncError != nextError ||
            (verifiedTokenToPersist != null && prefs.lastSubscribedFcmToken != verifiedTokenToPersist) ||
            (outcome.fullySynced && (prefs.lastFcmSyncAtMs <= 0L || nowMs - prefs.lastFcmSyncAtMs > SIX_HOURS_MS))

        if (syncStateChanged) {
            prefsRepo.updateFcmSyncState(
                subscribedTopics = outcome.activeTopics,
                syncPending = nextSyncPending,
                lastSyncAtMs = if (outcome.fullySynced) nowMs else null,
                errorMessage = nextError,
                lastSubscribedToken = verifiedTokenToPersist
            )
        }

        if (outcome.tokenRegistered && prefs.pendingFcmToken.isNotBlank()) {
            prefsRepo.clearPendingFcmTokenIfMatches(prefs.pendingFcmToken)
        }

        if (!outcome.fullySynced && user != null && !user.banned) {
            ReminderSyncCoordinator.scheduleFcmTopicSync(appContext)
        }

        return outcome
    }

    internal suspend fun performTopicAndTokenSync(
        currentSubscribed: Set<String>,
        pendingToken: String,
        user: UserProfile?,
        labs: List<Lab>,
        gateway: FcmGateway,
        lastSubscribedToken: String = ""
    ): FcmSyncOutcome {
        val desiredTopics = LabNotification.buildUserFcmTopics(user, labs)
        val resolvedToken = if (user != null && !user.banned) {
            gateway.getToken().getOrNull()?.trim().orEmpty()
                .ifBlank { pendingToken.trim() }
        } else {
            ""
        }

        // Topic subscriptions on FCM are bound to the registration token.
        // Whenever the token rotates or has not yet been verified on this install, re-subscribe all topics.
        val tokenRotatedOrUnverified = resolvedToken.length >= 20 && lastSubscribedToken != resolvedToken
        val baselineTopics = if (tokenRotatedOrUnverified) emptySet() else currentSubscribed

        val actualTopics = baselineTopics.toMutableSet()
        var topicFailure = false
        var lastError = ""

        val toUnsubscribe = baselineTopics - desiredTopics
        for (topic in toUnsubscribe) {
            val res = gateway.unsubscribeFromTopic(topic)
            if (res.isSuccess) {
                actualTopics.remove(topic)
            } else {
                topicFailure = true
                lastError = res.exceptionOrNull()?.message ?: "Gagal unsubscribe $topic"
                runCatching { Log.w(TAG, "Gagal unsubscribe topic $topic: $lastError") }
            }
        }

        val toSubscribe = desiredTopics - actualTopics
        for (topic in toSubscribe) {
            val res = gateway.subscribeToTopic(topic)
            if (res.isSuccess) {
                actualTopics.add(topic)
            } else {
                topicFailure = true
                lastError = res.exceptionOrNull()?.message ?: "Gagal subscribe $topic"
                runCatching { Log.w(TAG, "Gagal subscribe topic $topic: $lastError") }
            }
        }

        val tokenRegistered = if (user != null && !user.banned) {
            if (resolvedToken.length >= 20) {
                val ok = gateway.registerToken(user.id, resolvedToken, actualTopics)
                if (!ok && lastError.isBlank()) {
                    lastError = "Gagal menyimpan token FCM ke server"
                }
                ok
            } else {
                if (lastError.isBlank()) {
                    lastError = "Token FCM perangkat belum siap"
                }
                false
            }
        } else {
            true
        }

        return FcmSyncOutcome(
            activeTopics = actualTopics,
            desiredTopics = desiredTopics,
            allTopicsSynced = !topicFailure && actualTopics == desiredTopics,
            tokenRegistered = tokenRegistered,
            registeredToken = resolvedToken,
            lastError = lastError
        )
    }

    suspend fun clearSubscriptionsBeforeSignOut(
        context: Context,
        userId: String?,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ) {
        val appContext = context.applicationContext
        val prefsRepo = ReminderPreferencesRepository(appContext)
        val prefs = runCatching { prefsRepo.getPreferencesOnce() }.getOrNull()
        val currentSubscribed = prefs?.subscribedFcmTopics.orEmpty()
        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()

        if (messaging != null) {
            withTimeoutOrNull(1_200L) {
                coroutineScope {
                    currentSubscribed.map { topic ->
                        async {
                            runCatching { messaging.unsubscribeFromTopic(topic).await() }
                        }
                    }.awaitAll()
                }
                if (!userId.isNullOrBlank()) {
                    @Suppress("DEPRECATION")
                    val token = runCatching { messaging.token.await() }.getOrNull()?.trim().orEmpty()
                        .ifBlank { prefs?.pendingFcmToken.orEmpty() }
                    if (token.isNotBlank()) {
                        LabNotificationRepository(db).unregisterFcmToken(userId, token)
                    }
                }
            }
        }
        runCatching { prefsRepo.clearSessionNotificationStateOnSignOut() }
    }
}
