package com.example.worker

import android.util.Log
import com.example.data.model.LabNotification
import com.example.data.model.UserRole
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.LabNotificationRepository
import com.example.data.repository.ReminderPreferencesRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class SimlabFirebaseMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return
        serviceScope.launch {
            val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull() ?: return@launch
            val prefs = ReminderPreferencesRepository(applicationContext).getPreferencesOnce()
            val db = FirestoreProvider.getFirestore(applicationContext)
            LabNotificationRepository(db).registerFcmToken(
                userId = uid,
                token = cleanToken,
                subscribedTopics = prefs.subscribedFcmTopics
            )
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
                val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()
                if (currentUid.isBlank()) return@runBlocking

                val actorId = data["actorId"].orEmpty().trim()
                if (actorId.isNotBlank() && actorId == currentUid) {
                    return@runBlocking
                }

                val prefsRepo = ReminderPreferencesRepository(applicationContext)
                val prefs = prefsRepo.getPreferencesOnce()
                if (!prefs.remindersEnabled || !prefs.teamActivityEnabled) {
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
                if (dedupeKey in prefs.dispatchedNotificationKeys) {
                    return@runBlocking
                }

                val posted = LabReminderNotificationDispatcher.dispatchTeamActivityNotification(
                    context = applicationContext,
                    notificationKey = dedupeKey,
                    actorName = actorName,
                    actorRoleLabel = actorRoleLabel,
                    actionLabel = actionLabel,
                    entityLabel = entityLabel,
                    summary = summary,
                    labLabel = labLabel,
                    preferences = prefs
                )
                if (posted) {
                    prefsRepo.markNotificationDispatched(dedupeKey)
                }
            } catch (e: Exception) {
                Log.w(TAG, "Gagal memproses pesan FCM: ${e.message}")
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SimlabFcmService"
    }
}
