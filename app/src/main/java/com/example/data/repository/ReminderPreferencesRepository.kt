package com.example.data.repository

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
    val kbmLeadMinutes: Int = 30,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val soundUri: String = "",
    val soundLabel: String = "Default Sistem",
    val channelVersion: Int = 0,
    val subscribedFcmTopics: Set<String> = emptySet(),
    val sentReminderKeys: Set<String> = emptySet(),
    val dispatchedNotificationKeys: Set<String> = emptySet(),
    val readNotificationIds: Set<String> = emptySet(),
    val markAllReadBeforeMs: Long = 0L
)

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

    suspend fun setKbmLeadMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(5, 120)
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_KBM_LEAD_MINUTES] = clamped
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

    suspend fun markNotificationsRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        context.reminderDataStore.edit { prefs ->
            val current = prefs[KEY_READ_NOTIF_IDS].orEmpty()
            val merged = (current + ids).toList().takeLast(MAX_NOTIF_KEYS).toSet()
            prefs[KEY_READ_NOTIF_IDS] = merged
        }
    }

    suspend fun markAllNotificationsRead(timestampMs: Long = System.currentTimeMillis()) {
        context.reminderDataStore.edit { prefs ->
            prefs[KEY_MARK_ALL_READ_MS] = timestampMs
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
            kbmLeadMinutes = (this[KEY_KBM_LEAD_MINUTES] ?: 30).coerceIn(5, 120),
            soundEnabled = this[KEY_SOUND_ENABLED] ?: true,
            vibrationEnabled = this[KEY_VIBRATION_ENABLED] ?: true,
            soundUri = this[KEY_SOUND_URI].orEmpty(),
            soundLabel = this[KEY_SOUND_LABEL]?.ifBlank { "Default Sistem" } ?: "Default Sistem",
            channelVersion = this[KEY_CHANNEL_VERSION] ?: 0,
            subscribedFcmTopics = this[KEY_SUBSCRIBED_TOPICS].orEmpty(),
            sentReminderKeys = this[KEY_SENT_REMINDER_KEYS].orEmpty(),
            dispatchedNotificationKeys = this[KEY_DISPATCHED_NOTIF_KEYS].orEmpty(),
            readNotificationIds = this[KEY_READ_NOTIF_IDS].orEmpty(),
            markAllReadBeforeMs = this[KEY_MARK_ALL_READ_MS] ?: 0L
        )
    }

    companion object {
        private const val MAX_STORED_KEYS = 80
        private const val MAX_NOTIF_KEYS = 200
        private val KEY_REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        private val KEY_TEAM_ACTIVITY_ENABLED = booleanPreferencesKey("team_activity_enabled")
        private val KEY_LOAN_REMINDER_ENABLED = booleanPreferencesKey("loan_reminder_enabled")
        private val KEY_KBM_REMINDER_ENABLED = booleanPreferencesKey("kbm_reminder_enabled")
        private val KEY_KBM_LEAD_MINUTES = intPreferencesKey("kbm_lead_minutes")
        private val KEY_SOUND_ENABLED = booleanPreferencesKey("sound_enabled")
        private val KEY_VIBRATION_ENABLED = booleanPreferencesKey("vibration_enabled")
        private val KEY_SOUND_URI = stringPreferencesKey("sound_uri")
        private val KEY_SOUND_LABEL = stringPreferencesKey("sound_label")
        private val KEY_CHANNEL_VERSION = intPreferencesKey("channel_version")
        private val KEY_SUBSCRIBED_TOPICS = stringSetPreferencesKey("subscribed_fcm_topics")
        private val KEY_SENT_REMINDER_KEYS = stringSetPreferencesKey("sent_reminder_keys")
        private val KEY_DISPATCHED_NOTIF_KEYS = stringSetPreferencesKey("dispatched_notif_keys")
        private val KEY_READ_NOTIF_IDS = stringSetPreferencesKey("read_notif_ids")
        private val KEY_MARK_ALL_READ_MS = longPreferencesKey("mark_all_read_ms")
    }
}
