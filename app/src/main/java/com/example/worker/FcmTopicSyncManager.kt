package com.example.worker

import android.content.Context
import android.util.Log
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.Lab
import com.example.data.model.LabNotification
import com.example.data.model.UserProfile
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.LabNotificationRepository
import com.example.data.repository.ReminderPreferencesRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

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
    val lastError: String = ""
) {
    val fullySynced: Boolean
        get() = allTopicsSynced && tokenRegistered
}

object FcmTopicSyncManager {

    private const val TAG = "FcmTopicSync"

    suspend fun syncSubscriptions(
        context: Context,
        user: UserProfile?,
        labs: List<Lab>,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): FcmSyncOutcome {
        val appContext = context.applicationContext
        val prefsRepo = ReminderPreferencesRepository(appContext)
        val prefs = prefsRepo.getPreferencesOnce()

        if (user != null && !user.banned) {
            prefsRepo.setActiveUserId(user.id)
        } else {
            prefsRepo.setActiveUserId("")
        }

        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()
        val notifRepo = LabNotificationRepository(db)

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
            user = user,
            labs = labs,
            gateway = gateway
        )

        prefsRepo.updateFcmSyncState(
            subscribedTopics = outcome.activeTopics,
            syncPending = !outcome.fullySynced,
            lastSyncAtMs = if (outcome.fullySynced) System.currentTimeMillis() else null,
            errorMessage = if (outcome.fullySynced) "" else outcome.lastError
        )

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
        gateway: FcmGateway
    ): FcmSyncOutcome {
        val desiredTopics = LabNotification.buildUserFcmTopics(user, labs)
        val actualTopics = currentSubscribed.toMutableSet()
        var topicFailure = false
        var lastError = ""

        val toUnsubscribe = currentSubscribed - desiredTopics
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
            val resolvedToken = gateway.getToken().getOrNull()?.trim().orEmpty()
                .ifBlank { pendingToken.trim() }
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
        val prefs = prefsRepo.getPreferencesOnce()
        val currentSubscribed = prefs.subscribedFcmTopics
        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()

        if (messaging != null) {
            currentSubscribed.forEach { topic ->
                runCatching { messaging.unsubscribeFromTopic(topic).await() }
            }
            if (!userId.isNullOrBlank()) {
                val token = runCatching { messaging.token.await() }.getOrNull()?.trim().orEmpty()
                    .ifBlank { prefs.pendingFcmToken }
                if (token.isNotBlank()) {
                    LabNotificationRepository(db).unregisterFcmToken(userId, token)
                }
            }
        }
        prefsRepo.clearSessionNotificationStateOnSignOut()
    }
}
