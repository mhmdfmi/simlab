package com.example.data.repository.inventory

import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import com.example.data.repository.governance.SystemPoliciesRepository

/**
 * Helper penomoran kode inventaris berurut per laboratorium (`AST-<LAB>-001`, `002`, ...)
 * dengan dukungan reuse celah kosong. Kode aset yang sudah terbit dipertahankan permanen
 * agar stiker QR tercetak tidak pernah berubah.
 */
internal object InventoryCodeHelper {

    fun cleanLabCode(labId: String): String =
        labId.trim().uppercase().ifBlank { "LAB" }

    fun cleanPrefix(prefix: String?, fallback: String = "AST"): String =
        SystemPoliciesRepository.sanitizePrefix(prefix, fallback)

    fun codePattern(labId: String, prefix: String = "AST"): Regex {
        val cleanLab = cleanLabCode(labId)
        val pfx = cleanPrefix(prefix)
        return Regex("^${Regex.escape(pfx)}-${Regex.escape(cleanLab)}-(\\d+)$", RegexOption.IGNORE_CASE)
    }

    fun parseLabAssetSequence(labId: String, code: String, prefix: String = "AST"): Int? =
        codePattern(labId, prefix).matchEntire(code.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: if (!prefix.equals("AST", ignoreCase = true)) {
                codePattern(labId, "AST").matchEntire(code.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()
            } else {
                null
            }

    fun formatLabAssetCode(labId: String, sequence: Int, prefix: String = "AST"): String {
        val cleanLab = cleanLabCode(labId)
        val pfx = cleanPrefix(prefix)
        val seq = sequence.coerceAtLeast(1)
        return "$pfx-$cleanLab-${seq.toString().padStart(3, '0')}"
    }

    /**
     * Menghitung kode berikutnya untuk lab tertentu dengan mengisi celah nomor terkecil
     * yang belum terpakai mulai dari `001`.
     */
    fun computeNextAssetCode(
        labId: String,
        existingCodes: Iterable<String>,
        prefix: String = "AST"
    ): String {
        val usedNumbers = existingCodes.mapNotNull { code ->
            parseLabAssetSequence(labId, code, prefix)?.takeIf { it > 0 }
        }.toSet()
        var candidate = 1
        while (candidate in usedNumbers) {
            candidate++
        }
        return formatLabAssetCode(labId, candidate, prefix)
    }

    /**
     * Merencanakan perapihan urutan kode untuk seluruh aset berpola `<PREFIX>-<LAB>-NNN`
     * pada suatu laboratorium agar rapat kembali (misal 002 -> 001, 003 -> 002).
     * Kode kustom di luar pola standar dibiarkan tetap utuh.
     */
    fun planCompactedCodeUpdates(
        labId: String,
        snapshots: List<DocumentSnapshot>,
        prefix: String = "AST"
    ): List<Pair<DocumentReference, String>> {
        data class IndexedDoc(
            val snap: DocumentSnapshot,
            val currentCode: String,
            val currentSeq: Int,
            val createdAtSeconds: Long
        )

        val matched = snapshots.mapNotNull { snap ->
            val currentCode = snap.getString("code").orEmpty().trim()
            val seq = parseLabAssetSequence(labId, currentCode, prefix) ?: return@mapNotNull null
            val createdAt = (snap.get("createdAt") as? Timestamp)?.seconds ?: Long.MAX_VALUE
            IndexedDoc(
                snap = snap,
                currentCode = currentCode,
                currentSeq = seq,
                createdAtSeconds = createdAt
            )
        }.sortedWith(
            compareBy<IndexedDoc>({ it.currentSeq }, { it.createdAtSeconds }, { it.snap.id })
        )

        return matched.mapIndexedNotNull { index, entry ->
            val targetCode = formatLabAssetCode(labId, index + 1, prefix)
            if (entry.currentCode == targetCode) {
                null
            } else {
                entry.snap.reference to targetCode
            }
        }
    }

    suspend fun syncAssetReferences(
        db: FirebaseFirestore,
        labId: String,
        updatesByAssetId: Map<String, Pair<String, String>>
    ) {
        if (updatesByAssetId.isEmpty()) return
        val cleanLab = labId.trim()
        if (cleanLab.isBlank() || cleanLab.equals("ALL", ignoreCase = true)) return

        val pendingUpdates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()

        // 1. Sync Damage Reports
        runCatching {
            val reports = db.collection("damage_reports")
                .whereEqualTo("labId", cleanLab)
                .get()
                .await()
                .documents
            reports.forEach { doc ->
                val assetId = doc.getString("assetId").orEmpty()
                val (_, newName) = updatesByAssetId[assetId] ?: return@forEach
                val currentName = doc.getString("assetName").orEmpty()
                if (newName.isNotBlank() && currentName != newName) {
                    pendingUpdates.add(
                        doc.reference to mapOf(
                            "assetName" to newName,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }
        }

        // 2. Sync Maintenance Tasks
        runCatching {
            val tasks = db.collection("maintenance_tasks")
                .whereEqualTo("labId", cleanLab)
                .get()
                .await()
                .documents
            tasks.forEach { doc ->
                val assetId = doc.getString("assetId").orEmpty()
                val (newCode, newName) = updatesByAssetId[assetId] ?: return@forEach
                val currentCode = doc.getString("assetCode").orEmpty()
                val currentName = doc.getString("assetName").orEmpty()
                if ((newCode.isNotBlank() && currentCode != newCode) || (newName.isNotBlank() && currentName != newName)) {
                    val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                    if (newCode.isNotBlank()) map["assetCode"] = newCode
                    if (newName.isNotBlank()) map["assetName"] = newName
                    pendingUpdates.add(doc.reference to map)
                }
            }
        }

        // 3. Sync Workstation Units
        runCatching {
            val workstations = db.collection("asset_workstations")
                .whereEqualTo("labId", cleanLab)
                .get()
                .await()
                .documents
            workstations.forEach { doc ->
                val assetId = doc.getString("assetId").orEmpty()
                val (newCode, newName) = updatesByAssetId[assetId] ?: return@forEach
                val currentCode = doc.getString("assetCode").orEmpty()
                val currentName = doc.getString("assetName").orEmpty()
                if ((newCode.isNotBlank() && currentCode != newCode) || (newName.isNotBlank() && currentName != newName)) {
                    val map = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
                    if (newCode.isNotBlank()) map["assetCode"] = newCode
                    if (newName.isNotBlank()) map["assetName"] = newName
                    pendingUpdates.add(doc.reference to map)
                }
            }
        }

        for (chunk in pendingUpdates.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { (ref, map) ->
                batch.update(ref, map)
            }
            batch.commit().await()
        }
    }

    @Deprecated("Kode aset dipertahankan permanen agar stiker QR tercetak tetap valid.")
    suspend fun reindexLabAssetCodes(
        db: FirebaseFirestore,
        assetsCollection: CollectionReference,
        labId: String,
        prefix: String = "AST"
    ): Int {
        val cleanLab = labId.trim().uppercase()
        if (cleanLab.isBlank() || cleanLab == "ALL") return 0

        val docs = try {
            assetsCollection.whereEqualTo("labId", cleanLab).get(Source.SERVER).await().documents
        } catch (_: Exception) {
            assetsCollection.whereEqualTo("labId", cleanLab).get().await().documents
        }
        val updates = planCompactedCodeUpdates(cleanLab, docs, prefix)
        if (updates.isEmpty()) return 0

        val docsById = docs.associateBy { it.id }
        val refUpdatesByAssetId = mutableMapOf<String, Pair<String, String>>()

        for (chunk in updates.chunked(400)) {
            val batch = db.batch()
            chunk.forEach { (ref, newCode) ->
                batch.set(
                    ref,
                    mapOf(
                        "code" to newCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                val name = docsById[ref.id]?.getString("name").orEmpty().trim()
                refUpdatesByAssetId[ref.id] = newCode to name
            }
            batch.commit().await()
        }

        syncAssetReferences(db, cleanLab, refUpdatesByAssetId)
        return updates.size
    }
}
