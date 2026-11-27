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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppPreferencesRepositoryTest {

    @Test
    fun pinCryptoHelper_generatesSaltedHashAndVerifiesCorrectly() {
        val saltA = PinCryptoHelper.generateSaltHex()
        val saltB = PinCryptoHelper.generateSaltHex()
        assertEquals(32, saltA.length)
        assertNotEquals(saltA, saltB)

        val hash = PinCryptoHelper.hashPin("482910", saltA)
        assertEquals(64, hash.length)
        assertTrue(PinCryptoHelper.verifyPin("482910", saltA, hash))
        assertFalse(PinCryptoHelper.verifyPin("482911", saltA, hash))
        assertFalse(PinCryptoHelper.verifyPin("", saltA, hash))
        assertFalse(PinCryptoHelper.verifyPin("482910", "", hash))
        assertFalse(PinCryptoHelper.verifyPin("482910", saltA, ""))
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
    fun repository_validatesSixDigitPinAndPersistsPreferences() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        assertTrue(repo.enableOrUpdatePin("12345").isFailure)
        assertTrue(repo.enableOrUpdatePin("12ab56").isFailure)
        assertTrue(repo.enableOrUpdatePin("123456").isSuccess)

        val configured = repo.getPreferencesOnce()
        assertTrue(configured.hasConfiguredPin)
        assertTrue(repo.verifyPin("123456"))
        assertFalse(repo.verifyPin("654321"))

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
