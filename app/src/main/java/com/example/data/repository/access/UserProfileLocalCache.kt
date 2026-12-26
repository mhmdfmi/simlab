package com.example.data.repository.access

import android.content.Context
import com.example.data.model.access.UserProfile
import org.json.JSONArray
import org.json.JSONObject

data class LocalLegalConsentRecord(
    val uid: String,
    val version: Int,
    val termsVersion: String,
    val privacyVersion: String,
    val acceptedAtMs: Long
)

/**
 * Lightweight private cache storing the last verified non-secret [UserProfile] snapshot per UID
 * so returning users skip the blocking "Checking Access Permissions" gate on cold start while
 * background Firestore listeners continue enforcing real-time permission updates.
 *
 * Security note: Auth token verification flags (`hasSysadminClaim`, `isAuthTokenVerified`,
 * `authTokenEmail`, `isAuthEmailVerified`) are NEVER persisted here and are always recomputed
 * from the active FirebaseAuth session.
 */
class UserProfileLocalCache(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveProfile(profile: UserProfile, cachedAtMs: Long = System.currentTimeMillis()) {
        if (profile.id.isBlank()) return
        val existingConsent = getLegalConsent(profile.id)
        val mergedLegalVersion = maxOf(profile.legalAcceptedVersion, existingConsent?.version ?: 0)
        val mergedTermsVer = if (profile.legalAcceptedVersion >= (existingConsent?.version ?: 0) && profile.acceptedTermsVersion.isNotBlank()) {
            profile.acceptedTermsVersion
        } else {
            existingConsent?.termsVersion?.ifBlank { profile.acceptedTermsVersion } ?: profile.acceptedTermsVersion
        }
        val mergedPrivacyVer = if (profile.legalAcceptedVersion >= (existingConsent?.version ?: 0) && profile.acceptedPrivacyVersion.isNotBlank()) {
            profile.acceptedPrivacyVersion
        } else {
            existingConsent?.privacyVersion?.ifBlank { profile.acceptedPrivacyVersion } ?: profile.acceptedPrivacyVersion
        }
        val mergedAcceptedAt = if (profile.legalAcceptedVersion >= (existingConsent?.version ?: 0) && profile.legalAcceptedAtMs > 0L) {
            profile.legalAcceptedAtMs
        } else {
            existingConsent?.acceptedAtMs?.takeIf { it > 0L } ?: profile.legalAcceptedAtMs
        }

        val json = encodeProfileJson(
            profile = profile.copy(
                legalAcceptedVersion = mergedLegalVersion,
                acceptedTermsVersion = mergedTermsVer,
                acceptedPrivacyVersion = mergedPrivacyVer,
                legalAcceptedAtMs = mergedAcceptedAt
            ),
            cachedAtMs = cachedAtMs
        )
        prefs.edit()
            .putString(KEY_ACTIVE_UID, profile.id)
            .putString(profileKey(profile.id), json)
            .apply()
    }

    fun loadProfile(uid: String): UserProfile? {
        if (uid.isBlank()) return null
        val raw = prefs.getString(profileKey(uid), null) ?: return null
        val decoded = decodeProfileJson(raw) ?: return null
        if (decoded.id != uid) return null
        val localConsent = getLegalConsent(uid)
        return if (localConsent != null && localConsent.version > decoded.legalAcceptedVersion) {
            decoded.copy(
                legalAcceptedVersion = localConsent.version,
                acceptedTermsVersion = localConsent.termsVersion,
                acceptedPrivacyVersion = localConsent.privacyVersion,
                legalAcceptedAtMs = localConsent.acceptedAtMs
            )
        } else {
            decoded
        }
    }

    fun saveLegalConsent(record: LocalLegalConsentRecord) {
        if (record.uid.isBlank()) return
        val json = JSONObject().apply {
            put("uid", record.uid)
            put("version", record.version)
            put("termsVersion", record.termsVersion)
            put("privacyVersion", record.privacyVersion)
            put("acceptedAtMs", record.acceptedAtMs)
        }.toString()
        val editor = prefs.edit().putString(legalKey(record.uid), json)
        val cachedProfile = loadProfile(record.uid)
        if (cachedProfile != null) {
            val updated = cachedProfile.copy(
                legalAcceptedVersion = maxOf(cachedProfile.legalAcceptedVersion, record.version),
                acceptedTermsVersion = record.termsVersion,
                acceptedPrivacyVersion = record.privacyVersion,
                legalAcceptedAtMs = record.acceptedAtMs
            )
            editor.putString(profileKey(record.uid), encodeProfileJson(updated, System.currentTimeMillis()))
        }
        editor.apply()
    }

    fun getLegalConsent(uid: String): LocalLegalConsentRecord? {
        if (uid.isBlank()) return null
        val raw = prefs.getString(legalKey(uid), null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val savedUid = obj.optString("uid", "")
            if (savedUid != uid) return@runCatching null
            LocalLegalConsentRecord(
                uid = savedUid,
                version = obj.optInt("version", 0),
                termsVersion = obj.optString("termsVersion", ""),
                privacyVersion = obj.optString("privacyVersion", ""),
                acceptedAtMs = obj.optLong("acceptedAtMs", 0L)
            )
        }.getOrNull()
    }

    fun clearProfile(uid: String) {
        if (uid.isBlank()) return
        prefs.edit()
            .remove(profileKey(uid))
            .apply()
    }

    fun clearAllProfilesPreserveLegal() {
        val editor = prefs.edit()
        val activeUid = prefs.getString(KEY_ACTIVE_UID, null)
        if (!activeUid.isNullOrBlank()) {
            editor.remove(profileKey(activeUid))
        }
        prefs.all.keys
            .filter { it.startsWith(PROFILE_KEY_PREFIX) }
            .forEach { editor.remove(it) }
        editor.remove(KEY_ACTIVE_UID)
        editor.apply()
    }

    companion object {
        private const val PREFS_NAME = "simlab_user_profile_cache"
        private const val KEY_ACTIVE_UID = "active_uid"
        private const val PROFILE_KEY_PREFIX = "profile_"
        private const val LEGAL_KEY_PREFIX = "legal_"

        private fun profileKey(uid: String): String = "$PROFILE_KEY_PREFIX$uid"
        private fun legalKey(uid: String): String = "$LEGAL_KEY_PREFIX$uid"

        internal fun encodeProfileJson(profile: UserProfile, cachedAtMs: Long): String {
            val labArray = JSONArray()
            profile.assignedLabIds.forEach { labArray.put(it) }
            return JSONObject().apply {
                put("id", profile.id)
                put("email", profile.email)
                put("name", profile.name)
                put("role", profile.role)
                put("status", profile.status)
                put("inviteId", profile.inviteId)
                put("approvedBy", profile.approvedBy)
                put("requestedAtMs", profile.requestedAtMs)
                put("expiresAtMs", profile.expiresAtMs)
                put("assignedMajorId", profile.assignedMajorId)
                put("assignedMajorCode", profile.assignedMajorCode)
                put("assignedLabIds", labArray)
                put("phone", profile.phone)
                put("position", profile.position)
                put("nipNim", profile.nipNim)
                put("username", profile.username)
                put("address", profile.address)
                put("banned", profile.banned)
                put("isSystemOwner", profile.isSystemOwner)
                put("lastLoginAtMs", profile.lastLoginAtMs)
                put("lastLoginDevice", profile.lastLoginDevice)
                put("legalAcceptedVersion", profile.legalAcceptedVersion)
                put("acceptedTermsVersion", profile.acceptedTermsVersion)
                put("acceptedPrivacyVersion", profile.acceptedPrivacyVersion)
                put("legalAcceptedAtMs", profile.legalAcceptedAtMs)
                put("cachedAtMs", cachedAtMs)
            }.toString()
        }

        internal fun decodeProfileJson(raw: String): UserProfile? = runCatching {
            val obj = JSONObject(raw)
            val id = obj.optString("id", "").trim()
            if (id.isEmpty()) return@runCatching null
            val labsArr = obj.optJSONArray("assignedLabIds")
            val labs = if (labsArr != null) {
                buildList(labsArr.length()) {
                    for (i in 0 until labsArr.length()) {
                        val v = labsArr.optString(i, "").trim()
                        if (v.isNotEmpty()) add(v)
                    }
                }
            } else {
                emptyList()
            }
            UserProfile(
                id = id,
                email = obj.optString("email", ""),
                name = obj.optString("name", ""),
                role = obj.optString("role", UserProfile.ROLE_PENDING),
                status = obj.optString("status", ""),
                inviteId = obj.optString("inviteId", ""),
                approvedBy = obj.optString("approvedBy", ""),
                requestedAtMs = obj.optLong("requestedAtMs", 0L),
                expiresAtMs = obj.optLong("expiresAtMs", 0L),
                assignedMajorId = obj.optString("assignedMajorId", ""),
                assignedMajorCode = obj.optString("assignedMajorCode", ""),
                assignedLabIds = labs,
                phone = obj.optString("phone", ""),
                position = obj.optString("position", ""),
                nipNim = obj.optString("nipNim", ""),
                username = obj.optString("username", ""),
                address = obj.optString("address", ""),
                banned = obj.optBoolean("banned", false),
                isSystemOwner = obj.optBoolean("isSystemOwner", false),
                lastLoginAtMs = obj.optLong("lastLoginAtMs", 0L),
                lastLoginDevice = obj.optString("lastLoginDevice", ""),
                legalAcceptedVersion = obj.optInt("legalAcceptedVersion", 0),
                acceptedTermsVersion = obj.optString("acceptedTermsVersion", ""),
                acceptedPrivacyVersion = obj.optString("acceptedPrivacyVersion", ""),
                legalAcceptedAtMs = obj.optLong("legalAcceptedAtMs", 0L),
                // Security: never trust persisted auth token claims
                hasSysadminClaim = false,
                isAuthTokenVerified = false,
                authTokenEmail = "",
                isAuthEmailVerified = false
            )
        }.getOrNull()
    }
}
