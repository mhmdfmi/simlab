package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabNotification
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.access.UserProfile
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.domain.shared.HistoryDeduplicator
import com.example.domain.booking.LabReminderEvaluator
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.booking.QuietHoursPolicy
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.tasks.await

private data class ScopedFetchResult<T>(
    val items: List<T>,
    val hadError: Boolean
)

private data class ReminderFetchBundle(
    val loans: ScopedFetchResult<EquipmentLoan>,
    val bookings: ScopedFetchResult<LabBooking>,
    val maintenance: ScopedFetchResult<MaintenanceTask>,
    val exclusions: List<KbmExclusion>,
    val notifications: List<LabNotification>
)

class LabReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = ReminderPreferencesRepository(applicationContext)
        prefsRepo.pruneExpiredReadState()
        val prefs = prefsRepo.getPreferencesOnce()
        val uid = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: prefs.activeUserId.takeIf { it.isNotBlank() }
            ?: return Result.success()

        val fromFcmSync = inputData.getBoolean(KEY_FROM_FCM_SYNC, false)

        if (!prefs.remindersEnabled && !fromFcmSync) {
            ReminderSyncCoordinator.scheduleWindowWakeup(applicationContext, false, null)
            return Result.success()
        }

        return try {
            val db = FirestoreProvider.getFirestore(applicationContext)
            val source = if (fromFcmSync) Source.SERVER else Source.DEFAULT
            val sysConfigRepo = SystemConfigRepository(db)
            val sysPoliciesRepo = SystemPoliciesRepository(db)
            val cachedGeneralInfo = SystemConfigRepository.getCachedGeneralInfoStatic(applicationContext)
            val opPolicy = runCatching { sysPoliciesRepo.getOperationalPolicyOnce(applicationContext) }
                .getOrElse { SystemPoliciesRepository.getCachedOperationalPolicyStatic(applicationContext) }

            val (userSnap, labsSnap, schoolHours) = coroutineScope {
                val userDeferred = async {
                    runCatching {
                        db.collection("users").document(uid).get(source).await()
                    }.getOrElse { serverErr ->
                        if (fromFcmSync) db.collection("users").document(uid).get().await() else throw serverErr
                    }
                }
                val labsDeferred = async {
                    runCatching {
                        db.collection("labs").get(source).await()
                    }.getOrElse { serverErr ->
                        if (fromFcmSync) db.collection("labs").get().await() else throw serverErr
                    }
                }
                val hoursDeferred = async {
                    sysConfigRepo.getSchoolOperationalHoursOnce()
                }
                val pushRefreshDeferred = if (fromFcmSync) {
                    async { runCatching { sysConfigRepo.refreshPushDispatcherConfigFromServer(applicationContext) } }
                } else {
                    null
                }
                val u = userDeferred.await()
                val l = labsDeferred.await()
                val h = hoursDeferred.await()
                pushRefreshDeferred?.await()
                Triple(u, l, h)
            }

            val userProfile = userSnap.toObject(UserProfile::class.java)?.copy(id = userSnap.id)
                ?: return Result.success()
            if (userProfile.banned) return Result.success()

            val labs = labsSnap.documents.mapNotNull { doc ->
                doc.toObject(Lab::class.java)?.copy(id = doc.id)
            }
            val allowedLabCodes = MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
            val majorIds = if (userProfile.isPermanentCreatorWeb) {
                null
            } else {
                buildSet<String> {
                    add(userProfile.assignedMajorId.trim().uppercase())
                    MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
                        .forEach { add(it.effectiveMajorId().trim().uppercase()) }
                    remove("")
                    remove(Lab.SHARED_MAJOR_ID)
                }
            }

            val fetchBundle = coroutineScope {
                val loansDeferred = async { fetchScopedLoans(db, allowedLabCodes, source) }
                val bookingsDeferred = async { fetchScopedBookings(db, allowedLabCodes, source) }
                val maintDeferred = async { fetchScopedMaintenanceTasks(db, allowedLabCodes, source) }
                val exclusionsDeferred = async {
                    KbmExclusionRepository(db).getExclusionsOnce(
                        allowedLabIds = allowedLabCodes,
                        allowedMajorIds = majorIds
                    )
                }
                val teamNotifsDeferred = if (fromFcmSync) {
                    async { fetchLatestTeamNotifications(db, userProfile, labs) }
                } else {
                    null
                }
                ReminderFetchBundle(
                    loans = loansDeferred.await(),
                    bookings = bookingsDeferred.await(),
                    maintenance = maintDeferred.await(),
                    exclusions = exclusionsDeferred.await(),
                    notifications = teamNotifsDeferred?.await().orEmpty()
                )
            }
            val typedLoans = fetchBundle.loans
            val typedBookings = fetchBundle.bookings
            val typedMaintenance = fetchBundle.maintenance
            val kbmExclusions = fetchBundle.exclusions
            val typedTeamNotifs = fetchBundle.notifications

            val suppressStandardNotifications = QuietHoursPolicy.shouldSuppressNotification(
                preferences = prefs,
                holidays = opPolicy.holidays,
                isCriticalSecurityAlert = false,
                timeZoneId = cachedGeneralInfo.timeZoneId,
                operationalPolicy = opPolicy
            )

            if (fromFcmSync && typedTeamNotifs.isNotEmpty() && prefs.remindersEnabled && prefs.teamActivityEnabled) {
                val nowMs = System.currentTimeMillis()
                val cutoffMs = maxOf(nowMs - TEAM_NOTIF_MAX_AGE_MS, prefs.markAllReadBeforeMs)
                val pendingNotifs = typedTeamNotifs
                    .filter { notif ->
                        val createdMs = notif.createdAt?.toDate()?.time ?: nowMs
                        val categoryAllowed = when (notif.entityType.uppercase()) {
                            "DAMAGE_REPORT" -> prefs.damageReportReminderEnabled
                            "CONSUMABLE", "CONSUMABLE_TX" -> prefs.consumableStockReminderEnabled
                            else -> true
                        }
                        categoryAllowed &&
                            notif.id.isNotBlank() &&
                            notif.actorId != uid &&
                            createdMs > cutoffMs &&
                            notif.id !in prefs.dispatchedNotificationKeys &&
                            !notif.isReadForUser(
                                userId = uid,
                                localReadTimestamps = prefs.readNotificationTimestamps,
                                localReadIds = prefs.readNotificationIds,
                                markAllReadBeforeMs = prefs.markAllReadBeforeMs
                            )
                    }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
                    .take(5)

                pendingNotifs.forEach { notif ->
                    val isSecurityCritical = notif.entityType.uppercase().contains("SECURITY") ||
                        notif.action.uppercase() in setOf("BAN", "REVOKE", "SECURITY_ALERT")
                    val blockedByQuiet = suppressStandardNotifications &&
                        !(isSecurityCritical && prefs.bypassQuietForSecurityAlerts)
                    if (!blockedByQuiet) {
                        val posted = LabReminderNotificationDispatcher.dispatchTeamActivityNotification(
                            context = applicationContext,
                            notification = notif,
                            preferences = prefs
                        )
                        if (posted) {
                            prefsRepo.markNotificationDispatched(notif.id)
                        }
                    }
                }
            }

            if (typedLoans.hadError || typedBookings.hadError) {
                Log.w(TAG, "Terjadi kegagalan parsial saat sinkronisasi data background; memicu retry tanpa menghapus alarm.")
                return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }

            if (!prefs.remindersEnabled) {
                ReminderSyncCoordinator.scheduleWindowWakeup(applicationContext, false, null)
                com.example.data.repository.shared.CloudSyncMonitor.reportBackgroundSyncSucceeded(applicationContext)
                return Result.success()
            }

            val summary = LabReminderEvaluator.evaluate(
                user = userProfile,
                labs = labs,
                loans = typedLoans.items,
                bookings = typedBookings.items,
                schoolHours = schoolHours,
                preferences = prefs,
                maintenanceTasks = typedMaintenance.items,
                kbmExclusions = kbmExclusions,
                operationalPolicy = opPolicy
            )
            val nextDelayMs = LabReminderEvaluator.nextTriggerDelayMillis(
                user = userProfile,
                labs = labs,
                loans = typedLoans.items,
                bookings = typedBookings.items,
                schoolHours = schoolHours,
                preferences = prefs,
                maintenanceTasks = typedMaintenance.items,
                kbmExclusions = kbmExclusions,
                operationalPolicy = opPolicy
            )
            ReminderSyncCoordinator.scheduleWindowWakeup(
                context = applicationContext,
                enabled = prefs.remindersEnabled,
                delayMillis = nextDelayMs
            )

            if (summary.hasAnyAlert && !suppressStandardNotifications) {
                val newlySent = LabReminderNotificationDispatcher.dispatchSummaryNotifications(
                    context = applicationContext,
                    summary = summary,
                    sentKeys = prefs.sentReminderKeys,
                    preferences = prefs
                )
                prefsRepo.markRemindersSent(newlySent)
            }
            com.example.data.repository.shared.CloudSyncMonitor.reportBackgroundSyncSucceeded(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Sinkronisasi/evaluasi pengingat gagal sementara (${e.message})")
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private suspend fun fetchLatestTeamNotifications(
        db: FirebaseFirestore,
        userProfile: UserProfile,
        labs: List<Lab>
    ): List<LabNotification> {
        val notifCollection = db.collection("lab_notifications")
        if (userProfile.isPermanentCreatorWeb) {
            return runCatching {
                notifCollection
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(TEAM_NOTIF_FETCH_LIMIT)
                    .get(Source.SERVER)
                    .await()
                    .toObjects(LabNotification::class.java)
            }.getOrDefault(emptyList())
        }
        val queryKeys = LabNotification.buildUserFirestoreTargetKeys(userProfile, labs)
        if (queryKeys.isEmpty()) return emptyList()
        return coroutineScope {
            queryKeys.chunked(LAB_QUERY_CHUNK_SIZE).map { chunk ->
                async {
                    runCatching {
                        notifCollection
                            .whereArrayContainsAny("targetKeys", chunk)
                            .orderBy("createdAt", Query.Direction.DESCENDING)
                            .limit(TEAM_NOTIF_FETCH_LIMIT)
                            .get(Source.SERVER)
                            .await()
                            .toObjects(LabNotification::class.java)
                    }.getOrDefault(emptyList())
                }
            }.awaitAll().flatten().distinctBy { it.id }
        }
    }

    private suspend fun fetchScopedLoans(
        db: FirebaseFirestore,
        allowedLabCodes: List<String>?,
        preferredSource: Source
    ): ScopedFetchResult<EquipmentLoan> {
        val collection = db.collection("equipment_loans")
        if (allowedLabCodes == null) {
            return runCatching {
                collection
                    .whereIn("status", ACTIVE_LOAN_STATUSES)
                    .get(preferredSource)
                    .await()
                    .toObjects(EquipmentLoan::class.java)
            }.fold(
                onSuccess = { ScopedFetchResult(it, hadError = false) },
                onFailure = { ScopedFetchResult(emptyList(), hadError = true) }
            )
        }
        val validLabs = sanitizeLabCodes(allowedLabCodes)
        if (validLabs.isEmpty()) return ScopedFetchResult(emptyList(), hadError = false)

        val collected = mutableListOf<EquipmentLoan>()
        var hadError = false
        for (chunk in validLabs.chunked(LAB_QUERY_CHUNK_SIZE)) {
            val snap = runCatching {
                val query = if (chunk.size == 1) {
                    collection.whereEqualTo("labId", chunk.first())
                } else {
                    collection.whereIn("labId", chunk)
                }
                query.whereIn("status", ACTIVE_LOAN_STATUSES)
                    .get(preferredSource)
                    .await()
            }.getOrNull()
            if (snap == null) {
                hadError = true
            } else {
                collected.addAll(snap.toObjects(EquipmentLoan::class.java))
            }
        }
        return ScopedFetchResult(
            items = HistoryDeduplicator.deduplicateAndSortLoans(collected),
            hadError = hadError
        )
    }

    private suspend fun fetchScopedBookings(
        db: FirebaseFirestore,
        allowedLabCodes: List<String>?,
        preferredSource: Source
    ): ScopedFetchResult<LabBooking> {
        val collection = db.collection("lab_bookings")
        if (allowedLabCodes == null) {
            return runCatching {
                collection
                    .whereIn("status", ACTIVE_BOOKING_STATUSES)
                    .get(preferredSource)
                    .await()
                    .toObjects(LabBooking::class.java)
            }.fold(
                onSuccess = { ScopedFetchResult(it, hadError = false) },
                onFailure = { ScopedFetchResult(emptyList(), hadError = true) }
            )
        }

        val collected = mutableListOf<LabBooking>()
        var hadError = false
        for (chunk in sanitizeLabCodes(allowedLabCodes).chunked(LAB_QUERY_CHUNK_SIZE)) {
            val snap = runCatching {
                val query = if (chunk.size == 1) {
                    collection.whereEqualTo("labId", chunk.first())
                } else {
                    collection.whereIn("labId", chunk)
                }
                query.whereIn("status", ACTIVE_BOOKING_STATUSES)
                    .get(preferredSource)
                    .await()
            }.getOrNull()
            if (snap == null) {
                hadError = true
            } else {
                collected.addAll(snap.toObjects(LabBooking::class.java))
            }
        }

        val sharedSnap = runCatching {
            collection
                .whereEqualTo("scopeType", LabBooking.SCOPE_SHARED_GLOBAL)
                .whereIn("status", ACTIVE_BOOKING_STATUSES)
                .get(preferredSource)
                .await()
        }.getOrNull()
        if (sharedSnap == null) {
            hadError = true
        } else {
            collected.addAll(sharedSnap.toObjects(LabBooking::class.java))
        }

        return ScopedFetchResult(
            items = HistoryDeduplicator.deduplicateAndSortBookings(collected),
            hadError = hadError
        )
    }

    private suspend fun fetchScopedMaintenanceTasks(
        db: FirebaseFirestore,
        allowedLabCodes: List<String>?,
        preferredSource: Source
    ): ScopedFetchResult<MaintenanceTask> {
        val collection = db.collection("maintenance_tasks")
        if (allowedLabCodes == null) {
            return runCatching {
                collection
                    .whereIn("status", OPEN_MAINTENANCE_STATUSES)
                    .get(preferredSource)
                    .await()
                    .toObjects(MaintenanceTask::class.java)
            }.fold(
                onSuccess = { ScopedFetchResult(it, hadError = false) },
                onFailure = { ScopedFetchResult(emptyList(), hadError = true) }
            )
        }
        val validLabs = sanitizeLabCodes(allowedLabCodes)
        if (validLabs.isEmpty()) return ScopedFetchResult(emptyList(), hadError = false)

        val collected = mutableListOf<MaintenanceTask>()
        var hadError = false
        for (chunk in validLabs.chunked(LAB_QUERY_CHUNK_SIZE)) {
            val snap = runCatching {
                val query = if (chunk.size == 1) {
                    collection.whereEqualTo("labId", chunk.first())
                } else {
                    collection.whereIn("labId", chunk)
                }
                query.whereIn("status", OPEN_MAINTENANCE_STATUSES)
                    .get(preferredSource)
                    .await()
            }.getOrNull()
            if (snap == null) {
                hadError = true
            } else {
                collected.addAll(snap.toObjects(MaintenanceTask::class.java))
            }
        }
        return ScopedFetchResult(
            items = collected.distinctBy { it.id },
            hadError = hadError
        )
    }

    private fun sanitizeLabCodes(allowedLabCodes: List<String>): List<String> =
        allowedLabCodes
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() && it != "ALL" }
            .distinct()

    companion object {
        private const val TAG = "LabReminderWorker"
        private const val MAX_RETRY_ATTEMPTS = 4
        private const val TEAM_NOTIF_MAX_AGE_MS = 24L * 60L * 60L * 1000L
        internal const val LAB_QUERY_CHUNK_SIZE = 10
        internal const val TEAM_NOTIF_FETCH_LIMIT = 25L
        internal val ACTIVE_LOAN_STATUSES = listOf("BORROWED", "OVERDUE", "PARTIALLY_RETURNED")
        internal val ACTIVE_BOOKING_STATUSES = listOf("PENDING", "APPROVED")
        internal val OPEN_MAINTENANCE_STATUSES = listOf("SCHEDULED", "OVERDUE")
        const val KEY_FROM_FCM_SYNC = "from_fcm_sync"
        const val CHANNEL_LOAN_DUE = LabReminderNotificationDispatcher.CHANNEL_LOAN_DUE
        const val CHANNEL_KBM_UPCOMING = LabReminderNotificationDispatcher.CHANNEL_KBM_UPCOMING
    }
}
