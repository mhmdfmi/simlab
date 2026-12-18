package com.example.data.repository

import com.example.data.model.documents.LabNotification
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.notification.ReminderPreferencesRepository

class NotificationRetentionTest {

    @Test
    fun labNotification_isExpiredAfterRead_respects24HourWindow() {
        val nowMs = 1_800_000_000_000L
        val under24h = nowMs - (23L * 60L * 60L * 1000L)
        val exact24h = nowMs - LabNotification.READ_RETENTION_MS
        val over24h = nowMs - (25L * 60L * 60L * 1000L)

        val remoteReadNotif = LabNotification(
            id = "notif-1",
            readBy = mapOf("user-1" to under24h)
        )
        assertTrue(remoteReadNotif.isReadForUser("user-1"))
        assertFalse(remoteReadNotif.isExpiredAfterRead("user-1", nowMs = nowMs))

        val expiredRemote = LabNotification(
            id = "notif-2",
            readBy = mapOf("user-1" to over24h)
        )
        assertTrue(expiredRemote.isExpiredAfterRead("user-1", nowMs = nowMs))

        val boundaryLocal = LabNotification(id = "notif-3")
        assertTrue(
            boundaryLocal.isExpiredAfterRead(
                userId = "user-1",
                localReadTimestamps = mapOf("notif-3" to exact24h),
                nowMs = nowMs
            )
        )
    }

    @Test
    fun labNotification_markAllReadBeforeMs_expiresAfter24Hours() {
        val nowMs = 1_800_000_000_000L
        val markAllAt = nowMs - (25L * 60L * 60L * 1000L)
        val notifCreatedBeforeMarkAll = LabNotification(
            id = "notif-old",
            createdAt = Timestamp(Date(markAllAt - 60_000L))
        )
        val notifCreatedAfterMarkAll = LabNotification(
            id = "notif-new",
            createdAt = Timestamp(Date(markAllAt + 60_000L))
        )

        assertTrue(
            notifCreatedBeforeMarkAll.isExpiredAfterRead(
                userId = "user-1",
                markAllReadBeforeMs = markAllAt,
                nowMs = nowMs
            )
        )
        assertFalse(
            notifCreatedAfterMarkAll.isExpiredAfterRead(
                userId = "user-1",
                markAllReadBeforeMs = markAllAt,
                nowMs = nowMs
            )
        )
    }

    @Test
    fun reminderPreferences_encodeDecodeAndPruneReadTimestamps() {
        val nowMs = 1_800_000_000_000L
        val rawMap = mapOf(
            "rem_recent" to (nowMs - 1_000L),
            "rem_expired" to (nowMs - ReminderPreferencesRepository.LOCAL_REMINDER_READ_HARD_PRUNE_MS - 5_000L),
            "notif_active" to (nowMs - 2L * 24L * 60L * 60L * 1000L),
            "notif_expired" to (nowMs - ReminderPreferencesRepository.LOCAL_TEAM_READ_HARD_PRUNE_MS - 5_000L)
        )

        val encoded = ReminderPreferencesRepository.encodeReadTimestamps(rawMap)
        val decoded = ReminderPreferencesRepository.decodeReadTimestamps(encoded)
        assertEquals(rawMap, decoded)

        val pruned = ReminderPreferencesRepository.pruneTimestampMap(decoded, nowMs = nowMs)
        assertTrue("rem_recent" in pruned)
        assertFalse("rem_expired" in pruned)
        assertTrue("notif_active" in pruned)
        assertFalse("notif_expired" in pruned)

        val prefs = ReminderPreferences(readNotificationTimestamps = rawMap)
        assertTrue(prefs.isLocalAlertRead("rem_recent"))
        assertFalse(prefs.isLocalAlertExpiredRead("rem_recent", nowMs = nowMs))
        assertTrue(prefs.isLocalAlertExpiredRead("rem_expired", nowMs = nowMs))
    }
}
