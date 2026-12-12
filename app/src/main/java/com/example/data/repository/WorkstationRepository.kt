package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.Asset
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.example.data.model.EquipmentLoan
import com.example.data.model.LoanStatus
import com.example.data.model.WorkstationUnit
import com.example.domain.AssetStockPolicy
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WorkstationRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val collection = db.collection("asset_workstations")
    private val assetsCollection = db.collection("assets")
    private val loansCollection = db.collection("equipment_loans")

    fun observeWorkstations(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): Flow<List<WorkstationUnit>> {
        if (allowedLabIds != null) {
            val cleanAllowed = allowedLabIds.filter { it.isNotBlank() && it != "ALL" }.distinct()
            if (cleanAllowed.isEmpty()) return flowOf(emptyList())
            val targetLabs = if (!labIdFilter.isNullOrBlank() && labIdFilter != "ALL") {
                if (labIdFilter !in cleanAllowed) return flowOf(emptyList())
                listOf(labIdFilter)
            } else {
                cleanAllowed
            }
            return FirestoreQueryUtils.observeChunkedLabField(
                collection = collection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(WorkstationUnit::class.java) },
                logTag = "WorkstationRepo"
            ).map { list ->
                list.distinctBy { it.id }.sortedWith(compareBy({ it.labId }, { it.assetCode }, { it.unitLabel }))
            }.catch { emit(emptyList()) }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            collection
        } else {
            collection.whereEqualTo("labId", labIdFilter)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(WorkstationUnit::class.java)
                    .distinctBy { it.id }
                    .sortedWith(compareBy({ it.labId }, { it.assetCode }, { it.unitLabel }))
            }
            .catch { error ->
                Log.w("WorkstationRepo", "Failed observing workstations: ${error.message}")
                emit(emptyList())
            }
    }

    suspend fun getUnitsForReport(labId: String): List<WorkstationUnit> {
        val cleanLab = labId.trim()
        if (cleanLab.isBlank()) return emptyList()
        return try {
            collection
                .whereEqualTo("labId", cleanLab)
                .get()
                .await()
                .toObjects(WorkstationUnit::class.java)
                .distinctBy { it.id }
        } catch (e: Exception) {
            Log.w("WorkstationRepo", "Gagal mengambil unit workstation laporan untuk $cleanLab: ${e.message}")
            emptyList()
        }
    }

    suspend fun upsertWorkstation(
        unit: WorkstationUnit,
        syncToParentAsset: Boolean = true
    ): Result<String> {
        return try {
            require(unit.assetId.isNotBlank()) { "Asset ID wajib diisi." }
            require(unit.labId.isNotBlank()) { "Ruang Lab wajib diisi." }
            val cleanLabel = unit.unitLabel.trim().uppercase()
            require(cleanLabel.isNotBlank()) { "Label unit workstation wajib diisi (misal PC-01)." }

            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, unit.labId)
            val normalizedUnit = unit.copy(
                unitLabel = cleanLabel,
                majorId = unit.majorId.ifBlank { scopeMeta.majorId },
                majorCode = unit.majorCode.ifBlank { scopeMeta.majorCode },
                condition = AssetCondition.fromCode(unit.condition).code
            )

            val docId = if (normalizedUnit.id.isNotBlank()) {
                normalizedUnit.id
            } else {
                collection.document().id
            }
            val payload = normalizedUnit.toCreateMap(
                serverCreatedAt = FieldValue.serverTimestamp(),
                serverUpdatedAt = FieldValue.serverTimestamp()
            ).toMutableMap()
            if (normalizedUnit.id.isNotBlank()) {
                payload.remove("createdAt")
                collection.document(docId).set(payload, SetOptions.merge()).await()
            } else {
                collection.document(docId).set(payload).await()
            }

            if (syncToParentAsset) {
                syncWorkstationsToParentAsset(normalizedUnit.assetId)
            }
            Result.success(docId)
        } catch (e: Exception) {
            Log.e("WorkstationRepo", "Failed saving workstation unit", e)
            Result.failure(e)
        }
    }

    suspend fun generateWorkstationsRange(
        asset: Asset,
        prefix: String,
        startNumber: Int,
        count: Int,
        specsSummary: String,
        createdBy: String,
        syncToParentAsset: Boolean = true
    ): Result<Int> {
        return try {
            require(asset.id.isNotBlank()) { "Asset ID tidak valid." }
            require(count in 1..60) { "Jumlah generate unit harus antara 1 hingga 60 unit." }
            val cleanPrefix = prefix.trim().uppercase().ifBlank { "PC" }
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, asset.labId)
            val existing = collection
                .whereEqualTo("labId", asset.labId)
                .whereEqualTo("assetId", asset.id)
                .get()
                .await()
                .toObjects(WorkstationUnit::class.java)
            val existingLabels = existing.map { it.unitLabel.trim().uppercase() }.toSet()

            val batch = db.batch()
            var created = 0
            for (offset in 0 until count) {
                val num = startNumber + offset
                val label = "$cleanPrefix-${num.toString().padStart(2, '0')}"
                if (label in existingLabels) continue
                val unit = WorkstationUnit(
                    assetId = asset.id,
                    assetCode = asset.code,
                    assetName = asset.name,
                    labId = asset.labId,
                    majorId = asset.majorId.ifBlank { scopeMeta.majorId },
                    majorCode = asset.majorCode.ifBlank { scopeMeta.majorCode },
                    unitLabel = label,
                    specsSummary = specsSummary.trim(),
                    condition = AssetCondition.GOOD.code,
                    createdBy = createdBy
                )
                val docRef = collection.document()
                batch.set(
                    docRef,
                    unit.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp())
                )
                created++
            }
            if (created > 0) {
                batch.commit().await()
                if (syncToParentAsset) {
                    syncWorkstationsToParentAsset(asset.id)
                }
            }
            Result.success(created)
        } catch (e: Exception) {
            Log.e("WorkstationRepo", "Failed generating workstation units", e)
            Result.failure(e)
        }
    }

    suspend fun deleteWorkstation(
        unitId: String,
        assetId: String,
        syncToParentAsset: Boolean = true
    ): Result<Unit> {
        return try {
            require(unitId.isNotBlank()) { "ID unit workstation tidak valid." }
            if (syncToParentAsset && assetId.isNotBlank()) {
                val preAsset = assetsCollection.document(assetId).get().await().toObject(Asset::class.java)
                if (preAsset != null) {
                    val units = collection
                        .whereEqualTo("labId", preAsset.labId)
                        .whereEqualTo("assetId", assetId)
                        .get()
                        .await()
                        .toObjects(WorkstationUnit::class.java)
                    val activeStatuses = setOf(
                        LoanStatus.BORROWED.code,
                        LoanStatus.OVERDUE.code,
                        LoanStatus.PARTIALLY_RETURNED.code
                    )
                    val activeLoans = loansCollection.whereEqualTo("labId", preAsset.labId).get().await()
                        .toObjects(EquipmentLoan::class.java)
                        .filter { it.status in activeStatuses }
                    val loanedQty = preAsset.activeLoanedQuantity(activeLoans)
                    val remainingUsable = units
                        .filter { it.id != unitId }
                        .count { it.unitCondition == AssetCondition.GOOD || it.unitCondition == AssetCondition.MINOR_DAMAGE }
                    if (loanedQty > 0 && remainingUsable < loanedQty) {
                        return Result.failure(
                            IllegalStateException(
                                "Unit workstation tidak dapat dihapus karena $loanedQty unit aset '${preAsset.name}' sedang dipinjam."
                            )
                        )
                    }
                }
            }
            collection.document(unitId).delete().await()
            if (syncToParentAsset && assetId.isNotBlank()) {
                syncWorkstationsToParentAsset(assetId, allowZeroReset = true)
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("WorkstationRepo", "Failed deleting workstation unit", e)
            Result.failure(e)
        }
    }

    suspend fun syncWorkstationsToParentAsset(
        assetId: String,
        allowZeroReset: Boolean = false
    ): Result<Unit> {
        return try {
            if (assetId.isBlank()) return Result.success(Unit)

            val assetRef = assetsCollection.document(assetId)
            val preAsset = assetRef.get().await().toObject(Asset::class.java)
                ?: return Result.success(Unit)

            val units = collection
                .whereEqualTo("labId", preAsset.labId)
                .whereEqualTo("assetId", assetId)
                .get()
                .await()
                .toObjects(WorkstationUnit::class.java)

            val activeStatuses = setOf(
                LoanStatus.BORROWED.code,
                LoanStatus.OVERDUE.code,
                LoanStatus.PARTIALLY_RETURNED.code
            )
            val activeLoans = loansCollection.whereEqualTo("labId", preAsset.labId).get().await()
                .toObjects(EquipmentLoan::class.java)
                .filter { it.status in activeStatuses }

            if (units.isEmpty()) {
                if (!allowZeroReset) return Result.success(Unit)
                db.runTransaction { tx ->
                    val current = tx.get(assetRef).toObject(Asset::class.java) ?: return@runTransaction null
                    if (current.activeLoanedQuantity(activeLoans) > 0) {
                        return@runTransaction null
                    }
                    tx.update(
                        assetRef,
                        mapOf(
                            "goodCount" to 0,
                            "minorDamageCount" to 0,
                            "heavyDamageCount" to 0,
                            "lostCount" to 0,
                            "totalStock" to 0,
                            "availableStock" to 0,
                            "status" to AssetStatus.DISPOSED.code,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    null
                }.await()
                return Result.success(Unit)
            }

            val good = units.count { it.unitCondition == AssetCondition.GOOD }
            val minor = units.count { it.unitCondition == AssetCondition.MINOR_DAMAGE }
            val heavy = units.count { it.unitCondition == AssetCondition.HEAVY_DAMAGE }
            val lost = units.count { it.unitCondition == AssetCondition.LOST }
            val total = units.size

            db.runTransaction { tx ->
                val current = tx.get(assetRef).toObject(Asset::class.java) ?: return@runTransaction null
                val loanedQty = current.activeLoanedQuantity(activeLoans)
                val usable = (good + minor).coerceAtLeast(0)
                val avail = (usable - loanedQty).coerceIn(0, usable)
                val normalized = AssetStockPolicy.normalizeForSave(
                    asset = current.copy(
                        goodCount = good,
                        minorDamageCount = minor,
                        heavyDamageCount = heavy,
                        lostCount = lost,
                        totalStock = total,
                        availableStock = avail
                    ),
                    loanedQuantity = loanedQty
                )
                tx.update(
                    assetRef,
                    mapOf(
                        "goodCount" to normalized.goodCount,
                        "minorDamageCount" to normalized.minorDamageCount,
                        "heavyDamageCount" to normalized.heavyDamageCount,
                        "lostCount" to normalized.lostCount,
                        "totalStock" to normalized.totalStock,
                        "availableStock" to normalized.availableStock,
                        "condition" to normalized.summaryCondition,
                        "status" to normalized.resolvedStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("WorkstationRepo", "Failed syncing workstations to parent asset", e)
            Result.failure(e)
        }
    }
}
