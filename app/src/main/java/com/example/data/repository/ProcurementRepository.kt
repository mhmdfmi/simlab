package com.example.data.repository

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.example.data.model.ProcurementItem
import com.example.data.model.ProcurementItemDecision
import com.example.data.model.ProcurementPriority
import com.example.data.model.ProcurementRequest
import com.example.data.model.ProcurementStage
import com.example.data.model.ProcurementStageState
import com.example.data.model.ProcurementStatus
import com.example.data.model.ProcurementTimelineEntry
import com.example.data.model.UserProfile
import com.example.data.repository.FirestoreQueryUtils.safeFirestoreList
import com.example.domain.ProcurementWorkflow
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@OptIn(ExperimentalCoroutinesApi::class)
class ProcurementRepository @VisibleForTesting internal constructor(
    private val db: FirebaseFirestore,
    private val auditRepository: AuditRepository? = null,
    private val authVerifier: () -> VerifiedCallerAuth? = { defaultVerifiedCallerAuth() },
    private val firebaseAuthInitializedCheck: () -> Boolean = { isDefaultFirebaseAppInitialized() }
) {
    @VisibleForTesting
    internal data class VerifiedCallerAuth(
        val uid: String,
        val email: String,
        val isEmailVerified: Boolean
    )

    constructor(
        db: FirebaseFirestore,
        auditRepository: AuditRepository? = null
    ) : this(
        db = db,
        auditRepository = auditRepository,
        authVerifier = { defaultVerifiedCallerAuth() },
        firebaseAuthInitializedCheck = { isDefaultFirebaseAppInitialized() }
    )

    constructor(context: Context) : this(
        db = FirestoreProvider.getFirestore(context),
        auditRepository = AuditRepository(FirestoreProvider.getFirestore(context), context.applicationContext)
    )

    private val collection = db.collection("procurement_requests")

    internal fun canExecuteGlobalProcurementQuery(profile: UserProfile? = null): Boolean {
        if (profile != null && (!profile.isActiveApproved || profile.banned)) {
            return false
        }
        val callerAuth = authVerifier()
        if (callerAuth != null) {
            if (profile != null && profile.id.isNotBlank() && profile.id != callerAuth.uid) {
                return false
            }
            if (!callerAuth.isEmailVerified || !UserProfile.isPermanentCreatorEmailAddress(callerAuth.email)) {
                return false
            }
            if (profile != null && profile.isAuthTokenVerified && !profile.hasVerifiedGlobalCreatorToken) {
                return false
            }
            return true
        }
        if (firebaseAuthInitializedCheck()) {
            // FirebaseAuth is active but no user is signed in -> deny global query.
            return false
        }
        // Pure unit-test fallback (no FirebaseApp initialized): still require explicit verified token metadata,
        // NEVER trust unverified Firestore email or standalone @get:Exclude hasSysadminClaim.
        return profile?.hasVerifiedGlobalCreatorToken == true
    }

    private fun permissionDeniedGlobalFlow(sourceKey: String): Flow<List<ProcurementRequest>> {
        return flow<List<ProcurementRequest>> {
            throw FirebaseFirestoreException(
                "PERMISSION_DENIED: Global procurement read requires verified Permanent Creator Auth token.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        }.safeFirestoreList(logTag = sourceKey, maxRetries = 0L)
    }

    fun observeByLabs(
        labIds: List<String>,
        limitPerChunk: Long = 150L
    ): Flow<List<ProcurementRequest>> {
        val clean = normalizeScopedLabIds(labIds)
        if (clean.isEmpty()) return flowOf(emptyList())
        return FirestoreQueryUtils.observeChunkedLabField(
            collection = collection,
            labCodes = clean,
            mapper = { snap -> snap.toObjects(ProcurementRequest::class.java) },
            logTag = "ProcurementRepo",
            orderByDescField = "createdAt",
            limitPerChunk = limitPerChunk
        ).map { sortRequestsDesc(it) }
    }

    fun observeAwaitingScreening(limitCount: Long = 200L): Flow<List<ProcurementRequest>> {
        return observeGuardedGlobalQuery(sourceKey = "ProcurementRepo_AwaitingScreen") {
            collection
                .whereEqualTo("status", ProcurementStatus.APPROVED.code)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
                .safeFirestoreList("ProcurementRepo_AwaitingScreen")
        }
    }

    fun observeScreened(limitCount: Long = 200L): Flow<List<ProcurementRequest>> {
        return observeGuardedGlobalQuery(sourceKey = "ProcurementRepo_Screened") {
            collection
                .whereEqualTo("status", ProcurementStatus.SCREENED.code)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
                .safeFirestoreList("ProcurementRepo_Screened")
        }
    }

    fun observeCreatedBy(uid: String, limitCount: Long = 100L): Flow<List<ProcurementRequest>> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return flowOf(emptyList())
        return collection
            .whereEqualTo("createdBy", cleanUid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limitCount)
            .snapshots()
            .map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
            .safeFirestoreList("ProcurementRepo_ByOwner")
    }

    fun observeRecentForCreator(limitCount: Long = 200L): Flow<List<ProcurementRequest>> {
        return observeGuardedGlobalQuery(sourceKey = "ProcurementRepo_CreatorRecent") {
            collection
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
                .safeFirestoreList("ProcurementRepo_CreatorRecent")
        }
    }

    private fun observeGuardedGlobalQuery(
        sourceKey: String,
        authorizedStream: () -> Flow<List<ProcurementRequest>>
    ): Flow<List<ProcurementRequest>> {
        return flowOf(Unit).flatMapLatest {
            if (canExecuteGlobalProcurementQuery(profile = null)) {
                authorizedStream()
            } else {
                Log.w("ProcurementRepo", "Blocked unauthorized global query [$sourceKey]")
                permissionDeniedGlobalFlow(sourceKey)
            }
        }
    }

    fun observeForUser(
        profile: UserProfile?,
        allowedLabIds: List<String>,
        labIdFilter: String? = null
    ): Flow<List<ProcurementRequest>> {
        if (profile == null || !profile.isActiveApproved || profile.banned) {
            return flowOf(emptyList())
        }
        val cleanFilter = labIdFilter?.trim().orEmpty().uppercase()
        val isSpecificLabFilter = cleanFilter.isNotBlank() && cleanFilter != "ALL" && cleanFilter != "GLOBAL"
        if (canExecuteGlobalProcurementQuery(profile)) {
            return if (isSpecificLabFilter) {
                collection
                    .whereEqualTo("labId", cleanFilter)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(200L)
                    .snapshots()
                    .map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
                    .safeFirestoreList("ProcurementRepo_CreatorLab")
            } else if (!firebaseAuthInitializedCheck() && authVerifier() == null) {
                // Pure unit-test path where observeRecentForCreator doesn't have FirebaseAuth user
                combine(
                    collection.orderBy("createdAt", Query.Direction.DESCENDING).limit(200L)
                        .snapshots().map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
                        .safeFirestoreList("ProcurementRepo_CreatorRecent"),
                    collection.whereEqualTo("status", ProcurementStatus.APPROVED.code)
                        .orderBy("updatedAt", Query.Direction.DESCENDING).limit(200L)
                        .snapshots().map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
                        .safeFirestoreList("ProcurementRepo_AwaitingScreen"),
                    collection.whereEqualTo("status", ProcurementStatus.SCREENED.code)
                        .orderBy("updatedAt", Query.Direction.DESCENDING).limit(200L)
                        .snapshots().map { sortRequestsDesc(it.toObjects(ProcurementRequest::class.java)) }
                        .safeFirestoreList("ProcurementRepo_Screened")
                ) { recent, awaiting, screened ->
                    sortRequestsDesc(recent + awaiting + screened)
                }
            } else {
                combine(
                    observeRecentForCreator(200L),
                    observeAwaitingScreening(200L),
                    observeScreened(200L)
                ) { recent, awaiting, screened ->
                    sortRequestsDesc(recent + awaiting + screened)
                }
            }
        }

        val profileAssigned = normalizeScopedLabIds(profile.assignedLabIds)
        if (profileAssigned.isEmpty()) {
            return flowOf(emptyList())
        }
        val normalizedAllowed = normalizeScopedLabIds(allowedLabIds)
        val effectiveAllowed = if (normalizedAllowed.isNotEmpty()) {
            normalizedAllowed.filter { it in profileAssigned }
        } else {
            profileAssigned
        }
        val targetLabs = if (isSpecificLabFilter) {
            if (cleanFilter in effectiveAllowed) listOf(cleanFilter) else emptyList()
        } else {
            effectiveAllowed
        }
        return observeByLabs(targetLabs)
    }

    private fun normalizeScopedLabIds(raw: List<String>): List<String> {
        return raw
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() && it != "ALL" && it != "GLOBAL" }
            .distinct()
    }

    suspend fun saveDraft(
        draft: ProcurementRequest,
        actor: UserProfile,
        submitNow: Boolean = false
    ): Result<String> {
        return try {
            require(actor.isActiveApproved && !actor.banned) { "Akun belum aktif untuk membuat pengajuan." }
            val validationError = ProcurementWorkflow.validateRequestInput(
                labId = draft.labId,
                title = draft.title,
                reason = draft.reason,
                items = draft.items
            )
            require(validationError == null) { localizedValidationMessage(validationError!!) }

            val cleanLabId = draft.labId.trim()
            val scopeMeta = FirestoreQueryUtils.resolveLabScopeMeta(db, cleanLabId)
            val actorUid = actor.id.trim().ifBlank { FirestoreProvider.requireUserId() }
            val actorName = actor.name.trim().ifBlank { actor.email.ifBlank { "Petugas Lab" } }
            val actorRole = actor.role.trim().lowercase().ifBlank { "staf_lab" }
            val nowTs = Timestamp.now()

            val sanitizedItems = sanitizeItems(draft.items)
            val cleanPriority = ProcurementPriority.fromCode(draft.priority).code
            val cleanTitle = draft.title.trim()
            val cleanReason = draft.reason.trim()
            val cleanLabName = draft.labName.trim().ifBlank { cleanLabId }
            val cleanMajorId = draft.majorId.trim().ifBlank { scopeMeta.majorId }
            val cleanMajorCode = draft.majorCode.trim().ifBlank { scopeMeta.majorCode }

            val approvals = if (submitNow) {
                buildInitialApprovalsWithTimestamp(
                    creatorRole = if (actor.isPermanentCreatorWeb) "" else actorRole,
                    uid = actorUid,
                    name = actorName,
                    nowTs = nowTs
                )
            } else {
                mapOf(
                    ProcurementWorkflow.STAGE_KEPALA_LAB to ProcurementStage(),
                    ProcurementWorkflow.STAGE_KAPROG to ProcurementStage()
                )
            }

            val nextStatus = if (submitNow) {
                ProcurementWorkflow.expectedStatus(approvals)
            } else {
                ProcurementStatus.DRAFT.code
            }

            if (draft.id.isBlank()) {
                val ref = collection.document()
                val reqNo = draft.requestNo.trim().ifBlank { ProcurementWorkflow.generateRequestNo() }
                val timeline = if (submitNow) {
                    listOf(
                        ProcurementTimelineEntry(
                            action = "SUBMITTED",
                            byUid = actorUid,
                            byName = actorName,
                            byRole = actorRole,
                            at = nowTs,
                            note = "Pengajuan dibuat dan langsung diajukan."
                        )
                    )
                } else {
                    listOf(
                        ProcurementTimelineEntry(
                            action = "DRAFT_SAVED",
                            byUid = actorUid,
                            byName = actorName,
                            byRole = actorRole,
                            at = nowTs,
                            note = "Draft pengajuan disimpan."
                        )
                    )
                }

                val payload = linkedMapOf<String, Any?>(
                    "requestNo" to reqNo,
                    "labId" to cleanLabId,
                    "labName" to cleanLabName,
                    "majorId" to cleanMajorId,
                    "majorCode" to cleanMajorCode,
                    "title" to cleanTitle,
                    "reason" to cleanReason,
                    "priority" to cleanPriority,
                    "neededBy" to draft.neededBy,
                    "items" to sanitizedItems.map(::itemToMap),
                    "status" to nextStatus,
                    "approvals" to approvals.mapValues { stageToMap(it.value) },
                    "itemDecisions" to emptyMap<String, Any>(),
                    "creatorReview" to stageToMap(ProcurementStage(state = "")),
                    "timeline" to timeline.map(::timelineToMap),
                    "revisionCount" to 0,
                    "createdBy" to actorUid,
                    "createdByName" to actorName,
                    "createdByRole" to actorRole,
                    "submittedAt" to if (submitNow) nowTs else null,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                FirestoreProvider.awaitOnlineOrQueued(ref.set(payload))
                if (submitNow) {
                    logAudit(
                        actor = actor,
                        action = "CREATE_PROCUREMENT_REQUEST",
                        entityId = ref.id,
                        labId = cleanLabId,
                        details = "Mengajukan pengajuan $reqNo ($cleanTitle, ${sanitizedItems.size} item)"
                    )
                }
                Result.success(ref.id)
            } else {
                val docRef = collection.document(draft.id)
                val existing = docRef.get().await().toObject(ProcurementRequest::class.java)
                    ?: return Result.failure(IllegalStateException("Dokumen pengajuan tidak ditemukan."))
                require(existing.createdBy == actorUid) { "Hanya pembuat pengajuan yang dapat mengubah dokumen ini." }
                require(existing.labId.equals(cleanLabId, ignoreCase = true)) {
                    "Ruang Lab pengajuan tidak dapat diubah setelah dibuat."
                }
                require(existing.status in setOf(ProcurementStatus.DRAFT.code, ProcurementStatus.REVISION_REQUESTED.code)) {
                    "Pengajuan hanya dapat diubah saat berstatus Draft atau Perlu Revisi."
                }

                val isResubmit = existing.status == ProcurementStatus.REVISION_REQUESTED.code && submitNow
                val nextRevCount = if (isResubmit) existing.revisionCount + 1 else existing.revisionCount
                val timelineAction = when {
                    isResubmit -> "RESUBMITTED"
                    submitNow -> "SUBMITTED"
                    else -> "DRAFT_UPDATED"
                }
                val timelineNote = when {
                    isResubmit -> "Pengajuan direvisi dan diajukan ulang (revisi #$nextRevCount)."
                    submitNow -> "Draft diperbarui dan diajukan."
                    else -> "Draft pengajuan diperbarui."
                }
                val updatedTimeline = (existing.timeline + ProcurementTimelineEntry(
                    action = timelineAction,
                    byUid = actorUid,
                    byName = actorName,
                    byRole = actorRole,
                    at = nowTs,
                    note = timelineNote
                )).takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES)

                val updates = linkedMapOf<String, Any?>(
                    "labName" to cleanLabName,
                    "majorId" to cleanMajorId,
                    "majorCode" to cleanMajorCode,
                    "title" to cleanTitle,
                    "reason" to cleanReason,
                    "priority" to cleanPriority,
                    "neededBy" to draft.neededBy,
                    "items" to sanitizedItems.map(::itemToMap),
                    "status" to nextStatus,
                    "approvals" to approvals.mapValues { stageToMap(it.value) },
                    "timeline" to updatedTimeline.map(::timelineToMap),
                    "revisionCount" to nextRevCount,
                    "submittedAt" to if (submitNow) nowTs else existing.submittedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                FirestoreProvider.awaitOnlineOrQueued(docRef.update(updates))
                if (submitNow) {
                    val auditAction = if (isResubmit || existing.revisionCount > 0) {
                        "UPDATE_PROCUREMENT_REQUEST"
                    } else {
                        "CREATE_PROCUREMENT_REQUEST"
                    }
                    logAudit(
                        actor = actor,
                        action = auditAction,
                        entityId = existing.id,
                        labId = existing.labId,
                        details = "${if (isResubmit) "Mengajukan ulang" else "Mengajukan"} ${existing.requestNo} ($cleanTitle, ${sanitizedItems.size} item)"
                    )
                }
                Result.success(existing.id)
            }
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal menyimpan pengajuan alat & bahan", e)
            Result.failure(e)
        }
    }

    suspend fun submit(request: ProcurementRequest, actor: UserProfile): Result<String> =
        saveDraft(request, actor, submitNow = true)

    suspend fun resubmit(request: ProcurementRequest, actor: UserProfile): Result<String> =
        saveDraft(request, actor, submitNow = true)

    suspend fun decide(
        requestId: String,
        stage: String,
        decisionState: ProcurementStageState,
        note: String,
        actor: UserProfile
    ): Result<Unit> {
        return try {
            require(requestId.isNotBlank()) { "ID pengajuan tidak valid." }
            require(!actor.isPermanentCreatorWeb) { "Creator Web tidak menyetujui tahap Kepala Lab atau Kaprog." }
            require(decisionState in setOf(
                ProcurementStageState.APPROVED,
                ProcurementStageState.REJECTED,
                ProcurementStageState.REVISION
            )) { "Keputusan tahap tidak valid." }

            val actorStage = ProcurementWorkflow.stageForRole(actor.role)
                ?: throw IllegalStateException("Peran Anda tidak memiliki wewenang persetujuan pengajuan.")
            require(actorStage == stage) { "Tahap persetujuan tidak sesuai dengan peran Anda." }
            require(ProcurementWorkflow.validateDecisionNote(decisionState.code, note)) {
                "Catatan penolakan atau permintaan revisi minimal ${ProcurementWorkflow.MIN_REJECT_REVISION_NOTE_LEN} karakter."
            }

            FirestoreProvider.requireOnlineForAtomicTransaction("Persetujuan pengajuan alat dan bahan")

            val docRef = collection.document(requestId)
            val actorUid = actor.id.trim().ifBlank { FirestoreProvider.requireUserId() }
            val actorName = actor.name.trim().ifBlank { actor.email.ifBlank { "Approver" } }
            val actorRole = actor.role.trim().lowercase()
            val cleanNote = note.trim().take(500)

            var requestNoForAudit = ""
            var labIdForAudit = ""
            var titleForAudit = ""

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existing = snap.toObject(ProcurementRequest::class.java)
                    ?: throw IllegalStateException("Pengajuan tidak ditemukan.")

                require(existing.status == ProcurementStatus.SUBMITTED.code) {
                    "Pengajuan bukan berstatus Menunggu Persetujuan."
                }
                val currentStageState = existing.approvals[stage]?.state ?: ProcurementStageState.PENDING.code
                require(currentStageState == ProcurementStageState.PENDING.code) {
                    "Tahap ini sudah diputuskan sebelumnya."
                }

                requestNoForAudit = existing.requestNo
                labIdForAudit = existing.labId
                titleForAudit = existing.title

                val nowTs = Timestamp.now()
                val decidedStage = ProcurementStage(
                    state = decisionState.code,
                    byUid = actorUid,
                    byName = actorName,
                    byRole = actorRole,
                    at = nowTs,
                    note = cleanNote
                )
                val mergedApprovals = existing.approvals.toMutableMap().apply {
                    put(stage, decidedStage)
                }
                val nextStatus = ProcurementWorkflow.expectedStatus(mergedApprovals)
                val stageTitle = if (stage == ProcurementWorkflow.STAGE_KEPALA_LAB) "KEPALA_LAB" else "KAPROG"
                val updatedTimeline = (existing.timeline + ProcurementTimelineEntry(
                    action = "${stageTitle}_${decisionState.code}",
                    byUid = actorUid,
                    byName = actorName,
                    byRole = actorRole,
                    at = nowTs,
                    note = cleanNote
                )).takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES)

                tx.update(
                    docRef,
                    mapOf(
                        "approvals.$stage" to stageToMap(decidedStage),
                        "status" to nextStatus,
                        "timeline" to updatedTimeline.map(::timelineToMap),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()

            val auditAction = when (decisionState) {
                ProcurementStageState.APPROVED -> "APPROVE_PROCUREMENT_REQUEST"
                ProcurementStageState.REJECTED -> "REJECT_PROCUREMENT_REQUEST"
                ProcurementStageState.REVISION -> "UPDATE_PROCUREMENT_REVISION_REQUESTED"
                ProcurementStageState.PENDING -> "UPDATE_PROCUREMENT_REQUEST"
            }
            val stageLabel = if (stage == ProcurementWorkflow.STAGE_KEPALA_LAB) "Kepala Lab" else "Kaprog"
            val notePart = if (cleanNote.isNotBlank()) " • Catatan: $cleanNote" else ""
            logAudit(
                actor = actor,
                action = auditAction,
                entityId = requestId,
                labId = labIdForAudit,
                details = "Tahap $stageLabel -> ${decisionState.code} untuk $requestNoForAudit ($titleForAudit)$notePart"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal memproses keputusan tahap pengajuan", e)
            Result.failure(e)
        }
    }

    suspend fun screen(
        requestId: String,
        decisions: Map<String, ProcurementItemDecision>,
        overallNote: String,
        actor: UserProfile
    ): Result<Unit> {
        return try {
            require(requestId.isNotBlank()) { "ID pengajuan tidak valid." }
            require(actor.isPermanentCreatorWeb && actor.isActiveApproved && canExecuteGlobalProcurementQuery(actor)) {
                "Hanya Creator Web Permanen terverifikasi yang dapat melakukan penyaringan akhir."
            }
            FirestoreProvider.requireOnlineForAtomicTransaction("Penyaringan pengajuan alat dan bahan")

            val docRef = collection.document(requestId)
            val actorUid = actor.id.trim().ifBlank { FirestoreProvider.requireUserId() }
            val actorName = actor.name.trim().ifBlank { actor.email.ifBlank { "Creator Web" } }
            val cleanOverallNote = overallNote.trim().take(500)

            var requestNoForAudit = ""
            var labIdForAudit = ""
            var acceptedCount = 0
            var totalItemCount = 0

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existing = snap.toObject(ProcurementRequest::class.java)
                    ?: throw IllegalStateException("Pengajuan tidak ditemukan.")

                require(existing.status == ProcurementStatus.APPROVED.code) {
                    "Hanya pengajuan berstatus Disetujui yang dapat disaring Creator."
                }
                require(existing.items.isNotEmpty()) { "Pengajuan tidak memiliki item." }

                requestNoForAudit = existing.requestNo
                labIdForAudit = existing.labId
                totalItemCount = existing.items.size

                val normalizedDecisions = linkedMapOf<String, Map<String, Any>>()
                var accepted = 0
                existing.items.indices.forEach { idx ->
                    val key = idx.toString()
                    val raw = decisions[key]
                    val decCode = if (raw?.decision?.trim()?.uppercase() == "REJECTED") "REJECTED" else "ACCEPTED"
                    if (decCode == "ACCEPTED") accepted++
                    normalizedDecisions[key] = mapOf(
                        "decision" to decCode,
                        "note" to raw?.note.orEmpty().trim().take(300)
                    )
                }
                acceptedCount = accepted

                val nowTs = Timestamp.now()
                val review = ProcurementStage(
                    state = ProcurementStatus.SCREENED.code,
                    byUid = actorUid,
                    byName = actorName,
                    byRole = actor.role.trim().lowercase().ifBlank { "creator_web" },
                    at = nowTs,
                    note = cleanOverallNote
                )
                val updatedTimeline = (existing.timeline + ProcurementTimelineEntry(
                    action = "CREATOR_SCREENED",
                    byUid = actorUid,
                    byName = actorName,
                    byRole = review.byRole,
                    at = nowTs,
                    note = if (cleanOverallNote.isNotBlank()) {
                        "Disaring Creator ($accepted/$totalItemCount diterima): $cleanOverallNote"
                    } else {
                        "Disaring Creator ($accepted/$totalItemCount item diterima)."
                    }
                )).takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES)

                tx.update(
                    docRef,
                    mapOf(
                        "itemDecisions" to normalizedDecisions,
                        "status" to ProcurementStatus.SCREENED.code,
                        "creatorReview" to stageToMap(review),
                        "timeline" to updatedTimeline.map(::timelineToMap),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()

            logAudit(
                actor = actor,
                action = "APPROVE_PROCUREMENT_SCREENING",
                entityId = requestId,
                labId = labIdForAudit,
                details = "Menyaring pengajuan $requestNoForAudit ($acceptedCount/$totalItemCount item diterima)"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal menyaring pengajuan", e)
            Result.failure(e)
        }
    }

    suspend fun cancel(
        requestId: String,
        note: String,
        actor: UserProfile
    ): Result<Unit> {
        return try {
            require(requestId.isNotBlank()) { "ID pengajuan tidak valid." }
            FirestoreProvider.requireOnlineForAtomicTransaction("Pembatalan pengajuan")

            val docRef = collection.document(requestId)
            val actorUid = actor.id.trim().ifBlank { FirestoreProvider.requireUserId() }
            val actorName = actor.name.trim().ifBlank { actor.email.ifBlank { "Pengaju" } }
            val cleanNote = note.trim().take(300).ifBlank { "Dibatalkan oleh pengaju." }

            var requestNoForAudit = ""
            var labIdForAudit = ""

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existing = snap.toObject(ProcurementRequest::class.java)
                    ?: throw IllegalStateException("Pengajuan tidak ditemukan.")

                require(existing.createdBy == actorUid) { "Hanya pembuat pengajuan yang dapat membatalkan." }
                require(
                    existing.status in setOf(
                        ProcurementStatus.DRAFT.code,
                        ProcurementStatus.SUBMITTED.code,
                        ProcurementStatus.REVISION_REQUESTED.code
                    )
                ) { "Pengajuan yang sudah disetujui/disaring tidak dapat dibatalkan." }

                requestNoForAudit = existing.requestNo
                labIdForAudit = existing.labId

                val updatedTimeline = (existing.timeline + ProcurementTimelineEntry(
                    action = "CANCELLED",
                    byUid = actorUid,
                    byName = actorName,
                    byRole = actor.role.trim().lowercase(),
                    at = Timestamp.now(),
                    note = cleanNote
                )).takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES)

                tx.update(
                    docRef,
                    mapOf(
                        "status" to ProcurementStatus.CANCELLED.code,
                        "timeline" to updatedTimeline.map(::timelineToMap),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                null
            }.await()

            logAudit(
                actor = actor,
                action = "UPDATE_PROCUREMENT_CANCELLED",
                entityId = requestId,
                labId = labIdForAudit,
                details = "Membatalkan pengajuan $requestNoForAudit • $cleanNote"
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal membatalkan pengajuan", e)
            Result.failure(e)
        }
    }

    suspend fun delete(
        request: ProcurementRequest,
        actor: UserProfile
    ): Result<Unit> {
        return try {
            require(request.id.isNotBlank()) { "ID pengajuan tidak valid." }
            require(ProcurementWorkflow.canDelete(actor, request)) {
                "Pengajuan hanya dapat dihapus oleh Creator Web atau pembuat saat masih Draft."
            }
            collection.document(request.id).delete().await()
            if (request.status != ProcurementStatus.DRAFT.code || actor.isPermanentCreatorWeb) {
                logAudit(
                    actor = actor,
                    action = "DELETE_PROCUREMENT_REQUEST",
                    entityId = request.id,
                    labId = request.labId,
                    details = "Menghapus pengajuan ${request.requestNo} (${request.title})"
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal menghapus pengajuan", e)
            Result.failure(e)
        }
    }

    private suspend fun logAudit(
        actor: UserProfile,
        action: String,
        entityId: String,
        labId: String,
        details: String
    ) {
        val repo = auditRepository ?: return
        val actorUid = actor.id.trim()
        if (actorUid.isBlank()) return
        val actorName = actor.name.trim().ifBlank { actor.email.ifBlank { "Petugas Lab" } }
        repo.logActivity(
            actorId = actorUid,
            actorName = actorName,
            actorRole = actor.role.trim().lowercase().ifBlank { "staf_lab" },
            action = action,
            entityType = "PROCUREMENT_REQUEST",
            entityId = entityId,
            labId = labId.trim().ifBlank { "ALL" },
            details = details
        )
    }

    private fun buildInitialApprovalsWithTimestamp(
        creatorRole: String,
        uid: String,
        name: String,
        nowTs: Timestamp
    ): Map<String, ProcurementStage> {
        val base = ProcurementWorkflow.initialApprovals(creatorRole, uid, name)
        return base.mapValues { (_, stage) ->
            if (stage.state == ProcurementStageState.APPROVED.code) {
                stage.copy(at = nowTs)
            } else {
                stage
            }
        }
    }

    private fun sanitizeItems(items: List<ProcurementItem>): List<ProcurementItem> {
        return items.map { item ->
            item.copy(
                name = item.name.trim().take(120),
                itemType = item.itemType.trim().uppercase(),
                category = item.category.trim().take(60),
                quantity = item.quantity.coerceIn(ProcurementWorkflow.MIN_QTY, ProcurementWorkflow.MAX_QTY),
                unit = item.unit.trim().take(30).ifBlank { "unit" },
                estUnitPrice = item.estUnitPrice.coerceAtLeast(0L),
                specification = item.specification.trim().take(300)
            )
        }
    }

    private fun itemToMap(item: ProcurementItem): Map<String, Any> = mapOf(
        "name" to item.name,
        "itemType" to item.itemType,
        "category" to item.category,
        "quantity" to item.quantity,
        "unit" to item.unit,
        "estUnitPrice" to item.estUnitPrice,
        "specification" to item.specification
    )

    private fun stageToMap(stage: ProcurementStage): Map<String, Any?> = mapOf(
        "state" to stage.state,
        "byUid" to stage.byUid,
        "byName" to stage.byName,
        "byRole" to stage.byRole,
        "at" to stage.at,
        "note" to stage.note
    )

    private fun timelineToMap(entry: ProcurementTimelineEntry): Map<String, Any?> = mapOf(
        "action" to entry.action,
        "byUid" to entry.byUid,
        "byName" to entry.byName,
        "byRole" to entry.byRole,
        "at" to entry.at,
        "note" to entry.note
    )

    private fun sortRequestsDesc(items: List<ProcurementRequest>): List<ProcurementRequest> {
        return items
            .distinctBy { it.id }
            .sortedWith(
                compareByDescending<ProcurementRequest> {
                    it.updatedAt?.seconds ?: it.createdAt?.seconds ?: it.submittedAt?.seconds ?: 0L
                }.thenByDescending { it.requestNo }
            )
    }

    private fun localizedValidationMessage(code: String): String {
        val base = code.substringBefore(':')
        return when (base) {
            "LAB_REQUIRED" -> "Ruang Lab wajib dipilih."
            "TITLE_INVALID" -> "Judul pengajuan harus 3-120 karakter."
            "REASON_TOO_LONG" -> "Alasan pengajuan maksimal 1000 karakter."
            "ITEMS_COUNT_INVALID" -> "Pengajuan harus berisi 1-30 item."
            "ITEM_NAME_INVALID" -> "Nama item wajib diisi (maks 120 karakter)."
            "ITEM_TYPE_INVALID" -> "Jenis item harus Alat atau Bahan."
            "ITEM_QTY_INVALID" -> "Jumlah item harus antara 1 dan 100.000."
            "ITEM_UNIT_INVALID" -> "Satuan item wajib diisi."
            "ITEM_PRICE_INVALID" -> "Estimasi harga tidak boleh negatif."
            else -> "Data pengajuan belum valid."
        }
    }

    internal companion object {
        fun isDefaultFirebaseAppInitialized(): Boolean =
            runCatching { FirebaseApp.getApps(com.google.firebase.FirebaseApp.getInstance().applicationContext).isNotEmpty() }
                .getOrDefault(false)

        fun defaultVerifiedCallerAuth(): VerifiedCallerAuth? {
            val user = runCatching { Firebase.auth.currentUser }.getOrNull() ?: return null
            return VerifiedCallerAuth(
                uid = user.uid,
                email = user.email.orEmpty().trim().lowercase(),
                isEmailVerified = user.isEmailVerified
            )
        }
    }
}
