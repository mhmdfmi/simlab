package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.WorkstationUnit
import com.example.domain.inventory.AssetStockPolicy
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
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

data class UnitSyncOutcome(
    val createdCount: Int = 0,
    val removedCount: Int = 0,
    val warningMessage: String? = null
)

data class UnitSyncPlan(
    val labelsToCreate: List<String> = emptyList(),
    val excessCountToRemove: Int = 0
)

class WorkstationRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val collection = db.collection("asset_workstations")
    private val assetsCollection = db.collection("assets")
    private val loansCollection = db.collection("equipment_loans")
    private val maintenanceCollection = db.collection("maintenance_tasks")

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
        return getUnitsForReport(labIdFilter = cleanLab, allowedLabIds = null)
    }

    suspend fun getUnitsForReport(
        labIdFilter: String?,
        allowedLabIds: List<String>?
    ): List<WorkstationUnit> {
        return try {
            val cleanFilter = labIdFilter?.trim().orEmpty()
            val targetLabs: List<String>? = if (allowedLabIds != null) {
                val cleanAllowed = allowedLabIds.map { it.trim().uppercase() }.filter { it.isNotBlank() && it != "ALL" }.distinct()
                if (cleanAllowed.isEmpty()) return emptyList()
                if (cleanFilter.isNotBlank() && !cleanFilter.equals("ALL", ignoreCase = true)) {
                    val match = cleanAllowed.firstOrNull { it.equals(cleanFilter, ignoreCase = true) } ?: return emptyList()
                    listOf(match)
                } else {
                    cleanAllowed
                }
            } else if (cleanFilter.isNotBlank() && !cleanFilter.equals("ALL", ignoreCase = true)) {
                listOf(cleanFilter)
            } else {
                null
            }

            val raw = if (targetLabs == null) {
                collection.get().await().toObjects(WorkstationUnit::class.java)
            } else {
                val acc = mutableListOf<WorkstationUnit>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += collection.whereIn("labId", chunk).get().await().toObjects(WorkstationUnit::class.java)
                }
                acc
            }
            raw.distinctBy { it.id }
        } catch (e: Exception) {
            Log.w("WorkstationRepo", "Gagal mengambil unit workstation laporan: ${e.message}")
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
                    .onFailure { return Result.failure(it) }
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
            require(count in 1..MAX_BATCH_GENERATE_UNITS) {
                "Jumlah generate unit harus antara 1 hingga $MAX_BATCH_GENERATE_UNITS unit."
            }
            val cleanPrefix = sanitizeUnitPrefix(prefix.ifBlank { suggestUnitPrefix(asset.name, asset.categoryName) })
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, asset.labId)
            val existing = collection
                .whereEqualTo("labId", asset.labId)
                .whereEqualTo("assetId", asset.id)
                .get()
                .await()
                .toObjects(WorkstationUnit::class.java)
            val existingLabels = existing.map { it.unitLabel.trim().uppercase() }.toSet()
            val padWidth = if ((startNumber + count - 1) >= 100) 3 else 2

            val unitsToCreate = buildList {
                for (offset in 0 until count) {
                    val num = startNumber + offset
                    val label = formatUnitLabel(cleanPrefix, num, padWidth)
                    if (label in existingLabels) continue
                    add(
                        WorkstationUnit(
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
                    )
                }
            }
            unitsToCreate.chunked(FIRESTORE_BATCH_CHUNK).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { unit ->
                    val docRef = collection.document()
                    batch.set(
                        docRef,
                        unit.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp())
                    )
                }
                batch.commit().await()
            }
            if (unitsToCreate.isNotEmpty() && syncToParentAsset) {
                syncWorkstationsToParentAsset(asset.id)
                    .onFailure { return Result.failure(it) }
            }
            Result.success(unitsToCreate.size)
        } catch (e: Exception) {
            Log.e("WorkstationRepo", "Failed generating workstation units", e)
            Result.failure(e)
        }
    }

    suspend fun syncUnitsForAssetStockChange(
        asset: Asset,
        prefix: String,
        createdBy: String,
        specsSummary: String = ""
    ): Result<UnitSyncOutcome> {
        return try {
            require(asset.id.isNotBlank()) { "Asset ID tidak valid." }
            require(asset.labId.isNotBlank()) { "Ruang Lab wajib diisi." }
            val targetCount = asset.totalStock.coerceIn(0, MAX_BATCH_GENERATE_UNITS)
            val existing = collection
                .whereEqualTo("labId", asset.labId)
                .whereEqualTo("assetId", asset.id)
                .get()
                .await()
                .toObjects(WorkstationUnit::class.java)

            if (existing.size == targetCount) {
                return Result.success(UnitSyncOutcome())
            }

            val resolvedPrefix = sanitizeUnitPrefix(
                prefix.ifBlank {
                    detectDominantPrefix(existing.map { it.unitLabel })
                        ?: suggestUnitPrefix(asset.name, asset.categoryName)
                }
            )

            if (existing.size < targetCount) {
                val plan = planUnitDelta(
                    existingLabels = existing.map { it.unitLabel },
                    targetCount = targetCount,
                    prefix = resolvedPrefix
                )
                if (plan.labelsToCreate.isEmpty()) {
                    return Result.success(UnitSyncOutcome())
                }
                val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, asset.labId)
                val initialConditions = if (existing.isEmpty()) {
                    buildInitialConditionSequence(asset, plan.labelsToCreate.size)
                } else {
                    List(plan.labelsToCreate.size) { AssetCondition.GOOD.code }
                }

                val unitsToCreate = plan.labelsToCreate.mapIndexed { idx, label ->
                    WorkstationUnit(
                        assetId = asset.id,
                        assetCode = asset.code,
                        assetName = asset.name,
                        labId = asset.labId,
                        majorId = asset.majorId.ifBlank { scopeMeta.majorId },
                        majorCode = asset.majorCode.ifBlank { scopeMeta.majorCode },
                        unitLabel = label,
                        specsSummary = specsSummary.trim(),
                        condition = initialConditions.getOrElse(idx) { AssetCondition.GOOD.code },
                        createdBy = createdBy
                    )
                }

                unitsToCreate.chunked(FIRESTORE_BATCH_CHUNK).forEach { chunk ->
                    val batch = db.batch()
                    chunk.forEach { unit ->
                        batch.set(
                            collection.document(),
                            unit.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp())
                        )
                    }
                    batch.commit().await()
                }
                return Result.success(UnitSyncOutcome(createdCount = unitsToCreate.size))
            }

            // Trim excess trailing units safely without violating active loans or open maintenance unit links
            val excess = existing.size - targetCount
            val activeLoanStatuses = setOf(
                LoanStatus.BORROWED.code,
                LoanStatus.OVERDUE.code,
                LoanStatus.PARTIALLY_RETURNED.code
            )
            val activeLoans = loansCollection
                .whereEqualTo("labId", asset.labId)
                .get()
                .await()
                .toObjects(EquipmentLoan::class.java)
                .filter { it.status in activeLoanStatuses }
            val loanedQty = asset.activeLoanedQuantity(activeLoans)

            val activeMaintenanceLabels = runCatching {
                maintenanceCollection
                    .whereEqualTo("labId", asset.labId)
                    .whereEqualTo("assetId", asset.id)
                    .get()
                    .await()
                    .toObjects(MaintenanceTask::class.java)
                    .filter { it.status != MaintenanceStatus.COMPLETED.code }
                    .flatMap { it.targetUnitLabels }
                    .map { it.trim().uppercase() }
                    .toSet()
            }.getOrDefault(emptySet())

            var remainingUsable = existing.count {
                it.unitCondition == AssetCondition.GOOD || it.unitCondition == AssetCondition.MINOR_DAMAGE
            }

            val candidates = existing
                .filter { it.id.isNotBlank() }
                .sortedWith(
                    compareBy<WorkstationUnit> { it.unitLabel.trim().uppercase() in activeMaintenanceLabels }
                        .thenByDescending { extractTrailingUnitNumber(it.unitLabel) ?: Int.MIN_VALUE }
                        .thenByDescending { it.unitLabel }
                )

            val toDelete = mutableListOf<WorkstationUnit>()
            for (unit in candidates) {
                if (toDelete.size >= excess) break
                val normalizedLabel = unit.unitLabel.trim().uppercase()
                if (normalizedLabel in activeMaintenanceLabels) continue
                val isUsable = unit.unitCondition == AssetCondition.GOOD ||
                    unit.unitCondition == AssetCondition.MINOR_DAMAGE
                if (isUsable && remainingUsable <= loanedQty) continue
                if (isUsable) remainingUsable--
                toDelete.add(unit)
            }

            toDelete.chunked(FIRESTORE_BATCH_CHUNK).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { unit -> batch.delete(collection.document(unit.id)) }
                batch.commit().await()
            }

            val unremoved = excess - toDelete.size
            val warning = if (unremoved > 0) {
                "$unremoved unit dipertahankan karena masih terikat peminjaman aktif atau jadwal perawatan."
            } else {
                null
            }
            Result.success(UnitSyncOutcome(removedCount = toDelete.size, warningMessage = warning))
        } catch (e: Exception) {
            Log.e("WorkstationRepo", "Failed syncing workstation units to stock", e)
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
                    .onFailure { return Result.failure(it) }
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

    companion object {
        const val MAX_BATCH_GENERATE_UNITS = 250
        private const val FIRESTORE_BATCH_CHUNK = 400
        private val TRAILING_NUMBER_REGEX = Regex("(\\d+)$")

        fun sanitizeUnitPrefix(raw: String): String {
            return raw.trim()
                .uppercase()
                .replace(Regex("[^A-Z0-9]"), "")
                .take(6)
                .ifBlank { "UNIT" }
        }

        fun suggestUnitPrefix(assetName: String, categoryName: String = ""): String {
            val haystack = "${assetName.trim()} ${categoryName.trim()}".lowercase()
            return when {
                haystack.contains("laptop") || haystack.contains("notebook") || haystack.contains("chromebook") -> "LAP"
                haystack.contains("pc") || haystack.contains("komputer") || haystack.contains("computer") ||
                    haystack.contains("workstation") || haystack.contains("desktop") || haystack.contains("client") -> "PC"
                haystack.contains("router") || haystack.contains("mikrotik") -> "RTR"
                haystack.contains("switch") || haystack.contains("hub") -> "SWT"
                haystack.contains("access point") || haystack.contains("wifi") || haystack.contains("wireless") -> "AP"
                haystack.contains("proyektor") || haystack.contains("projector") -> "PRJ"
                haystack.contains("monitor") || haystack.contains("layar") -> "MON"
                haystack.contains("printer") || haystack.contains("scanner") -> "PRT"
                haystack.contains("server") || haystack.contains("nas") -> "SRV"
                haystack.contains("ups") -> "UPS"
                else -> "UNIT"
            }
        }

        fun formatUnitLabel(prefix: String, number: Int, padWidth: Int = 2): String {
            val clean = sanitizeUnitPrefix(prefix)
            return "$clean-${number.coerceAtLeast(1).toString().padStart(padWidth.coerceAtLeast(2), '0')}"
        }

        fun extractTrailingUnitNumber(unitLabel: String): Int? {
            return TRAILING_NUMBER_REGEX.find(unitLabel.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
        }

        fun detectDominantPrefix(labels: Collection<String>): String? {
            val prefixes = labels.mapNotNull { label ->
                val dashIdx = label.indexOf('-')
                if (dashIdx > 0) sanitizeUnitPrefix(label.substring(0, dashIdx)) else null
            }
            return prefixes.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        }

        fun naturalUnitComparator(): Comparator<String> {
            return compareBy<String>(
                { it.substringBefore('-').uppercase() },
                { extractTrailingUnitNumber(it) ?: Int.MAX_VALUE },
                { it.uppercase() }
            )
        }

        fun planUnitDelta(
            existingLabels: Collection<String>,
            targetCount: Int,
            prefix: String
        ): UnitSyncPlan {
            val safeTarget = targetCount.coerceAtLeast(0)
            val currentCount = existingLabels.size
            if (currentCount == safeTarget) return UnitSyncPlan()
            if (currentCount > safeTarget) {
                return UnitSyncPlan(excessCountToRemove = currentCount - safeTarget)
            }
            val cleanPrefix = sanitizeUnitPrefix(prefix)
            val needed = safeTarget - currentCount
            val existingSet = existingLabels.map { it.trim().uppercase() }.toSet()
            val maxExistingNum = existingLabels.mapNotNull { extractTrailingUnitNumber(it) }.maxOrNull() ?: 0
            val padWidth = if (maxOf(safeTarget, maxExistingNum + needed) >= 100) 3 else 2

            val toCreate = mutableListOf<String>()
            var candidate = if (maxExistingNum > 0) maxExistingNum + 1 else 1
            while (toCreate.size < needed) {
                val label = formatUnitLabel(cleanPrefix, candidate, padWidth)
                if (label !in existingSet) {
                    toCreate.add(label)
                }
                candidate++
            }
            return UnitSyncPlan(labelsToCreate = toCreate)
        }

        private fun buildInitialConditionSequence(asset: Asset, total: Int): List<String> {
            val result = ArrayList<String>(total)
            repeat(asset.goodCount.coerceAtLeast(0).coerceAtMost(total - result.size)) {
                result.add(AssetCondition.GOOD.code)
            }
            repeat(asset.minorDamageCount.coerceAtLeast(0).coerceAtMost(total - result.size)) {
                result.add(AssetCondition.MINOR_DAMAGE.code)
            }
            repeat(asset.heavyDamageCount.coerceAtLeast(0).coerceAtMost(total - result.size)) {
                result.add(AssetCondition.HEAVY_DAMAGE.code)
            }
            repeat(asset.lostCount.coerceAtLeast(0).coerceAtMost(total - result.size)) {
                result.add(AssetCondition.LOST.code)
            }
            while (result.size < total) {
                result.add(AssetCondition.GOOD.code)
            }
            return result
        }
    }
}
