package com.example.data.repository.notification

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.booking.QuietHoursPolicy
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(name = "simlab_reminder_prefs")

data class ReminderPreferences(
    val remindersEnabled: Boolean = true,
    val teamActivityEnabled: Boolean = true,
    val loanReminderEnabled: Boolean = true,
    val kbmReminderEnabled: Boolean = true,
    val maintenanceReminderEnabled: Boolean = true,
    val damageReportReminderEnabled: Boolean = true,
    val consumableStockReminderEnabled: Boolean = true,
    val kbmLeadMinutes: Int = 30,
    val quietHoursEnabled: Boolean = false,
    val quietStartMinutes: Int = 21 * 60,
    val quietEndMinutes: Int = 6 * 60,
    val quietOnWeekendsAndHolidays: Boolean = true,
    val bypassQuietForSecurityAlerts: Boolean = true,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val soundUri: String = "",
    val soundLabel: String = "Default Sistem",
    val channelVersion: Int = 0,
    val subscribedFcmTopics: Set<String> = emptySet(),
    val lastSubscribedFcmToken: String = "",
    val activeUserId: String = "",
    val pendingFcmToken: String = "",
    val fcmSyncPending: Boolean = false,
    val lastFcmSyncAtMs: Long = 0L,
    val lastFcmSyncError: String = "",
    val lastPushDispatchAtMs: Long = 0L,
    val lastPushDispatchOk: Boolean = true,
    val lastPushDispatchDetail: String = "",
    val lastQuietSuppressedAtMs: Long = 0L,
    val lastQuietSuppressedSummary: String = "",
    val sentReminderKeys: Set<String> = emptySet(),
    val dispatchedNotificationKeys: Set<String> = emptySet(),
    val readNotificationIds: Set<String> = emptySet(),
    val markAllReadBeforeMs: Long = 0L,
    val readNotificationTimestamps: Map<String, Long> = emptyMap()
) {
    fun isLocalAlertRead(key: String): Boolean {
        if (key.isBlank()) return false
        return key in readNotificationTimestamps || key in readNotificationIds
    }

    fun isLocalAlertExpiredRead(
        key: String,
        nowMs: Long = System.currentTimeMillis(),
        retentionMs: Long = ReminderPreferencesRepository.READ_RETENTION_MS
    ): Boolean {
        if (key.isBlank()) return false
        val readAt = readNotificationTimestamps[key] ?: return false
        return (nowMs - readAt) >= retentionMs
    }
}

class ReminderPreferencesRepository(private val context: Context) {

    fun observePreferences(): Flow<ReminderPreferences> {
        return context.reminderDataStore.data
            .map { prefs -> prefs.toReminderPreferences() }
            .catch { emit(ReminderPreferences()) }
    }

    suspend fun getPreferencesOnce(): ReminderPreferences {
        return runCatching { context.reminderDataStore.data.first().toReminderPreferences() }
            .getOrDefault(ReminderPreferences())
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_REMINDERS_ENABLED] = enabled
        }
    }

    suspend fun setTeamActivityEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_TEAM_ACTIVITY_ENABLED] = enabled
        }
    }

    suspend fun setLoanReminderEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_LOAN_REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setKbmReminderEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_KBM_REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setMaintenanceReminderEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_MAINTENANCE_REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setDamageReportReminderEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_DAMAGE_REPORT_REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setConsumableStockReminderEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_CONSUMABLE_STOCK_REMINDER_ENABLED] = enabled
        }
    }

    suspend fun setKbmLeadMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(5, 120)
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_KBM_LEAD_MINUTES] = clamped
        }
    }

    suspend fun setQuietHoursEnabled(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_QUIET_HOURS_ENABLED] = enabled
        }
    }

    suspend fun setQuietHoursSchedule(startMinutes: Int, endMinutes: Int) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_QUIET_START_MINUTES] = QuietHoursPolicy.clampMinutes(startMinutes)
            prefs[KEY_QUIET_END_MINUTES] = QuietHoursPolicy.clampMinutes(endMinutes)
        }
    }

    suspend fun setQuietOnWeekendsAndHolidays(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_QUIET_ON_WEEKENDS_HOLIDAYS] = enabled
        }
    }

    suspend fun setBypassQuietForSecurityAlerts(enabled: Boolean) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_BYPASS_QUIET_SECURITY] = enabled
        }
    }

    suspend fun setSoundEnabled(enabled: Boolean): ReminderPreferences {
        var updated = ReminderPreferences()
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_SOUND_ENABLED] = enabled
            prefs[KEY_CHANNEL_VERSION] = (prefs[KEY_CHANNEL_VERSION] ?: 0) + 1
            updated = prefs.toReminderPreferences()
        }
        return updated
    }

    suspend fun setVibrationEnabled(enabled: Boolean): ReminderPreferences {
        var updated = ReminderPreferences()
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_VIBRATION_ENABLED] = enabled
            prefs[KEY_CHANNEL_VERSION] = (prefs[KEY_CHANNEL_VERSION] ?: 0) + 1
            updated = prefs.toReminderPreferences()
        }
        return updated
    }

    suspend fun setCustomSound(uri: String, label: String): ReminderPreferences {
        var updated = ReminderPreferences()
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_SOUND_URI] = uri.trim()
            prefs[KEY_SOUND_LABEL] = label.trim().ifBlank { "Default Sistem" }
            if (uri.isNotBlank()) {
                prefs[KEY_SOUND_ENABLED] = true
            }
            prefs[KEY_CHANNEL_VERSION] = (prefs[KEY_CHANNEL_VERSION] ?: 0) + 1
            updated = prefs.toReminderPreferences()
        }
        return updated
    }

    suspend fun setSubscribedFcmTopics(topics: Set<String>) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_SUBSCRIBED_TOPICS] = topics
        }
    }

    suspend fun setActiveUserId(uid: String) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_ACTIVE_USER_ID] = uid.trim()
        }
    }

    suspend fun savePendingFcmToken(token: String) {
        val clean = token.trim()
        if (clean.isBlank()) return
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_PENDING_FCM_TOKEN] = clean
            prefs[KEY_FCM_SYNC_PENDING] = true
        }
    }

    suspend fun clearPendingFcmTokenIfMatches(token: String) {
        val clean = token.trim()
        context.reminderDataStore.edit { prefs ->
            if (prefs[KEY_PENDING_FCM_TOKEN].orEmpty() == clean) {
                prefs.remove(KEY_PENDING_FCM_TOKEN)
            }
        }
    }

    suspend fun markFcmSyncPending(errorMessage: String = "") {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_FCM_SYNC_PENDING] = true
            if (errorMessage.isNotBlank()) {
                prefs[KEY_LAST_FCM_SYNC_ERROR] = errorMessage.take(200)
            }
        }
    }

    suspend fun resetFcmTopicCacheOnTokenChange(newToken: String) {
        val clean = newToken.trim()
        if (clean.isBlank()) return
        context.reminderDataStore.edit { prefs ->
            val previousSubscribedToken = prefs[KEY_LAST_SUBSCRIBED_FCM_TOKEN].orEmpty()
            if (previousSubscribedToken != clean) {
                prefs[KEY_SUBSCRIBED_TOPICS] = emptySet()
                prefs.remove(KEY_LAST_SUBSCRIBED_FCM_TOKEN)
            }
            prefs[KEY_PENDING_FCM_TOKEN] = clean
            prefs[KEY_FCM_SYNC_PENDING] = true
        }
    }

    suspend fun updateFcmSyncState(
        subscribedTopics: Set<String>,
        syncPending: Boolean,
        lastSyncAtMs: Long? = null,
        errorMessage: String = "",
        lastSubscribedToken: String? = null
    ) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_SUBSCRIBED_TOPICS] = subscribedTopics
            prefs[KEY_FCM_SYNC_PENDING] = syncPending
            if (lastSyncAtMs != null && lastSyncAtMs > 0L) {
                prefs[KEY_LAST_FCM_SYNC_MS] = lastSyncAtMs
            }
            if (!lastSubscribedToken.isNullOrBlank()) {
                prefs[KEY_LAST_SUBSCRIBED_FCM_TOKEN] = lastSubscribedToken.trim()
            }
            prefs[KEY_LAST_FCM_SYNC_ERROR] = errorMessage.take(200)
        }
    }

    suspend fun recordQuietHoursSuppression(summary: String) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_LAST_QUIET_SUPPRESSED_MS] = System.currentTimeMillis()
            prefs[KEY_LAST_QUIET_SUPPRESSED_SUMMARY] = summary.trim().take(160)
        }
    }

    suspend fun clearSessionNotificationStateOnSignOut() {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_SUBSCRIBED_TOPICS] = emptySet()
            prefs.remove(KEY_LAST_SUBSCRIBED_FCM_TOKEN)
            prefs[KEY_ACTIVE_USER_ID] = ""
            prefs[KEY_FCM_SYNC_PENDING] = false
            prefs[KEY_LAST_FCM_SYNC_ERROR] = ""
            prefs.remove(KEY_PENDING_FCM_TOKEN)
        }
    }

    suspend fun markRemindersSent(keys: Collection<String>) {
        if (keys.isEmpty()) return
        context.reminderDataStore.edit { prefs ->
            val current = prefs[KEY_SENT_REMINDER_KEYS].orEmpty()
            val merged = (current + keys).toList().takeLast(MAX_STORED_KEYS).toSet()
            prefs[KEY_SENT_REMINDER_KEYS] = merged
        }
    }

    suspend fun markNotificationDispatched(key: String) {
        if (key.isBlank()) return
        context.reminderDataStore.edit { prefs ->
            val current = prefs[KEY_DISPATCHED_NOTIF_KEYS].orEmpty()
            val merged = (current + key).toList().takeLast(MAX_NOTIF_KEYS).toSet()
            prefs[KEY_DISPATCHED_NOTIF_KEYS] = merged
        }
    }

    suspend fun markNotificationsRead(
        ids: Collection<String>,
        readAtMs: Long = System.currentTimeMillis()
    ) {
        val cleanIds = ids.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanIds.isEmpty()) return
        val safeTs = readAtMs.coerceAtLeast(1L)
        context.reminderDataStore.edit { prefs ->
            val tsMap = decodeReadTimestamps(prefs[KEY_READ_NOTIF_TIMESTAMPS].orEmpty()).toMutableMap()
            cleanIds.forEach { id ->
                if ((tsMap[id] ?: 0L) <= 0L) {
                    tsMap[id] = safeTs
                }
            }
            val pruned = pruneTimestampMap(tsMap, safeTs)
            prefs[KEY_READ_NOTIF_TIMESTAMPS] = encodeReadTimestamps(pruned)
            prefs[KEY_READ_NOTIF_IDS] = pruned.keys
        }
    }

    suspend fun markAllNotificationsRead(timestampMs: Long = System.currentTimeMillis()) {
        val safeTs = timestampMs.coerceAtLeast(1L)
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_MARK_ALL_READ_MS] = safeTs
        }
    }

    suspend fun pruneExpiredReadState(nowMs: Long = System.currentTimeMillis()) {
        context.reminderDataStore.edit { prefs ->
            val currentTs = decodeReadTimestamps(prefs[KEY_READ_NOTIF_TIMESTAMPS].orEmpty()).toMutableMap()
            val legacyIds = prefs[KEY_READ_NOTIF_IDS].orEmpty()
            legacyIds.forEach { legacyId ->
                if (legacyId.isNotBlank() && legacyId !in currentTs) {
                    currentTs[legacyId] = nowMs
                }
            }
            val cleanedMap = pruneTimestampMap(currentTs, nowMs)
            prefs[KEY_READ_NOTIF_TIMESTAMPS] = encodeReadTimestamps(cleanedMap)
            prefs[KEY_READ_NOTIF_IDS] = cleanedMap.keys

            val sentKeys = prefs[KEY_SENT_REMINDER_KEYS].orEmpty()
            if (sentKeys.size > MAX_STORED_KEYS) {
                prefs[KEY_SENT_REMINDER_KEYS] = sentKeys.toList().takeLast(MAX_STORED_KEYS).toSet()
            }
            val dispatchedKeys = prefs[KEY_DISPATCHED_NOTIF_KEYS].orEmpty()
            if (dispatchedKeys.size > MAX_NOTIF_KEYS) {
                prefs[KEY_DISPATCHED_NOTIF_KEYS] = dispatchedKeys.toList().takeLast(MAX_NOTIF_KEYS).toSet()
            }
        }
    }

    suspend fun recordPushDispatchOutcome(ok: Boolean, detail: String) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_LAST_PUSH_DISPATCH_MS] = System.currentTimeMillis()
            prefs[KEY_LAST_PUSH_DISPATCH_OK] = ok
            prefs[KEY_LAST_PUSH_DISPATCH_DETAIL] = detail.trim().take(240)
        }
    }

    suspend fun clearSentHistory() {
        context.reminderDataStore.edit { prefs ->
            prefs.remove(KEY_SENT_REMINDER_KEYS)
            prefs.remove(KEY_DISPATCHED_NOTIF_KEYS)
        }
    }

    private fun Preferences.toReminderPreferences(): ReminderPreferences {
        return ReminderPreferences(
            remindersEnabled = this[KEY_REMINDERS_ENABLED] ?: true,
            teamActivityEnabled = this[KEY_TEAM_ACTIVITY_ENABLED] ?: true,
            loanReminderEnabled = this[KEY_LOAN_REMINDER_ENABLED] ?: true,
            kbmReminderEnabled = this[KEY_KBM_REMINDER_ENABLED] ?: true,
            maintenanceReminderEnabled = this[KEY_MAINTENANCE_REMINDER_ENABLED] ?: true,
            damageReportReminderEnabled = this[KEY_DAMAGE_REPORT_REMINDER_ENABLED] ?: true,
            consumableStockReminderEnabled = this[KEY_CONSUMABLE_STOCK_REMINDER_ENABLED] ?: true,
            kbmLeadMinutes = (this[KEY_KBM_LEAD_MINUTES] ?: 30).coerceIn(5, 120),
            quietHoursEnabled = this[KEY_QUIET_HOURS_ENABLED] ?: false,
            quietStartMinutes = QuietHoursPolicy.clampMinutes(this[KEY_QUIET_START_MINUTES] ?: (21 * 60)),
            quietEndMinutes = QuietHoursPolicy.clampMinutes(this[KEY_QUIET_END_MINUTES] ?: (6 * 60)),
            quietOnWeekendsAndHolidays = this[KEY_QUIET_ON_WEEKENDS_HOLIDAYS] ?: true,
            bypassQuietForSecurityAlerts = this[KEY_BYPASS_QUIET_SECURITY] ?: true,
            soundEnabled = this[KEY_SOUND_ENABLED] ?: true,
            vibrationEnabled = this[KEY_VIBRATION_ENABLED] ?: true,
            soundUri = this[KEY_SOUND_URI].orEmpty(),
            soundLabel = this[KEY_SOUND_LABEL]?.ifBlank { "Default Sistem" } ?: "Default Sistem",
            channelVersion = this[KEY_CHANNEL_VERSION] ?: 0,
            subscribedFcmTopics = this[KEY_SUBSCRIBED_TOPICS].orEmpty(),
            lastSubscribedFcmToken = this[KEY_LAST_SUBSCRIBED_FCM_TOKEN].orEmpty(),
            activeUserId = this[KEY_ACTIVE_USER_ID].orEmpty(),
            pendingFcmToken = this[KEY_PENDING_FCM_TOKEN].orEmpty(),
            fcmSyncPending = this[KEY_FCM_SYNC_PENDING] ?: false,
            lastFcmSyncAtMs = this[KEY_LAST_FCM_SYNC_MS] ?: 0L,
            lastFcmSyncError = this[KEY_LAST_FCM_SYNC_ERROR].orEmpty(),
            lastPushDispatchAtMs = this[KEY_LAST_PUSH_DISPATCH_MS] ?: 0L,
            lastPushDispatchOk = this[KEY_LAST_PUSH_DISPATCH_OK] ?: true,
            lastPushDispatchDetail = this[KEY_LAST_PUSH_DISPATCH_DETAIL].orEmpty(),
            lastQuietSuppressedAtMs = this[KEY_LAST_QUIET_SUPPRESSED_MS] ?: 0L,
            lastQuietSuppressedSummary = this[KEY_LAST_QUIET_SUPPRESSED_SUMMARY].orEmpty(),
            sentReminderKeys = this[KEY_SENT_REMINDER_KEYS].orEmpty(),
            dispatchedNotificationKeys = this[KEY_DISPATCHED_NOTIF_KEYS].orEmpty(),
            readNotificationIds = (this[KEY_READ_NOTIF_IDS].orEmpty() + decodeReadTimestamps(this[KEY_READ_NOTIF_TIMESTAMPS].orEmpty()).keys),
            markAllReadBeforeMs = this[KEY_MARK_ALL_READ_MS] ?: 0L,
            readNotificationTimestamps = decodeReadTimestamps(this[KEY_READ_NOTIF_TIMESTAMPS].orEmpty())
        )
    }

    companion object {
        const val READ_RETENTION_MS = 24L * 60L * 60L * 1000L
        const val LOCAL_REMINDER_READ_HARD_PRUNE_MS = 36L * 60L * 60L * 1000L
        const val LOCAL_TEAM_READ_HARD_PRUNE_MS = 7L * 24L * 60L * 60L * 1000L
        private const val MAX_STORED_KEYS = 80
        private const val MAX_NOTIF_KEYS = 250
        private val KEY_REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        private val KEY_TEAM_ACTIVITY_ENABLED = booleanPreferencesKey("team_activity_enabled")
        private val KEY_LOAN_REMINDER_ENABLED = booleanPreferencesKey("loan_reminder_enabled")
        private val KEY_KBM_REMINDER_ENABLED = booleanPreferencesKey("kbm_reminder_enabled")
        private val KEY_MAINTENANCE_REMINDER_ENABLED = booleanPreferencesKey("maintenance_reminder_enabled")
        private val KEY_DAMAGE_REPORT_REMINDER_ENABLED = booleanPreferencesKey("damage_report_reminder_enabled")
        private val KEY_CONSUMABLE_STOCK_REMINDER_ENABLED = booleanPreferencesKey("consumable_stock_reminder_enabled")
        private val KEY_KBM_LEAD_MINUTES = intPreferencesKey("kbm_lead_minutes")
        private val KEY_QUIET_HOURS_ENABLED = booleanPreferencesKey("quiet_hours_enabled")
        private val KEY_QUIET_START_MINUTES = intPreferencesKey("quiet_start_minutes")
        private val KEY_QUIET_END_MINUTES = intPreferencesKey("quiet_end_minutes")
        private val KEY_QUIET_ON_WEEKENDS_HOLIDAYS = booleanPreferencesKey("quiet_on_weekends_holidays")
        private val KEY_BYPASS_QUIET_SECURITY = booleanPreferencesKey("bypass_quiet_security")
        private val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val KEY_VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        private val KEY_SOUND_URI = stringPreferencesKey("sound_uri")
        private val KEY_SOUND_LABEL = stringPreferencesKey("sound_label")
        private val KEY_CHANNEL_VERSION = intPreferencesKey("channel_version")
        private val KEY_SUBSCRIBED_TOPICS = stringSetPreferencesKey("subscribed_fcm_topics")
        private val KEY_LAST_SUBSCRIBED_FCM_TOKEN = stringPreferencesKey("last_subscribed_fcm_token")
        private val KEY_ACTIVE_USER_ID = stringPreferencesKey("active_user_id")
        private val KEY_PENDING_FCM_TOKEN = stringPreferencesKey("pending_fcm_token")
        private val KEY_FCM_SYNC_PENDING = booleanPreferencesKey("fcm_sync_pending")
        private val KEY_LAST_FCM_SYNC_MS = longPreferencesKey("last_fcm_sync_ms")
        private val KEY_LAST_FCM_SYNC_ERROR = stringPreferencesKey("last_fcm_sync_error")
        private val KEY_LAST_PUSH_DISPATCH_MS = longPreferencesKey("last_push_dispatch_ms")
        private val KEY_LAST_PUSH_DISPATCH_OK = booleanPreferencesKey("last_push_dispatch_ok")
        private val KEY_LAST_PUSH_DISPATCH_DETAIL = stringPreferencesKey("last_push_dispatch_detail")
        private val KEY_LAST_QUIET_SUPPRESSED_MS = longPreferencesKey("last_quiet_suppressed_ms")
        private val KEY_LAST_QUIET_SUPPRESSED_SUMMARY = stringPreferencesKey("last_quiet_suppressed_summary")
        private val KEY_SENT_REMINDER_KEYS = stringSetPreferencesKey("sent_reminder_keys")
        private val KEY_DISPATCHED_NOTIF_KEYS = stringSetPreferencesKey("dispatched_notif_keys")
        private val KEY_READ_NOTIF_IDS = stringSetPreferencesKey("read_notif_ids")
        private val KEY_READ_NOTIF_TIMESTAMPS = stringPreferencesKey("read_notif_timestamps_v2")
        private val KEY_MARK_ALL_READ_MS = longPreferencesKey("mark_all_read_ms")

        fun encodeReadTimestamps(entries: Map<String, Long>): String {
            if (entries.isEmpty()) return ""
            return entries.entries
                .sortedBy { it.value }
                .takeLast(MAX_NOTIF_KEYS)
                .joinToString("&") { (id, ts) ->
                    val encodedId = java.net.URLEncoder.encode(id, "UTF-8")
                    "$encodedId=$ts"
                }
        }

        fun decodeReadTimestamps(raw: String): Map<String, Long> {
            if (raw.isBlank()) return emptyMap()
            val result = linkedMapOf<String, Long>()
            raw.split('&').forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx <= 0 || idx >= pair.lastIndex) return@forEach
                val decodedId = runCatching {
                    java.net.URLDecoder.decode(pair.substring(0, idx), "UTF-8")
                }.getOrNull()?.trim().orEmpty()
                val ts = pair.substring(idx + 1).toLongOrNull() ?: 0L
                if (decodedId.isNotBlank() && ts > 0L) {
                    result[decodedId] = ts
                }
            }
            return result
        }

        fun pruneTimestampMap(
            entries: Map<String, Long>,
            nowMs: Long = System.currentTimeMillis()
        ): Map<String, Long> {
            return entries
                .filter { (key, readAtMs) ->
                    if (key.isBlank() || readAtMs <= 0L) return@filter false
                    val age = (nowMs - readAtMs).coerceAtLeast(0L)
                    if (key.startsWith("rem_")) {
                        age < LOCAL_REMINDER_READ_HARD_PRUNE_MS
                    } else {
                        age < LOCAL_TEAM_READ_HARD_PRUNE_MS
                    }
                }
                .entries
                .sortedBy { it.value }
                .takeLast(MAX_NOTIF_KEYS)
                .associate { it.key to it.value }
        }
    }
}
