package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

class CategoryRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    companion object {
        const val CACHE_KEY_CATEGORIES = "col:asset_categories"
        val DEFAULT_INVENTORY_CATEGORIES = listOf(
            AssetCategory(
                id = "cat_jaringan",
                name = "JARINGAN",
                description = "Perangkat jaringan: Router, Switch, Access Point, Kabel",
                scope = CategoryScope.INVENTORY.code
            ),
            AssetCategory(
                id = "cat_tools",
                name = "TOOLS",
                description = "Alat kerja praktikum: Crimping Tool, Cable Tester, Splicer",
                scope = CategoryScope.INVENTORY.code
            ),
            AssetCategory(
                id = "cat_komputer",
                name = "KOMPUTER",
                description = "Perangkat PC Desktop, Monitor, Hardware & Periferal",
                scope = CategoryScope.INVENTORY.code
            ),
            AssetCategory(
                id = "cat_laptop",
                name = "LAPTOP",
                description = "Unit Laptop / Notebook praktikum & operasional lab",
                scope = CategoryScope.INVENTORY.code
            ),
            AssetCategory(
                id = "cat_lainnya",
                name = "LAINNYA",
                description = "Peralatan pendukung lainnya (Server, Proyektor, Audio Visual)",
                scope = CategoryScope.INVENTORY.code
            )
        )

        val DEFAULT_CATEGORIES = DEFAULT_INVENTORY_CATEGORIES

        val DEFAULT_CONSUMABLE_CATEGORIES = listOf(
            AssetCategory(
                id = "cat_bhp_kabel",
                name = "KABEL & KONEKTOR",
                description = "Kabel UTP/Fiber, RJ45, Jack, Patch Cord, & Aksesoris Jaringan",
                scope = CategoryScope.CONSUMABLE.code
            ),
            AssetCategory(
                id = "cat_bhp_komponen",
                name = "KOMPONEN & PASTA",
                description = "Thermal paste, baterai CMOS, timah solder, komponen elektronika",
                scope = CategoryScope.CONSUMABLE.code
            ),
            AssetCategory(
                id = "cat_bhp_listrik",
                name = "PERANGKAT LISTRIK",
                description = "Sekring, stopkontak, isolasi listrik, cable ties, & terminal",
                scope = CategoryScope.CONSUMABLE.code
            ),
            AssetCategory(
                id = "cat_bhp_atk",
                name = "ATK & LABEL",
                description = "Stiker label QR, spidol whiteboard, kertas, & alat tulis praktikum",
                scope = CategoryScope.CONSUMABLE.code
            ),
            AssetCategory(
                id = "cat_bhp_lainnya",
                name = "LAINNYA",
                description = "Bahan habis pakai pendukung kegiatan praktikum lainnya",
                scope = CategoryScope.CONSUMABLE.code
            )
        )

        val DEFAULT_PROCUREMENT_CATEGORIES = listOf(
            AssetCategory(
                id = "cat_proc_jaringan",
                name = "PERANGKAT JARINGAN",
                description = "Router, Switch, Access Point, Rack Server, & Kabel Backbone",
                scope = CategoryScope.PROCUREMENT.code
            ),
            AssetCategory(
                id = "cat_proc_pc",
                name = "PC & MONITOR",
                description = "Unit PC Lab, Monitor, RAM, SSD, & Komponen Workstation",
                scope = CategoryScope.PROCUREMENT.code
            ),
            AssetCategory(
                id = "cat_proc_tools",
                name = "PERIPHERAL & TOOLS",
                description = "Crimping Tool, OTDR, Fusion Splicer, Multimeter, & Alat Ukur",
                scope = CategoryScope.PROCUREMENT.code
            ),
            AssetCategory(
                id = "cat_proc_bhp",
                name = "BAHAN HABIS PAKAI",
                description = "Stok ulang kabel UTP, konektor RJ45, pasta termal, & ATK lab",
                scope = CategoryScope.PROCUREMENT.code
            ),
            AssetCategory(
                id = "cat_proc_infra",
                name = "INFRASTRUKTUR LAB",
                description = "Meja praktik, kursi lab, UPS, AC, & instalasi kelistrikan",
                scope = CategoryScope.PROCUREMENT.code
            ),
            AssetCategory(
                id = "cat_proc_lainnya",
                name = "LAINNYA",
                description = "Kebutuhan pengadaan laboratorium lainnya",
                scope = CategoryScope.PROCUREMENT.code
            )
        )

        fun defaultsForScope(scope: CategoryScope): List<AssetCategory> = when (scope) {
            CategoryScope.INVENTORY -> DEFAULT_INVENTORY_CATEGORIES
            CategoryScope.CONSUMABLE -> DEFAULT_CONSUMABLE_CATEGORIES
            CategoryScope.PROCUREMENT -> DEFAULT_PROCUREMENT_CATEGORIES
        }

        private val PREFERRED_ORDER = listOf("JARINGAN", "TOOLS", "KOMPUTER", "LAPTOP")

        fun sortCategories(items: List<AssetCategory>): List<AssetCategory> {
            return items.sortedWith(
                compareBy<AssetCategory>(
                    { it.effectiveScope().ordinal },
                    { cat ->
                        val upper = cat.name.trim().uppercase()
                        when {
                            upper == "LAINNYA" -> Int.MAX_VALUE
                            upper in PREFERRED_ORDER -> PREFERRED_ORDER.indexOf(upper)
                            else -> PREFERRED_ORDER.size
                        }
                    },
                    { it.name.trim().uppercase() }
                )
            )
        }
    }

    private val categoriesCollection = db.collection("asset_categories")
    private val assetsCollection = db.collection("assets")
    private val consumablesCollection = db.collection("consumables")
    private val procurementCollection = db.collection("procurement_requests")
    private val appStateDoc = db.collection("system_config").document("app_state")

    fun observeCategories(scope: CategoryScope? = null): Flow<List<AssetCategory>> {
        return FirestoreQueryUtils.observeQueryCacheFirstWithTtl(
            query = categoriesCollection,
            cacheKey = CACHE_KEY_CATEGORIES,
            logTag = "CategoryRepo",
            ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS
        ) { snapshot ->
            val all = snapshot.toObjects(AssetCategory::class.java)
            val filtered = if (scope == null) all else all.filter { it.effectiveScope() == scope }
            sortCategories(filtered)
        }.safeFirestoreList("CategoryRepo")
    }

    fun refreshCategories() {
        FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_CATEGORIES)
    }

    suspend fun getCategoriesOnce(
        scope: CategoryScope? = null,
        forceRefresh: Boolean = false
    ): List<AssetCategory> {
        return try {
            val snap = FirestoreQueryUtils.getQueryCacheFirstWithTtl(
                query = categoriesCollection,
                cacheKey = CACHE_KEY_CATEGORIES,
                logTag = "CategoryRepo",
                operationDesc = "getCategoriesOnce",
                ttlMs = FirestoreQueryUtils.DEFAULT_STATIC_TTL_MS,
                forceRefresh = forceRefresh
            )
            val all = snap.toObjects(AssetCategory::class.java)
            val filtered = if (scope == null) all else all.filter { it.effectiveScope() == scope }
            sortCategories(filtered)
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal membaca daftar kategori", e)
            emptyList()
        }
    }

    suspend fun addCategory(
        name: String,
        description: String,
        scope: CategoryScope = CategoryScope.INVENTORY
    ): Result<String> {
        return try {
            val normalizedName = name.trim().uppercase()
            require(normalizedName.isNotBlank()) { "Nama kategori wajib diisi." }
            require(normalizedName.length <= 60) { "Nama kategori maksimal 60 karakter." }

            val existing = categoriesCollection.get().await()
                .toObjects(AssetCategory::class.java)
                .any {
                    it.effectiveScope() == scope &&
                        it.name.trim().equals(normalizedName, ignoreCase = true)
                }
            if (existing) {
                return Result.failure(IllegalStateException("Kategori '$normalizedName' sudah terdaftar."))
            }

            val docRef = categoriesCollection.document()
            docRef.set(
                mapOf(
                    "name" to normalizedName,
                    "description" to description.trim(),
                    "scope" to scope.code,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_CATEGORIES)
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal menambah kategori", e)
            Result.failure(e)
        }
    }

    suspend fun updateCategory(
        categoryId: String,
        name: String,
        description: String,
        scope: CategoryScope? = null
    ): Result<Unit> {
        return try {
            require(categoryId.isNotBlank()) { "ID kategori tidak valid." }
            val normalizedName = name.trim().uppercase()
            require(normalizedName.isNotBlank()) { "Nama kategori wajib diisi." }
            require(normalizedName.length <= 60) { "Nama kategori maksimal 60 karakter." }

            val docRef = categoriesCollection.document(categoryId)
            val current = docRef.get().await().toObject(AssetCategory::class.java)
                ?: return Result.failure(IllegalStateException("Kategori tidak ditemukan."))
            val targetScope = scope ?: current.effectiveScope()

            val duplicate = categoriesCollection.get().await()
                .toObjects(AssetCategory::class.java)
                .any {
                    it.id != categoryId &&
                        it.effectiveScope() == targetScope &&
                        it.name.trim().equals(normalizedName, ignoreCase = true)
                }
            if (duplicate) {
                return Result.failure(IllegalStateException("Nama kategori '$normalizedName' sudah digunakan oleh kategori lain."))
            }

            docRef.set(
                mapOf(
                    "name" to normalizedName,
                    "description" to description.trim(),
                    "scope" to targetScope.code,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            // Sinkronkan nama kategori pada entitas terkait bila nama berubah
            if (!current.name.equals(normalizedName, ignoreCase = true)) {
                try {
                    when (targetScope) {
                        CategoryScope.INVENTORY -> {
                            val linkedById = assetsCollection.whereEqualTo("categoryId", categoryId).get().await().documents
                            val linkedByName = assetsCollection.whereEqualTo("categoryName", current.name).get().await().documents
                            val allRefs = (linkedById + linkedByName).distinctBy { it.id }
                            for (chunk in allRefs.chunked(400)) {
                                val batch = db.batch()
                                chunk.forEach { snap ->
                                    batch.set(
                                        snap.reference,
                                        mapOf(
                                            "categoryId" to categoryId,
                                            "categoryName" to normalizedName,
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        ),
                                        SetOptions.merge()
                                    )
                                }
                                batch.commit().await()
                            }
                        }
                        CategoryScope.CONSUMABLE -> {
                            val linked = consumablesCollection.get().await().documents.filter { snap ->
                                snap.getString("category")?.trim().equals(current.name.trim(), ignoreCase = true)
                            }
                            for (chunk in linked.chunked(400)) {
                                val batch = db.batch()
                                chunk.forEach { snap ->
                                    batch.set(
                                        snap.reference,
                                        mapOf(
                                            "category" to normalizedName,
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        ),
                                        SetOptions.merge()
                                    )
                                }
                                batch.commit().await()
                            }
                        }
                        CategoryScope.PROCUREMENT -> Unit
                    }
                } catch (syncErr: Exception) {
                    Log.w("CategoryRepo", "Kategori terupdate, namun sinkronisasi item gagal: ${syncErr.message}")
                }
            }

            FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_CATEGORIES)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal memperbarui kategori", e)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        return try {
            require(categoryId.isNotBlank()) { "ID kategori tidak valid." }
            val docRef = categoriesCollection.document(categoryId)
            val current = docRef.get().await().toObject(AssetCategory::class.java)
                ?: return Result.failure(IllegalStateException("Kategori tidak ditemukan."))

            when (current.effectiveScope()) {
                CategoryScope.INVENTORY -> {
                    val linkedById = assetsCollection.whereEqualTo("categoryId", categoryId).get().await().documents
                    val linkedByName = assetsCollection.get().await().documents.filter { snap ->
                        snap.getString("categoryName")?.trim().equals(current.name.trim(), ignoreCase = true)
                    }
                    val usedCount = (linkedById + linkedByName).distinctBy { it.id }.size
                    if (usedCount > 0) {
                        return Result.failure(
                            IllegalStateException(
                                "Kategori '${current.name}' masih digunakan oleh $usedCount aset inventaris. Pindahkan kategori aset terlebih dahulu sebelum menghapus."
                            )
                        )
                    }
                }
                CategoryScope.CONSUMABLE -> {
                    val usedCount = consumablesCollection.get().await().documents.count { snap ->
                        snap.getString("category")?.trim().equals(current.name.trim(), ignoreCase = true)
                    }
                    if (usedCount > 0) {
                        return Result.failure(
                            IllegalStateException(
                                "Kategori '${current.name}' masih digunakan oleh $usedCount bahan habis pakai. Ubah kategori bahan terlebih dahulu sebelum menghapus."
                            )
                        )
                    }
                }
                CategoryScope.PROCUREMENT -> {
                    val usedCount = procurementCollection.get().await().documents.count { snap ->
                        val items = snap.get("items") as? List<*> ?: emptyList<Any>()
                        items.any { rawItem ->
                            val map = rawItem as? Map<*, *> ?: return@any false
                            (map["category"] as? String)?.trim().equals(current.name.trim(), ignoreCase = true)
                        }
                    }
                    if (usedCount > 0) {
                        return Result.failure(
                            IllegalStateException(
                                "Kategori '${current.name}' masih digunakan oleh $usedCount pengajuan alat/bahan."
                            )
                        )
                    }
                }
            }

            docRef.delete().await()
            FirestoreQueryUtils.triggerCacheRefresh(CACHE_KEY_CATEGORIES)
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal menghapus kategori", e)
            Result.failure(e)
        }
    }

    suspend fun seedInitialCategoriesIfEmpty() {
        try {
            val stateSnap = try {
                appStateDoc.get(Source.SERVER).await()
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Log.w("CategoryRepo", "Gagal membaca appState dari server saat seed kategori: ${e.message}")
                null
            }
            val alreadyInventorySeeded = stateSnap?.getBoolean("isCategoriesSeeded") == true
            val alreadyMultiScopeSeeded = stateSnap?.getBoolean("isMultiScopeCategoriesSeeded") == true
            if (alreadyInventorySeeded && alreadyMultiScopeSeeded) {
                return
            }

            val existing = com.example.data.repository.shared.FirestoreQueryUtils.getQueryServerOrNull(
                categoriesCollection,
                "CategoryRepo",
                "seedInitialCategoriesIfEmpty"
            )?.toObjects(AssetCategory::class.java) ?: return

            val toSeed = mutableListOf<AssetCategory>()
            if (!alreadyInventorySeeded && existing.none { it.effectiveScope() == CategoryScope.INVENTORY }) {
                toSeed.addAll(DEFAULT_INVENTORY_CATEGORIES)
            }
            if (!alreadyMultiScopeSeeded) {
                if (existing.none { it.effectiveScope() == CategoryScope.CONSUMABLE }) {
                    toSeed.addAll(DEFAULT_CONSUMABLE_CATEGORIES)
                }
                if (existing.none { it.effectiveScope() == CategoryScope.PROCUREMENT }) {
                    toSeed.addAll(DEFAULT_PROCUREMENT_CATEGORIES)
                }
            }

            if (toSeed.isNotEmpty()) {
                val batch = db.batch()
                for (category in toSeed) {
                    val ref = categoriesCollection.document(category.id)
                    batch.set(
                        ref,
                        mapOf(
                            "name" to category.name,
                            "description" to category.description,
                            "scope" to category.scope,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    )
                }
                batch.commit().await()
            }

            try {
                appStateDoc.set(
                    mapOf(
                        "isCategoriesSeeded" to true,
                        "isMultiScopeCategoriesSeeded" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()
            } catch (_: Exception) {
            }
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal inisialisasi awal kategori", e)
        }
    }
}
