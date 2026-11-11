package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.Asset
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class InventoryRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val assetsCollection = db.collection("assets")

    fun observeAssets(labIdFilter: String? = null): Flow<List<Asset>> {
        val query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            assetsCollection
        } else {
            assetsCollection.whereEqualTo("labId", labIdFilter)
        }

        return query.snapshots().map { snapshot ->
            snapshot.toObjects(Asset::class.java).sortedBy { it.name }
        }
    }

    suspend fun addAsset(asset: Asset, actorName: String): Result<String> {
        return try {
            val docRef = assetsCollection.document()
            val payload = mapOf(
                "labId" to asset.labId,
                "categoryId" to asset.categoryId,
                "categoryName" to asset.categoryName,
                "code" to asset.code,
                "name" to asset.name,
                "brand" to asset.brand,
                "model" to asset.model,
                "condition" to asset.condition,
                "status" to asset.status,
                "totalStock" to asset.totalStock,
                "availableStock" to asset.availableStock,
                "notes" to asset.notes,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal menambah aset", e)
            Result.failure(e)
        }
    }

    suspend fun updateAsset(asset: Asset): Result<Unit> {
        return try {
            require(asset.id.isNotBlank()) { "Asset ID tidak boleh kosong" }
            val docRef = assetsCollection.document(asset.id)
            val payload = mapOf(
                "labId" to asset.labId,
                "categoryId" to asset.categoryId,
                "categoryName" to asset.categoryName,
                "code" to asset.code,
                "name" to asset.name,
                "brand" to asset.brand,
                "model" to asset.model,
                "condition" to asset.condition,
                "status" to asset.status,
                "totalStock" to asset.totalStock,
                "availableStock" to asset.availableStock,
                "notes" to asset.notes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal memperbarui aset", e)
            Result.failure(e)
        }
    }

    suspend fun deleteAsset(assetId: String): Result<Unit> {
        return try {
            require(assetId.isNotBlank()) { "Asset ID tidak boleh kosong" }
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
            val updates = mutableMapOf<String, Any>(
                "condition" to condition,
                "status" to status,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (availableStockAdjustment != null) {
                updates["availableStock"] = availableStockAdjustment
            }
            if (!notes.isNullOrBlank()) {
                updates["notes"] = notes
            }
            assetsCollection.document(assetId).set(updates, com.google.firebase.firestore.SetOptions.merge()).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("InventoryRepo", "Gagal memperbarui status/kondisi aset", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialAssetsIfEmpty() {
        try {
            val snapshot = assetsCollection.limit(1).get().await()
            if (snapshot.isEmpty) {
                val seedData = listOf(
                    Asset(labId = "TKJ1", categoryName = "Jaringan", code = "AST-TKJ1-001", name = "MikroTik RouterBoard RB750Gr3", brand = "MikroTik", model = "Hex r3", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 12, availableStock = 10, notes = "Untuk praktikum routing statis & dinamis"),
                    Asset(labId = "TKJ1", categoryName = "Jaringan", code = "AST-TKJ1-002", name = "Cisco Catalyst Switch 2960", brand = "Cisco", model = "WS-C2960-24TT-L", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 6, availableStock = 6, notes = "Switch manageable 24-Port"),
                    Asset(labId = "TKJ1", categoryName = "Tools", code = "AST-TKJ1-003", name = "Crimping Tool RJ45 / RJ11", brand = "Toya", model = "HT-568R", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 20, availableStock = 18, notes = "Tang crimping kabel UTP"),
                    Asset(labId = "TKJ2", categoryName = "Tools", code = "AST-TKJ2-001", name = "LAN Network Cable Tester", brand = "Konnwei", model = "NS-468", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 15, availableStock = 14, notes = "Penguji koneksi pin kabel RJ45"),
                    Asset(labId = "TKJ2", categoryName = "Fiber Optic", code = "AST-TKJ2-002", name = "Fusion Splicer Fiber Optic", brand = "Ilsintech", model = "Swift KF4", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 2, availableStock = 2, notes = "Penyambung serat optik presisi"),
                    Asset(labId = "TKJ3", categoryName = "Komputer", code = "AST-TKJ3-001", name = "PC Client Praktikum TKJ", brand = "Lenovo", model = "ThinkCentre M720q", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 36, availableStock = 35, notes = "Core i5 Gen 9, RAM 16GB, SSD 256GB"),
                    Asset(labId = "TIK", categoryName = "Audio Visual", code = "AST-TIK-001", name = "Proyektor LCD HDMI", brand = "Epson", model = "EB-X400", condition = AssetCondition.GOOD.code, status = AssetStatus.AVAILABLE.code, totalStock = 2, availableStock = 2, notes = "3300 Lumens XGA"),
                    Asset(labId = "SRV", categoryName = "Server", code = "AST-SRV-001", name = "Rackmount Server ProLiant", brand = "HPE", model = "DL380 Gen10", condition = AssetCondition.GOOD.code, status = AssetStatus.IN_USE.code, totalStock = 2, availableStock = 0, notes = "Server Utama Ujian & Cloud Lab")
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
                        "notes" to item.notes,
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
