package com.example.data.repository.inventory

import android.content.Context
import android.util.Log
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.ConsumableTxType
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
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

class ConsumableRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val consumablesCol = db.collection("consumables")
    private val logsCol = db.collection("consumable_logs")

    fun observeConsumables(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): Flow<List<ConsumableItem>> {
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
                collection = consumablesCol,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(ConsumableItem::class.java) },
                logTag = "ConsumableRepo"
            ).map { list ->
                list.distinctBy { it.id }.sortedWith(compareBy({ !it.isLowStock }, { it.name.lowercase() }))
            }.catch { emit(emptyList()) }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            consumablesCol
        } else {
            consumablesCol.whereEqualTo("labId", labIdFilter)
        }
        return query.snapshots()
            .map { snap ->
                snap.toObjects(ConsumableItem::class.java)
                    .distinctBy { it.id }
                    .sortedWith(compareBy({ !it.isLowStock }, { it.name.lowercase() }))
            }
            .catch { error ->
                Log.w("ConsumableRepo", "Failed observing consumables: ${error.message}")
                emit(emptyList())
            }
    }

    suspend fun getConsumablesForReport(labId: String): List<ConsumableItem> {
        val cleanLab = labId.trim()
        if (cleanLab.isBlank()) return emptyList()
        return getConsumablesForReport(labIdFilter = cleanLab, allowedLabIds = null)
    }

    suspend fun getConsumablesForReport(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): List<ConsumableItem> {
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
                consumablesCol.get().await().toObjects(ConsumableItem::class.java)
            } else {
                val acc = mutableListOf<ConsumableItem>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += consumablesCol.whereIn("labId", chunk).get().await().toObjects(ConsumableItem::class.java)
                }
                acc
            }
            raw.distinctBy { it.id }
                .sortedWith(compareBy({ it.labId }, { it.category }, { it.name.lowercase() }))
        } catch (e: Exception) {
            Log.w("ConsumableRepo", "Gagal mengambil BHP laporan: ${e.message}")
            emptyList()
        }
    }

    suspend fun getConsumableTransactionsForReport(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): List<ConsumableTransaction> {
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
                logsCol.get().await().toObjects(ConsumableTransaction::class.java)
            } else {
                val acc = mutableListOf<ConsumableTransaction>()
                targetLabs.chunked(10).forEach { chunk ->
                    acc += logsCol.whereIn("labId", chunk).get().await().toObjects(ConsumableTransaction::class.java)
                }
                acc
            }
            raw.distinctBy { it.id }
                .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        } catch (e: Exception) {
            Log.w("ConsumableRepo", "Gagal mengambil mutasi BHP laporan: ${e.message}")
            emptyList()
        }
    }

    fun observeConsumableLogs(
        labIdFilter: String? = null,
        allowedLabIds: List<String>? = null
    ): Flow<List<ConsumableTransaction>> {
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
                collection = logsCol,
                labCodes = targetLabs,
                mapper = { snap -> snap.toObjects(ConsumableTransaction::class.java) },
                logTag = "ConsumableLogsRepo",
                orderByDescField = "createdAt",
                limitPerChunk = 300L
            ).map { list ->
                list.distinctBy { it.id }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
        }

        val query: Query = if (labIdFilter.isNullOrBlank() || labIdFilter == "ALL") {
            logsCol
        } else {
            logsCol.whereEqualTo("labId", labIdFilter)
        }
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(300L)
        return query.snapshots()
            .map { snap ->
                snap.toObjects(ConsumableTransaction::class.java)
                    .distinctBy { it.id }
                    .sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
            }
            .safeFirestoreList("ConsumableLogsRepo")
    }

    suspend fun saveConsumable(
        item: ConsumableItem,
        actorName: String = "",
        autoResolveDuplicateCode: Boolean = false,
        onCodeResolved: ((String) -> Unit)? = null
    ): Result<String> {
        return try {
            require(item.labId.isNotBlank()) { "Ruang Lab wajib dipilih." }
            require(item.code.trim().isNotBlank()) { "Kode bahan wajib diisi." }
            require(item.name.trim().isNotBlank()) { "Nama bahan wajib diisi." }
            require(item.currentStock >= 0) { "Stok tidak boleh negatif." }
            require(item.minStock >= 0) { "Batas minimum stok tidak boleh negatif." }

            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, item.labId)
            val normalizedName = item.name.trim().replace(Regex("\\s+"), " ")
            val initialCode = item.code.trim().uppercase()

            val existingLabDocs = consumablesCol.whereEqualTo("labId", item.labId).get().await().documents
                .filter { it.id != item.id }
            val existingCodes = existingLabDocs.mapNotNull { it.getString("code")?.trim()?.uppercase() }
            val resolvedCode = if (autoResolveDuplicateCode) {
                com.example.util.ConsumableCodeHelper.resolveUniqueCode(
                    rawCode = initialCode,
                    existingCodes = existingCodes,
                    fallbackName = normalizedName
                ).ifBlank { initialCode }
            } else {
                if (existingCodes.any { it.equals(initialCode, ignoreCase = true) }) {
                    return Result.failure(
                        IllegalStateException("Kode bahan '$initialCode' sudah terdaftar di ${item.labId}.")
                    )
                }
                initialCode
            }

            val normalized = item.copy(
                code = resolvedCode,
                name = normalizedName,
                categoryId = item.categoryId.trim().take(128),
                category = item.category.trim().ifBlank { "KABEL & KONEKTOR" },
                unit = item.unit.trim().ifBlank { "pcs" },
                majorId = item.majorId.ifBlank { scopeMeta.majorId },
                majorCode = item.majorCode.ifBlank { scopeMeta.majorCode }
            )

            if (existingLabDocs.any {
                    it.getString("name").orEmpty().trim().replace(Regex("\\s+"), " ")
                        .equals(normalized.name, ignoreCase = true)
                }
            ) {
                return Result.failure(
                    IllegalStateException("Nama bahan '${normalized.name}' sudah terdaftar di ${normalized.labId}.")
                )
            }
            onCodeResolved?.invoke(resolvedCode)

            if (normalized.id.isBlank()) {
                val docRef = consumablesCol.document()
                docRef.set(
                    normalized.toCreateMap(FieldValue.serverTimestamp(), FieldValue.serverTimestamp())
                ).await()
                if (normalized.currentStock > 0) {
                    val txRef = logsCol.document()
                    val log = ConsumableTransaction(
                        consumableId = docRef.id,
                        consumableName = normalized.name,
                        labId = normalized.labId,
                        majorId = normalized.majorId,
                        majorCode = normalized.majorCode,
                        txType = ConsumableTxType.IN.code,
                        quantity = normalized.currentStock,
                        beforeStock = 0,
                        afterStock = normalized.currentStock,
                        purposeOrSource = "Stok awal registrasi item",
                        actorId = normalized.createdBy,
                        actorName = actorName.ifBlank { "Staf Lab" }
                    )
                    txRef.set(log.toCreateMap(FieldValue.serverTimestamp())).await()
                }
                Result.success(docRef.id)
            } else {
                val updateMap = normalized.toCreateMap(
                    serverCreatedAt = FieldValue.serverTimestamp(),
                    serverUpdatedAt = FieldValue.serverTimestamp()
                ).toMutableMap()
                updateMap.remove("createdAt")
                consumablesCol.document(normalized.id).set(updateMap, SetOptions.merge()).await()
                Result.success(normalized.id)
            }
        } catch (e: Exception) {
            Log.e("ConsumableRepo", "Failed saving consumable", e)
            Result.failure(e)
        }
    }

    suspend fun recordTransaction(
        consumableId: String,
        txType: ConsumableTxType,
        quantity: Int,
        purposeOrSource: String,
        actorId: String,
        actorName: String
    ): Result<Int> {
        return try {
            require(consumableId.isNotBlank()) { "ID bahan tidak valid." }
            require(quantity > 0) { "Jumlah transaksi harus lebih dari 0." }
            require(purposeOrSource.trim().isNotBlank()) { "Keterangan sumber/pemakaian wajib diisi." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Transaksi stok bahan habis pakai")

            val itemRef = consumablesCol.document(consumableId)
            val logRef = logsCol.document()

            val newStock = db.runTransaction { tx ->
                val current = tx.get(itemRef).toObject(ConsumableItem::class.java)
                    ?: throw IllegalStateException("Bahan habis pakai tidak ditemukan.")
                val before = current.currentStock.coerceAtLeast(0)
                val after = when (txType) {
                    ConsumableTxType.IN -> before + quantity
                    ConsumableTxType.OUT -> {
                        if (quantity > before) {
                            throw IllegalStateException(
                                "Pemakaian ($quantity ${current.unit}) melebihi stok tersedia ($before ${current.unit})."
                            )
                        }
                        before - quantity
                    }
                }
                tx.update(
                    itemRef,
                    mapOf(
                        "currentStock" to after,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val log = ConsumableTransaction(
                    consumableId = consumableId,
                    consumableName = current.name,
                    labId = current.labId,
                    majorId = current.majorId,
                    majorCode = current.majorCode,
                    txType = txType.code,
                    quantity = quantity,
                    beforeStock = before,
                    afterStock = after,
                    purposeOrSource = purposeOrSource.trim(),
                    actorId = actorId,
                    actorName = actorName.ifBlank { "Staf Lab" }
                )
                tx.set(logRef, log.toCreateMap(FieldValue.serverTimestamp()))
                after
            }.await()
            Result.success(newStock)
        } catch (e: Exception) {
            Log.e("ConsumableRepo", "Failed recording consumable transaction", e)
            Result.failure(e)
        }
    }

    suspend fun deleteConsumable(consumableId: String): Result<Unit> {
        return try {
            require(consumableId.isNotBlank()) { "ID bahan tidak valid." }
            consumablesCol.document(consumableId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ConsumableRepo", "Failed deleting consumable", e)
            Result.failure(e)
        }
    }
}
