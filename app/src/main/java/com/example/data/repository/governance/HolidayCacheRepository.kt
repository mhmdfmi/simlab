package com.example.data.repository.governance

import android.util.Log
import com.example.domain.shared.CachedHolidayDocument
import com.example.domain.shared.CachedHolidayEntry
import com.example.domain.shared.GlobalHolidayCacheStore
import com.example.domain.shared.SchoolCalendarYearBounds
import com.example.util.AppCheckTokenProvider
import com.example.util.AppCheckTokenProvider.withAppCheckHeader
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Repositori cache hari libur Indonesia berbasis Firestore (`holidays_cache/{YEAR}`):
 * - Hanya membaca 2 dokumen maksimum (tahun berjalan & tahun depan) untuk hemat kuota Spark.
 * - Tidak pernah membaca atau meminta data tahun sebelum tahun sekarang.
 * - Seluruh pemanggilan API eksternal berjalan lewat server Vercel (/api/holidays) agar
 *   API_KEY_KALENDER_INDONESIA tidak pernah berada di APK Android.
 */
class HolidayCacheRepository(
    private val db: FirebaseFirestore
) {
    private val collection get() = db.collection(COLLECTION_NAME)

    fun observeAllowedYearCaches(
        referenceYear: Int = SchoolCalendarYearBounds.currentYearWib()
    ): Flow<Map<Int, CachedHolidayDocument>> = callbackFlow {
        val years = SchoolCalendarYearBounds.allowedYears(referenceYear)
        val buffer = mutableMapOf<Int, CachedHolidayDocument>()
        val registrations = mutableListOf<ListenerRegistration>()

        years.forEach { year ->
            val reg = collection.document(year.toString())
                .addSnapshotListener { snap, error ->
                    if (error != null) {
                        Log.w(TAG, "Gagal memantau holidays_cache/$year: ${error.message}")
                        return@addSnapshotListener
                    }
                    val parsed = snap?.let { parseSnapshot(it, year) }
                    if (parsed != null) {
                        buffer[year] = parsed
                    } else {
                        buffer.remove(year)
                    }
                    val snapshotMap = buffer.toMap()
                    GlobalHolidayCacheStore.replaceAll(snapshotMap)
                    trySend(snapshotMap)
                }
            registrations.add(reg)
        }

        awaitClose {
            registrations.forEach { runCatching { it.remove() } }
        }
    }

    suspend fun getCachedYear(
        year: Int,
        referenceYear: Int = SchoolCalendarYearBounds.currentYearWib()
    ): Result<CachedHolidayDocument?> = runCatching {
        if (!SchoolCalendarYearBounds.isYearAllowed(year, referenceYear)) {
            throw IllegalArgumentException(
                "Akses kalender tahun $year dikunci. Hanya tahun $referenceYear dan ${referenceYear + 1} yang diizinkan."
            )
        }
        val snap = collection.document(year.toString()).get().await()
        val parsed = parseSnapshot(snap, year)
        if (parsed != null) {
            GlobalHolidayCacheStore.upsert(parsed)
        }
        parsed
    }.onFailure { err ->
        if (err is CancellationException) throw err
    }

    suspend fun syncYearFromServer(
        backendBaseUrl: String,
        year: Int,
        forceRefresh: Boolean = false,
        referenceYear: Int = SchoolCalendarYearBounds.currentYearWib()
    ): Result<CachedHolidayDocument> = withContext(Dispatchers.IO) {
        if (!SchoolCalendarYearBounds.isYearAllowed(year, referenceYear)) {
            return@withContext Result.failure(
                IllegalArgumentException(
                    "Akses kalender tahun $year dikunci. Hanya tahun $referenceYear dan ${referenceYear + 1} yang dapat disinkronkan."
                )
            )
        }
        val cleanBase = PushDispatcherConfig.normalizeUrl(backendBaseUrl)
        if (!PushDispatcherConfig.isAllowedBackendUrl(cleanBase)) {
            return@withContext Result.failure(
                IllegalStateException(
                    "URL server backend Vercel belum diatur atau tidak valid. Atur URL di Pengaturan Sistem."
                )
            )
        }

        val idToken = if (forceRefresh) {
            val token = try {
                Firebase.auth.currentUser?.getIdToken(false)?.await()?.token.orEmpty()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ""
            }
            if (token.isBlank()) {
                return@withContext Result.failure(
                    IllegalStateException("Sesi login diperlukan untuk menyegarkan kalender dari API.")
                )
            }
            token
        } else {
            ""
        }

        var appCheckOutcome = AppCheckTokenProvider.getTokenOutcome(forceRefresh = false)

        fun buildRequest(activeIdToken: String, activeAppCheckToken: String?): Request {
            val builder = Request.Builder()
                .header("Accept", "application/json")
                .withAppCheckHeader(activeAppCheckToken)
            return if (forceRefresh) {
                val payload = JSONObject()
                    .put("year", year)
                    .put("refresh", true)
                    .toString()
                builder
                    .url("$cleanBase/api/holidays")
                    .header("Authorization", "Bearer $activeIdToken")
                    .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                    .build()
            } else {
                builder
                    .url("$cleanBase/api/holidays?year=$year")
                    .get()
                    .build()
            }
        }

        return@withContext try {
            var responseCode: Int
            var rawBody: String
            var isSuccessful: Boolean
            httpClient.newCall(buildRequest(idToken, appCheckOutcome.token)).execute().use { response ->
                responseCode = response.code
                isSuccessful = response.isSuccessful
                rawBody = response.body?.string().orEmpty()
            }

            if (responseCode == 401) {
                val refreshedIdToken = if (forceRefresh) {
                    try {
                        Firebase.auth.currentUser?.getIdToken(true)?.await()?.token.orEmpty().ifBlank { idToken }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        idToken
                    }
                } else {
                    ""
                }
                val refreshedAppCheck = AppCheckTokenProvider.getTokenOutcome(forceRefresh = true)
                val tokenChanged = (forceRefresh && refreshedIdToken != idToken) ||
                    (!refreshedAppCheck.token.isNullOrBlank() && refreshedAppCheck.token != appCheckOutcome.token)
                if (refreshedAppCheck.token != null || appCheckOutcome.token == null) {
                    appCheckOutcome = refreshedAppCheck
                }
                if (tokenChanged) {
                    httpClient.newCall(buildRequest(refreshedIdToken, refreshedAppCheck.token ?: appCheckOutcome.token)).execute().use { response ->
                        responseCode = response.code
                        isSuccessful = response.isSuccessful
                        rawBody = response.body?.string().orEmpty()
                    }
                }
            }

            val json = runCatching { JSONObject(rawBody.ifBlank { "{}" }) }.getOrElse { JSONObject() }
            if (!isSuccessful || !json.optBoolean("ok", false)) {
                val baseMsg = json.optString("error", "").ifBlank {
                    "Server mengembalikan HTTP $responseCode."
                }
                val serverMsg = AppCheckTokenProvider.enrichErrorIfAppCheck(
                    serverCode = json.optString("code", ""),
                    serverMessage = baseMsg,
                    failureReason = appCheckOutcome.failureReason
                )
                return@withContext Result.failure(IllegalStateException(serverMsg))
            }
            val doc = parseServerJson(json, year)
                ?: return@withContext Result.failure(
                    IllegalStateException("Format respons server /api/holidays tidak dikenali.")
                )
            GlobalHolidayCacheStore.upsert(doc)
            Result.success(doc)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun syncAllAllowedYears(
        backendBaseUrl: String,
        forceRefresh: Boolean = false,
        referenceYear: Int = SchoolCalendarYearBounds.currentYearWib()
    ): Result<List<CachedHolidayDocument>> {
        val years = SchoolCalendarYearBounds.allowedYears(referenceYear)
        val collected = mutableListOf<CachedHolidayDocument>()
        var lastError: Throwable? = null
        years.forEach { year ->
            syncYearFromServer(backendBaseUrl, year, forceRefresh, referenceYear)
                .onSuccess { collected.add(it) }
                .onFailure { lastError = it }
        }
        return if (collected.isNotEmpty()) {
            Result.success(collected)
        } else {
            Result.failure(lastError ?: IllegalStateException("Gagal menyinkronkan kalender libur."))
        }
    }

    companion object {
        const val COLLECTION_NAME = "holidays_cache"
        private const val TAG = "HolidayCacheRepository"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        private val httpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(8, TimeUnit.SECONDS)
                .readTimeout(14, TimeUnit.SECONDS)
                .writeTimeout(10, TimeUnit.SECONDS)
                .callTimeout(18, TimeUnit.SECONDS)
                .build()
        }

        internal fun parseSnapshot(snap: DocumentSnapshot, expectedYear: Int): CachedHolidayDocument? {
            if (!snap.exists()) return null
            val data = snap.data ?: return null
            val year = (data["year"] as? Number)?.toInt() ?: expectedYear
            if (year != expectedYear) return null
            val provider = (data["provider"] as? String).orEmpty().ifBlank { "apiindonesia" }
            val updatedAt = (data["updatedAt"] as? String).orEmpty()
            val rawList = data["holidays"] as? List<*> ?: return null
            val entries = rawList.mapNotNull { item ->
                val map = item as? Map<*, *> ?: return@mapNotNull null
                val date = (map["date"] as? String)?.trim().orEmpty()
                val name = (map["name"] as? String)?.trim().orEmpty()
                val isJoint = (map["isJointLeave"] as? Boolean) ?: false
                if (date.isBlank() || name.isBlank()) null
                else CachedHolidayEntry(date = date, name = name, isJointLeave = isJoint)
            }
            if (entries.isEmpty()) return null
            return CachedHolidayDocument(
                year = year,
                provider = provider,
                updatedAt = updatedAt,
                holidays = entries,
                cacheStatus = "fresh"
            )
        }

        internal fun parseServerJson(json: JSONObject, expectedYear: Int): CachedHolidayDocument? {
            val year = json.optInt("year", expectedYear)
            if (year != expectedYear) return null
            val provider = json.optString("provider", "apiindonesia").ifBlank { "apiindonesia" }
            val updatedAt = json.optString("updatedAt", "")
            val cacheStatus = json.optString("cacheStatus", "updated").ifBlank { "updated" }
            val warning = if (json.isNull("warning")) "" else json.optString("warning", "")
            val arr: JSONArray = json.optJSONArray("holidays") ?: return null
            val entries = buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val date = obj.optString("date", "").trim()
                    val name = obj.optString("name", "").trim()
                    val isJoint = obj.optBoolean("isJointLeave", false)
                    if (date.isNotBlank() && name.isNotBlank()) {
                        add(CachedHolidayEntry(date = date, name = name, isJointLeave = isJoint))
                    }
                }
            }
            if (entries.isEmpty()) return null
            return CachedHolidayDocument(
                year = year,
                provider = provider,
                updatedAt = updatedAt,
                holidays = entries,
                cacheStatus = cacheStatus,
                warning = warning
            )
        }
    }
}
