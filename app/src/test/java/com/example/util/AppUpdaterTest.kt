package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.provider.Settings
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.ui.components.shared.AppUpdateAlertDialog
import com.example.ui.components.shared.AppUpdateUiState
import com.example.ui.theme.SimlabTheme
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.InetSocketAddress
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdaterTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var server: HttpServer? = null

    @Before
    fun resetFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            (field.get(null) as? MutableMap<*, *>)?.clear()
        }
    }

    @After
    fun tearDown() {
        server?.stop(0)
        server = null
        resetFileProviderCache()
    }

    @Test
    fun isRemoteVersionNewer_comparesSemanticVersionsAndBuildNumbers() {
        assertTrue(AppUpdater.isRemoteVersionNewer("v1.0.1", currentVersionName = "1.0.0", currentVersionCode = 1))
        assertTrue(AppUpdater.isRemoteVersionNewer("v3.4", currentVersionName = "3.3", currentVersionCode = 14))
        assertTrue(AppUpdater.isRemoteVersionNewer("v3.3.1", currentVersionName = "3.3", currentVersionCode = 14))

        assertFalse(AppUpdater.isRemoteVersionNewer("v3.3.0", currentVersionName = "3.3", currentVersionCode = 14))
        assertFalse(AppUpdater.isRemoteVersionNewer("v3.2.9", currentVersionName = "3.3", currentVersionCode = 14))

        // Build code comparison when semver matches
        assertTrue(AppUpdater.isRemoteVersionNewer("v3.3.0+15", currentVersionName = "3.3", currentVersionCode = 14))
        assertFalse(AppUpdater.isRemoteVersionNewer("v3.3.0+14", currentVersionName = "3.3", currentVersionCode = 14))
        assertTrue(
            AppUpdater.isRemoteVersionNewer(
                remoteTagName = "v3.3",
                remoteReleaseBody = "- **Versi:** 3.3 (`versionCode = 15`)",
                currentVersionName = "3.3",
                currentVersionCode = 14
            )
        )

        // Pre-release handling
        assertFalse(AppUpdater.isRemoteVersionNewer("v3.3.0-rc.1", currentVersionName = "3.3", currentVersionCode = 14))
        assertTrue(AppUpdater.isRemoteVersionNewer("v3.4.0-rc.1", currentVersionName = "3.3", currentVersionCode = 14))
    }

    @Test
    fun parseLatestReleaseJson_prefersVersionedApkAssetAndSkipsDrafts() {
        val rawJson = """
            {
              "tag_name": "v3.4",
              "name": "SIMLAB v3.4 (Signed Release)",
              "body": "Perbaikan auto update dan optimasi performa.",
              "html_url": "https://github.com/org/simlab/releases/tag/v3.4",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "SHA256SUMS.txt",
                  "size": 256,
                  "browser_download_url": "https://github.com/org/simlab/releases/download/v3.4/SHA256SUMS.txt"
                },
                {
                  "name": "app-release.apk",
                  "size": 21000000,
                  "browser_download_url": "https://github.com/org/simlab/releases/download/v3.4/app-release.apk"
                },
                {
                  "name": "simlab-v3.4-release.apk",
                  "size": 21000000,
                  "browser_download_url": "https://github.com/org/simlab/releases/download/v3.4/simlab-v3.4-release.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdater.parseLatestReleaseJson(rawJson)
        assertNotNull(parsed)
        assertEquals("v3.4", parsed?.tagName)
        assertEquals("simlab-v3.4-release.apk", parsed?.apkFileName)
        assertEquals(
            "https://github.com/org/simlab/releases/download/v3.4/simlab-v3.4-release.apk",
            parsed?.apkDownloadUrl
        )
        assertEquals("Perbaikan auto update dan optimasi performa.", parsed?.releaseNotes)

        val draftJson = rawJson.replace("\"draft\": false", "\"draft\": true")
        assertNull(AppUpdater.parseLatestReleaseJson(draftJson))
    }

    @Test
    fun defaultConfig_pointsToMhmdfmiSimlabAndGuardRejectsBlankOrPlaceholder() = runTest {
        val defaultUpdater = AppUpdater()
        assertTrue(defaultUpdater.isConfigured)
        assertEquals("https://github.com/mhmdfmi/simlab", defaultUpdater.repositoryUrl)
        assertEquals("https://api.github.com/repos/mhmdfmi/simlab/releases/latest", defaultUpdater.latestReleaseEndpoint())
        assertEquals("mhmdfmi" to "simlab", AppUpdater.parseGitHubOwnerAndRepo("https://github.com/mhmdfmi/simlab"))

        val unconfiguredUpdater = AppUpdater(owner = "YOUR_GITHUB_OWNER", repo = "YOUR_GITHUB_REPO")
        assertFalse(unconfiguredUpdater.isConfigured)
        assertEquals(UpdateCheckResult.NotConfigured, unconfiguredUpdater.checkForUpdate())
    }

    @Test
    fun releaseHistory_isCappedAtFiveLatestReleases() {
        assertEquals(5, AppUpdater.MAX_RELEASE_HISTORY)
        val updater = AppUpdater()
        assertTrue(updater.releasesHistoryEndpoint(limit = 20).endsWith("per_page=5"))
        assertTrue(updater.releasesHistoryEndpoint(limit = 3).endsWith("per_page=3"))

        val sevenReleasesJson = (1..7).joinToString(prefix = "[", postfix = "]") { idx ->
            """
            {
              "tag_name": "v3.5.$idx",
              "name": "SIMLAB v3.5.$idx",
              "body": "Catatan rilis $idx",
              "html_url": "https://github.com/mhmdfmi/simlab/releases/tag/v3.5.$idx",
              "published_at": "2026-12-0${idx}T10:00:00Z",
              "draft": false,
              "prerelease": false,
              "assets": []
            }
            """.trimIndent()
        }

        val parsed = AppUpdater.parseReleaseHistoryJson(sevenReleasesJson, limit = 10)
        assertEquals(5, parsed.size)
        assertEquals("v3.5.1", parsed.first().tagName)
        assertEquals("v3.5.5", parsed.last().tagName)
    }

    @Test
    fun checkForUpdateAndDownloadApk_overwritesExistingFileAndCreatesInstallIntent() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fakeApkBytes = ByteArray(32 * 1024) { (it % 127).toByte() }
        val apkSha256 = MessageDigest.getInstance("SHA-256")
            .digest(fakeApkBytes)
            .joinToString("") { "%02x".format(it) }

        val httpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server = httpServer
        val port = httpServer.address.port

        httpServer.createContext("/repos/simlab-org/simlab-app/releases/latest") { exchange ->
            val payload = """
                {
                  "tag_name": "v3.5.0",
                  "name": "SIMLAB v3.5.0",
                  "body": "Fitur Auto-Update via GitHub Releases",
                  "draft": false,
                  "prerelease": false,
                  "assets": [
                    {
                      "name": "SHA256SUMS.txt",
                      "size": 128,
                      "browser_download_url": "http://127.0.0.1:$port/download/SHA256SUMS.txt"
                    },
                    {
                      "name": "simlab-v3.5.0-release.apk",
                      "size": ${fakeApkBytes.size},
                      "browser_download_url": "http://127.0.0.1:$port/download/simlab-v3.5.0-release.apk"
                    }
                  ]
                }
            """.trimIndent().toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, payload.size.toLong())
            exchange.responseBody.use { it.write(payload) }
        }

        httpServer.createContext("/download/SHA256SUMS.txt") { exchange ->
            val sums = "$apkSha256  simlab-v3.5.0-release.apk\n".toByteArray()
            exchange.responseHeaders.add("Content-Type", "text/plain")
            exchange.sendResponseHeaders(200, sums.size.toLong())
            exchange.responseBody.use { it.write(sums) }
        }

        httpServer.createContext("/download/simlab-v3.5.0-release.apk") { exchange ->
            exchange.responseHeaders.add("Content-Type", "application/vnd.android.package-archive")
            exchange.sendResponseHeaders(200, fakeApkBytes.size.toLong())
            exchange.responseBody.use { it.write(fakeApkBytes) }
        }
        httpServer.start()

        val updater = AppUpdater(
            owner = "simlab-org",
            repo = "simlab-app",
            githubApiBaseUrl = "http://127.0.0.1:$port"
        )
        assertTrue(updater.isConfigured)

        val checkResult = updater.checkForUpdate(currentVersionName = "3.3", currentVersionCode = 14)
        assertTrue(checkResult is UpdateCheckResult.UpdateAvailable)
        val release = (checkResult as UpdateCheckResult.UpdateAvailable).release

        // Pre-seed old APK file to verify overwrite behavior
        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)!!
        downloadsDir.mkdirs()
        val oldApk = File(downloadsDir, AppUpdater.UPDATE_APK_FILE_NAME)
        oldApk.writeText("stale-apk-content")

        val progressSamples = mutableListOf<Int>()
        val downloaded = updater.downloadApk(
            context = context,
            downloadUrl = release.apkDownloadUrl,
            expectedTotalBytes = release.apkSizeBytes,
            sha256SumsUrl = release.sha256SumsUrl,
            apkFileName = release.apkFileName
        ) { progress ->
            progressSamples += progress.percent
        }

        assertTrue(downloaded.isSuccess)
        val downloadedFile = downloaded.getOrThrow()
        assertEquals(AppUpdater.UPDATE_APK_FILE_NAME, downloadedFile.name)
        assertEquals(fakeApkBytes.size.toLong(), downloadedFile.length())
        assertTrue(progressSamples.contains(100))

        // Verify SHA-256 mismatch is rejected
        val mismatchRes = updater.downloadApk(
            context = context,
            downloadUrl = release.apkDownloadUrl,
            expectedTotalBytes = release.apkSizeBytes,
            expectedSha256Hex = "0".repeat(64)
        ) {}
        assertTrue(mismatchRes.isFailure)

        // Verify missing SHA256SUMS.txt fails closed
        val missingSumsRes = updater.downloadApk(
            context = context,
            downloadUrl = release.apkDownloadUrl,
            expectedTotalBytes = release.apkSizeBytes,
            sha256SumsUrl = "",
            apkFileName = release.apkFileName
        ) {}
        assertTrue(missingSumsRes.isFailure)

        // Verify non-allowlisted host / non-HTTPS is rejected
        val prodUpdater = AppUpdater()
        assertFalse(prodUpdater.isAllowedUpdateUrl("https://evil.example.com/update.apk"))
        assertFalse(prodUpdater.isAllowedUpdateUrl("http://github.com/mhmdfmi/simlab/releases/download/v1.0/app.apk"))
        assertTrue(prodUpdater.isAllowedUpdateUrl("https://github.com/mhmdfmi/simlab/releases/download/v1.0/app.apk"))
        assertTrue(prodUpdater.isAllowedUpdateUrl("https://objects.githubusercontent.com/github-production-release-asset/foo.apk"))

        val intentResult = updater.buildInstallApkIntent(context, downloadedFile)
        assertTrue(
            "buildInstallApkIntent failed: ${intentResult.exceptionOrNull()?.stackTraceToString()}",
            intentResult.isSuccess
        )
        val installIntent = intentResult.getOrThrow()
        assertEquals(Intent.ACTION_VIEW, installIntent.action)
        assertEquals(AppUpdater.APK_MIME_TYPE, installIntent.type)
        assertTrue((installIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        assertTrue((installIntent.flags and Intent.FLAG_ACTIVITY_NEW_TASK) != 0)
        assertTrue(installIntent.data.toString().startsWith("content://${context.packageName}.fileprovider/"))

        val permIntent = updater.createInstallPermissionIntent(context)
        assertEquals(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, permIntent.action)
        assertEquals("package:${context.packageName}", permIntent.data.toString())
    }

    @Test
    fun appUpdateAlertDialog_rendersUpdatePromptAndDownloadProgress() {
        val sampleRelease = GitHubReleaseInfo(
            tagName = "v3.5.0",
            releaseName = "SIMLAB v3.5.0",
            releaseNotes = "Menambahkan Auto-Update otomatis dari GitHub Releases.",
            apkDownloadUrl = "https://example.com/simlab-update.apk",
            apkFileName = "simlab-v3.5.0-release.apk",
            apkSizeBytes = 20L * 1024L * 1024L,
            htmlUrl = "https://github.com/org/repo/releases/tag/v3.5.0",
            remoteBuildNumber = 16,
            isPreRelease = false
        )

        var confirmed = 0
        var dismissed = 0

        composeRule.setContent {
            SimlabTheme {
                AppUpdateAlertDialog(
                    state = AppUpdateUiState.UpdateAvailable(sampleRelease),
                    currentVersionName = "3.3",
                    onConfirmUpdate = { confirmed++ },
                    onOpenInstallPermissionSettings = {},
                    onRetryDownload = {},
                    onCancelDownload = {},
                    onDismiss = { dismissed++ }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_app_update_available").assertIsDisplayed()
        composeRule.onNodeWithTag("text_update_release_notes")
            .assertTextContains("Menambahkan Auto-Update", substring = true)
        composeRule.onNodeWithTag("btn_update_now").performClick()
        composeRule.onNodeWithTag("btn_update_later").performClick()
        composeRule.waitForIdle()

        assertEquals(1, confirmed)
        assertEquals(1, dismissed)
    }

    @Test
    fun appUpdateAlertDialog_rendersProgressPercentDuringDownload() {
        val sampleRelease = GitHubReleaseInfo(
            tagName = "v3.5.0",
            releaseName = "SIMLAB v3.5.0",
            releaseNotes = "",
            apkDownloadUrl = "https://example.com/simlab-update.apk",
            apkFileName = "simlab-v3.5.0-release.apk",
            apkSizeBytes = 10L * 1024L * 1024L,
            htmlUrl = "",
            remoteBuildNumber = 16,
            isPreRelease = false
        )

        var cancelled = 0
        composeRule.setContent {
            SimlabTheme {
                AppUpdateAlertDialog(
                    state = AppUpdateUiState.Downloading(
                        release = sampleRelease,
                        progress = ApkDownloadProgress(
                            percent = 64,
                            downloadedBytes = 6_710_886L,
                            totalBytes = 10_485_760L
                        )
                    ),
                    currentVersionName = "3.3",
                    onConfirmUpdate = {},
                    onOpenInstallPermissionSettings = {},
                    onRetryDownload = {},
                    onCancelDownload = { cancelled++ },
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_app_update_progress").assertIsDisplayed()
        composeRule.onNodeWithTag("progress_app_update").assertIsDisplayed()
        composeRule.onNodeWithTag("text_update_progress_percent").assertTextContains("64%")
        composeRule.onNodeWithTag("btn_cancel_update_download").performClick()
        composeRule.waitForIdle()

        assertEquals(1, cancelled)
    }
}
