package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.util.ScheduleTimeUtils
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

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
        get() = enabled && normalizedBaseUrl.startsWith("https://", ignoreCase = true)

    companion object {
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

        fun resolveWithBuildDefault(
            configuredUrl: String,
            buildDefaultUrl: String = BuildConfig.DEFAULT_VERCEL_BACKEND_URL
        ): String {
            val primary = normalizeUrl(configuredUrl)
            if (primary.isNotBlank()) return primary
            return normalizeUrl(buildDefaultUrl)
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

    suspend fun getSchoolOperationalHoursOnce(): SchoolOperationalHours {
        return try {
            val snap = try {
                appStateDoc.get(Source.SERVER).await()
            } catch (_: Exception) {
                appStateDoc.get().await()
            }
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
        } catch (e: Exception) {
            Log.w("SystemConfigRepo", "Gagal membaca jam operasional sekolah: ${e.message}")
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

    suspend fun refreshPushDispatcherConfigFromServer(context: Context): PushDispatcherConfig {
        val cached = getCachedPushDispatcherConfig(context)
        return runCatching {
            val snap = runCatching {
                pushDispatcherDoc.get(Source.SERVER).await()
            }.getOrElse {
                pushDispatcherDoc.get().await()
            }
            val cfg = PushDispatcherConfig(
                endpointUrl = PushDispatcherConfig.resolveWithBuildDefault(
                    snap.getString("endpointUrl").orEmpty()
                ),
                enabled = snap.getBoolean("enabled") ?: true,
                updatedByName = snap.getString("updatedByName").orEmpty()
            )
            saveCachedPushDispatcherConfig(context, cfg, syncedNow = true)
            cfg
        }.getOrDefault(cached)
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
            if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://", ignoreCase = true)) {
                return Result.failure(
                    IllegalArgumentException("URL server push harus diawali https:// (contoh: https://simlab-push.vercel.app)")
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

    companion object {
        private const val BRANDING_PREFS = "simlab_branding_prefs"
        private const val KEY_CACHED_SCHOOL_LOGO = "school_logo_base64"
        private const val KEY_CACHED_PUSH_URL = "push_dispatcher_url"
        private const val KEY_CACHED_PUSH_ENABLED = "push_dispatcher_enabled"
        private const val KEY_CACHED_PUSH_SYNC_MS = "push_dispatcher_sync_ms"
        private const val PUSH_CONFIG_TTL_MS = 5L * 60L * 1000L
        const val MAX_LOGO_BASE64_CHARS = 750_000
    }
}
