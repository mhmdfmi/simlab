package com.example.worker

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.application.ReminderSyncCoordinator
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.repository.notification.ReminderPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotificationPrivacyAndWorkerTest {

    @Test
    fun `notification uses VISIBILITY_PRIVATE and masks sensitive details in publicVersion`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ReminderPreferences(soundEnabled = true, vibrationEnabled = true)

        val notification = LabReminderNotificationDispatcher.buildNotificationPairForTest(
            context = context,
            channelId = LabReminderNotificationDispatcher.channelIdForTeam(prefs.channelVersion),
            notificationId = 2026,
            title = "[Ubah] Peminjaman • Lab TIK",
            body = "Budi Santoso (Staf Lab): Pinjaman alat Mikrotik atas nama Siswa Ahmad",
            publicTitle = "Aktivitas Baru SIMLAB TKJ",
            publicBody = "Ada pembaruan Peminjaman pada laboratorium terkait. Buka kunci untuk detail.",
            preferences = prefs,
            entityType = "EQUIPMENT_LOAN",
            notifDocId = "notif_abc_123",
            groupKey = LabReminderNotificationDispatcher.GROUP_TEAM_ACTIVITY
        )

        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertEquals(LabReminderNotificationDispatcher.GROUP_TEAM_ACTIVITY, notification.group)
        assertNotNull("publicVersion must be attached for lock-screen privacy", notification.publicVersion)
        assertEquals(Notification.VISIBILITY_PUBLIC, notification.publicVersion.visibility)

        val publicTitle = notification.publicVersion.extras.getString(Notification.EXTRA_TITLE).orEmpty()
        val publicText = notification.publicVersion.extras.getString(Notification.EXTRA_TEXT).orEmpty()
        assertFalse("Lock-screen text must not leak actor name", publicText.contains("Budi Santoso"))
        assertFalse("Lock-screen text must not leak borrower name", publicText.contains("Siswa Ahmad"))
        assertEquals("Aktivitas Baru SIMLAB TKJ", publicTitle)
    }

    @Test
    fun `shouldTriggerReminderSync only allows non-test reminder entity types`() {
        assertTrue(SimlabFirebaseMessagingService.shouldTriggerReminderSync("LAB_BOOKING", isTestPush = false))
        assertTrue(SimlabFirebaseMessagingService.shouldTriggerReminderSync("equipment_loan", isTestPush = false))
        assertTrue(SimlabFirebaseMessagingService.shouldTriggerReminderSync(" MAINTENANCE_TASK ", isTestPush = false))
        assertTrue(SimlabFirebaseMessagingService.shouldTriggerReminderSync("KBM_EXCLUSION", isTestPush = false))

        assertFalse(SimlabFirebaseMessagingService.shouldTriggerReminderSync("LAB_BOOKING", isTestPush = true))
        assertFalse(SimlabFirebaseMessagingService.shouldTriggerReminderSync("DAMAGE_REPORT", isTestPush = false))
        assertFalse(SimlabFirebaseMessagingService.shouldTriggerReminderSync("DOCUMENT", isTestPush = false))
        assertFalse(SimlabFirebaseMessagingService.shouldTriggerReminderSync("CONSUMABLE_TX", isTestPush = false))
        assertFalse(SimlabFirebaseMessagingService.shouldTriggerReminderSync("", isTestPush = false))
    }

    @Test
    fun `worker active status filters match enum codes and respect Firestore disjunction limit`() {
        assertEquals(
            listOf(
                LoanStatus.BORROWED.code,
                LoanStatus.OVERDUE.code,
                LoanStatus.PARTIALLY_RETURNED.code
            ),
            LabReminderWorker.ACTIVE_LOAN_STATUSES
        )
        assertEquals(
            listOf(BookingStatus.PENDING.code, BookingStatus.APPROVED.code),
            LabReminderWorker.ACTIVE_BOOKING_STATUSES
        )
        assertEquals(
            listOf(MaintenanceStatus.SCHEDULED.code, MaintenanceStatus.OVERDUE.code),
            LabReminderWorker.OPEN_MAINTENANCE_STATUSES
        )

        val chunkSize = LabReminderWorker.LAB_QUERY_CHUNK_SIZE
        assertTrue(chunkSize * LabReminderWorker.ACTIVE_LOAN_STATUSES.size <= 30)
        assertTrue(chunkSize * LabReminderWorker.ACTIVE_BOOKING_STATUSES.size <= 30)
        assertTrue(chunkSize * LabReminderWorker.OPEN_MAINTENANCE_STATUSES.size <= 30)
        assertEquals(25L, LabReminderWorker.TEAM_NOTIF_FETCH_LIMIT)
        assertEquals(3L, ReminderSyncCoordinator.REMINDER_PERIODIC_INTERVAL_HOURS)
    }
}
