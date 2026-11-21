package com.example.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LabBooking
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
import kotlinx.coroutines.tasks.await

class LabReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success()
        val prefsRepo = ReminderPreferencesRepository(applicationContext)
        val prefs = prefsRepo.getPreferencesOnce()
        if (!prefs.remindersEnabled) {
            ReminderSyncCoordinator.scheduleWindowWakeup(applicationContext, false, null)
            return Result.success()
        }

        return try {
            val db = FirestoreProvider.getFirestore(applicationContext)
            val userSnap = db.collection("users").document(uid).get().await()
            val userProfile = userSnap.toObject(UserProfile::class.java)?.copy(id = userSnap.id)
                ?: return Result.success()
            if (userProfile.banned) return Result.success()

            val labs = db.collection("labs").get().await()
                .documents.mapNotNull { doc -> doc.toObject(Lab::class.java)?.copy(id = doc.id) }
            val allowedLabCodes = MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)

            val loans = fetchScopedLoans(db, allowedLabCodes)
            val bookings = fetchScopedBookings(db, userProfile, allowedLabCodes)
            val schoolHours = SystemConfigRepository(db).getSchoolOperationalHoursOnce()

            val summary = LabReminderEvaluator.evaluate(
                user = userProfile,
                labs = labs,
                loans = loans,
                bookings = bookings,
                schoolHours = schoolHours,
                preferences = prefs
            )
            val nextDelayMs = LabReminderEvaluator.nextTriggerDelayMillis(
                user = userProfile,
                labs = labs,
                loans = loans,
                bookings = bookings,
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
                    sentKeys = prefs.sentReminderKeys
                )
                prefsRepo.markRemindersSent(newlySent)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w("LabReminderWorker", "Evaluasi pengingat dilewati: ${e.message}")
            Result.success()
        }
    }

    private suspend fun fetchScopedLoans(
        db: FirebaseFirestore,
        allowedLabCodes: List<String>?
    ): List<EquipmentLoan> {
        val collection = db.collection("equipment_loans")
        if (allowedLabCodes == null) {
            return runCatching {
                collection.get().await().toObjects(EquipmentLoan::class.java)
            }.getOrDefault(emptyList())
        }
        if (allowedLabCodes.isEmpty()) return emptyList()

        val collected = mutableListOf<EquipmentLoan>()
        for (chunk in allowedLabCodes.chunked(10)) {
            val snap = runCatching {
                if (chunk.size == 1) {
                    collection.whereEqualTo("labId", chunk.first()).get().await()
                } else {
                    collection.whereIn("labId", chunk).get().await()
                }
            }.getOrNull() ?: continue
            collected.addAll(snap.toObjects(EquipmentLoan::class.java))
        }
        return HistoryDeduplicator.deduplicateAndSortLoans(collected)
    }

    private suspend fun fetchScopedBookings(
        db: FirebaseFirestore,
        userProfile: UserProfile,
        allowedLabCodes: List<String>?
    ): List<LabBooking> {
        val collection = db.collection("lab_bookings")
        if (allowedLabCodes == null) {
            return runCatching {
                collection.get().await().toObjects(LabBooking::class.java)
            }.getOrDefault(emptyList())
        }

        val collected = mutableListOf<LabBooking>()
        for (chunk in allowedLabCodes.filter { it.isNotBlank() && it != "ALL" }.distinct().chunked(10)) {
            val snap = runCatching {
                if (chunk.size == 1) {
                    collection.whereEqualTo("labId", chunk.first()).get().await()
                } else {
                    collection.whereIn("labId", chunk).get().await()
                }
            }.getOrNull() ?: continue
            collected.addAll(snap.toObjects(LabBooking::class.java))
        }

        runCatching {
            collection
                .whereEqualTo("labId", "ALL")
                .whereEqualTo("scopeType", LabBooking.SCOPE_SHARED_GLOBAL)
                .get()
                .await()
        }.getOrNull()?.let { collected.addAll(it.toObjects(LabBooking::class.java)) }

        val cleanMajor = userProfile.assignedMajorId.trim()
        if (cleanMajor.isNotBlank()) {
            runCatching {
                collection
                    .whereEqualTo("labId", "ALL")
                    .whereEqualTo("majorId", cleanMajor)
                    .get()
                    .await()
            }.getOrNull()?.let { collected.addAll(it.toObjects(LabBooking::class.java)) }
        }

        return HistoryDeduplicator.deduplicateAndSortBookings(collected)
    }

    companion object {
        const val CHANNEL_LOAN_DUE = LabReminderNotificationDispatcher.CHANNEL_LOAN_DUE
        const val CHANNEL_KBM_UPCOMING = LabReminderNotificationDispatcher.CHANNEL_KBM_UPCOMING
    }
}
