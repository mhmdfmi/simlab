package com.example.domain.governance

import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.GlobalAnnouncement
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.inventory.WorkstationUnit
import com.google.firebase.Timestamp
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.util.Date

data class BackupLabDto(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val isSharedRoom: Boolean = false,
    val capacity: Int = 36,
    val location: String = "",
    val isActive: Boolean = true,
    val picName: String = "",
    val picUserId: String = ""
)

data class BackupCategoryDto(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val scope: String = "INVENTORY"
)

data class BackupMajorDto(
    val id: String = "",
    val code: String = "",
    val name: String = "",
    val description: String = "",
    val logoBase64: String = ""
)

data class BackupClassDto(
    val id: String = "",
    val name: String = "",
    val gradeLevel: String = "X",
    val majorId: String = "",
    val majorCode: String = "",
    val section: String = "A"
)

data class BackupSubjectDto(
    val id: String = "",
    val subjectCodeId: String = "",
    val code: String = "",
    val name: String = "",
    val description: String = "",
    val isGeneralSubject: Boolean = false,
    val targetGradeLevels: List<String> = emptyList(),
    val targetClassIds: List<String> = emptyList(),
    val targetClassNames: List<String> = emptyList()
)

data class BackupPersonnelDto(
    val id: String = "",
    val type: String = "GURU",
    val name: String = "",
    val nip: String = "",
    val subjectIds: List<String> = emptyList(),
    val subjectNames: List<String> = emptyList(),
    val homeroomClassId: String = "",
    val homeroomClassName: String = ""
)

data class BackupAssetDto(
    val id: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val code: String = "",
    val name: String = "",
    val brand: String = "",
    val model: String = "",
    val condition: String = "GOOD",
    val status: String = "AVAILABLE",
    val totalStock: Int = 1,
    val availableStock: Int = 1,
    val goodCount: Int = 0,
    val minorDamageCount: Int = 0,
    val heavyDamageCount: Int = 0,
    val lostCount: Int = 0,
    val notes: String = "",
    val createdBy: String = ""
)

data class BackupWorkstationDto(
    val id: String = "",
    val assetId: String = "",
    val assetCode: String = "",
    val assetName: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val unitLabel: String = "",
    val serialNumber: String = "",
    val specsSummary: String = "",
    val condition: String = "GOOD",
    val notes: String = "",
    val lastMaintenanceAtMs: Long = 0L,
    val createdBy: String = ""
)

data class BackupConsumableDto(
    val id: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val code: String = "",
    val name: String = "",
    val category: String = "",
    val unit: String = "pcs",
    val currentStock: Int = 0,
    val minStock: Int = 5,
    val notes: String = "",
    val createdBy: String = "",
    val categoryId: String = ""
)

data class BackupConsumableLogDto(
    val id: String = "",
    val consumableId: String = "",
    val consumableName: String = "",
    val labId: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val txType: String = "OUT",
    val quantity: Int = 0,
    val beforeStock: Int = 0,
    val afterStock: Int = 0,
    val purposeOrSource: String = "",
    val actorId: String = "",
    val actorName: String = ""
)

data class BackupBookingDto(
    val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val scopeType: String = LabBooking.SCOPE_LAB,
    val borrowerType: String = "TEACHER",
    val borrowerName: String = "",
    val borrowerClass: String = "",
    val purpose: String = "",
    val bookingType: String = "REGULAR",
    val dayOfWeek: String = "",
    val dateString: String = "",
    val lessonHour: String = "",
    val subjectName: String = "",
    val teacherName: String = "",
    val isRecurringKBM: Boolean = false,
    val isFullDay: Boolean = false,
    val startTimeMs: Long = 0L,
    val endTimeMs: Long = 0L,
    val status: String = "PENDING",
    val createdBy: String = "",
    val createdByName: String = ""
)

data class BackupLoanDto(
    val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val borrowerType: String = "STUDENT",
    val borrowerName: String = "",
    val borrowerClass: String = "",
    val loanDateMs: Long = 0L,
    val dueDateMs: Long = 0L,
    val returnedAtMs: Long = 0L,
    val status: String = "BORROWED",
    val items: List<LoanItem> = emptyList(),
    val notes: String = "",
    val createdBy: String = "",
    val createdByName: String = ""
)

data class BackupDamageReportDto(
    val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val assetId: String = "",
    val assetName: String = "",
    val reporterName: String = "",
    val description: String = "",
    val severity: String = "MEDIUM",
    val status: String = "PENDING",
    val reportedBy: String = "",
    val actionTaken: String = ""
)

data class BackupMaintenanceDto(
    val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val assetId: String = "",
    val assetCode: String = "",
    val assetName: String = "",
    val scopeType: String = "ALL_UNITS",
    val targetUnitLabels: List<String> = emptyList(),
    val title: String = "",
    val taskType: String = "PREVENTIVE",
    val intervalDays: Int = 0,
    val recurring: Boolean = false,
    val scheduledAtMs: Long = 0L,
    val completedAtMs: Long = 0L,
    val status: String = "SCHEDULED",
    val technicianNotes: String = "",
    val createdBy: String = "",
    val createdByName: String = ""
)

data class BackupShiftLogDto(
    val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val dateString: String = "",
    val shiftPeriod: String = "MORNING",
    val powerOk: Boolean = true,
    val networkOk: Boolean = true,
    val acOk: Boolean = true,
    val cleanlinessOk: Boolean = true,
    val securityLockOk: Boolean = true,
    val summaryNotes: String = "",
    val handoverNotes: String = "",
    val createdBy: String = "",
    val createdByName: String = ""
)

data class BackupAnnouncementDto(
    val id: String = "",
    val title: String = "",
    val message: String = "",
    val priority: String = "INFO",
    val targetScope: String = "ALL",
    val targetId: String = "",
    val targetLabel: String = "",
    val isPinned: Boolean = false,
    val isActive: Boolean = true,
    val expiresAtMs: Long = 0L,
    val createdBy: String = "",
    val createdByName: String = ""
)

data class BackupProcurementStageDto(
    val state: String = "PENDING",
    val byUid: String = "",
    val byName: String = "",
    val byRole: String = "",
    val atMs: Long = 0L,
    val note: String = ""
)

data class BackupProcurementItemDecisionDto(
    val decision: String = "",
    val note: String = ""
)

data class BackupProcurementTimelineDto(
    val action: String = "",
    val byUid: String = "",
    val byName: String = "",
    val byRole: String = "",
    val atMs: Long = 0L,
    val note: String = ""
)

data class BackupProcurementRequestDto(
    val id: String = "",
    val requestNo: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val title: String = "",
    val reason: String = "",
    val priority: String = "NORMAL",
    val neededByMs: Long = 0L,
    val items: List<ProcurementItem> = emptyList(),
    val status: String = "DRAFT",
    val approvals: Map<String, BackupProcurementStageDto> = emptyMap(),
    val itemDecisions: Map<String, BackupProcurementItemDecisionDto> = emptyMap(),
    val creatorReview: BackupProcurementStageDto = BackupProcurementStageDto(state = ""),
    val timeline: List<BackupProcurementTimelineDto> = emptyList(),
    val revisionCount: Int = 0,
    val createdBy: String = "",
    val createdByName: String = "",
    val createdByRole: String = "",
    val submittedAtMs: Long = 0L
)

data class SimlabBackupBundle(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val appTag: String = "SIMLAB",
    val exportedAtMs: Long = System.currentTimeMillis(),
    val exportedBy: String = "",
    val labs: List<BackupLabDto> = emptyList(),
    val categories: List<BackupCategoryDto> = emptyList(),
    val majors: List<BackupMajorDto> = emptyList(),
    val classes: List<BackupClassDto> = emptyList(),
    val subjects: List<BackupSubjectDto> = emptyList(),
    val personnel: List<BackupPersonnelDto> = emptyList(),
    val assets: List<BackupAssetDto> = emptyList(),
    val workstations: List<BackupWorkstationDto> = emptyList(),
    val consumables: List<BackupConsumableDto> = emptyList(),
    val consumableLogs: List<BackupConsumableLogDto> = emptyList(),
    val bookings: List<BackupBookingDto> = emptyList(),
    val loans: List<BackupLoanDto> = emptyList(),
    val damageReports: List<BackupDamageReportDto> = emptyList(),
    val maintenanceTasks: List<BackupMaintenanceDto> = emptyList(),
    val shiftLogs: List<BackupShiftLogDto> = emptyList(),
    val announcements: List<BackupAnnouncementDto> = emptyList(),
    val procurementRequests: List<BackupProcurementRequestDto> = emptyList()
) {
    val totalRecordCount: Int
        get() = labs.size + categories.size + majors.size + classes.size + subjects.size +
            personnel.size + assets.size + workstations.size + consumables.size +
            consumableLogs.size + bookings.size + loans.size + damageReports.size +
            maintenanceTasks.size + shiftLogs.size + announcements.size + procurementRequests.size

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}

object BackupSerializer {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val adapter = moshi.adapter(SimlabBackupBundle::class.java).indent("  ")

    fun buildBundle(
        exportedBy: String,
        labs: List<Lab> = emptyList(),
        categories: List<AssetCategory> = emptyList(),
        majors: List<SchoolMajor> = emptyList(),
        classes: List<SchoolClass> = emptyList(),
        subjects: List<SchoolSubject> = emptyList(),
        personnel: List<SchoolPersonnel> = emptyList(),
        assets: List<Asset> = emptyList(),
        workstations: List<WorkstationUnit> = emptyList(),
        consumables: List<ConsumableItem> = emptyList(),
        consumableLogs: List<ConsumableTransaction> = emptyList(),
        bookings: List<LabBooking> = emptyList(),
        loans: List<EquipmentLoan> = emptyList(),
        damageReports: List<DamageReport> = emptyList(),
        maintenanceTasks: List<MaintenanceTask> = emptyList(),
        shiftLogs: List<LabShiftLog> = emptyList(),
        announcements: List<GlobalAnnouncement> = emptyList(),
        procurementRequests: List<ProcurementRequest> = emptyList()
    ): SimlabBackupBundle {
        return SimlabBackupBundle(
            exportedAtMs = System.currentTimeMillis(),
            exportedBy = exportedBy,
            labs = labs.map {
                BackupLabDto(it.id, it.code, it.name, it.majorId, it.majorCode, it.isSharedRoom, it.capacity, it.location, it.isActive, it.picName, it.picUserId)
            },
            categories = categories.map { BackupCategoryDto(it.id, it.name, it.description, it.scope) },
            majors = majors.map { BackupMajorDto(it.id, it.code, it.name, it.description, it.logoBase64) },
            classes = classes.map { BackupClassDto(it.id, it.name, it.gradeLevel, it.majorId, it.majorCode, it.section) },
            subjects = subjects.map {
                BackupSubjectDto(it.id, it.subjectCodeId, it.code, it.name, it.description, it.isGeneralSubject, it.targetGradeLevels, it.targetClassIds, it.targetClassNames)
            },
            personnel = personnel.map {
                BackupPersonnelDto(it.id, it.type, it.name, it.nip, it.subjectIds, it.subjectNames, it.homeroomClassId, it.homeroomClassName)
            },
            assets = assets.map {
                BackupAssetDto(
                    it.id, it.labId, it.majorId, it.majorCode, it.categoryId, it.categoryName,
                    it.code, it.name, it.brand, it.model, it.condition, it.status,
                    it.totalStock, it.availableStock, it.goodCount, it.minorDamageCount,
                    it.heavyDamageCount, it.lostCount, it.notes, it.createdBy
                )
            },
            workstations = workstations.map {
                BackupWorkstationDto(
                    it.id, it.assetId, it.assetCode, it.assetName, it.labId, it.majorId, it.majorCode,
                    it.unitLabel, it.serialNumber, it.specsSummary, it.condition, it.notes, it.lastMaintenanceAtMs, it.createdBy
                )
            },
            consumables = consumables.map {
                BackupConsumableDto(
                    it.id, it.labId, it.majorId, it.majorCode, it.code, it.name,
                    it.category, it.unit, it.currentStock, it.minStock, it.notes, it.createdBy,
                    it.categoryId
                )
            },
            consumableLogs = consumableLogs.map {
                BackupConsumableLogDto(
                    it.id, it.consumableId, it.consumableName, it.labId, it.majorId, it.majorCode,
                    it.txType, it.quantity, it.beforeStock, it.afterStock, it.purposeOrSource, it.actorId, it.actorName
                )
            },
            bookings = bookings.map {
                BackupBookingDto(
                    it.id, it.labId, it.labName, it.majorId, it.majorCode, it.scopeType,
                    it.borrowerType, it.borrowerName, it.borrowerClass, it.purpose, it.bookingType,
                    it.dayOfWeek, it.dateString, it.lessonHour, it.subjectName, it.teacherName,
                    it.isRecurringKBM, it.isFullDay, it.startTime?.toDate()?.time ?: 0L,
                    it.endTime?.toDate()?.time ?: 0L, it.status, it.createdBy, it.createdByName
                )
            },
            loans = loans.map {
                BackupLoanDto(
                    it.id, it.labId, it.labName, it.majorId, it.majorCode, it.borrowerType,
                    it.borrowerName, it.borrowerClass, it.loanDate?.toDate()?.time ?: 0L,
                    it.dueDate?.toDate()?.time ?: 0L, it.returnedAt?.toDate()?.time ?: 0L,
                    it.status, it.items, it.notes, it.createdBy, it.createdByName
                )
            },
            damageReports = damageReports.map {
                BackupDamageReportDto(
                    it.id, it.labId, it.labName, it.majorId, it.majorCode, it.assetId,
                    it.assetName, it.reporterName, it.description, it.severity, it.status,
                    it.reportedBy, it.actionTaken
                )
            },
            maintenanceTasks = maintenanceTasks.map {
                BackupMaintenanceDto(
                    it.id, it.labId, it.labName, it.majorId, it.majorCode, it.assetId,
                    it.assetCode, it.assetName, it.scopeType, it.targetUnitLabels, it.title,
                    it.taskType, it.intervalDays, it.recurring, it.scheduledAtMs, it.completedAtMs,
                    it.status, it.technicianNotes, it.createdBy, it.createdByName
                )
            },
            shiftLogs = shiftLogs.map {
                BackupShiftLogDto(
                    it.id, it.labId, it.labName, it.majorId, it.majorCode, it.dateString,
                    it.shiftPeriod, it.powerOk, it.networkOk, it.acOk, it.cleanlinessOk,
                    it.securityLockOk, it.summaryNotes, it.handoverNotes, it.createdBy, it.createdByName
                )
            },
            announcements = announcements.map {
                BackupAnnouncementDto(
                    it.id, it.title, it.message, it.priority, it.targetScope, it.targetId,
                    it.targetLabel, it.isPinned, it.isActive, it.expiresAtMs, it.createdBy, it.createdByName
                )
            },
            procurementRequests = procurementRequests.map { req ->
                BackupProcurementRequestDto(
                    id = req.id,
                    requestNo = req.requestNo,
                    labId = req.labId,
                    labName = req.labName,
                    majorId = req.majorId,
                    majorCode = req.majorCode,
                    title = req.title,
                    reason = req.reason,
                    priority = req.priority,
                    neededByMs = req.neededBy?.toDate()?.time ?: 0L,
                    items = req.items,
                    status = req.status,
                    approvals = req.approvals.mapValues { (_, st) -> stageToDto(st) },
                    itemDecisions = req.itemDecisions.mapValues { (_, dec) ->
                        BackupProcurementItemDecisionDto(dec.decision, dec.note)
                    },
                    creatorReview = stageToDto(req.creatorReview),
                    timeline = req.timeline.map { entry ->
                        BackupProcurementTimelineDto(
                            action = entry.action,
                            byUid = entry.byUid,
                            byName = entry.byName,
                            byRole = entry.byRole,
                            atMs = entry.at?.toDate()?.time ?: 0L,
                            note = entry.note
                        )
                    },
                    revisionCount = req.revisionCount,
                    createdBy = req.createdBy,
                    createdByName = req.createdByName,
                    createdByRole = req.createdByRole,
                    submittedAtMs = req.submittedAt?.toDate()?.time ?: 0L
                )
            }
        )
    }

    private fun stageToDto(stage: ProcurementStage): BackupProcurementStageDto = BackupProcurementStageDto(
        state = stage.state,
        byUid = stage.byUid,
        byName = stage.byName,
        byRole = stage.byRole,
        atMs = stage.at?.toDate()?.time ?: 0L,
        note = stage.note
    )

    fun toJson(bundle: SimlabBackupBundle): String = adapter.toJson(bundle)

    fun fromJson(json: String): Result<SimlabBackupBundle> = runCatching {
        val parsed = adapter.fromJson(json)
            ?: throw IllegalArgumentException("Berkas JSON cadangan tidak dapat dibaca / kosong.")
        require(parsed.appTag == "SIMLAB") {
            "File JSON bukan berkas cadangan SIMLAB yang valid."
        }
        require(parsed.schemaVersion in 1..SimlabBackupBundle.CURRENT_SCHEMA_VERSION) {
            "Versi skema cadangan (${parsed.schemaVersion}) tidak didukung."
        }
        parsed
    }

    fun millisToTimestamp(ms: Long): Timestamp? = if (ms > 0L) Timestamp(Date(ms)) else null
}
