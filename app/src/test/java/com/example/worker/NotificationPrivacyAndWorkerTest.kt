package com.example.worker

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.repository.notification.ReminderPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
}
