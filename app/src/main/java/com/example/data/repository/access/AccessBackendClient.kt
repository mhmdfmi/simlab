package com.example.data.repository.access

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
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import com.example.data.model.access.UserInvitation
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.governance.SystemConfigRepository
import com.example.util.AppCheckTokenProvider
import com.example.util.AppCheckTokenProvider.withAppCheckHeader

object AccessBackendClient {

    private const val TAG = "AccessBackendClient"
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    suspend fun resolveBackendBaseUrl(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): String {
        val appContext = context.applicationContext
        val cfg = SystemConfigRepository(db).getPushDispatcherConfigFast(appContext)
        return cfg.normalizedBaseUrl.ifBlank {
            PushDispatcherConfig.resolveWithBuildDefault("")
        }
    }

    suspend fun claimCompletedInviteByEmail(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): Result<Boolean> {
        val body = JSONObject().put("mode", "claim_by_email")
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/complete-invite",
            payload = body
        ).map { json ->
            json.optBoolean("claimed", false)
        }
    }

    suspend fun approveAccessRequest(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context),
        targetUid: String,
        role: String,
        majorId: String,
        majorCode: String,
        assignedLabIds: List<String>
    ): Result<Unit> {
        val body = JSONObject()
            .put("action", "approve")
            .put("targetUid", targetUid)
            .put("role", role)
            .put("assignedMajorId", majorId)
            .put("assignedMajorCode", majorCode)
            .put("assignedLabIds", JSONArray(assignedLabIds))
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { Unit }
    }

    suspend fun rejectAccessRequest(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context),
        targetUid: String,
        reason: String = ""
    ): Result<Unit> {
        val body = JSONObject()
            .put("action", "reject")
            .put("targetUid", targetUid)
            .put("reason", reason)
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { Unit }
    }

    suspend fun deleteUserAccount(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context),
        targetUid: String
    ): Result<Unit> {
        val body = JSONObject()
            .put("action", "delete_user")
            .put("targetUid", targetUid)
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { Unit }
    }

    suspend fun expireSelfRequest(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): Result<Boolean> {
        val body = JSONObject().put("action", "expire_self")
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { json ->
            json.optBoolean("expiredDeleted", false)
        }
    }

    suspend fun cleanupExpiredRequests(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context)
    ): Result<Int> {
        val body = JSONObject().put("action", "cleanup")
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { json ->
            json.optInt("deletedCount", 0)
        }
    }

    suspend fun sendInviteEmailFallback(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context),
        email: String,
        continueUrl: String
    ): Result<Unit> {
        val body = JSONObject()
            .put("action", "send_invite_email")
            .put("email", email.trim().lowercase())
            .put("continueUrl", continueUrl.trim())
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { Unit }
    }

    suspend fun createAndSendInvitation(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context),
        email: String,
        role: String,
        assignedMajorId: String,
        assignedMajorCode: String,
        assignedLabIds: List<String>,
        positionHint: String,
        operatorName: String,
        baseUrl: String
    ): Result<UserInvitation> {
        val body = JSONObject()
            .put("action", "create_and_send_invite")
            .put("email", email.trim().lowercase())
            .put("role", role.trim().lowercase())
            .put("assignedMajorId", assignedMajorId.trim())
            .put("assignedMajorCode", assignedMajorCode.trim().uppercase())
            .put("assignedLabIds", JSONArray(assignedLabIds))
            .put("positionHint", positionHint.trim())
            .put("operatorName", operatorName.trim())
            .put("baseUrl", baseUrl.trim())
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { json ->
            val inv = json.optJSONObject("invitation")
                ?: throw IllegalStateException("Respons undangan dari server tidak lengkap.")
            val labsArr = inv.optJSONArray("assignedLabIds")
            val parsedLabs = buildList {
                if (labsArr != null) {
                    for (i in 0 until labsArr.length()) {
                        val item = labsArr.optString(i).trim()
                        if (item.isNotBlank()) add(item)
                    }
                }
            }
            UserInvitation(
                id = inv.optString("id"),
                email = inv.optString("email"),
                role = inv.optString("role"),
                assignedMajorId = inv.optString("assignedMajorId"),
                assignedMajorCode = inv.optString("assignedMajorCode"),
                assignedLabIds = parsedLabs,
                positionHint = inv.optString("positionHint"),
                status = inv.optString("status", UserInvitation.STATUS_INVITED),
                invitedByUid = inv.optString("invitedByUid"),
                invitedByName = inv.optString("invitedByName"),
                inviteUrl = inv.optString("inviteUrl"),
                claimedUid = inv.optString("claimedUid"),
                expiresAtMs = inv.optLong("expiresAtMs", 0L)
            )
        }
    }

    suspend fun resendInvitation(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context),
        inviteId: String
    ): Result<Unit> {
        val body = JSONObject()
            .put("action", "resend_invite")
            .put("inviteId", inviteId.trim())
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { Unit }
    }

    suspend fun revokeInvitation(
        context: Context,
        db: FirebaseFirestore = FirestoreProvider.getFirestore(context),
        inviteId: String,
        email: String = ""
    ): Result<Unit> {
        val body = JSONObject()
            .put("action", "revoke_invite")
            .put("inviteId", inviteId.trim())
            .put("email", email.trim().lowercase())
        return postAuthenticatedJson(
            context = context,
            db = db,
            path = "/api/access-requests",
            payload = body
        ).map { Unit }
    }

    private suspend fun postAuthenticatedJson(
        context: Context,
        db: FirebaseFirestore,
        path: String,
        payload: JSONObject
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        val baseUrl = resolveBackendBaseUrl(context, db)
        if (!PushDispatcherConfig.isAllowedBackendUrl(baseUrl)) {
            return@withContext Result.failure(
                IllegalStateException("URL server Vercel belum dikonfigurasi atau tidak masuk daftar domain backend resmi.")
            )
        }

        val currentUser = Firebase.auth.currentUser
            ?: return@withContext Result.failure(IllegalStateException("Sesi login Firebase tidak aktif."))

        val token = runCatching { currentUser.getIdToken(false).await().token }.getOrNull().orEmpty()
        if (token.isBlank()) {
            return@withContext Result.failure(IllegalStateException("Token autentikasi Firebase tidak tersedia."))
        }
        var appCheckOutcome = AppCheckTokenProvider.getTokenOutcome(forceRefresh = false)

        return@withContext try {
            var response = executePost("$baseUrl$path", payload.toString(), token, appCheckOutcome.token)
            if (response.code == 401) {
                val refreshedIdToken = runCatching { currentUser.getIdToken(true).await().token }
                    .getOrNull()
                    .orEmpty()
                    .ifBlank { token }
                val refreshedAppCheck = AppCheckTokenProvider.getTokenOutcome(forceRefresh = true)
                val tokenChanged = refreshedIdToken != token ||
                    (!refreshedAppCheck.token.isNullOrBlank() && refreshedAppCheck.token != appCheckOutcome.token)
                if (refreshedAppCheck.token != null || appCheckOutcome.token == null) {
                    appCheckOutcome = refreshedAppCheck
                }
                if (tokenChanged) {
                    response = executePost(
                        "$baseUrl$path",
                        payload.toString(),
                        refreshedIdToken,
                        refreshedAppCheck.token ?: appCheckOutcome.token
                    )
                }
            }
            if (response.isSuccessful) {
                Result.success(response.json ?: JSONObject())
            } else {
                val baseMessage = response.errorMessage.ifBlank { "HTTP ${response.code}" }
                val message = AppCheckTokenProvider.enrichErrorIfAppCheck(
                    serverCode = response.errorCode,
                    serverMessage = baseMessage,
                    failureReason = appCheckOutcome.failureReason
                )
                Log.w(TAG, "Request $path gagal (${response.code}/${response.errorCode}): $message")
                Result.failure(IllegalStateException(message))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menghubungi backend Vercel ($path)", e)
            Result.failure(
                IllegalStateException("Gagal menghubungi server Vercel: ${e.message ?: "kesalahan jaringan"}")
            )
        }
    }

    private data class HttpOutcome(
        val code: Int,
        val isSuccessful: Boolean,
        val json: JSONObject?,
        val errorMessage: String,
        val errorCode: String
    )

    private fun executePost(
        url: String,
        jsonBody: String,
        idToken: String,
        appCheckToken: String?
    ): HttpOutcome {
        val request = Request.Builder()
            .url(url)
            .post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
            .header("Authorization", "Bearer $idToken")
            .withAppCheckHeader(appCheckToken)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .build()

        httpClient.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            val json = runCatching { JSONObject(raw.ifBlank { "{}" }) }.getOrNull()
            val err = json?.optString("error").orEmpty().ifBlank { "HTTP ${response.code}" }
            val errCode = json?.optString("code").orEmpty()
            return HttpOutcome(
                code = response.code,
                isSuccessful = response.isSuccessful,
                json = json,
                errorMessage = err,
                errorCode = errCode
            )
        }
    }
}
