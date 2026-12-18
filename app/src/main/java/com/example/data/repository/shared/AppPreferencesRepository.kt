package com.example.data.repository.shared

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

private val Context.appPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "simlab_app_prefs")

enum class AppThemeMode(val code: String, val labelId: String, val labelEn: String) {
    SYSTEM("SYSTEM", "Ikuti Sistem", "Follow System"),
    LIGHT("LIGHT", "Terang", "Light"),
    DARK("DARK", "Gelap", "Dark");

    companion object {
        fun fromCode(code: String?): AppThemeMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SYSTEM
    }
}

enum class AppColorPalette(
    val code: String,
    val labelId: String,
    val labelEn: String,
    val primaryHex: Long,
    val primaryLightHex: Long,
    val secondaryHex: Long
) {
    TEAL("TEAL", "Teal Laboratorium", "Lab Teal", 0xFF0F766E, 0xFF2DD4BF, 0xFF0E7490),
    INDIGO("INDIGO", "Indigo Akademik", "Academic Indigo", 0xFF3730A3, 0xFF818CF8, 0xFF4F46E5),
    EMERALD("EMERALD", "Zamrud Sains", "Science Emerald", 0xFF047857, 0xFF34D399, 0xFF059669),
    AMBER("AMBER", "Kuning Teknik", "Tech Amber", 0xFFB45309, 0xFFFBBF24, 0xFFD97706),
    ROSE("ROSE", "Merah Mawar", "Crimson Rose", 0xFFBE123C, 0xFFFB7185, 0xFFE11D48),
    VIOLET("VIOLET", "Ungu Digital", "Digital Violet", 0xFF6D28D9, 0xFFA78BFA, 0xFF7C3AED);

    companion object {
        fun fromCode(code: String?): AppColorPalette =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: TEAL
    }
}

enum class UiDisplayStyle(
    val code: String,
    val labelId: String,
    val labelEn: String,
    val descriptionId: String,
    val descriptionEn: String,
    val fontScale: Float
) {
    COMFORTABLE(
        code = "COMFORTABLE",
        labelId = "Nyaman (Standar)",
        labelEn = "Comfortable (Default)",
        descriptionId = "Keseimbangan ruang & ukuran teks standar M3.",
        descriptionEn = "Balanced spacing & standard Material 3 text scale.",
        fontScale = 1.0f
    ),
    COMPACT(
        code = "COMPACT",
        labelId = "Kompak (Padat)",
        labelEn = "Compact (Dense)",
        descriptionId = "Menampilkan lebih banyak baris informasi per layar.",
        descriptionEn = "Fits more rows and information on each screen.",
        fontScale = 0.92f
    ),
    LARGE(
        code = "LARGE",
        labelId = "Lega (Besar)",
        labelEn = "Large (Spacious)",
        descriptionId = "Teks lebih besar & mudah dibaca untuk presentasi atau jarak jauh.",
        descriptionEn = "Larger text for effortless readability and presentations.",
        fontScale = 1.12f
    );

    companion object {
        fun fromCode(code: String?): UiDisplayStyle =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: COMFORTABLE
    }
}

enum class AppLanguage(val code: String, val label: String) {
    INDONESIAN("id", "Bahasa Indonesia"),
    ENGLISH("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: INDONESIAN
    }
}

enum class DefaultListViewMode(val code: String, val labelId: String, val labelEn: String) {
    TABLE("TABLE", "Tabel", "Table"),
    CARDS("CARDS", "Kartu", "Cards");

    val isTableMode: Boolean
        get() = this == TABLE

    companion object {
        fun fromCode(code: String?): DefaultListViewMode =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: TABLE
    }
}

data class AppPreferences(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val colorPalette: AppColorPalette = AppColorPalette.TEAL,
    val uiDisplayStyle: UiDisplayStyle = UiDisplayStyle.COMFORTABLE,
    val language: AppLanguage = AppLanguage.INDONESIAN,
    val appPinEnabled: Boolean = false,
    val appPinHash: String = "",
    val appPinSalt: String = "",
    val lockOnBackground: Boolean = true,
    val pinTimeoutSeconds: Int = 0,
    val lastBackgroundAtMs: Long = 0L,
    val biometricUnlockEnabled: Boolean = false,
    val defaultStartDestination: String = "DASHBOARD",
    val defaultLabId: String = "ALL",
    val defaultViewMode: DefaultListViewMode = DefaultListViewMode.TABLE,
    val reduceMotionEnabled: Boolean = false,
    val hapticFeedbackEnabled: Boolean = true,
    val deviceSessionId: String = "",
    val pinFailedAttempts: Int = 0,
    val pinLockedUntilMs: Long = 0L,
    val screenCaptureProtectionEnabled: Boolean = true
) {
    val hasConfiguredPin: Boolean
        get() = appPinEnabled && appPinHash.isNotBlank() && appPinSalt.isNotBlank()
}

sealed interface PinVerificationResult {
    data object Success : PinVerificationResult
    data class Failed(val failedAttempts: Int, val lockedUntilMs: Long) : PinVerificationResult
    data class LockedOut(val lockedUntilMs: Long, val remainingMs: Long) : PinVerificationResult
}

object PinCryptoHelper {
    private val HEX_CHARS = "0123456789abcdef".toCharArray()
    internal const val PBKDF2_PREFIX = "pbkdf2_v2:"
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PBKDF2_KEY_BITS = 256

    fun generateSaltHex(byteCount: Int = 16): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return bytes.toHex()
    }

    fun hashPin(pin: String, saltHex: String): String {
        val saltBytes = hexToBytesOrUtf8(saltHex)
        val spec = PBEKeySpec(pin.toCharArray(), saltBytes, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return try {
            val encoded = factory.generateSecret(spec).encoded
            "$PBKDF2_PREFIX${encoded.toHex()}"
        } finally {
            spec.clearPassword()
        }
    }

    internal fun hashLegacySha256(pin: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$saltHex:$pin".toByteArray(Charsets.UTF_8)
        return digest.digest(input).toHex()
    }

    internal fun isLegacyHash(expectedHash: String): Boolean =
        expectedHash.isNotBlank() && !expectedHash.startsWith(PBKDF2_PREFIX)

    fun verifyPin(candidatePin: String, saltHex: String, expectedHash: String): Boolean {
        if (candidatePin.isBlank() || saltHex.isBlank() || expectedHash.isBlank()) return false
        val actual = if (expectedHash.startsWith(PBKDF2_PREFIX)) {
            hashPin(candidatePin, saltHex)
        } else {
            hashLegacySha256(candidatePin, saltHex)
        }
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHash.toByteArray(Charsets.UTF_8)
        )
    }

    private fun hexToBytesOrUtf8(hex: String): ByteArray {
        val clean = hex.trim()
        if (clean.length >= 2 && clean.length % 2 == 0 && clean.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            val out = ByteArray(clean.length / 2)
            for (i in out.indices) {
                out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            return out
        }
        return clean.toByteArray(Charsets.UTF_8)
    }

    private fun ByteArray.toHex(): String {
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = HEX_CHARS[v ushr 4]
            out[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(out)
    }
}

class AppPreferencesRepository(private val context: Context) {

    fun observePreferences(): Flow<AppPreferences> {
        return context.appPreferencesDataStore.data
            .map { prefs ->
                prefs.toAppPreferences().also { cacheLanguageStatic(context, it.language) }
            }
            .catch { emit(AppPreferences()) }
    }

    suspend fun getPreferencesOnce(): AppPreferences {
        return runCatching {
            context.appPreferencesDataStore.data.first().toAppPreferences().also {
                cacheLanguageStatic(context, it.language)
            }
        }.getOrDefault(AppPreferences())
    }

    suspend fun getOrCreateDeviceSessionId(): String {
        val current = getPreferencesOnce().deviceSessionId
        if (current.isNotBlank()) return current
        val generated = "sess_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        context.appPreferencesDataStore.edit { prefs ->
            if (prefs[KEY_DEVICE_SESSION_ID].isNullOrBlank()) {
                prefs[KEY_DEVICE_SESSION_ID] = generated
            }
        }
        return getPreferencesOnce().deviceSessionId.ifBlank { generated }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.code
        }
    }

    suspend fun setColorPalette(palette: AppColorPalette) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_COLOR_PALETTE] = palette.code
        }
    }

    suspend fun setUiDisplayStyle(style: UiDisplayStyle) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_UI_DISPLAY_STYLE] = style.code
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        cacheLanguageStatic(context, language)
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_LANGUAGE] = language.code
        }
    }

    suspend fun setDefaultStartDestination(destinationName: String) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_DEFAULT_START_DEST] = destinationName.trim().ifBlank { "DASHBOARD" }
        }
    }

    suspend fun setDefaultLabId(labId: String) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_DEFAULT_LAB_ID] = labId.trim().ifBlank { "ALL" }
        }
    }

    suspend fun setDefaultViewMode(mode: DefaultListViewMode) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_DEFAULT_VIEW_MODE] = mode.code
        }
    }

    suspend fun setReduceMotionEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_REDUCE_MOTION_ENABLED] = enabled
        }
    }

    suspend fun setHapticFeedbackEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_HAPTIC_FEEDBACK_ENABLED] = enabled
        }
    }

    suspend fun setLockOnBackground(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_LOCK_ON_BACKGROUND] = enabled
        }
    }

    suspend fun setPinTimeoutSeconds(seconds: Int) {
        val valid = when {
            seconds >= 300 -> 300
            seconds >= 60 -> 60
            else -> 0
        }
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_PIN_TIMEOUT_SECONDS] = valid
        }
    }

    suspend fun setLastBackgroundAtMs(timestampMs: Long) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_LAST_BACKGROUND_AT_MS] = timestampMs.coerceAtLeast(0L)
        }
    }

    suspend fun setBiometricUnlockEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            val hasPin = prefs[KEY_PIN_ENABLED] == true &&
                !prefs[KEY_PIN_HASH].isNullOrBlank() &&
                !prefs[KEY_PIN_SALT].isNullOrBlank()
            prefs[KEY_BIOMETRIC_UNLOCK_ENABLED] = enabled && hasPin
        }
    }

    suspend fun setScreenCaptureProtectionEnabled(enabled: Boolean) {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_SCREEN_CAPTURE_PROTECTION] = enabled
        }
    }

    suspend fun getReportSignerOptions(
        uid: String,
        reportType: com.example.report.shared.ReportType,
        fallback: com.example.report.shared.SignerOptions = com.example.report.shared.defaultSignerOptions()
    ): com.example.report.shared.SignerOptions {
        val cleanUid = uid.trim().ifBlank { "anonymous" }
        val key = stringPreferencesKey("report_signer_prefs_${cleanUid}_${reportType.name}")
        val raw = runCatching { context.appPreferencesDataStore.data.first()[key] }.getOrNull().orEmpty()
        if (raw.isBlank()) return fallback
        val parsed = fallback.toMutableMap()
        raw.split("|").forEach { entry ->
            val parts = entry.split(":")
            if (parts.size == 3) {
                val signerKey = com.example.report.shared.SignerKey.entries.firstOrNull { it.name == parts[0] }
                val enabled = parts[1].toBooleanStrictOrNull()
                val mode = com.example.report.shared.SignerMode.entries.firstOrNull { it.name == parts[2] }
                if (signerKey != null && enabled != null && mode != null) {
                    parsed[signerKey] = com.example.report.shared.SignerOption(enabled = enabled, mode = mode)
                }
            }
        }
        return parsed
    }

    suspend fun saveReportSignerOptions(
        uid: String,
        reportType: com.example.report.shared.ReportType,
        options: com.example.report.shared.SignerOptions
    ) {
        val cleanUid = uid.trim().ifBlank { "anonymous" }
        val key = stringPreferencesKey("report_signer_prefs_${cleanUid}_${reportType.name}")
        val encoded = com.example.report.shared.SignerKey.entries.joinToString("|") { signerKey ->
            val opt = options[signerKey] ?: com.example.report.shared.SignerOption()
            "${signerKey.name}:${opt.enabled}:${opt.mode.name}"
        }
        context.appPreferencesDataStore.edit { prefs ->
            prefs[key] = encoded
        }
    }

    suspend fun enableOrUpdatePin(pin: String): Result<Unit> {
        val clean = pin.trim()
        if (clean.length != 6 || !clean.all { it.isDigit() }) {
            val lang = getCachedLanguageStatic(context)
            val msg = if (lang == AppLanguage.ENGLISH) {
                "App PIN must consist of exactly 6 numeric digits."
            } else {
                "PIN aplikasi harus terdiri dari 6 digit angka."
            }
            return Result.failure(IllegalArgumentException(msg))
        }
        val salt = PinCryptoHelper.generateSaltHex()
        val hash = PinCryptoHelper.hashPin(clean, salt)
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_PIN_ENABLED] = true
            prefs[KEY_PIN_SALT] = salt
            prefs[KEY_PIN_HASH] = hash
            prefs[KEY_PIN_FAILED_ATTEMPTS] = 0
            prefs[KEY_PIN_LOCKED_UNTIL_MS] = 0L
        }
        return Result.success(Unit)
    }

    suspend fun disablePin(): Result<Unit> {
        context.appPreferencesDataStore.edit { prefs ->
            prefs[KEY_PIN_ENABLED] = false
            prefs[KEY_PIN_SALT] = ""
            prefs[KEY_PIN_HASH] = ""
            prefs[KEY_BIOMETRIC_UNLOCK_ENABLED] = false
            prefs[KEY_LAST_BACKGROUND_AT_MS] = 0L
            prefs[KEY_PIN_FAILED_ATTEMPTS] = 0
            prefs[KEY_PIN_LOCKED_UNTIL_MS] = 0L
        }
        return Result.success(Unit)
    }

    suspend fun verifyPin(candidatePin: String): Boolean =
        verifyPinDetailed(candidatePin) is PinVerificationResult.Success

    suspend fun verifyPinDetailed(
        candidatePin: String,
        nowMs: Long = System.currentTimeMillis()
    ): PinVerificationResult {
        val prefs = getPreferencesOnce()
        if (!prefs.hasConfiguredPin) return PinVerificationResult.Success
        if (prefs.pinLockedUntilMs > nowMs) {
            return PinVerificationResult.LockedOut(
                lockedUntilMs = prefs.pinLockedUntilMs,
                remainingMs = (prefs.pinLockedUntilMs - nowMs).coerceAtLeast(0L)
            )
        }
        val clean = candidatePin.trim()
        val matched = PinCryptoHelper.verifyPin(clean, prefs.appPinSalt, prefs.appPinHash)
        if (matched) {
            val shouldUpgradeHash = PinCryptoHelper.isLegacyHash(prefs.appPinHash)
            val newSalt = if (shouldUpgradeHash) PinCryptoHelper.generateSaltHex() else null
            val newHash = if (shouldUpgradeHash && newSalt != null) PinCryptoHelper.hashPin(clean, newSalt) else null
            context.appPreferencesDataStore.edit { store ->
                store[KEY_PIN_FAILED_ATTEMPTS] = 0
                store[KEY_PIN_LOCKED_UNTIL_MS] = 0L
                if (newSalt != null && newHash != null) {
                    store[KEY_PIN_SALT] = newSalt
                    store[KEY_PIN_HASH] = newHash
                }
            }
            return PinVerificationResult.Success
        }

        val nextAttempts = prefs.pinFailedAttempts + 1
        val cooldownMs = computeLockoutCooldownMs(nextAttempts)
        val lockedUntilMs = if (cooldownMs > 0L) nowMs + cooldownMs else 0L
        context.appPreferencesDataStore.edit { store ->
            store[KEY_PIN_FAILED_ATTEMPTS] = nextAttempts
            store[KEY_PIN_LOCKED_UNTIL_MS] = lockedUntilMs
        }
        return PinVerificationResult.Failed(
            failedAttempts = nextAttempts,
            lockedUntilMs = lockedUntilMs
        )
    }

    private fun Preferences.toAppPreferences(): AppPreferences {
        val pinEnabled = this[KEY_PIN_ENABLED] ?: false
        val timeoutSec = when (val raw = this[KEY_PIN_TIMEOUT_SECONDS] ?: 0) {
            60, 300 -> raw
            else -> 0
        }
        return AppPreferences(
            themeMode = AppThemeMode.fromCode(this[KEY_THEME_MODE]),
            colorPalette = AppColorPalette.fromCode(this[KEY_COLOR_PALETTE]),
            uiDisplayStyle = UiDisplayStyle.fromCode(this[KEY_UI_DISPLAY_STYLE]),
            language = AppLanguage.fromCode(this[KEY_LANGUAGE]),
            appPinEnabled = pinEnabled,
            appPinHash = this[KEY_PIN_HASH].orEmpty(),
            appPinSalt = this[KEY_PIN_SALT].orEmpty(),
            lockOnBackground = this[KEY_LOCK_ON_BACKGROUND] ?: true,
            pinTimeoutSeconds = timeoutSec,
            lastBackgroundAtMs = this[KEY_LAST_BACKGROUND_AT_MS] ?: 0L,
            biometricUnlockEnabled = (this[KEY_BIOMETRIC_UNLOCK_ENABLED] ?: false) && pinEnabled,
            defaultStartDestination = this[KEY_DEFAULT_START_DEST]?.ifBlank { "DASHBOARD" } ?: "DASHBOARD",
            defaultLabId = this[KEY_DEFAULT_LAB_ID]?.ifBlank { "ALL" } ?: "ALL",
            defaultViewMode = DefaultListViewMode.fromCode(this[KEY_DEFAULT_VIEW_MODE]),
            reduceMotionEnabled = this[KEY_REDUCE_MOTION_ENABLED] ?: false,
            hapticFeedbackEnabled = this[KEY_HAPTIC_FEEDBACK_ENABLED] ?: true,
            deviceSessionId = this[KEY_DEVICE_SESSION_ID].orEmpty(),
            pinFailedAttempts = (this[KEY_PIN_FAILED_ATTEMPTS] ?: 0).coerceAtLeast(0),
            pinLockedUntilMs = (this[KEY_PIN_LOCKED_UNTIL_MS] ?: 0L).coerceAtLeast(0L),
            screenCaptureProtectionEnabled = this[KEY_SCREEN_CAPTURE_PROTECTION] ?: true
        )
    }

    companion object {
        private const val CACHE_PREFS = "simlab_lang_cache"
        private const val CACHE_LANG_KEY = "lang_code"
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_COLOR_PALETTE = stringPreferencesKey("color_palette")
        private val KEY_UI_DISPLAY_STYLE = stringPreferencesKey("ui_display_style")
        private val KEY_LANGUAGE = stringPreferencesKey("app_language")
        private val KEY_PIN_ENABLED = booleanPreferencesKey("app_pin_enabled")
        private val KEY_PIN_HASH = stringPreferencesKey("app_pin_hash")
        private val KEY_PIN_SALT = stringPreferencesKey("app_pin_salt")
        private val KEY_LOCK_ON_BACKGROUND = booleanPreferencesKey("lock_on_background")
        private val KEY_PIN_TIMEOUT_SECONDS = intPreferencesKey("pin_timeout_seconds")
        private val KEY_LAST_BACKGROUND_AT_MS = longPreferencesKey("last_background_at_ms")
        private val KEY_BIOMETRIC_UNLOCK_ENABLED = booleanPreferencesKey("biometric_unlock_enabled")
        private val KEY_DEFAULT_START_DEST = stringPreferencesKey("default_start_destination")
        private val KEY_DEFAULT_LAB_ID = stringPreferencesKey("default_lab_id")
        private val KEY_DEFAULT_VIEW_MODE = stringPreferencesKey("default_view_mode")
        private val KEY_REDUCE_MOTION_ENABLED = booleanPreferencesKey("reduce_motion_enabled")
        private val KEY_HAPTIC_FEEDBACK_ENABLED = booleanPreferencesKey("haptic_feedback_enabled")
        private val KEY_DEVICE_SESSION_ID = stringPreferencesKey("device_session_id")
        private val KEY_PIN_FAILED_ATTEMPTS = intPreferencesKey("app_pin_failed_attempts")
        private val KEY_PIN_LOCKED_UNTIL_MS = longPreferencesKey("app_pin_locked_until_ms")
        private val KEY_SCREEN_CAPTURE_PROTECTION = booleanPreferencesKey("screen_capture_protection_enabled")

        internal fun computeLockoutCooldownMs(failedAttempts: Int): Long = when {
            failedAttempts < 3 -> 0L
            failedAttempts == 3 -> 15_000L
            failedAttempts == 4 -> 30_000L
            failedAttempts == 5 -> 60_000L
            else -> 300_000L
        }

        fun cacheLanguageStatic(context: Context, language: AppLanguage) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(CACHE_LANG_KEY, language.code)
                    .apply()
            }
        }

        fun getCachedLanguageStatic(context: Context): AppLanguage {
            return runCatching {
                val code = context.applicationContext
                    .getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
                    .getString(CACHE_LANG_KEY, AppLanguage.INDONESIAN.code)
                AppLanguage.fromCode(code)
            }.getOrDefault(AppLanguage.INDONESIAN)
        }
    }
}
