package com.example.data.repository.reporting

import android.content.Context
import android.util.Log
import com.example.data.model.reporting.ReportVerificationRecord
import com.example.util.QrCodeUtils
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import com.example.data.repository.shared.FirestoreProvider

sealed interface DocumentVerificationLookupResult {
    data class Verified(
        val record: ReportVerificationRecord,
        val fromCache: Boolean,
        val normalizedQuery: String
    ) : DocumentVerificationLookupResult

    data class NotFound(
        val normalizedQuery: String
    ) : DocumentVerificationLookupResult
}

class ReportVerificationRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(FirestoreProvider.getFirestore(context))

    private val collection = db.collection(COLLECTION_NAME)

    suspend fun registerVerification(record: ReportVerificationRecord): Result<Unit> {
        return try {
            val cleanCode = record.verificationCode.trim().uppercase(Locale.ROOT)
            require(isValidVerificationCode(cleanCode)) {
                "Kode verifikasi dokumen tidak valid."
            }
            val cleanDocNo = record.docNo.trim().take(80)
            require(cleanDocNo.isNotEmpty()) {
                "Nomor dokumen wajib diisi."
            }
            val cleanType = record.reportType.trim().uppercase(Locale.ROOT)
            require(cleanType in VALID_REPORT_TYPES) {
                "Jenis laporan verifikasi tidak valid."
            }
            val cleanFormat = record.format.trim().uppercase(Locale.ROOT)
            require(cleanFormat == "PDF" || cleanFormat == "DOCX") {
                "Format dokumen verifikasi tidak valid."
            }
            val cleanSha = record.fileSha256.trim().lowercase(Locale.ROOT)
            require(cleanSha.length == 64) {
                "Checksum SHA-256 dokumen tidak valid."
            }
            val cleanUid = record.issuedByUid.trim().take(128)
            require(cleanUid.isNotEmpty()) {
                "Identitas penerbit dokumen wajib diisi."
            }

            val payload = linkedMapOf<String, Any>(
                "verificationCode" to cleanCode,
                "docNo" to cleanDocNo,
                "reportType" to cleanType,
                "format" to cleanFormat,
                "fileName" to record.fileName.trim().take(140),
                "fileSha256" to cleanSha,
                "labId" to record.labId.trim().take(40),
                "labName" to record.labName.trim().take(100),
                "majorId" to record.majorId.trim().take(60),
                "majorCode" to record.majorCode.trim().take(30),
                "title" to record.title.trim().take(180),
                "issuedByUid" to cleanUid,
                "issuedByName" to record.issuedByName.trim().take(120),
                "issuedByRole" to record.issuedByRole.trim().take(40),
                "issuedAtMs" to record.issuedAtMs.coerceAtLeast(0L),
                "signerSummary" to record.signerSummary.trim().take(240),
                "itemCount" to record.itemCount.coerceAtLeast(0),
                "createdAt" to FieldValue.serverTimestamp()
            )
            FirestoreProvider.awaitOnlineOrQueued(collection.document(cleanCode).set(payload))
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Gagal mendaftarkan kode verifikasi dokumen", e)
            Result.failure(e)
        }
    }

    suspend fun verifyDocument(rawInput: String): Result<DocumentVerificationLookupResult> {
        val parsed = QrCodeUtils.parseDocQrPayload(rawInput)
        val normalizedDisplay = parsed.verificationCode
            ?: parsed.docNo
            ?: parsed.raw
        if (normalizedDisplay.isBlank()) {
            return Result.failure(IllegalArgumentException("Masukkan kode verifikasi atau nomor dokumen."))
        }

        return try {
            var lastUnavailableError: Exception? = null

            val candidateCode = parsed.verificationCode
            if (!candidateCode.isNullOrBlank() && isValidVerificationCode(candidateCode)) {
                val directResult = fetchByCode(candidateCode)
                if (directResult.record != null) {
                    return Result.success(
                        DocumentVerificationLookupResult.Verified(
                            record = directResult.record,
                            fromCache = directResult.fromCache,
                            normalizedQuery = candidateCode
                        )
                    )
                }
                if (directResult.unavailableError != null) {
                    lastUnavailableError = directResult.unavailableError
                } else if (parsed.docNo.isNullOrBlank()) {
                    return Result.success(DocumentVerificationLookupResult.NotFound(candidateCode))
                }
            }

            val docNoCandidates = listOfNotNull(
                parsed.docNo?.trim()?.takeIf { it.isNotEmpty() },
                parsed.docNo?.trim()?.uppercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
            ).distinct()

            for (docNo in docNoCandidates) {
                val queryResult = fetchByDocNo(docNo)
                if (queryResult.record != null) {
                    return Result.success(
                        DocumentVerificationLookupResult.Verified(
                            record = queryResult.record,
                            fromCache = queryResult.fromCache,
                            normalizedQuery = docNo
                        )
                    )
                }
                if (queryResult.unavailableError != null) {
                    lastUnavailableError = queryResult.unavailableError
                }
            }

            if (lastUnavailableError != null) {
                return Result.failure(
                    IllegalStateException(
                        "Server verifikasi tidak dapat dijangkau dan dokumen belum tersimpan di cache lokal.",
                        lastUnavailableError
                    )
                )
            }
            Result.success(DocumentVerificationLookupResult.NotFound(normalizedDisplay))
        } catch (e: Exception) {
            Log.e(TAG, "Gagal memverifikasi dokumen", e)
            Result.failure(e)
        }
    }

    private data class LookupOutcome(
        val record: ReportVerificationRecord? = null,
        val fromCache: Boolean = false,
        val unavailableError: Exception? = null
    )

    private suspend fun fetchByCode(code: String): LookupOutcome {
        return try {
            val serverSnap = collection.document(code).get(Source.SERVER).await()
            if (serverSnap.exists()) {
                val record = serverSnap.toObject(ReportVerificationRecord::class.java)
                LookupOutcome(record = record, fromCache = serverSnap.metadata.isFromCache)
            } else {
                LookupOutcome()
            }
        } catch (e: Exception) {
            if (!isUnavailableException(e)) throw e
            val cacheSnap = runCatching { collection.document(code).get(Source.CACHE).await() }.getOrNull()
            if (cacheSnap != null && cacheSnap.exists()) {
                LookupOutcome(
                    record = cacheSnap.toObject(ReportVerificationRecord::class.java),
                    fromCache = true
                )
            } else {
                LookupOutcome(unavailableError = e)
            }
        }
    }

    private suspend fun fetchByDocNo(docNo: String): LookupOutcome {
        return try {
            val serverQuery = collection
                .whereEqualTo("docNo", docNo)
                .limit(10)
                .get(Source.SERVER)
                .await()
            val best = serverQuery.documents
                .mapNotNull { it.toObject(ReportVerificationRecord::class.java) }
                .maxByOrNull { it.issuedAtMs }
            if (best != null) {
                LookupOutcome(record = best, fromCache = serverQuery.metadata.isFromCache)
            } else {
                LookupOutcome()
            }
        } catch (e: Exception) {
            if (!isUnavailableException(e)) throw e
            val cacheQuery = runCatching {
                collection
                    .whereEqualTo("docNo", docNo)
                    .limit(10)
                    .get(Source.CACHE)
                    .await()
            }.getOrNull()
            val best = cacheQuery?.documents
                ?.mapNotNull { it.toObject(ReportVerificationRecord::class.java) }
                ?.maxByOrNull { it.issuedAtMs }
            if (best != null) {
                LookupOutcome(record = best, fromCache = true)
            } else {
                LookupOutcome(unavailableError = e)
            }
        }
    }

    private fun isUnavailableException(e: Exception): Boolean {
        val ffe = e as? FirebaseFirestoreException ?: return false
        return ffe.code == FirebaseFirestoreException.Code.UNAVAILABLE
    }

    companion object {
        private const val TAG = "ReportVerificationRepo"
        const val COLLECTION_NAME = "report_verifications"
        val VALID_REPORT_TYPES: Set<String> = com.example.report.shared.ReportType.entries.map { it.code }.toSet()
        private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        private const val CODE_RANDOM_LEN = 8
        private val CODE_REGEX = Regex("^SLV-[A-Z0-9]{6,16}$")
        private val SECURE_RANDOM = SecureRandom()

        fun generateVerificationCode(): String {
            val sb = StringBuilder(4 + CODE_RANDOM_LEN)
            sb.append("SLV-")
            repeat(CODE_RANDOM_LEN) {
                sb.append(CODE_ALPHABET[SECURE_RANDOM.nextInt(CODE_ALPHABET.length)])
            }
            return sb.toString()
        }

        fun isValidVerificationCode(code: String): Boolean {
            return CODE_REGEX.matches(code.trim().uppercase(Locale.ROOT))
        }

        fun computeSha256Hex(bytes: ByteArray): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            return digest.joinToString("") { "%02x".format(it) }
        }

        suspend fun computeSha256Hex(file: File): String = withContext(Dispatchers.IO) {
            val md = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(8192)
            FileInputStream(file).use { fis ->
                var read = fis.read(buffer)
                while (read != -1) {
                    md.update(buffer, 0, read)
                    read = fis.read(buffer)
                }
            }
            md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
