package com.example.data.repository

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.example.data.repository.shared.AppColorPalette
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.shared.AppThemeMode
import com.example.data.repository.shared.PinCryptoHelper
import com.example.data.repository.shared.PinVerificationResult
import com.example.data.repository.shared.UiDisplayStyle

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppPreferencesRepositoryTest {

    @Test
    fun pinCryptoHelper_generatesSaltedPbkdf2HashAndVerifiesLegacySha256() {
        val saltA = PinCryptoHelper.generateSaltHex()
        val saltB = PinCryptoHelper.generateSaltHex()
        assertEquals(32, saltA.length)
        assertNotEquals(saltA, saltB)

        val hash = PinCryptoHelper.hashPin("482910", saltA)
        assertTrue(hash.startsWith(PinCryptoHelper.PBKDF2_PREFIX))
        assertEquals(PinCryptoHelper.PBKDF2_PREFIX.length + 64, hash.length)
        assertFalse(PinCryptoHelper.isLegacyHash(hash))
        assertTrue(PinCryptoHelper.verifyPin("482910", saltA, hash))
        assertFalse(PinCryptoHelper.verifyPin("482911", saltA, hash))
        assertFalse(PinCryptoHelper.verifyPin("", saltA, hash))
        assertFalse(PinCryptoHelper.verifyPin("482910", "", hash))
        assertFalse(PinCryptoHelper.verifyPin("482910", saltA, ""))

        val legacyHash = PinCryptoHelper.hashLegacySha256("482910", saltA)
        assertEquals(64, legacyHash.length)
        assertTrue(PinCryptoHelper.isLegacyHash(legacyHash))
        assertTrue(PinCryptoHelper.verifyPin("482910", saltA, legacyHash))
        assertFalse(PinCryptoHelper.verifyPin("000000", saltA, legacyHash))
    }

    @Test
    fun enumFromCode_fallsBackSafelyOnUnknownValues() {
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromCode("dark"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromCode("unknown_mode"))

        assertEquals(AppColorPalette.INDIGO, AppColorPalette.fromCode("indigo"))
        assertEquals(AppColorPalette.TEAL, AppColorPalette.fromCode(null))

        assertEquals(UiDisplayStyle.COMPACT, UiDisplayStyle.fromCode("COMPACT"))
        assertEquals(UiDisplayStyle.COMFORTABLE, UiDisplayStyle.fromCode("invalid"))

        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.INDONESIAN, AppLanguage.fromCode("fr"))
    }

    @Test
    fun repository_validatesSixDigitPinPersistsPreferencesAndEnforcesLockout() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        assertTrue(repo.enableOrUpdatePin("12345").isFailure)
        assertTrue(repo.enableOrUpdatePin("12ab56").isFailure)
        assertTrue(repo.enableOrUpdatePin("123456").isSuccess)

        val configured = repo.getPreferencesOnce()
        assertTrue(configured.hasConfiguredPin)
        assertTrue(configured.appPinHash.startsWith(PinCryptoHelper.PBKDF2_PREFIX))
        assertTrue(repo.verifyPin("123456"))

        // Verify exponential lockout kicks in on 3rd failed attempt
        val t0 = 1_700_000_000_000L
        val fail1 = repo.verifyPinDetailed("654321", nowMs = t0) as PinVerificationResult.Failed
        assertEquals(1, fail1.failedAttempts)
        assertEquals(0L, fail1.lockedUntilMs)

        val fail2 = repo.verifyPinDetailed("654321", nowMs = t0 + 100L) as PinVerificationResult.Failed
        assertEquals(2, fail2.failedAttempts)
        assertEquals(0L, fail2.lockedUntilMs)

        val fail3 = repo.verifyPinDetailed("654321", nowMs = t0 + 200L) as PinVerificationResult.Failed
        assertEquals(3, fail3.failedAttempts)
        assertEquals(t0 + 200L + 15_000L, fail3.lockedUntilMs)

        // Even the correct PIN is rejected while locked out
        val duringLockout = repo.verifyPinDetailed("123456", nowMs = t0 + 5_000L)
        assertTrue(duringLockout is PinVerificationResult.LockedOut)

        // Once lockout expires, valid PIN succeeds and resets failure counters
        val afterLockout = repo.verifyPinDetailed("123456", nowMs = t0 + 20_000L)
        assertTrue(afterLockout is PinVerificationResult.Success)
        val resetPrefs = repo.getPreferencesOnce()
        assertEquals(0, resetPrefs.pinFailedAttempts)
        assertEquals(0L, resetPrefs.pinLockedUntilMs)

        repo.setThemeMode(AppThemeMode.DARK)
        repo.setColorPalette(AppColorPalette.VIOLET)
        repo.setUiDisplayStyle(UiDisplayStyle.LARGE)
        repo.setLanguage(AppLanguage.ENGLISH)
        repo.setLockOnBackground(false)

        val updated = repo.getPreferencesOnce()
        assertEquals(AppThemeMode.DARK, updated.themeMode)
        assertEquals(AppColorPalette.VIOLET, updated.colorPalette)
        assertEquals(UiDisplayStyle.LARGE, updated.uiDisplayStyle)
        assertEquals(AppLanguage.ENGLISH, updated.language)
        assertFalse(updated.lockOnBackground)

        assertTrue(repo.disablePin().isSuccess)
        val cleared = repo.getPreferencesOnce()
        assertFalse(cleared.hasConfiguredPin)
        assertTrue(repo.verifyPin("any_pin_when_disabled"))
    }
}
