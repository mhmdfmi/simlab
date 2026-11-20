package com.example.data.repository

import android.content.Context
import android.util.Log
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

data class SystemAppState(
    val isDummyCleaned: Boolean = false,
    val operationalHours: SchoolOperationalHours = SchoolOperationalHours()
)

class SystemConfigRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val appStateDoc = db.collection("system_config").document("app_state")
    private val brandingDoc = db.collection("system_config").document("branding")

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

    companion object {
        private const val BRANDING_PREFS = "simlab_branding_prefs"
        private const val KEY_CACHED_SCHOOL_LOGO = "school_logo_base64"
        const val MAX_LOGO_BASE64_CHARS = 750_000
    }
}
