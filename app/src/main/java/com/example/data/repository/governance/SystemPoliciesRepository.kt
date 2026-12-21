package com.example.data.repository.governance

import android.content.Context
import android.util.Log
import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.domain.shared.CalendarDayOperationalMode
import com.example.domain.shared.CalendarOverrideEntry
import com.example.domain.shared.CalendarSyncConfig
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
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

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
                val rawProcModes = parseProcurementModesMap(snap.get("procurementApprovalModesByMajor"))
                val rawSyncConfig = parseCalendarSyncConfig(snap.get("calendarSyncConfig"))
                val rawOverrides = parseSpecialDayOverrides(snap.get("specialDayOverrides"))

                val policy = SystemOperationalPolicy(
                    maxLoanDurationDays = (snap.getLong("maxLoanDurationDays")?.toInt() ?: 7).coerceIn(1, 30),
                    requireApprovalForLoans = snap.getBoolean("requireApprovalForLoans") ?: false,
                    autoApproveSameDayLoans = snap.getBoolean("autoApproveSameDayLoans") ?: false,
                    defaultConsumableMinStock = (snap.getLong("defaultConsumableMinStock")?.toInt() ?: 5).coerceIn(0, 500),
                    holidays = rawHolidays,
                    calendarSyncConfig = rawSyncConfig,
                    specialDayOverrides = rawOverrides,
                    procurementApprovalModesByMajor = rawProcModes,
                    requireProcurementKepalaLabApproval = snap.getBoolean("requireProcurementKepalaLabApproval") ?: true,
                    requireProcurementKaprogApproval = snap.getBoolean("requireProcurementKaprogApproval") ?: true,
                    autoPassProcurementAfter24h = snap.getBoolean("autoPassProcurementAfter24h") ?: false,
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

    suspend fun getOperationalPolicyOnce(
        context: Context? = null,
        throwOnAuthError: Boolean = false,
        forceRefresh: Boolean = false
    ): SystemOperationalPolicy {
        return try {
            val snap = FirestoreQueryUtils.getDocumentCacheFirstWithTtl(
                docRef = operationalPolicyDoc,
                logTag = TAG,
                documentPath = "system_config/operational_policy",
                ttlMs = FirestoreQueryUtils.DEFAULT_POLICY_TTL_MS,
                forceRefresh = forceRefresh
            )
            val rawHolidays = (snap.get("holidays") as? List<*>)
                ?.mapNotNull { entry ->
                    val map = entry as? Map<*, *> ?: return@mapNotNull null
                    val dateIso = map["dateIso"]?.toString()?.trim().orEmpty()
                    val label = map["label"]?.toString()?.trim().orEmpty()
                    if (dateIso.isBlank() || label.isBlank()) null else LabHoliday(dateIso, label)
                }
                ?.sortedBy { it.dateIso }
                .orEmpty()
            val rawProcModes = parseProcurementModesMap(snap.get("procurementApprovalModesByMajor"))
            val rawSyncConfig = parseCalendarSyncConfig(snap.get("calendarSyncConfig"))
            val rawOverrides = parseSpecialDayOverrides(snap.get("specialDayOverrides"))
            SystemOperationalPolicy(
                maxLoanDurationDays = (snap.getLong("maxLoanDurationDays")?.toInt() ?: 7).coerceIn(1, 30),
                requireApprovalForLoans = snap.getBoolean("requireApprovalForLoans") ?: false,
                autoApproveSameDayLoans = snap.getBoolean("autoApproveSameDayLoans") ?: false,
                defaultConsumableMinStock = (snap.getLong("defaultConsumableMinStock")?.toInt() ?: 5).coerceIn(0, 500),
                holidays = rawHolidays,
                calendarSyncConfig = rawSyncConfig,
                specialDayOverrides = rawOverrides,
                procurementApprovalModesByMajor = rawProcModes,
                requireProcurementKepalaLabApproval = snap.getBoolean("requireProcurementKepalaLabApproval") ?: true,
                requireProcurementKaprogApproval = snap.getBoolean("requireProcurementKaprogApproval") ?: true,
                autoPassProcurementAfter24h = snap.getBoolean("autoPassProcurementAfter24h") ?: false,
                updatedByName = snap.getString("updatedByName").orEmpty()
            ).also { saveCachedOperationalPolicy(context, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            Log.w(
                TAG,
                "Gagal membaca operational_policy [code=$codeName, cat=$category, op=GET, path=system_config/operational_policy]: ${e.message}"
            )
            if (throwOnAuthError && category.isAuthOrPermission) {
                throw e
            }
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
            val cleanOverrides = policy.specialDayOverrides
                .map {
                    CalendarOverrideEntry(
                        dateIso = it.dateIso.trim(),
                        mode = CalendarDayOperationalMode.parseOverrideMode(it.mode.code),
                        customLabel = it.customLabel.trim().take(80),
                        hidden = it.hidden
                    )
                }
                .filter { DATE_ISO_REGEX.matches(it.dateIso) }
                .distinctBy { it.dateIso }
                .sortedBy { it.dateIso }
                .take(120)
            val cleanSync = policy.calendarSyncConfig.copy(
                defaultJointLeaveMode = policy.calendarSyncConfig.sanitizedDefaultJointLeaveMode
            )
            val cleanModes = policy.procurementApprovalModesByMajor.entries
                .mapNotNull { (k, v) ->
                    val cleanKey = k.trim().take(60)
                    if (cleanKey.isBlank()) null else cleanKey to v
                }
                .take(40)
                .toMap()
            val sanitized = policy.copy(
                maxLoanDurationDays = policy.maxLoanDurationDays.coerceIn(1, 30),
                defaultConsumableMinStock = policy.defaultConsumableMinStock.coerceIn(0, 500),
                holidays = cleanHolidays,
                calendarSyncConfig = cleanSync,
                specialDayOverrides = cleanOverrides,
                procurementApprovalModesByMajor = cleanModes,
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
                "calendarSyncConfig" to mapOf(
                    "syncNationalHolidays" to cleanSync.syncNationalHolidays,
                    "syncJointLeave" to cleanSync.syncJointLeave,
                    "syncObservances" to cleanSync.syncObservances,
                    "syncMuhammadiyahCalendar" to cleanSync.syncMuhammadiyahCalendar,
                    "defaultJointLeaveMode" to cleanSync.sanitizedDefaultJointLeaveMode.code
                ),
                "specialDayOverrides" to cleanOverrides.map {
                    mapOf(
                        "dateIso" to it.dateIso,
                        "mode" to it.mode.code,
                        "customLabel" to it.customLabel,
                        "hidden" to it.hidden
                    )
                },
                "procurementApprovalModesByMajor" to sanitized.procurementApprovalModesByMajor.mapValues { it.value.code },
                "requireProcurementKepalaLabApproval" to sanitized.requireProcurementKepalaLabApproval,
                "requireProcurementKaprogApproval" to sanitized.requireProcurementKaprogApproval,
                "autoPassProcurementAfter24h" to sanitized.autoPassProcurementAfter24h,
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

    suspend fun getNumberingQrPolicyOnce(
        context: Context? = null,
        forceRefresh: Boolean = false
    ): SystemNumberingQrPolicy {
        return runCatching {
            val snap = FirestoreQueryUtils.getDocumentCacheFirstWithTtl(
                docRef = numberingQrPolicyDoc,
                logTag = TAG,
                documentPath = "system_config/numbering_qr_policy",
                ttlMs = FirestoreQueryUtils.DEFAULT_POLICY_TTL_MS,
                forceRefresh = forceRefresh
            )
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
                val rawPerReport = snap.get("perReportSignatories") as? Map<*, *>
                val perReportMap = buildMap<String, ReportTypeSignatoryConfig> {
                    rawPerReport?.forEach { (k, v) ->
                        val key = (k as? String)?.trim()?.uppercase().orEmpty()
                        val m = v as? Map<*, *>
                        if (key.isNotBlank() && m != null) {
                            put(
                                key,
                                ReportTypeSignatoryConfig(
                                    useDefault = (m["useDefault"] as? Boolean) ?: true,
                                    enablePengelola = (m["enablePengelola"] as? Boolean) ?: true,
                                    enableKepalaLab = (m["enableKepalaLab"] as? Boolean) ?: true,
                                    enableKaprog = (m["enableKaprog"] as? Boolean) ?: true,
                                    headOfLabUid = (m["headOfLabUid"] as? String).orEmpty().trim(),
                                    headOfLabName = (m["headOfLabName"] as? String).orEmpty().trim(),
                                    headOfLabNip = (m["headOfLabNip"] as? String).orEmpty().trim(),
                                    headOfLabTitle = (m["headOfLabTitle"] as? String).orEmpty().trim(),
                                    kaprogUid = (m["kaprogUid"] as? String).orEmpty().trim(),
                                    kaprogName = (m["kaprogName"] as? String).orEmpty().trim(),
                                    kaprogNip = (m["kaprogNip"] as? String).orEmpty().trim(),
                                    kaprogPosition = (m["kaprogPosition"] as? String).orEmpty().trim()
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
                    kaprogSignatories = kaprogMap,
                    perReportSignatories = perReportMap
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
            val sanitizedPerReport = signatory.perReportSignatories.entries
                .mapNotNull { (rawKey, cfg) ->
                    val key = rawKey.trim().uppercase().take(40)
                    if (key.isBlank()) null
                    else key to ReportTypeSignatoryConfig(
                        useDefault = cfg.useDefault,
                        enablePengelola = cfg.enablePengelola,
                        enableKepalaLab = cfg.enableKepalaLab,
                        enableKaprog = cfg.enableKaprog,
                        headOfLabUid = cfg.headOfLabUid.trim().take(128),
                        headOfLabName = cfg.headOfLabName.trim().take(120),
                        headOfLabNip = cfg.headOfLabNip.trim().take(50),
                        headOfLabTitle = cfg.headOfLabTitle.trim().take(80),
                        kaprogUid = cfg.kaprogUid.trim().take(128),
                        kaprogName = cfg.kaprogName.trim().take(120),
                        kaprogNip = cfg.kaprogNip.trim().take(50),
                        kaprogPosition = cfg.kaprogPosition.trim().take(80)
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
                perReportSignatories = sanitizedPerReport,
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
            val perReportPayload = sanitized.perReportSignatories.mapValues { (_, cfg) ->
                mapOf(
                    "useDefault" to cfg.useDefault,
                    "enablePengelola" to cfg.enablePengelola,
                    "enableKepalaLab" to cfg.enableKepalaLab,
                    "enableKaprog" to cfg.enableKaprog,
                    "headOfLabUid" to cfg.headOfLabUid,
                    "headOfLabName" to cfg.headOfLabName,
                    "headOfLabNip" to cfg.headOfLabNip,
                    "headOfLabTitle" to cfg.headOfLabTitle,
                    "kaprogUid" to cfg.kaprogUid,
                    "kaprogName" to cfg.kaprogName,
                    "kaprogNip" to cfg.kaprogNip,
                    "kaprogPosition" to cfg.kaprogPosition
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
                "perReportSignatories" to perReportPayload,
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

        fun parseProcurementModesMap(raw: Any?): Map<String, ProcurementApprovalMode> {
            val map = raw as? Map<*, *> ?: return emptyMap()
            return buildMap {
                map.forEach { (k, v) ->
                    val key = k?.toString()?.trim().orEmpty()
                    val code = v?.toString()?.trim().orEmpty()
                    if (key.isNotBlank() && code.isNotBlank()) {
                        put(key, ProcurementApprovalMode.fromCode(code))
                    }
                }
            }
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
                val modesObj = obj.optJSONObject("procurementApprovalModesByMajor")
                val procModes = buildMap {
                    if (modesObj != null) {
                        val keys = modesObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next().trim()
                            val v = modesObj.optString(k).trim()
                            if (k.isNotBlank() && v.isNotBlank()) {
                                put(k, ProcurementApprovalMode.fromCode(v))
                            }
                        }
                    }
                }
                val syncObj = obj.optJSONObject("calendarSyncConfig")
                val syncConfig = if (syncObj != null) {
                    CalendarSyncConfig(
                        syncNationalHolidays = syncObj.optBoolean("syncNationalHolidays", true),
                        syncJointLeave = syncObj.optBoolean("syncJointLeave", true),
                        syncObservances = syncObj.optBoolean("syncObservances", true),
                        syncMuhammadiyahCalendar = syncObj.optBoolean("syncMuhammadiyahCalendar", true),
                        defaultJointLeaveMode = CalendarDayOperationalMode.parseOverrideMode(
                            syncObj.optString("defaultJointLeaveMode", CalendarDayOperationalMode.OPEN_WITH_NOTICE.code)
                        )
                    )
                } else {
                    CalendarSyncConfig()
                }
                val overridesArr = obj.optJSONArray("specialDayOverrides") ?: JSONArray()
                val overrides = buildList {
                    for (i in 0 until overridesArr.length()) {
                        val oObj = overridesArr.optJSONObject(i) ?: continue
                        val d = oObj.optString("dateIso").trim()
                        if (!DATE_ISO_REGEX.matches(d)) continue
                        add(
                            CalendarOverrideEntry(
                                dateIso = d,
                                mode = CalendarDayOperationalMode.parseOverrideMode(oObj.optString("mode")),
                                customLabel = oObj.optString("customLabel").trim().take(80),
                                hidden = oObj.optBoolean("hidden", false)
                            )
                        )
                    }
                }
                SystemOperationalPolicy(
                    maxLoanDurationDays = obj.optInt("maxLoanDurationDays", 7).coerceIn(1, 30),
                    requireApprovalForLoans = obj.optBoolean("requireApprovalForLoans", false),
                    autoApproveSameDayLoans = obj.optBoolean("autoApproveSameDayLoans", false),
                    defaultConsumableMinStock = obj.optInt("defaultConsumableMinStock", 5).coerceIn(0, 500),
                    holidays = holidays,
                    calendarSyncConfig = syncConfig,
                    specialDayOverrides = overrides,
                    procurementApprovalModesByMajor = procModes,
                    requireProcurementKepalaLabApproval = obj.optBoolean("requireProcurementKepalaLabApproval", true),
                    requireProcurementKaprogApproval = obj.optBoolean("requireProcurementKaprogApproval", true),
                    autoPassProcurementAfter24h = obj.optBoolean("autoPassProcurementAfter24h", false),
                    updatedByName = obj.optString("updatedByName")
                )
            }.getOrDefault(SystemOperationalPolicy())
        }

        private fun parseCalendarSyncConfig(raw: Any?): CalendarSyncConfig {
            val map = raw as? Map<*, *> ?: return CalendarSyncConfig()
            return CalendarSyncConfig(
                syncNationalHolidays = (map["syncNationalHolidays"] as? Boolean) ?: true,
                syncJointLeave = (map["syncJointLeave"] as? Boolean) ?: true,
                syncObservances = (map["syncObservances"] as? Boolean) ?: true,
                syncMuhammadiyahCalendar = (map["syncMuhammadiyahCalendar"] as? Boolean) ?: true,
                defaultJointLeaveMode = CalendarDayOperationalMode.parseOverrideMode(
                    map["defaultJointLeaveMode"]?.toString()
                )
            )
        }

        private fun parseSpecialDayOverrides(raw: Any?): List<CalendarOverrideEntry> {
            val list = raw as? List<*> ?: return emptyList()
            return list.mapNotNull { entry ->
                val map = entry as? Map<*, *> ?: return@mapNotNull null
                val d = map["dateIso"]?.toString()?.trim().orEmpty()
                if (!DATE_ISO_REGEX.matches(d)) return@mapNotNull null
                CalendarOverrideEntry(
                    dateIso = d,
                    mode = CalendarDayOperationalMode.parseOverrideMode(map["mode"]?.toString()),
                    customLabel = map["customLabel"]?.toString()?.trim().orEmpty().take(80),
                    hidden = (map["hidden"] as? Boolean) ?: false
                )
            }.distinctBy { it.dateIso }.sortedBy { it.dateIso }.take(120)
        }

        private fun saveCachedOperationalPolicy(context: Context?, policy: SystemOperationalPolicy) {
            if (context == null) return
            runCatching {
                val arr = JSONArray()
                policy.holidays.forEach {
                    arr.put(JSONObject().put("dateIso", it.dateIso).put("label", it.label))
                }
                val syncObj = JSONObject()
                    .put("syncNationalHolidays", policy.calendarSyncConfig.syncNationalHolidays)
                    .put("syncJointLeave", policy.calendarSyncConfig.syncJointLeave)
                    .put("syncObservances", policy.calendarSyncConfig.syncObservances)
                    .put("syncMuhammadiyahCalendar", policy.calendarSyncConfig.syncMuhammadiyahCalendar)
                    .put("defaultJointLeaveMode", policy.calendarSyncConfig.sanitizedDefaultJointLeaveMode.code)
                val overridesArr = JSONArray()
                policy.specialDayOverrides.forEach {
                    overridesArr.put(
                        JSONObject()
                            .put("dateIso", it.dateIso)
                            .put("mode", it.mode.code)
                            .put("customLabel", it.customLabel)
                            .put("hidden", it.hidden)
                    )
                }
                val modesObj = JSONObject()
                policy.procurementApprovalModesByMajor.forEach { (k, v) ->
                    modesObj.put(k, v.code)
                }
                val json = JSONObject()
                    .put("maxLoanDurationDays", policy.maxLoanDurationDays)
                    .put("requireApprovalForLoans", policy.requireApprovalForLoans)
                    .put("autoApproveSameDayLoans", policy.autoApproveSameDayLoans)
                    .put("defaultConsumableMinStock", policy.defaultConsumableMinStock)
                    .put("holidays", arr)
                    .put("calendarSyncConfig", syncObj)
                    .put("specialDayOverrides", overridesArr)
                    .put("procurementApprovalModesByMajor", modesObj)
                    .put("requireProcurementKepalaLabApproval", policy.requireProcurementKepalaLabApproval)
                    .put("requireProcurementKaprogApproval", policy.requireProcurementKaprogApproval)
                    .put("autoPassProcurementAfter24h", policy.autoPassProcurementAfter24h)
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
                val perReportObj = obj.optJSONObject("perReportSignatories")
                val perReportMap = buildMap<String, ReportTypeSignatoryConfig> {
                    if (perReportObj != null) {
                        val keys = perReportObj.keys()
                        while (keys.hasNext()) {
                            val k = keys.next().trim().uppercase()
                            val cObj = perReportObj.optJSONObject(k)
                            if (k.isNotBlank() && cObj != null) {
                                put(
                                    k,
                                    ReportTypeSignatoryConfig(
                                        useDefault = cObj.optBoolean("useDefault", true),
                                        enablePengelola = cObj.optBoolean("enablePengelola", true),
                                        enableKepalaLab = cObj.optBoolean("enableKepalaLab", true),
                                        enableKaprog = cObj.optBoolean("enableKaprog", true),
                                        headOfLabUid = cObj.optString("headOfLabUid"),
                                        headOfLabName = cObj.optString("headOfLabName"),
                                        headOfLabNip = cObj.optString("headOfLabNip"),
                                        headOfLabTitle = cObj.optString("headOfLabTitle"),
                                        kaprogUid = cObj.optString("kaprogUid"),
                                        kaprogName = cObj.optString("kaprogName"),
                                        kaprogNip = cObj.optString("kaprogNip"),
                                        kaprogPosition = cObj.optString("kaprogPosition")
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
                    kaprogSignatories = kaprogMap,
                    perReportSignatories = perReportMap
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
                val perReportObj = JSONObject()
                signatory.perReportSignatories.forEach { (key, cfg) ->
                    perReportObj.put(
                        key,
                        JSONObject()
                            .put("useDefault", cfg.useDefault)
                            .put("enablePengelola", cfg.enablePengelola)
                            .put("enableKepalaLab", cfg.enableKepalaLab)
                            .put("enableKaprog", cfg.enableKaprog)
                            .put("headOfLabUid", cfg.headOfLabUid)
                            .put("headOfLabName", cfg.headOfLabName)
                            .put("headOfLabNip", cfg.headOfLabNip)
                            .put("headOfLabTitle", cfg.headOfLabTitle)
                            .put("kaprogUid", cfg.kaprogUid)
                            .put("kaprogName", cfg.kaprogName)
                            .put("kaprogNip", cfg.kaprogNip)
                            .put("kaprogPosition", cfg.kaprogPosition)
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
                    .put("perReportSignatories", perReportObj)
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
