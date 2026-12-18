package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.ui.screens.access.PendingApprovalScreen
import com.example.ui.screens.access.formatCountdownHms
import com.example.ui.theme.SimlabTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w410dp-h900dp")
class PendingApprovalScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun formatCountdownHms_formatsHoursMinutesSecondsCorrectly() {
        assertEquals("24:00:00", formatCountdownHms(24L * 3_600_000L))
        assertEquals("01:02:03", formatCountdownHms(3_600_000L + 120_000L + 3_000L))
        assertEquals("00:00:00", formatCountdownHms(-5_000L))
    }

    @Test
    fun pendingApprovalScreen_displaysCountdownAndTriggersActions() {
        var refreshClicked = false
        var signOutClicked = false
        val futureExpiry = System.currentTimeMillis() + (5L * 3_600_000L)

        composeRule.setContent {
            SimlabTheme {
                PendingApprovalScreen(
                    userEmail = "pemohon@gmail.com",
                    userName = "Pemohon Baru",
                    expiresAtMs = futureExpiry,
                    isRefreshing = false,
                    isExpiring = false,
                    statusMessage = null,
                    onRefreshStatus = { refreshClicked = true },
                    onExpiredAutoCleanup = {},
                    onSignOut = { signOutClicked = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Menunggu Persetujuan Akses").assertIsDisplayed()
        composeRule.onNodeWithText("pemohon@gmail.com").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_pending_countdown").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_refresh_approval_status").performClick()
        composeRule.onNodeWithTag("btn_pending_sign_out").performClick()

        assertTrue(refreshClicked)
        assertTrue(signOutClicked)
    }

    @Test
    fun pendingApprovalScreen_triggersAutoCleanupWhenAlreadyExpired() {
        var expiredCleanupCalled = false

        composeRule.setContent {
            SimlabTheme {
                PendingApprovalScreen(
                    userEmail = "expired@gmail.com",
                    userName = "Expired User",
                    expiresAtMs = System.currentTimeMillis() - 10_000L,
                    isRefreshing = false,
                    isExpiring = false,
                    onRefreshStatus = {},
                    onExpiredAutoCleanup = { expiredCleanupCalled = true },
                    onSignOut = {}
                )
            }
        }

        composeRule.waitForIdle()
        assertTrue(expiredCleanupCalled)
    }
}
