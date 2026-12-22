package com.example.data.repository.notification

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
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
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.governance.SystemConfigRepository
import com.example.util.AppCheckTokenProvider
import com.example.util.AppCheckTokenProvider.withAppCheckHeader

data class PushBackendHealth(
    val reachabilityOk: Boolean,
    val adminConfigured: Boolean,
    val projectId: String,
    val databaseId: String,
    val message: String,
    val firestoreOk: Boolean = true,
    val firestoreError: String = ""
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
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .build()
    }

    suspend fun checkHealth(
        baseUrl: String,
        expectedProjectId: String = "",
        expectedDatabaseId: String = ""
    ): Result<PushBackendHealth> = withContext(Dispatchers.IO) {
        val cleanBase = PushDispatcherConfig.normalizeUrl(baseUrl)
        if (!PushDispatcherConfig.isAllowedBackendUrl(cleanBase)) {
            return@withContext Result.failure(
                IllegalArgumentException("URL server harus memakai https:// dan termasuk domain backend resmi (*.vercel.app / *.run.app).")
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
                    val hint = if (response.code == 404) {
                        "HTTP 404: Endpoint /api/health tidak ditemukan. Di Vercel Settings, ubah Root Directory ke 'vercel-push-backend' lalu Redeploy."
                    } else {
                        "Server merespons HTTP ${response.code}. Pastikan root directory Vercel diarahkan ke 'vercel-push-backend'."
                    }
                    return@withContext Result.failure(IllegalStateException(hint))
                }
                val json = JSONObject(rawBody.ifBlank { "{}" })
                val ok = json.optBoolean("ok", false)
                val adminConfigured = json.optBoolean("adminConfigured", false)
                val firestoreOk = if (json.has("firestoreOk")) json.optBoolean("firestoreOk", false) else adminConfigured
                val firestoreError = json.optString("firestoreError", "")
                val projectId = json.optString("projectId", "")
                val databaseId = json.optString("databaseId", "")

                var message = json.optString("message", "").ifBlank {
                    if (adminConfigured) "Server push siap digunakan." else "FIREBASE_SERVICE_ACCOUNT_JSON belum diisi di Vercel."
                }
                var effectiveAdminOk = adminConfigured && firestoreOk
                if (expectedProjectId.isNotBlank() && projectId.isNotBlank() && !projectId.equals(expectedProjectId, ignoreCase = true)) {
                    effectiveAdminOk = false
                    message = "Project ID Service Account Vercel ('$projectId') berbeda dengan project Firebase aplikasi ('$expectedProjectId')."
                } else if (expectedDatabaseId.isNotBlank() && databaseId.isNotBlank() && databaseId != expectedDatabaseId) {
                    effectiveAdminOk = false
                    message = "Database ID Vercel ('$databaseId') berbeda dengan Firestore aplikasi ('$expectedDatabaseId')."
                }

                Result.success(
                    PushBackendHealth(
                        reachabilityOk = ok,
                        adminConfigured = effectiveAdminOk,
                        projectId = projectId,
                        databaseId = databaseId,
                        message = message,
                        firestoreOk = firestoreOk,
                        firestoreError = firestoreError
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Tidak dapat menjangkau server Vercel: ${e.message ?: "kesalahan jaringan"}")
            )
        }
    }

    suspend fun sendTestPushToSelf(
        context: Context,
        rawUrlOverride: String? = null,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): Result<String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefsRepo = ReminderPreferencesRepository(appContext)
        val cleanBase = if (!rawUrlOverride.isNullOrBlank()) {
            PushDispatcherConfig.normalizeUrl(rawUrlOverride)
        } else {
            SystemConfigRepository(db).getPushDispatcherConfigFast(appContext).normalizedBaseUrl
        }
        if (!PushDispatcherConfig.isAllowedBackendUrl(cleanBase)) {
            return@withContext Result.failure(
                IllegalArgumentException("URL server push Vercel harus memakai https:// dan termasuk domain resmi aplikasi.")
            )
        }

        val currentUser = Firebase.auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Pengguna belum masuk ke akun Google."))

        val idToken = runCatching { currentUser.getIdToken(false).await().token }.getOrNull().orEmpty()
        if (idToken.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Token autentikasi Firebase belum tersedia."))
        }

        val messaging = runCatching { FirebaseMessaging.getInstance() }.getOrNull()
        @Suppress("DEPRECATION")
        val deviceFcmToken = runCatching { messaging?.token?.await()?.trim() }.getOrNull().orEmpty()
        val personalTopic = "USER_${currentUser.uid}"
        runCatching { messaging?.subscribeToTopic(personalTopic)?.await() }

        val payloadJson = JSONObject()
            .put("mode", "test_self")
            .put("testToken", deviceFcmToken)
            .toString()

        var appCheckOutcome = AppCheckTokenProvider.getTokenOutcome(forceRefresh = false)
        return@withContext try {
            var responseResult = executeRawPost(cleanBase, payloadJson, idToken, appCheckOutcome.token)
            if (responseResult.code == 401) {
                val refreshedIdToken = runCatching { currentUser.getIdToken(true).await().token }
                    .getOrNull()
                    .orEmpty()
                    .ifBlank { idToken }
                val refreshedAppCheck = AppCheckTokenProvider.getTokenOutcome(forceRefresh = true)
                val tokenChanged = refreshedIdToken != idToken ||
                    (!refreshedAppCheck.token.isNullOrBlank() && refreshedAppCheck.token != appCheckOutcome.token)
                if (refreshedAppCheck.token != null || appCheckOutcome.token == null) {
                    appCheckOutcome = refreshedAppCheck
                }
                if (tokenChanged) {
                    responseResult = executeRawPost(
                        cleanBase,
                        payloadJson,
                        refreshedIdToken,
                        refreshedAppCheck.token ?: appCheckOutcome.token
                    )
                }
            }
            if (responseResult.isSuccessful) {
                val json = responseResult.json
                val sentCount = json?.optInt("sentCount", 0) ?: 0
                val tokenSent = json?.optBoolean("tokenSent", false) == true
                val topicSent = json?.optBoolean("topicSent", false) == true
                val msg = buildString {
                    append("Push FCM uji berhasil dikirim server ($sentCount target")
                    if (tokenSent) append(", token perangkat OK")
                    if (topicSent) append(", topik personal OK")
                    append("). Periksa panel notifikasi dalam beberapa detik.")
                }
                prefsRepo.recordPushDispatchOutcome(ok = true, detail = msg)
                Result.success(msg)
            } else {
                val baseDetail = formatHttpError(responseResult.code, responseResult.errorMessage)
                val detail = AppCheckTokenProvider.enrichErrorIfAppCheck(
                    serverCode = responseResult.errorCode,
                    serverMessage = baseDetail,
                    failureReason = appCheckOutcome.failureReason
                )
                prefsRepo.recordPushDispatchOutcome(ok = false, detail = detail)
                Result.failure(IllegalStateException(detail))
            }
        } catch (e: Exception) {
            val detail = "Gagal menghubungi server Vercel: ${e.message ?: "kesalahan jaringan"}"
            prefsRepo.recordPushDispatchOutcome(ok = false, detail = detail)
            Result.failure(IllegalStateException(detail))
        }
    }

    suspend fun dispatchNotification(
        context: Context,
        notifId: String,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): PushDispatchResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefsRepo = ReminderPreferencesRepository(appContext)
        val cleanNotifId = notifId.trim()
        if (cleanNotifId.isBlank()) {
            return@withContext PushDispatchResult.NonRetryableFailure("notifId kosong")
        }

        val config = SystemConfigRepository(db).getPushDispatcherConfigFast(appContext)
        if (!config.isConfigured) {
            prefsRepo.recordPushDispatchOutcome(
                ok = false,
                detail = "Server Push Vercel belum diatur/aktif di Pengaturan Sistem."
            )
            return@withContext PushDispatchResult.NotConfigured
        }

        val currentUser = Firebase.auth.currentUser
            ?: return@withContext PushDispatchResult.RetryableFailure("Pengguna belum terautentikasi")

        val token = runCatching { currentUser.getIdToken(false).await().token }.getOrNull().orEmpty()
        if (token.isBlank()) {
            return@withContext PushDispatchResult.RetryableFailure("Token sesi Firebase belum tersedia")
        }

        val appCheckOutcome = AppCheckTokenProvider.getTokenOutcome(forceRefresh = false)
        val firstAttempt = executePost(config.normalizedBaseUrl, cleanNotifId, token, appCheckOutcome)
        val finalResult = if (firstAttempt is PushDispatchResult.RetryableFailure && firstAttempt.reason.contains("HTTP 401")) {
            val refreshedIdToken = runCatching { currentUser.getIdToken(true).await().token }
                .getOrNull()
                .orEmpty()
                .ifBlank { token }
            val refreshedAppCheck = AppCheckTokenProvider.getTokenOutcome(forceRefresh = true)
            val tokenChanged = refreshedIdToken != token ||
                (!refreshedAppCheck.token.isNullOrBlank() && refreshedAppCheck.token != appCheckOutcome.token)
            if (tokenChanged) {
                executePost(
                    config.normalizedBaseUrl,
                    cleanNotifId,
                    refreshedIdToken,
                    if (refreshedAppCheck.token != null || appCheckOutcome.token == null) refreshedAppCheck else appCheckOutcome
                )
            } else {
                firstAttempt
            }
        } else {
            firstAttempt
        }

        when (finalResult) {
            is PushDispatchResult.Success -> {
                prefsRepo.recordPushDispatchOutcome(
                    ok = true,
                    detail = "Push FCM terkirim (${finalResult.status}, ${finalResult.sentCount} target)"
                )
            }
            is PushDispatchResult.NonRetryableFailure -> {
                prefsRepo.recordPushDispatchOutcome(ok = false, detail = finalResult.reason)
            }
            is PushDispatchResult.RetryableFailure -> {
                prefsRepo.recordPushDispatchOutcome(ok = false, detail = finalResult.reason)
            }
            PushDispatchResult.NotConfigured -> Unit
        }
        finalResult
    }

    suspend fun dispatchProcurementEvent(
        context: Context,
        requestId: String,
        event: String,
        eventKey: String,
        note: String = "",
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): PushDispatchResult = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefsRepo = ReminderPreferencesRepository(appContext)
        val cleanRequestId = requestId.trim()
        val cleanEvent = event.trim().uppercase()
        if (cleanRequestId.isBlank() || cleanEvent.isBlank()) {
            return@withContext PushDispatchResult.NonRetryableFailure("Parameter pengajuan kosong")
        }

        val config = SystemConfigRepository(db).getPushDispatcherConfigFast(appContext)
        if (!config.isConfigured) {
            prefsRepo.recordPushDispatchOutcome(
                ok = false,
                detail = "Server Push Vercel belum diatur/aktif di Pengaturan Sistem."
            )
            return@withContext PushDispatchResult.NotConfigured
        }

        val currentUser = Firebase.auth.currentUser
            ?: return@withContext PushDispatchResult.RetryableFailure("Pengguna belum terautentikasi")

        val token = runCatching { currentUser.getIdToken(false).await().token }.getOrNull().orEmpty()
        if (token.isBlank()) {
            return@withContext PushDispatchResult.RetryableFailure("Token sesi Firebase belum tersedia")
        }

        val payloadJson = JSONObject()
            .put("mode", "procurement_event")
            .put("requestId", cleanRequestId)
            .put("event", cleanEvent)
            .put("eventKey", eventKey.trim().take(64))
            .put("note", note.trim().take(300))
            .toString()

        val appCheckOutcome = AppCheckTokenProvider.getTokenOutcome(forceRefresh = false)
        val firstAttempt = executeJsonDispatch(config.normalizedBaseUrl, payloadJson, token, appCheckOutcome)
        val finalResult = if (firstAttempt is PushDispatchResult.RetryableFailure && firstAttempt.reason.contains("HTTP 401")) {
            val refreshedIdToken = runCatching { currentUser.getIdToken(true).await().token }
                .getOrNull()
                .orEmpty()
                .ifBlank { token }
            val refreshedAppCheck = AppCheckTokenProvider.getTokenOutcome(forceRefresh = true)
            val tokenChanged = refreshedIdToken != token ||
                (!refreshedAppCheck.token.isNullOrBlank() && refreshedAppCheck.token != appCheckOutcome.token)
            if (tokenChanged) {
                executeJsonDispatch(
                    config.normalizedBaseUrl,
                    payloadJson,
                    refreshedIdToken,
                    if (refreshedAppCheck.token != null || appCheckOutcome.token == null) refreshedAppCheck else appCheckOutcome
                )
            } else {
                firstAttempt
            }
        } else {
            firstAttempt
        }

        when (finalResult) {
            is PushDispatchResult.Success -> {
                prefsRepo.recordPushDispatchOutcome(
                    ok = true,
                    detail = "Notifikasi pengajuan terkirim (${finalResult.status}, ${finalResult.sentCount} target)"
                )
            }
            is PushDispatchResult.NonRetryableFailure -> {
                prefsRepo.recordPushDispatchOutcome(ok = false, detail = finalResult.reason)
            }
            is PushDispatchResult.RetryableFailure -> {
                prefsRepo.recordPushDispatchOutcome(ok = false, detail = finalResult.reason)
            }
            PushDispatchResult.NotConfigured -> Unit
        }
        finalResult
    }

    private data class RawPostOutcome(
        val code: Int,
        val isSuccessful: Boolean,
        val json: JSONObject?,
        val errorMessage: String,
        val errorCode: String
    )

    private fun executeRawPost(
        baseUrl: String,
        payloadJson: String,
        idToken: String,
        appCheckToken: String?
    ): RawPostOutcome {
        val request = Request.Builder()
            .url("$baseUrl/api/dispatch-notification")
            .post(payloadJson.toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $idToken")
            .withAppCheckHeader(appCheckToken)
            .header("Content-Type", "application/json")
            .build()
        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(rawBody.ifBlank { "{}" }) }.getOrNull()
            val errMsg = json?.optString("error").orEmpty().ifBlank { "HTTP ${response.code}" }
            val errCode = json?.optString("code").orEmpty()
            return RawPostOutcome(
                code = response.code,
                isSuccessful = response.isSuccessful,
                json = json,
                errorMessage = errMsg,
                errorCode = errCode
            )
        }
    }

    private fun formatHttpError(code: Int, rawError: String): String {
        return when (code) {
            404 -> if (rawError.contains("Notification document not found", ignoreCase = true)) {
                rawError
            } else {
                "HTTP 404: Endpoint Vercel tidak ditemukan. Pastikan Root Directory Vercel adalah 'vercel-push-backend'."
            }
            503 -> "HTTP 503: $rawError"
            else -> "HTTP $code: $rawError"
        }
    }

    private fun executePost(
        baseUrl: String,
        notifId: String,
        idToken: String,
        appCheckOutcome: com.example.util.AppCheckTokenOutcome
    ): PushDispatchResult {
        val payloadJson = JSONObject().put("notifId", notifId).toString()
        return executeJsonDispatch(baseUrl, payloadJson, idToken, appCheckOutcome)
    }

    private fun executeJsonDispatch(
        baseUrl: String,
        payloadJson: String,
        idToken: String,
        appCheckOutcome: com.example.util.AppCheckTokenOutcome
    ): PushDispatchResult {
        return try {
            val outcome = executeRawPost(baseUrl, payloadJson, idToken, appCheckOutcome.token)
            when {
                outcome.isSuccessful -> {
                    val status = outcome.json?.optString("status", "dispatched").orEmpty()
                    val count = outcome.json?.optInt("sentCount", 0) ?: 0
                    PushDispatchResult.Success(status = status, sentCount = count)
                }
                outcome.code == 401 -> {
                    val enriched = AppCheckTokenProvider.enrichErrorIfAppCheck(
                        serverCode = outcome.errorCode,
                        serverMessage = "HTTP 401: ${outcome.errorMessage}",
                        failureReason = appCheckOutcome.failureReason
                    )
                    PushDispatchResult.RetryableFailure(enriched)
                }
                outcome.code in 400..499 -> {
                    val formatted = formatHttpError(outcome.code, outcome.errorMessage)
                    Log.w(TAG, "Dispatch ditolak permanen ($formatted)")
                    PushDispatchResult.NonRetryableFailure(formatted)
                }
                else -> {
                    val formatted = formatHttpError(outcome.code, outcome.errorMessage)
                    PushDispatchResult.RetryableFailure(formatted)
                }
            }
        } catch (e: IOException) {
            PushDispatchResult.RetryableFailure(e.message ?: "Network IO error")
        } catch (e: Exception) {
            PushDispatchResult.RetryableFailure(e.message ?: "Unexpected dispatch error")
        }
    }
}
