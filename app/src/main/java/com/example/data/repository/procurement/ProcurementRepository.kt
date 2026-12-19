package com.example.data.repository.procurement

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementItemDecision
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.procurement.ProcurementTimelineEntry
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.example.domain.procurement.ProcurementWorkflow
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import com.example.application.ReminderSyncCoordinator
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.notification.PushDispatchResult
import com.example.data.repository.notification.PushDispatcherClient
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.FirestoreQueryUtils

@OptIn(ExperimentalCoroutinesApi::class)
class ProcurementRepository @VisibleForTesting internal constructor(
    private val db: FirebaseFirestore,
    private val auditRepository: AuditRepository? = null,
    private val authVerifier: () -> VerifiedCallerAuth? = { defaultVerifiedCallerAuth() },
    private val firebaseAuthInitializedCheck: () -> Boolean = { isDefaultFirebaseAppInitialized() },
    context: Context? = null
) {
    private val appContext: Context? = context?.applicationContext
    private val notificationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    constructor(
        db: FirebaseFirestore,
        auditRepository: AuditRepository? = null,
        appContext: Context? = null
    ) : this(
        db = db,
        auditRepository = auditRepository,
        authVerifier = { defaultVerifiedCallerAuth() },
        firebaseAuthInitializedCheck = { isDefaultFirebaseAppInitialized() },
        context = appContext
    )
    sealed interface ProcurementAccessState {
        data object Ok : ProcurementAccessState
        data class Denied(
            val sourceKey: String,
            val message: String,
            val errorCode: String = "",
            val documentPath: String = "procurement_requests"
        ) : ProcurementAccessState
    }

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

    private val _accessState = MutableStateFlow<ProcurementAccessState>(ProcurementAccessState.Ok)
    val accessState: StateFlow<ProcurementAccessState> = _accessState.asStateFlow()

    fun clearAccessError() {
        _accessState.value = ProcurementAccessState.Ok
    }

    @VisibleForTesting
    internal fun handleListenerErrorForTesting(tag: String, error: Throwable) {
        markDenied(tag, error)
    }

    @VisibleForTesting
    internal fun markEmissionSuccessForTesting(tag: String) {
        clearDeniedIfSource(tag)
    }

    private fun markDenied(tag: String, error: Throwable) {
        val (category, codeName) = CloudSyncMonitor.classifyFirestoreError(error)
        if (category.isAuthOrPermission) {
            Log.w(
                "ProcurementRepo",
                "Akses Firestore pengajuan ditolak [source=$tag, code=$codeName, cat=$category, op=LISTEN, path=procurement_requests]: ${error.message}"
            )
            _accessState.value = ProcurementAccessState.Denied(
                sourceKey = tag,
                message = error.message.orEmpty(),
                errorCode = codeName,
                documentPath = "procurement_requests"
            )
        } else {
            if (CloudSyncMonitor.isSessionCurrentlyAuthenticated()) {
                CloudSyncMonitor.reportServerError(
                    error = error,
                    sourceKey = tag,
                    operation = "LISTEN",
                    documentPath = "procurement_requests"
                )
            }
        }
    }

    private fun clearDeniedIfSource(tag: String) {
        val current = _accessState.value
        if (current is ProcurementAccessState.Denied && current.sourceKey == tag) {
            _accessState.value = ProcurementAccessState.Ok
        }
    }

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
        }.safeFirestoreList(
            logTag = sourceKey,
            maxRetries = 0L,
            reportToSyncMonitor = false,
            onError = { err -> markDenied(sourceKey, err) }
        )
    }

    fun observeByLabs(
        labIds: List<String>,
        limitPerChunk: Long = 150L
    ): Flow<List<ProcurementRequest>> {
        val clean = normalizeScopedLabIds(labIds)
        if (clean.isEmpty()) return flowOf(emptyList())
        val sourceKey = "ProcurementRepo"
        return FirestoreQueryUtils.observeChunkedLabField(
            collection = collection,
            labCodes = clean,
            mapper = { snap ->
                clearDeniedIfSource(sourceKey)
                snap.toObjects(ProcurementRequest::class.java)
            },
            logTag = sourceKey,
            orderByDescField = "createdAt",
            limitPerChunk = limitPerChunk,
            reportToSyncMonitor = false,
            onError = { err -> markDenied(sourceKey, err) }
        ).map { sortRequestsDesc(it) }
    }

    fun observeAwaitingScreening(limitCount: Long = 200L): Flow<List<ProcurementRequest>> {
        val sourceKey = "ProcurementRepo_AwaitingScreen"
        return observeGuardedGlobalQuery(sourceKey = sourceKey) {
            collection
                .whereEqualTo("status", ProcurementStatus.APPROVED.code)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snap ->
                    clearDeniedIfSource(sourceKey)
                    sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
                }
                .safeFirestoreList(
                    logTag = sourceKey,
                    reportToSyncMonitor = false,
                    onError = { err -> markDenied(sourceKey, err) }
                )
        }
    }

    fun observeScreened(limitCount: Long = 200L): Flow<List<ProcurementRequest>> {
        val sourceKey = "ProcurementRepo_Screened"
        return observeGuardedGlobalQuery(sourceKey = sourceKey) {
            collection
                .whereEqualTo("status", ProcurementStatus.SCREENED.code)
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snap ->
                    clearDeniedIfSource(sourceKey)
                    sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
                }
                .safeFirestoreList(
                    logTag = sourceKey,
                    reportToSyncMonitor = false,
                    onError = { err -> markDenied(sourceKey, err) }
                )
        }
    }

    fun observeCreatedBy(uid: String, limitCount: Long = 100L): Flow<List<ProcurementRequest>> {
        val cleanUid = uid.trim()
        if (cleanUid.isBlank()) return flowOf(emptyList())
        val sourceKey = "ProcurementRepo_ByOwner"
        return collection
            .whereEqualTo("createdBy", cleanUid)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limitCount)
            .snapshots()
            .map { snap ->
                clearDeniedIfSource(sourceKey)
                sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
            }
            .safeFirestoreList(
                logTag = sourceKey,
                reportToSyncMonitor = false,
                onError = { err -> markDenied(sourceKey, err) }
            )
    }

    fun observeRecentForCreator(limitCount: Long = 200L): Flow<List<ProcurementRequest>> {
        val sourceKey = "ProcurementRepo_CreatorRecent"
        return observeGuardedGlobalQuery(sourceKey = sourceKey) {
            collection
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snap ->
                    clearDeniedIfSource(sourceKey)
                    sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
                }
                .safeFirestoreList(
                    logTag = sourceKey,
                    reportToSyncMonitor = false,
                    onError = { err -> markDenied(sourceKey, err) }
                )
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
                val sourceKey = "ProcurementRepo_CreatorLab"
                collection
                    .whereEqualTo("labId", cleanFilter)
                    .orderBy("createdAt", Query.Direction.DESCENDING)
                    .limit(200L)
                    .snapshots()
                    .map { snap ->
                        clearDeniedIfSource(sourceKey)
                        sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
                    }
                    .safeFirestoreList(
                        logTag = sourceKey,
                        reportToSyncMonitor = false,
                        onError = { err -> markDenied(sourceKey, err) }
                    )
            } else if (!firebaseAuthInitializedCheck() && authVerifier() == null) {
                // Pure unit-test path where observeRecentForCreator doesn't have FirebaseAuth user
                val recentTag = "ProcurementRepo_CreatorRecent"
                val awaitingTag = "ProcurementRepo_AwaitingScreen"
                val screenedTag = "ProcurementRepo_Screened"
                combine(
                    collection.orderBy("createdAt", Query.Direction.DESCENDING).limit(200L)
                        .snapshots()
                        .map { snap ->
                            clearDeniedIfSource(recentTag)
                            sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
                        }
                        .safeFirestoreList(
                            logTag = recentTag,
                            reportToSyncMonitor = false,
                            onError = { err -> markDenied(recentTag, err) }
                        ),
                    collection.whereEqualTo("status", ProcurementStatus.APPROVED.code)
                        .orderBy("updatedAt", Query.Direction.DESCENDING).limit(200L)
                        .snapshots()
                        .map { snap ->
                            clearDeniedIfSource(awaitingTag)
                            sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
                        }
                        .safeFirestoreList(
                            logTag = awaitingTag,
                            reportToSyncMonitor = false,
                            onError = { err -> markDenied(awaitingTag, err) }
                        ),
                    collection.whereEqualTo("status", ProcurementStatus.SCREENED.code)
                        .orderBy("updatedAt", Query.Direction.DESCENDING).limit(200L)
                        .snapshots()
                        .map { snap ->
                            clearDeniedIfSource(screenedTag)
                            sortRequestsDesc(snap.toObjects(ProcurementRequest::class.java))
                        }
                        .safeFirestoreList(
                            logTag = screenedTag,
                            reportToSyncMonitor = false,
                            onError = { err -> markDenied(screenedTag, err) }
                        )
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
        submitNow: Boolean = false,
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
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

            val actorNip = actor.nipNim.trim().take(50)
            val actorPosition = actor.position.trim().take(80)

            if (draft.id.isBlank()) {
                val resolvedMode = operationalPolicy.resolveProcurementApprovalMode(
                    majorId = cleanMajorId,
                    majorCode = cleanMajorCode
                )
                val approvals = if (submitNow) {
                    buildInitialApprovalsWithTimestamp(
                        creatorRole = if (actor.isPermanentCreatorWeb) "" else actorRole,
                        uid = actorUid,
                        name = actorName,
                        nip = actorNip,
                        position = actorPosition,
                        nowTs = nowTs,
                        approvalMode = resolvedMode
                    )
                } else {
                    mapOf(
                        ProcurementWorkflow.STAGE_KEPALA_LAB to ProcurementStage(),
                        ProcurementWorkflow.STAGE_KAPROG to ProcurementStage()
                    )
                }
                val isDirectFinalNone = submitNow && resolvedMode == ProcurementApprovalMode.NONE
                val nextStatus = if (submitNow) {
                    ProcurementWorkflow.expectedStatus(approvals, resolvedMode)
                } else {
                    ProcurementStatus.DRAFT.code
                }
                val initialDecisions: Map<String, Map<String, Any>> = if (isDirectFinalNone) {
                    sanitizedItems.indices.associate { idx ->
                        idx.toString() to mapOf(
                            "decision" to ProcurementDecision.ACCEPTED.code,
                            "note" to ""
                        )
                    }
                } else {
                    emptyMap()
                }
                val initialCreatorReview = if (isDirectFinalNone) {
                    ProcurementStage(
                        state = ProcurementStatus.SCREENED.code,
                        byUid = "SYSTEM_POLICY",
                        byName = "Kebijakan Jurusan (Langsung Final)",
                        byRole = "system",
                        at = nowTs,
                        note = "Pengajuan diselesaikan langsung tanpa persetujuan & tanpa penyaringan sesuai kebijakan jurusan."
                    )
                } else {
                    ProcurementStage(state = "")
                }
                val approvedTs = if (submitNow && nextStatus in setOf(ProcurementStatus.APPROVED.code, ProcurementStatus.SCREENED.code)) {
                    nowTs
                } else {
                    null
                }

                val ref = collection.document()
                val reqNo = draft.requestNo.trim().ifBlank { ProcurementWorkflow.generateRequestNo() }
                val timeline = when {
                    isDirectFinalNone -> listOf(
                        ProcurementTimelineEntry(
                            action = "DIRECT_FINAL_BY_POLICY",
                            byUid = actorUid,
                            byName = actorName,
                            byRole = actorRole,
                            at = nowTs,
                            note = "Pengajuan dibuat & langsung selesai (mode Tanpa Persetujuan)."
                        )
                    )
                    submitNow -> listOf(
                        ProcurementTimelineEntry(
                            action = "SUBMITTED",
                            byUid = actorUid,
                            byName = actorName,
                            byRole = actorRole,
                            at = nowTs,
                            note = "Pengajuan dibuat dan langsung diajukan."
                        )
                    )
                    else -> listOf(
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
                    "approvalMode" to resolvedMode.code,
                    "approvals" to approvals.mapValues { stageToMap(it.value) },
                    "itemDecisions" to initialDecisions,
                    "creatorReview" to stageToMap(initialCreatorReview),
                    "timeline" to timeline.map(::timelineToMap),
                    "revisionCount" to 0,
                    "createdBy" to actorUid,
                    "createdByName" to actorName,
                    "createdByRole" to actorRole,
                    "createdByNip" to actorNip,
                    "createdByPosition" to actorPosition,
                    "submittedAt" to if (submitNow) nowTs else null,
                    "approvedAt" to approvedTs,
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
                        details = "Mengajukan pengajuan $reqNo ($cleanTitle, ${sanitizedItems.size} item, mode=${resolvedMode.code})",
                        skipNotification = true
                    )
                    dispatchProcurementNotification(
                        requestId = ref.id,
                        event = "SUBMIT",
                        eventKey = "${ref.id}_sub_0",
                        note = cleanReason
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

                // Snapshot rule: requests already submitted (REVISION_REQUESTED) keep their original mode;
                // drafts not yet submitted resolve the current major policy upon submission.
                val effectiveMode = if (existing.status == ProcurementStatus.REVISION_REQUESTED.code) {
                    existing.approvalModeEnum
                } else {
                    operationalPolicy.resolveProcurementApprovalMode(
                        majorId = cleanMajorId.ifBlank { existing.majorId },
                        majorCode = cleanMajorCode.ifBlank { existing.majorCode }
                    )
                }
                val approvals = if (submitNow) {
                    buildInitialApprovalsWithTimestamp(
                        creatorRole = if (actor.isPermanentCreatorWeb) "" else actorRole,
                        uid = actorUid,
                        name = actorName,
                        nip = actorNip,
                        position = actorPosition,
                        nowTs = nowTs,
                        approvalMode = effectiveMode
                    )
                } else {
                    mapOf(
                        ProcurementWorkflow.STAGE_KEPALA_LAB to ProcurementStage(),
                        ProcurementWorkflow.STAGE_KAPROG to ProcurementStage()
                    )
                }
                val isDirectFinalNone = submitNow && effectiveMode == ProcurementApprovalMode.NONE
                val nextStatus = if (submitNow) {
                    ProcurementWorkflow.expectedStatus(approvals, effectiveMode)
                } else {
                    ProcurementStatus.DRAFT.code
                }

                val isResubmit = existing.status == ProcurementStatus.REVISION_REQUESTED.code && submitNow
                val nextRevCount = if (isResubmit) existing.revisionCount + 1 else existing.revisionCount
                val timelineAction = when {
                    isDirectFinalNone -> "DIRECT_FINAL_BY_POLICY"
                    isResubmit -> "RESUBMITTED"
                    submitNow -> "SUBMITTED"
                    else -> "DRAFT_UPDATED"
                }
                val timelineNote = when {
                    isDirectFinalNone -> "Pengajuan diselesaikan langsung tanpa persetujuan (mode Tanpa Persetujuan)."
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
                    "approvalMode" to effectiveMode.code,
                    "approvals" to approvals.mapValues { stageToMap(it.value) },
                    "timeline" to updatedTimeline.map(::timelineToMap),
                    "revisionCount" to nextRevCount,
                    "createdByNip" to actorNip,
                    "createdByPosition" to actorPosition,
                    "submittedAt" to if (submitNow) nowTs else existing.submittedAt,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isDirectFinalNone) {
                    updates["itemDecisions"] = sanitizedItems.indices.associate { idx ->
                        idx.toString() to mapOf(
                            "decision" to ProcurementDecision.ACCEPTED.code,
                            "note" to ""
                        )
                    }
                    updates["creatorReview"] = stageToMap(
                        ProcurementStage(
                            state = ProcurementStatus.SCREENED.code,
                            byUid = "SYSTEM_POLICY",
                            byName = "Kebijakan Jurusan (Langsung Final)",
                            byRole = "system",
                            at = nowTs,
                            note = "Pengajuan diselesaikan langsung tanpa persetujuan & tanpa penyaringan sesuai kebijakan jurusan."
                        )
                    )
                    updates["approvedAt"] = nowTs
                } else if (submitNow && nextStatus == ProcurementStatus.APPROVED.code) {
                    updates["approvedAt"] = nowTs
                }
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
                        details = "${if (isResubmit) "Mengajukan ulang" else "Mengajukan"} ${existing.requestNo} ($cleanTitle, ${sanitizedItems.size} item, mode=${effectiveMode.code})",
                        skipNotification = true
                    )
                    val procEvent = if (isResubmit) "REVISE" else "SUBMIT"
                    dispatchProcurementNotification(
                        requestId = existing.id,
                        event = procEvent,
                        eventKey = "${existing.id}_${if (isResubmit) "rev" else "sub"}_$nextRevCount",
                        note = cleanReason
                    )
                }
                Result.success(existing.id)
            }
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal menyimpan pengajuan alat & bahan", e)
            Result.failure(e)
        }
    }

    suspend fun submit(
        request: ProcurementRequest,
        actor: UserProfile,
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
    ): Result<String> = saveDraft(request, actor, submitNow = true, operationalPolicy = operationalPolicy)

    suspend fun resubmit(
        request: ProcurementRequest,
        actor: UserProfile,
        operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
    ): Result<String> = saveDraft(request, actor, submitNow = true, operationalPolicy = operationalPolicy)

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

                val canRejectAfterOneApprove = existing.status == ProcurementStatus.APPROVED.code &&
                    existing.approvalModeEnum == ProcurementApprovalMode.EITHER_ONE &&
                    decisionState == ProcurementStageState.REJECTED
                require(existing.status == ProcurementStatus.SUBMITTED.code || canRejectAfterOneApprove) {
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
                    note = cleanNote,
                    byNip = actor.nipNim.trim().take(50),
                    byPosition = actor.position.trim().take(80)
                )
                val mergedApprovals = existing.approvals.toMutableMap().apply {
                    put(stage, decidedStage)
                }
                val nextStatus = ProcurementWorkflow.expectedStatus(mergedApprovals, existing.approvalModeEnum)
                val stageTitle = if (stage == ProcurementWorkflow.STAGE_KEPALA_LAB) "KEPALA_LAB" else "KAPROG"
                val updatedTimeline = (existing.timeline + ProcurementTimelineEntry(
                    action = "${stageTitle}_${decisionState.code}",
                    byUid = actorUid,
                    byName = actorName,
                    byRole = actorRole,
                    at = nowTs,
                    note = cleanNote
                )).takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES)

                val updates = linkedMapOf<String, Any?>(
                    "approvals.$stage" to stageToMap(decidedStage),
                    "status" to nextStatus,
                    "timeline" to updatedTimeline.map(::timelineToMap),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (nextStatus == ProcurementStatus.APPROVED.code && existing.approvedAt == null) {
                    updates["approvedAt"] = nowTs
                }
                tx.update(docRef, updates)
                null
            }.await()

            val auditAction = when (decisionState) {
                ProcurementStageState.APPROVED -> "APPROVE_PROCUREMENT_REQUEST"
                ProcurementStageState.REJECTED -> "REJECT_PROCUREMENT_REQUEST"
                ProcurementStageState.REVISION -> "UPDATE_PROCUREMENT_REVISION_REQUESTED"
                ProcurementStageState.PENDING,
                ProcurementStageState.SKIPPED,
                ProcurementStageState.AUTO_PASSED_24H -> "UPDATE_PROCUREMENT_REQUEST"
            }
            val stageLabel = if (stage == ProcurementWorkflow.STAGE_KEPALA_LAB) "Kepala Lab" else "Kaprog"
            val notePart = if (cleanNote.isNotBlank()) " • Catatan: $cleanNote" else ""
            logAudit(
                actor = actor,
                action = auditAction,
                entityId = requestId,
                labId = labIdForAudit,
                details = "Tahap $stageLabel -> ${decisionState.code} untuk $requestNoForAudit ($titleForAudit)$notePart",
                skipNotification = true
            )
            val procEvent = when (decisionState) {
                ProcurementStageState.APPROVED -> "APPROVE"
                ProcurementStageState.REJECTED -> "REJECT"
                ProcurementStageState.REVISION -> "REQUEST_REVISION"
                else -> null
            }
            if (procEvent != null) {
                dispatchProcurementNotification(
                    requestId = requestId,
                    event = procEvent,
                    eventKey = "${requestId}_${stage}_${decisionState.code}_${System.currentTimeMillis() / 1000L}",
                    note = cleanNote
                )
            }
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
                    note = cleanOverallNote,
                    byNip = actor.nipNim.trim().take(50),
                    byPosition = actor.position.trim().take(80)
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
                details = "Menyaring pengajuan $requestNoForAudit ($acceptedCount/$totalItemCount item diterima)",
                skipNotification = true
            )
            dispatchProcurementNotification(
                requestId = requestId,
                event = "SCREEN_DONE",
                eventKey = "${requestId}_scr_${System.currentTimeMillis() / 1000L}",
                note = cleanOverallNote
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal menyaring pengajuan", e)
            Result.failure(e)
        }
    }

    suspend fun creatorBypassAndScreen(
        requestId: String,
        decisions: Map<String, ProcurementItemDecision>,
        overallNote: String,
        actor: UserProfile
    ): Result<Unit> {
        return try {
            require(requestId.isNotBlank()) { "ID pengajuan tidak valid." }
            require(actor.isPermanentCreatorWeb && actor.isActiveApproved && canExecuteGlobalProcurementQuery(actor)) {
                "Hanya Creator Web Permanen terverifikasi yang dapat melakukan bypass & penyaringan langsung."
            }
            FirestoreProvider.requireOnlineForAtomicTransaction("Bypass & penyaringan pengajuan alat dan bahan")

            val docRef = collection.document(requestId)
            val actorUid = actor.id.trim().ifBlank { FirestoreProvider.requireUserId() }
            val actorName = actor.name.trim().ifBlank { actor.email.ifBlank { "Creator Web" } }.take(120)
            val cleanOverallNote = overallNote.trim().take(500)

            var requestNoForAudit = ""
            var labIdForAudit = ""
            var acceptedCount = 0
            var totalItemCount = 0

            db.runTransaction { tx ->
                val snap = tx.get(docRef)
                val existing = snap.toObject(ProcurementRequest::class.java)
                    ?: throw IllegalStateException("Pengajuan tidak ditemukan.")

                require(
                    existing.status in setOf(
                        ProcurementStatus.SUBMITTED.code,
                        ProcurementStatus.REVISION_REQUESTED.code
                    )
                ) { "Bypass langsung hanya tersedia saat status Menunggu ACC atau Perlu Revisi." }
                require(existing.items.isNotEmpty()) { "Pengajuan tidak memiliki item." }

                requestNoForAudit = existing.requestNo
                labIdForAudit = existing.labId
                totalItemCount = existing.items.size

                val nowTs = Timestamp.now()
                val updatedApprovals = existing.approvals.toMutableMap()
                listOf(ProcurementWorkflow.STAGE_KEPALA_LAB, ProcurementWorkflow.STAGE_KAPROG).forEach { stageKey ->
                    val currentStage = updatedApprovals[stageKey] ?: ProcurementStage()
                    val currentState = currentStage.stageState
                    if (currentState == ProcurementStageState.PENDING || currentState == ProcurementStageState.REVISION) {
                        updatedApprovals[stageKey] = ProcurementStage(
                            state = ProcurementStageState.SKIPPED.code,
                            byUid = actorUid,
                            byName = actorName,
                            byRole = "creator_web",
                            at = nowTs,
                            note = "Dilanjutkan langsung oleh Creator Web Permanen"
                        )
                    }
                }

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

                val review = ProcurementStage(
                    state = ProcurementStatus.SCREENED.code,
                    byUid = actorUid,
                    byName = actorName,
                    byRole = "creator_web",
                    at = nowTs,
                    note = cleanOverallNote,
                    byNip = actor.nipNim.trim().take(50),
                    byPosition = actor.position.trim().take(80)
                )
                val updatedTimeline = (existing.timeline + ProcurementTimelineEntry(
                    action = "CREATOR_BYPASS_SCREENED",
                    byUid = actorUid,
                    byName = actorName,
                    byRole = review.byRole,
                    at = nowTs,
                    note = if (cleanOverallNote.isNotBlank()) {
                        "Bypass & disaring Creator ($accepted/$totalItemCount diterima): $cleanOverallNote"
                    } else {
                        "Bypass & disaring langsung oleh Creator ($accepted/$totalItemCount item diterima)."
                    }
                )).takeLast(ProcurementWorkflow.MAX_TIMELINE_ENTRIES)

                tx.update(
                    docRef,
                    mapOf(
                        "approvals" to updatedApprovals.mapValues { stageToMap(it.value) },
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
                action = "CREATOR_BYPASS_PROCUREMENT_SCREENING",
                entityId = requestId,
                labId = labIdForAudit,
                details = "Bypass persetujuan & menyaring pengajuan $requestNoForAudit ($acceptedCount/$totalItemCount item diterima)",
                skipNotification = true
            )
            dispatchProcurementNotification(
                requestId = requestId,
                event = "BYPASS_SCREEN",
                eventKey = "${requestId}_byp_${System.currentTimeMillis() / 1000L}",
                note = cleanOverallNote
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e("ProcurementRepo", "Gagal bypass & menyaring pengajuan", e)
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
        details: String,
        skipNotification: Boolean = false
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
            details = details,
            skipNotification = skipNotification
        )
    }

    private fun dispatchProcurementNotification(
        requestId: String,
        event: String,
        eventKey: String,
        note: String = ""
    ) {
        val ctx = appContext ?: return
        val cleanReqId = requestId.trim()
        if (cleanReqId.isBlank()) return
        notificationScope.launch {
            val outcome = PushDispatcherClient.dispatchProcurementEvent(
                context = ctx,
                requestId = cleanReqId,
                event = event,
                eventKey = eventKey,
                note = note,
                db = db
            )
            if (outcome is PushDispatchResult.RetryableFailure) {
                ReminderSyncCoordinator.enqueueProcurementEventDispatch(
                    context = ctx,
                    requestId = cleanReqId,
                    event = event,
                    eventKey = eventKey,
                    note = note
                )
            }
        }
    }

    private fun buildInitialApprovalsWithTimestamp(
        creatorRole: String,
        uid: String,
        name: String,
        nip: String,
        position: String,
        nowTs: Timestamp,
        approvalMode: ProcurementApprovalMode = ProcurementApprovalMode.REQUIRED_BOTH
    ): Map<String, ProcurementStage> = ProcurementRecordMapper.buildInitialApprovalsWithTimestamp(
        creatorRole = creatorRole,
        uid = uid,
        name = name,
        nip = nip,
        position = position,
        nowTs = nowTs,
        approvalMode = approvalMode
    )

    private fun sanitizeItems(items: List<ProcurementItem>): List<ProcurementItem> =
        ProcurementRecordMapper.sanitizeItems(items)

    private fun itemToMap(item: ProcurementItem): Map<String, Any> =
        ProcurementRecordMapper.itemToMap(item)

    private fun stageToMap(stage: ProcurementStage): Map<String, Any?> =
        ProcurementRecordMapper.stageToMap(stage)

    private fun timelineToMap(entry: ProcurementTimelineEntry): Map<String, Any?> =
        ProcurementRecordMapper.timelineToMap(entry)

    private fun sortRequestsDesc(items: List<ProcurementRequest>): List<ProcurementRequest> =
        ProcurementRecordMapper.sortRequestsDesc(items)

    private fun localizedValidationMessage(code: String): String =
        ProcurementRecordMapper.localizedValidationMessage(code)

    internal companion object {
        const val AUTO_PASS_THRESHOLD_MS = 24L * 60L * 60L * 1000L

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
