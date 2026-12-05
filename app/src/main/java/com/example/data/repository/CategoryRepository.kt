package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.data.model.AssetCategory
import com.example.data.repository.FirestoreQueryUtils.safeFirestoreList
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class CategoryRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    companion object {
        val DEFAULT_CATEGORIES = listOf(
            AssetCategory(
                id = "cat_jaringan",
                name = "JARINGAN",
                description = "Perangkat jaringan: Router, Switch, Access Point, Kabel"
            ),
            AssetCategory(
                id = "cat_tools",
                name = "TOOLS",
                description = "Alat kerja praktikum: Crimping Tool, Cable Tester, Splicer"
            ),
            AssetCategory(
                id = "cat_komputer",
                name = "KOMPUTER",
                description = "Perangkat PC Desktop, Monitor, Hardware & Periferal"
            ),
            AssetCategory(
                id = "cat_laptop",
                name = "LAPTOP",
                description = "Unit Laptop / Notebook praktikum & operasional lab"
            ),
            AssetCategory(
                id = "cat_lainnya",
                name = "LAINNYA",
                description = "Peralatan pendukung lainnya (Server, Proyektor, Audio Visual)"
            )
        )

        private val PREFERRED_ORDER = listOf("JARINGAN", "TOOLS", "KOMPUTER", "LAPTOP")

        fun sortCategories(items: List<AssetCategory>): List<AssetCategory> {
            return items.sortedWith(
                compareBy<AssetCategory>(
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
    private val appStateDoc = db.collection("system_config").document("app_state")

    fun observeCategories(): Flow<List<AssetCategory>> {
        return categoriesCollection.snapshots().map { snapshot ->
            sortCategories(snapshot.toObjects(AssetCategory::class.java))
        }.safeFirestoreList("CategoryRepo")
    }

    suspend fun getCategoriesOnce(): List<AssetCategory> {
        return try {
            val snap = categoriesCollection.get().await()
            sortCategories(snap.toObjects(AssetCategory::class.java))
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal membaca daftar kategori", e)
            emptyList()
        }
    }

    suspend fun addCategory(name: String, description: String): Result<String> {
        return try {
            val normalizedName = name.trim().uppercase()
            require(normalizedName.isNotBlank()) { "Nama kategori wajib diisi." }
            require(normalizedName.length <= 60) { "Nama kategori maksimal 60 karakter." }

            val existing = categoriesCollection.get().await()
                .toObjects(AssetCategory::class.java)
                .any { it.name.trim().equals(normalizedName, ignoreCase = true) }
            if (existing) {
                return Result.failure(IllegalStateException("Kategori '$normalizedName' sudah terdaftar."))
            }

            val docRef = categoriesCollection.document()
            docRef.set(
                mapOf(
                    "name" to normalizedName,
                    "description" to description.trim(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal menambah kategori", e)
            Result.failure(e)
        }
    }

    suspend fun updateCategory(categoryId: String, name: String, description: String): Result<Unit> {
        return try {
            require(categoryId.isNotBlank()) { "ID kategori tidak valid." }
            val normalizedName = name.trim().uppercase()
            require(normalizedName.isNotBlank()) { "Nama kategori wajib diisi." }
            require(normalizedName.length <= 60) { "Nama kategori maksimal 60 karakter." }

            val docRef = categoriesCollection.document(categoryId)
            val current = docRef.get().await().toObject(AssetCategory::class.java)
                ?: return Result.failure(IllegalStateException("Kategori tidak ditemukan."))

            val duplicate = categoriesCollection.get().await()
                .toObjects(AssetCategory::class.java)
                .any { it.id != categoryId && it.name.trim().equals(normalizedName, ignoreCase = true) }
            if (duplicate) {
                return Result.failure(IllegalStateException("Nama kategori '$normalizedName' sudah digunakan oleh kategori lain."))
            }

            docRef.set(
                mapOf(
                    "name" to normalizedName,
                    "description" to description.trim(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            ).await()

            // Sinkronkan nama kategori pada aset yang terhubung bila nama kategori berubah
            if (!current.name.equals(normalizedName, ignoreCase = true)) {
                try {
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
                } catch (syncErr: Exception) {
                    Log.w("CategoryRepo", "Kategori terupdate, namun sinkronisasi aset gagal: ${syncErr.message}")
                }
            }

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

            docRef.delete().await()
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
            } catch (_: Exception) {
                null
            }
            if (stateSnap?.getBoolean("isCategoriesSeeded") == true) {
                return
            }

            val snapshot = try {
                categoriesCollection.limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                return
            }

            if (snapshot.isEmpty) {
                val batch = db.batch()
                for (category in DEFAULT_CATEGORIES) {
                    val ref = categoriesCollection.document(category.id)
                    batch.set(
                        ref,
                        mapOf(
                            "name" to category.name,
                            "description" to category.description,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
                try {
                    appStateDoc.set(
                        mapOf(
                            "isCategoriesSeeded" to true,
                            "updatedAt" to FieldValue.serverTimestamp()
                        ),
                        SetOptions.merge()
                    ).await()
                } catch (_: Exception) {
                }
                Log.d("CategoryRepo", "Inisialisasi 5 kategori inventaris awal berhasil.")
            }
        } catch (e: Exception) {
            Log.e("CategoryRepo", "Gagal inisialisasi awal kategori", e)
        }
    }
}
