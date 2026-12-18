package com.example.data.repository.reporting

import android.content.Context
import android.util.Base64
import android.util.Log
import com.example.data.model.reporting.ReportSignature
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import com.example.data.repository.shared.FirestoreProvider

class ReportSignatureRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val collection = db.collection("report_signatures")

    fun observe(uid: String): Flow<ReportSignature?> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return flowOf(null)
        return collection.document(cleanUid)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null else snap.toObject(ReportSignature::class.java)
            }
            .catch { error ->
                Log.w(TAG, "Gagal memantau report_signatures/$cleanUid: ${error.message}")
                emit(null)
            }
    }

    suspend fun get(uid: String): ReportSignature? {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return null
        return try {
            val snap = collection.document(cleanUid).get().await()
            if (!snap.exists()) null else snap.toObject(ReportSignature::class.java)
        } catch (e: Exception) {
            Log.w(TAG, "Gagal membaca report_signatures/$cleanUid: ${e.message}")
            try {
                val cached = collection.document(cleanUid).get(Source.CACHE).await()
                if (!cached.exists()) null else cached.toObject(ReportSignature::class.java)
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun save(
        uid: String,
        name: String,
        nip: String,
        role: String,
        pngBytes: ByteArray,
        widthPx: Int,
        heightPx: Int,
        allowReportUse: Boolean
    ): Result<Unit> {
        return try {
            val cleanUid = uid.trim()
            require(cleanUid.isNotBlank()) { "UID pengguna tidak valid." }
            require(pngBytes.isNotEmpty()) { "Gambar tanda tangan kosong." }
            require(pngBytes.size <= MAX_PNG_BYTES) {
                "Ukuran gambar tanda tangan melebihi batas 60 KB (${pngBytes.size / 1024} KB)."
            }
            require(widthPx in 1..MAX_WIDTH_PX && heightPx in 1..MAX_HEIGHT_PX) {
                "Dimensi gambar tanda tangan harus berada dalam batas ${MAX_WIDTH_PX}x${MAX_HEIGHT_PX} px."
            }
            val encoded = Base64.encodeToString(pngBytes, Base64.NO_WRAP)
            require(encoded.length in MIN_BASE64_CHARS..MAX_BASE64_CHARS) {
                "Data gambar tanda tangan tidak valid untuk disimpan."
            }

            val payload = linkedMapOf<String, Any>(
                "uid" to cleanUid,
                "name" to name.trim().take(120),
                "nip" to nip.trim().take(50),
                "role" to role.trim().take(40),
                "signatureBase64" to encoded,
                "widthPx" to widthPx,
                "heightPx" to heightPx,
                "allowReportUse" to allowReportUse,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            FirestoreProvider.awaitOnlineOrQueued(collection.document(cleanUid).set(payload))
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menyimpan tanda tangan laporan", e)
            Result.failure(e)
        }
    }

    suspend fun setAllowReportUse(uid: String, allow: Boolean): Result<Unit> {
        return try {
            val cleanUid = uid.trim()
            require(cleanUid.isNotBlank()) { "UID pengguna tidak valid." }
            FirestoreProvider.awaitOnlineOrQueued(
                collection.document(cleanUid).update(
                    mapOf(
                        "allowReportUse" to allow,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mengubah izin cetak tanda tangan", e)
            Result.failure(e)
        }
    }

    suspend fun delete(uid: String): Result<Unit> {
        return try {
            val cleanUid = uid.trim()
            require(cleanUid.isNotBlank()) { "UID pengguna tidak valid." }
            FirestoreProvider.awaitOnlineOrQueued(collection.document(cleanUid).delete())
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal menghapus tanda tangan laporan", e)
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "ReportSignatureRepo"
        const val MAX_PNG_BYTES = 60 * 1024
        const val MAX_WIDTH_PX = 600
        const val MAX_HEIGHT_PX = 300
        const val MIN_BASE64_CHARS = 100
        const val MAX_BASE64_CHARS = 90_000
    }
}
