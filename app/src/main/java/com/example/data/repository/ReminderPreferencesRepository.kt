package com.example.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.reminderDataStore: DataStore<Preferences> by preferencesDataStore(name = "simlab_reminder_prefs")

data class ReminderPreferences(
    val remindersEnabled: Boolean = true,
    val loanReminderEnabled: Boolean = true,
    val kbmReminderEnabled: Boolean = true,
    val kbmLeadMinutes: Int = 30,
    val sentReminderKeys: Set<String> = emptySet()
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

    suspend fun markRemindersSent(keys: Collection<String>) {
        if (keys.isEmpty()) return
        context.reminderDataStore.edit { prefs ->
            val current = prefs[KEY_SENT_REMINDER_KEYS].orEmpty()
            val merged = (current + keys).toList().takeLast(MAX_STORED_KEYS).toSet()
            prefs[KEY_SENT_REMINDER_KEYS] = merged
        }
    }

    suspend fun clearSentHistory() {
        context.reminderDataStore.edit { prefs ->
            prefs.remove(KEY_SENT_REMINDER_KEYS)
        }
    }

    private fun Preferences.toReminderPreferences(): ReminderPreferences {
        return ReminderPreferences(
            remindersEnabled = this[KEY_REMINDERS_ENABLED] ?: true,
            loanReminderEnabled = this[KEY_LOAN_REMINDER_ENABLED] ?: true,
            kbmReminderEnabled = this[KEY_KBM_REMINDER_ENABLED] ?: true,
            kbmLeadMinutes = (this[KEY_KBM_LEAD_MINUTES] ?: 30).coerceIn(5, 120),
            sentReminderKeys = this[KEY_SENT_REMINDER_KEYS].orEmpty()
        )
    }

    companion object {
        private const val MAX_STORED_KEYS = 80
        private val KEY_REMINDERS_ENABLED = booleanPreferencesKey("reminders_enabled")
        private val KEY_LOAN_REMINDER_ENABLED = booleanPreferencesKey("loan_reminder_enabled")
        private val KEY_KBM_REMINDER_ENABLED = booleanPreferencesKey("kbm_reminder_enabled")
        private val KEY_KBM_LEAD_MINUTES = intPreferencesKey("kbm_lead_minutes")
        private val KEY_SENT_REMINDER_KEYS = stringSetPreferencesKey("sent_reminder_keys")
    }
}
