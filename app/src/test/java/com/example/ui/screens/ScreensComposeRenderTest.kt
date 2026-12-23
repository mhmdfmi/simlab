package com.example.ui.screens

import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import com.example.base.FirestoreEmulatorTestBase
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.DocumentFolder
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.data.model.documents.LabNotification
import com.example.data.model.shared.PersonnelType
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.shared.SchoolSubjectCode
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.documents.DocumentPolicyRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.academic.SchoolAcademicRepository
import com.example.data.repository.academic.SchoolPersonnelRepository
import com.example.data.repository.access.UserRepository
import com.example.domain.analytics.AnalyticsPeriod
import com.example.domain.analytics.AnalyticsSummary
import com.example.domain.analytics.AssetConditionSummary
import com.example.domain.analytics.LabUtilizationStat
import com.example.ui.navigation.SimlabNavDestination
import com.example.ui.navigation.SimlabTopBar
import com.example.domain.analytics.MajorComparisonStat
import com.example.domain.analytics.WeekdayActivityPoint
import com.example.ui.components.documents.AccessibleFolderCard
import com.example.ui.components.documents.DocumentItemCard
import com.example.ui.components.master.SubjectCodeItemCard
import com.example.ui.components.master.SubjectItemCard
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.MaintenanceScope
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.access.AuthRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.inventory.CategoryRepository
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.shared.SyncErrorCategory
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.procurement.ProcurementRepository
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.inventory.StockOpnameRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import android.graphics.Bitmap
import android.util.Base64
import com.example.data.model.inventory.ConsumableItem
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.inventory.WorkstationRepository
import com.example.ui.components.inventory.AssetQuickActionSheet
import com.example.ui.components.inventory.QrScannerDialog
import com.example.ui.components.access.UserCardItem
import com.example.util.QrCodeUtils
import com.example.util.ScheduleTimeUtils
import com.example.worker.LabReminderNotificationDispatcher
import com.example.data.model.access.AccessRequest
import com.example.data.model.access.UserInvitation
import com.example.ui.components.access.AccessRequestCard
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.SimlabTheme
import com.google.firebase.firestore.FirebaseFirestoreException
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import com.example.ui.screens.access.UserManagementScreen
import com.example.ui.screens.booking.LabBookingScreen
import com.example.ui.screens.booking.ScheduleScreen
import com.example.ui.screens.dashboard.AnalyticsScreen
import com.example.ui.screens.dashboard.DashboardScreen
import com.example.ui.screens.documents.DocumentManagementScreen
import com.example.ui.screens.documents.DocumentsScreen
import com.example.ui.screens.inventory.ConsumablesScreen
import com.example.ui.screens.inventory.InventoryScreen
import com.example.ui.screens.inventory.MaintenanceScreen
import com.example.ui.screens.inventory.StockOpnameScreen
import com.example.ui.screens.master.SchoolPersonnelManagementScreen
import com.example.ui.screens.master.SchoolSubjectsManagementScreen
import com.example.ui.screens.notification.NotificationCenterScreen
import com.example.ui.screens.notification.NotificationDiagnosticsSubScreen
import com.example.ui.screens.notification.NotificationSettingsHubScreen
import com.example.ui.screens.notification.NotificationSoundSubScreen
import com.example.ui.screens.procurement.ProcurementScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.screens.settings.StorageAndOfflineSyncScreen

@Config(sdk = [34], qualifiers = "w800dp-h960dp")
@LooperMode(LooperMode.Mode.PAUSED)
class ScreensComposeRenderTest : FirestoreEmulatorTestBase() {

    @get:Rule
    val composeRule = createComposeRule()

    private fun creatorProfile(uid: String = "uid-creator") = UserProfile(
        id = uid,
        email = "muhamadfahmi3240@gmail.com",
        name = "M. Fahmi",
        role = UserRole.CREATOR_WEB.code,
        assignedLabIds = listOf("ALL"),
        isSystemOwner = true
    )

    private val defaultLabs = listOf(
        Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1", location = "Lt. 2", capacity = 36, isActive = true),
        Lab(id = "TKJ2", code = "TKJ2", name = "Lab TKJ 2", location = "Lt. 2", capacity = 36, isActive = true)
    )

    @Test
    fun accessibleFolderCard_and_DocumentItemCard_insideIntrinsicMinGrid_renderAcrossPhoneAndTablet() {
        val profile = creatorProfile()
        val folders = listOf(
            DocumentFolder(
                id = "fld-1",
                name = "Arsip Pengadministrasian Lab",
                description = "Dokumen administrasi berita acara & panduan untuk seluruh lab.",
                labId = "ALL",
                category = DocumentFolder.CATEGORY_ALL,
                createdBy = profile.id
            ),
            DocumentFolder(
                id = "fld-2",
                name = "Dokumen Sensitif",
                description = "Folder khusus arsip sensitif yang hanya dapat dibuka pemilik akses.",
                labId = "ALL",
                category = DocumentFolder.CATEGORY_ALL,
                createdBy = "other-user"
            ),
            DocumentFolder(
                id = "fld-3",
                name = "SOP Praktikum",
                description = "",
                labId = "TKJ1",
                category = DocumentCategory.SOP.code,
                parentFolderId = "fld-1",
                createdBy = profile.id
            )
        )
        val docs = listOf(
            LabDocument(
                id = "doc-1",
                labId = "TKJ1",
                folderId = "fld-1",
                folderName = "Arsip Pengadministrasian Lab",
                title = "SOP Penggunaan Lab Komputer",
                category = DocumentCategory.SOP.code,
                description = "Panduan keselamatan dan tata tertib praktik.",
                fileName = "sop_lab.pdf",
                fileSize = "120 KB",
                uploadedBy = profile.id,
                uploadedByName = "M. Fahmi"
            )
        )

        var widthDp by mutableStateOf(320)
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(widthDp.dp).height(780.dp)) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useTwoColFolders = maxWidth >= 600.dp
                        val cardWidth = if (useTwoColFolders) (maxWidth - 10.dp) / 2 else maxWidth
                        val isCompactCard = cardWidth < 330.dp
                        val folderRows = remember(folders, useTwoColFolders) {
                            if (useTwoColFolders) folders.chunked(2) else folders.map { listOf(it) }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = folderRows,
                                key = { rowIdx, row ->
                                    "fld_row_${rowIdx}_" + row.joinToString("_") { it.id.ifBlank { it.name } }
                                }
                            ) { _, rowFolders ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowFolders.forEach { folder ->
                                        AccessibleFolderCard(
                                            folder = folder,
                                            childFolderCount = if (folder.id == "fld-1") 1 else 0,
                                            docCount = if (folder.id == "fld-1") 1 else 0,
                                            canModify = folder.canUserModify(profile),
                                            isCreatorWeb = true,
                                            onOpen = {},
                                            onEdit = {},
                                            onDelete = {},
                                            isCompact = isCompactCard,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    if (useTwoColFolders && rowFolders.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                            itemsIndexed(
                                items = docs,
                                key = { idx, doc -> "doc_${idx}_${doc.id}" }
                            ) { _, doc ->
                                DocumentItemCard(
                                    doc = doc,
                                    canManage = true,
                                    onClick = {},
                                    onDownload = {},
                                    onEdit = {},
                                    onDelete = {}
                                )
                            }
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_card_Arsip Pengadministrasian Lab").assertIsDisplayed()
        composeRule.onNodeWithText("1 subfolder • 1 dokumen").assertIsDisplayed()
        composeRule.onNodeWithText("SOP Penggunaan Lab Komputer").assertIsDisplayed()

        // Test 390dp standard phone & 720dp tablet 2-column equal-height Row(IntrinsicSize.Min)
        widthDp = 390
        composeRule.waitForIdle()
        widthDp = 720
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_card_Dokumen Sensitif").assertIsDisplayed()
        composeRule.onNodeWithTag("folder_card_SOP Praktikum").assertIsDisplayed()
    }

    @Test
    fun subjectCards_and_codeCards_insideIntrinsicMinGrid_renderAcrossPhoneAndTablet() {
        val subjects = listOf(
            SchoolSubject(
                id = "subj-1",
                subjectCodeId = "code-1",
                code = "PROD-TKJ",
                name = "X Produktif TKJ 1",
                description = "Mapel Produktif TKJ 1 Kelas X",
                isGeneralSubject = false,
                targetClassIds = listOf("c1", "c2", "c3"),
                targetClassNames = listOf("X TKJ A", "X TKJ B", "X TKJ C")
            ),
            SchoolSubject(
                id = "subj-2",
                subjectCodeId = "code-2",
                code = "AXIOO",
                name = "Axioo Hardware & Networking Program Industri",
                description = "",
                isGeneralSubject = false,
                targetClassIds = listOf("c1", "c2", "c3", "c4"),
                targetClassNames = listOf("X TKJ A", "X TKJ B", "X TKJ C", "X TKJ D")
            ),
            SchoolSubject(
                id = "subj-3",
                subjectCodeId = "code-1",
                code = "PROD-TKJ",
                name = "Informatika Umum",
                description = "Materi dasar komputasi",
                isGeneralSubject = true,
                targetGradeLevels = listOf("X", "XI", "XII")
            )
        )
        val codes = listOf(
            SchoolSubjectCode(id = "code-1", code = "PROD-TKJ", description = "Kelompok mapel produktif TKJ"),
            SchoolSubjectCode(id = "code-2", code = "AXIOO", description = "Kelas industri Axioo")
        )
        val teachers = listOf(
            SchoolPersonnel(
                id = "guru-1",
                name = "Nunuy Yunangsih, S.T",
                type = PersonnelType.GURU.code,
                subjectIds = listOf("subj-1", "subj-2"),
                subjectNames = listOf("X Produktif TKJ 1", "Axioo Hardware & Networking Program Industri")
            )
        )

        var widthDp by mutableStateOf(320)
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(widthDp.dp).height(780.dp)) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useTwoColumns = maxWidth >= 600.dp
                        val cardWidth = if (useTwoColumns) (maxWidth - 10.dp) / 2 else maxWidth
                        val isCompactCard = cardWidth < 330.dp
                        val subjectRows = remember(subjects, useTwoColumns) {
                            if (useTwoColumns) subjects.chunked(2) else subjects.map { listOf(it) }
                        }
                        val codeRows = remember(codes, useTwoColumns) {
                            if (useTwoColumns) codes.chunked(2) else codes.map { listOf(it) }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = subjectRows,
                                key = { rowIdx, row -> "s_row_${rowIdx}_" + row.joinToString("_") { it.id } }
                            ) { _, rowSubjects ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowSubjects.forEach { subject ->
                                        val linked = teachers.filter { subject.id in it.subjectIds }
                                        SubjectItemCard(
                                            subject = subject,
                                            teachers = linked,
                                            onEdit = {},
                                            onDelete = {},
                                            isCompact = isCompactCard,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    if (useTwoColumns && rowSubjects.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                            itemsIndexed(
                                items = codeRows,
                                key = { rowIdx, row -> "c_row_${rowIdx}_" + row.joinToString("_") { it.id } }
                            ) { _, rowCodes ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    rowCodes.forEach { codeItem ->
                                        SubjectCodeItemCard(
                                            subjectCode = codeItem,
                                            linkedSubjectCount = subjects.count { it.subjectCodeId == codeItem.id },
                                            onEdit = {},
                                            onDelete = {},
                                            isCompact = isCompactCard,
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    if (useTwoColumns && rowCodes.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("X Produktif TKJ 1").assertIsDisplayed()
        composeRule.onAllNodesWithText("Pengampu: Nunuy Yunangsih, S.T")[0].assertIsDisplayed()

        // Switch across 390dp phone and 720dp 2-column tablet layouts
        widthDp = 390
        composeRule.waitForIdle()
        widthDp = 720
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Informatika Umum").assertIsDisplayed()
        composeRule.onNodeWithText("Dipakai 2 Mapel").assertIsDisplayed()
    }

    @Test
    fun fullScreens_documents_subjects_and_documentManagement_composeCleanly() {
        val profile = creatorProfile()
        val docRepo = DocumentRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)
        val academicRepo = SchoolAcademicRepository(firestore)
        val personnelRepo = SchoolPersonnelRepository(firestore)
        val userRepo = UserRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        var activeScreen by mutableStateOf(0)
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(360.dp).height(780.dp)) {
                    when (activeScreen) {
                        0 -> DocumentsScreen(
                            userProfile = profile,
                            labs = defaultLabs,
                            selectedLabId = "ALL",
                            documentRepository = docRepo,
                            documentPolicyRepository = policyRepo,
                            auditRepository = auditRepo
                        )
                        1 -> SchoolSubjectsManagementScreen(
                            currentUserProfile = profile,
                            academicRepository = academicRepo,
                            personnelRepository = personnelRepo,
                            auditRepository = auditRepo
                        )
                        else -> DocumentManagementScreen(
                            currentUserProfile = profile,
                            labs = defaultLabs,
                            documentRepository = docRepo,
                            documentPolicyRepository = policyRepo,
                            userRepository = userRepo,
                            auditRepository = auditRepo
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dokumen & SOP Ruang Lab").assertIsDisplayed()

        activeScreen = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Manajemen Mata Pelajaran").assertIsDisplayed()
        composeRule.onNodeWithTag("tab_subject_codes").performClick()
        composeRule.waitForIdle()

        activeScreen = 2
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Manajemen Berkas & Folder Dokumen").assertIsDisplayed()
    }

    @Test
    fun analyticsScreen_rendersKpiCardsAndCharts_cleanly() {
        val profile = creatorProfile()
        val majors = listOf(
            SchoolMajor(id = "major_tkj", code = "TKJ", name = "Teknik Komputer & Jaringan"),
            SchoolMajor(id = "major_tkr", code = "TKR", name = "Teknik Kendaraan Ringan")
        )
        val summary = AnalyticsSummary(
            activeMajorFilterCode = "Semua Jurusan",
            period = AnalyticsPeriod.MONTH_30D,
            totalBookings = 8,
            totalUtilizationHours = 14.5f,
            activeLoansCount = 2,
            overdueLoansCount = 1,
            labUtilizations = listOf(
                LabUtilizationStat(
                    labCode = "TKJ1",
                    labName = "Lab TKJ 1",
                    majorCode = "TKJ",
                    isSharedRoom = false,
                    bookingCount = 5,
                    kbmSessionCount = 3,
                    totalMinutes = 600
                ),
                LabUtilizationStat(
                    labCode = "TIK",
                    labName = "Lab TIK Bersama",
                    majorCode = "UMUM",
                    isSharedRoom = true,
                    bookingCount = 3,
                    kbmSessionCount = 1,
                    totalMinutes = 270
                )
            ),
            assetHealth = AssetConditionSummary(
                goodUnits = 24,
                minorDamageUnits = 2,
                heavyDamageUnits = 1,
                lostUnits = 0,
                borrowedUnits = 3
            ),
            majorComparisons = listOf(
                MajorComparisonStat("major_tkj", "TKJ", 5, 2, 27, 3)
            ),
            weekdayTrend = listOf(
                WeekdayActivityPoint("Sen", 3),
                WeekdayActivityPoint("Sel", 2),
                WeekdayActivityPoint("Rab", 3),
                WeekdayActivityPoint("Kam", 0),
                WeekdayActivityPoint("Jum", 0),
                WeekdayActivityPoint("Sab", 0)
            )
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(380.dp).height(780.dp)) {
                    AnalyticsScreen(
                        userProfile = profile,
                        majors = majors,
                        analyticsSummary = summary,
                        selectedPeriod = AnalyticsPeriod.MONTH_30D,
                        selectedMajorId = "ALL",
                        onPeriodSelected = {},
                        onMajorSelected = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("analytics_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Analitik Utilisasi & Aset").assertIsDisplayed()
        composeRule.onNodeWithText("Total Jam Pakai Lab").assertIsDisplayed()
        composeRule.onNodeWithText("14.5 j").assertIsDisplayed()
    }

    @Test
    fun schoolPersonnelManagementScreen_statCardsHaveEqualHeightAndUnclippedNonGuruLabel() {
        val profile = creatorProfile()
        val personnelRepo = SchoolPersonnelRepository(firestore)
        val academicRepo = SchoolAcademicRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        var widthDp by mutableStateOf(320)
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(widthDp.dp).height(780.dp)) {
                    SchoolPersonnelManagementScreen(
                        currentUserProfile = profile,
                        personnelRepository = personnelRepo,
                        academicRepository = academicRepo,
                        auditRepository = auditRepo
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("stat_card_personnel_total").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_card_personnel_guru").assertIsDisplayed()
        composeRule.onNodeWithTag("stat_card_personnel_staff").assertIsDisplayed()
        composeRule.onNodeWithText("Non-Guru").assertIsDisplayed()

        val totalBounds320 = composeRule.onNodeWithTag("stat_card_personnel_total").getBoundsInRoot()
        val guruBounds320 = composeRule.onNodeWithTag("stat_card_personnel_guru").getBoundsInRoot()
        val staffBounds320 = composeRule.onNodeWithTag("stat_card_personnel_staff").getBoundsInRoot()
        assertEquals(totalBounds320.height.value, guruBounds320.height.value, 0.5f)
        assertEquals(guruBounds320.height.value, staffBounds320.height.value, 0.5f)

        widthDp = 720
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Non-Guru").assertIsDisplayed()
        val totalBounds720 = composeRule.onNodeWithTag("stat_card_personnel_total").getBoundsInRoot()
        val staffBounds720 = composeRule.onNodeWithTag("stat_card_personnel_staff").getBoundsInRoot()
        assertEquals(totalBounds720.height.value, staffBounds720.height.value, 0.5f)
    }

    @Test
    fun nonPermanentCreatorWeb_canTapAndStayInsideFolderInDocumentsScreen() {
        val suffix = java.util.UUID.randomUUID().toString().take(5).lowercase()
        val labCode = "DOC$suffix".uppercase()
        val nonPermEmail = "docnp_$suffix@school.sch.id"
        val docRepo = DocumentRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val authRepo = com.example.data.repository.access.AuthRepository(firestore)
        val userRepo = UserRepository(firestore)
        val labRepo = com.example.data.repository.academic.LabRepository(firestore)

        val folderName = "Arsip Masuk $suffix"
        val docTitle = "Berkas Dalam Folder $suffix"
        val majorId = "major_doc_$suffix"
        val majorCode = "DC$suffix".uppercase()
        val labObj = Lab(
            id = labCode,
            code = labCode,
            name = "Lab $labCode",
            majorId = majorId,
            majorCode = majorCode,
            capacity = 30,
            isActive = true
        )
        val nonPermProfile = runWithMainLooperPumped {
            val permUid = signInTestUser("muhamadfahmi3240@gmail.com")
            val permProfile = withTimeout(10_000L) { authRepo.syncUserProfile() }!!
            withTimeout(10_000L) {
                labRepo.addLab(labObj).getOrThrow()
                userRepo.createUser(
                    email = nonPermEmail,
                    name = "Admin NP",
                    role = UserRole.CREATOR_WEB.code,
                    assignedLabIds = listOf(labCode),
                    operatorUserId = permUid,
                    assignedMajorId = majorId,
                    assignedMajorCode = majorCode
                ).getOrThrow()
            }
            val fId = withTimeout(10_000L) {
                policyRepo.addFolder(
                    name = folderName,
                    description = "Folder uji klik masuk non-permanen",
                    labId = labCode,
                    allowedRoles = listOf("creator_web", "kaprog", "staf_lab"),
                    allowedUserIds = emptyList(),
                    actorId = permUid,
                    actorName = permProfile.name,
                    actorProfile = permProfile,
                    majorId = majorId,
                    majorCode = majorCode
                ).getOrThrow()
            }
            withTimeout(10_000L) {
                docRepo.addDocumentFromFile(
                    LabDocument(
                        labId = labCode,
                        majorId = majorId,
                        majorCode = majorCode,
                        folderId = fId,
                        folderName = folderName,
                        title = docTitle,
                        category = DocumentCategory.SOP.code,
                        fileName = "uji_$suffix.txt",
                        fileSize = "1 KB",
                        mimeType = "text/plain",
                        uploadedBy = permUid,
                        uploadedByName = permProfile.name
                    ),
                    null
                ).getOrThrow()
            }
            signInTestUser(nonPermEmail)
            kotlinx.coroutines.delay(50)
            withTimeout(10_000L) { authRepo.syncUserProfile() }!!
        }

        val labs = listOf(labObj)
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(380.dp).height(780.dp)) {
                    DocumentsScreen(
                        userProfile = nonPermProfile,
                        labs = labs,
                        selectedLabId = labCode,
                        documentRepository = docRepo,
                        documentPolicyRepository = policyRepo,
                        auditRepository = auditRepo
                    )
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 8_000L) {
            composeRule.onAllNodesWithText(folderName).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("folder_card_$folderName").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.waitUntil(timeoutMillis = 8_000L) {
            composeRule.onAllNodesWithText("Dokumen di '$folderName' (1)").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("documents_scroll_list").performScrollToIndex(0)
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithText("Dokumen di '$folderName' (1)").fetchSemanticsNodes().isNotEmpty())
        assertTrue(composeRule.onAllNodesWithText(docTitle).fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun settingsScreen_rendersMenuHubAndNavigatesToSubMenus() {
        val profile = creatorProfile()
        val authRepo = AuthRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        var openedNotifications = 0
        var openedSecurity = 0
        var openedPreferences = 0
        var openedSystem = 0

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(360.dp).height(780.dp)) {
                    SettingsScreen(
                        userProfile = profile,
                        authRepository = authRepo,
                        auditRepository = auditRepo,
                        onOpenProfile = {},
                        onOpenNotificationSettings = { openedNotifications++ },
                        onOpenSecuritySettings = { openedSecurity++ },
                        onOpenPreferencesSettings = { openedPreferences++ },
                        onOpenSystemSettings = { openedSystem++ },
                        onSignOutComplete = {},
                        reminderPreferences = ReminderPreferences(remindersEnabled = true),
                        appPreferences = AppPreferences()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_settings_notifications").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_settings_security").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_settings_preferences").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_settings_system").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1, openedNotifications)
        assertEquals(1, openedSecurity)
        assertEquals(1, openedPreferences)
        assertEquals(1, openedSystem)
    }

    @Test
    fun documentsScreen_scrollsSmoothlyOnCompactPhoneHeight() {
        val profile = UserProfile(
            id = "scroll_user_uid",
            email = "admin.toolman@school.sch.id",
            name = "Admin Toolman",
            role = UserRole.CREATOR_WEB.code,
            assignedMajorId = "major_tkj",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TIK")
        )
        val docRepo = DocumentRepository(firestore)
        val policyRepo = DocumentPolicyRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val labs = listOf(Lab(id = "TIK", code = "TIK", name = "Lab TIK Umum", majorId = Lab.SHARED_MAJOR_ID, majorCode = Lab.SHARED_MAJOR_CODE, isSharedRoom = true, isActive = true))

        composeRule.setContent {
            SimlabTheme {
                // Deliberately compact phone viewport height (560dp) where header alone fills initial viewport
                Box(modifier = Modifier.width(360.dp).height(560.dp)) {
                    DocumentsScreen(
                        userProfile = profile,
                        labs = labs,
                        selectedLabId = "TIK",
                        documentRepository = docRepo,
                        documentPolicyRepository = policyRepo,
                        auditRepository = auditRepo
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("documents_scroll_list").assertIsDisplayed()
        composeRule.onNodeWithTag("documents_scroll_list").performScrollToIndex(1)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("documents_scroll_list").performScrollToKey("docs_header")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dokumen & SOP Ruang Lab").assertIsDisplayed()
    }

    @Test
    fun notificationCenter_and_topBarBell_renderAndRespond() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val customPrefs = ReminderPreferences(
            remindersEnabled = true,
            teamActivityEnabled = true,
            soundEnabled = true,
            vibrationEnabled = false,
            soundUri = "content://settings/system/notification_sound",
            soundLabel = "Chime Lab",
            channelVersion = 2
        )
        LabReminderNotificationDispatcher.ensureNotificationChannels(context, customPrefs)
        val versionedTeamChannel = nm.getNotificationChannel(
            LabReminderNotificationDispatcher.channelIdForTeam(2)
        )
        assertTrue(versionedTeamChannel != null)
        assertEquals(false, versionedTeamChannel?.shouldVibrate())

        var markAllReadClicked = 0
        var openBellClicked = 0

        val sampleNotifs = listOf(
            LabNotification(
                id = "notif_1",
                actorId = "uid_user_a",
                actorName = "Budi Santoso",
                actorRole = UserRole.STAF_LAB.code,
                action = LabNotification.ACTION_CREATE,
                entityType = "ASSET",
                entityId = "asset_1",
                summary = "Menambahkan 2 unit Switch Cisco di Lab TIK",
                labId = "TIK",
                labName = "Lab TIK Umum",
                majorId = "major_tkj",
                majorCode = "TKJ",
                topicKey = "LAB_TIK_TKJ"
            )
        )

        val profile = creatorProfile()

        composeRule.setContent {
            SimlabTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.width(380.dp).height(860.dp)
                ) {
                    SimlabTopBar(
                        currentDestination = SimlabNavDestination.DASHBOARD,
                        userProfile = profile,
                        unreadNotificationCount = 3,
                        onBack = {},
                        onOpenDrawer = {},
                        onOpenNotifications = { openBellClicked++ },
                        onOpenSettings = {}
                    )
                    NotificationCenterScreen(
                        teamNotifications = sampleNotifs,
                        reminderSummary = com.example.domain.booking.ReminderSummary(),
                        preferences = customPrefs,
                        unreadCount = 1,
                        onMarkNotificationRead = {},
                        onMarkAllRead = { markAllReadClicked++ },
                        onOpenSettings = {},
                        onNavigateEntity = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_topbar_notifications").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("3").assertIsDisplayed()
        composeRule.onNodeWithText("Pusat Notifikasi").assertIsDisplayed()
        composeRule.onNodeWithText("Tambah").assertIsDisplayed()
        composeRule.onNodeWithText("Budi Santoso (Staf Lab)").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_mark_all_notifications_read").performClick()
        composeRule.waitForIdle()
        assertEquals(1, openBellClicked)
        assertEquals(1, markAllReadClicked)
    }

    @Test
    fun notificationSubScreens_soundDiagnosticsAndRoleFiltering_renderAndEnforceCreatorAccess() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        LabReminderNotificationDispatcher.ensureNotificationChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertTrue(nm.getNotificationChannel(LabReminderNotificationDispatcher.CHANNEL_LOAN_DUE) != null)
        assertTrue(nm.getNotificationChannel(LabReminderNotificationDispatcher.CHANNEL_KBM_UPCOMING) != null)
        assertTrue(LabReminderNotificationDispatcher.toPositiveNotificationId("negative_hash_key_test") >= 1001)

        val customPrefs = ReminderPreferences(
            remindersEnabled = true,
            teamActivityEnabled = true,
            soundEnabled = true,
            vibrationEnabled = false,
            soundUri = "content://settings/system/notification_sound",
            soundLabel = "Chime Lab",
            channelVersion = 2
        )
        var teamToggled = false
        var soundToggled = false
        var vibrationToggled = false
        var reminderCheckTriggered = 0
        val creator = creatorProfile()
        val stafUser = UserProfile(
            id = "uid-staf",
            email = "staf.tkj@smk.sch.id",
            name = "Staf Lab",
            role = UserRole.STAF_LAB.code,
            status = UserProfile.STATUS_ACTIVE,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val showAsCreator = mutableStateOf(false)
        val pushCfg = PushDispatcherConfig(
            endpointUrl = PushDispatcherConfig.resolveWithBuildDefault("https://simlab-push.vercel.app"),
            enabled = true
        )

        composeRule.setContent {
            SimlabTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.width(380.dp).height(900.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        NotificationSettingsHubScreen(
                            userProfile = if (showAsCreator.value) creator else stafUser,
                            preferences = customPrefs,
                            pushConfig = pushCfg,
                            onToggleMaster = {},
                            onOpenSoundSubMenu = {},
                            onOpenRemindersSubMenu = {},
                            onOpenDiagnosticsSubMenu = {}
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        NotificationSoundSubScreen(
                            preferences = customPrefs,
                            onToggleTeamActivity = { teamToggled = true },
                            onToggleSound = { soundToggled = true },
                            onToggleVibration = { vibrationToggled = true },
                            onSelectCustomSound = { _, _ -> }
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        NotificationDiagnosticsSubScreen(
                            userProfile = if (showAsCreator.value) creator else stafUser,
                            preferences = customPrefs,
                            reminderSummary = com.example.domain.booking.ReminderSummary(),
                            pushConfig = pushCfg,
                            onRunReminderCheckNow = { reminderCheckTriggered++ }
                        )
                    }
                }
            }
        }

        // 1) Non-creator role: MUST NOT see Creator diagnostics or test/sync buttons, MUST see OS & Battery buttons
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_notif_sub_diagnostics").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_test_sound_notification").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_test_reminder_now").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_resync_fcm_topics").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_open_os_notification_settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_open_battery_settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pengaturan Notifikasi OS").assertIsDisplayed()
        composeRule.onNodeWithText("Pengaturan Baterai").assertIsDisplayed()

        // Verify sound controls work
        composeRule.onNodeWithTag("switch_team_notifications").performScrollTo().performClick()
        composeRule.onNodeWithTag("switch_notification_sound").performScrollTo().performClick()
        composeRule.onNodeWithTag("switch_notification_vibration").performScrollTo().performClick()
        composeRule.onNodeWithTag("text_selected_sound_label").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Chime Lab").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_pick_notification_sound").assertIsDisplayed()
        composeRule.waitForIdle()
        assertTrue(teamToggled)
        assertTrue(soundToggled)
        assertTrue(vibrationToggled)

        // 2) Permanent Creator Web: MUST see diagnostics sub-menu + all 3 diagnostic/test/sync controls
        showAsCreator.value = true
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_notif_sub_diagnostics").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_test_sound_notification").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_resync_fcm_topics").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_test_reminder_now").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_test_reminder_now").assertWidthIsAtLeast(100.dp)
        composeRule.onNodeWithTag("btn_test_reminder_now").performClick()
        composeRule.waitForIdle()
        assertEquals(1, reminderCheckTriggered)
    }

    @Test
    fun inventoryScreen_filtersMinorDamageAsPerluPerbaikanAndHeavyDamageAsNonActive() {
        val profile = creatorProfile()
        val invRepo = InventoryRepository(firestore)
        val catRepo = CategoryRepository(firestore)
        val loanRepo = LoanRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        // Asset 1 has GOOD primary condition but 2 minorDamage + 3 heavyDamage units out of 10
        val mixedPc = Asset(
            id = "ast-pc-mix",
            labId = "TKJ1",
            categoryName = "KOMPUTER",
            code = "AST-TKJ1-001",
            name = "PC Client Mixed",
            condition = AssetCondition.GOOD.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 10,
            availableStock = 7,
            goodCount = 5,
            minorDamageCount = 2,
            heavyDamageCount = 3,
            lostCount = 0
        )
        // Asset 2 has ALL units heavy/lost -> auto-nonaktif
        val deadSwitch = Asset(
            id = "ast-sw-dead",
            labId = "TKJ1",
            categoryName = "JARINGAN",
            code = "AST-TKJ1-002",
            name = "Switch Afkir Total",
            condition = AssetCondition.HEAVY_DAMAGE.code,
            status = AssetStatus.DISPOSED.code,
            totalStock = 2,
            availableStock = 0,
            goodCount = 0,
            minorDamageCount = 0,
            heavyDamageCount = 2,
            lostCount = 0
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    InventoryScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        inventoryRepository = invRepo,
                        categoryRepository = catRepo,
                        auditRepository = auditRepo,
                        loanRepository = loanRepo,
                        sharedAssets = listOf(mixedPc, deadSwitch),
                        sharedLoans = emptyList()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Inventaris Aset").assertIsDisplayed()
        // Tombol urut kini berada di header tetap (bukan di dalam Row yang bisa di-scroll),
        // jadi tidak ada ancestor scrollable untuk performScrollTo(); cukup pastikan terlihat.
        composeRule.onNodeWithTag("btn_sort_inventory").assertIsDisplayed()

        // Mixed asset has minor damage -> Perlu Perbaikan (1)
        composeRule.onNodeWithTag("chip_filter_minor_damage").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PC Client Mixed").assertIsDisplayed()
        composeRule.onAllNodesWithText("Switch Afkir Total").fetchSemanticsNodes().let {
            assertTrue(it.isEmpty())
        }

        // Reset and click Rusak Berat (2) -> shows both heavy-damage assets + summary banner
        composeRule.onNodeWithTag("chip_filter_minor_damage").performClick()
        composeRule.onNodeWithTag("chip_filter_heavy_damage").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inventory_data_table_list").performScrollToNode(hasText("PC Client Mixed"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PC Client Mixed").assertIsDisplayed()
        composeRule.onNodeWithTag("inventory_data_table_list").performScrollToNode(hasText("Switch Afkir Total"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Switch Afkir Total").assertIsDisplayed()

        // Switch to Nonaktif / Hilang chip
        composeRule.onNodeWithTag("chip_filter_heavy_damage").performClick()
        composeRule.onNodeWithTag("chip_filter_nonactive").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inventory_data_table_list").performScrollToNode(hasText("Switch Afkir Total"))
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Switch Afkir Total").assertIsDisplayed()
    }

    @Test
    fun stockOpnameAndMaintenanceScreens_renderSessionsChecklistAndPerUnitPcTasks() {
        val profile = creatorProfile()
        val opnameRepo = StockOpnameRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val maintRepo = MaintenanceRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        val draftSession = StockOpnameSession(
            id = "opn-draft-1",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            title = "Opname Semester Ganjil",
            periodLabel = "November 2026",
            status = OpnameSessionStatus.DRAFT.code,
            createdBy = profile.id,
            createdByName = profile.name,
            totalItems = 4,
            checkedItems = 2,
            discrepancyItems = 1
        )
        val perPcTask = MaintenanceTask(
            id = "maint-pc-1",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            assetId = "ast-1",
            assetName = "PC Client Praktikum",
            scopeType = MaintenanceScope.SPECIFIC_UNITS.code,
            targetUnitLabels = listOf("PC-01", "PC-04"),
            title = "Bersihkan Debu & Cek RAM",
            scheduledAtMs = System.currentTimeMillis() + 86_400_000L,
            status = MaintenanceStatus.SCHEDULED.code
        )
        var screenMode by mutableStateOf(0)

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    if (screenMode == 0) {
                        StockOpnameScreen(
                            userProfile = profile,
                            labs = defaultLabs,
                            selectedLabId = "ALL",
                            stockOpnameRepository = opnameRepo,
                            inventoryRepository = invRepo,
                            auditRepository = auditRepo,
                            sharedOpnameSessions = listOf(draftSession),
                            sharedAssets = emptyList()
                        )
                    } else {
                        MaintenanceScreen(
                            userProfile = profile,
                            labs = defaultLabs,
                            selectedLabId = "ALL",
                            maintenanceRepository = maintRepo,
                            inventoryRepository = invRepo,
                            auditRepository = auditRepo,
                            sharedMaintenanceTasks = listOf(perPcTask),
                            sharedAssets = emptyList()
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Stock Opname Lab").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sort_opname_sessions").assertIsDisplayed()
        composeRule.onNodeWithTag("row_opname_session_opn-draft-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_opname_sessions_view_card").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_opname_session_opn-draft-1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Detail checklist header & actions
        composeRule.onNodeWithText("Opname Semester Ganjil").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_opname_scan_qr").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_opname_finalize").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_opname_export_excel").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sort_opname_items").assertIsDisplayed()

        // Switch to MaintenanceScreen and verify card + table + Per Unit / PC filter
        screenMode = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Jadwal Perawatan").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sort_maintenance").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_maint_view_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_maint_maint-pc-1").assertIsDisplayed()
        composeRule.onNodeWithText("Bersihkan Debu & Cek RAM").assertIsDisplayed()
        composeRule.onNodeWithText("Unit target: PC-01, PC-04").assertIsDisplayed()
    }

    @Test
    fun qrScannerDialog_manualCodeLookup_opensAssetQuickActionSheet() {
        val sampleAsset = Asset(
            id = "ast-qr-1",
            labId = "TKJ1",
            categoryName = "KOMPUTER",
            code = "AST-TKJ1-007",
            name = "PC Rakitan Core i5",
            condition = AssetCondition.GOOD.code,
            status = AssetStatus.AVAILABLE.code,
            totalStock = 12,
            availableStock = 10,
            goodCount = 10,
            minorDamageCount = 1,
            heavyDamageCount = 1,
            lostCount = 0
        )
        var foundAsset by mutableStateOf<Asset?>(null)
        var borrowClicks = 0
        var reportClicks = 0
        var maintClicks = 0

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(400.dp).height(820.dp)) {
                    if (foundAsset == null) {
                        QrScannerDialog(
                            assets = listOf(sampleAsset),
                            onDismiss = {},
                            onAssetFound = { asset, _ -> foundAsset = asset }
                        )
                    } else {
                        AssetQuickActionSheet(
                            asset = foundAsset!!,
                            activeLoans = emptyList(),
                            canOperate = true,
                            onDismiss = { foundAsset = null },
                            onBorrowAsset = { borrowClicks++ },
                            onReportDamage = { reportClicks++ },
                            onScheduleMaintenance = { maintClicks++ },
                            onViewDetail = {}
                        )
                    }
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_qr_manual_code").performTextInput("AST-TKJ1-007")
        composeRule.onNodeWithTag("btn_qr_manual_lookup").performClick()
        composeRule.waitForIdle()

        // AssetQuickActionSheet must now be open with borrow/report/maintenance/detail actions
        composeRule.onNodeWithText("PC Rakitan Core i5").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_qr_action_borrow").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_qr_action_report").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_qr_action_maintenance").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("btn_qr_action_detail").performScrollTo().assertIsDisplayed()
        composeRule.waitForIdle()

        assertEquals(1, borrowClicks)
        assertEquals(1, reportClicks)
        assertEquals(1, maintClicks)
    }

    @Test
    fun inventoryScreen_printLabelsButton_opensBatchAndFilteredPrintDialog() {
        val profile = creatorProfile()
        val invRepo = InventoryRepository(firestore)
        val catRepo = CategoryRepository(firestore)
        val loanRepo = LoanRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        val assets = listOf(
            Asset(
                id = "ast-p1",
                labId = "TKJ1",
                categoryName = "KOMPUTER",
                code = "AST-TKJ1-001",
                name = "PC Workstation A",
                condition = AssetCondition.GOOD.code,
                status = AssetStatus.AVAILABLE.code,
                totalStock = 5,
                availableStock = 5,
                goodCount = 5
            ),
            Asset(
                id = "ast-p2",
                labId = "TKJ2",
                categoryName = "JARINGAN",
                code = "AST-TKJ2-001",
                name = "Switch Cisco 24P",
                condition = AssetCondition.MINOR_DAMAGE.code,
                status = AssetStatus.AVAILABLE.code,
                totalStock = 2,
                availableStock = 2,
                minorDamageCount = 2
            )
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    InventoryScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        inventoryRepository = invRepo,
                        categoryRepository = catRepo,
                        auditRepository = auditRepo,
                        loanRepository = loanRepo,
                        sharedAssets = assets,
                        sharedLoans = emptyList()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chip_filter_minor_damage").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fab_speed_dial_inventory").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_print_inventory_labels").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Cetak Label QR Inventaris").assertIsDisplayed()
        composeRule.onNodeWithTag("opt_print_all_assets").assertIsDisplayed()
        composeRule.onNodeWithTag("opt_print_filtered_assets").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_confirm_print_inventory_labels").assertIsDisplayed()
    }

    @Test
    fun labBookingScreen_scanQrLabel_autoOpensBookingDialogWithMatchedLabSelected() {
        val profile = creatorProfile()
        val bookingRepo = BookingRepository(firestore)
        val sysRepo = SystemConfigRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    LabBookingScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        bookingRepository = bookingRepo,
                        systemConfigRepository = sysRepo,
                        auditRepository = auditRepo,
                        sharedBookings = emptyList()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("fab_speed_dial_booking").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_scan_qr_booking").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        val qrPayload = QrCodeUtils.encodeLabQrPayload(defaultLabs[1])
        composeRule.onNodeWithTag("input_lab_qr_manual_code").performTextInput(qrPayload)
        composeRule.onNodeWithTag("btn_lab_qr_manual_lookup").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dialog_create_booking_title").assertIsDisplayed()
        composeRule.onNodeWithTag("chip_booking_lab_TKJ2").assertIsDisplayed().assertIsSelected()
    }

    @Test
    fun labBookingScreen_speedDial_containsSemesterHistoryAndTanpaKbmActions() {
        val profile = creatorProfile()
        val bookingRepo = BookingRepository(firestore)
        val sysRepo = SystemConfigRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        var tanpaKbmClicked = false

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    LabBookingScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        bookingRepository = bookingRepo,
                        systemConfigRepository = sysRepo,
                        auditRepository = auditRepo,
                        sharedBookings = emptyList(),
                        onOpenOperationalPolicy = { tanpaKbmClicked = true }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_semester_booking_history").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_open_tanpa_kbm_policy").assertDoesNotExist()

        composeRule.onNodeWithTag("fab_speed_dial_booking").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("btn_scan_qr_booking").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_semester_booking_history").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_open_tanpa_kbm_policy").assertIsDisplayed()
        composeRule.onNodeWithText("Riwayat Semester").assertIsDisplayed()
        composeRule.onNodeWithText("Tanpa KBM").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_open_tanpa_kbm_policy").performClick()
        composeRule.waitForIdle()
        assertTrue(tanpaKbmClicked)

        composeRule.onNodeWithTag("fab_speed_dial_booking").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_semester_booking_history").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_booking_semester_history").assertIsDisplayed()
    }

    @Test
    fun labBookingScreen_singleLabUser_hidesLabFilterAndSortOptions() {
        val singleLabProfile = creatorProfile(uid = "uid-staff").copy(
            email = "staff@simlab.test",
            role = UserRole.STAF_LAB.code,
            assignedLabIds = listOf("TKJ1"),
            assignedMajorId = "TKJ",
            isSystemOwner = false
        )
        val bookingRepo = BookingRepository(firestore)
        val sysRepo = SystemConfigRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    LabBookingScreen(
                        userProfile = singleLabProfile,
                        labs = listOf(defaultLabs.first()),
                        selectedLabId = "ALL",
                        bookingRepository = bookingRepo,
                        systemConfigRepository = sysRepo,
                        auditRepository = auditRepo,
                        sharedBookings = listOf(
                            LabBooking(
                                id = "bk-single-1",
                                labId = "TKJ1",
                                labName = "Lab TKJ 1",
                                borrowerName = "Budi",
                                purpose = "Praktikum Jaringan",
                                dateString = "2026-06-02",
                                lessonHour = "08:00 - 10:00",
                                status = BookingStatus.APPROVED.code
                            )
                        )
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chip_booking_lab_all").assertDoesNotExist()
        composeRule.onNodeWithTag("chip_booking_lab_tkj1").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_sort_booking").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ruang Lab A–Z").assertDoesNotExist()
        composeRule.onNodeWithText("Ruang Lab Z–A").assertDoesNotExist()
    }

    @Test
    fun labBookingScreen_multiLabUser_showsLabFilterAndSortAndPreservesAllLabsBookings() {
        val profile = creatorProfile()
        val bookingRepo = BookingRepository(firestore)
        val sysRepo = SystemConfigRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val todayIso = ScheduleTimeUtils.todayIsoDate()
        val sampleBookings = listOf(
            LabBooking(
                id = "bk-lab-1",
                labId = "TKJ1",
                labName = "Lab TKJ 1",
                borrowerName = "Andi TKJ1",
                purpose = "Rakit PC",
                dateString = todayIso,
                lessonHour = "08:00 - 10:00",
                status = BookingStatus.APPROVED.code
            ),
            LabBooking(
                id = "bk-lab-2",
                labId = "TKJ2",
                labName = "Lab TKJ 2",
                borrowerName = "Citra TKJ2",
                purpose = "Routing Cisco",
                dateString = todayIso,
                lessonHour = "10:00 - 12:00",
                status = BookingStatus.APPROVED.code
            ),
            LabBooking(
                id = "bk-all",
                labId = "ALL",
                applyToAllLabs = true,
                borrowerName = "Panitia Ujian",
                purpose = "Simulasi ANBK",
                dateString = todayIso,
                lessonHour = "07:30 - 12:00",
                status = BookingStatus.APPROVED.code
            )
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    LabBookingScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        bookingRepository = bookingRepo,
                        systemConfigRepository = sysRepo,
                        auditRepository = auditRepo,
                        sharedBookings = sampleBookings
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("chip_booking_lab_all").assertIsDisplayed().assertIsSelected()
        composeRule.onNodeWithTag("chip_booking_lab_tkj1").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("2 Pengajuan").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_sort_booking").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ruang Lab A–Z").assertIsDisplayed()
        composeRule.onNodeWithText("Ruang Lab Z–A").assertIsDisplayed()
    }

    @Test
    fun maintenanceScreen_placesSortDropdownRightAndFocusAndViewModeBelow() {
        val profile = creatorProfile()
        val invRepo = InventoryRepository(firestore)
        val maintRepo = MaintenanceRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val task = MaintenanceTask(
            id = "maint-layout-1",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            assetId = "ast-1",
            assetName = "PC Client 01",
            scopeType = MaintenanceScope.ALL_UNITS.code,
            title = "Pembersihan Rutin",
            scheduledAtMs = System.currentTimeMillis() + 86_400_000L,
            status = MaintenanceStatus.SCHEDULED.code
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    MaintenanceScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        maintenanceRepository = maintRepo,
                        inventoryRepository = invRepo,
                        auditRepository = auditRepo,
                        sharedMaintenanceTasks = listOf(task),
                        sharedAssets = emptyList()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val sortBounds = composeRule.onNodeWithTag("btn_sort_maintenance").assertIsDisplayed().getBoundsInRoot()
        val focusBounds = composeRule.onNodeWithTag("btn_focus_maintenance_table").assertIsDisplayed().getBoundsInRoot()
        val tableToggleBounds = composeRule.onNodeWithTag("btn_maint_view_table").assertIsDisplayed().getBoundsInRoot()

        assertTrue(
            "Sort dropdown should be on the right side (left=${sortBounds.left.value})",
            sortBounds.left.value > 180f
        )
        assertTrue(
            "Focus table button (top=${focusBounds.top.value}) should appear below sort dropdown (bottom=${sortBounds.bottom.value})",
            focusBounds.top.value >= sortBounds.bottom.value - 2f
        )
        assertTrue(
            "View mode toggle (top=${tableToggleBounds.top.value}) should appear below sort dropdown (bottom=${sortBounds.bottom.value})",
            tableToggleBounds.top.value >= sortBounds.bottom.value - 2f
        )
    }

    @Test
    fun procurementScreen_emptyState_and_populatedCreatorQueueDefaultTab_renderCleanly() {
        val staf = UserProfile(
            id = "uid-staf-proc",
            email = "staf@smk.sch.id",
            name = "Budi Staf",
            role = UserRole.STAF_LAB.code,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val creator = creatorProfile()
        val procRepo = ProcurementRepository(firestore)
        val sampleApproved = ProcurementRequest(
            id = "proc-approved-1",
            requestNo = "PGJ-20261209-ABCD",
            labId = "TKJ1",
            labName = "Lab TKJ 1",
            majorId = "MAJOR_TKJ",
            majorCode = "TKJ",
            title = "Pengadaan Kabel LAN Cat6",
            reason = "Kebutuhan praktikum jaringan kelas XI",
            priority = ProcurementPriority.HIGH.code,
            status = ProcurementStatus.APPROVED.code,
            approvals = mapOf(
                "kepalaLab" to ProcurementStage(state = ProcurementStageState.APPROVED.code, byName = "Kepala Lab"),
                "kaprog" to ProcurementStage(state = ProcurementStageState.APPROVED.code, byName = "Kaprog")
            ),
            items = listOf(
                ProcurementItem(
                    name = "Kabel UTP Cat6",
                    itemType = ProcurementItemType.SUPPLY.code,
                    category = "Jaringan",
                    quantity = 2,
                    unit = "box",
                    estUnitPrice = 1250000L
                )
            ),
            createdBy = "uid-staf-proc",
            createdByName = "Budi Staf",
            createdByRole = UserRole.STAF_LAB.code
        )

        val procLabs = listOf(
            Lab(
                id = "TKJ1",
                code = "TKJ1",
                name = "Lab TKJ 1",
                majorId = "MAJOR_TKJ",
                majorCode = "TKJ",
                location = "Lt. 2",
                capacity = 36,
                isActive = true
            ),
            Lab(
                id = "TKJ2",
                code = "TKJ2",
                name = "Lab TKJ 2",
                majorId = "MAJOR_TKJ",
                majorCode = "TKJ",
                location = "Lt. 2",
                capacity = 36,
                isActive = true
            )
        )

        var activeProfile by mutableStateOf(staf)
        var requests by mutableStateOf(emptyList<ProcurementRequest>())

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    ProcurementScreen(
                        userProfile = activeProfile,
                        labs = procLabs,
                        majors = listOf(SchoolMajor(id = "MAJOR_TKJ", code = "TKJ", name = "TKJ")),
                        selectedLabId = "ALL",
                        procurementRepository = procRepo,
                        sharedProcurementRequests = requests
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("procurement_screen").assertIsDisplayed()
        composeRule.onNodeWithText("Belum Ada Pengajuan").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_create_procurement").assertIsDisplayed()

        // Switch to Creator with an APPROVED item: smart default tab selects Antrean Creator
        activeProfile = creator
        requests = listOf(sampleApproved)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("tab_procurement_creator_queue").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_export_procurement_speed_dial").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_export_procurement_speed_dial").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("speed_dial_export_creator_filtered").assertIsDisplayed()
        composeRule.onNodeWithTag("speed_dial_export_creator_summary").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_export_procurement_speed_dial").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("procurement_lazy_list").performScrollToNode(hasText("Pengadaan Kabel LAN Cat6"))
        composeRule.onNodeWithTag("btn_quick_screen_proc-approved-1").assertIsDisplayed()
        composeRule.onNodeWithText("Pengadaan Kabel LAN Cat6").assertIsDisplayed()
    }

    @Test
    fun procurementScreen_accessDenied_showsWarningBannerAndHidesEmptyState() {
        val staf = UserProfile(
            id = "uid-staf-proc-denied",
            email = "staf@smk.sch.id",
            name = "Budi Staf",
            role = UserRole.STAF_LAB.code,
            status = UserProfile.STATUS_ACTIVE,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val procRepo = ProcurementRepository(firestore)
        procRepo.handleListenerErrorForTesting(
            tag = "ProcurementRepo",
            error = FirebaseFirestoreException(
                "Missing or insufficient permissions.",
                FirebaseFirestoreException.Code.PERMISSION_DENIED
            )
        )
        val procLabs = listOf(
            Lab(
                id = "TKJ1",
                code = "TKJ1",
                name = "Lab TKJ 1",
                majorId = "MAJOR_TKJ",
                majorCode = "TKJ",
                location = "Lt. 2",
                capacity = 36,
                isActive = true
            )
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    ProcurementScreen(
                        userProfile = staf,
                        labs = procLabs,
                        majors = listOf(SchoolMajor(id = "MAJOR_TKJ", code = "TKJ", name = "TKJ")),
                        selectedLabId = "ALL",
                        procurementRepository = procRepo,
                        sharedProcurementRequests = emptyList()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("procurement_access_denied_card").assertIsDisplayed()
        composeRule.onNodeWithText("Akses Data Pengajuan Ditolak").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Server menolak akses data Pengajuan. Kemungkinan aturan keamanan Firestore versi 3.4.3 belum dipublikasikan. Hubungi admin sistem."
        ).assertIsDisplayed()
        composeRule.onNodeWithTag("btn_retry_procurement_access").assertIsDisplayed()
        composeRule.onNodeWithTag("fab_create_procurement").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("Belum Ada Pengajuan").fetchSemanticsNodes().isEmpty())

        // Tapping Retry clears accessError state cleanly
        composeRule.onNodeWithTag("btn_retry_procurement_access").performClick()
        composeRule.waitForIdle()
        assertEquals(ProcurementRepository.ProcurementAccessState.Ok, procRepo.accessState.value)
        composeRule.onNodeWithText("Belum Ada Pengajuan").assertIsDisplayed()
    }

    @Test
    fun dashboardScreen_showsSystemDeviceAndCloudSyncMonitor_forAllRolesEvenWhenOnlineSynced() {
        val invRepo = InventoryRepository(firestore)
        val bookingRepo = BookingRepository(firestore)
        val loanRepo = LoanRepository(firestore)
        val damageRepo = DamageReportRepository(firestore)
        val docRepo = DocumentRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val sysRepo = SystemConfigRepository(firestore)

        val stafProfile = UserProfile(
            id = "uid-staf-dash",
            email = "staf@smk.sch.id",
            name = "Budi Staf",
            role = UserRole.STAF_LAB.code,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val kepalaLabProfile = UserProfile(
            id = "uid-kepala-lab-dash",
            email = "kalab@smk.sch.id",
            name = "Siti Kepala Lab",
            role = UserRole.KEPALA_LAB_TIK.code,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )

        var activeProfile by mutableStateOf(stafProfile)
        var storageSyncClicks = 0
        val onlineStatus = CloudSyncStatus(
            isNetworkOnline = true,
            isServingFromCache = false,
            hasPendingWrites = false,
            lastServerSyncAtMs = System.currentTimeMillis(),
            lastError = ""
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    DashboardScreen(
                        userProfile = activeProfile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        onLabSelected = {},
                        inventoryRepository = invRepo,
                        bookingRepository = bookingRepo,
                        loanRepository = loanRepo,
                        damageReportRepository = damageRepo,
                        documentRepository = docRepo,
                        auditRepository = auditRepo,
                        systemConfigRepository = sysRepo,
                        onNavigate = { dest ->
                            if (dest == SimlabNavDestination.STORAGE_SYNC) {
                                storageSyncClicks++
                            }
                        },
                        sharedAssets = emptyList(),
                        sharedBookings = emptyList(),
                        sharedLoans = emptyList(),
                        sharedReports = emptyList(),
                        sharedIsDummyCleaned = true,
                        sharedOperationalHours = SchoolOperationalHours(),
                        sharedGeneralInfo = SystemGeneralInfo(),
                        sharedCloudSyncStatus = onlineStatus,
                        sharedPushConfig = PushDispatcherConfig()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_scroll_list").performScrollToKey("infra_monitor")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("text_dashboard_system_status").assertIsDisplayed()
        composeRule.onNodeWithText("Perangkat").assertIsDisplayed()
        composeRule.onNodeWithText("Cloud Sync").assertIsDisplayed()
        composeRule.onNodeWithTag("card_dashboard_cloud_sync").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, storageSyncClicks)

        // Also verify Kepala Lab sees the monitor section when ONLINE_SYNCED
        activeProfile = kepalaLabProfile
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dashboard_scroll_list").performScrollToKey("infra_monitor")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("text_dashboard_system_status").assertIsDisplayed()
        composeRule.onNodeWithTag("card_dashboard_cloud_sync").assertIsDisplayed()
    }

    @Test
    fun inventoryScreen_narrow360dpAndReadOnly_keepsToolbarSingleRowAndSpeedDialAccessible() {
        val profile = creatorProfile()
        val invRepo = InventoryRepository(firestore)
        val catRepo = CategoryRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val loanRepo = LoanRepository(firestore)
        val assets = listOf(
            Asset(
                id = "ast-narrow-1",
                labId = "TKJ1",
                categoryName = "KOMPUTER",
                code = "AST-TKJ1-001",
                name = "PC Praktikum 01",
                condition = AssetCondition.GOOD.code,
                status = AssetStatus.AVAILABLE.code,
                totalStock = 10,
                availableStock = 10,
                goodCount = 10
            )
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(360.dp).height(820.dp)) {
                    InventoryScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        inventoryRepository = invRepo,
                        categoryRepository = catRepo,
                        auditRepository = auditRepo,
                        loanRepository = loanRepo,
                        sharedAssets = assets,
                        sharedLoans = emptyList(),
                        isReadOnlyMaintenance = true
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val exportBounds = composeRule.onNodeWithText("Ekspor").assertIsDisplayed().getBoundsInRoot()
        val focusBounds = composeRule.onNodeWithTag("btn_focus_inventory_table").assertIsDisplayed().getBoundsInRoot()
        val tableBounds = composeRule.onNodeWithTag("btn_view_table").assertIsDisplayed().getBoundsInRoot()

        assertTrue(
            "Export, Focus, and View toggle should share one horizontal row on 360dp width",
            kotlin.math.abs(exportBounds.top.value - focusBounds.top.value) <= 6f &&
                kotlin.math.abs(focusBounds.top.value - tableBounds.top.value) <= 6f
        )
        assertTrue(
            "Toolbar controls must not overlap horizontally on 360dp width",
            exportBounds.right.value <= focusBounds.left.value &&
                focusBounds.right.value <= tableBounds.left.value
        )

        composeRule.onNodeWithTag("fab_add_asset").assertDoesNotExist()
        composeRule.onNodeWithTag("fab_speed_dial_inventory").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_scan_qr_inventory").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_print_inventory_labels").assertIsDisplayed()
    }

    @Test
    fun storageAndOfflineSyncScreen_rendersStructuredPermissionDeniedDiagnostics() {
        val status = CloudSyncStatus(
            isNetworkOnline = true,
            isServingFromCache = false,
            lastError = "Missing or insufficient permissions.",
            errorCode = "PERMISSION_DENIED",
            errorCategory = SyncErrorCategory.PERMISSION_DENIED,
            errorOperation = "GET",
            errorDocumentPath = "system_config/app_state",
            errorSourceKey = "CloudSyncWorker",
            heartbeatAuthHalted = true
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(380.dp).height(820.dp)) {
                    StorageAndOfflineSyncScreen(
                        cloudSyncStatus = status,
                        generalInfo = SystemGeneralInfo()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("sync_diagnostic_card").assertIsDisplayed()
        composeRule.onNodeWithText("Akses Cloud Ditolak (PERMISSION_DENIED)").assertIsDisplayed()
        composeRule.onNodeWithText("CloudSyncWorker").assertIsDisplayed()
        composeRule.onNodeWithText("PERMISSION_DENIED (PERMISSION_DENIED)").assertIsDisplayed()
        composeRule.onNodeWithText("GET").assertIsDisplayed()
        composeRule.onNodeWithText("system_config/app_state").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_force_cloud_sync").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_copy_sync_diagnostics").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun consumablesScreen_cardModeLongUnit_keepsDeleteAndEditButtonsVisibleAt360dp() {
        val profile = creatorProfile()
        val consumableRepo = ConsumableRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val items = listOf(
            ConsumableItem(
                id = "bhp-utp-long",
                labId = "TIK",
                code = "BHP-UTP-CAT6",
                name = "UTP Cat6",
                category = "KABEL & KONEKTOR",
                unit = "meter panjang roll",
                currentStock = 10,
                minStock = 5
            )
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(360.dp).height(960.dp)) {
                    ConsumablesScreen(
                        userProfile = profile,
                        labs = listOf(
                            Lab(
                                id = "TIK",
                                code = "TIK",
                                name = "Lab TIK",
                                isSharedRoom = true,
                                isActive = true
                            )
                        ),
                        selectedLabId = "ALL",
                        consumables = items,
                        consumableLogs = emptyList(),
                        consumableRepository = consumableRepo,
                        auditRepository = auditRepo,
                        defaultViewMode = DefaultListViewMode.CARDS
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_consumable_bhp-utp-long").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_use_consumable_bhp-utp-long").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_restock_consumable_bhp-utp-long").performScrollTo().assertIsDisplayed()
        val editBounds = composeRule.onNodeWithTag("btn_edit_consumable_bhp-utp-long").performScrollTo().assertIsDisplayed().getBoundsInRoot()
        val deleteBounds = composeRule.onNodeWithTag("btn_delete_consumable_bhp-utp-long").performScrollTo().assertIsDisplayed().getBoundsInRoot()
        assertTrue(
            "Delete icon must remain inside 360dp card width (right=${deleteBounds.right.value})",
            deleteBounds.right.value <= 360f && deleteBounds.left.value >= editBounds.right.value - 2f
        )
    }

    @Test
    fun scheduleScreen_fabAndSpeedDial_rendersExportAndCreatorHoursCorrectly() {
        val permCreator = creatorProfile()
        val staf = UserProfile(
            id = "uid-staf-sched",
            email = "staf@smk.sch.id",
            name = "Budi Staf",
            role = UserRole.STAF_LAB.code,
            status = UserProfile.STATUS_ACTIVE,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val bookingRepo = BookingRepository(firestore)
        val sysRepo = SystemConfigRepository(firestore)
        val auditRepo = AuditRepository(firestore)

        var activeUser by mutableStateOf(permCreator)
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(380.dp).height(820.dp)) {
                    ScheduleScreen(
                        userProfile = activeUser,
                        labs = defaultLabs.map {
                            it.copy(majorId = "MAJOR_TKJ", majorCode = "TKJ")
                        },
                        selectedLabId = "ALL",
                        bookingRepository = bookingRepo,
                        systemConfigRepository = sysRepo,
                        auditRepository = auditRepo,
                        sharedBookings = emptyList(),
                        sharedOperationalHours = SchoolOperationalHours(),
                        sharedKbmExclusions = emptyList()
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val fabBounds = composeRule.onNodeWithTag("fab_add_schedule").assertIsDisplayed().getBoundsInRoot()
        composeRule.onNodeWithTag("btn_export_schedule_excel").assertDoesNotExist()
        composeRule.onNodeWithTag("btn_edit_school_hours").assertDoesNotExist()

        composeRule.onNodeWithTag("fab_speed_dial_schedule").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val exportBounds = composeRule.onNodeWithTag("btn_export_schedule_excel").assertIsDisplayed().getBoundsInRoot()
        val hoursBounds = composeRule.onNodeWithTag("btn_edit_school_hours").assertIsDisplayed().getBoundsInRoot()
        assertTrue(
            "Speed dial items must appear above main FAB",
            exportBounds.bottom.value <= fabBounds.top.value &&
                hoursBounds.bottom.value <= fabBounds.top.value
        )

        // Collapse menu and switch to non-permanent staff: Atur Jam must not be in speed dial
        composeRule.onNodeWithTag("fab_speed_dial_schedule").performClick()
        composeRule.waitForIdle()
        activeUser = staf
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("fab_speed_dial_schedule").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_export_schedule_excel").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_edit_school_hours").assertDoesNotExist()
    }

    @Test
    fun maintenanceScreen_speedDial_movesMonthlyReportAboveMainFab() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val profile = creatorProfile()
        val maintRepo = MaintenanceRepository(firestore)
        val invRepo = InventoryRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val consumableRepo = ConsumableRepository(firestore)
        val workstationRepo = WorkstationRepository(firestore)
        val sigRepo = ReportSignatureRepository(firestore)
        val prefsRepo = AppPreferencesRepository(context)

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(380.dp).height(840.dp)) {
                    MaintenanceScreen(
                        userProfile = profile,
                        labs = defaultLabs,
                        selectedLabId = "ALL",
                        maintenanceRepository = maintRepo,
                        inventoryRepository = invRepo,
                        auditRepository = auditRepo,
                        sharedMaintenanceTasks = emptyList(),
                        sharedAssets = emptyList(),
                        consumableRepository = consumableRepo,
                        workstationRepository = workstationRepo,
                        reportSignatureRepository = sigRepo,
                        appPreferencesRepository = prefsRepo
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val mainFabBounds = composeRule.onNodeWithTag("fab_create_maintenance").assertIsDisplayed().getBoundsInRoot()
        composeRule.onNodeWithTag("btn_maintenance_monthly_report").assertDoesNotExist()

        composeRule.onNodeWithTag("fab_speed_dial_maintenance").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        val reportBounds = composeRule.onNodeWithTag("btn_maintenance_monthly_report").assertIsDisplayed().getBoundsInRoot()
        assertTrue(
            "Report speed dial action must render above main maintenance FAB",
            reportBounds.bottom.value <= mainFabBounds.top.value
        )
    }

    @Test
    fun userManagementCard_displaysAvatarImageAndInitialsFallbackAndActionGrid() {
        val permCreator = creatorProfile()
        val tinyPngBase64 = rememberTestPngBase64()
        val photoUser = UserProfile(
            id = "usr-photo-1",
            email = "kalab.tkj@smk.sch.id",
            name = "Rina Kepala Lab",
            role = UserRole.KEPALA_LAB_TIK.code,
            status = UserProfile.STATUS_ACTIVE,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1"),
            position = "Kepala Lab TKJ",
            avatarBase64 = tinyPngBase64
        )
        val initialsUser = UserProfile(
            id = "usr-init-2",
            email = "staf.tkj@smk.sch.id",
            name = "Andi Pratama",
            role = UserRole.STAF_LAB.code,
            status = UserProfile.STATUS_ACTIVE,
            assignedMajorId = "MAJOR_TKJ",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ2"),
            banned = true
        )

        composeRule.setContent {
            SimlabTheme {
                androidx.compose.foundation.layout.Column(
                    modifier = Modifier.width(360.dp).height(820.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        UserCardItem(
                            user = photoUser,
                            currentUser = permCreator,
                            labs = defaultLabs,
                            isCompact = true,
                            onRoleChange = {},
                            onOpenLabAssignment = {},
                            onEditDetails = {},
                            onDelete = {},
                            onToggleBan = {}
                        )
                    }
                    Box(modifier = Modifier.weight(1f)) {
                        UserCardItem(
                            user = initialsUser,
                            currentUser = permCreator,
                            labs = defaultLabs,
                            isCompact = true,
                            onRoleChange = {},
                            onOpenLabAssignment = {},
                            onEditDetails = {},
                            onDelete = {},
                            onToggleBan = {}
                        )
                    }
                }
            }
        }

        composeRule.waitUntil(timeoutMillis = 5_000L) {
            composeRule.onAllNodesWithText("AP").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("avatar_user_usr-photo-1").assertIsDisplayed()
        composeRule.onNodeWithTag("avatar_user_usr-init-2").assertIsDisplayed()
        composeRule.onNodeWithText("AP").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_edit_user_usr-photo-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_delete_user_usr-photo-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_assign_labs_usr-photo-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_toggle_ban_usr-photo-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_toggle_ban_usr-init-2").assertIsDisplayed()
    }

    @Test
    fun userManagementScreen_invitationsTab_hidesRevoked_rendersExpiredCleanup_andFailsFastWithoutBackend() {
        val permCreator = creatorProfile()
        val userRepo = UserRepository(firestore)
        val auditRepo = AuditRepository(firestore)
        val nowMs = System.currentTimeMillis()
        val sampleInvitations = listOf(
            UserInvitation(
                id = "inv-active-1",
                email = "aktif.baru@smk.sch.id",
                role = UserRole.STAF_LAB.code,
                assignedMajorId = "MAJOR_TKJ",
                assignedMajorCode = "TKJ",
                assignedLabIds = listOf("TKJ1"),
                status = UserInvitation.STATUS_INVITED,
                invitedByName = "M. Fahmi",
                expiresAtMs = nowMs + 86_400_000L
            ),
            UserInvitation(
                id = "inv-expired-1",
                email = "telat.setup@smk.sch.id",
                role = UserRole.KEPALA_LAB_TIK.code,
                assignedMajorId = "MAJOR_TKJ",
                assignedMajorCode = "TKJ",
                assignedLabIds = listOf("TKJ2"),
                status = UserInvitation.STATUS_INVITED,
                invitedByName = "M. Fahmi",
                expiresAtMs = nowMs - 86_400_000L
            ),
            UserInvitation(
                id = "inv-legacy-revoked",
                email = "lama.dicabut@smk.sch.id",
                role = UserRole.STAF_LAB.code,
                assignedMajorId = "MAJOR_TKJ",
                assignedMajorCode = "TKJ",
                status = UserInvitation.STATUS_REVOKED,
                expiresAtMs = nowMs + 86_400_000L
            ),
            UserInvitation(
                id = "inv-completed-1",
                email = "sudah.aktif@smk.sch.id",
                role = UserRole.STAF_LAB.code,
                assignedMajorId = "MAJOR_TKJ",
                assignedMajorCode = "TKJ",
                status = UserInvitation.STATUS_COMPLETED,
                expiresAtMs = nowMs + 86_400_000L
            )
        )

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(420.dp).height(860.dp)) {
                    UserManagementScreen(
                        currentUserProfile = permCreator,
                        labs = defaultLabs,
                        userRepository = userRepo,
                        auditRepository = auditRepo,
                        majors = listOf(SchoolMajor(id = "MAJOR_TKJ", code = "TKJ", name = "TKJ")),
                        sharedInvitations = sampleInvitations,
                        sharedVercelBaseUrl = ""
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("tab_users_invitations").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Active and expired invitations render; legacy REVOKED and COMPLETED invitations are hidden
        composeRule.onNodeWithTag("card_invitation_inv-active-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_resend_invite_inv-active-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_revoke_invite_inv-active-1").assertIsDisplayed()

        composeRule.onNodeWithTag("card_invitation_inv-expired-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_cleanup_invite_inv-expired-1").assertIsDisplayed()
        composeRule.onNodeWithText("Hapus Bersih").assertIsDisplayed()

        composeRule.onNodeWithTag("card_invitation_inv-legacy-revoked").assertDoesNotExist()
        composeRule.onNodeWithTag("card_invitation_inv-completed-1").assertDoesNotExist()

        // Confirming revoke without backend URL must fail fast with error dialog and keep the card intact
        composeRule.onNodeWithTag("btn_revoke_invite_inv-active-1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_confirm_revoke_invite").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("dialog_invite_error_detail").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_close_invite_error_detail").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("card_invitation_inv-active-1").assertIsDisplayed()
    }

    @Test
    fun accessRequestQueueCard_displaysBothApproveAndRejectButtonsWithoutClipping_onPhoneAndTablet() {
        val nowMs = 1_800_000_000_000L
        val requests = listOf(
            AccessRequest(
                uid = "req-1",
                email = "pemohon.satu@gmail.com",
                displayName = "Calon Guru Lab Pertama",
                status = AccessRequest.STATUS_PENDING,
                requestedAtMs = nowMs - 60_000L,
                expiresAtMs = nowMs + 86_000_000L
            ),
            AccessRequest(
                uid = "req-2",
                email = "pemohon.dua@gmail.com",
                displayName = "Calon Staf Lab Kedua",
                status = AccessRequest.STATUS_PENDING,
                requestedAtMs = nowMs - 120_000L,
                expiresAtMs = nowMs + 86_000_000L
            )
        )
        var rejectedUid: String? = null
        var containerWidthDp by mutableStateOf(360)

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(containerWidthDp.dp).height(760.dp)) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 300.dp, maxColumns = 2)
                        val isCompact = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            simlabAdaptiveGridRows(
                                items = requests,
                                columns = columns,
                                isCompact = isCompact,
                                keyPrefix = "queue_test",
                                keySelector = { it.uid },
                                contentType = "access_request_card"
                            ) { req, cardCompact ->
                                AccessRequestCard(
                                    request = req,
                                    nowMs = nowMs,
                                    isProcessing = false,
                                    isCompact = cardCompact,
                                    onApprove = {},
                                    onReject = { rejectedUid = req.uid }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Standard compact phone width (360dp): both Approve and Reject must be fully displayed inside card
        composeRule.waitForIdle()
        val cardBoundsPhone = composeRule.onNodeWithTag("card_access_request_req-1").assertIsDisplayed().getBoundsInRoot()
        val approveBoundsPhone = composeRule.onNodeWithTag("btn_approve_request_req-1").assertIsDisplayed().getBoundsInRoot()
        val rejectBoundsPhone = composeRule.onNodeWithTag("btn_reject_request_req-1").assertIsDisplayed().getBoundsInRoot()
        assertTrue(rejectBoundsPhone.height >= 48.dp)
        assertTrue(rejectBoundsPhone.bottom <= cardBoundsPhone.bottom + 1.dp)
        assertTrue(approveBoundsPhone.bottom <= cardBoundsPhone.bottom + 1.dp)

        composeRule.onNodeWithTag("btn_reject_request_req-1").performClick()
        assertEquals("req-1", rejectedUid)

        // Ultra-compact phone width (320dp -> stacked Column buttons)
        containerWidthDp = 320
        composeRule.waitForIdle()
        val cardBoundsNarrow = composeRule.onNodeWithTag("card_access_request_req-1").assertIsDisplayed().getBoundsInRoot()
        val rejectBoundsNarrow = composeRule.onNodeWithTag("btn_reject_request_req-1").assertIsDisplayed().getBoundsInRoot()
        assertTrue(rejectBoundsNarrow.height >= 48.dp)
        assertTrue(rejectBoundsNarrow.bottom <= cardBoundsNarrow.bottom + 1.dp)

        // Tablet 2-column width (720dp -> IntrinsicSize.Min active)
        containerWidthDp = 720
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_approve_request_req-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_reject_request_req-1").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_approve_request_req-2").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_reject_request_req-2").assertIsDisplayed().performClick()
        assertEquals("req-2", rejectedUid)
    }

    private fun rememberTestPngBase64(): String {
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(0xFF0D9488.toInt())
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun <T> runWithMainLooperPumped(
        timeoutMs: Long = 20_000L,
        block: suspend () -> T
    ): T {
        val deferred = CoroutineScope(Dispatchers.IO).async {
            withTimeout(timeoutMs) { block() }
        }
        val deadline = System.currentTimeMillis() + timeoutMs + 1_000L
        while (!deferred.isCompleted && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(3)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        return runBlocking { deferred.await() }
    }
}
