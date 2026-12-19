package com.example.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.security.MessageDigest

enum class AppIntegrityFailureReason {
    NONE,
    MISSING_BUILD_CERTIFICATE,
    MISSING_PACKAGE_SIGNATURE,
    SIGNATURE_MISMATCH
}

data class AppIntegrityStatus(
    val isTrusted: Boolean,
    val reason: String = "",
    val failureReason: AppIntegrityFailureReason = AppIntegrityFailureReason.NONE,
    val expectedSha256Prefix: String = "",
    val installedSha256Prefix: String = ""
)

object AppIntegrityGuard {
    private const val TAG = "AppIntegrityGuard"
    private const val PREFIX_LENGTH = 12

    fun verifyAppSigningIntegrity(context: Context): AppIntegrityStatus {
        if (BuildConfig.DEBUG) {
            return AppIntegrityStatus(isTrusted = true)
        }
        val installedCerts = getSigningCertSha256List(context)
        return verifyHashes(
            isDebug = false,
            expectedSha256Raw = BuildConfig.RELEASE_CERT_SHA256,
            installedCerts = installedCerts
        )
    }

    internal fun verifyHashes(
        isDebug: Boolean,
        expectedSha256Raw: String,
        installedCerts: List<String>
    ): AppIntegrityStatus {
        if (isDebug) {
            return AppIntegrityStatus(isTrusted = true)
        }

        val expectedSha256 = normalizeSha256(expectedSha256Raw)
        val normalizedInstalled = installedCerts.map(::normalizeSha256).filter { it.isNotBlank() }
        val expectedPrefix = expectedSha256.take(PREFIX_LENGTH)
        val installedPrefix = normalizedInstalled.firstOrNull()?.take(PREFIX_LENGTH).orEmpty()

        if (expectedSha256.isBlank()) {
            Log.e(TAG, "RELEASE_CERT_SHA256 tidak terkonfigurasi pada build release.")
            return AppIntegrityStatus(
                isTrusted = false,
                reason = "Sertifikat rilis tidak dikonfigurasi saat build.",
                failureReason = AppIntegrityFailureReason.MISSING_BUILD_CERTIFICATE,
                expectedSha256Prefix = "",
                installedSha256Prefix = installedPrefix
            )
        }

        if (normalizedInstalled.isEmpty()) {
            Log.e(TAG, "Tidak dapat membaca sertifikat penandatanganan APK.")
            return AppIntegrityStatus(
                isTrusted = false,
                reason = "Tanda tangan APK tidak ditemukan pada paket aplikasi.",
                failureReason = AppIntegrityFailureReason.MISSING_PACKAGE_SIGNATURE,
                expectedSha256Prefix = expectedPrefix,
                installedSha256Prefix = ""
            )
        }

        val matched = normalizedInstalled.any { it.equals(expectedSha256, ignoreCase = true) }
        return if (matched) {
            AppIntegrityStatus(
                isTrusted = true,
                failureReason = AppIntegrityFailureReason.NONE,
                expectedSha256Prefix = expectedPrefix,
                installedSha256Prefix = expectedPrefix
            )
        } else {
            Log.e(TAG, "APK signing certificate mismatch! ExpectedPrefix=$expectedPrefix, ActualPrefix=$installedPrefix")
            AppIntegrityStatus(
                isTrusted = false,
                reason = "Tanda tangan tidak cocok. Aplikasi ini bukan rilis resmi SIMLAB atau ditandatangani dengan kunci berbeda.",
                failureReason = AppIntegrityFailureReason.SIGNATURE_MISMATCH,
                expectedSha256Prefix = expectedPrefix,
                installedSha256Prefix = installedPrefix
            )
        }
    }

    internal fun normalizeSha256(raw: String): String =
        raw.trim().replace(":", "").replace(" ", "").lowercase()

    @Suppress("DEPRECATION")
    private fun getSigningCertSha256List(context: Context): List<String> {
        return runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo
                if (signingInfo == null) {
                    emptyArray()
                } else if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                ).signatures ?: emptyArray()
            }

            val digest = MessageDigest.getInstance("SHA-256")
            signatures.mapNotNull { sig ->
                runCatching {
                    digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
                }.getOrNull()
            }
        }.getOrDefault(emptyList())
    }
}
