package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.inventory.OpnameItemCheckStatus
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.inventory.StockOpnameItem
import com.example.data.model.inventory.StockOpnameSession
import com.example.domain.inventory.AssetStockPolicy
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

data class FinalizeOpnameSummary(
    val sessionId: String,
    val totalAssetsSynced: Int,
    val adjustedAssetsCount: Int,
    val skippedMissingAssets: Int
)

class StockOpnameRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val sessionsCollection = db.collection("stock_opname_sessions")
    private val assetsCollection = db.collection("assets")
    private val loansCollection = db.collection("equipment_loans")
    private val auditCollection = db.collection("audit_logs")

    fun observeSessions(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null,
        limit: Long = DEFAULT_SESSIONS_LIMIT
    ): Flow<List<StockOpnameSession>> {
        val safeLimit = limit.coerceAtLeast(1L)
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
                collection = sessionsCollection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(StockOpnameSession::class.java) },
                logTag = "StockOpnameRepo",
                orderByDescField = "createdAt",
                limitPerChunk = safeLimit
            ).map { list ->
                list.distinctBy { it.id }
                    .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    .take(safeLimit.toInt())
            }
        }

        val query: Query = (
            if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
                sessionsCollection
            } else {
                sessionsCollection.whereEqualTo("labId", labIdFilter)
            }
            )
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(safeLimit)

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(StockOpnameSession::class.java)
                .distinctBy { it.id }
                .sortedByDescending { it.createdAt?.seconds ?: 0L }
        }.safeFirestoreList("StockOpnameRepo")
    }

    fun observeSessionItems(
        sessionId: String,
        limit: Long = DEFAULT_ITEMS_LIMIT
    ): Flow<List<StockOpnameItem>> {
        if (sessionId.isBlank()) return flowOf(emptyList())
        return sessionsCollection.document(sessionId)
            .collection("items")
            .limit(limit.coerceAtLeast(1L))
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(StockOpnameItem::class.java)
                    .distinctBy { it.id }
                    .sortedBy { it.assetCode.ifBlank { it.assetName } }
            }
            .safeFirestoreList("StockOpnameItemsRepo")
    }

    suspend fun createSession(
        lab: Lab,
        title: String,
        periodLabel: String,
        notes: String,
        actorUid: String,
        actorName: String
    ): Result<String> {
        return try {
            require(lab.code.isNotBlank()) { "Ruang Lab wajib dipilih." }
            require(title.trim().isNotBlank()) { "Judul sesi opname wajib diisi." }
            require(actorUid.isNotBlank()) { "Identitas petugas tidak valid." }

            val labAssets = assetsCollection
                .whereEqualTo("labId", lab.code)
                .get()
                .await()
                .toObjects(Asset::class.java)
                .distinctBy { it.id }
                .sortedBy { it.code.ifBlank { it.name } }

            if (labAssets.isEmpty()) {
                return Result.failure(
                    IllegalStateException("Ruang Lab ${lab.code} belum memiliki data inventaris untuk dilakukan stock opname.")
                )
            }

            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, lab.code)
            val sessionRef = sessionsCollection.document()
            val sessionId = sessionRef.id

            val sessionPayload = mapOf(
                "labId" to lab.code,
                "labName" to lab.name.ifBlank { "Lab ${lab.code}" },
                "majorId" to lab.effectiveMajorId().ifBlank { scopeMeta.majorId },
                "majorCode" to lab.effectiveMajorCode().ifBlank { scopeMeta.majorCode },
                "title" to title.trim(),
                "periodLabel" to periodLabel.trim(),
                "status" to OpnameSessionStatus.DRAFT.code,
                "notes" to notes.trim(),
                "createdBy" to actorUid,
                "createdByName" to actorName.trim().ifBlank { "Petugas Lab" },
                "finalizedBy" to "",
                "finalizedByName" to "",
                "totalItems" to labAssets.size,
                "checkedItems" to 0,
                "discrepancyItems" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            // Batch create session + items (chunks to stay under 500 writes limit)
            val firstChunk = labAssets.take(400)
            val batch = db.batch()
            batch.set(sessionRef, sessionPayload)
            firstChunk.forEach { asset ->
                val item = StockOpnameItem.fromAsset(sessionId, asset)
                val itemRef = sessionRef.collection("items").document(asset.id)
                batch.set(itemRef, buildItemPayload(item))
            }
            batch.commit().await()

            if (labAssets.size > 400) {
                for (extraChunk in labAssets.drop(400).chunked(400)) {
                    val extraBatch = db.batch()
                    extraChunk.forEach { asset ->
                        val item = StockOpnameItem.fromAsset(sessionId, asset)
                        extraBatch.set(sessionRef.collection("items").document(asset.id), buildItemPayload(item))
                    }
                    extraBatch.commit().await()
                }
            }

            Result.success(sessionId)
        } catch (e: Exception) {
            Log.e("StockOpnameRepo", "Gagal membuat sesi opname", e)
            Result.failure(e)
        }
    }

    suspend fun updateItemCheck(
        sessionId: String,
        item: StockOpnameItem,
        actorUid: String,
        actorName: String
    ): Result<Unit> {
        return try {
            require(sessionId.isNotBlank()) { "ID sesi opname tidak valid." }
            require(item.assetId.isNotBlank()) { "ID aset item opname tidak valid." }
            require(
                item.physicalGoodCount >= 0 &&
                    item.physicalMinorCount >= 0 &&
                    item.physicalHeavyCount >= 0 &&
                    item.physicalLostCount >= 0
            ) { "Jumlah fisik tidak boleh negatif." }

            val sessionRef = sessionsCollection.document(sessionId)
            val itemRef = sessionRef.collection("items").document(item.assetId)

            val hasDiff = item.hasAnyBreakdownDifference
            val nextStatus = if (hasDiff) {
                OpnameItemCheckStatus.ADJUSTED.code
            } else {
                OpnameItemCheckStatus.MATCH.code
            }

            db.runTransaction { tx ->
                val session = tx.get(sessionRef).toObject(StockOpnameSession::class.java)
                    ?: throw IllegalStateException("Sesi opname tidak ditemukan.")
                if (session.sessionStatus != OpnameSessionStatus.DRAFT) {
                    throw IllegalStateException("Sesi opname sudah difinalisasi dan bersifat permanen.")
                }
                val oldItem = tx.get(itemRef).toObject(StockOpnameItem::class.java)
                    ?: throw IllegalStateException("Item aset opname tidak ditemukan.")

                val wasChecked = oldItem.itemStatus != OpnameItemCheckStatus.PENDING
                val wasAdjusted = oldItem.itemStatus == OpnameItemCheckStatus.ADJUSTED
                val isAdjusted = hasDiff

                val nextChecked = (session.checkedItems + if (!wasChecked) 1 else 0)
                    .coerceIn(0, session.totalItems.coerceAtLeast(1))
                val discDelta = when {
                    isAdjusted && !wasAdjusted -> 1
                    !isAdjusted && wasAdjusted -> -1
                    else -> 0
                }
                val nextDiscrepancy = (session.discrepancyItems + discDelta)
                    .coerceIn(0, session.totalItems.coerceAtLeast(1))

                tx.update(
                    itemRef,
                    mapOf(
                        "physicalGoodCount" to item.physicalGoodCount,
                        "physicalMinorCount" to item.physicalMinorCount,
                        "physicalHeavyCount" to item.physicalHeavyCount,
                        "physicalLostCount" to item.physicalLostCount,
                        "checkStatus" to nextStatus,
                        "scannedViaQr" to (oldItem.scannedViaQr || item.scannedViaQr),
                        "notes" to item.notes.trim(),
                        "checkedByUid" to actorUid,
                        "checkedByName" to actorName.trim().ifBlank { "Petugas Lab" },
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    sessionRef,
                    mapOf(
                        "checkedItems" to nextChecked,
                        "discrepancyItems" to nextDiscrepancy,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("StockOpnameRepo", "Gagal memperbarui cek fisik opname", e)
            Result.failure(e)
        }
    }

    suspend fun finalizeSession(
        sessionId: String,
        actorUid: String,
        actorName: String,
        actorRole: String
    ): Result<FinalizeOpnameSummary> {
        return try {
            require(sessionId.isNotBlank()) { "ID sesi opname tidak valid." }
            val sessionRef = sessionsCollection.document(sessionId)
            val preSession = sessionRef.get().await().toObject(StockOpnameSession::class.java)
                ?: return Result.failure(IllegalStateException("Sesi stock opname tidak ditemukan."))
            if (preSession.sessionStatus != OpnameSessionStatus.DRAFT) {
                return Result.failure(IllegalStateException("Sesi opname ini sudah difinalisasi sebelumnya."))
            }

            val itemsSnap = sessionRef.collection("items").get().await()
            val items = itemsSnap.toObjects(StockOpnameItem::class.java).distinctBy { it.id }

            val activeStatuses = setOf(
                LoanStatus.BORROWED.code,
                LoanStatus.OVERDUE.code,
                LoanStatus.PARTIALLY_RETURNED.code
            )
            val activeLoans = loansCollection.whereEqualTo("labId", preSession.labId).get().await()
                .toObjects(EquipmentLoan::class.java)
                .filter { it.status in activeStatuses }

            var syncedCount = 0
            var adjustedCount = 0
            var skippedCount = 0

            db.runTransaction { tx ->
                // All reads MUST precede all writes in Firestore transactions
                val liveSession = tx.get(sessionRef).toObject(StockOpnameSession::class.java)
                    ?: throw IllegalStateException("Sesi opname tidak ditemukan.")
                if (liveSession.sessionStatus != OpnameSessionStatus.DRAFT) {
                    throw IllegalStateException("Sesi opname sudah difinalisasi oleh petugas lain.")
                }

                val loadedAssets = items.associate { item ->
                    val assetRef = assetsCollection.document(item.assetId)
                    item.assetId to tx.get(assetRef).toObject(Asset::class.java)
                }

                var totalDiscrepancy = 0
                var localSynced = 0
                var localAdjusted = 0
                var localSkipped = 0

                items.forEach { item ->
                    val itemRef = sessionRef.collection("items").document(item.assetId)
                    val asset = loadedAssets[item.assetId]
                    if (asset == null) {
                        localSkipped++
                        if (item.itemStatus == OpnameItemCheckStatus.PENDING) {
                            tx.update(
                                itemRef,
                                mapOf(
                                    "checkStatus" to OpnameItemCheckStatus.MATCH.code,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                        return@forEach
                    }

                    val loanedQty = asset.activeLoanedQuantity(activeLoans)
                    val candidate = asset.copy(
                        goodCount = item.physicalGoodCount.coerceAtLeast(0),
                        minorDamageCount = item.physicalMinorCount.coerceAtLeast(0),
                        heavyDamageCount = item.physicalHeavyCount.coerceAtLeast(0),
                        lostCount = item.physicalLostCount.coerceAtLeast(0),
                        totalStock = item.physicalTotalStock
                    )
                    val usable = AssetStockPolicy.usableUnits(candidate)
                    if (usable < loanedQty) {
                        throw IllegalStateException(
                            "Aset '${asset.name}' sedang dipinjam $loanedQty unit, melebihi stok siap pakai fisik ($usable unit)."
                        )
                    }
                    val desiredAvail = (usable - loanedQty).coerceIn(0, usable)
                    val normalized = AssetStockPolicy.normalizeForSave(
                        asset = candidate.copy(availableStock = desiredAvail),
                        loanedQuantity = loanedQty
                    )

                    tx.update(
                        assetsCollection.document(asset.id),
                        mapOf(
                            "condition" to normalized.summaryCondition,
                            "status" to normalized.resolvedStatus,
                            "totalStock" to normalized.totalStock,
                            "availableStock" to normalized.availableStock,
                            "goodCount" to normalized.goodCount,
                            "minorDamageCount" to normalized.minorDamageCount,
                            "heavyDamageCount" to normalized.heavyDamageCount,
                            "lostCount" to normalized.lostCount,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    localSynced++

                    val hasDiff = item.hasAnyBreakdownDifference
                    if (hasDiff) {
                        totalDiscrepancy++
                        localAdjusted++
                    }
                    val finalItemStatus = if (hasDiff) {
                        OpnameItemCheckStatus.ADJUSTED.code
                    } else {
                        OpnameItemCheckStatus.MATCH.code
                    }
                    if (item.checkStatus != finalItemStatus) {
                        tx.update(
                            itemRef,
                            mapOf(
                                "checkStatus" to finalItemStatus,
                                "checkedByUid" to item.checkedByUid.ifBlank { actorUid },
                                "checkedByName" to item.checkedByName.ifBlank { actorName },
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.update(
                    sessionRef,
                    mapOf(
                        "status" to OpnameSessionStatus.FINALIZED.code,
                        "totalItems" to items.size,
                        "checkedItems" to items.size,
                        "discrepancyItems" to totalDiscrepancy,
                        "finalizedBy" to actorUid,
                        "finalizedByName" to actorName.trim().ifBlank { "Petugas Lab" },
                        "finalizedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = auditCollection.document()
                tx.set(
                    auditRef,
                    mapOf(
                        "actorId" to actorUid,
                        "actorName" to actorName,
                        "actorRole" to actorRole,
                        "action" to "FINALIZE_OPNAME",
                        "entityType" to "STOCK_OPNAME",
                        "entityId" to sessionId,
                        "labId" to liveSession.labId,
                        "majorId" to liveSession.majorId,
                        "majorCode" to liveSession.majorCode,
                        "details" to "Finalisasi opname '${liveSession.title}' (${liveSession.labId}): $localSynced aset disinkronkan, $localAdjusted penyesuaian.",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                syncedCount = localSynced
                adjustedCount = localAdjusted
                skippedCount = localSkipped
                null
            }.await()

            Result.success(
                FinalizeOpnameSummary(
                    sessionId = sessionId,
                    totalAssetsSynced = syncedCount,
                    adjustedAssetsCount = adjustedCount,
                    skippedMissingAssets = skippedCount
                )
            )
        } catch (e: Exception) {
            Log.e("StockOpnameRepo", "Gagal memfinalisasi stock opname", e)
            Result.failure(e)
        }
    }

    suspend fun deleteDraftSession(sessionId: String): Result<Unit> {
        return try {
            require(sessionId.isNotBlank()) { "ID sesi tidak valid." }
            val sessionRef = sessionsCollection.document(sessionId)
            val session = sessionRef.get().await().toObject(StockOpnameSession::class.java)
                ?: return Result.failure(IllegalStateException("Sesi opname tidak ditemukan."))
            if (session.sessionStatus != OpnameSessionStatus.DRAFT) {
                return Result.failure(IllegalStateException("Sesi opname yang sudah difinalisasi tidak dapat dihapus."))
            }

            val itemDocs = sessionRef.collection("items").get().await().documents
            for (chunk in itemDocs.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            sessionRef.delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("StockOpnameRepo", "Gagal menghapus draft opname", e)
            Result.failure(e)
        }
    }

    private fun buildItemPayload(item: StockOpnameItem): Map<String, Any?> = mapOf(
        "sessionId" to item.sessionId,
        "assetId" to item.assetId,
        "assetCode" to item.assetCode,
        "assetName" to item.assetName,
        "categoryName" to item.categoryName,
        "labId" to item.labId,
        "systemTotalStock" to item.systemTotalStock,
        "systemGoodCount" to item.systemGoodCount,
        "systemMinorCount" to item.systemMinorCount,
        "systemHeavyCount" to item.systemHeavyCount,
        "systemLostCount" to item.systemLostCount,
        "physicalGoodCount" to item.physicalGoodCount,
        "physicalMinorCount" to item.physicalMinorCount,
        "physicalHeavyCount" to item.physicalHeavyCount,
        "physicalLostCount" to item.physicalLostCount,
        "checkStatus" to item.checkStatus,
        "scannedViaQr" to item.scannedViaQr,
        "notes" to item.notes,
        "checkedByUid" to item.checkedByUid,
        "checkedByName" to item.checkedByName,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    suspend fun getOpnameDataForReport(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): Pair<List<StockOpnameSession>, Map<String, List<StockOpnameItem>>> {
        return try {
            val cleanFilter = labIdFilter?.trim().orEmpty()
            val targetLabs: List<String>? = if (allowedLabIds != null) {
                val cleanAllowed = allowedLabIds.map { it.trim().uppercase() }.filter { it.isNotBlank() && it != "ALL" }.distinct()
                if (cleanAllowed.isEmpty()) return emptyList<StockOpnameSession>() to emptyMap()
                if (cleanFilter.isNotBlank() && !cleanFilter.equals("ALL", ignoreCase = true)) {
                    val match = cleanAllowed.firstOrNull { it.equals(cleanFilter, ignoreCase = true) } ?: return emptyList<StockOpnameSession>() to emptyMap()
                    listOf(match)
                } else {
                    cleanAllowed
                }
            } else if (cleanFilter.isNotBlank() && !cleanFilter.equals("ALL", ignoreCase = true)) {
                listOf(cleanFilter)
            } else {
                null
            }

            val rawSessions = if (targetLabs == null) {
                sessionsCollection.get().await().toObjects(StockOpnameSession::class.java)
            } else {
                val acc = mutableListOf<StockOpnameSession>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += sessionsCollection.whereIn("labId", chunk).get().await().toObjects(StockOpnameSession::class.java)
                }
                acc
            }
            val sessions = rawSessions.distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }

            val itemsMap = linkedMapOf<String, List<StockOpnameItem>>()
            sessions.forEach { session ->
                if (session.id.isNotBlank()) {
                    val items = sessionsCollection.document(session.id)
                        .collection("items")
                        .get()
                        .await()
                        .toObjects(StockOpnameItem::class.java)
                        .distinctBy { it.id }
                        .sortedBy { it.assetCode.ifBlank { it.assetName } }
                    itemsMap[session.id] = items
                }
            }
            sessions to itemsMap
        } catch (e: Exception) {
            Log.w("StockOpnameRepo", "Gagal mengambil data opname untuk laporan: ${e.message}")
            emptyList<StockOpnameSession>() to emptyMap()
        }
    }

    companion object {
        const val DEFAULT_SESSIONS_LIMIT = 200L
        const val DEFAULT_ITEMS_LIMIT = 500L
    }
}
