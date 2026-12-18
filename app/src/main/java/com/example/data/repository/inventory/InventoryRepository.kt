package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.domain.inventory.AssetStockPolicy
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

class InventoryRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    companion object {
        val SEED_ASSET_CODES = listOf(
            "AST-TKJ1-001", "AST-TKJ1-002", "AST-TKJ1-003",
            "AST-TKJ2-001", "AST-TKJ2-002", "AST-TKJ3-001",
            "AST-TIK-001", "AST-SRV-001"
        )

        fun computeNextAssetCode(
            labId: String,
            existingCodes: Iterable<String>,
            prefix: String = "AST"
        ): String = InventoryCodeHelper.computeNextAssetCode(labId, existingCodes, prefix)
    }

    private val assetsCollection = db.collection("assets")
    private val labsCollection = db.collection("labs")
    private val loansCollection = db.collection("equipment_loans")
    private val reportsCollection = db.collection("damage_reports")
    private val workstationsCollection = db.collection("asset_workstations")

    fun observeAssets(labIdFilter: String? = null, allowedLabIds: List<String>? = null): Flow<List<Asset>> {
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
                collection = assetsCollection,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(Asset::class.java) },
                logTag = "InventoryRepo"
            ).map { list ->
                com.example.domain.shared.HistoryDeduplicator.deduplicateAndSortAssets(list)
            }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            assetsCollection
        } else {
            assetsCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(Asset::class.java).distinctBy { it.id }.sortedBy { it.name }
        }.safeFirestoreList("InventoryRepo")
    }

    suspend fun getAssetsForReport(labId: String): List<Asset> {
        val cleanLab = labId.trim()
        if (cleanLab.isBlank()) return emptyList()
        return getAssetsForReport(labIdFilter = cleanLab, allowedLabIds = null)
    }

    suspend fun getAssetsForReport(
        labIdFilter: String?,
        allowedLabIds: List<String>?
    ): List<Asset> {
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
                assetsCollection.get().await().toObjects(Asset::class.java)
            } else {
                val acc = mutableListOf<Asset>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += assetsCollection.whereIn("labId", chunk).get().await().toObjects(Asset::class.java)
                }
                acc
            }
            raw.distinctBy { it.id }
        } catch (e: Exception) {
            Log.w("InventoryRepo", "Gagal mengambil aset laporan: ${e.message}")
            emptyList()
        }
    }

    suspend fun getNextAssetCode(labId: String, prefix: String = "AST"): String {
        val cleanLab = labId.trim().uppercase().ifBlank { "LAB" }
        val cleanPfx = InventoryCodeHelper.cleanPrefix(prefix)
        return try {
            val snapshot = try {
                assetsCollection.whereEqualTo("labId", cleanLab).get(Source.SERVER).await()
            } catch (_: Exception) {
                assetsCollection.whereEqualTo("labId", cleanLab).get().await()
            }
            val codes = snapshot.documents.mapNotNull { it.getString("code") }
            InventoryCodeHelper.computeNextAssetCode(cleanLab, codes, cleanPfx)
        } catch (e: Exception) {
            Log.w("InventoryRepo", "Gagal membaca kode aset lab $cleanLab: ${e.message}")
            "$cleanPfx-$cleanLab-001"
        }
    }

    private suspend fun getActiveLoansForAsset(assetId: String, assetName: String = "", assetLabId: String = ""): List<EquipmentLoan> {
        val activeStatuses = setOf(
            LoanStatus.BORROWED.code,
            LoanStatus.OVERDUE.code,
            LoanStatus.PARTIALLY_RETURNED.code
        )
        val loans = FirestoreQueryUtils.fetchActiveLoansForLab(
            db = db,
            labId = assetLabId,
            activeStatusCodes = activeStatuses,
            logTag = "InventoryRepo"
        )
        return loans.filter { loan ->
            loan.items.any { item ->
                if (item.assetId.isNotBlank()) {
                    item.assetId == assetId
                } else {
                    assetName.isNotBlank() &&
                        loan.labId == assetLabId &&
                        item.assetName.equals(assetName, ignoreCase = true)
                }
            }
        }
    }

    private fun countLoanedQuantity(loans: List<EquipmentLoan>, assetId: String, assetName: String): Int {
        return loans.sumOf { loan ->
            loan.items.filter { item ->
                if (item.assetId.isNotBlank()) item.assetId == assetId
                else assetName.isNotBlank() && item.assetName.equals(assetName, ignoreCase = true)
            }.sumOf { it.quantity }
        }
    }

    suspend fun addAsset(asset: Asset, actorName: String): Result<String> {
        return try {
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, asset.labId)
            val normalizedCode = asset.code.trim()
            val normalizedName = asset.name.trim()
            require(normalizedCode.isNotBlank()) { "Kode aset wajib diisi." }
            require(normalizedName.isNotBlank()) { "Nama aset wajib diisi." }
            val normalized = AssetStockPolicy.normalizeForSave(asset, loanedQuantity = 0)
            val preExistingDocs = try {
                assetsCollection.whereEqualTo("labId", asset.labId).get(Source.SERVER).await().documents
            } catch (_: Exception) {
                assetsCollection.whereEqualTo("labId", asset.labId).get().await().documents
            }
            val candidateIdentity = AssetStockPolicy.assetIdentityKey(normalizedName, asset.brand, asset.model)
            val docRef = assetsCollection.document()

            db.runTransaction { tx ->
                val verifiedExisting = preExistingDocs.mapNotNull { snap ->
                    val liveSnap = tx.get(snap.reference)
                    if (liveSnap.exists()) liveSnap else null
                }
                val existingWithCode = verifiedExisting.any {
                    it.getString("code").equals(normalizedCode, ignoreCase = true)
                }
                if (existingWithCode) {
                    throw IllegalStateException("Kode aset '$normalizedCode' sudah terdaftar di ${asset.labId}.")
                }
                val existingWithIdentity = verifiedExisting.any {
                    AssetStockPolicy.assetIdentityKey(
                        it.getString("name").orEmpty(),
                        it.getString("brand").orEmpty(),
                        it.getString("model").orEmpty()
                    ) == candidateIdentity
                }
                if (existingWithIdentity) {
                    throw IllegalStateException(
                        "Aset dengan nama, merek, dan model yang sama ('$normalizedName') sudah terdaftar di ${asset.labId}."
                    )
                }

                val payload = mapOf(
                    "labId" to asset.labId,
                    "majorId" to asset.majorId.ifBlank { scopeMeta.majorId },
                    "majorCode" to asset.majorCode.ifBlank { scopeMeta.majorCode },
                    "categoryId" to asset.categoryId,
                    "categoryName" to asset.categoryName.trim(),
                    "code" to normalizedCode,
                    "name" to normalizedName,
                    "brand" to asset.brand.trim(),
                    "model" to asset.model.trim(),
                    "condition" to normalized.summaryCondition,
                    "status" to normalized.resolvedStatus,
                    "totalStock" to normalized.totalStock,
                    "availableStock" to normalized.availableStock,
                    "goodCount" to normalized.goodCount,
                    "minorDamageCount" to normalized.minorDamageCount,
                    "heavyDamageCount" to normalized.heavyDamageCount,
                    "lostCount" to normalized.lostCount,
                    "notes" to asset.notes.trim(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.set(docRef, payload)
                null
            }.await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal menambah aset", e)
            Result.failure(e)
        }
    }

    suspend fun updateAsset(asset: Asset): Result<Unit> {
        return try {
            require(asset.id.isNotBlank()) { "Asset ID tidak boleh kosong" }
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, asset.labId)
            val normalizedCode = asset.code.trim()
            val normalizedName = asset.name.trim()
            require(normalizedCode.isNotBlank()) { "Kode aset wajib diisi." }
            require(normalizedName.isNotBlank()) { "Nama aset wajib diisi." }
            require(asset.totalStock >= 0) { "Total stok tidak boleh negatif." }

            val docRef = assetsCollection.document(asset.id)
            val preAsset = docRef.get().await().toObject(Asset::class.java)
                ?: return Result.failure(IllegalStateException("Data aset tidak ditemukan."))

            val preTargetLabDocs = assetsCollection.whereEqualTo("labId", asset.labId).get().await().documents
            val preActiveLoans = getActiveLoansForAsset(asset.id, preAsset.name, preAsset.labId)
            val linkedWorkstations = if (!asset.labId.equals(preAsset.labId, ignoreCase = true)) {
                workstationsCollection
                    .whereEqualTo("labId", preAsset.labId)
                    .whereEqualTo("assetId", asset.id)
                    .get()
                    .await()
                    .documents
            } else {
                emptyList()
            }
            val openReportStatuses = setOf(
                DamageReportStatus.PENDING.code,
                DamageReportStatus.VERIFIED.code,
                DamageReportStatus.IN_REPAIR.code
            )
            val unresolvedReportRefs = if (!asset.labId.equals(preAsset.labId, ignoreCase = true)) {
                FirestoreQueryUtils.fetchOpenDamageReportsForAsset(
                    db = db,
                    labId = preAsset.labId,
                    assetId = asset.id,
                    openStatusCodes = openReportStatuses,
                    logTag = "InventoryRepo"
                ).filter { it.id.isNotBlank() }
                    .map { reportsCollection.document(it.id) }
            } else {
                emptyList()
            }

            val candidateIdentity = AssetStockPolicy.assetIdentityKey(normalizedName, asset.brand, asset.model)
            var previousCode = preAsset.code
            var previousName = preAsset.name

            db.runTransaction { tx ->
                val latestSnap = tx.get(docRef)
                val currentAsset = latestSnap.toObject(Asset::class.java)
                    ?: throw IllegalStateException("Data aset tidak ditemukan.")
                previousCode = currentAsset.code
                previousName = currentAsset.name

                if (asset.updatedAt != null &&
                    currentAsset.updatedAt != null &&
                    asset.updatedAt != currentAsset.updatedAt
                ) {
                    throw IllegalStateException(
                        "Data aset telah diubah oleh transaksi lain (seperti peminjaman atau laporan kerusakan). Muat ulang lalu coba lagi."
                    )
                }

                val liveTargetLabDocs = preTargetLabDocs
                    .filter { it.id != asset.id }
                    .mapNotNull { snap -> tx.get(snap.reference).takeIf { it.exists() } }
                if (liveTargetLabDocs.any { it.getString("code").equals(normalizedCode, ignoreCase = true) }) {
                    throw IllegalStateException("Kode aset '$normalizedCode' sudah digunakan oleh aset lain di ${asset.labId}.")
                }
                if (liveTargetLabDocs.any {
                        AssetStockPolicy.assetIdentityKey(
                            it.getString("name").orEmpty(),
                            it.getString("brand").orEmpty(),
                            it.getString("model").orEmpty()
                        ) == candidateIdentity
                    }
                ) {
                    throw IllegalStateException(
                        "Aset dengan nama, merek, dan model yang sama ('$normalizedName') sudah terdaftar di ${asset.labId}."
                    )
                }

                val liveActiveLoans = preActiveLoans.mapNotNull { loan ->
                    if (loan.id.isBlank()) loan
                    else tx.get(loansCollection.document(loan.id)).toObject(EquipmentLoan::class.java)
                }.filter {
                    it.status in setOf(
                        LoanStatus.BORROWED.code,
                        LoanStatus.OVERDUE.code,
                        LoanStatus.PARTIALLY_RETURNED.code
                    )
                }
                val loanedQty = countLoanedQuantity(liveActiveLoans, asset.id, currentAsset.name)
                if (loanedQty > 0) {
                    if (!asset.labId.equals(currentAsset.labId, ignoreCase = true)) {
                        throw IllegalStateException("Aset yang sedang dipinjam ($loanedQty unit) tidak dapat dipindahkan ke lab lain.")
                    }
                    if (asset.totalStock < loanedQty) {
                        throw IllegalStateException("Total stok tidak boleh kurang dari jumlah yang sedang dipinjam ($loanedQty unit).")
                    }
                }

                if (!asset.labId.equals(currentAsset.labId, ignoreCase = true)) {
                    val liveWsCount = linkedWorkstations.count { tx.get(it.reference).exists() }
                    if (liveWsCount > 0) {
                        throw IllegalStateException(
                            "Aset '${currentAsset.name}' masih memiliki $liveWsCount unit workstation terdaftar di ${currentAsset.labId}. Hapus unit workstation terlebih dahulu sebelum memindahkan Ruang Lab."
                        )
                    }
                    val liveOpenReports = unresolvedReportRefs.count { ref ->
                        val rep = tx.get(ref).toObject(DamageReport::class.java)
                        rep != null && rep.status in openReportStatuses
                    }
                    if (liveOpenReports > 0) {
                        throw IllegalStateException(
                            "Aset '${currentAsset.name}' masih memiliki $liveOpenReports laporan kerusakan aktif di ${currentAsset.labId} sehingga tidak dapat dipindahkan ke Ruang Lab lain."
                        )
                    }
                }

                val normalized = AssetStockPolicy.normalizeForSave(asset, loanedQuantity = loanedQty)
                val payload = mapOf(
                    "labId" to asset.labId,
                    "majorId" to asset.majorId.ifBlank { scopeMeta.majorId },
                    "majorCode" to asset.majorCode.ifBlank { scopeMeta.majorCode },
                    "categoryId" to asset.categoryId,
                    "categoryName" to asset.categoryName.trim(),
                    "code" to normalizedCode,
                    "name" to normalizedName,
                    "brand" to asset.brand.trim(),
                    "model" to asset.model.trim(),
                    "condition" to normalized.summaryCondition,
                    "status" to normalized.resolvedStatus,
                    "totalStock" to normalized.totalStock,
                    "availableStock" to normalized.availableStock,
                    "goodCount" to normalized.goodCount,
                    "minorDamageCount" to normalized.minorDamageCount,
                    "heavyDamageCount" to normalized.heavyDamageCount,
                    "lostCount" to normalized.lostCount,
                    "notes" to asset.notes.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                tx.update(docRef, payload)
                null
            }.await()

            if (normalizedCode != previousCode || normalizedName != previousName) {
                InventoryCodeHelper.syncAssetReferences(
                    db = db,
                    labId = asset.labId,
                    updatesByAssetId = mapOf(asset.id to (normalizedCode to normalizedName))
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal memperbarui aset", e)
            Result.failure(e)
        }
    }

    suspend fun deleteAsset(assetId: String): Result<Unit> {
        return try {
            require(assetId.isNotBlank()) { "Asset ID tidak boleh kosong" }
            val assetSnap = assetsCollection.document(assetId).get().await()
            val asset = assetSnap.toObject(Asset::class.java)
                ?: return Result.failure(IllegalStateException("Data aset tidak ditemukan."))

            val activeLoans = getActiveLoansForAsset(assetId, asset.name, asset.labId)
            if (activeLoans.isNotEmpty()) {
                val borrowerNames = activeLoans.joinToString(", ") { it.borrowerName }.take(80)
                return Result.failure(
                    IllegalStateException(
                        "Aset '${asset.name}' tidak dapat dihapus karena masih memiliki ${activeLoans.size} sesi peminjaman aktif ($borrowerNames)."
                    )
                )
            }

            val openReportStatuses = setOf(
                DamageReportStatus.PENDING.code,
                DamageReportStatus.VERIFIED.code,
                DamageReportStatus.IN_REPAIR.code
            )
            val unresolvedReports = FirestoreQueryUtils.fetchOpenDamageReportsForAsset(
                db = db,
                labId = asset.labId,
                assetId = assetId,
                openStatusCodes = openReportStatuses,
                logTag = "InventoryRepo"
            )
            if (unresolvedReports.isNotEmpty()) {
                return Result.failure(
                    IllegalStateException(
                        "Aset '${asset.name}' tidak dapat dihapus karena masih memiliki ${unresolvedReports.size} laporan kerusakan aktif."
                    )
                )
            }

            val linkedWorkstations = workstationsCollection
                .whereEqualTo("labId", asset.labId)
                .whereEqualTo("assetId", assetId)
                .get()
                .await()
                .documents
            for (chunk in linkedWorkstations.chunked(400)) {
                val wsBatch = db.batch()
                chunk.forEach { wsBatch.delete(it.reference) }
                wsBatch.commit().await()
            }

            assetsCollection.document(assetId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal menghapus aset", e)
            Result.failure(e)
        }
    }

    suspend fun updateAssetStatusAndCondition(
        assetId: String,
        condition: String,
        status: String,
        availableStockAdjustment: Int? = null,
        notes: String? = null
    ): Result<Unit> {
        return try {
            require(assetId.isNotBlank()) { "Asset ID tidak boleh kosong" }
            val assetRef = assetsCollection.document(assetId)
            val preAsset = assetRef.get().await().toObject(Asset::class.java)
                ?: return Result.failure(IllegalStateException("Data aset tidak ditemukan."))

            val preActiveLoans = getActiveLoansForAsset(assetId, preAsset.name, preAsset.labId)
            db.runTransaction { tx ->
                val asset = tx.get(assetRef).toObject(Asset::class.java)
                    ?: throw IllegalStateException("Data aset tidak ditemukan.")
                val liveLoans = preActiveLoans.mapNotNull { loan ->
                    if (loan.id.isBlank()) loan
                    else tx.get(loansCollection.document(loan.id)).toObject(EquipmentLoan::class.java)
                }.filter {
                    it.status in setOf(
                        LoanStatus.BORROWED.code,
                        LoanStatus.OVERDUE.code,
                        LoanStatus.PARTIALLY_RETURNED.code
                    )
                }
                val loanedQty = countLoanedQuantity(liveLoans, assetId, asset.name)
                val conditionChanged = !condition.equals(asset.condition, ignoreCase = true)
                val candidate = if (conditionChanged) {
                    asset.copy(
                        condition = condition,
                        status = status,
                        goodCount = 0,
                        minorDamageCount = 0,
                        heavyDamageCount = 0,
                        lostCount = 0
                    )
                } else {
                    asset.copy(condition = condition, status = status)
                }
                val maxAvail = AssetStockPolicy.maxAvailableStock(candidate, loanedQty)
                val desiredAvail = (availableStockAdjustment ?: asset.availableStock).coerceIn(0, maxAvail)
                if (availableStockAdjustment != null) {
                    require(availableStockAdjustment in 0..maxAvail) {
                        "Stok tersedia harus berada di antara 0 dan $maxAvail unit siap pakai."
                    }
                }
                val normalized = AssetStockPolicy.normalizeForSave(
                    asset = candidate,
                    loanedQuantity = loanedQty,
                    desiredAvailableStock = desiredAvail
                )

                val updates = mutableMapOf<String, Any>(
                    "condition" to normalized.summaryCondition,
                    "status" to normalized.resolvedStatus,
                    "availableStock" to normalized.availableStock,
                    "goodCount" to normalized.goodCount,
                    "minorDamageCount" to normalized.minorDamageCount,
                    "heavyDamageCount" to normalized.heavyDamageCount,
                    "lostCount" to normalized.lostCount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!notes.isNullOrBlank()) {
                    updates["notes"] = notes
                }
                tx.update(assetRef, updates)
                null
            }.await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal memperbarui status/kondisi aset", e)
            Result.failure(e)
        }
    }

    suspend fun clearDummyData(): Result<Int> {
        return try {
            val refs = mutableSetOf<DocumentReference>()
            val snap1 = try {
                assetsCollection.whereEqualTo("isDummyData", true).get(Source.SERVER).await()
            } catch (_: Exception) {
                assetsCollection.whereEqualTo("isDummyData", true).get().await()
            }
            snap1.documents.forEach { refs.add(it.reference) }

            val snap2 = try {
                assetsCollection.whereEqualTo("createdBy", "system-seed").get(Source.SERVER).await()
            } catch (_: Exception) {
                assetsCollection.whereEqualTo("createdBy", "system-seed").get().await()
            }
            snap2.documents.forEach { refs.add(it.reference) }

            // Legacy seed assets created before isDummyData flag existed
            val snap3 = try {
                assetsCollection.whereIn("code", SEED_ASSET_CODES).get(Source.SERVER).await()
            } catch (_: Exception) {
                assetsCollection.whereIn("code", SEED_ASSET_CODES).get().await()
            }
            snap3.documents.forEach { refs.add(it.reference) }

            val list = refs.toList()
            for (chunk in list.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            }
            Result.success(list.size)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal membersihkan aset dummy", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialAssetsIfEmpty() {
        try {
            val snapshot = try {
                assetsCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }
            if (snapshot.isEmpty) {
                val seedData = listOf(
                    Asset(labId = "TKJ1", categoryId = "cat_jaringan", categoryName = "JARINGAN", code = "AST-TKJ1-001", name = "MikroTik RouterBoard RB750Gr3", brand = "MikroTik", model = "Hex r3", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 12, availableStock = 10, notes = "Untuk praktikum routing statis & dinamis"),
                    Asset(labId = "TKJ1", categoryId = "cat_jaringan", categoryName = "JARINGAN", code = "AST-TKJ1-002", name = "Cisco Catalyst Switch 2960", brand = "Cisco", model = "WS-C2960-24TT-L", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 6, availableStock = 6, notes = "Switch manageable 24-Port"),
                    Asset(labId = "TKJ1", categoryId = "cat_tools", categoryName = "TOOLS", code = "AST-TKJ1-003", name = "Crimping Tool RJ45 / RJ11", brand = "Toya", model = "HT-568R", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 20, availableStock = 18, notes = "Tang crimping kabel UTP"),
                    Asset(labId = "TKJ2", categoryId = "cat_tools", categoryName = "TOOLS", code = "AST-TKJ2-001", name = "LAN Network Cable Tester", brand = "Konnwei", model = "NS-468", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 15, availableStock = 14, notes = "Penguji koneksi pin kabel RJ45"),
                    Asset(labId = "TKJ2", categoryId = "cat_lainnya", categoryName = "LAINNYA", code = "AST-TKJ2-002", name = "Fusion Splicer Fiber Optic", brand = "Ilsintech", model = "Swift KF4", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 2, availableStock = 2, notes = "Penyambung serat optik presisi"),
                    Asset(labId = "TKJ3", categoryId = "cat_komputer", categoryName = "KOMPUTER", code = "AST-TKJ3-001", name = "PC Client Praktikum TKJ", brand = "Lenovo", model = "ThinkCentre M720q", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 36, availableStock = 35, notes = "Core i5 Gen 9, RAM 16GB, SSD 256GB"),
                    Asset(labId = "TIK", categoryId = "cat_lainnya", categoryName = "LAINNYA", code = "AST-TIK-001", name = "Proyektor LCD HDMI", brand = "Epson", model = "EB-X400", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 2, availableStock = 2, notes = "3300 Lumens XGA"),
                    Asset(labId = "SRV", categoryId = "cat_lainnya", categoryName = "LAINNYA", code = "AST-SRV-001", name = "Rackmount Server ProLiant", brand = "HPE", model = "DL380 Gen10", condition = AssetCondition.GOOD.code, status = AssetStatus.IN_USE.code, totalStock = 2, availableStock = 0, notes = "Server Utama Ujian & Cloud Lab")
                )
                val batch = db.batch()
                for (item in seedData) {
                    val ref = assetsCollection.document()
                    batch.set(ref, mapOf(
                        "labId" to item.labId,
                        "categoryId" to item.categoryId,
                        "categoryName" to item.categoryName,
                        "code" to item.code,
                        "name" to item.name,
                        "brand" to item.brand,
                        "model" to item.model,
                        "condition" to item.condition,
                        "status" to item.status,
                        "totalStock" to item.totalStock,
                        "availableStock" to item.availableStock,
                        "goodCount" to item.totalStock,
                        "minorDamageCount" to 0,
                        "heavyDamageCount" to 0,
                        "lostCount" to 0,
                        "notes" to item.notes,
                        "isDummyData" to true,
                        "createdBy" to "system-seed",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ))
                }
                batch.commit().await()
                Log.d("InventoryRepo", "Seeding awal aset inventaris berhasil.")
            }
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal inisialisasi awal aset", e)
        }
    }
}
