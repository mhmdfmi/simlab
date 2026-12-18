package com.example.data.repository.booking

import android.content.Context
import android.util.Log
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

class KbmExclusionRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val collection = db.collection(COLLECTION_NAME)

    fun observeExclusions(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        allowedMajorIds: Set<String>? = null
    ): Flow<List<KbmExclusion>> {
        return collection
            .orderBy("startDateIso", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                filterByScope(snap.toObjects(KbmExclusion::class.java), labIdFilter, allowedLabIds, allowedMajorIds)
            }
            .safeFirestoreList(TAG)
    }

    suspend fun getExclusionsOnce(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        allowedMajorIds: Set<String>? = null
    ): List<KbmExclusion> {
        return try {
            val snap = collection
                .orderBy("startDateIso", Query.Direction.DESCENDING)
                .get()
                .await()
            filterByScope(snap.toObjects(KbmExclusion::class.java), labIdFilter, allowedLabIds, allowedMajorIds)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memuat aturan Tanpa KBM", e)
            emptyList()
        }
    }

    private fun filterByScope(
        items: List<KbmExclusion>,
        labIdFilter: String?,
        allowedLabIds: List<String>?,
        allowedMajorIds: Set<String>? = null
    ): List<KbmExclusion> {
        val cleanAllowed = allowedLabIds
            ?.map { it.trim().uppercase() }
            ?.filter { it.isNotBlank() && it != "ALL" }
            ?.toSet()
        val cleanAllowedMajors = allowedMajorIds
            ?.map { it.trim().uppercase() }
            ?.filter { it.isNotBlank() }
            ?.toSet()
        val cleanFilter = labIdFilter?.trim()?.uppercase().orEmpty()

        return items.filter { item ->
            val scope = item.resolvedScopeType()
            val itemLab = item.labId.trim().uppercase().ifBlank { "ALL" }
            val itemMajor = item.majorId.trim().uppercase()
            val inAllowed = when (scope) {
                KbmExclusion.SCOPE_SCHOOL -> true
                KbmExclusion.SCOPE_MAJOR -> cleanAllowedMajors == null || itemMajor in cleanAllowedMajors
                else -> cleanAllowed == null || itemLab == "ALL" || itemLab in cleanAllowed
            }
            val matchesFilter = cleanFilter.isBlank() || cleanFilter == "ALL" ||
                scope == KbmExclusion.SCOPE_SCHOOL ||
                scope == KbmExclusion.SCOPE_MAJOR ||
                itemLab == "ALL" ||
                itemLab == cleanFilter
            inAllowed && matchesFilter
        }
    }

    suspend fun saveExclusion(exclusion: KbmExclusion): Result<String> {
        return try {
            val cleanTitle = exclusion.title.trim().take(120)
            require(cleanTitle.isNotBlank()) { "Nama kegiatan/keterangan Tanpa KBM wajib diisi." }
            val startIso = exclusion.startDateIso.trim()
            val endIso = exclusion.endDateIso.trim()
            require(ISO_DATE_REGEX.matches(startIso) && ISO_DATE_REGEX.matches(endIso)) {
                "Format tanggal mulai & selesai harus yyyy-MM-dd."
            }
            require(endIso >= startIso) {
                "Tanggal selesai tidak boleh lebih awal dari tanggal mulai."
            }

            val resolvedScope = exclusion.resolvedScopeType()
            val cleanLabId = when (resolvedScope) {
                KbmExclusion.SCOPE_SCHOOL, KbmExclusion.SCOPE_MAJOR -> "ALL"
                else -> exclusion.labId.trim().uppercase().ifBlank { "ALL" }
            }
            val finalScope = if (resolvedScope == KbmExclusion.SCOPE_LAB && cleanLabId == "ALL") {
                KbmExclusion.SCOPE_SCHOOL
            } else {
                resolvedScope
            }
            val resolvedMeta = if (finalScope == KbmExclusion.SCOPE_LAB && cleanLabId != "ALL") {
                FirestoreQueryUtils.resolveLabScopeMeta(db, cleanLabId)
            } else {
                null
            }
            val resolvedMajorId = when (finalScope) {
                KbmExclusion.SCOPE_SCHOOL -> Lab.SHARED_MAJOR_ID
                KbmExclusion.SCOPE_MAJOR -> exclusion.majorId.trim().ifBlank {
                    throw IllegalArgumentException("Pilih jurusan untuk cakupan Tanpa KBM per jurusan.")
                }
                else -> resolvedMeta?.majorId
                    ?: exclusion.majorId.trim().ifBlank { Lab.SHARED_MAJOR_ID }
            }
            val resolvedMajorCode = when (finalScope) {
                KbmExclusion.SCOPE_SCHOOL -> Lab.SHARED_MAJOR_CODE
                KbmExclusion.SCOPE_MAJOR -> exclusion.majorCode.trim().uppercase().ifBlank { resolvedMajorId.uppercase().take(20) }
                else -> resolvedMeta?.majorCode
                    ?: exclusion.majorCode.trim().uppercase().ifBlank { Lab.SHARED_MAJOR_CODE }
            }
            val resolvedLabName = when (finalScope) {
                KbmExclusion.SCOPE_SCHOOL -> "Seluruh Sekolah"
                KbmExclusion.SCOPE_MAJOR -> "Semua Lab Jurusan $resolvedMajorCode"
                else -> exclusion.labName.trim().ifBlank { cleanLabId }
            }

            val docRef = if (exclusion.id.isNotBlank()) {
                collection.document(exclusion.id)
            } else {
                collection.document()
            }

            val payload = linkedMapOf<String, Any>(
                "title" to cleanTitle,
                "reason" to exclusion.reason.trim().take(240),
                "scopeType" to finalScope,
                "labId" to cleanLabId,
                "labName" to resolvedLabName,
                "majorId" to resolvedMajorId,
                "majorCode" to resolvedMajorCode,
                "startDateIso" to startIso,
                "endDateIso" to endIso,
                "isActive" to exclusion.isActive,
                "createdBy" to exclusion.createdBy.trim(),
                "createdByName" to exclusion.createdByName.trim().ifBlank { "Pengelola Lab" },
                "createdRole" to exclusion.createdRole.trim(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exclusion.id.isBlank()) {
                payload["createdAt"] = FieldValue.serverTimestamp()
            }
            FirestoreProvider.awaitOnlineOrQueued(
                if (exclusion.id.isBlank()) docRef.set(payload) else docRef.update(payload)
            )
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyimpan aturan Tanpa KBM", e)
            Result.failure(e)
        }
    }

    suspend fun toggleActive(exclusionId: String, active: Boolean): Result<Unit> {
        return try {
            require(exclusionId.isNotBlank()) { "ID aturan Tanpa KBM tidak valid." }
            FirestoreProvider.awaitOnlineOrQueued(
                collection.document(exclusionId).update(
                    mapOf(
                        "isActive" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mengubah status Tanpa KBM", e)
            Result.failure(e)
        }
    }

    suspend fun deleteExclusion(exclusionId: String): Result<Unit> {
        return try {
            require(exclusionId.isNotBlank()) { "ID aturan Tanpa KBM tidak valid." }
            FirestoreProvider.awaitOnlineOrQueued(collection.document(exclusionId).delete())
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menghapus aturan Tanpa KBM", e)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "KbmExclusionRepo"
        const val COLLECTION_NAME = "kbm_exclusions"
        private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    }
}
