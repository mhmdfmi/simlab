package com.example.application

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTransaction
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.GlobalAnnouncement
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.documents.LabNotification
import com.example.data.model.inventory.LabShiftLog
import com.example.data.model.access.LoginHistoryEntry
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserSession
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.inventory.CategoryRepository
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.inventory.ConsumableRepository
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.shared.FirestoreQueryUtils.safeFirestoreList
import com.example.data.repository.shared.FirestoreQueryUtils.safeObserve
import com.example.data.repository.documents.GlobalAnnouncementRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.booking.KbmExclusionRepository
import com.example.data.repository.notification.LabNotificationRepository
import com.example.data.repository.academic.LabRepository
import com.example.data.repository.inventory.LabShiftLogRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.inventory.MaintenanceRepository
import com.example.data.repository.procurement.ProcurementRepository
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.notification.ReminderPreferencesRepository
import com.example.data.repository.academic.SchoolAcademicRepository
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.academic.SchoolPersonnelRepository
import com.example.data.repository.access.SecuritySessionRepository
import com.example.data.repository.inventory.StockOpnameRepository
import com.example.data.repository.governance.SystemAppState
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemMaintenanceMode
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.governance.SystemReportSignatory
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.analytics.AnalyticsCalculator
import com.example.domain.analytics.AnalyticsPeriod
import com.example.domain.analytics.AnalyticsSummary
import com.example.domain.booking.LabReminderEvaluator
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.booking.ReminderSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Stable
data class SimlabAppUiState(
    val userProfile: UserProfile? = null,
    val allLabs: List<Lab> = emptyList(),
    val scopedLabs: List<Lab> = emptyList(),
    val majors: List<SchoolMajor> = emptyList(),
    val classes: List<SchoolClass> = emptyList(),
    val subjects: List<SchoolSubject> = emptyList(),
    val personnel: List<SchoolPersonnel> = emptyList(),
    val categories: List<AssetCategory> = emptyList(),
    val sharedAssets: List<Asset> = emptyList(),
    val sharedBookings: List<LabBooking> = emptyList(),
    val sharedLoans: List<EquipmentLoan> = emptyList(),
    val sharedReports: List<DamageReport> = emptyList(),
    val sharedOpnameSessions: List<StockOpnameSession> = emptyList(),
    val sharedMaintenanceTasks: List<MaintenanceTask> = emptyList(),
    val sharedWorkstations: List<WorkstationUnit> = emptyList(),
    val sharedConsumables: List<ConsumableItem> = emptyList(),
    val sharedConsumableLogs: List<ConsumableTransaction> = emptyList(),
    val sharedShiftLogs: List<LabShiftLog> = emptyList(),
    val sharedAnnouncements: List<GlobalAnnouncement> = emptyList(),
    val sharedProcurementRequests: List<ProcurementRequest> = emptyList(),
    val sharedKbmExclusions: List<KbmExclusion> = emptyList(),
    val isDummyCleaned: Boolean = true,
    val operationalHours: SchoolOperationalHours = SchoolOperationalHours(),
    val generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    val pushConfig: PushDispatcherConfig = PushDispatcherConfig(),
    val operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    val numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    val maintenanceMode: SystemMaintenanceMode = SystemMaintenanceMode(),
    val reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    val cloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    val reminderPreferences: ReminderPreferences = ReminderPreferences(),
    val reminderSummary: ReminderSummary = ReminderSummary(),
    val nextReminderTriggerDelayMs: Long? = null,
    val teamNotifications: List<LabNotification> = emptyList(),
    val unreadNotificationCount: Int = 0,
    val recentLoginHistory: List<LoginHistoryEntry> = emptyList(),
    val activeSessions: List<UserSession> = emptyList(),
    val analyticsSummary: AnalyticsSummary = AnalyticsSummary(),
    val analyticsPeriod: AnalyticsPeriod = AnalyticsPeriod.MONTH_30D,
    val analyticsMajorFilterId: String = "ALL"
)

private data class ScopedOperationalBundle(
    val assets: List<Asset> = emptyList(),
    val bookings: List<LabBooking> = emptyList(),
    val loans: List<EquipmentLoan> = emptyList(),
    val reports: List<DamageReport> = emptyList(),
    val opnameSessions: List<StockOpnameSession> = emptyList(),
    val maintenanceTasks: List<MaintenanceTask> = emptyList(),
    val teamNotifications: List<LabNotification> = emptyList(),
    val recentLoginHistory: List<LoginHistoryEntry> = emptyList(),
    val activeSessions: List<UserSession> = emptyList()
)

private data class LabOperationsExtraBundle(
    val workstations: List<WorkstationUnit> = emptyList(),
    val consumables: List<ConsumableItem> = emptyList(),
    val consumableLogs: List<ConsumableTransaction> = emptyList(),
    val shiftLogs: List<LabShiftLog> = emptyList(),
    val announcements: List<GlobalAnnouncement> = emptyList(),
    val procurementRequests: List<ProcurementRequest> = emptyList(),
    val kbmExclusions: List<KbmExclusion> = emptyList()
)

private data class SystemPoliciesBundle(
    val operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    val numberingQrPolicy: SystemNumberingQrPolicy = SystemNumberingQrPolicy(),
    val maintenanceMode: SystemMaintenanceMode = SystemMaintenanceMode(),
    val reportSignatory: SystemReportSignatory = SystemReportSignatory(),
    val cloudSyncStatus: CloudSyncStatus = CloudSyncStatus()
)

private data class AnalyticsInputSlice(
    val assets: List<Asset> = emptyList(),
    val bookings: List<LabBooking> = emptyList(),
    val loans: List<EquipmentLoan> = emptyList()
)

private data class ReminderScopedSlice(
    val loans: List<EquipmentLoan> = emptyList(),
    val bookings: List<LabBooking> = emptyList(),
    val maintenanceTasks: List<MaintenanceTask> = emptyList(),
    val teamNotifications: List<LabNotification> = emptyList()
)

private data class MasterMetadataBundle(
    val labs: List<Lab> = emptyList(),
    val scopedLabs: List<Lab> = emptyList(),
    val majors: List<SchoolMajor> = emptyList(),
    val classes: List<SchoolClass> = emptyList(),
    val subjects: List<SchoolSubject> = emptyList(),
    val personnel: List<SchoolPersonnel> = emptyList(),
    val categories: List<AssetCategory> = emptyList(),
    val appState: SystemAppState = SystemAppState(),
    val hasLoadedAppState: Boolean = false,
    val generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    val pushConfig: PushDispatcherConfig = PushDispatcherConfig()
)

private data class ReminderEvalOutput(
    val summary: ReminderSummary = ReminderSummary(),
    val visibleTeamNotifications: List<LabNotification> = emptyList(),
    val nextDelayMs: Long? = null,
    val unreadCount: Int = 0
)

@OptIn(ExperimentalCoroutinesApi::class)
class SimlabAppViewModel(
    appContext: Context,
    private val userProfileFlow: StateFlow<UserProfile?>,
    labRepository: LabRepository,
    schoolAcademicRepository: SchoolAcademicRepository,
    schoolPersonnelRepository: SchoolPersonnelRepository,
    systemConfigRepository: SystemConfigRepository,
    inventoryRepository: InventoryRepository,
    bookingRepository: BookingRepository,
    loanRepository: LoanRepository,
    damageReportRepository: DamageReportRepository,
    categoryRepository: CategoryRepository,
    private val reminderPreferencesRepository: ReminderPreferencesRepository,
    private val labNotificationRepository: LabNotificationRepository,
    private val securitySessionRepository: SecuritySessionRepository? = null,
    private val stockOpnameRepository: StockOpnameRepository? = null,
    private val maintenanceRepository: MaintenanceRepository? = null,
    private val workstationRepository: WorkstationRepository? = null,
    private val consumableRepository: ConsumableRepository? = null,
    private val labShiftLogRepository: LabShiftLogRepository? = null,
    private val globalAnnouncementRepository: GlobalAnnouncementRepository? = null,
    private val systemPoliciesRepository: SystemPoliciesRepository = SystemPoliciesRepository(appContext),
    private val procurementRepository: ProcurementRepository? = null,
    private val kbmExclusionRepository: KbmExclusionRepository? = null
) : ViewModel() {

    private val analyticsPeriodState = MutableStateFlow(AnalyticsPeriod.MONTH_30D)
    private val analyticsMajorFilterState = MutableStateFlow("ALL")

    init {
        viewModelScope.launch {
            reminderPreferencesRepository.pruneExpiredReadState()
        }
    }

    private val activeSessionTokenFlow = combine(
        userProfileFlow.map { profile ->
            if (profile != null && profile.isActiveApproved) profile.id else null
        }.distinctUntilChanged(),
        CloudSyncMonitor.isSigningOutFlow,
        CloudSyncMonitor.resyncEpoch
    ) { approvedUid, signingOut, epoch ->
        if (approvedUid != null && !signingOut) "$approvedUid#$epoch" else null
    }.distinctUntilChanged()

    private val labsFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(emptyList())
        } else {
            labRepository.observeLabs().safeFirestoreList("VM_Labs")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyList())

    private val majorsFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(emptyList())
        } else {
            schoolAcademicRepository.observeMajors().safeFirestoreList("VM_Majors")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyList())

    private val classesFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(emptyList())
        } else {
            schoolAcademicRepository.observeClasses().safeFirestoreList("VM_Classes")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyList())

    private val subjectsFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(emptyList())
        } else {
            schoolAcademicRepository.observeSubjects().safeFirestoreList("VM_Subjects")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyList())

    private val personnelFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(emptyList())
        } else {
            schoolPersonnelRepository.observePersonnel().safeFirestoreList("VM_Personnel")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyList())

    private val categoriesFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(emptyList())
        } else {
            categoryRepository.observeCategories().safeFirestoreList("VM_Categories")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), emptyList())

    private val appStateFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(null)
        } else {
            systemConfigRepository.observeAppState()
                .map<SystemAppState, SystemAppState?> { it }
                .safeObserve<SystemAppState?>(null, "VM_AppState")
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), null)

    private val generalInfoFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(systemConfigRepository.getCachedGeneralInfo(appContext))
        } else {
            systemConfigRepository.observeGeneralInfo(appContext)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(0),
        systemConfigRepository.getCachedGeneralInfo(appContext)
    )

    private val pushConfigFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(systemConfigRepository.getCachedPushDispatcherConfig(appContext))
        } else {
            systemConfigRepository.observePushDispatcherConfig(appContext)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(0),
        systemConfigRepository.getCachedPushDispatcherConfig(appContext)
    )

    private val operationalPolicyFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(SystemPoliciesRepository.getCachedOperationalPolicyStatic(appContext))
        } else {
            systemPoliciesRepository.observeOperationalPolicy(appContext)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(0),
        SystemPoliciesRepository.getCachedOperationalPolicyStatic(appContext)
    )

    private val numberingQrPolicyFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(appContext))
        } else {
            systemPoliciesRepository.observeNumberingQrPolicy(appContext)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(0),
        SystemPoliciesRepository.getCachedNumberingQrPolicyStatic(appContext)
    )

    private val maintenanceModeFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(SystemPoliciesRepository.getCachedMaintenanceModeStatic(appContext))
        } else {
            systemPoliciesRepository.observeMaintenanceMode(appContext)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(0),
        SystemPoliciesRepository.getCachedMaintenanceModeStatic(appContext)
    )

    private val reportSignatoryFlow = activeSessionTokenFlow.flatMapLatest { token ->
        if (token == null) {
            flowOf(SystemPoliciesRepository.getCachedReportSignatoryStatic(appContext))
        } else {
            systemPoliciesRepository.observeReportSignatory(appContext)
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(0),
        SystemPoliciesRepository.getCachedReportSignatoryStatic(appContext)
    )

    private val policiesBundleFlow = combine(
        operationalPolicyFlow,
        numberingQrPolicyFlow,
        maintenanceModeFlow,
        reportSignatoryFlow,
        CloudSyncMonitor.status
    ) { opPolicy, numPolicy, maintMode, signatory, syncStatus ->
        SystemPoliciesBundle(
            operationalPolicy = opPolicy,
            numberingQrPolicy = numPolicy,
            maintenanceMode = maintMode,
            reportSignatory = signatory,
            cloudSyncStatus = syncStatus
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), SystemPoliciesBundle())

    private val reminderPrefsFlow = reminderPreferencesRepository.observePreferences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), ReminderPreferences())

    private val scopedDataFlow: StateFlow<ScopedOperationalBundle> = combine(
        userProfileFlow,
        labsFlow,
        activeSessionTokenFlow
    ) { profile, labs, sessionToken ->
        Triple(if (sessionToken != null) profile else null, labs, MultiMajorScopePolicy.scopedLabCodesForUser(profile, labs))
    }.flatMapLatest { (profile, labs, allowedLabCodes) ->
        if (profile == null || profile.banned || !profile.isActiveApproved) {
            flowOf(ScopedOperationalBundle())
        } else {
            val historyFlow = (securitySessionRepository?.observeRecentLoginHistory(profile.id, limit = 5)
                ?: flowOf(emptyList())).safeFirestoreList("VM_LoginHistory")
            val sessionsFlow = (securitySessionRepository?.observeSessions(profile.id)
                ?: flowOf(emptyList())).safeFirestoreList("VM_Sessions")
            val opnameFlow = (stockOpnameRepository?.observeSessions(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                ?: flowOf(emptyList())).safeFirestoreList("VM_Opname")
            val maintenanceFlow = (maintenanceRepository?.observeTasks(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                ?: flowOf(emptyList())).safeFirestoreList("VM_Maintenance")
            combine(
                inventoryRepository.observeAssets(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                    .safeFirestoreList("VM_Assets"),
                bookingRepository.observeAllBookings(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                    .safeFirestoreList("VM_Bookings"),
                loanRepository.observeAllLoans(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                    .safeFirestoreList("VM_Loans"),
                damageReportRepository.observeReports(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                    .safeFirestoreList("VM_Reports"),
                opnameFlow,
                maintenanceFlow,
                labNotificationRepository.observeTeamNotifications(profile, labs)
                    .safeFirestoreList("VM_TeamNotifs"),
                historyFlow,
                sessionsFlow
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                ScopedOperationalBundle(
                    assets = values[0] as List<Asset>,
                    bookings = values[1] as List<LabBooking>,
                    loans = values[2] as List<EquipmentLoan>,
                    reports = values[3] as List<DamageReport>,
                    opnameSessions = values[4] as List<StockOpnameSession>,
                    maintenanceTasks = values[5] as List<MaintenanceTask>,
                    teamNotifications = values[6] as List<LabNotification>,
                    recentLoginHistory = values[7] as List<LoginHistoryEntry>,
                    activeSessions = values[8] as List<UserSession>
                )
            }
        }
    }.safeObserve(ScopedOperationalBundle(), "VM_ScopedBundle")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), ScopedOperationalBundle())

    private val labOpsExtraFlow: StateFlow<LabOperationsExtraBundle> = combine(
        userProfileFlow,
        labsFlow,
        activeSessionTokenFlow
    ) { profile, labs, sessionToken ->
        Triple(if (sessionToken != null) profile else null, labs, MultiMajorScopePolicy.scopedLabCodesForUser(profile, labs))
    }.flatMapLatest { (profile, labs, allowedLabCodes) ->
        if (profile == null || profile.banned || !profile.isActiveApproved) {
            flowOf(LabOperationsExtraBundle())
        } else {
            val wsFlow = (workstationRepository?.observeWorkstations(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                ?: flowOf(emptyList())).safeFirestoreList("VM_Workstations")
            val consFlow = (consumableRepository?.observeConsumables(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                ?: flowOf(emptyList())).safeFirestoreList("VM_Consumables")
            val consLogsFlow = (consumableRepository?.observeConsumableLogs(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                ?: flowOf(emptyList())).safeFirestoreList("VM_ConsumableLogs")
            val shiftFlow = (labShiftLogRepository?.observeShiftLogs(labIdFilter = "ALL", allowedLabIds = allowedLabCodes)
                ?: flowOf(emptyList())).safeFirestoreList("VM_ShiftLogs")
            val annFlow = if (profile.isPermanentCreatorWeb) {
                (globalAnnouncementRepository?.observeAllAnnouncements() ?: flowOf(emptyList()))
                    .safeFirestoreList("VM_AnnouncementsAll")
            } else {
                val allowedSet = MultiMajorScopePolicy.scopedLabsForUser(profile, labs).map { it.code }.toSet()
                (globalAnnouncementRepository?.observeActiveAnnouncements() ?: flowOf(emptyList()))
                    .map { list -> list.filter { it.isVisibleToUser(profile, allowedSet) } }
                    .safeFirestoreList("VM_AnnouncementsActive")
            }
            val procurementFlow = (procurementRepository?.observeForUser(profile, allowedLabCodes.orEmpty())
                ?: flowOf(emptyList())).safeFirestoreList("VM_Procurements")
            val allowedMajorIds = if (profile.isPermanentCreatorWeb) {
                null
            } else {
                buildSet<String> {
                    if (profile.assignedMajorId.isNotBlank()) add(profile.assignedMajorId.trim().uppercase())
                    MultiMajorScopePolicy.scopedLabsForUser(profile, labs).forEach { lab ->
                        val mId = lab.effectiveMajorId().trim().uppercase()
                        if (mId.isNotBlank() && mId != Lab.SHARED_MAJOR_ID) add(mId)
                    }
                }
            }
            val kbmExclusionsFlow = (kbmExclusionRepository?.observeExclusions(
                labIdFilter = "ALL",
                allowedLabIds = allowedLabCodes,
                allowedMajorIds = allowedMajorIds
            ) ?: flowOf(emptyList())).safeFirestoreList("VM_KbmExclusions")
            combine(wsFlow, consFlow, consLogsFlow, shiftFlow, annFlow, procurementFlow, kbmExclusionsFlow) { values ->
                @Suppress("UNCHECKED_CAST")
                LabOperationsExtraBundle(
                    workstations = values[0] as List<WorkstationUnit>,
                    consumables = values[1] as List<ConsumableItem>,
                    consumableLogs = values[2] as List<ConsumableTransaction>,
                    shiftLogs = values[3] as List<LabShiftLog>,
                    announcements = values[4] as List<GlobalAnnouncement>,
                    procurementRequests = values[5] as List<ProcurementRequest>,
                    kbmExclusions = values[6] as List<KbmExclusion>
                )
            }
        }
    }.safeObserve(LabOperationsExtraBundle(), "VM_LabOpsExtra")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), LabOperationsExtraBundle())

    private val masterMetadataFlow = combine(
        userProfileFlow,
        labsFlow,
        majorsFlow,
        classesFlow,
        subjectsFlow,
        personnelFlow,
        categoriesFlow,
        appStateFlow,
        generalInfoFlow,
        pushConfigFlow
    ) { values ->
        val profile = values[0] as UserProfile?
        @Suppress("UNCHECKED_CAST")
        val labs = values[1] as List<Lab>
        @Suppress("UNCHECKED_CAST")
        val majors = values[2] as List<SchoolMajor>
        @Suppress("UNCHECKED_CAST")
        val classes = values[3] as List<SchoolClass>
        @Suppress("UNCHECKED_CAST")
        val subjects = values[4] as List<SchoolSubject>
        @Suppress("UNCHECKED_CAST")
        val personnel = values[5] as List<SchoolPersonnel>
        @Suppress("UNCHECKED_CAST")
        val categories = values[6] as List<AssetCategory>
        val rawAppState = values[7] as SystemAppState?
        val generalInfo = values[8] as SystemGeneralInfo
        val pushConfig = values[9] as PushDispatcherConfig

        MasterMetadataBundle(
            labs = labs,
            scopedLabs = MultiMajorScopePolicy.scopedLabsForUser(profile, labs),
            majors = majors,
            classes = classes,
            subjects = subjects,
            personnel = personnel,
            categories = categories,
            appState = rawAppState ?: SystemAppState(),
            hasLoadedAppState = rawAppState != null,
            generalInfo = generalInfo,
            pushConfig = pushConfig
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), MasterMetadataBundle())

    private val operationalHoursFlow: Flow<SchoolOperationalHours> =
        appStateFlow
            .map { (it ?: SystemAppState()).operationalHours }
            .distinctUntilChanged()

    private val analyticsInputFlow: Flow<AnalyticsInputSlice> =
        scopedDataFlow
            .map { bundle ->
                AnalyticsInputSlice(
                    assets = bundle.assets,
                    bookings = bundle.bookings,
                    loans = bundle.loans
                )
            }
            .distinctUntilChanged()

    private val reminderScopedSliceFlow: Flow<ReminderScopedSlice> =
        scopedDataFlow
            .map { bundle ->
                ReminderScopedSlice(
                    loans = bundle.loans,
                    bookings = bundle.bookings,
                    maintenanceTasks = bundle.maintenanceTasks,
                    teamNotifications = bundle.teamNotifications
                )
            }
            .distinctUntilChanged()

    private val kbmExclusionsFlow: Flow<List<KbmExclusion>> =
        labOpsExtraFlow
            .map { it.kbmExclusions }
            .distinctUntilChanged()

    private val analyticsSummaryFlow: StateFlow<AnalyticsSummary> = combine(
        userProfileFlow,
        labsFlow,
        majorsFlow,
        operationalHoursFlow,
        analyticsInputFlow,
        analyticsPeriodState,
        analyticsMajorFilterState
    ) { values ->
        val profile = values[0] as UserProfile?
        @Suppress("UNCHECKED_CAST")
        val labs = values[1] as List<Lab>
        @Suppress("UNCHECKED_CAST")
        val majors = values[2] as List<SchoolMajor>
        val schoolHours = values[3] as SchoolOperationalHours
        val input = values[4] as AnalyticsInputSlice
        val period = values[5] as AnalyticsPeriod
        val majorFilter = values[6] as String

        AnalyticsCalculator.calculate(
            user = profile,
            labs = labs,
            majors = majors,
            bookings = input.bookings,
            assets = input.assets,
            loans = input.loans,
            schoolHours = schoolHours,
            period = period,
            selectedMajorId = majorFilter
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), AnalyticsSummary())

    private val reminderEvalFlow: StateFlow<ReminderEvalOutput> = combine(
        userProfileFlow,
        labsFlow,
        operationalHoursFlow,
        reminderPrefsFlow,
        reminderScopedSliceFlow,
        kbmExclusionsFlow
    ) { values ->
        val profile = values[0] as UserProfile?
        @Suppress("UNCHECKED_CAST")
        val labs = values[1] as List<Lab>
        val hours = values[2] as SchoolOperationalHours
        val remPrefs = values[3] as ReminderPreferences
        val slice = values[4] as ReminderScopedSlice
        @Suppress("UNCHECKED_CAST")
        val kbmExclusions = values[5] as List<KbmExclusion>
        val nowMs = System.currentTimeMillis()
        val uid = profile?.id.orEmpty()
        val rawSummary = LabReminderEvaluator.evaluate(
            user = profile,
            labs = labs,
            loans = slice.loans,
            bookings = slice.bookings,
            schoolHours = hours,
            preferences = remPrefs,
            maintenanceTasks = slice.maintenanceTasks,
            kbmExclusions = kbmExclusions
        )
        val filteredSummary = rawSummary.copy(
            kbmAlerts = rawSummary.kbmAlerts.filterNot { remPrefs.isLocalAlertExpiredRead("rem_${it.dedupeKey}", nowMs) },
            loanAlerts = rawSummary.loanAlerts.filterNot { remPrefs.isLocalAlertExpiredRead("rem_${it.dedupeKey}", nowMs) },
            maintenanceAlerts = rawSummary.maintenanceAlerts.filterNot { remPrefs.isLocalAlertExpiredRead("rem_${it.dedupeKey}", nowMs) }
        )
        val visibleTeam = slice.teamNotifications.filterNot { notif ->
            notif.isExpiredAfterRead(
                userId = uid,
                localReadTimestamps = remPrefs.readNotificationTimestamps,
                markAllReadBeforeMs = remPrefs.markAllReadBeforeMs,
                nowMs = nowMs
            )
        }
        val nextDelayMs = LabReminderEvaluator.nextTriggerDelayMillis(
            user = profile,
            labs = labs,
            loans = slice.loans,
            bookings = slice.bookings,
            schoolHours = hours,
            preferences = remPrefs,
            maintenanceTasks = slice.maintenanceTasks,
            kbmExclusions = kbmExclusions
        )
        val unreadTeamCount = visibleTeam.count { notif ->
            !notif.isReadForUser(
                userId = uid,
                localReadTimestamps = remPrefs.readNotificationTimestamps,
                localReadIds = remPrefs.readNotificationIds,
                markAllReadBeforeMs = remPrefs.markAllReadBeforeMs
            )
        }
        val unreadAlertCount =
            filteredSummary.kbmAlerts.count { !remPrefs.isLocalAlertRead("rem_${it.dedupeKey}") } +
                filteredSummary.loanAlerts.count { !remPrefs.isLocalAlertRead("rem_${it.dedupeKey}") } +
                filteredSummary.maintenanceAlerts.count { !remPrefs.isLocalAlertRead("rem_${it.dedupeKey}") }

        ReminderEvalOutput(
            summary = filteredSummary,
            visibleTeamNotifications = visibleTeam,
            nextDelayMs = nextDelayMs,
            unreadCount = unreadTeamCount + unreadAlertCount
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), ReminderEvalOutput())

    val uiState: StateFlow<SimlabAppUiState> = combine(
        userProfileFlow,
        masterMetadataFlow,
        policiesBundleFlow,
        reminderPrefsFlow,
        scopedDataFlow,
        labOpsExtraFlow,
        reminderEvalFlow,
        analyticsSummaryFlow,
        analyticsPeriodState,
        analyticsMajorFilterState
    ) { values ->
        val profile = values[0] as UserProfile?
        val meta = values[1] as MasterMetadataBundle
        val policies = values[2] as SystemPoliciesBundle
        val remPrefs = values[3] as ReminderPreferences
        val bundle = values[4] as ScopedOperationalBundle
        val extra = values[5] as LabOperationsExtraBundle
        val remEval = values[6] as ReminderEvalOutput
        val analytics = values[7] as AnalyticsSummary
        val period = values[8] as AnalyticsPeriod
        val majorFilter = values[9] as String

        SimlabAppUiState(
            userProfile = profile,
            allLabs = meta.labs,
            scopedLabs = meta.scopedLabs,
            majors = meta.majors,
            classes = meta.classes,
            subjects = meta.subjects,
            personnel = meta.personnel,
            categories = meta.categories,
            sharedAssets = bundle.assets,
            sharedBookings = bundle.bookings,
            sharedLoans = bundle.loans,
            sharedReports = bundle.reports,
            sharedOpnameSessions = bundle.opnameSessions,
            sharedMaintenanceTasks = bundle.maintenanceTasks,
            sharedWorkstations = extra.workstations,
            sharedConsumables = extra.consumables,
            sharedConsumableLogs = extra.consumableLogs,
            sharedShiftLogs = extra.shiftLogs,
            sharedAnnouncements = extra.announcements,
            sharedProcurementRequests = extra.procurementRequests,
            sharedKbmExclusions = extra.kbmExclusions,
            isDummyCleaned = if (meta.hasLoadedAppState) meta.appState.isDummyCleaned else true,
            operationalHours = meta.appState.operationalHours,
            generalInfo = meta.generalInfo,
            pushConfig = meta.pushConfig,
            operationalPolicy = policies.operationalPolicy,
            numberingQrPolicy = policies.numberingQrPolicy,
            maintenanceMode = policies.maintenanceMode,
            reportSignatory = policies.reportSignatory,
            cloudSyncStatus = policies.cloudSyncStatus,
            reminderPreferences = remPrefs,
            reminderSummary = remEval.summary,
            nextReminderTriggerDelayMs = remEval.nextDelayMs,
            teamNotifications = remEval.visibleTeamNotifications,
            unreadNotificationCount = remEval.unreadCount,
            recentLoginHistory = bundle.recentLoginHistory,
            activeSessions = bundle.activeSessions,
            analyticsSummary = analytics,
            analyticsPeriod = period,
            analyticsMajorFilterId = majorFilter
        )
    }.distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(0), SimlabAppUiState())

    fun setAnalyticsPeriod(period: AnalyticsPeriod) {
        analyticsPeriodState.value = period
    }

    fun setAnalyticsMajorFilter(majorId: String) {
        analyticsMajorFilterState.value = majorId
    }

    fun updateReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setRemindersEnabled(enabled) }
    }

    fun updateTeamActivityEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setTeamActivityEnabled(enabled) }
    }

    fun updateLoanReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setLoanReminderEnabled(enabled) }
    }

    fun updateKbmReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setKbmReminderEnabled(enabled) }
    }

    fun updateMaintenanceReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setMaintenanceReminderEnabled(enabled) }
    }

    fun updateDamageReportReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setDamageReportReminderEnabled(enabled) }
    }

    fun updateConsumableStockReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setConsumableStockReminderEnabled(enabled) }
    }

    fun updateKbmLeadMinutes(minutes: Int) {
        viewModelScope.launch { reminderPreferencesRepository.setKbmLeadMinutes(minutes) }
    }

    fun updateQuietHoursEnabled(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setQuietHoursEnabled(enabled) }
    }

    fun updateQuietHoursSchedule(startMinutes: Int, endMinutes: Int) {
        viewModelScope.launch { reminderPreferencesRepository.setQuietHoursSchedule(startMinutes, endMinutes) }
    }

    fun updateQuietOnWeekendsAndHolidays(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setQuietOnWeekendsAndHolidays(enabled) }
    }

    fun updateBypassQuietForSecurityAlerts(enabled: Boolean) {
        viewModelScope.launch { reminderPreferencesRepository.setBypassQuietForSecurityAlerts(enabled) }
    }

    fun updateSoundEnabled(enabled: Boolean, onUpdated: (ReminderPreferences) -> Unit = {}) {
        viewModelScope.launch {
            val updated = reminderPreferencesRepository.setSoundEnabled(enabled)
            onUpdated(updated)
        }
    }

    fun updateVibrationEnabled(enabled: Boolean, onUpdated: (ReminderPreferences) -> Unit = {}) {
        viewModelScope.launch {
            val updated = reminderPreferencesRepository.setVibrationEnabled(enabled)
            onUpdated(updated)
        }
    }

    fun updateCustomSound(uri: String, label: String, onUpdated: (ReminderPreferences) -> Unit = {}) {
        viewModelScope.launch {
            val updated = reminderPreferencesRepository.setCustomSound(uri, label)
            onUpdated(updated)
        }
    }

    fun markRemindersSent(keys: Collection<String>) {
        if (keys.isEmpty()) return
        viewModelScope.launch { reminderPreferencesRepository.markRemindersSent(keys) }
    }

    fun markNotificationDispatched(key: String) {
        if (key.isBlank()) return
        viewModelScope.launch { reminderPreferencesRepository.markNotificationDispatched(key) }
    }

    fun markNotificationsRead(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        val uid = userProfileFlow.value?.id.orEmpty()
        viewModelScope.launch {
            reminderPreferencesRepository.markNotificationsRead(ids, nowMs)
            labNotificationRepository.markNotificationsReadRemote(uid, ids, nowMs)
        }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            val nowMs = System.currentTimeMillis()
            val snapshot = uiState.value
            val uid = snapshot.userProfile?.id.orEmpty()
            val teamIds = snapshot.teamNotifications.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } }
            val idsToRead = buildList {
                addAll(teamIds)
                addAll(snapshot.reminderSummary.kbmAlerts.map { "rem_${it.dedupeKey}" })
                addAll(snapshot.reminderSummary.loanAlerts.map { "rem_${it.dedupeKey}" })
                addAll(snapshot.reminderSummary.maintenanceAlerts.map { "rem_${it.dedupeKey}" })
            }
            if (idsToRead.isNotEmpty()) {
                reminderPreferencesRepository.markNotificationsRead(idsToRead, nowMs)
            }
            reminderPreferencesRepository.markAllNotificationsRead(nowMs)
            if (teamIds.isNotEmpty()) {
                labNotificationRepository.markNotificationsReadRemote(uid, teamIds, nowMs)
            }
        }
    }
}

class SimlabAppViewModelFactory(
    private val appContext: Context,
    private val userProfileFlow: StateFlow<UserProfile?>,
    private val labRepository: LabRepository,
    private val schoolAcademicRepository: SchoolAcademicRepository,
    private val schoolPersonnelRepository: SchoolPersonnelRepository,
    private val systemConfigRepository: SystemConfigRepository,
    private val inventoryRepository: InventoryRepository,
    private val bookingRepository: BookingRepository,
    private val loanRepository: LoanRepository,
    private val damageReportRepository: DamageReportRepository,
    private val categoryRepository: CategoryRepository,
    private val reminderPreferencesRepository: ReminderPreferencesRepository,
    private val labNotificationRepository: LabNotificationRepository,
    private val securitySessionRepository: SecuritySessionRepository? = null,
    private val stockOpnameRepository: StockOpnameRepository? = null,
    private val maintenanceRepository: MaintenanceRepository? = null,
    private val workstationRepository: WorkstationRepository? = null,
    private val consumableRepository: ConsumableRepository? = null,
    private val labShiftLogRepository: LabShiftLogRepository? = null,
    private val globalAnnouncementRepository: GlobalAnnouncementRepository? = null,
    private val systemPoliciesRepository: SystemPoliciesRepository = SystemPoliciesRepository(appContext),
    private val procurementRepository: ProcurementRepository? = null,
    private val kbmExclusionRepository: KbmExclusionRepository? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SimlabAppViewModel(
            appContext = appContext.applicationContext,
            userProfileFlow = userProfileFlow,
            labRepository = labRepository,
            schoolAcademicRepository = schoolAcademicRepository,
            schoolPersonnelRepository = schoolPersonnelRepository,
            systemConfigRepository = systemConfigRepository,
            inventoryRepository = inventoryRepository,
            bookingRepository = bookingRepository,
            loanRepository = loanRepository,
            damageReportRepository = damageReportRepository,
            categoryRepository = categoryRepository,
            reminderPreferencesRepository = reminderPreferencesRepository,
            labNotificationRepository = labNotificationRepository,
            securitySessionRepository = securitySessionRepository,
            stockOpnameRepository = stockOpnameRepository,
            maintenanceRepository = maintenanceRepository,
            workstationRepository = workstationRepository,
            consumableRepository = consumableRepository,
            labShiftLogRepository = labShiftLogRepository,
            globalAnnouncementRepository = globalAnnouncementRepository,
            systemPoliciesRepository = systemPoliciesRepository,
            procurementRepository = procurementRepository,
            kbmExclusionRepository = kbmExclusionRepository
        ) as T
    }
}
