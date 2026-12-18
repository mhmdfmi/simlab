package com.example.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.repository.governance.ClientVersionPolicy
import com.example.data.repository.access.ProfileSyncResult
import com.example.ui.components.shared.LogoutConfirmDialog
import com.example.ui.screens.access.AuthSyncDiagnosticsScreen
import com.example.ui.screens.access.ClientUpdateRequiredScreen
import com.example.ui.screens.access.CrashReportScreen
import com.example.ui.screens.access.TamperedAppScreen
import com.example.ui.theme.SimlabTheme
import com.example.util.AppIntegrityFailureReason
import com.example.util.AppIntegrityStatus
import com.example.util.CrashReportSummary
import com.google.firebase.firestore.FirebaseFirestoreException
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w410dp-h900dp")
class DiagnosticGateScreensTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun crashReportScreen_displaysCrashDetailsAndContinueWorks() {
        var continued = false
        val summary = CrashReportSummary(
            exceptionSummary = "java.lang.RuntimeException: Moshi adapter missing",
            timestampText = "2026-12-06 08:15:00.000 +0700",
            appVersionText = "3.4.1 (16)",
            androidVersionText = "Android 14 (API 34)",
            fullReport = "=== SIMLAB CRASH REPORT ===\nSummary: java.lang.RuntimeException: Moshi adapter missing"
        )

        composeRule.setContent {
            SimlabTheme {
                CrashReportScreen(
                    crashSummary = summary,
                    onContinue = { continued = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Aplikasi berhenti tiba-tiba").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_crash_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_crash_copy_report").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_crash_share_report").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_crash_continue").performClick()

        assertTrue(continued)
    }

    @Test
    fun authSyncDiagnosticsScreen_showsDiagnosticsAndTriggersRetryAndSignOut() {
        var retried = false
        var signedOut = false

        composeRule.setContent {
            SimlabTheme {
                AuthSyncDiagnosticsScreen(
                    uid = "uid_test_99",
                    email = "guru@smk.sch.id",
                    isEmailVerified = true,
                    firestoreDatabaseId = "ai-studio-android-simlabtk-db",
                    isOnline = true,
                    syncResult = ProfileSyncResult.Failure(
                        reason = "Izin akses Firestore ditolak (PERMISSION_DENIED).",
                        firestoreCode = FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ),
                    onRetry = { retried = true },
                    onSignOut = { signedOut = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Gagal Memuat Profil Akun").assertIsDisplayed()
        composeRule.onNodeWithText("uid_test_99").assertIsDisplayed()
        composeRule.onNodeWithText("ai-studio-android-simlabtk-db").assertIsDisplayed()
        composeRule.onNodeWithText("PERMISSION_DENIED").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sync_diag_copy").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_sync_diag_retry").performClick()
        composeRule.onNodeWithTag("btn_sync_diag_sign_out").performClick()

        assertTrue(retried)
        assertTrue(signedOut)
    }

    @Test
    fun authSyncDiagnosticsScreen_showsTimeoutAndOfflineExplanation() {
        composeRule.setContent {
            SimlabTheme {
                AuthSyncDiagnosticsScreen(
                    uid = "uid_timeout",
                    email = "staf@smk.sch.id",
                    isEmailVerified = false,
                    firestoreDatabaseId = "ai-studio-android-simlabtk-db",
                    isOnline = false,
                    syncResult = ProfileSyncResult.Timeout,
                    onRetry = {},
                    onSignOut = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("TIMEOUT (>12s)").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_sync_diag_message").assertIsDisplayed()
    }

    @Test
    fun clientUpdateRequiredScreen_showsUpdatePromptAndPolicyDetails() {
        composeRule.setContent {
            SimlabTheme {
                ClientUpdateRequiredScreen(
                    policy = ClientVersionPolicy(
                        minSupportedVersionCode = 16,
                        latestVersionCode = 17,
                        message = "Versi lama tidak kompatibel dengan skema aturan baru.",
                        updateUrl = "https://github.com/example/simlab/releases"
                    ),
                    currentVersionCode = 14,
                    currentVersionName = "3.3"
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("txt_client_update_message").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_client_policy_update").assertIsDisplayed()
        composeRule.onNodeWithText("Versi terpasang: v3.3 (code 14)").assertIsDisplayed()
    }

    @Test
    fun tamperedAppScreen_showsMissingBuildCertificateReason() {
        composeRule.setContent {
            SimlabTheme {
                TamperedAppScreen(
                    integrityStatus = AppIntegrityStatus(
                        isTrusted = false,
                        failureReason = AppIntegrityFailureReason.MISSING_BUILD_CERTIFICATE,
                        expectedSha256Prefix = "",
                        installedSha256Prefix = "c659e4498da9"
                    )
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Sertifikat rilis tidak dikonfigurasi saat build").assertIsDisplayed()
        composeRule.onNodeWithTag("txt_integrity_installed_prefix").assertIsDisplayed()
    }

    @Test
    fun tamperedAppScreen_showsMismatchAnd12CharSha256Prefixes() {
        composeRule.setContent {
            SimlabTheme {
                TamperedAppScreen(
                    integrityStatus = AppIntegrityStatus(
                        isTrusted = false,
                        failureReason = AppIntegrityFailureReason.SIGNATURE_MISMATCH,
                        expectedSha256Prefix = "c659e4498da9",
                        installedSha256Prefix = "deadbeef1234"
                    )
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tanda tangan tidak cocok").assertIsDisplayed()
        composeRule.onNodeWithText("SHA-256 diharapkan (12 awal): c659e4498da9").assertIsDisplayed()
        composeRule.onNodeWithText("SHA-256 terpasang (12 awal): deadbeef1234").assertIsDisplayed()
    }

    @Test
    fun logoutConfirmDialog_showsLoadingIndicatorAndBlocksActionsWhenSigningOut() {
        var confirmCalls = 0
        var dismissCalls = 0

        composeRule.setContent {
            SimlabTheme {
                LogoutConfirmDialog(
                    userEmail = "toolman@smk.sch.id",
                    isSigningOut = true,
                    onConfirmLogout = { confirmCalls++ },
                    onDismiss = { dismissCalls++ }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("logout_loading_indicator").assertIsDisplayed()
        composeRule.onNodeWithText("Sedang keluar...").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_logout").assertIsNotEnabled()
        composeRule.onNodeWithTag("btn_dismiss_confirm_action").assertIsNotEnabled()
        org.junit.Assert.assertEquals(0, confirmCalls)
        org.junit.Assert.assertEquals(0, dismissCalls)
    }

    @Test
    fun logoutConfirmDialog_allowsConfirmAndDismissWhenIdle() {
        var confirmCalls = 0
        var dismissCalls = 0

        composeRule.setContent {
            SimlabTheme {
                LogoutConfirmDialog(
                    userEmail = "toolman@smk.sch.id",
                    isSigningOut = false,
                    onConfirmLogout = { confirmCalls++ },
                    onDismiss = { dismissCalls++ }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ya, Keluar").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_logout").assertIsEnabled().performClick()
        composeRule.onNodeWithTag("btn_dismiss_confirm_action").assertIsEnabled().performClick()
        org.junit.Assert.assertEquals(1, confirmCalls)
        org.junit.Assert.assertEquals(1, dismissCalls)
    }
}
