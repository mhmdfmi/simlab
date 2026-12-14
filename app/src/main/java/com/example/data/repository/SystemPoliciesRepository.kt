package com.example.data.repository

import android.content.Context
import android.util.Log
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
import org.json.JSONArray
import org.json.JSONObject

/**
 * Manages Creator Web system policy documents under `/system_config`:
 * - `operational_policy`
 * - `numbering_qr_policy`
 * - `maintenance_mode`
 * - `report_signatory`
 */
class SystemPoliciesRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val operationalPolicyDoc = db.collection("system_config").document("operational_policy")
    private val numberingQrPolicyDoc = db.collection("system_config").document("numbering_qr_policy")
    private val maintenanceModeDoc = db.collection("system_config").document("maintenance_mode")
    private val reportSignatoryDoc = db.collection("system_config").document("report_signatory")

    fun observeOperationalPolicy(context: Context? = null): Flow<SystemOperationalPolicy> {
        return operationalPolicyDoc.snapshots()
            .map { snap ->
                val rawHolidays = (snap.get("holidays") as? List<*>)
                    ?.mapNotNull { entry ->
                        val map = entry as? Map<*, *> ?: return@mapNotNull null
                        val dateIso = map["dateIso"]?.toString()?.trim().orEmpty()
                        val label = map["label"]?.toString()?.trim().orEmpty()
                        if (dateIso.isBlank() || label.isBlank()) null else LabHoliday(dateIso, label)
                    }
                    ?.sortedBy { it.dateIso }
                    .orEmpty()

                val policy = SystemOperationalPolicy(
                    maxLoanDurationDays = (snap.getLong("maxLoanDurationDays")?.toInt() ?: 7).coerceIn(1, 30),
                    requireApprovalForLoans = snap.getBoolean("requireApprovalForLoans") ?: false,
                    autoApproveSameDayLoans = snap.getBoolean("autoApproveSameDayLoans") ?: false,
                    defaultConsumableMinStock = (snap.getLong("defaultConsumableMinStock")?.toInt() ?: 5).coerceIn(0, 500),
                    holidays = rawHolidays,
                    updatedByName = snap.getString("updatedByName").orEmpty()
                )
                saveCachedOperationalPolicy(context, policy)
                policy
            }
            .catch { error ->
                Log.w(TAG, "Gagal memantau operational_policy: ${error.message}")
                emit(context?.let { getCachedOperationalPolicyStatic(it) } ?: SystemOperationalPolicy())
            }
    }

    suspend fun getOperationalPolicyOnce(context: Context? = null): SystemOperationalPolicy {
        return runCatching {
            val snap = try {
                operationalPolicyDoc.get(Source.SERVER).await()
            } catch (_: Exception) {
                operationalPolicyDoc.get().await()
            }
            val rawHolidays = (snap.get("holidays") as? List<*>)
                ?.mapNotNull { entry ->
                    val map = entry as? Map<*, *> ?: return@mapNotNull null
                    val dateIso = map["dateIso"]?.toString()?.trim().orEmpty()
                    val label = map["label"]?.toString()?.trim().orEmpty()
                    if (dateIso.isBlank() || label.isBlank()) null else LabHoliday(dateIso, label)
                }
                ?.sortedBy { it.dateIso }
                .orEmpty()
            SystemOperationalPolicy(
                maxLoanDurationDays = (snap.getLong("maxLoanDurationDays")?.toInt() ?: 7).coerceIn(1, 30),
                requireApprovalForLoans = snap.getBoolean("requireApprovalForLoans") ?: false,
                autoApproveSameDayLoans = snap.getBoolean("autoApproveSameDayLoans") ?: false,
                defaultConsumableMinStock = (snap.getLong("defaultConsumableMinStock")?.toInt() ?: 5).coerceIn(0, 500),
                holidays = rawHolidays,
                updatedByName = snap.getString("updatedByName").orEmpty()
            ).also { saveCachedOperationalPolicy(context, it) }
        }.getOrElse {
            context?.let { getCachedOperationalPolicyStatic(it) } ?: SystemOperationalPolicy()
        }
    }

    suspend fun updateOperationalPolicy(
        policy: SystemOperationalPolicy,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<SystemOperationalPolicy> {
        return try {
            val cleanHolidays = policy.holidays
                .map { LabHoliday(it.dateIso.trim(), it.label.trim().take(80)) }
                .filter { DATE_ISO_REGEX.matches(it.dateIso) && it.label.isNotBlank() }
                .distinctBy { it.dateIso }
                .sortedBy { it.dateIso }
                .take(60)
            val sanitized = policy.copy(
                maxLoanDurationDays = policy.maxLoanDurationDays.coerceIn(1, 30),
                defaultConsumableMinStock = policy.defaultConsumableMinStock.coerceIn(0, 500),
                holidays = cleanHolidays,
                updatedByName = actorName
            )
            val payload = mapOf(
                "maxLoanDurationDays" to sanitized.maxLoanDurationDays,
                "requireApprovalForLoans" to sanitized.requireApprovalForLoans,
                "autoApproveSameDayLoans" to sanitized.autoApproveSameDayLoans,
                "defaultConsumableMinStock" to sanitized.defaultConsumableMinStock,
                "holidays" to sanitized.holidays.map {
                    mapOf("dateIso" to it.dateIso, "label" to it.label)
                },
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            operationalPolicyDoc.set(payload, SetOptions.merge()).await()
            saveCachedOperationalPolicy(context, sanitized)
            Result.success(sanitized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyimpan operational_policy", e)
            Result.failure(e)
        }
    }

    fun observeNumberingQrPolicy(context: Context? = null): Flow<SystemNumberingQrPolicy> {
        return numberingQrPolicyDoc.snapshots()
            .map { snap ->
                val policy = SystemNumberingQrPolicy(
                    assetCodePrefix = sanitizePrefix(snap.getString("assetCodePrefix"), "AST"),
                    loanCodePrefix = sanitizePrefix(snap.getString("loanCodePrefix"), "PNJ"),
                    bookingCodePrefix = sanitizePrefix(snap.getString("bookingCodePrefix"), "BKG"),
                    defaultQrPreset = QrLabelPreset.fromCode(snap.getString("defaultQrPreset")).code,
                    showSchoolLogoOnQr = snap.getBoolean("showSchoolLogoOnQr") ?: false,
                    showConditionBadgeOnQr = snap.getBoolean("showConditionBadgeOnQr") ?: true,
                    updatedByName = snap.getString("updatedByName").orEmpty()
                )
                saveCachedNumberingQrPolicy(context, policy)
                policy
            }
            .catch { error ->
                Log.w(TAG, "Gagal memantau numbering_qr_policy: ${error.message}")
                emit(context?.let { getCachedNumberingQrPolicyStatic(it) } ?: SystemNumberingQrPolicy())
            }
    }

    suspend fun getNumberingQrPolicyOnce(context: Context? = null): SystemNumberingQrPolicy {
        return runCatching {
            val snap = try {
                numberingQrPolicyDoc.get(Source.SERVER).await()
            } catch (_: Exception) {
                numberingQrPolicyDoc.get().await()
            }
            SystemNumberingQrPolicy(
                assetCodePrefix = sanitizePrefix(snap.getString("assetCodePrefix"), "AST"),
                loanCodePrefix = sanitizePrefix(snap.getString("loanCodePrefix"), "PNJ"),
                bookingCodePrefix = sanitizePrefix(snap.getString("bookingCodePrefix"), "BKG"),
                defaultQrPreset = QrLabelPreset.fromCode(snap.getString("defaultQrPreset")).code,
                showSchoolLogoOnQr = snap.getBoolean("showSchoolLogoOnQr") ?: false,
                showConditionBadgeOnQr = snap.getBoolean("showConditionBadgeOnQr") ?: true,
                updatedByName = snap.getString("updatedByName").orEmpty()
            ).also { saveCachedNumberingQrPolicy(context, it) }
        }.getOrElse {
            context?.let { getCachedNumberingQrPolicyStatic(it) } ?: SystemNumberingQrPolicy()
        }
    }

    suspend fun updateNumberingQrPolicy(
        policy: SystemNumberingQrPolicy,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<SystemNumberingQrPolicy> {
        return try {
            val sanitized = policy.copy(
                assetCodePrefix = sanitizePrefix(policy.assetCodePrefix, "AST"),
                loanCodePrefix = sanitizePrefix(policy.loanCodePrefix, "PNJ"),
                bookingCodePrefix = sanitizePrefix(policy.bookingCodePrefix, "BKG"),
                defaultQrPreset = QrLabelPreset.fromCode(policy.defaultQrPreset).code,
                updatedByName = actorName
            )
            val payload = mapOf(
                "assetCodePrefix" to sanitized.assetCodePrefix,
                "loanCodePrefix" to sanitized.loanCodePrefix,
                "bookingCodePrefix" to sanitized.bookingCodePrefix,
                "defaultQrPreset" to sanitized.defaultQrPreset,
                "showSchoolLogoOnQr" to sanitized.showSchoolLogoOnQr,
                "showConditionBadgeOnQr" to sanitized.showConditionBadgeOnQr,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            numberingQrPolicyDoc.set(payload, SetOptions.merge()).await()
            saveCachedNumberingQrPolicy(context, sanitized)
            Result.success(sanitized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyimpan numbering_qr_policy", e)
            Result.failure(e)
        }
    }

    fun observeMaintenanceMode(context: Context? = null): Flow<SystemMaintenanceMode> {
        return maintenanceModeDoc.snapshots()
            .map { snap ->
                val mode = SystemMaintenanceMode(
                    enabled = snap.getBoolean("enabled") ?: false,
                    readOnlyForNonCreator = snap.getBoolean("readOnlyForNonCreator") ?: true,
                    title = snap.getString("title")?.takeIf { it.isNotBlank() } ?: "Pemeliharaan Sistem Terjadwal",
                    message = snap.getString("message")?.takeIf { it.isNotBlank() }
                        ?: "Sistem sedang dalam pemeliharaan sementara oleh Creator Web. Fitur ubah data dikunci sementara.",
                    estimatedEndLabel = snap.getString("estimatedEndLabel").orEmpty(),
                    updatedByName = snap.getString("updatedByName").orEmpty()
                )
                saveCachedMaintenanceMode(context, mode)
                mode
            }
            .catch { error ->
                Log.w(TAG, "Gagal memantau maintenance_mode: ${error.message}")
                emit(context?.let { getCachedMaintenanceModeStatic(it) } ?: SystemMaintenanceMode())
            }
    }

    suspend fun updateMaintenanceMode(
        mode: SystemMaintenanceMode,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<SystemMaintenanceMode> {
        return try {
            val cleanTitle = mode.title.trim().ifBlank { "Pemeliharaan Sistem Terjadwal" }.take(100)
            val cleanMessage = mode.message.trim().ifBlank {
                "Sistem sedang dalam pemeliharaan sementara oleh Creator Web."
            }.take(300)
            val sanitized = mode.copy(
                title = cleanTitle,
                message = cleanMessage,
                estimatedEndLabel = mode.estimatedEndLabel.trim().take(60),
                updatedByName = actorName
            )
            val payload = mapOf(
                "enabled" to sanitized.enabled,
                "readOnlyForNonCreator" to sanitized.readOnlyForNonCreator,
                "title" to sanitized.title,
                "message" to sanitized.message,
                "estimatedEndLabel" to sanitized.estimatedEndLabel,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            maintenanceModeDoc.set(payload, SetOptions.merge()).await()
            saveCachedMaintenanceMode(context, sanitized)
            Result.success(sanitized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyimpan maintenance_mode", e)
            Result.failure(e)
        }
    }

    fun observeReportSignatory(context: Context? = null): Flow<SystemReportSignatory> {
        return reportSignatoryDoc.snapshots()
            .map { snap ->
                val rawKaprog = snap.get("kaprogSignatories") as? Map<*, *>
                val kaprogMap = buildMap<String, ReportSignatoryPerson> {
                    rawKaprog?.forEach { (k, v) ->
                        val key = (k as? String)?.trim().orEmpty()
                        val m = v as? Map<*, *>
                        if (key.isNotBlank() && m != null) {
                            put(
                                key,
                                ReportSignatoryPerson(
                                    uid = (m["uid"] as? String).orEmpty().trim(),
                                    name = (m["name"] as? String).orEmpty().trim(),
                                    nip = (m["nip"] as? String).orEmpty().trim(),
                                    position = (m["position"] as? String).orEmpty().trim()
                                )
                            )
                        }
                    }
                }
                val sig = SystemReportSignatory(
                    headOfLabName = snap.getString("headOfLabName").orEmpty(),
                    headOfLabNip = snap.getString("headOfLabNip").orEmpty(),
                    headOfLabTitle = snap.getString("headOfLabTitle")?.takeIf { it.isNotBlank() } ?: "Kepala Laboratorium",
                    signLocationCity = snap.getString("signLocationCity")?.takeIf { it.isNotBlank() } ?: "Cileungsi, Kab. Bogor",
                    stampImageBase64 = snap.getString("stampImageBase64").orEmpty(),
                    includeSignatoryInPdf = snap.getBoolean("includeSignatoryInPdf") ?: true,
                    updatedByName = snap.getString("updatedByName").orEmpty(),
                    headOfLabUid = snap.getString("headOfLabUid").orEmpty().trim(),
                    kaprogSignatories = kaprogMap
                )
                saveCachedReportSignatory(context, sig)
                sig
            }
            .catch { error ->
                Log.w(TAG, "Gagal memantau report_signatory: ${error.message}")
                emit(context?.let { getCachedReportSignatoryStatic(it) } ?: SystemReportSignatory())
            }
    }

    suspend fun updateReportSignatory(
        signatory: SystemReportSignatory,
        actorId: String,
        actorName: String,
        context: Context? = null
    ): Result<SystemReportSignatory> {
        return try {
            require(signatory.stampImageBase64.length <= SystemConfigRepository.MAX_LOGO_BASE64_CHARS) {
                "Ukuran gambar stempel terlalu besar setelah dikompresi (maksimal ~500 KB)."
            }
            val sanitizedKaprog = signatory.kaprogSignatories.entries
                .mapNotNull { (rawKey, person) ->
                    val key = rawKey.trim().take(60)
                    if (key.isBlank()) null
                    else key to ReportSignatoryPerson(
                        uid = person.uid.trim().take(128),
                        name = person.name.trim().take(120),
                        nip = person.nip.trim().take(50),
                        position = person.position.trim().take(80)
                    )
                }
                .toMap()
            val sanitized = signatory.copy(
                headOfLabUid = signatory.headOfLabUid.trim().take(128),
                headOfLabName = signatory.headOfLabName.trim().take(120),
                headOfLabNip = signatory.headOfLabNip.trim().take(50),
                headOfLabTitle = signatory.headOfLabTitle.trim().ifBlank { "Kepala Laboratorium" }.take(80),
                signLocationCity = signatory.signLocationCity.trim().ifBlank { "Cileungsi, Kab. Bogor" }.take(80),
                kaprogSignatories = sanitizedKaprog,
                updatedByName = actorName
            )
            val kaprogPayload = sanitized.kaprogSignatories.mapValues { (_, person) ->
                mapOf(
                    "uid" to person.uid,
                    "name" to person.name,
                    "nip" to person.nip,
                    "position" to person.position
                )
            }
            val payload = mapOf(
                "headOfLabUid" to sanitized.headOfLabUid,
                "headOfLabName" to sanitized.headOfLabName,
                "headOfLabNip" to sanitized.headOfLabNip,
                "headOfLabTitle" to sanitized.headOfLabTitle,
                "signLocationCity" to sanitized.signLocationCity,
                "stampImageBase64" to sanitized.stampImageBase64,
                "includeSignatoryInPdf" to sanitized.includeSignatoryInPdf,
                "kaprogSignatories" to kaprogPayload,
                "updatedBy" to actorId,
                "updatedByName" to actorName,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reportSignatoryDoc.set(payload, SetOptions.merge()).await()
            saveCachedReportSignatory(context, sanitized)
            Result.success(sanitized)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyimpan report_signatory", e)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "SystemPoliciesRepo"
        private const val PREFS_NAME = "simlab_system_policies_cache"
        private const val KEY_OP_POLICY = "op_policy_json"
        private const val KEY_NUM_QR_POLICY = "num_qr_policy_json"
        private const val KEY_MAINT_MODE = "maint_mode_json"
        private const val KEY_REPORT_SIGNATORY = "report_signatory_json"
        private val DATE_ISO_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")

        fun sanitizePrefix(raw: String?, fallback: String): String {
            val cleaned = raw.orEmpty().trim().uppercase().filter { it.isLetterOrDigit() }
            return cleaned.take(6).ifBlank { fallback }
        }

        fun getCachedOperationalPolicyStatic(context: Context): SystemOperationalPolicy {
            return runCatching {
                val raw = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_OP_POLICY, "")
                    .orEmpty()
                if (raw.isBlank()) return SystemOperationalPolicy()
                val obj = JSONObject(raw)
                val holidaysArr = obj.optJSONArray("holidays") ?: JSONArray()
                val holidays = buildList {
                    for (i in 0 until holidaysArr.length()) {
                        val hObj = holidaysArr.optJSONObject(i) ?: continue
                        val d = hObj.optString("dateIso").trim()
                        val l = hObj.optString("label").trim()
                        if (d.isNotBlank() && l.isNotBlank()) add(LabHoliday(d, l))
                    }
                }
                SystemOperationalPolicy(
                    maxLoanDurationDays = obj.optInt("maxLoanDurationDays", 7).coerceIn(1, 30),
                    requireApprovalForLoans = obj.optBoolean("requireApprovalForLoans", false),
                    autoApproveSameDayLoans = obj.optBoolean("autoApproveSameDayLoans", false),
                    defaultConsumableMinStock = obj.optInt("defaultConsumableMinStock", 5).coerceIn(0, 500),
                    holidays = holidays,
                    updatedByName = obj.optString("updatedByName")
                )
            }.getOrDefault(SystemOperationalPolicy())
        }

        private fun saveCachedOperationalPolicy(context: Context?, policy: SystemOperationalPolicy) {
            if (context == null) return
            runCatching {
                val arr = JSONArray()
                policy.holidays.forEach {
                    arr.put(JSONObject().put("dateIso", it.dateIso).put("label", it.label))
                }
                val json = JSONObject()
                    .put("maxLoanDurationDays", policy.maxLoanDurationDays)
                    .put("requireApprovalForLoans", policy.requireApprovalForLoans)
                    .put("autoApproveSameDayLoans", policy.autoApproveSameDayLoans)
                    .put("defaultConsumableMinStock", policy.defaultConsumableMinStock)
                    .put("holidays", arr)
                    .put("updatedByName", policy.updatedByName)
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_OP_POLICY, json.toString())
                    .apply()
            }
        }

        fun getCachedNumberingQrPolicyStatic(context: Context): SystemNumberingQrPolicy {
            return runCatching {
                val raw = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_NUM_QR_POLICY, "")
                    .orEmpty()
                if (raw.isBlank()) return SystemNumberingQrPolicy()
                val obj = JSONObject(raw)
                SystemNumberingQrPolicy(
                    assetCodePrefix = sanitizePrefix(obj.optString("assetCodePrefix"), "AST"),
                    loanCodePrefix = sanitizePrefix(obj.optString("loanCodePrefix"), "PNJ"),
                    bookingCodePrefix = sanitizePrefix(obj.optString("bookingCodePrefix"), "BKG"),
                    defaultQrPreset = QrLabelPreset.fromCode(obj.optString("defaultQrPreset")).code,
                    showSchoolLogoOnQr = obj.optBoolean("showSchoolLogoOnQr", false),
                    showConditionBadgeOnQr = obj.optBoolean("showConditionBadgeOnQr", true),
                    updatedByName = obj.optString("updatedByName")
                )
            }.getOrDefault(SystemNumberingQrPolicy())
        }

        private fun saveCachedNumberingQrPolicy(context: Context?, policy: SystemNumberingQrPolicy) {
            if (context == null) return
            runCatching {
                val json = JSONObject()
                    .put("assetCodePrefix", policy.assetCodePrefix)
                    .put("loanCodePrefix", policy.loanCodePrefix)
                    .put("bookingCodePrefix", policy.bookingCodePrefix)
                    .put("defaultQrPreset", policy.defaultQrPreset)
                    .put("showSchoolLogoOnQr", policy.showSchoolLogoOnQr)
                    .put("showConditionBadgeOnQr", policy.showConditionBadgeOnQr)
                    .put("updatedByName", policy.updatedByName)
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_NUM_QR_POLICY, json.toString())
                    .apply()
            }
        }

        fun getCachedMaintenanceModeStatic(context: Context): SystemMaintenanceMode {
            return runCatching {
                val raw = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_MAINT_MODE, "")
                    .orEmpty()
                if (raw.isBlank()) return SystemMaintenanceMode()
                val obj = JSONObject(raw)
                SystemMaintenanceMode(
                    enabled = obj.optBoolean("enabled", false),
                    readOnlyForNonCreator = obj.optBoolean("readOnlyForNonCreator", true),
                    title = obj.optString("title").ifBlank { "Pemeliharaan Sistem Terjadwal" },
                    message = obj.optString("message").ifBlank {
                        "Sistem sedang dalam pemeliharaan sementara oleh Creator Web."
                    },
                    estimatedEndLabel = obj.optString("estimatedEndLabel"),
                    updatedByName = obj.optString("updatedByName")
                )
            }.getOrDefault(SystemMaintenanceMode())
        }

        private fun saveCachedMaintenanceMode(context: Context?, mode: SystemMaintenanceMode) {
            if (context == null) return
            runCatching {
                val json = JSONObject()
                    .put("enabled", mode.enabled)
                    .put("readOnlyForNonCreator", mode.readOnlyForNonCreator)
                    .put("title", mode.title)
                    .put("message", mode.message)
                    .put("estimatedEndLabel", mode.estimatedEndLabel)
                    .put("updatedByName", mode.updatedByName)
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_MAINT_MODE, json.toString())
                    .apply()
            }
        }

        fun getCachedReportSignatoryStatic(context: Context): SystemReportSignatory {
            return runCatching {
                val raw = context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .getString(KEY_REPORT_SIGNATORY, "")
                    .orEmpty()
                if (raw.isBlank()) return SystemReportSignatory()
                val obj = JSONObject(raw)
                val kaprogObj = obj.optJSONObject("kaprogSignatories")
                val kaprogMap = buildMap<String, ReportSignatoryPerson> {
                    if (kaprogObj != null) {
                        val keys = kaprogObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next().trim()
                            val pObj = kaprogObj.optJSONObject(k)
                            if (k.isNotBlank() && pObj != null) {
                                put(
                                    k,
                                    ReportSignatoryPerson(
                                        uid = pObj.optString("uid"),
                                        name = pObj.optString("name"),
                                        nip = pObj.optString("nip"),
                                        position = pObj.optString("position")
                                    )
                                )
                            }
                        }
                    }
                }
                SystemReportSignatory(
                    headOfLabName = obj.optString("headOfLabName"),
                    headOfLabNip = obj.optString("headOfLabNip"),
                    headOfLabTitle = obj.optString("headOfLabTitle").ifBlank { "Kepala Laboratorium" },
                    signLocationCity = obj.optString("signLocationCity").ifBlank { "Cileungsi, Kab. Bogor" },
                    stampImageBase64 = obj.optString("stampImageBase64"),
                    includeSignatoryInPdf = obj.optBoolean("includeSignatoryInPdf", true),
                    updatedByName = obj.optString("updatedByName"),
                    headOfLabUid = obj.optString("headOfLabUid"),
                    kaprogSignatories = kaprogMap
                )
            }.getOrDefault(SystemReportSignatory())
        }

        private fun saveCachedReportSignatory(context: Context?, signatory: SystemReportSignatory) {
            if (context == null) return
            runCatching {
                val kaprogObj = JSONObject()
                signatory.kaprogSignatories.forEach { (key, person) ->
                    kaprogObj.put(
                        key,
                        JSONObject()
                            .put("uid", person.uid)
                            .put("name", person.name)
                            .put("nip", person.nip)
                            .put("position", person.position)
                    )
                }
                val json = JSONObject()
                    .put("headOfLabUid", signatory.headOfLabUid)
                    .put("headOfLabName", signatory.headOfLabName)
                    .put("headOfLabNip", signatory.headOfLabNip)
                    .put("headOfLabTitle", signatory.headOfLabTitle)
                    .put("signLocationCity", signatory.signLocationCity)
                    .put("stampImageBase64", signatory.stampImageBase64)
                    .put("includeSignatoryInPdf", signatory.includeSignatoryInPdf)
                    .put("kaprogSignatories", kaprogObj)
                    .put("updatedByName", signatory.updatedByName)
                context.applicationContext
                    .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_REPORT_SIGNATORY, json.toString())
                    .apply()
            }
        }
    }
}
