package com.example.worker

import android.content.Context
import android.util.Log
import com.example.data.model.Lab
import com.example.data.model.LabNotification
import com.example.data.model.UserProfile
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.LabNotificationRepository
import com.example.data.repository.ReminderPreferencesRepository
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.tasks.await

object FcmTopicSyncManager {

    private const val TAG = "FcmTopicSync"

    suspend fun syncSubscriptions(
        context: Context,
        user: UserProfile?,
        labs: List<Lab>,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ) {
        val prefsRepo = ReminderPreferencesRepository(context)
        val currentSubscribed = prefsRepo.getPreferencesOnce().subscribedFcmTopics
        val desiredTopics = LabNotification.buildUserFcmTopics(user, labs)

        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()
        if (messaging != null) {
            val toUnsubscribe = currentSubscribed - desiredTopics
            toUnsubscribe.forEach { topic ->
                runCatching { messaging.unsubscribeFromTopic(topic).await() }
                    .onFailure { Log.w(TAG, "Gagal unsubscribe topic $topic: ${it.message}") }
            }

            val toSubscribe = desiredTopics - currentSubscribed
            toSubscribe.forEach { topic ->
                runCatching { messaging.subscribeToTopic(topic).await() }
                    .onFailure { Log.w(TAG, "Gagal subscribe topic $topic: ${it.message}") }
            }
        }

        prefsRepo.setSubscribedFcmTopics(desiredTopics)

        if (user != null && !user.banned && messaging != null) {
            val token = runCatching { messaging.token.await() }.getOrNull()?.trim().orEmpty()
            if (token.isNotBlank()) {
                LabNotificationRepository(db).registerFcmToken(
                    userId = user.id,
                    token = token,
                    subscribedTopics = desiredTopics
                )
            }
        }
    }

    suspend fun clearSubscriptionsBeforeSignOut(
        context: Context,
        userId: String?,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ) {
        val prefsRepo = ReminderPreferencesRepository(context)
        val currentSubscribed = prefsRepo.getPreferencesOnce().subscribedFcmTopics
        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()

        if (messaging != null) {
            currentSubscribed.forEach { topic ->
                runCatching { messaging.unsubscribeFromTopic(topic).await() }
            }
            if (!userId.isNullOrBlank()) {
                val token = runCatching { messaging.token.await() }.getOrNull()?.trim().orEmpty()
                if (token.isNotBlank()) {
                    LabNotificationRepository(db).unregisterFcmToken(userId, token)
                }
            }
        }
        prefsRepo.setSubscribedFcmTopics(emptySet())
    }
}
