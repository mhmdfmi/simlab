package com.example.data.repository.governance

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.util.ScheduleTimeUtils
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

import com.example.domain.shared.AcademicSemesterCalendar

data class SystemGeneralInfo(
    val schoolName: String = DEFAULT_SCHOOL_NAME,
    val appTitle: String = DEFAULT_APP_TITLE,
    val npsn: String = "",
    val schoolAddress: String = "",
    val city: String = "Cileungsi, Kab. Bogor",
    val schoolPhone: String = "",
    val schoolEmail: String = "",
    val principalName: String = "",
    val academicYear: String = AcademicSemesterCalendar.resolveNow().academicYear,
    val semester: String = AcademicSemesterCalendar.resolveNow().semester,
    val semesterMode: String = AcademicSemesterCalendar.MODE_AUTO,
    val timeZoneId: String = "Asia/Jakarta",
    val updatedByName: String = ""
) {
    val isAutoSemester: Boolean
        get() = AcademicSemesterCalendar.normalizeMode(semesterMode) == AcademicSemesterCalendar.MODE_AUTO

    fun resolvedSemester(nowMs: Long = System.currentTimeMillis()): AcademicSemesterCalendar.ResolvedSemester =
        AcademicSemesterCalendar.resolveEffective(
            semesterMode = semesterMode,
            manualAcademicYear = academicYear,
            manualSemester = semester,
            nowMs = nowMs,
            timeZoneId = timeZoneId
        )

    val timeZoneDisplay: String
        get() = when (timeZoneId) {
            "Asia/Makassar" -> "WITA (UTC+8)"
            "Asia/Jayapura" -> "WIT (UTC+9)"
            else -> "WIB (UTC+7)"
        }

    val shortZoneTag: String
        get() = when (timeZoneId) {
            "Asia/Makassar" -> "WITA"
            "Asia/Jayapura" -> "WIT"
            else -> "WIB"
        }

    companion object {
        const val DEFAULT_SCHOOL_NAME = "SMK Muhammadiyah 2 Cileungsi"
        const val DEFAULT_APP_TITLE = "SIMLAB"
        val SUPPORTED_TIMEZONES = listOf(
            "Asia/Jakarta" to "WIB — Waktu Indonesia Barat (UTC+7)",
            "Asia/Makassar" to "WITA — Waktu Indonesia Tengah (UTC+8)",
            "Asia/Jayapura" to "WIT — Waktu Indonesia Timur (UTC+9)"
        )
        val SUPPORTED_SEMESTERS = listOf("Ganjil", "Genap")
    }
}

data class SchoolOperationalHours(
    val startTime: String = "07:00",
    val endTime: String = "16:00",
    val workDays: List<String> = ScheduleTimeUtils.WORK_DAYS,
    val updatedByName: String = ""
)

data class PushDispatcherConfig(
    val endpointUrl: String = "",
    val enabled: Boolean = true,
    val updatedByName: String = ""
) {
    val normalizedBaseUrl: String
        get() = normalizeUrl(endpointUrl)

    val isConfigured: Boolean
        get() = enabled && isAllowedBackendUrl(normalizedBaseUrl)

    companion object {
        private val IPV4_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

        fun normalizeUrl(raw: String): String {
            var clean = raw.trim().trimEnd('/')
            val suffixes = listOf(
                "/api/dispatch-notification",
                "/api/health",
                "/api"
            )
            for (suffix in suffixes) {
                if (clean.endsWith(suffix, ignoreCase = true)) {
                    clean = clean.dropLast(suffix.length).trimEnd('/')
                }
            }
            return clean
        }

        fun isAllowedBackendUrl(
            rawUrl: String,
            buildDefaultUrl: String = BuildConfig.DEFAULT_VERCEL_BACKEND_URL
        ): Boolean {
            val clean = normalizeUrl(rawUrl)
            if (clean.isBlank() || clean.length > 300) return false
            val uri = runCatching { java.net.URI(clean) }.getOrNull() ?: return false
            if (!uri.scheme.equals("https", ignoreCase = true)) return false
            if (uri.userInfo != null || uri.rawQuery != null || uri.rawFragment != null) return false
            if (uri.port != -1 && uri.port != 443) return false
            val host = uri.host?.trim()?.lowercase()?.trimEnd('.') ?: return false
            if (host.isBlank() || host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
                return false
            }
            if (IPV4_REGEX.matches(host) || host.contains(":")) return false

            val defaultNormalized = normalizeUrl(buildDefaultUrl)
            if (defaultNormalized.isNotBlank()) {
                val defaultHost = runCatching { java.net.URI(defaultNormalized).host?.trim()?.lowercase()?.trimEnd('.') }
                    .getOrNull()
                if (!defaultHost.isNullOrBlank()) {
                    return host == defaultHost
                }
            }
            return host.endsWith(".vercel.app") || host.endsWith(".run.app") || host.endsWith(".cloudfunctions.net")
        }

        fun resolveWithBuildDefault(
            configuredUrl: String,
            buildDefaultUrl: String = BuildConfig.DEFAULT_VERCEL_BACKEND_URL
        ): String {
            val primary = normalizeUrl(configuredUrl)
            if (primary.isNotBlank() && isAllowedBackendUrl(primary, buildDefaultUrl)) return primary
            return normalizeUrl(buildDefaultUrl)
        }
    }
}

data class ClientVersionPolicy(
    val minSupportedVersionCode: Int = 1,
    val latestVersionCode: Int = BuildConfig.VERSION_CODE,
    val message: String = "",
    val updateUrl: String = DEFAULT_UPDATE_URL,
    val updatedByName: String = ""
) {
    val hasValidHttpsUpdateUrl: Boolean
        get() = isValidHttpsUpdateUrl(updateUrl)

    fun isUpdateRequired(currentVersionCode: Int = BuildConfig.VERSION_CODE): Boolean =
        minSupportedVersionCode >= 1 && currentVersionCode < minSupportedVersionCode

    companion object {
        val DEFAULT_UPDATE_URL: String
            get() = "${BuildConfig.GITHUB_REPO_URL}/releases"

        private val HTTPS_URL_REGEX = Regex("^https://[a-zA-Z0-9.-]+(:[0-9]{1,5})?(/.*)?$")

        fun isValidHttpsUpdateUrl(url: String): Boolean {
            val clean = url.trim()
            if (clean.length < 8 || clean.length > 500) return false
            if (!HTTPS_URL_REGEX.matches(clean)) return false
            val uri = runCatching { java.net.URI(clean) }.getOrNull() ?: return false
            val host = uri.host?.trim()?.lowercase().orEmpty()
            return uri.scheme.equals("https", ignoreCase = true) &&
                host.isNotBlank() &&
                host != "localhost" &&
                !host.endsWith(".local") &&
                !host.endsWith(".internal")
        }
    }
}

data class SystemAppState(
    val isDummyCleaned: Boolean = false,
    val operationalHours: SchoolOperationalHours = SchoolOperationalHours()
)

class SystemConfigRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val appStateDoc = db.collection("system_config").document("app_state")
    private val brandingDoc = db.collection("system_config").document("branding")
    private val pushDispatcherDoc = db.collection("system_config").document("push_dispatcher")
    private val generalInfoDoc = db.collection("system_config").document("general_info")
    private val clientPolicyDoc = db.collection("system_config").document("client_policy")

    fun observeIsDummyCleaned(): Flow<Boolean> {
        return appStateDoc.snapshots()
            .map { snapshot -> snapshot.getBoolean("isDummyCleaned") == true }
            .catch { error ->
                Log.w("SystemConfigRepo", "Gagal memantau status system_config: ${error.message}")
                emit(false)
            }
    }

    fun observeAppState(): Flow<SystemAppState> {
        return appStateDoc.snapshots()
            .map { snapshot ->
                val isCleaned = snapshot.getBoolean("isDummyCleaned") == true
                val startTime = snapshot.getString("schoolStartTime")?.takeIf { it.isNotBlank() } ?: "07:00"
                val endTime = snapshot.getString("schoolEndTime")?.takeIf { it.isNotBlank() } ?: "16:00"
                @Suppress("UNCHECKED_CAST")
                val rawDays = (snapshot.get("workDays") as? List<*>)?.mapNotNull { it?.toString() }
                    ?.takeIf { it.isNotEmpty() } ?: ScheduleTimeUtils.WORK_DAYS
                val updatedByName = snapshot.getString("updatedByName") ?: ""
                SystemAppState(
                    isDummyCleaned = isCleaned,
                    operationalHours = SchoolOperationalHours(
                        startTime = startTime,
                        endTime = endTime,
                        workDays = rawDays,
                        updatedByName = updatedByName
                    )
                )
            }
            .catch { error ->
                Log.w("SystemConfigRepo", "Gagal memantau SystemAppState: ${error.message}")
                emit(SystemAppState())
            }
    }

    /**
     * Membaca status pembersihan data dummy dari server cloud.
     * Jika server tidak dapat dijangkau (offline), kembalikan `true` agar sistem
     * tidak pernah menyuntikkan ulang data dummy secara keliru saat offline.
     */
    suspend fun isDummyCleanedFromCloud(): Boolean {
        return try {
            val serverSnap = appStateDoc.get(Source.SERVER).await()
            serverSnap.getBoolean("isDummyCleaned") == true
        } catch (e: Exception) {
            Log.w("SystemConfigRepo", "Server unreachable saat cek isDummyCleaned, lewati seeding: ${e.message}")
            true
        }
    }

    suspend fun getSchoolOperationalHoursOnce(
        throwOnAuthError: Boolean = false,
        forceRefresh: Boolean = false
    ): SchoolOperationalHours {
        return try {
            val snap = FirestoreQueryUtils.getDocumentCacheFirstWithTtl(
                docRef = appStateDoc,
                logTag = "SystemConfigRepo",
                documentPath = "system_config/app_state",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            val startTime = snap.getString("schoolStartTime")?.takeIf { it.isNotBlank() } ?: "07:00"
            val endTime = snap.getString("schoolEndTime")?.takeIf { it.isNotBlank() } ?: "16:00"
            @Suppress("UNCHECKED_CAST")
            val rawDays = (snap.get("workDays") as? List<*>)?.mapNotNull { it?.toString() }
                ?.takeIf { it.isNotEmpty() } ?: ScheduleTimeUtils.WORK_DAYS
            SchoolOperationalHours(
                startTime = startTime,
                endTime = endTime,
                workDays = rawDays,
                updatedByName = snap.getString("updatedByName") ?: ""
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            Log.w(
                "SystemConfigRepo",
                "Gagal membaca jam operasional sekolah [code=$codeName, cat=$category, op=GET, path=system_config/app_state]: ${e.message}"
            )
            if (throwOnAuthError && category.isAuthOrPermission) {
                throw e
            }
            SchoolOperationalHours()
        }
    }

    suspend fun updateSchoolOperationalHours(
        startTime: String,
        endTime: String,
        workDays: List<String>,
        actorId: String,
        actorName: String
    ): Result<Unit> {
        return try {
            val startMin = ScheduleTimeUtils.parseTimeMinutes(startTime)
                ?: return Result.failure(IllegalArgumentException("Format jam buka tidak valid (gunakan HH:mm, mis. 07:00)."))
            val endMin = ScheduleTimeUtils.parseTimeMinutes(endTime)
                ?: return Result.failure(IllegalArgumentException("Format jam tutup tidak valid (gunakan HH:mm, mis. 16:00)."))
            if (endMin <= startMin) {
                return Result.failure(IllegalArgumentException("Jam selesai operasional harus lebih besar dari jam mulai."))
            }
            val validDays = workDays.ifEmpty { ScheduleTimeUtils.WORK_DAYS }

            val payload = mapOf(
                "schoolStartTime" to ScheduleTimeUtils.formatMinutes(startMin),
                "schoolEndTime" to ScheduleTimeUtils.formatMinutes(endMin),
                "workDays" to validDays,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            appStateDoc.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SystemConfigRepo", "Gagal menyimpan jam operasional sekolah", e)
            Result.failure(e)
        }
    }

    suspend fun markDummyCleaned(actorId: String, actorEmail: String): Result<Unit> {
        return try {
            val payload = mapOf(
                "isDummyCleaned" to true,
                "cleanedBy" to actorId,
                "cleanedByEmail" to actorEmail,
                "cleanedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            appStateDoc.set(payload, SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SystemConfigRepo", "Gagal menyimpan status pembersihan data dummy di cloud", e)
            Result.failure(e)
        }
    }

    fun getCachedSchoolLogoBase64(context: Context): String {
        return runCatching {
            context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
                .getString(KEY_CACHED_SCHOOL_LOGO, "")
                .orEmpty()
        }.getOrDefault("")
    }

    private fun saveCachedSchoolLogoBase64(context: Context?, base64: String) {
        if (context == null) return
        runCatching {
            context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_SCHOOL_LOGO, base64)
                .apply()
        }
    }

    fun observeSchoolLogoBase64(context: Context? = null): Flow<String> {
        return brandingDoc.snapshots()
            .map { snapshot ->
                val logo = snapshot.getString("schoolLogoBase64").orEmpty()
                saveCachedSchoolLogoBase64(context, logo)
                logo
            }
            .catch { error ->
                Log.w("SystemConfigRepo", "Gagal memantau logo sekolah: ${error.message}")
                emit(context?.let { getCachedSchoolLogoBase64(it) } ?: "")
            }
    }

    suspend fun updateSchoolLogo(
        logoBase64: String,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<Unit> {
        return try {
            require(logoBase64.isNotBlank()) { "Data gambar logo sekolah tidak boleh kosong." }
            require(logoBase64.length <= MAX_LOGO_BASE64_CHARS) {
                "Ukuran gambar logo terlalu besar setelah dikompresi (maksimal ~500 KB)."
            }
            val payload = mapOf(
                "schoolLogoBase64" to logoBase64,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            brandingDoc.set(payload, SetOptions.merge()).await()
            saveCachedSchoolLogoBase64(context, logoBase64)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SystemConfigRepo", "Gagal memperbarui logo sekolah", e)
            Result.failure(e)
        }
    }

    suspend fun resetSchoolLogo(
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<Unit> {
        return try {
            val payload = mapOf(
                "schoolLogoBase64" to "",
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            brandingDoc.set(payload, SetOptions.merge()).await()
            saveCachedSchoolLogoBase64(context, "")
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("SystemConfigRepo", "Gagal mereset logo sekolah", e)
            Result.failure(e)
        }
    }

    fun getCachedPushDispatcherConfig(context: Context): PushDispatcherConfig {
        return runCatching {
            val prefs = context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
            PushDispatcherConfig(
                endpointUrl = PushDispatcherConfig.resolveWithBuildDefault(
                    prefs.getString(KEY_CACHED_PUSH_URL, "").orEmpty()
                ),
                enabled = prefs.getBoolean(KEY_CACHED_PUSH_ENABLED, true)
            )
        }.getOrDefault(
            PushDispatcherConfig(endpointUrl = PushDispatcherConfig.resolveWithBuildDefault(""))
        )
    }

    private fun saveCachedPushDispatcherConfig(
        context: Context?,
        config: PushDispatcherConfig,
        syncedNow: Boolean = true
    ) {
        if (context == null) return
        runCatching {
            val editor = context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHED_PUSH_URL, config.normalizedBaseUrl)
                .putBoolean(KEY_CACHED_PUSH_ENABLED, config.enabled)
            if (syncedNow) {
                editor.putLong(KEY_CACHED_PUSH_SYNC_MS, System.currentTimeMillis())
            }
            editor.apply()
        }
    }

    fun observePushDispatcherConfig(context: Context? = null): Flow<PushDispatcherConfig> {
        return pushDispatcherDoc.snapshots()
            .map { snapshot ->
                val cfg = PushDispatcherConfig(
                    endpointUrl = PushDispatcherConfig.resolveWithBuildDefault(
                        snapshot.getString("endpointUrl").orEmpty()
                    ),
                    enabled = snapshot.getBoolean("enabled") ?: true,
                    updatedByName = snapshot.getString("updatedByName").orEmpty()
                )
                saveCachedPushDispatcherConfig(context, cfg, syncedNow = true)
                cfg
            }
            .catch { error ->
                Log.w("SystemConfigRepo", "Gagal memantau konfigurasi server push: ${error.message}")
                emit(
                    context?.let { getCachedPushDispatcherConfig(it) }
                        ?: PushDispatcherConfig(endpointUrl = PushDispatcherConfig.resolveWithBuildDefault(""))
                )
            }
    }

    suspend fun refreshPushDispatcherConfigFromServer(
        context: Context,
        forceRefresh: Boolean = false
    ): PushDispatcherConfig {
        val cached = getCachedPushDispatcherConfig(context)
        return try {
            val snap = FirestoreQueryUtils.getDocumentCacheFirstWithTtl(
                docRef = pushDispatcherDoc,
                logTag = "SystemConfigRepo",
                documentPath = "system_config/push_dispatcher",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            val cfg = PushDispatcherConfig(
                endpointUrl = PushDispatcherConfig.resolveWithBuildDefault(
                    snap.getString("endpointUrl").orEmpty()
                ),
                enabled = snap.getBoolean("enabled") ?: true,
                updatedByName = snap.getString("updatedByName").orEmpty()
            )
            saveCachedPushDispatcherConfig(context, cfg, syncedNow = true)
            cfg
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            Log.w(
                "SystemConfigRepo",
                "Gagal menyegarkan konfigurasi push_dispatcher [code=$codeName, cat=$category, op=GET, path=system_config/push_dispatcher]: ${e.message}"
            )
            cached
        }
    }

    suspend fun getPushDispatcherConfigFast(context: Context): PushDispatcherConfig {
        val prefs = runCatching {
            context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
        }.getOrNull()
        val cached = getCachedPushDispatcherConfig(context)
        val lastSyncMs = prefs?.getLong(KEY_CACHED_PUSH_SYNC_MS, 0L) ?: 0L
        val isFresh = lastSyncMs > 0L && (System.currentTimeMillis() - lastSyncMs) < PUSH_CONFIG_TTL_MS
        if (cached.normalizedBaseUrl.isNotBlank() && isFresh) {
            return cached
        }
        return refreshPushDispatcherConfigFromServer(context)
    }

    suspend fun updatePushDispatcherConfig(
        endpointUrl: String,
        enabled: Boolean,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<PushDispatcherConfig> {
        return try {
            val cleanUrl = PushDispatcherConfig.normalizeUrl(endpointUrl)
            if (cleanUrl.isNotEmpty() && !PushDispatcherConfig.isAllowedBackendUrl(cleanUrl)) {
                return Result.failure(
                    IllegalArgumentException("URL server push tidak diizinkan. Gunakan domain HTTPS resmi Vercel/Cloud Run (*.vercel.app / *.run.app) yang sesuai konfigurasi.")
                )
            }
            if (cleanUrl.length > 300) {
                return Result.failure(IllegalArgumentException("URL terlalu panjang (maksimal 300 karakter)."))
            }
            val payload = mapOf(
                "endpointUrl" to cleanUrl,
                "enabled" to enabled,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            pushDispatcherDoc.set(payload, SetOptions.merge()).await()
            val saved = PushDispatcherConfig(
                endpointUrl = cleanUrl,
                enabled = enabled,
                updatedByName = actorName
            )
            saveCachedPushDispatcherConfig(context, saved, syncedNow = true)
            Result.success(saved)
        } catch (e: Exception) {
            Log.e("SystemConfigRepo", "Gagal menyimpan konfigurasi server push", e)
            Result.failure(e)
        }
    }

    fun hasCachedGeneralInfo(context: Context): Boolean = hasCachedGeneralInfoStatic(context)

    fun getCachedGeneralInfo(context: Context): SystemGeneralInfo = getCachedGeneralInfoStatic(context)

    fun observeGeneralInfo(context: Context? = null): Flow<SystemGeneralInfo> {
        return generalInfoDoc.snapshots()
            .map { snapshot ->
                val tz = snapshot.getString("timeZoneId")?.takeIf {
                    it in listOf("Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura")
                } ?: "Asia/Jakarta"
                val rawMode = snapshot.getString("semesterMode")
                val mode = AcademicSemesterCalendar.normalizeMode(rawMode)
                val rawAcademicYear = snapshot.getString("academicYear")?.takeIf { it.isNotBlank() }.orEmpty()
                val rawSemester = snapshot.getString("semester")?.takeIf { it.isNotBlank() }.orEmpty()
                val resolved = AcademicSemesterCalendar.resolveEffective(
                    semesterMode = mode,
                    manualAcademicYear = rawAcademicYear,
                    manualSemester = rawSemester,
                    timeZoneId = tz
                )
                val info = SystemGeneralInfo(
                    schoolName = snapshot.getString("schoolName")?.takeIf { it.isNotBlank() }
                        ?: SystemGeneralInfo.DEFAULT_SCHOOL_NAME,
                    appTitle = snapshot.getString("appTitle")?.takeIf { it.isNotBlank() }
                        ?: SystemGeneralInfo.DEFAULT_APP_TITLE,
                    npsn = snapshot.getString("npsn").orEmpty(),
                    schoolAddress = snapshot.getString("schoolAddress").orEmpty(),
                    city = snapshot.getString("city")?.takeIf { it.isNotBlank() }
                        ?: "Cileungsi, Kab. Bogor",
                    schoolPhone = snapshot.getString("schoolPhone").orEmpty(),
                    schoolEmail = snapshot.getString("schoolEmail").orEmpty(),
                    principalName = snapshot.getString("principalName").orEmpty(),
                    academicYear = resolved.academicYear,
                    semester = resolved.semester,
                    semesterMode = mode,
                    timeZoneId = tz,
                    updatedByName = snapshot.getString("updatedByName").orEmpty()
                )
                saveCachedGeneralInfoStatic(context, info)
                info
            }
            .catch { error ->
                Log.w("SystemConfigRepo", "Gagal memantau informasi umum sistem: ${error.message}")
                emit(context?.let { getCachedGeneralInfoStatic(it) } ?: SystemGeneralInfo())
            }
    }

    suspend fun updateGeneralInfo(
        info: SystemGeneralInfo,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<SystemGeneralInfo> {
        return try {
            val cleanSchoolName = info.schoolName.trim()
            if (cleanSchoolName.isBlank()) {
                return Result.failure(IllegalArgumentException("Nama sekolah tidak boleh kosong."))
            }
            val cleanAppTitle = info.appTitle.trim().ifBlank { SystemGeneralInfo.DEFAULT_APP_TITLE }
            val validTz = if (info.timeZoneId in listOf("Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura")) {
                info.timeZoneId
            } else {
                "Asia/Jakarta"
            }
            val validMode = AcademicSemesterCalendar.normalizeMode(info.semesterMode)
            val validSemester = if (info.semester in SystemGeneralInfo.SUPPORTED_SEMESTERS) {
                info.semester
            } else {
                AcademicSemesterCalendar.SEMESTER_GANJIL
            }
            val resolved = AcademicSemesterCalendar.resolveEffective(
                semesterMode = validMode,
                manualAcademicYear = info.academicYear,
                manualSemester = validSemester,
                timeZoneId = validTz
            )
            val sanitized = info.copy(
                schoolName = cleanSchoolName.take(160),
                appTitle = cleanAppTitle.take(40),
                npsn = info.npsn.trim().take(30),
                schoolAddress = info.schoolAddress.trim().take(300),
                city = info.city.trim().take(100),
                schoolPhone = info.schoolPhone.trim().take(40),
                schoolEmail = info.schoolEmail.trim().take(120),
                principalName = info.principalName.trim().take(120),
                academicYear = resolved.academicYear.take(30),
                semester = resolved.semester,
                semesterMode = validMode,
                timeZoneId = validTz,
                updatedByName = actorName
            )
            val payload = mapOf(
                "schoolName" to sanitized.schoolName,
                "appTitle" to sanitized.appTitle,
                "npsn" to sanitized.npsn,
                "schoolAddress" to sanitized.schoolAddress,
                "city" to sanitized.city,
                "schoolPhone" to sanitized.schoolPhone,
                "schoolEmail" to sanitized.schoolEmail,
                "principalName" to sanitized.principalName,
                "academicYear" to sanitized.academicYear,
                "semester" to sanitized.semester,
                "semesterMode" to sanitized.semesterMode,
                "timeZoneId" to sanitized.timeZoneId,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            generalInfoDoc.set(payload, SetOptions.merge()).await()
            saveCachedGeneralInfoStatic(context, sanitized)
            Result.success(sanitized)
        } catch (e: Exception) {
            Log.e("SystemConfigRepo", "Gagal menyimpan informasi umum sistem", e)
            Result.failure(e)
        }
    }

    fun getCachedClientPolicy(context: Context): ClientVersionPolicy {
        return runCatching {
            val prefs = context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
            val minCode = prefs.getInt(KEY_CLIENT_MIN_VERSION_CODE, 1).coerceAtLeast(1)
            val latestCode = prefs.getInt(KEY_CLIENT_LATEST_VERSION_CODE, BuildConfig.VERSION_CODE)
                .coerceAtLeast(minCode)
            val msg = prefs.getString(KEY_CLIENT_MESSAGE, "").orEmpty()
            val url = prefs.getString(KEY_CLIENT_UPDATE_URL, "")
                ?.takeIf { ClientVersionPolicy.isValidHttpsUpdateUrl(it) }
                ?: ClientVersionPolicy.DEFAULT_UPDATE_URL
            ClientVersionPolicy(
                minSupportedVersionCode = minCode,
                latestVersionCode = latestCode,
                message = msg,
                updateUrl = url
            )
        }.getOrDefault(ClientVersionPolicy())
    }

    private fun saveCachedClientPolicy(context: Context?, policy: ClientVersionPolicy) {
        if (context == null) return
        runCatching {
            context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_CLIENT_MIN_VERSION_CODE, policy.minSupportedVersionCode.coerceAtLeast(1))
                .putInt(KEY_CLIENT_LATEST_VERSION_CODE, policy.latestVersionCode.coerceAtLeast(policy.minSupportedVersionCode))
                .putString(KEY_CLIENT_MESSAGE, policy.message.take(300))
                .putString(
                    KEY_CLIENT_UPDATE_URL,
                    policy.updateUrl.takeIf { ClientVersionPolicy.isValidHttpsUpdateUrl(it) }
                        ?: ClientVersionPolicy.DEFAULT_UPDATE_URL
                )
                .apply()
        }
    }

    private fun parseClientPolicySnapshot(
        snapshot: com.google.firebase.firestore.DocumentSnapshot,
        fallback: ClientVersionPolicy = ClientVersionPolicy()
    ): ClientVersionPolicy {
        if (!snapshot.exists()) return fallback
        val minCode = (snapshot.get("minSupportedVersionCode") as? Number)?.toInt()
            ?.takeIf { it >= 1 } ?: fallback.minSupportedVersionCode
        val latestCode = (snapshot.get("latestVersionCode") as? Number)?.toInt()
            ?.takeIf { it >= minCode } ?: maxOf(minCode, fallback.latestVersionCode)
        val message = snapshot.getString("message")?.trim()?.take(300) ?: ""
        val rawUrl = snapshot.getString("updateUrl")?.trim().orEmpty()
        val safeUrl = if (ClientVersionPolicy.isValidHttpsUpdateUrl(rawUrl)) {
            rawUrl
        } else {
            ClientVersionPolicy.DEFAULT_UPDATE_URL
        }
        return ClientVersionPolicy(
            minSupportedVersionCode = minCode,
            latestVersionCode = latestCode,
            message = message,
            updateUrl = safeUrl,
            updatedByName = snapshot.getString("updatedByName").orEmpty()
        )
    }

    suspend fun fetchClientPolicyOnce(
        context: Context,
        timeoutMs: Long = CLIENT_POLICY_TIMEOUT_MS,
        forceRefresh: Boolean = false
    ): ClientVersionPolicy {
        val cached = getCachedClientPolicy(context)
        return try {
            withTimeout(timeoutMs) {
                val snap = FirestoreQueryUtils.getDocumentCacheFirstWithTtl(
                    docRef = clientPolicyDoc,
                    logTag = "SystemConfigRepo",
                    documentPath = "system_config/client_policy",
                    ttlMs = FirestoreQueryUtils.DEFAULT_POLICY_TTL_MS,
                    forceRefresh = forceRefresh
                )
                val parsed = parseClientPolicySnapshot(snap, cached)
                saveCachedClientPolicy(context, parsed)
                parsed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (err: Exception) {
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(err)
            Log.w(
                "SystemConfigRepo",
                "Gagal membaca client_policy saat startup [code=$codeName, cat=$category, op=GET, path=system_config/client_policy]: ${err.message}"
            )
            cached
        }
    }

    fun observeClientPolicy(context: Context? = null): Flow<ClientVersionPolicy> {
        return clientPolicyDoc.snapshots()
            .map { snapshot ->
                val parsed = parseClientPolicySnapshot(
                    snapshot,
                    context?.let { getCachedClientPolicy(it) } ?: ClientVersionPolicy()
                )
                saveCachedClientPolicy(context, parsed)
                parsed
            }
            .catch { error ->
                Log.w("SystemConfigRepo", "Gagal memantau client_policy: ${error.message}")
                emit(context?.let { getCachedClientPolicy(it) } ?: ClientVersionPolicy())
            }
    }

    suspend fun updateClientPolicy(
        policy: ClientVersionPolicy,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<ClientVersionPolicy> {
        return try {
            if (policy.minSupportedVersionCode < 1) {
                return Result.failure(IllegalArgumentException("Versi minimum yang didukung harus >= 1."))
            }
            if (policy.latestVersionCode < policy.minSupportedVersionCode) {
                return Result.failure(IllegalArgumentException("Versi terbaru tidak boleh lebih kecil dari versi minimum."))
            }
            val cleanMessage = policy.message.trim()
            if (cleanMessage.length > 300) {
                return Result.failure(IllegalArgumentException("Pesan pembaruan maksimal 300 karakter."))
            }
            val cleanUrl = policy.updateUrl.trim()
            if (!ClientVersionPolicy.isValidHttpsUpdateUrl(cleanUrl)) {
                return Result.failure(IllegalArgumentException("URL pembaruan wajib menggunakan protokol HTTPS yang valid."))
            }
            val sanitized = ClientVersionPolicy(
                minSupportedVersionCode = policy.minSupportedVersionCode,
                latestVersionCode = policy.latestVersionCode,
                message = cleanMessage,
                updateUrl = cleanUrl,
                updatedByName = actorName
            )
            val payload = mapOf(
                "minSupportedVersionCode" to sanitized.minSupportedVersionCode,
                "latestVersionCode" to sanitized.latestVersionCode,
                "message" to sanitized.message,
                "updateUrl" to sanitized.updateUrl,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            clientPolicyDoc.set(payload, SetOptions.merge()).await()
            saveCachedClientPolicy(context, sanitized)
            Result.success(sanitized)
        } catch (e: Exception) {
            Log.e("SystemConfigRepo", "Gagal menyimpan client_policy", e)
            Result.failure(e)
        }
    }

    companion object {
        private const val BRANDING_PREFS = "simlab_branding_prefs"
        private const val KEY_CACHED_SCHOOL_LOGO = "school_logo_base64"
        private const val KEY_CACHED_PUSH_URL = "push_dispatcher_url"
        private const val KEY_CACHED_PUSH_ENABLED = "push_dispatcher_enabled"
        private const val KEY_CACHED_PUSH_SYNC_MS = "push_dispatcher_sync_ms"
        private const val KEY_GEN_SCHOOL_NAME = "gen_school_name"
        private const val KEY_GEN_APP_TITLE = "gen_app_title"
        private const val KEY_GEN_NPSN = "gen_npsn"
        private const val KEY_GEN_ADDRESS = "gen_address"
        private const val KEY_GEN_CITY = "gen_city"
        private const val KEY_GEN_PHONE = "gen_phone"
        private const val KEY_GEN_EMAIL = "gen_email"
        private const val KEY_GEN_PRINCIPAL = "gen_principal"
        private const val KEY_GEN_ACADEMIC_YEAR = "gen_academic_year"
        private const val KEY_GEN_SEMESTER = "gen_semester"
        private const val KEY_GEN_SEMESTER_MODE = "gen_semester_mode"
        private const val KEY_GEN_TIMEZONE = "gen_timezone"
        private const val KEY_CLIENT_MIN_VERSION_CODE = "client_min_version_code"
        private const val KEY_CLIENT_LATEST_VERSION_CODE = "client_latest_version_code"
        private const val KEY_CLIENT_MESSAGE = "client_policy_message"
        private const val KEY_CLIENT_UPDATE_URL = "client_policy_update_url"
        private const val CLIENT_POLICY_TIMEOUT_MS = 5_000L
        private const val PUSH_CONFIG_TTL_MS = 5L * 60L * 1000L
        const val MAX_LOGO_BASE64_CHARS = 750_000

        fun hasCachedGeneralInfoStatic(context: Context): Boolean {
            return runCatching {
                val prefs = context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
                !prefs.getString(KEY_GEN_SCHOOL_NAME, "").isNullOrBlank()
            }.getOrDefault(false)
        }

        fun getCachedGeneralInfoStatic(context: Context): SystemGeneralInfo {
            return runCatching {
                val prefs = context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
                val tz = prefs.getString(KEY_GEN_TIMEZONE, "")?.takeIf {
                    it in listOf("Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura")
                } ?: "Asia/Jakarta"
                val mode = AcademicSemesterCalendar.normalizeMode(prefs.getString(KEY_GEN_SEMESTER_MODE, ""))
                val resolved = AcademicSemesterCalendar.resolveEffective(
                    semesterMode = mode,
                    manualAcademicYear = prefs.getString(KEY_GEN_ACADEMIC_YEAR, "").orEmpty(),
                    manualSemester = prefs.getString(KEY_GEN_SEMESTER, "").orEmpty(),
                    timeZoneId = tz
                )
                SystemGeneralInfo(
                    schoolName = prefs.getString(KEY_GEN_SCHOOL_NAME, "")?.takeIf { it.isNotBlank() }
                        ?: SystemGeneralInfo.DEFAULT_SCHOOL_NAME,
                    appTitle = prefs.getString(KEY_GEN_APP_TITLE, "")?.takeIf { it.isNotBlank() }
                        ?: SystemGeneralInfo.DEFAULT_APP_TITLE,
                    npsn = prefs.getString(KEY_GEN_NPSN, "").orEmpty(),
                    schoolAddress = prefs.getString(KEY_GEN_ADDRESS, "").orEmpty(),
                    city = prefs.getString(KEY_GEN_CITY, "")?.takeIf { it.isNotBlank() }
                        ?: "Cileungsi, Kab. Bogor",
                    schoolPhone = prefs.getString(KEY_GEN_PHONE, "").orEmpty(),
                    schoolEmail = prefs.getString(KEY_GEN_EMAIL, "").orEmpty(),
                    principalName = prefs.getString(KEY_GEN_PRINCIPAL, "").orEmpty(),
                    academicYear = resolved.academicYear,
                    semester = resolved.semester,
                    semesterMode = mode,
                    timeZoneId = tz
                )
            }.getOrDefault(SystemGeneralInfo())
        }

        private fun saveCachedGeneralInfoStatic(context: Context?, info: SystemGeneralInfo) {
            if (context == null) return
            runCatching {
                context.getSharedPreferences(BRANDING_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_GEN_SCHOOL_NAME, info.schoolName)
                    .putString(KEY_GEN_APP_TITLE, info.appTitle)
                    .putString(KEY_GEN_NPSN, info.npsn)
                    .putString(KEY_GEN_ADDRESS, info.schoolAddress)
                    .putString(KEY_GEN_CITY, info.city)
                    .putString(KEY_GEN_PHONE, info.schoolPhone)
                    .putString(KEY_GEN_EMAIL, info.schoolEmail)
                    .putString(KEY_GEN_PRINCIPAL, info.principalName)
                    .putString(KEY_GEN_ACADEMIC_YEAR, info.academicYear)
                    .putString(KEY_GEN_SEMESTER, info.semester)
                    .putString(KEY_GEN_SEMESTER_MODE, AcademicSemesterCalendar.normalizeMode(info.semesterMode))
                    .putString(KEY_GEN_TIMEZONE, info.timeZoneId)
                    .apply()
            }
        }

        fun formatTimestampInZone(timestampMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
            if (timestampMs <= 0L) return "Belum tercatat"
            val tz = runCatching { TimeZone.getTimeZone(timeZoneId) }.getOrElse { TimeZone.getTimeZone("Asia/Jakarta") }
            val sdf = SimpleDateFormat("dd MMM yyyy • HH:mm", Locale.forLanguageTag("id-ID")).apply {
                timeZone = tz
            }
            val zoneSuffix = when (timeZoneId) {
                "Asia/Makassar" -> "WITA"
                "Asia/Jayapura" -> "WIT"
                else -> "WIB"
            }
            return "${sdf.format(Date(timestampMs))} $zoneSuffix"
        }
    }
}
