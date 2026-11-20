package com.example.data.repository

import com.google.firebase.Timestamp
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await

/**
 * Helper penomoran kode inventaris berurut per laboratorium (`AST-<LAB>-001`, `002`, ...)
 * dengan dukungan reuse celah kosong serta perapihan otomatis saat aset dihapus/dipindah.
 */
internal object InventoryCodeHelper {

    fun cleanLabCode(labId: String): String =
        labId.trim().uppercase().ifBlank { "LAB" }

    fun codePattern(labId: String): Regex {
        val cleanLab = cleanLabCode(labId)
        return Regex("^AST-${Regex.escape(cleanLab)}-(\\d+)$", RegexOption.IGNORE_CASE)
    }

    fun parseLabAssetSequence(labId: String, code: String): Int? =
        codePattern(labId).matchEntire(code.trim())?.groupValues?.getOrNull(1)?.toIntOrNull()

    fun formatLabAssetCode(labId: String, sequence: Int): String {
        val cleanLab = cleanLabCode(labId)
        val seq = sequence.coerceAtLeast(1)
        return "AST-$cleanLab-${seq.toString().padStart(3, '0')}"
    }

    /**
     * Menghitung kode berikutnya untuk lab tertentu dengan mengisi celah nomor terkecil
     * yang belum terpakai mulai dari `001`.
     */
    fun computeNextAssetCode(labId: String, existingCodes: Iterable<String>): String {
        val usedNumbers = existingCodes.mapNotNull { code ->
            parseLabAssetSequence(labId, code)?.takeIf { it > 0 }
        }.toSet()
        var candidate = 1
        while (candidate in usedNumbers) {
            candidate++
        }
        return formatLabAssetCode(labId, candidate)
    }

    /**
     * Merencanakan perapihan urutan kode untuk seluruh aset berpola `AST-<LAB>-NNN`
     * pada suatu laboratorium agar rapat kembali (misal 002 -> 001, 003 -> 002).
     * Kode kustom di luar pola standar dibiarkan tetap utuh.
     */
    fun planCompactedCodeUpdates(
        labId: String,
        snapshots: List<DocumentSnapshot>
    ): List<Pair<DocumentReference, String>> {
        data class IndexedDoc(
            val snap: DocumentSnapshot,
            val currentCode: String,
            val currentSeq: Int,
            val createdAtSeconds: Long
        )

        val matched = snapshots.mapNotNull { snap ->
            val currentCode = snap.getString("code").orEmpty().trim()
            val seq = parseLabAssetSequence(labId, currentCode) ?: return@mapNotNull null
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
            val targetCode = formatLabAssetCode(labId, index + 1)
            if (entry.currentCode == targetCode) {
                null
            } else {
                entry.snap.reference to targetCode
            }
        }
    }

    suspend fun reindexLabAssetCodes(
        db: FirebaseFirestore,
        assetsCollection: CollectionReference,
        labId: String
    ): Int {
        val cleanLab = labId.trim().uppercase()
        if (cleanLab.isBlank() || cleanLab == "ALL") return 0

        val docs = try {
            assetsCollection.whereEqualTo("labId", cleanLab).get(Source.SERVER).await().documents
        } catch (_: Exception) {
            assetsCollection.whereEqualTo("labId", cleanLab).get().await().documents
        }
        val updates = planCompactedCodeUpdates(cleanLab, docs)
        if (updates.isEmpty()) return 0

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
            }
            batch.commit().await()
        }
        return updates.size
    }
}
