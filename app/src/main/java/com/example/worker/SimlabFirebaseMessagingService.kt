package com.example.worker

import android.util.Log
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.documents.LabNotification
import com.example.data.model.access.UserRole
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.notification.LabNotificationRepository
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.domain.booking.QuietHoursPolicy
import com.example.ui.theme.audienceBadgeLabelFromCode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.Source
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

class SimlabFirebaseMessagingService : FirebaseMessagingService() {

    @Deprecated("Deprecated in Java")
    override fun onNewToken(token: String) {
        @Suppress("DEPRECATION")
        super.onNewToken(token)
        handleRegistrationToken(token)
    }

    override fun onRegistered(installationId: String) {
        super.onRegistered(installationId)
        handleRegistrationToken(installationId)
    }

    private fun handleRegistrationToken(token: String) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return

        runBlocking(Dispatchers.IO) {
            withTimeoutOrNull(9_000L) {
                try {
                    val prefsRepo = ReminderPreferencesRepository(applicationContext)
                    prefsRepo.resetFcmTopicCacheOnTokenChange(cleanToken)
                    val prefs = prefsRepo.getPreferencesOnce()
                    val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: prefs.activeUserId.takeIf { it.isNotBlank() }

                    if (uid.isNullOrBlank()) {
                        return@withTimeoutOrNull
                    }

                    val db = FirestoreProvider.getFirestore(applicationContext)
                    val saved = LabNotificationRepository(db, applicationContext).registerFcmToken(
                        userId = uid,
                        token = cleanToken,
                        subscribedTopics = emptySet()
                    )
                    if (!saved) {
                        prefsRepo.markFcmSyncPending("Gagal mendaftarkan token FCM baru")
                    }
                    ReminderSyncCoordinator.scheduleFcmTopicSync(applicationContext)
                } catch (e: Exception) {
                    Log.w(TAG, "Gagal memproses onNewToken: ${e.message}")
                    ReminderSyncCoordinator.scheduleFcmTopicSync(applicationContext)
                }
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
            withTimeoutOrNull(9_000L) {
                try {
                    val prefsRepo = ReminderPreferencesRepository(applicationContext)
                    val prefs = prefsRepo.getPreferencesOnce()
                    val currentUid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
                        ?.takeIf { it.isNotBlank() }
                        ?: prefs.activeUserId.takeIf { it.isNotBlank() }
                        .orEmpty()
                    if (currentUid.isBlank()) return@withTimeoutOrNull

                    val rawAction = data["action"].orEmpty().ifBlank { LabNotification.ACTION_UPDATE }
                    val isTestPush = data["isTest"].equals("true", ignoreCase = true) ||
                        rawAction.equals("TEST_PUSH", ignoreCase = true)

                    val actorId = data["actorId"].orEmpty().trim()
                    if (!isTestPush && actorId.isNotBlank() && actorId == currentUid) {
                        return@withTimeoutOrNull
                    }

                    val notifId = data["notifId"].orEmpty().trim()
                    var fetchedDoc: LabNotification? = null
                    if (!isTestPush && notifId.isNotBlank() && data["summary"].isNullOrBlank()) {
                        fetchedDoc = withTimeoutOrNull(3_500L) {
                            runCatching {
                                val db = FirestoreProvider.getFirestore(applicationContext)
                                db.collection("lab_notifications")
                                    .document(notifId)
                                    .get(Source.SERVER)
                                    .await()
                                    .toObject(LabNotification::class.java)
                            }.getOrNull()
                        }
                    }

                    val effectiveAction = fetchedDoc?.action?.ifBlank { rawAction } ?: rawAction
                    val audienceRole = fetchedDoc?.audienceRole?.ifBlank { null }
                        ?: data["audienceRole"].orEmpty().trim()
                    val lang = AppPreferencesRepository.getCachedLanguageStatic(applicationContext)
                    val actionLabel = audienceBadgeLabelFromCode(audienceRole, lang)
                        ?: data["actionLabel"].orEmpty().ifBlank {
                            when (effectiveAction.uppercase()) {
                                "TEST_PUSH" -> "Uji FCM"
                                LabNotification.ACTION_CREATE -> "Tambah"
                                LabNotification.ACTION_DELETE -> "Hapus"
                                else -> "Ubah"
                            }
                        }
                    val entityType = fetchedDoc?.entityType?.ifBlank { null } ?: data["entityType"].orEmpty()
                    val entityLabel = data["entityLabel"].orEmpty().ifBlank {
                        when {
                            isTestPush -> "Koneksi Vercel -> FCM"
                            else -> LabNotification(entityType = entityType).entityLabel
                        }
                    }
                    val actorName = fetchedDoc?.actorName?.ifBlank { null }
                        ?: data["actorName"].orEmpty().ifBlank { "Pengelola Lab" }
                    val actorRoleLabel = data["actorRoleLabel"].orEmpty().ifBlank {
                        UserRole.fromCode(fetchedDoc?.actorRole?.ifBlank { null } ?: data["actorRole"].orEmpty()).shortName
                    }
                    val labLabel = fetchedDoc?.labName?.ifBlank { null }
                        ?: fetchedDoc?.labId?.ifBlank { null }
                        ?: data["labName"].orEmpty().ifBlank { data["labId"].orEmpty() }.ifBlank { "Lab" }
                    val summary = fetchedDoc?.summary?.ifBlank { null }
                        ?: data["summary"].orEmpty()
                            .ifBlank { notifBody }
                            .ifBlank { notifTitle }
                            .ifBlank { "$actionLabel $entityLabel" }

                    val dedupeKey = notifId.ifBlank {
                        "fcm_${actorId}_${data["labId"].orEmpty()}_${effectiveAction}_${summary.hashCode()}"
                    }

                    val categoryAllowed = when (entityType.uppercase()) {
                        "DAMAGE_REPORT" -> prefs.damageReportReminderEnabled
                        "CONSUMABLE", "CONSUMABLE_TX" -> prefs.consumableStockReminderEnabled
                        "EQUIPMENT_LOAN" -> prefs.loanReminderEnabled
                        "LAB_BOOKING" -> prefs.kbmReminderEnabled
                        "MAINTENANCE_TASK" -> prefs.maintenanceReminderEnabled
                        "PROCUREMENT_REQUEST" -> true
                        else -> true
                    }
                    val isCriticalSecurityAlert = entityType.uppercase().contains("SECURITY") ||
                        effectiveAction.uppercase() in setOf("BAN", "REVOKE", "SECURITY_ALERT")
                    val cachedOpPolicy = SystemPoliciesRepository.getCachedOperationalPolicyStatic(applicationContext)
                    val cachedInfo = SystemConfigRepository.getCachedGeneralInfoStatic(applicationContext)
                    val blockedByQuiet = QuietHoursPolicy.shouldSuppressNotification(
                        preferences = prefs,
                        holidays = cachedOpPolicy.holidays,
                        isCriticalSecurityAlert = isCriticalSecurityAlert,
                        timeZoneId = cachedInfo.timeZoneId,
                        operationalPolicy = cachedOpPolicy
                    )

                    if (!isTestPush && blockedByQuiet) {
                        Log.i(TAG, "Push notifikasi '$entityLabel' ditekan oleh Jam Tenang/Libur.")
                        prefsRepo.recordQuietHoursSuppression("$entityLabel: $summary")
                    }

                    val shouldDispatch = if (isTestPush) {
                        true
                    } else {
                        prefs.remindersEnabled &&
                            prefs.teamActivityEnabled &&
                            categoryAllowed &&
                            !blockedByQuiet &&
                            dedupeKey !in prefs.dispatchedNotificationKeys &&
                            (notifId.isBlank() || notifId !in prefs.readNotificationIds)
                    }

                    if (shouldDispatch) {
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
                            entityType = entityType,
                            bypassPreferencesGate = isTestPush
                        )
                        if (posted && !isTestPush) {
                            prefsRepo.markNotificationDispatched(dedupeKey)
                        }
                    }

                    // Trigger background reminder sync only for reminder-relevant entity types
                    if (shouldTriggerReminderSync(entityType, isTestPush)) {
                        ReminderSyncCoordinator.runImmediateCheck(
                            context = applicationContext,
                            fromFcmSync = true,
                            expedited = true
                        )
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Gagal memproses pesan FCM: ${e.message}")
                }
            }
        }
    }

    companion object {
        private const val TAG = "SimlabFcmService"
        internal val REMINDER_TYPES = setOf(
            "LAB_BOOKING",
            "EQUIPMENT_LOAN",
            "MAINTENANCE_TASK",
            "KBM_EXCLUSION"
        )

        internal fun shouldTriggerReminderSync(entityType: String, isTestPush: Boolean): Boolean =
            !isTestPush && entityType.trim().uppercase() in REMINDER_TYPES
    }
}
