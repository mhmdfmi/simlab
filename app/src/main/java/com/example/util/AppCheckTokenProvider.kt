package com.example.util

import android.util.Log
import com.example.BuildConfig
import com.google.firebase.appcheck.FirebaseAppCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import okhttp3.Request

data class AppCheckTokenOutcome(
    val token: String?,
    val failureReason: String? = null
)

object AppCheckTokenProvider {

    const val HEADER_NAME = "X-Firebase-AppCheck"
    private const val TAG = "AppCheckTokenProvider"
    private val APP_CHECK_ERROR_CODES = setOf(
        "APP_CHECK_REQUIRED",
        "APP_CHECK_INVALID",
        "APP_CHECK_UNAVAILABLE"
    )

    suspend fun getToken(forceRefresh: Boolean = false): String? {
        return getTokenOutcome(forceRefresh).token
    }

    suspend fun getTokenOutcome(forceRefresh: Boolean = false): AppCheckTokenOutcome {
        return try {
            val token = FirebaseAppCheck.getInstance()
                .getAppCheckToken(forceRefresh)
                .await()
                .token
                .trim()
            if (token.isNotBlank()) {
                AppCheckTokenOutcome(token = token)
            } else {
                val reason = "Token App Check kosong dari provider ${activeProviderLabel()}."
                Log.w(TAG, "$reason (forceRefresh=$forceRefresh)")
                AppCheckTokenOutcome(token = null, failureReason = reason)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val reason = formatFailureReason(e)
            Log.w(TAG, "Gagal mengambil token App Check (forceRefresh=$forceRefresh): $reason")
            AppCheckTokenOutcome(token = null, failureReason = reason)
        }
    }

    fun enrichErrorIfAppCheck(
        serverCode: String,
        serverMessage: String,
        failureReason: String?
    ): String {
        val cleanCode = serverCode.trim().uppercase()
        val cleanDetail = failureReason?.trim().orEmpty()
        if (cleanCode !in APP_CHECK_ERROR_CODES || cleanDetail.isBlank()) {
            return serverMessage
        }
        return "$serverMessage (Detail Android: $cleanDetail)"
    }

    fun Request.Builder.withAppCheckHeader(token: String?): Request.Builder {
        if (!token.isNullOrBlank()) {
            header(HEADER_NAME, token)
        }
        return this
    }

    private fun activeProviderLabel(): String {
        return if (BuildConfig.DEBUG) "Debug" else "Play Integrity"
    }

    private fun formatFailureReason(error: Exception): String {
        val raw = error.message
            .orEmpty()
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(180)
        val lower = raw.lowercase()
        val provider = activeProviderLabel()
        return when {
            lower.contains("unrecognized") || lower.contains("attestation") || lower.contains("403") -> {
                if (BuildConfig.DEBUG) {
                    "Token Debug App Check belum terdaftar di Firebase Console ($raw)."
                } else {
                    "Play Integrity menolak APK sideload / sertifikat belum dikenali Google Play ($raw)."
                }
            }
            lower.contains("too many attempts") || lower.contains("429") -> {
                "Terlalu banyak permintaan token $provider, coba lagi nanti."
            }
            lower.contains("network") || lower.contains("unable to resolve") || lower.contains("timeout") -> {
                "Koneksi ke layanan App Check ($provider) gagal: $raw"
            }
            lower.contains("no appcheckprovider") || lower.contains("not installed") -> {
                "Provider App Check ($provider) belum terinisialisasi."
            }
            raw.isNotBlank() -> "$provider gagal: $raw"
            else -> "$provider gagal (${error::class.java.simpleName})."
        }
    }
}
