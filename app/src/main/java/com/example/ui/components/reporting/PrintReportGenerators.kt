package com.example.ui.components.reporting

import android.graphics.Bitmap
import android.util.Base64
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.inventory.LabShiftLogRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.inventory.StockOpnameRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.inventory.WorkstationRepository
import com.example.report.builders.CombinedReportBuilder
import com.example.report.builders.CombinedReportInput
import com.example.report.builders.CombinedReportSection
import com.example.report.builders.ConsumableReportBuilder
import com.example.report.builders.ConsumableReportInput
import com.example.report.builders.DamageReportOfficialBuilder
import com.example.report.builders.DamageReportOfficialInput
import com.example.report.builders.EquipmentLoanReportBuilder
import com.example.report.builders.EquipmentLoanReportInput
import com.example.report.builders.InventoryReportBuilder
import com.example.report.builders.InventoryReportInput
import com.example.report.builders.LabBookingSemesterReportBuilder
import com.example.report.builders.LabBookingSemesterReportInput
import com.example.report.builders.MaintenanceMonthlyReportBuilder
import com.example.report.builders.MaintenanceMonthlyReportInput
import com.example.report.builders.ProcurementReportBuilder
import com.example.report.builders.ProcurementReportInput
import com.example.report.shared.ReportDocument
import com.example.report.shared.ReportFormat
import com.example.report.shared.ReportType
import com.example.report.shared.ResolvedSigner
import com.example.report.builders.ShiftLogbookReportBuilder
import com.example.report.builders.ShiftLogbookReportInput
import com.example.report.shared.SignerKey
import com.example.report.shared.SignerMode
import com.example.report.shared.SignerOptions
import com.example.report.builders.StockOpnameReportBuilder
import com.example.report.builders.StockOpnameReportInput
import com.example.util.QrCodeUtils
import com.example.util.ScheduleTimeUtils
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import java.io.ByteArrayOutputStream
import java.io.File

internal data class GeneratedReportArtifact(
    val file: File,
    val format: ReportFormat,
    val docNo: String,
    val document: ReportDocument,
    val verificationCode: String = "",
    val verificationRegistered: Boolean = false,
    val verificationError: String? = null,
    val verificationStatus: String = com.example.data.model.reporting.ReportVerificationRecord.STATUS_PENDING,
    val savedToDevice: Boolean = false,
    val sharedConfirmed: Boolean = false,
    val openedExternally: Boolean = false,
    val deliveryTarget: String = ""
) {
    val isConfirmedActive: Boolean
        get() = verificationStatus.equals(
            com.example.data.model.reporting.ReportVerificationRecord.STATUS_ACTIVE,
            ignoreCase = true
        ) || savedToDevice || sharedConfirmed || openedExternally
}

internal data class BuiltReportSpec(
    val type: ReportType,
    val docNo: String,
    val fileName: String,
    val document: ReportDocument,
    val itemCount: Int,
    val title: String,
    val labId: String,
    val labName: String,
    val majorId: String,
    val majorCode: String,
    val typeLabel: String
)

internal data class ReportGeneratorDependencies(
    val inventoryRepository: InventoryRepository,
    val consumableRepository: ConsumableRepository,
    val workstationRepository: WorkstationRepository,
    val maintenanceRepository: MaintenanceRepository? = null,
    val bookingRepository: BookingRepository? = null,
    val loanRepository: LoanRepository? = null,
    val damageReportRepository: DamageReportRepository? = null,
    val stockOpnameRepository: StockOpnameRepository? = null,
    val labShiftLogRepository: LabShiftLogRepository? = null,
    val systemConfigRepository: SystemConfigRepository? = null,
    val kbmExclusionRepository: KbmExclusionRepository? = null
)

internal data class ReportBuildRequestParams(
    val targetType: ReportType,
    val effectiveLab: Lab?,
    val activeRequest: ProcurementRequest?,
    val allLabs: List<Lab>,
    val allowedLabCodes: List<String>?,
    val majors: List<SchoolMajor>,
    val generalInfo: SystemGeneralInfo,
    val logoBytes: ByteArray?,
    val selectedFormat: ReportFormat,
    val currentOptions: SignerOptions,
    val resolvedSigners: List<ResolvedSigner>,
    val nowMs: Long,
    val printedByName: String,
    val verificationCode: String,
    val verifyQrBytes: ByteArray?,
    val includeConsumables: Boolean,
    val includeWorkstations: Boolean,
    val selectedMonth: Int,
    val selectedYear: Int,
    val startDateIso: String,
    val endDateIso: String,
    val combinedTypes: Set<ReportType> = emptySet(),
    val operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
)

internal fun ReportType.requiresDateRange(): Boolean = when (this) {
    ReportType.LAB_BOOKING,
    ReportType.EQUIPMENT_LOAN,
    ReportType.DAMAGE_REPORT,
    ReportType.CONSUMABLE,
    ReportType.STOCK_OPNAME,
    ReportType.SHIFT_LOGBOOK -> true
    else -> false
}

internal fun ReportGeneratorDependencies.supportsReportType(type: ReportType): Boolean = when (type) {
    ReportType.INVENTORY,
    ReportType.PROCUREMENT,
    ReportType.CONSUMABLE,
    ReportType.COMBINED -> true
    ReportType.MAINTENANCE -> maintenanceRepository != null
    ReportType.LAB_BOOKING -> bookingRepository != null
    ReportType.EQUIPMENT_LOAN -> loanRepository != null
    ReportType.DAMAGE_REPORT -> damageReportRepository != null
    ReportType.STOCK_OPNAME -> stockOpnameRepository != null
    ReportType.SHIFT_LOGBOOK -> labShiftLogRepository != null
}

internal fun computeExpectedDocNo(
    type: ReportType,
    labCode: String?,
    activeRequest: ProcurementRequest?,
    selectedMonth: Int,
    selectedYear: Int,
    nowMs: Long,
    timeZoneId: String
): String {
    val tz = timeZoneId.ifBlank { "Asia/Jakarta" }
    return when (type) {
        ReportType.INVENTORY -> InventoryReportBuilder.buildDocNo(labCode?.ifBlank { "ALL" } ?: "ALL", nowMs, tz)
        ReportType.PROCUREMENT -> activeRequest?.requestNo?.trim().orEmpty().ifBlank { activeRequest?.id.orEmpty() }
        ReportType.MAINTENANCE -> MaintenanceMonthlyReportBuilder.buildDocNo(labCode, selectedMonth, selectedYear, nowMs, tz)
        ReportType.LAB_BOOKING -> LabBookingSemesterReportBuilder.buildDocNo(labCode, nowMs, tz)
        ReportType.EQUIPMENT_LOAN -> EquipmentLoanReportBuilder.buildDocNo(labCode, nowMs, tz)
        ReportType.DAMAGE_REPORT -> DamageReportOfficialBuilder.buildDocNo(labCode, nowMs, tz)
        ReportType.CONSUMABLE -> ConsumableReportBuilder.buildDocNo(labCode, nowMs, tz)
        ReportType.STOCK_OPNAME -> StockOpnameReportBuilder.buildDocNo(labCode, nowMs, tz)
        ReportType.SHIFT_LOGBOOK -> ShiftLogbookReportBuilder.buildDocNo(labCode, nowMs, tz)
        ReportType.COMBINED -> CombinedReportBuilder.buildDocNo(labCode, nowMs, tz)
    }
}

internal suspend fun buildReportSpec(
    params: ReportBuildRequestParams,
    deps: ReportGeneratorDependencies
): BuiltReportSpec {
    return if (params.targetType == ReportType.COMBINED) {
        buildCombinedSpec(params, deps)
    } else {
        buildSingleSpec(params.targetType, params, deps)
    }
}

private suspend fun buildCombinedSpec(
    params: ReportBuildRequestParams,
    deps: ReportGeneratorDependencies
): BuiltReportSpec {
    val ordered = ReportType.INDIVIDUAL_TYPES.filter { it in params.combinedTypes }
    require(ordered.isNotEmpty()) { "Pilih minimal 1 jenis laporan untuk digabungkan." }

    val tz = params.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
    val lab = params.effectiveLab
    val labCode = lab?.code?.trim()?.ifBlank { "ALL" } ?: "ALL"
    val labName = lab?.name?.trim()?.ifBlank { labCode } ?: "Semua Lab dalam Cakupan"
    val majorObj = params.majors.firstOrNull {
        lab != null && (it.id.equals(lab.effectiveMajorId(), true) || it.code.equals(lab.effectiveMajorCode(), true))
    }
    val majorId = lab?.effectiveMajorId().orEmpty().ifBlank { "UMUM" }
    val majorCode = lab?.effectiveMajorCode().orEmpty().ifBlank { "UMUM" }
    val majorName = majorObj?.name?.trim().orEmpty().ifBlank { majorCode }
    val majorLogoBytes = decodeBase64ImageBytes(majorObj?.logoBase64.orEmpty())

    val sections = mutableListOf<CombinedReportSection>()
    for (subType in ordered) {
        val childParams = params.copy(
            targetType = subType,
            verificationCode = "",
            verifyQrBytes = null
        )
        val spec = buildSingleSpec(subType, childParams, deps)
        sections += CombinedReportSection(
            type = subType,
            title = subType.titleId(),
            itemCount = spec.itemCount,
            document = spec.document
        )
    }

    val periodParts = mutableListOf<String>()
    if (ReportType.MAINTENANCE in ordered) {
        val monthName = com.example.report.shared.OperationalReportScaffold.monthNameId(params.selectedMonth)
        periodParts += "Perawatan: $monthName ${params.selectedYear}"
    }
    if (ordered.any { it.requiresDateRange() }) {
        val range = if (params.startDateIso.isNotBlank() && params.endDateIso.isNotBlank()) {
            "${ScheduleTimeUtils.formatIndonesianDate(params.startDateIso)} s.d. ${ScheduleTimeUtils.formatIndonesianDate(params.endDateIso)}"
        } else {
            "Semua Periode"
        }
        periodParts += "Periode: $range"
    }
    val periodLabel = periodParts.joinToString(" • ").ifBlank {
        "Cakupan: $labName"
    }

    val docNo = CombinedReportBuilder.buildDocNo(lab?.code, params.nowMs, tz)
    val fileName = CombinedReportBuilder.buildFileName(lab?.code, params.nowMs, params.selectedFormat, tz)
    val doc = CombinedReportBuilder.build(
        CombinedReportInput(
            generalInfo = params.generalInfo,
            schoolLogoBytes = params.logoBytes,
            majorLogoBytes = majorLogoBytes,
            lab = lab,
            majorName = majorName,
            periodLabel = periodLabel,
            sections = sections,
            resolvedSigners = params.resolvedSigners,
            printedAtMs = params.nowMs,
            printedByName = params.printedByName,
            verificationCode = params.verificationCode,
            verificationQrBytes = params.verifyQrBytes
        )
    )

    return BuiltReportSpec(
        type = ReportType.COMBINED,
        docNo = docNo,
        fileName = fileName,
        document = doc,
        itemCount = sections.sumOf { it.itemCount.coerceAtLeast(0) },
        title = "Laporan Gabungan (${sections.size} Jenis) • $labName",
        labId = labCode,
        labName = labName,
        majorId = majorId,
        majorCode = majorCode,
        typeLabel = "Gabungan (${sections.size} Laporan)"
    )
}

private suspend fun buildSingleSpec(
    type: ReportType,
    params: ReportBuildRequestParams,
    deps: ReportGeneratorDependencies
): BuiltReportSpec {
    val tz = params.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
    val lab = params.effectiveLab
    val labFilter = lab?.code?.trim()?.ifBlank { "ALL" } ?: "ALL"
    val labName = lab?.name?.trim()?.ifBlank { labFilter } ?: "Semua Lab dalam Cakupan"
    val majorObj = params.majors.firstOrNull {
        lab != null && (it.id.equals(lab.effectiveMajorId(), true) || it.code.equals(lab.effectiveMajorCode(), true))
    }
    val majorId = lab?.effectiveMajorId().orEmpty().ifBlank { "UMUM" }
    val majorCode = lab?.effectiveMajorCode().orEmpty().ifBlank { "UMUM" }
    val majorName = majorObj?.name?.trim().orEmpty().ifBlank { majorCode }
    val majorLogoBytes = decodeBase64ImageBytes(majorObj?.logoBase64.orEmpty())

    return when (type) {
        ReportType.INVENTORY -> {
            val syntheticAllLab = Lab(
                id = "ALL",
                code = "ALL",
                name = "Semua Lab dalam Cakupan",
                majorId = majorId,
                majorCode = majorCode
            )
            val targetLab = lab ?: syntheticAllLab
            val (assets, consumables, workstations) = coroutineScope {
                val aDef = async { deps.inventoryRepository.getAssetsForReport(targetLab.code, params.allowedLabCodes) }
                val cDef = async {
                    if (params.includeConsumables) deps.consumableRepository.getConsumablesForReport(targetLab.code, params.allowedLabCodes)
                    else emptyList()
                }
                val wDef = async {
                    if (params.includeWorkstations) deps.workstationRepository.getUnitsForReport(targetLab.code, params.allowedLabCodes)
                    else emptyList()
                }
                Triple(aDef.await(), cDef.await(), wDef.await())
            }
            val docNo = InventoryReportBuilder.buildDocNo(targetLab.code, params.nowMs, tz)
            val fileName = InventoryReportBuilder.buildFileName(targetLab.code, params.nowMs, params.selectedFormat, tz)
            val doc = InventoryReportBuilder.build(
                InventoryReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = targetLab,
                    majorName = majorName,
                    assets = assets,
                    consumables = consumables,
                    workstations = workstations,
                    includeConsumables = params.includeConsumables,
                    includeWorkstations = params.includeWorkstations,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.INVENTORY,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = assets.size,
                title = "Laporan Inventaris ${targetLab.name.ifBlank { targetLab.code }}",
                labId = targetLab.code,
                labName = targetLab.name,
                majorId = targetLab.effectiveMajorId(),
                majorCode = targetLab.effectiveMajorCode(),
                typeLabel = "Inventaris"
            )
        }

        ReportType.PROCUREMENT -> {
            val req = params.activeRequest ?: error("Pengajuan tidak ditemukan.")
            val reqMajorObj = params.majors.firstOrNull {
                it.id.equals(req.majorId, true) || it.code.equals(req.majorCode, true)
            }
            val reqMajorName = reqMajorObj?.name?.trim().orEmpty().ifBlank { req.majorCode }
            val reqMajorLogo = decodeBase64ImageBytes(reqMajorObj?.logoBase64.orEmpty())
            val docNo = req.requestNo.trim().ifBlank { req.id }
            val fileName = ProcurementReportBuilder.buildFileName(docNo, params.selectedFormat)
            val doc = ProcurementReportBuilder.build(
                ProcurementReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = reqMajorLogo,
                    request = req,
                    majorName = reqMajorName,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.PROCUREMENT,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = req.items.size,
                title = req.title.ifBlank { "Formulir Pengajuan $docNo" },
                labId = req.labId,
                labName = req.labName,
                majorId = req.majorId,
                majorCode = req.majorCode,
                typeLabel = "Pengajuan"
            )
        }

        ReportType.MAINTENANCE -> {
            val repo = deps.maintenanceRepository ?: error("Repositori perawatan belum tersedia.")
            val tasks = repo.getTasksForReport(labFilter, params.allowedLabCodes)
            val filteredCount = MaintenanceMonthlyReportBuilder.filterTasksForMonth(
                tasks = tasks,
                lab = lab,
                month1To12 = params.selectedMonth,
                year = params.selectedYear,
                timeZoneId = tz
            ).size
            val docNo = MaintenanceMonthlyReportBuilder.buildDocNo(lab?.code, params.selectedMonth, params.selectedYear, params.nowMs, tz)
            val fileName = MaintenanceMonthlyReportBuilder.buildFileName(lab?.code, params.selectedMonth, params.selectedYear, params.selectedFormat)
            val doc = MaintenanceMonthlyReportBuilder.build(
                MaintenanceMonthlyReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = lab,
                    majorName = majorName,
                    month1To12 = params.selectedMonth,
                    year = params.selectedYear,
                    tasks = tasks,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.MAINTENANCE,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = filteredCount,
                title = "Laporan Bulanan Perawatan ($labName)",
                labId = labFilter,
                labName = labName,
                majorId = majorId,
                majorCode = majorCode,
                typeLabel = "Perawatan Bulanan"
            )
        }

        ReportType.LAB_BOOKING -> {
            val repo = deps.bookingRepository ?: error("Repositori peminjaman lab belum tersedia.")
            val rangeErr = ScheduleTimeUtils.validateSemesterRange(params.startDateIso, params.endDateIso)
            require(rangeErr == null) { rangeErr ?: "Rentang tanggal semester tidak valid." }

            val (bookings, schoolHours, exclusions) = coroutineScope {
                val bDef = async { repo.loadSemesterBookingsForReport(params.startDateIso, params.endDateIso, labFilter, params.allowedLabCodes) }
                val hDef = async { deps.systemConfigRepository?.getSchoolOperationalHoursOnce() ?: SchoolOperationalHours() }
                val eDef = async {
                    deps.kbmExclusionRepository?.getExclusionsOnce(labFilter, params.allowedLabCodes) ?: emptyList<KbmExclusion>()
                }
                Triple(bDef.await(), hDef.await(), eDef.await())
            }
            val docNo = LabBookingSemesterReportBuilder.buildDocNo(lab?.code, params.nowMs, tz)
            val fileName = LabBookingSemesterReportBuilder.buildFileName(lab?.code, params.startDateIso, params.endDateIso, params.selectedFormat)
            val doc = LabBookingSemesterReportBuilder.build(
                LabBookingSemesterReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = lab,
                    majorName = majorName,
                    startDateIso = params.startDateIso,
                    endDateIso = params.endDateIso,
                    schoolHours = schoolHours,
                    bookings = bookings,
                    kbmExclusions = exclusions,
                    allLabs = params.allLabs,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes,
                    operationalPolicy = params.operationalPolicy
                )
            )
            BuiltReportSpec(
                type = ReportType.LAB_BOOKING,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = bookings.size,
                title = "Laporan Peminjaman Ruang Lab ($labName)",
                labId = labFilter,
                labName = labName,
                majorId = majorId,
                majorCode = majorCode,
                typeLabel = "Peminjaman Lab"
            )
        }

        ReportType.EQUIPMENT_LOAN -> {
            val repo = deps.loanRepository ?: error("Repositori peminjaman alat belum tersedia.")
            val loans = repo.getLoansForReport(labFilter, params.allowedLabCodes)
            val count = EquipmentLoanReportBuilder.filterLoans(loans, lab, params.startDateIso, params.endDateIso, tz).size
            val docNo = EquipmentLoanReportBuilder.buildDocNo(lab?.code, params.nowMs, tz)
            val fileName = EquipmentLoanReportBuilder.buildFileName(lab?.code, params.nowMs, params.selectedFormat, tz)
            val doc = EquipmentLoanReportBuilder.build(
                EquipmentLoanReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = lab,
                    majorName = majorName,
                    startDateIso = params.startDateIso,
                    endDateIso = params.endDateIso,
                    loans = loans,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.EQUIPMENT_LOAN,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = count,
                title = "Laporan Peminjaman Alat ($labName)",
                labId = labFilter,
                labName = labName,
                majorId = majorId,
                majorCode = majorCode,
                typeLabel = "Peminjaman Alat"
            )
        }

        ReportType.DAMAGE_REPORT -> {
            val repo = deps.damageReportRepository ?: error("Repositori laporan kerusakan belum tersedia.")
            val reports = repo.getReportsForReport(labFilter, params.allowedLabCodes)
            val count = DamageReportOfficialBuilder.filterReports(reports, lab, params.startDateIso, params.endDateIso, tz).size
            val docNo = DamageReportOfficialBuilder.buildDocNo(lab?.code, params.nowMs, tz)
            val fileName = DamageReportOfficialBuilder.buildFileName(lab?.code, params.nowMs, params.selectedFormat, tz)
            val doc = DamageReportOfficialBuilder.build(
                DamageReportOfficialInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = lab,
                    majorName = majorName,
                    startDateIso = params.startDateIso,
                    endDateIso = params.endDateIso,
                    reports = reports,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.DAMAGE_REPORT,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = count,
                title = "Laporan Kerusakan Aset ($labName)",
                labId = labFilter,
                labName = labName,
                majorId = majorId,
                majorCode = majorCode,
                typeLabel = "Kerusakan Aset"
            )
        }

        ReportType.CONSUMABLE -> {
            val (items, transactions) = coroutineScope {
                val iDef = async { deps.consumableRepository.getConsumablesForReport(labFilter, params.allowedLabCodes) }
                val tDef = async { deps.consumableRepository.getConsumableTransactionsForReport(labFilter, params.allowedLabCodes) }
                iDef.await() to tDef.await()
            }
            val count = ConsumableReportBuilder.filterItems(items, lab).size
            val docNo = ConsumableReportBuilder.buildDocNo(lab?.code, params.nowMs, tz)
            val fileName = ConsumableReportBuilder.buildFileName(lab?.code, params.nowMs, params.selectedFormat, tz)
            val doc = ConsumableReportBuilder.build(
                ConsumableReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = lab,
                    majorName = majorName,
                    startDateIso = params.startDateIso,
                    endDateIso = params.endDateIso,
                    items = items,
                    transactions = transactions,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.CONSUMABLE,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = count,
                title = "Laporan Bahan Habis Pakai ($labName)",
                labId = labFilter,
                labName = labName,
                majorId = majorId,
                majorCode = majorCode,
                typeLabel = "Bahan Habis Pakai"
            )
        }

        ReportType.STOCK_OPNAME -> {
            val repo = deps.stockOpnameRepository ?: error("Repositori stock opname belum tersedia.")
            val (sessions, itemsBySession) = repo.getOpnameDataForReport(labFilter, params.allowedLabCodes)
            val count = StockOpnameReportBuilder.filterSessions(sessions, lab, params.startDateIso, params.endDateIso, tz).size
            val docNo = StockOpnameReportBuilder.buildDocNo(lab?.code, params.nowMs, tz)
            val fileName = StockOpnameReportBuilder.buildFileName(lab?.code, params.nowMs, params.selectedFormat, tz)
            val doc = StockOpnameReportBuilder.build(
                StockOpnameReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = lab,
                    majorName = majorName,
                    startDateIso = params.startDateIso,
                    endDateIso = params.endDateIso,
                    sessions = sessions,
                    itemsBySession = itemsBySession,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.STOCK_OPNAME,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = count,
                title = "Laporan Stock Opname ($labName)",
                labId = labFilter,
                labName = labName,
                majorId = majorId,
                majorCode = majorCode,
                typeLabel = "Stock Opname"
            )
        }

        ReportType.SHIFT_LOGBOOK -> {
            val repo = deps.labShiftLogRepository ?: error("Repositori logbook shift belum tersedia.")
            val logs = repo.getShiftLogsForReport(labFilter, params.allowedLabCodes)
            val count = ShiftLogbookReportBuilder.filterLogs(logs, lab, params.startDateIso, params.endDateIso, tz).size
            val docNo = ShiftLogbookReportBuilder.buildDocNo(lab?.code, params.nowMs, tz)
            val fileName = ShiftLogbookReportBuilder.buildFileName(lab?.code, params.nowMs, params.selectedFormat, tz)
            val doc = ShiftLogbookReportBuilder.build(
                ShiftLogbookReportInput(
                    generalInfo = params.generalInfo,
                    schoolLogoBytes = params.logoBytes,
                    majorLogoBytes = majorLogoBytes,
                    lab = lab,
                    majorName = majorName,
                    startDateIso = params.startDateIso,
                    endDateIso = params.endDateIso,
                    logs = logs,
                    options = params.currentOptions,
                    resolvedSigners = params.resolvedSigners,
                    printedAtMs = params.nowMs,
                    printedByName = params.printedByName,
                    verificationCode = params.verificationCode,
                    verificationQrBytes = params.verifyQrBytes
                )
            )
            BuiltReportSpec(
                type = ReportType.SHIFT_LOGBOOK,
                docNo = docNo,
                fileName = fileName,
                document = doc,
                itemCount = count,
                title = "Laporan Logbook Shift Lab ($labName)",
                labId = labFilter,
                labName = labName,
                majorId = majorId,
                majorCode = majorCode,
                typeLabel = "Logbook Shift Lab"
            )
        }

        ReportType.COMBINED -> error("Gunakan buildCombinedSpec untuk laporan gabungan.")
    }
}

internal fun decodeBase64ImageBytes(raw: String): ByteArray? {
    val clean = raw.trim().substringAfter("base64,", raw.trim())
    if (clean.isBlank()) return null
    return runCatching { Base64.decode(clean, Base64.DEFAULT) }
        .getOrNull()
        ?.takeIf { it.isNotEmpty() }
}

internal fun generateQrPngBytes(payload: String, sizePx: Int = 320): ByteArray? {
    val bitmap = QrCodeUtils.generateQrBitmap(payload, sizePx) ?: return null
    return ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }.takeIf { it.isNotEmpty() }
}

internal fun buildSignerSummary(resolvedSigners: List<ResolvedSigner>): String {
    val enabledSigners = resolvedSigners.filter { it.enabled }
    if (enabledSigners.isEmpty()) return "Tanpa blok tanda tangan"
    return enabledSigners.joinToString("; ") { signer ->
        val role = when (signer.key) {
            SignerKey.PENGELOLA -> "Pengelola"
            SignerKey.KEPALA_LAB -> "Kepala Lab"
            SignerKey.KAPROG -> "Kaprog"
        }
        val mode = if (signer.effectiveMode == SignerMode.DIGITAL) "Digital" else "Manual"
        val person = signer.name.trim().ifBlank { "-" }
        "$role: $person ($mode)"
    }.take(240)
}

internal suspend fun logReportAudit(
    auditRepository: AuditRepository,
    actor: UserProfile,
    typeLabel: String,
    format: ReportFormat,
    docNo: String,
    verificationCode: String,
    labId: String,
    majorId: String,
    majorCode: String,
    resolvedSigners: List<ResolvedSigner>
) {
    val hasDigital = resolvedSigners.any { it.enabled && it.effectiveMode == SignerMode.DIGITAL }
    val action = if (hasDigital) "PRINT_REPORT_DIGITAL_SIGNATURE" else "PRINT_REPORT"
    val formatLabel = if (format == ReportFormat.DOCX) "Word" else "PDF"

    fun signerStateLabel(key: SignerKey): String {
        val s = resolvedSigners.firstOrNull { it.key == key }
        return when {
            s == null || !s.enabled -> "mati"
            s.effectiveMode == SignerMode.DIGITAL -> "digital"
            else -> "manual"
        }
    }

    val details = "$typeLabel • $formatLabel • Verifikasi: $verificationCode • TTD: Pengelola=${signerStateLabel(SignerKey.PENGELOLA)}, Kepala Lab=${signerStateLabel(SignerKey.KEPALA_LAB)}, Kaprog=${signerStateLabel(SignerKey.KAPROG)}"
    auditRepository.logActivity(
        actorId = actor.id,
        actorName = actor.name.ifBlank { actor.email },
        actorRole = actor.role,
        action = action,
        entityType = "REPORT",
        entityId = docNo,
        labId = labId,
        details = details,
        majorId = majorId,
        majorCode = majorCode
    )
}
