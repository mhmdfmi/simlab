package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.SimlabStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.math.max

data class GitHubReleaseInfo(
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String,
    val remoteBuildNumber: Int?,
    val isPreRelease: Boolean,
    val publishedAt: String = "",
    val sha256SumsUrl: String = ""
)

data class ParsedAppVersion(
    val numericParts: List<Int>,
    val preRelease: String? = null,
    val buildNumber: Int? = null
)

data class ApkDownloadProgress(
    val percent: Int,
    val downloadedBytes: Long,
    val totalBytes: Long
) {
    val isIndeterminate: Boolean
        get() = totalBytes <= 0L || percent < 0
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult
    data class UpToDate(val latestTagName: String? = null) : UpdateCheckResult
    data object NotConfigured : UpdateCheckResult
    data class Error(
        val messageId: String,
        val messageEn: String,
        val cause: Throwable? = null
    ) : UpdateCheckResult {
        fun localizedMessage(language: AppLanguage): String =
            SimlabStrings.pick(language, messageId, messageEn)
    }
}

/**
 * Helper class for checking, downloading, and installing SIMLAB updates from a public GitHub Repository's Releases API.
 *
 * Defaults to [BuildConfig.GITHUB_OWNER] / [BuildConfig.GITHUB_REPO] (configured from secrets/.env or fallback `mhmdfmi/simlab`).
 */
class AppUpdater(
    private val owner: String = resolveDefaultOwner(),
    private val repo: String = resolveDefaultRepo(),
    private val githubApiBaseUrl: String = DEFAULT_GITHUB_API_BASE_URL,
    private val client: OkHttpClient = defaultHttpClient()
) {
    val repositoryUrl: String
        get() = "https://github.com/${owner.trim()}/${repo.trim()}"

    val isConfigured: Boolean
        get() = owner.isNotBlank() &&
            repo.isNotBlank() &&
            !owner.equals("YOUR_GITHUB_OWNER", ignoreCase = true) &&
            !repo.equals("YOUR_GITHUB_REPO", ignoreCase = true)

    fun latestReleaseEndpoint(): String {
        val base = githubApiBaseUrl.trimEnd('/')
        return "$base/repos/${owner.trim()}/${repo.trim()}/releases/latest"
    }

    fun releasesHistoryEndpoint(limit: Int = MAX_RELEASE_HISTORY): String {
        val base = githubApiBaseUrl.trimEnd('/')
        val clamped = limit.coerceIn(1, MAX_RELEASE_HISTORY)
        return "$base/repos/${owner.trim()}/${repo.trim()}/releases?per_page=$clamped"
    }

    suspend fun fetchReleaseHistory(
        context: Context? = null,
        currentVersionName: String = BuildConfig.VERSION_NAME,
        limit: Int = MAX_RELEASE_HISTORY
    ): Result<List<GitHubReleaseInfo>> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.success(emptyList())
        }
        val clampedLimit = limit.coerceIn(1, MAX_RELEASE_HISTORY)
        try {
            val request = Request.Builder()
                .url(releasesHistoryEndpoint(clampedLimit))
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "SIMLAB-Android/$currentVersionName")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val cached = context?.let { getCachedReleaseHistory(it, clampedLimit) }.orEmpty()
                    if (cached.isNotEmpty()) return@withContext Result.success(cached)
                    return@withContext Result.failure(IOException("HTTP ${response.code}"))
                }
                val parsed = parseReleaseHistoryJson(rawBody, clampedLimit)
                if (context != null && parsed.isNotEmpty()) {
                    saveCachedReleaseHistory(context, rawBody)
                }
                Result.success(parsed)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val cached = context?.let { getCachedReleaseHistory(it, clampedLimit) }.orEmpty()
            if (cached.isNotEmpty()) {
                Result.success(cached)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun checkForUpdate(
        currentVersionName: String = BuildConfig.VERSION_NAME,
        currentVersionCode: Int = BuildConfig.VERSION_CODE
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            Log.i(TAG, "GitHub OWNER/REPO placeholder belum dikonfigurasi; pengecekan pembaruan otomatis dilewati.")
            return@withContext UpdateCheckResult.NotConfigured
        }

        try {
            val request = Request.Builder()
                .url(latestReleaseEndpoint())
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .header("User-Agent", "SIMLAB-Android/$currentVersionName")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext mapHttpError(response.code, rawBody)
                }

                val release = parseLatestReleaseJson(rawBody)
                    ?: return@withContext UpdateCheckResult.Error(
                        messageId = "Rilis GitHub ditemukan, tetapi tidak memiliki berkas .apk yang dapat diunduh.",
                        messageEn = "A GitHub release was found, but it has no downloadable .apk asset."
                    )

                val isNewer = isRemoteVersionNewer(
                    remoteTagName = release.tagName,
                    remoteReleaseName = release.releaseName,
                    remoteReleaseBody = release.releaseNotes,
                    currentVersionName = currentVersionName,
                    currentVersionCode = currentVersionCode
                )

                if (isNewer) {
                    UpdateCheckResult.UpdateAvailable(release)
                } else {
                    UpdateCheckResult.UpToDate(latestTagName = release.tagName)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: UnknownHostException) {
            Log.w(TAG, "Tidak ada koneksi internet saat mengecek pembaruan", e)
            UpdateCheckResult.Error(
                messageId = "Tidak dapat terhubung ke server GitHub. Periksa koneksi internet Anda.",
                messageEn = "Unable to connect to GitHub. Please check your internet connection.",
                cause = e
            )
        } catch (e: SocketTimeoutException) {
            Log.w(TAG, "Timeout saat mengecek pembaruan", e)
            UpdateCheckResult.Error(
                messageId = "Koneksi ke server pembaruan habis waktu (timeout). Coba lagi nanti.",
                messageEn = "Connection to the update server timed out. Please try again later.",
                cause = e
            )
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mengecek pembaruan aplikasi", e)
            UpdateCheckResult.Error(
                messageId = "Gagal memeriksa pembaruan: ${e.localizedMessage ?: "Kesalahan tidak diketahui"}",
                messageEn = "Failed to check for updates: ${e.localizedMessage ?: "Unknown error"}",
                cause = e
            )
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createInstallPermissionIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            )
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
    }

    internal fun isAllowedUpdateUrl(rawUrl: String): Boolean {
        val parsed = rawUrl.trim().toHttpUrlOrNull() ?: return false
        val baseParsed = githubApiBaseUrl.trim().toHttpUrlOrNull()
        val isLocalTestBase = baseParsed != null &&
            baseParsed.host in setOf("127.0.0.1", "localhost")
        if (isLocalTestBase && parsed.host in setOf("127.0.0.1", "localhost")) {
            return true
        }
        if (!parsed.isHttps) return false
        val host = parsed.host.lowercase()
        return host == "github.com" ||
            host == "api.github.com" ||
            host == "objects.githubusercontent.com" ||
            host == "release-assets.githubusercontent.com" ||
            host.endsWith(".githubusercontent.com")
    }

    private fun fetchExpectedSha256(
        sha256SumsUrl: String,
        apkFileName: String,
        fallbackDownloadUrl: String
    ): Result<String> {
        if (sha256SumsUrl.isBlank()) {
            return Result.failure(
                SecurityException("Rilis tidak menyertakan berkas verifikasi SHA256SUMS.txt.")
            )
        }
        if (!isAllowedUpdateUrl(sha256SumsUrl)) {
            return Result.failure(
                SecurityException("URL SHA256SUMS.txt tidak berasal dari domain GitHub terpercaya.")
            )
        }
        val req = Request.Builder()
            .url(sha256SumsUrl)
            .header("Accept", "text/plain")
            .header("User-Agent", "SIMLAB-Android/${BuildConfig.VERSION_NAME}")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            val finalUrl = resp.request.url.toString()
            if (!isAllowedUpdateUrl(finalUrl)) {
                return Result.failure(
                    SecurityException("Pengalihan URL SHA256SUMS.txt mengarah ke host tidak terpercaya.")
                )
            }
            if (!resp.isSuccessful) {
                return Result.failure(
                    IOException("Gagal mengunduh berkas verifikasi SHA256SUMS.txt (HTTP ${resp.code}).")
                )
            }
            val bodyText = resp.body?.string().orEmpty()
            val urlFileName = fallbackDownloadUrl.substringAfterLast('/').substringBefore('?')
            val expected = parseSha256Sums(bodyText, apkFileName.ifBlank { urlFileName })
                ?: parseSha256Sums(bodyText, "app-release.apk")
                ?: return Result.failure(
                    SecurityException("Hash SHA-256 untuk ${apkFileName.ifBlank { "APK" }} tidak ditemukan pada SHA256SUMS.txt.")
                )
            return Result.success(expected)
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        expectedTotalBytes: Long = -1L,
        sha256SumsUrl: String = "",
        apkFileName: String = "",
        expectedSha256Hex: String = "",
        requireChecksumVerification: Boolean = true,
        onProgress: (ApkDownloadProgress) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        var tempFile: File? = null
        try {
            if (!isAllowedUpdateUrl(downloadUrl)) {
                return@withContext Result.failure(
                    SecurityException("URL unduhan APK ditolak karena tidak menggunakan HTTPS GitHub yang sah.")
                )
            }

            val resolvedExpectedSha256 = when {
                expectedSha256Hex.trim().length == 64 -> expectedSha256Hex.trim().lowercase()
                requireChecksumVerification -> {
                    fetchExpectedSha256(
                        sha256SumsUrl = sha256SumsUrl,
                        apkFileName = apkFileName,
                        fallbackDownloadUrl = downloadUrl
                    ).getOrElse { return@withContext Result.failure(it) }
                }
                else -> ""
            }

            val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                ?: return@withContext Result.failure(
                    IOException("Direktori unduhan eksternal aplikasi tidak tersedia.")
                )
            if (!downloadsDir.exists() && !downloadsDir.mkdirs()) {
                return@withContext Result.failure(
                    IOException("Gagal membuat direktori unduhan: ${downloadsDir.absolutePath}")
                )
            }

            val targetFile = File(downloadsDir, UPDATE_APK_FILE_NAME)
            val stagingFile = File(downloadsDir, "$UPDATE_APK_FILE_NAME.part")
            tempFile = stagingFile

            if (stagingFile.exists()) {
                stagingFile.delete()
            }

            val request = Request.Builder()
                .url(downloadUrl)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "SIMLAB-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            var downloadedBytes = 0L
            var serverReportedLength = -1L
            val shaDigest = MessageDigest.getInstance("SHA-256")

            client.newCall(request).execute().use { response ->
                val finalUrl = response.request.url.toString()
                if (!isAllowedUpdateUrl(finalUrl)) {
                    return@withContext Result.failure(
                        SecurityException("Pengalihan unduhan APK menuju host tidak terpercaya.")
                    )
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("Gagal mengunduh APK (HTTP ${response.code}).")
                    )
                }

                val body = response.body
                    ?: return@withContext Result.failure(IOException("Respons unduhan APK kosong."))

                serverReportedLength = body.contentLength()
                val totalBytes = serverReportedLength.takeIf { it > 0L }
                    ?: expectedTotalBytes.takeIf { it > 0L }
                    ?: -1L

                onProgress(
                    ApkDownloadProgress(
                        percent = if (totalBytes > 0L) 0 else -1,
                        downloadedBytes = 0L,
                        totalBytes = totalBytes
                    )
                )

                val buffer = ByteArray(DOWNLOAD_BUFFER_SIZE)
                var lastReportedPercent = -2
                var lastReportTimeMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(stagingFile, false).use { output ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val bytesRead = input.read(buffer)
                            if (bytesRead == -1) break
                            output.write(buffer, 0, bytesRead)
                            shaDigest.update(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead

                            val now = System.currentTimeMillis()
                            val percent = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                -1
                            }
                            val shouldReport = (percent >= 0 && percent != lastReportedPercent) ||
                                (now - lastReportTimeMs >= PROGRESS_THROTTLE_MS)
                            if (shouldReport) {
                                lastReportedPercent = percent
                                lastReportTimeMs = now
                                val snapshot = ApkDownloadProgress(
                                    percent = percent,
                                    downloadedBytes = downloadedBytes,
                                    totalBytes = totalBytes
                                )
                                onProgress(snapshot)
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!stagingFile.exists() || stagingFile.length() <= 0L) {
                stagingFile.delete()
                return@withContext Result.failure(IOException("File APK hasil unduhan kosong atau tidak valid."))
            }

            val expectedSize = serverReportedLength.takeIf { it > 0L } ?: expectedTotalBytes.takeIf { it > 0L } ?: -1L
            if (expectedSize > 0L && downloadedBytes != expectedSize) {
                stagingFile.delete()
                return@withContext Result.failure(
                    IOException("Ukuran berkas APK tidak lengkap ($downloadedBytes/$expectedSize byte).")
                )
            }

            if (resolvedExpectedSha256.isNotBlank()) {
                val actualSha256 = shaDigest.digest().joinToString("") { "%02x".format(it) }
                if (!actualSha256.equals(resolvedExpectedSha256, ignoreCase = true)) {
                    stagingFile.delete()
                    return@withContext Result.failure(
                        SecurityException("Verifikasi SHA-256 APK gagal. Berkas kemungkinan rusak atau telah dimodifikasi.")
                    )
                }
            }

            if (targetFile.exists() && !targetFile.delete()) {
                Log.w(TAG, "Gagal menghapus file APK lama sebelum menimpa; mencoba menimpa langsung.")
            }

            if (!stagingFile.renameTo(targetFile)) {
                stagingFile.inputStream().use { input ->
                    FileOutputStream(targetFile, false).use { output ->
                        input.copyTo(output)
                        output.flush()
                    }
                }
                stagingFile.delete()
            }

            val finalSize = targetFile.length()
            onProgress(
                ApkDownloadProgress(
                    percent = 100,
                    downloadedBytes = finalSize,
                    totalBytes = finalSize
                )
            )

            Result.success(targetFile)
        } catch (ce: CancellationException) {
            tempFile?.delete()
            throw ce
        } catch (e: Exception) {
            tempFile?.delete()
            Log.e(TAG, "Gagal mengunduh file APK pembaruan", e)
            Result.failure(e)
        }
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Result<Intent> {
        return try {
            if (!apkFile.exists() || apkFile.length() <= 0L) {
                return Result.failure(IOException("File APK pembaruan tidak ditemukan."))
            }
            val apkUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            Result.success(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal membuat Intent instalasi APK", e)
            Result.failure(e)
        }
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> {
        val intentResult = buildInstallApkIntent(context, apkFile)
        val intent = intentResult.getOrElse { return Result.failure(it) }
        return try {
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal membuka pemasang APK sistem", e)
            Result.failure(e)
        }
    }

    private fun mapHttpError(code: Int, rawBody: String): UpdateCheckResult.Error {
        Log.w(TAG, "GitHub Releases API mengembalikan HTTP $code: ${rawBody.take(200)}")
        return when (code) {
            404 -> UpdateCheckResult.Error(
                messageId = "Rilis terbaru tidak ditemukan di repository GitHub ($owner/$repo).",
                messageEn = "Latest release not found in GitHub repository ($owner/$repo)."
            )
            403, 429 -> UpdateCheckResult.Error(
                messageId = "Batas permintaan GitHub API tercapai. Silakan coba beberapa saat lagi.",
                messageEn = "GitHub API rate limit exceeded. Please try again later."
            )
            else -> UpdateCheckResult.Error(
                messageId = "Server GitHub merespons dengan kode HTTP $code.",
                messageEn = "GitHub server responded with HTTP status $code."
            )
        }
    }

    companion object {
        private const val TAG = "AppUpdater"
        private const val DEFAULT_GITHUB_API_BASE_URL = "https://api.github.com"
        private const val DOWNLOAD_BUFFER_SIZE = 8 * 1024
        private const val PROGRESS_THROTTLE_MS = 120L

        const val DEFAULT_GITHUB_OWNER = "mhmdfmi"
        const val DEFAULT_GITHUB_REPO = "simlab"
        const val DEFAULT_GITHUB_REPO_URL = "https://github.com/mhmdfmi/simlab"
        const val UPDATE_APK_FILE_NAME = "simlab-update.apk"
        const val APK_MIME_TYPE = "application/vnd.android.package-archive"

        fun parseGitHubOwnerAndRepo(urlOrSlug: String): Pair<String, String>? {
            val cleaned = urlOrSlug.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .trim('/')
                .removeSuffix(".git")
            val parts = cleaned.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null
            return parts[0] to parts[1]
        }

        internal fun resolveDefaultOwner(): String {
            return BuildConfig.GITHUB_OWNER.trim().takeIf { it.isNotEmpty() }
                ?: parseGitHubOwnerAndRepo(BuildConfig.GITHUB_REPO_URL)?.first
                ?: DEFAULT_GITHUB_OWNER
        }

        internal fun resolveDefaultRepo(): String {
            return BuildConfig.GITHUB_REPO.trim().takeIf { it.isNotEmpty() }
                ?: parseGitHubOwnerAndRepo(BuildConfig.GITHUB_REPO_URL)?.second
                ?: DEFAULT_GITHUB_REPO
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        const val MAX_RELEASE_HISTORY = 5
        private const val CHANGELOG_CACHE_PREFS = "simlab_changelog_cache"
        private const val KEY_CHANGELOG_RAW_JSON = "releases_raw_json"

        fun getCachedReleaseHistory(
            context: Context,
            limit: Int = MAX_RELEASE_HISTORY
        ): List<GitHubReleaseInfo> {
            return runCatching {
                val raw = context.applicationContext
                    .getSharedPreferences(CHANGELOG_CACHE_PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_CHANGELOG_RAW_JSON, "")
                    .orEmpty()
                if (raw.isBlank()) emptyList() else parseReleaseHistoryJson(raw, limit)
            }.getOrDefault(emptyList())
        }

        private fun saveCachedReleaseHistory(context: Context, rawJson: String) {
            runCatching {
                context.applicationContext
                    .getSharedPreferences(CHANGELOG_CACHE_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_CHANGELOG_RAW_JSON, rawJson)
                    .apply()
            }
        }

        internal fun parseReleaseHistoryJson(
            rawJson: String,
            limit: Int = MAX_RELEASE_HISTORY
        ): List<GitHubReleaseInfo> {
            if (rawJson.isBlank()) return emptyList()
            val array = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
            val maxItems = limit.coerceIn(1, MAX_RELEASE_HISTORY)
            return buildList {
                for (i in 0 until array.length()) {
                    if (size >= maxItems) break
                    val obj = array.optJSONObject(i) ?: continue
                    if (obj.optBoolean("draft", false)) continue
                    val parsed = parseReleaseObject(obj, requireApkAsset = false) ?: continue
                    add(parsed)
                }
            }
        }

        internal fun parseLatestReleaseJson(rawJson: String): GitHubReleaseInfo? {
            if (rawJson.isBlank()) return null
            val json = JSONObject(rawJson)
            return parseReleaseObject(json, requireApkAsset = true)
        }

        private fun parseReleaseObject(
            json: JSONObject,
            requireApkAsset: Boolean
        ): GitHubReleaseInfo? {
            if (json.optBoolean("draft", false)) return null

            val tagName = json.optString("tag_name").trim()
            val releaseName = json.optString("name").trim()
            val releaseNotes = json.optString("body").trim()
            val htmlUrl = json.optString("html_url").trim()
            val publishedAt = json.optString("published_at").trim().take(10)
            val isPreRelease = json.optBoolean("prerelease", false)

            val assets = json.optJSONArray("assets") ?: JSONArray()
            var fallbackApk: Triple<String, String, Long>? = null
            var preferredApk: Triple<String, String, Long>? = null
            var sha256SumsUrl = ""

            for (i in 0 until assets.length()) {
                val assetObj = assets.optJSONObject(i) ?: continue
                val assetName = assetObj.optString("name").trim()
                val downloadUrl = assetObj.optString("browser_download_url").trim()
                val sizeBytes = assetObj.optLong("size", -1L)

                if (assetName.equals("SHA256SUMS.txt", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    sha256SumsUrl = downloadUrl
                } else if (assetName.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    val candidate = Triple(downloadUrl, assetName, sizeBytes)
                    if (fallbackApk == null) {
                        fallbackApk = candidate
                    }
                    if (!assetName.equals("app-release.apk", ignoreCase = true) && preferredApk == null) {
                        preferredApk = candidate
                    }
                }
            }

            val selectedApk = preferredApk ?: fallbackApk
            if (requireApkAsset && selectedApk == null) return null
            val effectiveTag = tagName.ifBlank { releaseName }
            if (effectiveTag.isBlank()) return null

            return GitHubReleaseInfo(
                tagName = effectiveTag,
                releaseName = releaseName.ifBlank { effectiveTag },
                releaseNotes = releaseNotes,
                apkDownloadUrl = selectedApk?.first.orEmpty(),
                apkFileName = selectedApk?.second.orEmpty(),
                apkSizeBytes = selectedApk?.third ?: -1L,
                htmlUrl = htmlUrl,
                remoteBuildNumber = extractBuildNumber(tagName, releaseName, releaseNotes),
                isPreRelease = isPreRelease,
                publishedAt = publishedAt,
                sha256SumsUrl = sha256SumsUrl
            )
        }

        internal fun parseSha256Sums(sumsContent: String, apkFileName: String): String? {
            if (sumsContent.isBlank()) return null
            val targetName = apkFileName.substringAfterLast('/').trim()
            val regex = Regex("^([a-fA-F0-9]{64})\\s+\\*?(.+)$")
            sumsContent.lineSequence().forEach { line ->
                val match = regex.matchEntire(line.trim()) ?: return@forEach
                val hashHex = match.groupValues[1].lowercase()
                val fileEntry = match.groupValues[2].trim().substringAfterLast('/')
                if (targetName.isBlank() || fileEntry.equals(targetName, ignoreCase = true)) {
                    return hashHex
                }
            }
            return null
        }

        internal fun extractBuildNumber(
            tagName: String,
            releaseName: String = "",
            releaseBody: String = ""
        ): Int? {
            val combinedHeader = "$tagName $releaseName"
            val plusMatch = Regex("\\+(?:build[._-]?)?(\\d+)", RegexOption.IGNORE_CASE)
                .find(combinedHeader)
            plusMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

            val dashBuildMatch = Regex("[-_](?:build|b)[._-]?(\\d+)\\b", RegexOption.IGNORE_CASE)
                .find(combinedHeader)
            dashBuildMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

            val parenBuildMatch = Regex("\\((?:build\\s*)?(\\d+)\\)", RegexOption.IGNORE_CASE)
                .find(combinedHeader)
            parenBuildMatch?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }

            val metadataSource = "$combinedHeader\n$releaseBody"
            val explicitCodeMatch = Regex(
                "(?:versionCode|version_code|build(?:\\s*(?:number|no|code))?)\\s*[:=]\\s*`?(\\d+)`?",
                RegexOption.IGNORE_CASE
            ).find(metadataSource)
            return explicitCodeMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        internal fun parseVersion(
            rawVersion: String,
            fallbackBuildNumber: Int? = null
        ): ParsedAppVersion {
            val cleaned = rawVersion.trim()
                .replaceFirst(Regex("^[vV](?=\\d)"), "")
                .trim()
            if (cleaned.isBlank()) {
                return ParsedAppVersion(emptyList(), buildNumber = fallbackBuildNumber)
            }

            var parsedBuild: Int? = null
            var working = cleaned

            val parenMatch = Regex("\\s*\\((?:build\\s*)?(\\d+)\\)\\s*$", RegexOption.IGNORE_CASE)
                .find(working)
            if (parenMatch != null) {
                parsedBuild = parenMatch.groupValues[1].toIntOrNull()
                working = working.removeRange(parenMatch.range).trim()
            }

            val plusIndex = working.indexOf('+')
            if (plusIndex >= 0) {
                val buildPart = working.substring(plusIndex + 1).trim()
                val buildDigits = Regex("(\\d+)").find(buildPart)?.groupValues?.getOrNull(1)?.toIntOrNull()
                if (parsedBuild == null) {
                    parsedBuild = buildDigits
                }
                working = working.substring(0, plusIndex).trim()
            }

            val dashIndex = working.indexOf('-')
            var preRelease: String? = null
            if (dashIndex >= 0) {
                val suffix = working.substring(dashIndex + 1).trim()
                working = working.substring(0, dashIndex).trim()
                val pureBuildSuffix = Regex("^(?:build|b)[._-]?(\\d+)$", RegexOption.IGNORE_CASE)
                    .matchEntire(suffix)
                if (pureBuildSuffix != null) {
                    if (parsedBuild == null) {
                        parsedBuild = pureBuildSuffix.groupValues[1].toIntOrNull()
                    }
                } else if (suffix.isNotBlank()) {
                    preRelease = suffix
                }
            }

            val numericParts = working.split('.')
                .mapNotNull { segment ->
                    val digits = segment.trim().takeWhile { it.isDigit() }
                    digits.toIntOrNull()
                }

            return ParsedAppVersion(
                numericParts = numericParts,
                preRelease = preRelease,
                buildNumber = parsedBuild ?: fallbackBuildNumber
            )
        }

        fun isRemoteVersionNewer(
            remoteTagName: String,
            remoteReleaseName: String = "",
            remoteReleaseBody: String = "",
            currentVersionName: String = BuildConfig.VERSION_NAME,
            currentVersionCode: Int = BuildConfig.VERSION_CODE
        ): Boolean {
            val remoteBuild = extractBuildNumber(remoteTagName, remoteReleaseName, remoteReleaseBody)
            val remoteRaw = remoteTagName.ifBlank { remoteReleaseName }
            val remote = parseVersion(remoteRaw, fallbackBuildNumber = remoteBuild)
            val current = parseVersion(
                currentVersionName,
                fallbackBuildNumber = currentVersionCode.takeIf { it > 0 }
            )

            if (remote.numericParts.isEmpty() || current.numericParts.isEmpty()) {
                return false
            }

            val segmentCount = max(remote.numericParts.size, current.numericParts.size)
            for (index in 0 until segmentCount) {
                val r = remote.numericParts.getOrElse(index) { 0 }
                val c = current.numericParts.getOrElse(index) { 0 }
                if (r != c) {
                    return r > c
                }
            }

            val remotePre = remote.preRelease
            val currentPre = current.preRelease
            if (remotePre == null && currentPre != null) return true
            if (remotePre != null && currentPre == null) return false
            if (remotePre != null && currentPre != null && !remotePre.equals(currentPre, ignoreCase = true)) {
                return comparePreRelease(remotePre, currentPre) > 0
            }

            val effectiveCurrentBuild = if (currentVersionCode > 0) currentVersionCode else current.buildNumber
            val effectiveRemoteBuild = remote.buildNumber
            if (effectiveRemoteBuild != null && effectiveCurrentBuild != null) {
                return effectiveRemoteBuild > effectiveCurrentBuild
            }

            return false
        }

        private fun comparePreRelease(remotePre: String, currentPre: String): Int {
            val rParts = remotePre.split('.', '-')
            val cParts = currentPre.split('.', '-')
            val len = max(rParts.size, cParts.size)
            for (i in 0 until len) {
                if (i >= rParts.size) return -1
                if (i >= cParts.size) return 1
                val rPart = rParts[i]
                val cPart = cParts[i]
                val rNum = rPart.toIntOrNull()
                val cNum = cPart.toIntOrNull()
                val cmp = when {
                    rNum != null && cNum != null -> rNum.compareTo(cNum)
                    rNum != null -> -1 // SemVer 2.0.0: numeric identifiers have lower precedence than non-numeric
                    cNum != null -> 1
                    else -> rPart.compareTo(cPart, ignoreCase = true)
                }
                if (cmp != 0) return cmp
            }
            return 0
        }

        fun formatByteSize(bytes: Long): String {
            if (bytes <= 0L) return "0 KB"
            val kb = bytes / 1024.0
            if (kb < 1024.0) return String.format(java.util.Locale.US, "%.0f KB", kb)
            val mb = kb / 1024.0
            return String.format(java.util.Locale.US, "%.1f MB", mb)
        }
    }
}
