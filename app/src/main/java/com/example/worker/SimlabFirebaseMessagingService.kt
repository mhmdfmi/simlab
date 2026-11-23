package com.example.worker

import android.util.Log
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.LabNotification
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.LabNotificationRepository
import com.example.data.repository.ReminderPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking

class SimlabFirebaseMessagingService : FirebaseMessagingService() {

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return

        runBlocking(Dispatchers.IO) {
            try {
                val prefsRepo = ReminderPreferencesRepository(applicationContext)
                prefsRepo.savePendingFcmToken(cleanToken)
                val prefs = prefsRepo.getPreferencesOnce()
                val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: prefs.activeUserId.takeIf { it.isNotBlank() }

                if (uid.isNullOrBlank()) {
                    return@runBlocking
                }

                val db = FirestoreProvider.getFirestore(applicationContext)
                val saved = LabNotificationRepository(db, applicationContext).registerFcmToken(
                    userId = uid,
                    token = cleanToken,
                    subscribedTopics = prefs.subscribedFcmTopics
                )
                if (saved) {
                    prefsRepo.clearPendingFcmTokenIfMatches(cleanToken)
                    ReminderSyncCoordinator.scheduleFcmTopicSync(applicationContext)
                } else {
                    prefsRepo.markFcmSyncPending("Gagal mendaftarkan token FCM baru")
                    ReminderSyncCoordinator.scheduleFcmTopicSync(applicationContext)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Gagal memproses onNewToken: ${e.message}")
                ReminderSyncCoordinator.scheduleFcmTopicSync(applicationContext)
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val notifTitle = message.notification?.title.orEmpty()
        val notifBody = message.notification?.body.orEmpty()
        if (data.isEmpty() && notifTitle.isBlank() && notifBody.isBlank()) return

        runBlocking(Dispatchers.IO) {
            try {
                val prefsRepo = ReminderPreferencesRepository(applicationContext)
                val prefs = prefsRepo.getPreferencesOnce()
                val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                    ?.takeIf { it.isNotBlank() }
                    ?: prefs.activeUserId.takeIf { it.isNotBlank() }
                    .orEmpty()
                if (currentUid.isBlank()) return@runBlocking

                val actorId = data["actorId"].orEmpty().trim()
                if (actorId.isNotBlank() && actorId == currentUid) {
                    return@runBlocking
                }

                val notifId = data["notifId"].orEmpty().trim()
                val rawAction = data["action"].orEmpty().ifBlank { LabNotification.ACTION_UPDATE }
                val actionLabel = data["actionLabel"].orEmpty().ifBlank {
                    when (rawAction.uppercase()) {
                        LabNotification.ACTION_CREATE -> "Tambah"
                        LabNotification.ACTION_DELETE -> "Hapus"
                        else -> "Ubah"
                    }
                }
                val entityType = data["entityType"].orEmpty()
                val entityLabel = data["entityLabel"].orEmpty().ifBlank {
                    LabNotification(entityType = entityType).entityLabel
                }
                val actorName = data["actorName"].orEmpty().ifBlank { "Pengelola Lab" }
                val actorRoleLabel = data["actorRoleLabel"].orEmpty().ifBlank {
                    UserRole.fromCode(data["actorRole"].orEmpty()).shortName
                }
                val labLabel = data["labName"].orEmpty()
                    .ifBlank { data["labId"].orEmpty() }
                    .ifBlank { "Lab" }
                val summary = data["summary"].orEmpty()
                    .ifBlank { notifBody }
                    .ifBlank { notifTitle }
                    .ifBlank { "$actionLabel $entityLabel" }

                val dedupeKey = notifId.ifBlank {
                    "fcm_${actorId}_${data["labId"].orEmpty()}_${rawAction}_${summary.hashCode()}"
                }

                if (
                    prefs.remindersEnabled &&
                    prefs.teamActivityEnabled &&
                    dedupeKey !in prefs.dispatchedNotificationKeys &&
                    (notifId.isBlank() || notifId !in prefs.readNotificationIds)
                ) {
                    val posted = LabReminderNotificationDispatcher.dispatchTeamActivityNotification(
                        context = applicationContext,
                        notificationKey = dedupeKey,
                        actorName = actorName,
                        actorRoleLabel = actorRoleLabel,
                        actionLabel = actionLabel,
                        entityLabel = entityLabel,
                        summary = summary,
                        labLabel = labLabel,
                        preferences = prefs,
                        entityType = entityType
                    )
                    if (posted) {
                        prefsRepo.markNotificationDispatched(dedupeKey)
                    }
                }

                // Trigger background data sync & reminder re-evaluation when FCM wakes the app
                ReminderSyncCoordinator.runImmediateCheck(
                    context = applicationContext,
                    fromFcmSync = true,
                    expedited = true
                )
            } catch (e: Exception) {
                Log.w(TAG, "Gagal memproses pesan FCM: ${e.message}")
            }
        }
    }

    companion object {
        private const val TAG = "SimlabFcmService"
    }
}
