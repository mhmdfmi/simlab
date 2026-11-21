package com.example.data.repository

import android.util.Log
import com.example.data.model.Lab
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Helper akses query Firestore untuk menghindari limit 10 item pada operator `whereIn`,
 * menyelesaikan metadata jurusan, dan mengekstrak pesan error Firestore secara akurat.
 */
object FirestoreQueryUtils {

    fun unwrapFirestoreErrorMessage(error: Throwable, fallback: String): String {
        var cursor: Throwable? = error
        var depth = 0
        var lastUseful: String? = null
        while (cursor != null && depth < 8) {
            if (cursor is FirebaseFirestoreException) {
                val msg = cursor.localizedMessage?.trim()?.takeIf { it.isNotBlank() }
                return if (msg != null) "[${cursor.code.name}] $msg" else cursor.code.name
            }
            val msg = cursor.localizedMessage?.trim()
            if (!msg.isNullOrBlank() && msg != "Error getting Query snapshot") {
                lastUseful = msg
            }
            cursor = cursor.cause
            depth++
        }
        return lastUseful ?: error.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
    }

    data class LabScopeMeta(
        val majorId: String,
        val majorCode: String,
        val isSharedRoom: Boolean
    )

    fun <T> observeChunkedLabField(
        collection: CollectionReference,
        fieldName: String = "labId",
        labCodes: List<String>,
        mapper: (QuerySnapshot) -> List<T>,
        logTag: String,
        onError: ((Throwable) -> Unit)? = null
    ): Flow<List<T>> {
        val cleanCodes = labCodes.filter { it.isNotBlank() }.distinct()
        if (cleanCodes.isEmpty()) return flowOf(emptyList())

        val flows: List<Flow<List<T>>> = cleanCodes.chunked(10).map { chunk ->
            val query: Query = if (chunk.size == 1) {
                collection.whereEqualTo(fieldName, chunk.first())
            } else {
                collection.whereIn(fieldName, chunk)
            }
            query.snapshots()
                .map(mapper)
                .catch { error ->
                    Log.w(logTag, "Gagal memantau chunk $fieldName ($chunk): ${error.message}")
                    onError?.invoke(error)
                    throw error
                }
        }

        return if (flows.size == 1) {
            flows.first()
        } else {
            combine(flows) { arrays ->
                arrays.flatMap { it.asIterable() }
            }
        }
    }

    suspend fun resolveLabScopeMeta(
        db: FirebaseFirestore,
        labId: String
    ): LabScopeMeta {
        val cleanLab = labId.trim().uppercase()
        if (cleanLab.isBlank() || cleanLab == "ALL") {
            return LabScopeMeta(
                majorId = Lab.SHARED_MAJOR_ID,
                majorCode = Lab.SHARED_MAJOR_CODE,
                isSharedRoom = true
            )
        }
        val labSnap = db.collection("labs").document(cleanLab).get().await()
        val lab = labSnap.toObject(Lab::class.java)
            ?: throw IllegalStateException("Laboratorium '$cleanLab' tidak ditemukan di database.")
        if (!lab.isActive) {
            throw IllegalStateException("Laboratorium '${lab.name}' sedang dinonaktifkan.")
        }
        return LabScopeMeta(
            majorId = lab.effectiveMajorId(),
            majorCode = lab.effectiveMajorCode(),
            isSharedRoom = lab.isSharedRoom || lab.majorId == Lab.SHARED_MAJOR_ID
        )
    }
}
