package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.LabNotification
import com.example.data.model.UserProfile
import com.example.data.repository.FirestoreProvider
import com.example.data.repository.ReminderPreferencesRepository
import com.example.data.repository.SystemConfigRepository
import com.example.domain.HistoryDeduplicator
import com.example.domain.LabReminderEvaluator
import com.example.domain.MultiMajorScopePolicy
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

private data class ScopedFetchResult<T>(
    val items: List<T>,
    val hadError: Boolean
)

class LabReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefsRepo = ReminderPreferencesRepository(applicationContext)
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

            val userSnap = runCatching {
                db.collection("users").document(uid).get(source).await()
            }.getOrElse { serverErr ->
                if (fromFcmSync) {
                    db.collection("users").document(uid).get().await()
                } else {
                    throw serverErr
                }
            }
            val userProfile = userSnap.toObject(UserProfile::class.java)?.copy(id = userSnap.id)
                ?: return Result.success()
            if (userProfile.banned) return Result.success()

            val labsSnap = runCatching {
                db.collection("labs").get(source).await()
            }.getOrElse { serverErr ->
                if (fromFcmSync) db.collection("labs").get().await() else throw serverErr
            }
            val labs = labsSnap.documents.mapNotNull { doc ->
                doc.toObject(Lab::class.java)?.copy(id = doc.id)
            }
            val allowedLabCodes = MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)

            val loansResult = fetchScopedLoans(db, allowedLabCodes, source)
            val bookingsResult = fetchScopedBookings(db, allowedLabCodes, source)

            if (fromFcmSync) {
                warmTeamNotificationsCache(db, userProfile, labs)
            }

            if (loansResult.hadError || bookingsResult.hadError) {
                Log.w(TAG, "Terjadi kegagalan parsial saat sinkronisasi data background; memicu retry tanpa menghapus alarm.")
                return if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }

            if (!prefs.remindersEnabled) {
                ReminderSyncCoordinator.scheduleWindowWakeup(applicationContext, false, null)
                return Result.success()
            }

            val schoolHours = SystemConfigRepository(db).getSchoolOperationalHoursOnce()
            val summary = LabReminderEvaluator.evaluate(
                user = userProfile,
                labs = labs,
                loans = loansResult.items,
                bookings = bookingsResult.items,
                schoolHours = schoolHours,
                preferences = prefs
            )
            val nextDelayMs = LabReminderEvaluator.nextTriggerDelayMillis(
                user = userProfile,
                labs = labs,
                loans = loansResult.items,
                bookings = bookingsResult.items,
                schoolHours = schoolHours,
                preferences = prefs
            )
            ReminderSyncCoordinator.scheduleWindowWakeup(
                context = applicationContext,
                enabled = prefs.remindersEnabled,
                delayMillis = nextDelayMs
            )

            if (summary.hasAnyAlert) {
                val newlySent = LabReminderNotificationDispatcher.dispatchSummaryNotifications(
                    context = applicationContext,
                    summary = summary,
                    sentKeys = prefs.sentReminderKeys,
                    preferences = prefs
                )
                prefsRepo.markRemindersSent(newlySent)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Sinkronisasi/evaluasi pengingat gagal sementara (${e.message})")
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private suspend fun warmTeamNotificationsCache(
        db: FirebaseFirestore,
        userProfile: UserProfile,
        labs: List<Lab>
    ) {
        val notifCollection = db.collection("lab_notifications")
        if (userProfile.isPermanentCreatorWeb) {
            runCatching {
                notifCollection
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(25)
                    .get(Source.SERVER)
                    .await()
            }
            return
        }
        val queryKeys = LabNotification.buildUserFirestoreTargetKeys(userProfile, labs)
        queryKeys.chunked(10).forEach { chunk ->
            runCatching {
                notifCollection
                    .whereArrayContainsAny("targetKeys", chunk)
                    .get(Source.SERVER)
                    .await()
            }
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
                collection.get(preferredSource).await().toObjects(EquipmentLoan::class.java)
            }.fold(
                onSuccess = { ScopedFetchResult(it, hadError = false) },
                onFailure = { ScopedFetchResult(emptyList(), hadError = true) }
            )
        }
        if (allowedLabCodes.isEmpty()) return ScopedFetchResult(emptyList(), hadError = false)

        val collected = mutableListOf<EquipmentLoan>()
        var hadError = false
        for (chunk in allowedLabCodes.chunked(10)) {
            val snap = runCatching {
                val query = if (chunk.size == 1) {
                    collection.whereEqualTo("labId", chunk.first())
                } else {
                    collection.whereIn("labId", chunk)
                }
                query.get(preferredSource).await()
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
                collection.get(preferredSource).await().toObjects(LabBooking::class.java)
            }.fold(
                onSuccess = { ScopedFetchResult(it, hadError = false) },
                onFailure = { ScopedFetchResult(emptyList(), hadError = true) }
            )
        }

        val collected = mutableListOf<LabBooking>()
        var hadError = false
        for (chunk in allowedLabCodes.filter { it.isNotBlank() && it != "ALL" }.distinct().chunked(10)) {
            val snap = runCatching {
                val query = if (chunk.size == 1) {
                    collection.whereEqualTo("labId", chunk.first())
                } else {
                    collection.whereIn("labId", chunk)
                }
                query.get(preferredSource).await()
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

    companion object {
        private const val TAG = "LabReminderWorker"
        private const val MAX_RETRY_ATTEMPTS = 4
        const val KEY_FROM_FCM_SYNC = "from_fcm_sync"
        const val CHANNEL_LOAN_DUE = LabReminderNotificationDispatcher.CHANNEL_LOAN_DUE
        const val CHANNEL_KBM_UPCOMING = LabReminderNotificationDispatcher.CHANNEL_KBM_UPCOMING
    }
}
