package com.example.data.repository

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class PushBackendHealth(
    val reachabilityOk: Boolean,
    val adminConfigured: Boolean,
    val projectId: String,
    val databaseId: String,
    val message: String
)

sealed interface PushDispatchResult {
    data class Success(val status: String, val sentCount: Int) : PushDispatchResult
    data object NotConfigured : PushDispatchResult
    data class NonRetryableFailure(val reason: String) : PushDispatchResult
    data class RetryableFailure(val reason: String) : PushDispatchResult
}

object PushDispatcherClient {

    private const val TAG = "PushDispatcherClient"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    suspend fun checkHealth(baseUrl: String): Result<PushBackendHealth> = withContext(Dispatchers.IO) {
        val cleanBase = baseUrl.trim().trimEnd('/')
        if (!cleanBase.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(
                IllegalArgumentException("URL server harus diawali https:// (contoh: https://simlab-push.vercel.app)")
            )
        }
        return@withContext try {
            val request = Request.Builder()
                .url("$cleanBase/api/health")
                .get()
                .header("Accept", "application/json")
                .build()

            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Server merespons HTTP ${response.code}. Pastikan root directory Vercel diarahkan ke 'vercel-push-backend'.")
                    )
                }
                val json = JSONObject(rawBody.ifBlank { "{}" })
                val ok = json.optBoolean("ok", false)
                val adminConfigured = json.optBoolean("adminConfigured", false)
                val projectId = json.optString("projectId", "")
                val databaseId = json.optString("databaseId", "")
                val message = json.optString("message", "").ifBlank {
                    if (adminConfigured) "Server push siap digunakan." else "FIREBASE_SERVICE_ACCOUNT_JSON belum diisi di Vercel."
                }
                Result.success(
                    PushBackendHealth(
                        reachabilityOk = ok,
                        adminConfigured = adminConfigured,
                        projectId = projectId,
                        databaseId = databaseId,
                        message = message
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Tidak dapat menjangkau server Vercel: ${e.message ?: "kesalahan jaringan"}")
            )
        }
    }

    suspend fun dispatchNotification(
        context: Context,
        notifId: String,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): PushDispatchResult = withContext(Dispatchers.IO) {
        val cleanNotifId = notifId.trim()
        if (cleanNotifId.isBlank()) {
            return@withContext PushDispatchResult.NonRetryableFailure("notifId kosong")
        }

        val config = SystemConfigRepository(db).getPushDispatcherConfigFast(context.applicationContext)
        if (!config.isConfigured) {
            return@withContext PushDispatchResult.NotConfigured
        }

        val currentUser = Firebase.auth.currentUser
            ?: return@withContext PushDispatchResult.RetryableFailure("Pengguna belum terautentikasi")

        val token = runCatching { currentUser.getIdToken(false).await().token }.getOrNull().orEmpty()
        if (token.isBlank()) {
            return@withContext PushDispatchResult.RetryableFailure("Token sesi Firebase belum tersedia")
        }

        val firstAttempt = executePost(config.normalizedBaseUrl, cleanNotifId, token)
        if (firstAttempt is PushDispatchResult.RetryableFailure && firstAttempt.reason.contains("HTTP 401")) {
            val refreshed = runCatching { currentUser.getIdToken(true).await().token }.getOrNull().orEmpty()
            if (refreshed.isNotBlank() && refreshed != token) {
                return@withContext executePost(config.normalizedBaseUrl, cleanNotifId, refreshed)
            }
        }
        firstAttempt
    }

    private fun executePost(
        baseUrl: String,
        notifId: String,
        idToken: String
    ): PushDispatchResult {
        val payloadJson = JSONObject().put("notifId", notifId).toString()
        val request = Request.Builder()
            .url("$baseUrl/api/dispatch-notification")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $idToken")
            .header("Content-Type", "application/json")
            .build()

        return try {
            httpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                val json = runCatching { JSONObject(rawBody.ifBlank { "{}" }) }.getOrNull()
                when {
                    response.isSuccessful -> {
                        val status = json?.optString("status", "dispatched").orEmpty()
                        val count = json?.optInt("sentCount", 0) ?: 0
                        PushDispatchResult.Success(status = status, sentCount = count)
                    }
                    response.code == 401 -> {
                        PushDispatchResult.RetryableFailure("HTTP 401: ${json?.optString("error") ?: "Unauthorized"}")
                    }
                    response.code in 400..499 -> {
                        val errMsg = json?.optString("error").orEmpty().ifBlank { "HTTP ${response.code}" }
                        Log.w(TAG, "Dispatch ditolak permanen ($errMsg)")
                        PushDispatchResult.NonRetryableFailure(errMsg)
                    }
                    else -> {
                        val errMsg = json?.optString("error").orEmpty().ifBlank { "HTTP ${response.code}" }
                        PushDispatchResult.RetryableFailure(errMsg)
                    }
                }
            }
        } catch (e: IOException) {
            PushDispatchResult.RetryableFailure(e.message ?: "Network IO error")
        } catch (e: Exception) {
            PushDispatchResult.RetryableFailure(e.message ?: "Unexpected dispatch error")
        }
    }
}
