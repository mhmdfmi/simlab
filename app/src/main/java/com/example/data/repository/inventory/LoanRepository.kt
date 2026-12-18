package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.booking.BorrowerType
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.LoanStatus
import com.example.domain.inventory.AssetStockPolicy
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

data class LoanReturnAssetAssessment(
    val assetId: String,
    val goodQty: Int,
    val minorDamageQty: Int = 0,
    val heavyDamageQty: Int = 0,
    val lostQty: Int = 0,
    val damageNotes: String = "",
    val minorUnitLabels: List<String> = emptyList(),
    val heavyUnitLabels: List<String> = emptyList(),
    val lostUnitLabels: List<String> = emptyList()
)

class LoanRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val loansCollection = db.collection("equipment_loans")
    private val assetsCollection = db.collection("assets")
    private val reportsCollection = db.collection("damage_reports")
    private val labsCollection = db.collection("labs")
    private val workstationsCollection = db.collection("asset_workstations")

    private fun scopedLoansFlow(labIdFilter: String?, allowedLabIds: List<String>?): Flow<List<EquipmentLoan>> {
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
                collection = loansCollection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(EquipmentLoan::class.java) },
                logTag = "LoanRepo",
                orderByDescField = "createdAt",
                limitPerChunk = 500L
            ).map { list -> com.example.domain.shared.HistoryDeduplicator.deduplicateAndSortLoans(list) }
        }
        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            loansCollection
        } else {
            loansCollection.whereEqualTo("labId", labIdFilter)
        }
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(500L)
        return query.snapshots().map { snapshot ->
            com.example.domain.shared.HistoryDeduplicator.deduplicateAndSortLoans(snapshot.toObjects(EquipmentLoan::class.java))
        }.safeFirestoreList("LoanRepo")
    }

    fun observeActiveLoans(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<EquipmentLoan>> {
        return scopedLoansFlow(labIdFilter, allowedLabIds).map { list ->
            list.filter { it.status == LoanStatus.BORROWED.code || it.status == LoanStatus.OVERDUE.code || it.status == LoanStatus.PARTIALLY_RETURNED.code }
                .sortedByDescending { it.loanDate?.seconds ?: 0L }
        }
    }

    fun observeAllLoans(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<EquipmentLoan>> {
        return scopedLoansFlow(labIdFilter, allowedLabIds).map { list ->
            list.sortedByDescending { it.loanDate?.seconds ?: 0L }
        }
    }

    fun observeArchivedLoans(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<EquipmentLoan>> {
        return scopedLoansFlow(labIdFilter, allowedLabIds).map { list ->
            list.filter { it.status == LoanStatus.RETURNED.code }
                .sortedByDescending { it.returnedAt?.seconds ?: it.archivedAt?.seconds ?: 0L }
        }
    }

    suspend fun createLoan(loan: EquipmentLoan): Result<String> {
        return try {
            require(loan.items.isNotEmpty()) { "Daftar alat yang dipinjam tidak boleh kosong." }
            require(loan.borrowerName.isNotBlank()) { "Nama peminjam wajib diisi." }
            require(loan.items.all { it.quantity > 0 }) { "Jumlah alat yang dipinjam harus minimal 1." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Peminjaman alat")
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, loan.labId)

            val docRef = loansCollection.document()
            val qtyByAssetId = loan.items
                .filter { it.assetId.isNotBlank() }
                .groupBy { it.assetId }
                .mapValues { (_, list) -> list.sumOf { it.quantity } }

            db.runTransaction { tx ->
                // All reads MUST precede all writes in a Firestore transaction
                val loadedAssets = qtyByAssetId.keys.associateWith { assetId ->
                    val snap = tx.get(assetsCollection.document(assetId))
                    snap.toObject(Asset::class.java)
                        ?: throw IllegalStateException("Aset inventaris tidak ditemukan ($assetId).")
                }

                for ((assetId, requestedQty) in qtyByAssetId) {
                    val asset = loadedAssets[assetId]!!
                    if (asset.labId != loan.labId) {
                        throw IllegalStateException("Aset '${asset.name}' berada di ${asset.labId}, bukan di ${loan.labId}.")
                    }
                    if (asset.status == AssetStatus.DISPOSED.code) {
                        throw IllegalStateException("Aset '${asset.name}' berstatus Afkir/Nonaktif dan tidak dapat dipinjam.")
                    }
                    val usableUnits = AssetStockPolicy.usableUnits(asset)
                    if (usableUnits <= 0) {
                        throw IllegalStateException("Aset '${asset.name}' tidak memiliki unit siap pakai (rusak berat/hilang seluruhnya).")
                    }
                    val effectiveAvailable = AssetStockPolicy.effectiveAvailableStock(asset)
                    if (effectiveAvailable < requestedQty) {
                        throw IllegalStateException(
                            "Stok tersedia '${asset.name}' tidak mencukupi (tersedia siap pakai: $effectiveAvailable, diminta: $requestedQty)."
                        )
                    }
                }

                for ((assetId, requestedQty) in qtyByAssetId) {
                    val asset = loadedAssets[assetId]!!
                    val effectiveAvailable = AssetStockPolicy.effectiveAvailableStock(asset)
                    tx.update(
                        assetsCollection.document(assetId),
                        mapOf(
                            "availableStock" to (effectiveAvailable - requestedQty).coerceAtLeast(0),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val payload = mapOf(
                    "labId" to loan.labId,
                    "labName" to loan.labName,
                    "majorId" to loan.majorId.ifBlank { scopeMeta.majorId },
                    "majorCode" to loan.majorCode.ifBlank { scopeMeta.majorCode },
                    "borrowerType" to loan.borrowerType,
                    "borrowerName" to loan.borrowerName.trim(),
                    "borrowerClass" to loan.borrowerClass.trim(),
                    "loanDate" to (loan.loanDate ?: FieldValue.serverTimestamp()),
                    "dueDate" to loan.dueDate,
                    "status" to LoanStatus.BORROWED.code,
                    "items" to loan.items.map {
                        mapOf(
                            "assetId" to it.assetId,
                            "assetName" to it.assetName,
                            "quantity" to it.quantity,
                            "conditionOut" to it.conditionOut,
                            "conditionIn" to it.conditionIn
                        )
                    },
                    "notes" to loan.notes.trim(),
                    "isDummyData" to loan.isDummyData,
                    "createdBy" to loan.createdBy,
                    "createdByName" to loan.createdByName,
                    "approvedBy" to loan.approvedBy,
                    "approvedByName" to loan.approvedByName,
                    "proofPhotoBase64" to loan.proofPhotoBase64,
                    "proofPhotoCapturedAt" to loan.proofPhotoCapturedAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(docRef, payload)
                null
            }.await()

            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal mencatat peminjaman alat", e)
            Result.failure(e)
        }
    }

    suspend fun updateLoan(loan: EquipmentLoan): Result<Unit> {
        return try {
            require(loan.id.isNotBlank()) { "ID peminjaman tidak valid." }
            require(loan.items.isNotEmpty()) { "Daftar alat tidak boleh kosong." }
            require(loan.items.all { it.quantity > 0 }) { "Jumlah alat harus minimal 1." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Perubahan peminjaman alat")
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, loan.labId)

            val loanRef = loansCollection.document(loan.id)
            db.runTransaction { tx ->
                val existingSnap = tx.get(loanRef)
                val existing = existingSnap.toObject(EquipmentLoan::class.java)
                    ?: throw IllegalStateException("Data peminjaman tidak ditemukan.")

                val wasActive = existing.status != LoanStatus.RETURNED.code
                val willBeActive = loan.status != LoanStatus.RETURNED.code

                val oldMap = if (wasActive) {
                    existing.items.filter { it.assetId.isNotBlank() }
                        .groupBy { it.assetId }
                        .mapValues { (_, l) -> l.sumOf { it.quantity } }
                } else emptyMap()

                val newMap = if (willBeActive) {
                    loan.items.filter { it.assetId.isNotBlank() }
                        .groupBy { it.assetId }
                        .mapValues { (_, l) -> l.sumOf { it.quantity } }
                } else emptyMap()

                val allAssetIds = (oldMap.keys + newMap.keys).distinct()
                val loadedAssets = allAssetIds.associateWith { assetId ->
                    tx.get(assetsCollection.document(assetId)).toObject(Asset::class.java)
                }

                for (assetId in allAssetIds) {
                    val asset = loadedAssets[assetId] ?: continue
                    val oldQty = oldMap[assetId] ?: 0
                    val newQty = newMap[assetId] ?: 0
                    val delta = oldQty - newQty
                    val effectiveAvailable = AssetStockPolicy.effectiveAvailableStock(asset)
                    val maxAvail = AssetStockPolicy.maxAvailableStock(asset)
                    if (newQty > oldQty && maxAvail <= 0) {
                        throw IllegalStateException("Aset '${asset.name}' tidak memiliki unit siap pakai.")
                    }
                    val updatedAvail = (effectiveAvailable + delta).coerceAtMost(maxAvail)
                    if (updatedAvail < 0) {
                        throw IllegalStateException("Stok tersedia '${asset.name}' tidak mencukupi.")
                    }
                }

                for (assetId in allAssetIds) {
                    val asset = loadedAssets[assetId] ?: continue
                    val oldQty = oldMap[assetId] ?: 0
                    val newQty = newMap[assetId] ?: 0
                    if (oldQty != newQty) {
                        val delta = oldQty - newQty
                        val effectiveAvailable = AssetStockPolicy.effectiveAvailableStock(asset)
                        val maxAvail = AssetStockPolicy.maxAvailableStock(asset)
                        val updatedAvail = (effectiveAvailable + delta).coerceIn(0, maxAvail)
                        tx.update(
                            assetsCollection.document(assetId),
                            mapOf(
                                "availableStock" to updatedAvail,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                val loanUpdates = mutableMapOf<String, Any?>(
                    "labId" to loan.labId,
                    "labName" to loan.labName,
                    "majorId" to loan.majorId.ifBlank { scopeMeta.majorId },
                    "majorCode" to loan.majorCode.ifBlank { scopeMeta.majorCode },
                    "borrowerType" to loan.borrowerType,
                    "borrowerName" to loan.borrowerName.trim(),
                    "borrowerClass" to loan.borrowerClass.trim(),
                    "dueDate" to loan.dueDate,
                    "notes" to loan.notes.trim(),
                    "status" to loan.status,
                    "items" to loan.items.map {
                        mapOf(
                            "assetId" to it.assetId,
                            "assetName" to it.assetName,
                            "quantity" to it.quantity,
                            "conditionOut" to it.conditionOut,
                            "conditionIn" to it.conditionIn
                        )
                    },
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                // Pertahankan foto bukti peminjam selamanya kecuali record dihapus; perbarui hanya jika ada foto baru
                if (loan.proofPhotoBase64.isNotBlank()) {
                    loanUpdates["proofPhotoBase64"] = loan.proofPhotoBase64
                    if (loan.proofPhotoCapturedAt.isNotBlank()) {
                        loanUpdates["proofPhotoCapturedAt"] = loan.proofPhotoCapturedAt
                    }
                }
                tx.update(loanRef, loanUpdates)
                null
            }.await()

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal memperbarui peminjaman alat", e)
            Result.failure(e)
        }
    }

    suspend fun deleteLoan(loanId: String): Result<Unit> {
        return try {
            require(loanId.isNotBlank()) { "ID peminjaman tidak valid." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Penghapusan peminjaman alat")
            val loanRef = loansCollection.document(loanId)

            db.runTransaction { tx ->
                val snap = tx.get(loanRef)
                val existing = snap.toObject(EquipmentLoan::class.java)
                    ?: throw IllegalStateException("Data peminjaman tidak ditemukan.")

                if (existing.status != LoanStatus.RETURNED.code) {
                    throw IllegalStateException("Sesi peminjaman aktif tidak dapat dihapus sebelum alat dikembalikan terlebih dahulu.")
                }

                tx.delete(loanRef)
                null
            }.await()

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal menghapus peminjaman alat", e)
            Result.failure(e)
        }
    }

    suspend fun returnLoan(
        loanId: String,
        items: List<LoanItem> = emptyList(),
        assessments: List<LoanReturnAssetAssessment> = emptyList(),
        returnedByUid: String = "",
        returnedByName: String = ""
    ): Result<Unit> {
        return try {
            require(loanId.isNotBlank()) { "ID peminjaman tidak valid." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Pengembalian alat")
            val loanRef = loansCollection.document(loanId)
            val preLoan = loanRef.get().await().toObject(EquipmentLoan::class.java)
                ?: return Result.failure(IllegalStateException("Data peminjaman tidak ditemukan."))

            val activeStatuses = setOf(
                LoanStatus.BORROWED.code,
                LoanStatus.OVERDUE.code,
                LoanStatus.PARTIALLY_RETURNED.code
            )
            val otherActiveLoans = FirestoreQueryUtils.fetchActiveLoansForLab(
                db = db,
                labId = preLoan.labId,
                activeStatusCodes = activeStatuses,
                logTag = "LoanRepo"
            ).filter { it.id != loanId }
            val preAssetIds = preLoan.items.map { it.assetId }.filter { it.isNotBlank() }.distinct()
            val preWorkstationsByAssetId = if (preAssetIds.isNotEmpty() && assessments.any { it.minorDamageQty + it.heavyDamageQty + it.lostQty > 0 }) {
                preAssetIds.chunked(10).flatMap { chunk ->
                    val fallbackQuery = workstationsCollection.whereEqualTo("labId", preLoan.labId)
                    val primaryQuery = fallbackQuery.whereIn("assetId", chunk)
                    FirestoreQueryUtils.getWithIndexFallback(primaryQuery, fallbackQuery, "LoanRepo")
                        .toObjects(com.example.data.model.inventory.WorkstationUnit::class.java)
                        .filter { it.assetId in chunk && it.id.isNotBlank() }
                }.distinctBy { it.id }
                    .groupBy { it.assetId }
            } else {
                emptyMap()
            }
            val authUid = runCatching {
                com.google.firebase.auth.FirebaseAuth.getInstance(db.app).currentUser?.uid.orEmpty()
            }.getOrDefault("")
            val assessmentByAssetId = assessments.associateBy { it.assetId }

            db.runTransaction { tx ->
                val snap = tx.get(loanRef)
                val existing = snap.toObject(EquipmentLoan::class.java)
                    ?: throw IllegalStateException("Data peminjaman tidak ditemukan.")

                if (existing.status == LoanStatus.RETURNED.code) {
                    throw IllegalStateException("Peminjaman ini sudah berstatus dikembalikan.")
                }

                val authoritativeItems = existing.items.ifEmpty { items }
                val qtyByAssetId = authoritativeItems
                    .filter { it.assetId.isNotBlank() }
                    .groupBy { it.assetId }
                    .mapValues { (_, list) -> list.sumOf { it.quantity } }

                val loadedAssets = qtyByAssetId.keys.associateWith { assetId ->
                    tx.get(assetsCollection.document(assetId)).toObject(Asset::class.java)
                }
                val liveOtherActiveLoans = otherActiveLoans.mapNotNull { loan ->
                    if (loan.id.isBlank()) loan
                    else tx.get(loansCollection.document(loan.id)).toObject(EquipmentLoan::class.java)
                }.filter { it.id != loanId && it.status in activeStatuses }

                val liveWorkstationsByAssetId = qtyByAssetId.keys.associateWith { assetId ->
                    preWorkstationsByAssetId[assetId].orEmpty().mapNotNull { unit ->
                        val ref = workstationsCollection.document(unit.id)
                        tx.get(ref).toObject(com.example.data.model.inventory.WorkstationUnit::class.java)?.let { ref to it }
                    }
                }

                val conditionInByAssetId = mutableMapOf<String, String>()
                val effectiveReporterUid = returnedByUid.trim().ifBlank { authUid }.ifBlank { existing.createdBy }
                val effectiveReporterName = returnedByName.trim().ifBlank { existing.borrowerName }.ifBlank { "Petugas Lab" }

                for ((assetId, borrowedQty) in qtyByAssetId) {
                    val asset = loadedAssets[assetId] ?: continue
                    val assessment = assessmentByAssetId[assetId]
                    val goodQty = assessment?.goodQty ?: borrowedQty
                    val minorQty = assessment?.minorDamageQty ?: 0
                    val heavyQty = assessment?.heavyDamageQty ?: 0
                    val lostQty = assessment?.lostQty ?: 0

                    require(goodQty >= 0 && minorQty >= 0 && heavyQty >= 0 && lostQty >= 0) {
                        "Jumlah rincian kondisi pengembalian '${asset.name}' tidak boleh negatif."
                    }
                    require(goodQty + minorQty + heavyQty + lostQty == borrowedQty) {
                        "Total rincian kondisi pengembalian '${asset.name}' (${goodQty + minorQty + heavyQty + lostQty}) harus sama dengan jumlah dipinjam ($borrowedQty)."
                    }

                    val wsPairs = liveWorkstationsByAssetId[assetId].orEmpty()
                    val wsByLabel = wsPairs.associateBy { it.second.unitLabel.trim().uppercase() }
                    val minorLabels = assessment?.minorUnitLabels.orEmpty().map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
                    val heavyLabels = assessment?.heavyUnitLabels.orEmpty().map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
                    val lostLabels = assessment?.lostUnitLabels.orEmpty().map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()

                    val hasIssues = minorQty > 0 || heavyQty > 0 || lostQty > 0
                    val anyLabelsProvided = minorLabels.isNotEmpty() || heavyLabels.isNotEmpty() || lostLabels.isNotEmpty()
                    if (wsPairs.isNotEmpty() && hasIssues && anyLabelsProvided) {
                        require(minorLabels.size == minorQty) {
                            "Pilih tepat $minorQty unit workstation Rusak Ringan untuk '${asset.name}'."
                        }
                        require(heavyLabels.size == heavyQty) {
                            "Pilih tepat $heavyQty unit workstation Rusak Berat untuk '${asset.name}'."
                        }
                        require(lostLabels.size == lostQty) {
                            "Pilih tepat $lostQty unit workstation Hilang untuk '${asset.name}'."
                        }
                        val allChosen = minorLabels + heavyLabels + lostLabels
                        require(allChosen.size == allChosen.distinct().size) {
                            "Unit workstation yang sama tidak boleh dipilih di lebih dari satu kategori kondisi."
                        }
                    }

                    val resolvedMinorUnits = if (wsPairs.isNotEmpty() && minorLabels.isNotEmpty()) {
                        minorLabels.map { label ->
                            val pair = wsByLabel[label]
                                ?: throw IllegalStateException("Unit workstation '$label' tidak ditemukan pada '${asset.name}'.")
                            require(com.example.domain.inventory.AssetDamageSyncPolicy.isWorkstationUnitEligible(pair.second.unitCondition, com.example.data.model.inventory.AssetCondition.MINOR_DAMAGE)) {
                                "Unit $label tidak berstatus Baik untuk dilaporkan Rusak Ringan."
                            }
                            pair
                        }
                    } else emptyList()
                    val resolvedHeavyUnits = if (wsPairs.isNotEmpty() && heavyLabels.isNotEmpty()) {
                        heavyLabels.map { label ->
                            val pair = wsByLabel[label]
                                ?: throw IllegalStateException("Unit workstation '$label' tidak ditemukan pada '${asset.name}'.")
                            require(com.example.domain.inventory.AssetDamageSyncPolicy.isWorkstationUnitEligible(pair.second.unitCondition, com.example.data.model.inventory.AssetCondition.HEAVY_DAMAGE)) {
                                "Unit $label tidak dapat dilaporkan Rusak Berat."
                            }
                            pair
                        }
                    } else emptyList()
                    val resolvedLostUnits = if (wsPairs.isNotEmpty() && lostLabels.isNotEmpty()) {
                        lostLabels.map { label ->
                            val pair = wsByLabel[label]
                                ?: throw IllegalStateException("Unit workstation '$label' tidak ditemukan pada '${asset.name}'.")
                            require(com.example.domain.inventory.AssetDamageSyncPolicy.isWorkstationUnitEligible(pair.second.unitCondition, com.example.data.model.inventory.AssetCondition.LOST)) {
                                "Unit $label tidak dapat dilaporkan Hilang."
                            }
                            pair
                        }
                    } else emptyList()

                    val otherLoanedQty = asset.activeLoanedQuantity(liveOtherActiveLoans)
                    val returnSync = com.example.domain.inventory.AssetDamageSyncPolicy.applyLoanReturnBreakdown(
                        asset = asset,
                        goodReturned = goodQty,
                        minorReturned = minorQty,
                        heavyReturned = heavyQty,
                        lostReturned = lostQty,
                        otherLoanedQuantity = otherLoanedQty
                    )
                    val normalized = returnSync.normalizedAsset

                    tx.update(
                        assetsCollection.document(assetId),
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

                    fun applyWorkstationUpdates(
                        units: List<Pair<DocumentReference, com.example.data.model.inventory.WorkstationUnit>>,
                        cond: com.example.data.model.inventory.AssetCondition
                    ) {
                        units.forEach { (wsRef, _) ->
                            tx.update(
                                wsRef,
                                mapOf(
                                    "condition" to cond.code,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    applyWorkstationUpdates(resolvedMinorUnits, com.example.data.model.inventory.AssetCondition.MINOR_DAMAGE)
                    applyWorkstationUpdates(resolvedHeavyUnits, com.example.data.model.inventory.AssetCondition.HEAVY_DAMAGE)
                    applyWorkstationUpdates(resolvedLostUnits, com.example.data.model.inventory.AssetCondition.LOST)

                    conditionInByAssetId[assetId] = when {
                        minorQty == 0 && heavyQty == 0 && lostQty == 0 -> com.example.data.model.inventory.AssetCondition.GOOD.code
                        goodQty == 0 && heavyQty == 0 && lostQty == 0 -> com.example.data.model.inventory.AssetCondition.MINOR_DAMAGE.code
                        goodQty == 0 && minorQty == 0 && lostQty == 0 -> com.example.data.model.inventory.AssetCondition.HEAVY_DAMAGE.code
                        goodQty == 0 && minorQty == 0 && heavyQty == 0 -> com.example.data.model.inventory.AssetCondition.LOST.code
                        else -> "MIXED (G:$goodQty, M:$minorQty, H:$heavyQty, L:$lostQty)"
                    }

                    val noteSuffix = assessment?.damageNotes?.trim().orEmpty()
                        .takeIf { it.isNotBlank() }
                        ?.let { " Catatan: $it" }
                        .orEmpty()

                    fun enqueueAutoReport(
                        cond: com.example.data.model.inventory.AssetCondition,
                        qty: Int,
                        severity: com.example.data.model.inventory.DamageSeverity,
                        affectedUnits: List<Pair<DocumentReference, com.example.data.model.inventory.WorkstationUnit>>,
                        priorMinorDeducted: Int
                    ) {
                        if (qty <= 0) return
                        val reportRef = reportsCollection.document()
                        val unitSuffix = if (affectedUnits.isNotEmpty()) {
                            " [Unit: ${affectedUnits.joinToString(", ") { it.second.unitLabel }}]"
                        } else ""
                        val desc = "Temuan pengembalian peminjaman oleh ${existing.borrowerName}: $qty unit ${cond.displayName}$unitSuffix.$noteSuffix"
                        tx.set(
                            reportRef,
                            mapOf(
                                "labId" to existing.labId,
                                "labName" to existing.labName,
                                "majorId" to existing.majorId.ifBlank { asset.majorId },
                                "majorCode" to existing.majorCode.ifBlank { asset.majorCode },
                                "assetId" to asset.id,
                                "assetName" to asset.name,
                                "reporterName" to effectiveReporterName,
                                "description" to desc.trim(),
                                "severity" to severity.code,
                                "status" to com.example.data.model.inventory.DamageReportStatus.PENDING.code,
                                "reportedBy" to effectiveReporterUid,
                                "actionTaken" to "",
                                "reportedCondition" to cond.code,
                                "affectedQuantity" to qty,
                                "targetUnitLabels" to affectedUnits.map { it.second.unitLabel.trim().uppercase() },
                                "priorUnitConditions" to affectedUnits.associate { it.second.unitLabel.trim().uppercase() to it.second.unitCondition.code },
                                "priorMinorDeducted" to priorMinorDeducted,
                                "stockSyncState" to com.example.data.model.inventory.DamageReport.SYNC_APPLIED,
                                "sourceLoanId" to loanId,
                                "isDummyData" to existing.isDummyData,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }

                    enqueueAutoReport(
                        com.example.data.model.inventory.AssetCondition.MINOR_DAMAGE,
                        minorQty,
                        com.example.data.model.inventory.DamageSeverity.LOW,
                        resolvedMinorUnits,
                        priorMinorDeducted = 0
                    )
                    enqueueAutoReport(
                        com.example.data.model.inventory.AssetCondition.HEAVY_DAMAGE,
                        heavyQty,
                        com.example.data.model.inventory.DamageSeverity.HIGH,
                        resolvedHeavyUnits,
                        priorMinorDeducted = returnSync.heavyDeductedFromMinor
                    )
                    enqueueAutoReport(
                        com.example.data.model.inventory.AssetCondition.LOST,
                        lostQty,
                        com.example.data.model.inventory.DamageSeverity.CRITICAL,
                        resolvedLostUnits,
                        priorMinorDeducted = returnSync.lostDeductedFromMinor
                    )
                }

                val updatedItems = authoritativeItems.map { item ->
                    val condIn = if (item.assetId.isNotBlank()) {
                        conditionInByAssetId[item.assetId] ?: com.example.data.model.inventory.AssetCondition.GOOD.code
                    } else {
                        com.example.data.model.inventory.AssetCondition.GOOD.code
                    }
                    mapOf(
                        "assetId" to item.assetId,
                        "assetName" to item.assetName,
                        "quantity" to item.quantity,
                        "conditionOut" to item.conditionOut,
                        "conditionIn" to condIn
                    )
                }

                tx.update(
                    loanRef,
                    mapOf(
                        "status" to LoanStatus.RETURNED.code,
                        "items" to updatedItems,
                        "returnedAt" to FieldValue.serverTimestamp(),
                        "archivedAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()

            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal memproses pengembalian alat", e)
            Result.failure(e)
        }
    }

    suspend fun clearDummyData(): Result<Int> {
        return try {
            val refs = mutableSetOf<DocumentReference>()
            val snap1 = try {
                loansCollection.whereEqualTo("isDummyData", true).get(Source.SERVER).await()
            } catch (_: Exception) {
                loansCollection.whereEqualTo("isDummyData", true).get().await()
            }
            snap1.documents.forEach { refs.add(it.reference) }
            val snap2 = try {
                loansCollection.whereEqualTo("createdBy", "system-seed").get(Source.SERVER).await()
            } catch (_: Exception) {
                loansCollection.whereEqualTo("createdBy", "system-seed").get().await()
            }
            snap2.documents.forEach { refs.add(it.reference) }

            val list = refs.toList()
            for (chunk in list.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            Result.success(list.size)
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal membersihkan data dummy loan", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialLoansIfEmpty() {
        try {
            val snapshot = try {
                loansCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }
            if (snapshot.isEmpty) {
                val cal = Calendar.getInstance()
                val loanDate = Timestamp(cal.time)
                cal.add(Calendar.DAY_OF_YEAR, 3)
                val dueDate = Timestamp(cal.time)

                val sampleLoan = EquipmentLoan(
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    borrowerType = BorrowerType.STUDENT.code,
                    borrowerName = "Muhammad Rizky",
                    borrowerClass = "XII TKJ 2",
                    loanDate = loanDate,
                    dueDate = dueDate,
                    status = LoanStatus.BORROWED.code,
                    items = listOf(
                        LoanItem(assetName = "Crimping Tool RJ45", quantity = 2, conditionOut = "GOOD"),
                        LoanItem(assetName = "LAN Network Cable Tester", quantity = 1, conditionOut = "GOOD")
                    ),
                    notes = "Praktikum mandiri instalasi kabel jaringan sekolah",
                    isDummyData = true,
                    createdByName = "Staf Lab",
                    approvedByName = "Staf Lab"
                )

                val ref = loansCollection.document()
                val payload = mapOf(
                    "labId" to sampleLoan.labId,
                    "labName" to sampleLoan.labName,
                    "borrowerType" to sampleLoan.borrowerType,
                    "borrowerName" to sampleLoan.borrowerName,
                    "borrowerClass" to sampleLoan.borrowerClass,
                    "loanDate" to sampleLoan.loanDate,
                    "dueDate" to sampleLoan.dueDate,
                    "status" to sampleLoan.status,
                    "items" to sampleLoan.items.map {
                        mapOf(
                            "assetId" to it.assetId,
                            "assetName" to it.assetName,
                            "quantity" to it.quantity,
                            "conditionOut" to it.conditionOut,
                            "conditionIn" to it.conditionIn
                        )
                    },
                    "notes" to sampleLoan.notes,
                    "isDummyData" to true,
                    "createdBy" to "system-seed",
                    "createdByName" to sampleLoan.createdByName,
                    "approvedBy" to "system-seed",
                    "approvedByName" to sampleLoan.approvedByName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
                Log.d("LoanRepo", "Seeding awal peminjaman alat berhasil.")
            }
        } catch (e: Exception) {
            Log.e("LoanRepo", "Gagal seeding pinjam alat", e)
        }
    }

    suspend fun getLoansForReport(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): List<EquipmentLoan> {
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
                loansCollection.get().await().toObjects(EquipmentLoan::class.java)
            } else {
                val acc = mutableListOf<EquipmentLoan>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += loansCollection.whereIn("labId", chunk).get().await().toObjects(EquipmentLoan::class.java)
                }
                acc
            }
            com.example.domain.shared.HistoryDeduplicator.deduplicateAndSortLoans(raw)
                .filter { !it.isDummyData }
        } catch (e: Exception) {
            Log.w("LoanRepo", "Gagal mengambil data peminjaman alat untuk laporan: ${e.message}")
            emptyList()
        }
    }
}
