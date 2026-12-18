package com.example.domain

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
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementItemDecision
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.procurement.ProcurementTimelineEntry
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.inventory.WorkstationUnit
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import com.example.domain.governance.BackupSerializer

class BackupSerializerRoundTripTest {

    @Test
    fun buildToJsonAndFromJson_roundTripsAll16DtoCollections() {
        val now = Timestamp(Date(1_760_000_000_000L))
        val bundle = BackupSerializer.buildBundle(
            exportedBy = "creator@smk.sch.id",
            labs = listOf(
                Lab(
                    id = "TKJ1",
                    code = "TKJ1",
                    name = "Lab TKJ 1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    isSharedRoom = false,
                    capacity = 36,
                    location = "Gedung B",
                    isActive = true,
                    picName = "Pak Budi",
                    picUserId = "uid_pic_1"
                )
            ),
            categories = listOf(
                AssetCategory(id = "cat_net", name = "Jaringan", description = "Router & Switch")
            ),
            majors = listOf(
                SchoolMajor(
                    id = "MAJOR_TKJ",
                    code = "TKJ",
                    name = "Teknik Komputer dan Jaringan",
                    description = "Prodi TKJ",
                    logoBase64 = "data:image/png;base64,iVBORw0KGgo="
                )
            ),
            classes = listOf(
                SchoolClass(id = "cls_11_tkj_a", name = "XI TKJ A", gradeLevel = "XI", majorId = "MAJOR_TKJ", majorCode = "TKJ", section = "A")
            ),
            subjects = listOf(
                SchoolSubject(
                    id = "subj_asj",
                    subjectCodeId = "sc_asj",
                    code = "ASJ",
                    name = "Administrasi Sistem Jaringan",
                    description = "Praktik Linux Server",
                    isGeneralSubject = false,
                    targetGradeLevels = listOf("XI"),
                    targetClassIds = listOf("cls_11_tkj_a"),
                    targetClassNames = listOf("XI TKJ A")
                )
            ),
            personnel = listOf(
                SchoolPersonnel(
                    id = "pers_1",
                    type = "GURU",
                    name = "Budi Santoso, S.Kom",
                    nip = "198501012010011001",
                    subjectIds = listOf("subj_asj"),
                    subjectNames = listOf("ASJ"),
                    homeroomClassId = "cls_11_tkj_a",
                    homeroomClassName = "XI TKJ A"
                )
            ),
            assets = listOf(
                Asset(
                    id = "ast_1",
                    labId = "TKJ1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    categoryId = "cat_net",
                    categoryName = "Jaringan",
                    code = "AST-TKJ1-001",
                    name = "MikroTik RB750Gr3",
                    brand = "MikroTik",
                    model = "RB750Gr3",
                    condition = "GOOD",
                    status = "AVAILABLE",
                    totalStock = 12,
                    availableStock = 10,
                    goodCount = 11,
                    minorDamageCount = 1,
                    heavyDamageCount = 0,
                    lostCount = 0,
                    notes = "Siap uji UKK",
                    createdBy = "uid_creator"
                )
            ),
            workstations = listOf(
                WorkstationUnit(
                    id = "ws_1",
                    assetId = "ast_1",
                    assetCode = "AST-TKJ1-001",
                    assetName = "PC Praktik",
                    labId = "TKJ1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    unitLabel = "PC-01",
                    serialNumber = "SN-001-XYZ",
                    specsSummary = "i5 / 16GB / 512GB SSD",
                    condition = "GOOD",
                    notes = "Normal",
                    lastMaintenanceAtMs = 1_759_000_000_000L,
                    createdBy = "uid_creator"
                )
            ),
            consumables = listOf(
                ConsumableItem(
                    id = "cons_1",
                    labId = "TKJ1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    code = "BHP-UTP-01",
                    name = "Konektor RJ45",
                    categoryId = "cat_bhp_utp",
                    category = "Kabel & Konektor",
                    unit = "pcs",
                    currentStock = 80,
                    minStock = 20,
                    notes = "Cat6",
                    createdBy = "uid_creator"
                )
            ),
            consumableLogs = listOf(
                ConsumableTransaction(
                    id = "clog_1",
                    consumableId = "cons_1",
                    consumableName = "Konektor RJ45",
                    labId = "TKJ1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    txType = "OUT",
                    quantity = 20,
                    beforeStock = 100,
                    afterStock = 80,
                    purposeOrSource = "Praktikum Crimping",
                    actorId = "uid_creator",
                    actorName = "Creator"
                )
            ),
            bookings = listOf(
                LabBooking(
                    id = "bkg_1",
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    scopeType = LabBooking.SCOPE_LAB,
                    borrowerType = "TEACHER",
                    borrowerName = "Budi Santoso",
                    borrowerClass = "XI TKJ A",
                    purpose = "Praktik Routing",
                    bookingType = "REGULAR",
                    dayOfWeek = "SENIN",
                    dateString = "2026-12-07",
                    lessonHour = "1-3",
                    subjectName = "ASJ",
                    teacherName = "Budi Santoso",
                    isRecurringKBM = false,
                    isFullDay = false,
                    startTime = now,
                    endTime = now,
                    status = "APPROVED",
                    createdBy = "uid_creator",
                    createdByName = "Creator"
                )
            ),
            loans = listOf(
                EquipmentLoan(
                    id = "loan_1",
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    borrowerType = "STUDENT",
                    borrowerName = "Andi Pratama",
                    borrowerClass = "XI TKJ A",
                    loanDate = now,
                    dueDate = now,
                    returnedAt = null,
                    status = "BORROWED",
                    items = listOf(
                        LoanItem(
                            assetId = "ast_1",
                            assetName = "MikroTik RB750Gr3",
                            quantity = 2,
                            conditionOut = "GOOD",
                            conditionIn = "GOOD"
                        )
                    ),
                    notes = "Untuk lomba LKS",
                    createdBy = "uid_creator",
                    createdByName = "Creator"
                )
            ),
            damageReports = listOf(
                DamageReport(
                    id = "dmg_1",
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    assetId = "ast_1",
                    assetName = "MikroTik RB750Gr3",
                    reporterName = "Budi Santoso",
                    description = "Port ether4 longgar",
                    severity = "LOW",
                    status = "PENDING",
                    reportedBy = "uid_creator",
                    actionTaken = ""
                )
            ),
            maintenanceTasks = listOf(
                MaintenanceTask(
                    id = "mnt_1",
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    assetId = "ast_1",
                    assetCode = "AST-TKJ1-001",
                    assetName = "MikroTik RB750Gr3",
                    scopeType = "SPECIFIC_UNITS",
                    targetUnitLabels = listOf("PC-01", "PC-02"),
                    title = "Pembersihan Berkala",
                    taskType = "CLEANING",
                    intervalDays = 30,
                    recurring = true,
                    scheduledAtMs = 1_760_100_000_000L,
                    completedAtMs = 0L,
                    status = "SCHEDULED",
                    technicianNotes = "Siapkan kuas dan blower",
                    createdBy = "uid_creator",
                    createdByName = "Creator"
                )
            ),
            shiftLogs = listOf(
                LabShiftLog(
                    id = "shf_1",
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    dateString = "2026-12-06",
                    shiftPeriod = "MORNING",
                    powerOk = true,
                    networkOk = true,
                    acOk = true,
                    cleanlinessOk = true,
                    securityLockOk = true,
                    summaryNotes = "Semua perangkat aman",
                    handoverNotes = "Lanjut shift siang",
                    createdBy = "uid_creator",
                    createdByName = "Creator"
                )
            ),
            announcements = listOf(
                GlobalAnnouncement(
                    id = "ann_1",
                    title = "Jadwal UKK",
                    message = "Pastikan perangkat siap dipakai.",
                    priority = "URGENT",
                    targetScope = "ALL",
                    targetId = "",
                    targetLabel = "Semua Lab",
                    isPinned = true,
                    isActive = true,
                    expiresAtMs = 1_761_000_000_000L,
                    createdBy = "uid_creator",
                    createdByName = "Creator"
                )
            ),
            procurementRequests = listOf(
                ProcurementRequest(
                    id = "proc_1",
                    requestNo = "PGJ-20261209-K7Q2",
                    labId = "TKJ1",
                    labName = "Lab TKJ 1",
                    majorId = "MAJOR_TKJ",
                    majorCode = "TKJ",
                    title = "Kebutuhan Praktik Fiber Optik",
                    reason = "Persiapan UKK kelas XII TKJ",
                    priority = ProcurementPriority.HIGH.code,
                    neededBy = now,
                    items = listOf(
                        ProcurementItem(
                            name = "Fusion Splicer",
                            itemType = ProcurementItemType.EQUIPMENT.code,
                            categoryId = "cat_net",
                            category = "Alat Jaringan",
                            quantity = 2,
                            unit = "unit",
                            estUnitPrice = 8_500_000L,
                            specification = "Auto core alignment",
                            storeLocation = "https://marketplace.example/fusion-splicer",
                            notes = "Sertakan garansi resmi"
                        )
                    ),
                    status = ProcurementStatus.SCREENED.code,
                    approvals = mapOf(
                        "kepalaLab" to ProcurementStage(ProcurementStageState.APPROVED.code, "uid_kep", "Kepala", "kepala_lab_tik", now, "OK"),
                        "kaprog" to ProcurementStage(ProcurementStageState.APPROVED.code, "uid_kap", "Kaprog", "kaprog", now, "Setuju")
                    ),
                    itemDecisions = mapOf(
                        "0" to ProcurementItemDecision(ProcurementDecision.ACCEPTED.code, "Disetujui penuh")
                    ),
                    creatorReview = ProcurementStage(ProcurementStatus.SCREENED.code, "uid_creator", "Creator", "creator_web", now, "Siap diproses"),
                    timeline = listOf(
                        ProcurementTimelineEntry("SUBMITTED", "uid_staf", "Staf", "staf_lab", now, "Diajukan")
                    ),
                    revisionCount = 0,
                    createdBy = "uid_staf",
                    createdByName = "Staf",
                    createdByRole = "staf_lab",
                    submittedAt = now
                )
            )
        )

        val json = BackupSerializer.toJson(bundle)
        assertTrue(json.contains("\"MikroTik RB750Gr3\""))
        assertTrue(json.contains("\"PGJ-20261209-K7Q2\""))

        val decodedResult = BackupSerializer.fromJson(json)
        assertTrue(decodedResult.isSuccess)
        val decoded = decodedResult.getOrThrow()

        assertEquals(17, decoded.totalRecordCount)
        assertEquals("creator@smk.sch.id", decoded.exportedBy)
        assertEquals("Lab TKJ 1", decoded.labs.single().name)
        assertEquals("Jaringan", decoded.categories.single().name)
        assertEquals("TKJ", decoded.majors.single().code)
        assertEquals("data:image/png;base64,iVBORw0KGgo=", decoded.majors.single().logoBase64)
        assertEquals("XI TKJ A", decoded.classes.single().name)
        assertEquals(listOf("XI TKJ A"), decoded.subjects.single().targetClassNames)
        assertEquals("Budi Santoso, S.Kom", decoded.personnel.single().name)
        assertEquals(11, decoded.assets.single().goodCount)
        assertEquals("PC-01", decoded.workstations.single().unitLabel)
        assertEquals(80, decoded.consumables.single().currentStock)
        assertEquals("cat_bhp_utp", decoded.consumables.single().categoryId)
        assertEquals(20, decoded.consumableLogs.single().quantity)
        assertEquals(1_760_000_000_000L, decoded.bookings.single().startTimeMs)
        assertEquals(2, decoded.loans.single().items.single().quantity)
        assertEquals("MikroTik RB750Gr3", decoded.loans.single().items.single().assetName)
        assertEquals("Port ether4 longgar", decoded.damageReports.single().description)
        assertEquals(listOf("PC-01", "PC-02"), decoded.maintenanceTasks.single().targetUnitLabels)
        assertEquals("Semua perangkat aman", decoded.shiftLogs.single().summaryNotes)
        assertEquals("Jadwal UKK", decoded.announcements.single().title)
        assertEquals("PGJ-20261209-K7Q2", decoded.procurementRequests.single().requestNo)
        assertEquals("cat_net", decoded.procurementRequests.single().items.single().categoryId)
        assertEquals(8_500_000L, decoded.procurementRequests.single().items.single().estUnitPrice)
        assertEquals("https://marketplace.example/fusion-splicer", decoded.procurementRequests.single().items.single().storeLocation)
        assertEquals("Sertakan garansi resmi", decoded.procurementRequests.single().items.single().notes)
        assertEquals("ACCEPTED", decoded.procurementRequests.single().itemDecisions["0"]?.decision)
    }

    @Test
    fun fromJson_acceptsLegacyV1BackupWithoutProcurementRequestsField() {
        val legacyJson = """{"schemaVersion":1,"appTag":"SIMLAB","exportedBy":"creator@smk.sch.id","consumables":[{"id":"c1","labId":"TKJ1","code":"BHP-1","name":"RJ45","category":"Kabel"}]}"""
        val decoded = BackupSerializer.fromJson(legacyJson).getOrThrow()
        assertEquals(0, decoded.procurementRequests.size)
        assertEquals(1, decoded.consumables.size)
        assertEquals("", decoded.consumables.single().categoryId)
        assertEquals(1, decoded.totalRecordCount)
    }

    @Test
    fun fromJson_rejectsInvalidAppTagUnsupportedSchemaOrMalformedJson() {
        val wrongAppJson = """{"schemaVersion":1,"appTag":"OTHER_APP"}"""
        assertTrue(BackupSerializer.fromJson(wrongAppJson).isFailure)

        val wrongVersionJson = """{"schemaVersion":99,"appTag":"SIMLAB"}"""
        assertTrue(BackupSerializer.fromJson(wrongVersionJson).isFailure)

        assertTrue(BackupSerializer.fromJson("").isFailure)
        assertTrue(BackupSerializer.fromJson("{not-valid-json").isFailure)
    }
}
