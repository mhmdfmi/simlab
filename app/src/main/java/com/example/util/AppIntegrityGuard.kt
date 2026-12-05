package com.example.util

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.example.BuildConfig
import java.security.MessageDigest

data class AppIntegrityStatus(
    val isTrusted: Boolean,
    val reason: String = ""
)

object AppIntegrityGuard {
    private const val TAG = "AppIntegrityGuard"

    fun verifyAppSigningIntegrity(context: Context): AppIntegrityStatus {
        if (BuildConfig.DEBUG) {
            return AppIntegrityStatus(isTrusted = true)
        }
        val expectedSha256 = BuildConfig.RELEASE_CERT_SHA256
            .trim()
            .replace(":", "")
            .lowercase()
        if (expectedSha256.isBlank()) {
            Log.e(TAG, "RELEASE_CERT_SHA256 tidak terkonfigurasi pada build release.")
            return AppIntegrityStatus(
                isTrusted = false,
                reason = "Sertifikat rilis resmi tidak terkonfigurasi pada aplikasi ini."
            )
        }

        val installedCerts = getSigningCertSha256List(context)
        if (installedCerts.isEmpty()) {
            Log.e(TAG, "Tidak dapat membaca sertifikat penandatanganan APK.")
            return AppIntegrityStatus(
                isTrusted = false,
                reason = "Integritas tanda tangan aplikasi tidak dapat diverifikasi."
            )
        }

        val matched = installedCerts.any { it.equals(expectedSha256, ignoreCase = true) }
        return if (matched) {
            AppIntegrityStatus(isTrusted = true)
        } else {
            Log.e(TAG, "APK signing certificate mismatch! Expected=$expectedSha256, Actual=$installedCerts")
            AppIntegrityStatus(
                isTrusted = false,
                reason = "Aplikasi ini bukan rilis resmi SIMLAB atau telah dimodifikasi ulang."
            )
        }
    }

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
