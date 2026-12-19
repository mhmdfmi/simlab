package com.example.data.repository.shared

import android.util.Log
import com.example.data.model.shared.Lab
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicLong

/**
 * Helper akses query Firestore untuk menghindari limit 10 item pada operator `whereIn`,
 * menyelesaikan metadata jurusan, dan mengekstrak pesan error Firestore secara akurat.
 */
object FirestoreQueryUtils {

    private val tokenRefreshMutex = Mutex()
    private val lastTokenRefreshAtMs = AtomicLong(0L)
    private const val TOKEN_REFRESH_COOLDOWN_MS = 3_000L

    private suspend fun refreshTokenCoalesced(): Boolean {
        return tokenRefreshMutex.withLock {
            val now = System.currentTimeMillis()
            if (now - lastTokenRefreshAtMs.get() < TOKEN_REFRESH_COOLDOWN_MS) {
                return@withLock true
            }
            lastTokenRefreshAtMs.set(now)
            runCatching {
                Firebase.auth.currentUser?.getIdToken(true)?.await()
                true
            }.getOrDefault(false)
        }
    }

    fun unwrapFirestoreException(error: Throwable?): FirebaseFirestoreException? {
        var cursor: Throwable? = error
        var depth = 0
        while (cursor != null && depth < 8) {
            if (cursor is FirebaseFirestoreException) {
                return cursor
            }
            cursor = cursor.cause
            depth++
        }
        return null
    }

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

    private val TRANSIENT_CODES = setOf(
        FirebaseFirestoreException.Code.UNAVAILABLE,
        FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
        FirebaseFirestoreException.Code.ABORTED,
        FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED,
        FirebaseFirestoreException.Code.UNKNOWN
    )

    private val AUTH_PROPAGATION_CODES = setOf(
        FirebaseFirestoreException.Code.PERMISSION_DENIED,
        FirebaseFirestoreException.Code.UNAUTHENTICATED
    )

    private const val MAX_AUTH_PROPAGATION_RETRIES = 2L

    fun isTransientFirestoreError(error: Throwable): Boolean {
        val (category, _) = CloudSyncMonitor.classifyFirestoreError(error)
        return category == SyncErrorCategory.UNAVAILABLE || category == SyncErrorCategory.NETWORK
    }

    suspend fun getDocumentServerOrTransientCache(
        docRef: com.google.firebase.firestore.DocumentReference,
        logTag: String,
        documentPath: String = docRef.path
    ): com.google.firebase.firestore.DocumentSnapshot {
        return try {
            docRef.get(com.google.firebase.firestore.Source.SERVER).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            if (isTransientFirestoreError(e)) {
                Log.w(logTag, "Server unreachable ($codeName) membaca $documentPath, fallback ke cache lokal.")
                docRef.get(com.google.firebase.firestore.Source.CACHE).await()
            } else {
                Log.w(logTag, "Gagal membaca $documentPath [code=$codeName, category=$category, op=GET]: ${e.message}")
                throw e
            }
        }
    }

    suspend fun getQueryServerOrFallback(
        query: Query,
        logTag: String,
        operationDesc: String = "query"
    ): QuerySnapshot {
        return try {
            query.get(com.google.firebase.firestore.Source.SERVER).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            Log.w(
                logTag,
                "Server read gagal [$operationDesc, code=$codeName, cat=$category]; fallback ke default: ${e.message}"
            )
            query.get().await()
        }
    }

    suspend fun getQueryServerOrNull(
        query: Query,
        logTag: String,
        operationDesc: String = "query"
    ): QuerySnapshot? {
        return try {
            query.get(com.google.firebase.firestore.Source.SERVER).await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(e)
            Log.w(
                logTag,
                "Server read dibatalkan aman [$operationDesc, code=$codeName, cat=$category]: ${e.message}"
            )
            null
        }
    }

    fun <T> Flow<T>.safeObserve(
        fallback: T,
        logTag: String,
        maxRetries: Long = 3L,
        reportToSyncMonitor: Boolean = true,
        isAuthenticatedProvider: () -> Boolean = { CloudSyncMonitor.isSessionCurrentlyAuthenticated() },
        tokenRefreshAction: suspend () -> Boolean = { refreshTokenCoalesced() },
        onError: ((Throwable) -> Unit)? = null
    ): Flow<T> = flow {
        val capturedSessionEpoch = CloudSyncMonitor.currentSessionEpoch()
        val monitored = this@safeObserve
            .onEach {
                if (reportToSyncMonitor && CloudSyncMonitor.hasStreamError(logTag)) {
                    CloudSyncMonitor.reportStreamRecovered(logTag)
                }
            }
            .retryWhen { cause, attempt ->
                if (!currentCoroutineContext().isActive) return@retryWhen false
                val firestoreError = unwrapFirestoreException(cause)
                if (cause is CancellationException && firestoreError == null) {
                    return@retryWhen false
                }
                if (!isAuthenticatedProvider()) {
                    return@retryWhen false
                }
                val code = firestoreError?.code
                if (code in AUTH_PROPAGATION_CODES && attempt < MAX_AUTH_PROPAGATION_RETRIES) {
                    Log.w(
                        logTag,
                        "Auth/permission race pada listener Firestore (attempt ${attempt + 1}/$MAX_AUTH_PROPAGATION_RETRIES, code=${code?.name}); menyegarkan token..."
                    )
                    tokenRefreshAction()
                    val backoffMs = if (attempt == 0L) 250L else 750L
                    delay(backoffMs)
                    true
                } else if (attempt < maxRetries && code in TRANSIENT_CODES) {
                    val backoffMs = (1_000L * (1L shl attempt.toInt().coerceAtMost(4))).coerceAtMost(15_000L)
                    Log.w(logTag, "Transient Firestore error (attempt ${attempt + 1}/$maxRetries, code=${code?.name}): ${cause.message}")
                    delay(backoffMs)
                    true
                } else {
                    false
                }
            }
            .catch { error ->
                currentCoroutineContext().ensureActive()
                val firestoreError = unwrapFirestoreException(error)
                if (error is CancellationException && firestoreError == null) {
                    throw error
                }
                val reportedError = firestoreError ?: error
                val authenticated = isAuthenticatedProvider()
                val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(reportedError)
                if (!authenticated && category.isAuthOrPermission) {
                    Log.d(logTag, "Listener Firestore berhenti aman saat sesi berakhir [code=$codeName]: ${reportedError.message}")
                } else {
                    Log.w(logTag, "Listener Firestore berhenti aman [source=$logTag, code=$codeName, cat=$category, op=LISTEN]: ${reportedError.message}")
                    if (reportToSyncMonitor && authenticated) {
                        CloudSyncMonitor.reportServerError(
                            error = reportedError,
                            expectedSessionEpoch = capturedSessionEpoch,
                            sourceKey = logTag,
                            operation = "LISTEN"
                        )
                    }
                }
                onError?.invoke(reportedError)
                emit(fallback)
            }
        emitAll(monitored)
    }

    fun <T> Flow<List<T>>.safeFirestoreList(
        logTag: String,
        maxRetries: Long = 3L,
        reportToSyncMonitor: Boolean = true,
        onError: ((Throwable) -> Unit)? = null
    ): Flow<List<T>> = safeObserve(
        fallback = emptyList(),
        logTag = logTag,
        maxRetries = maxRetries,
        reportToSyncMonitor = reportToSyncMonitor,
        onError = onError
    )

    fun <T> observeChunkedLabField(
        collection: CollectionReference,
        fieldName: String = "labId",
        labCodes: List<String>,
        mapper: (QuerySnapshot) -> List<T>,
        logTag: String,
        orderByDescField: String? = null,
        limitPerChunk: Long? = null,
        reportToSyncMonitor: Boolean = true,
        onError: ((Throwable) -> Unit)? = null
    ): Flow<List<T>> {
        val cleanCodes = labCodes.filter { it.isNotBlank() }.distinct()
        if (cleanCodes.isEmpty()) return flowOf(emptyList())

        val flows: List<Flow<List<T>>> = cleanCodes.chunked(10).map { chunk ->
            var query: Query = if (chunk.size == 1) {
                collection.whereEqualTo(fieldName, chunk.first())
            } else {
                collection.whereIn(fieldName, chunk)
            }
            if (!orderByDescField.isNullOrBlank()) {
                query = query.orderBy(orderByDescField, Query.Direction.DESCENDING)
            }
            if (limitPerChunk != null && limitPerChunk > 0L) {
                query = query.limit(limitPerChunk)
            }
            query.snapshots()
                .map(mapper)
                .safeFirestoreList(
                    logTag = "$logTag[$fieldName:${chunk.size}]",
                    reportToSyncMonitor = reportToSyncMonitor,
                    onError = onError
                )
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

    fun isMissingIndexError(error: Throwable): Boolean {
        val fsError = unwrapFirestoreException(error) ?: return false
        return fsError.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION &&
            fsError.message.orEmpty().contains("index", ignoreCase = true)
    }

    suspend fun getWithIndexFallback(
        primaryQuery: Query,
        fallbackQuery: Query,
        logTag: String
    ): QuerySnapshot {
        return try {
            primaryQuery.get().await()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (isMissingIndexError(e)) {
                Log.w(logTag, "Composite index belum aktif, fallback sementara ke query tanpa indeks komposit.")
                fallbackQuery.get().await()
            } else {
                throw e
            }
        }
    }

    suspend fun fetchActiveLoansForLab(
        db: FirebaseFirestore,
        labId: String,
        activeStatusCodes: Set<String>,
        logTag: String
    ): List<com.example.data.model.inventory.EquipmentLoan> {
        val loansCollection = db.collection("equipment_loans")
        val statusList = activeStatusCodes.filter { it.isNotBlank() }.distinct()
        val cleanLab = labId.trim()
        val baseQuery = if (cleanLab.isNotBlank()) loansCollection.whereEqualTo("labId", cleanLab) else loansCollection
        val primaryQuery = if (statusList.isNotEmpty()) baseQuery.whereIn("status", statusList) else baseQuery
        val snap = getWithIndexFallback(primaryQuery, baseQuery, logTag)
        return snap.toObjects(com.example.data.model.inventory.EquipmentLoan::class.java)
            .filter { it.status in activeStatusCodes }
    }

    suspend fun fetchOpenDamageReportsForAsset(
        db: FirebaseFirestore,
        labId: String,
        assetId: String,
        openStatusCodes: Set<String>,
        logTag: String
    ): List<com.example.data.model.inventory.DamageReport> {
        val reportsCollection = db.collection("damage_reports")
        val cleanLab = labId.trim()
        val cleanAsset = assetId.trim()
        val statusList = openStatusCodes.filter { it.isNotBlank() }.distinct()
        val fallbackByLab = if (cleanLab.isNotBlank()) reportsCollection.whereEqualTo("labId", cleanLab) else reportsCollection
        val primary = fallbackByLab
            .let { if (cleanAsset.isNotBlank()) it.whereEqualTo("assetId", cleanAsset) else it }
            .let { if (statusList.isNotEmpty()) it.whereIn("status", statusList) else it }
        val snap = getWithIndexFallback(primary, fallbackByLab, logTag)
        return snap.toObjects(com.example.data.model.inventory.DamageReport::class.java)
            .filter {
                (cleanAsset.isBlank() || it.assetId == cleanAsset) &&
                    it.status in openStatusCodes
            }
    }
}
