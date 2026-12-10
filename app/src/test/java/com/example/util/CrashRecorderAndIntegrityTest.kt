package com.example.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CrashRecorderAndIntegrityTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        StartupBreadcrumbs.clear()
        LocalCrashRecorder.clearLastCrash(context)
    }

    @After
    fun tearDown() {
        StartupBreadcrumbs.clear()
        LocalCrashRecorder.clearLastCrash(context)
    }

    @Test
    fun startupBreadcrumbs_retainsLatest50LinesInRingBuffer() {
        repeat(65) { idx ->
            StartupBreadcrumbs.record("step_$idx")
        }
        val lines = StartupBreadcrumbs.snapshotLines()
        assertEquals(50, lines.size)
        assertTrue(lines.first().endsWith("step_15"))
        assertTrue(lines.last().endsWith("step_64"))
    }

    @Test
    fun localCrashRecorder_writesReadsAndClearsCrashFile() {
        StartupBreadcrumbs.record("app.start")
        StartupBreadcrumbs.record("auth.sync")

        val targetFile = LocalCrashRecorder.crashFile(context)
        val boom = IllegalStateException("NullPointerException at TestScreen:42")
        LocalCrashRecorder.writeCrashReport(
            file = targetFile,
            threadName = "main",
            throwable = boom,
            breadcrumbs = StartupBreadcrumbs.snapshotLines(),
            timestampMs = 1_760_000_000_000L
        )

        assertTrue(targetFile.exists())
        val summary = LocalCrashRecorder.readLastCrash(context)
        assertNotNull(summary)
        assertTrue(summary!!.exceptionSummary.contains("IllegalStateException"))
        assertTrue(summary.exceptionSummary.contains("NullPointerException at TestScreen:42"))
        assertTrue(summary.fullReport.contains("app.start"))
        assertTrue(summary.fullReport.contains("auth.sync"))
        assertTrue(summary.appVersionText.isNotBlank())

        assertTrue(LocalCrashRecorder.clearLastCrash(context))
        assertFalse(targetFile.exists())
        assertNull(LocalCrashRecorder.readLastCrash(context))
    }

    @Test
    fun appIntegrityGuard_distinguishesMissingBuildCertificateAndMismatchWithPrefixes() {
        val debugStatus = AppIntegrityGuard.verifyHashes(
            isDebug = true,
            expectedSha256Raw = "",
            installedCerts = emptyList()
        )
        assertTrue(debugStatus.isTrusted)

        val missingBuild = AppIntegrityGuard.verifyHashes(
            isDebug = false,
            expectedSha256Raw = "   ",
            installedCerts = listOf("c659e4498da9bf63ac76d07f48eb0c98b4577b4a169664b746a625f0ea60d4fc")
        )
        assertFalse(missingBuild.isTrusted)
        assertEquals(AppIntegrityFailureReason.MISSING_BUILD_CERTIFICATE, missingBuild.failureReason)
        assertEquals("", missingBuild.expectedSha256Prefix)
        assertEquals("c659e4498da9", missingBuild.installedSha256Prefix)

        val missingPkgSig = AppIntegrityGuard.verifyHashes(
            isDebug = false,
            expectedSha256Raw = "C6:59:E4:49:8D:A9:BF:63:AC:76:D0:7F:48:EB:0C:98:B4:57:7B:4A:16:96:64:B7:46:A6:25:F0:EA:60:D4:FC",
            installedCerts = emptyList()
        )
        assertFalse(missingPkgSig.isTrusted)
        assertEquals(AppIntegrityFailureReason.MISSING_PACKAGE_SIGNATURE, missingPkgSig.failureReason)
        assertEquals("c659e4498da9", missingPkgSig.expectedSha256Prefix)

        val mismatch = AppIntegrityGuard.verifyHashes(
            isDebug = false,
            expectedSha256Raw = "C6:59:E4:49:8D:A9:BF:63:AC:76:D0:7F:48:EB:0C:98:B4:57:7B:4A:16:96:64:B7:46:A6:25:F0:EA:60:D4:FC",
            installedCerts = listOf("deadbeef1234567890abcdefdeadbeef1234567890abcdefdeadbeef12345678")
        )
        assertFalse(mismatch.isTrusted)
        assertEquals(AppIntegrityFailureReason.SIGNATURE_MISMATCH, mismatch.failureReason)
        assertEquals("c659e4498da9", mismatch.expectedSha256Prefix)
        assertEquals("deadbeef1234", mismatch.installedSha256Prefix)

        val valid = AppIntegrityGuard.verifyHashes(
            isDebug = false,
            expectedSha256Raw = "C6:59:E4:49:8D:A9:BF:63:AC:76:D0:7F:48:EB:0C:98:B4:57:7B:4A:16:96:64:B7:46:A6:25:F0:EA:60:D4:FC",
            installedCerts = listOf("c659e4498da9bf63ac76d07f48eb0c98b4577b4a169664b746a625f0ea60d4fc")
        )
        assertTrue(valid.isTrusted)
        assertEquals(AppIntegrityFailureReason.NONE, valid.failureReason)
    }
}
