package com.example.application

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.Asset
import com.example.data.model.AssetCategory
import com.example.data.model.DamageReport
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.LabNotification
import com.example.data.model.LoginHistoryEntry
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.SchoolSubject
import com.example.data.model.UserProfile
import com.example.data.model.UserSession
import com.example.data.repository.BookingRepository
import com.example.data.repository.CategoryRepository
import com.example.data.repository.DamageReportRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LabNotificationRepository
import com.example.data.repository.LabRepository
import com.example.data.repository.LoanRepository
import com.example.data.repository.PushDispatcherConfig
import com.example.data.repository.ReminderPreferences
import com.example.data.repository.ReminderPreferencesRepository
import com.example.data.repository.SchoolAcademicRepository
import com.example.data.repository.SchoolOperationalHours
import com.example.data.repository.SchoolPersonnelRepository
import com.example.data.repository.SecuritySessionRepository
import com.example.data.repository.SystemAppState
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.SystemGeneralInfo
import com.example.domain.AnalyticsCalculator
import com.example.domain.AnalyticsPeriod
import com.example.domain.AnalyticsSummary
import com.example.domain.LabReminderEvaluator
import com.example.domain.MultiMajorScopePolicy
import com.example.domain.ReminderSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
    val isDummyCleaned: Boolean = true,
    val operationalHours: SchoolOperationalHours = SchoolOperationalHours(),
    val generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    val pushConfig: PushDispatcherConfig = PushDispatcherConfig(),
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
    val teamNotifications: List<LabNotification> = emptyList(),
    val recentLoginHistory: List<LoginHistoryEntry> = emptyList(),
    val activeSessions: List<UserSession> = emptyList()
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
    private val securitySessionRepository: SecuritySessionRepository? = null
) : ViewModel() {

    private val analyticsPeriodState = MutableStateFlow(AnalyticsPeriod.MONTH_30D)
    private val analyticsMajorFilterState = MutableStateFlow("ALL")

    private val labsFlow = labRepository.observeLabs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val majorsFlow = schoolAcademicRepository.observeMajors()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val classesFlow = schoolAcademicRepository.observeClasses()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val subjectsFlow = schoolAcademicRepository.observeSubjects()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val personnelFlow = schoolPersonnelRepository.observePersonnel()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val categoriesFlow = categoryRepository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    private val appStateFlow = systemConfigRepository.observeAppState()
        .map<SystemAppState, SystemAppState?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val generalInfoFlow = systemConfigRepository.observeGeneralInfo(appContext)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            systemConfigRepository.getCachedGeneralInfo(appContext)
        )
    private val pushConfigFlow = systemConfigRepository.observePushDispatcherConfig(appContext)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            systemConfigRepository.getCachedPushDispatcherConfig(appContext)
        )
    private val reminderPrefsFlow = reminderPreferencesRepository.observePreferences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderPreferences())

    private val scopedDataFlow: StateFlow<ScopedOperationalBundle> = combine(
        userProfileFlow,
        labsFlow
    ) { profile, labs ->
        Triple(profile, labs, MultiMajorScopePolicy.scopedLabCodesForUser(profile, labs))
    }.flatMapLatest { (profile, labs, allowedLabCodes) ->
        if (profile == null || profile.banned) {
            flowOf(ScopedOperationalBundle())
        } else {
            val historyFlow = securitySessionRepository?.observeRecentLoginHistory(profile.id, limit = 5)
                ?: flowOf(emptyList())
            val sessionsFlow = securitySessionRepository?.observeSessions(profile.id)
                ?: flowOf(emptyList())
            combine(
                inventoryRepository.observeAssets(labIdFilter = "ALL", allowedLabIds = allowedLabCodes),
                bookingRepository.observeAllBookings(labIdFilter = "ALL", allowedLabIds = allowedLabCodes),
                loanRepository.observeAllLoans(labIdFilter = "ALL", allowedLabIds = allowedLabCodes),
                damageReportRepository.observeReports(labIdFilter = "ALL", allowedLabIds = allowedLabCodes),
                labNotificationRepository.observeTeamNotifications(profile, labs),
                historyFlow,
                sessionsFlow
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val assets = values[0] as List<Asset>
                @Suppress("UNCHECKED_CAST")
                val bookings = values[1] as List<LabBooking>
                @Suppress("UNCHECKED_CAST")
                val loans = values[2] as List<EquipmentLoan>
                @Suppress("UNCHECKED_CAST")
                val reports = values[3] as List<DamageReport>
                @Suppress("UNCHECKED_CAST")
                val teamNotifications = values[4] as List<LabNotification>
                @Suppress("UNCHECKED_CAST")
                val loginHistory = values[5] as List<LoginHistoryEntry>
                @Suppress("UNCHECKED_CAST")
                val sessions = values[6] as List<UserSession>
                ScopedOperationalBundle(
                    assets = assets,
                    bookings = bookings,
                    loans = loans,
                    reports = reports,
                    teamNotifications = teamNotifications,
                    recentLoginHistory = loginHistory,
                    activeSessions = sessions
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScopedOperationalBundle())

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
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MasterMetadataBundle())

    // Analytics calculation decoupled from ReminderPreferences and moved off Main thread
    private val analyticsSummaryFlow: StateFlow<AnalyticsSummary> = combine(
        userProfileFlow,
        labsFlow,
        majorsFlow,
        appStateFlow,
        scopedDataFlow,
        analyticsPeriodState,
        analyticsMajorFilterState
    ) { values ->
        val profile = values[0] as UserProfile?
        @Suppress("UNCHECKED_CAST")
        val labs = values[1] as List<Lab>
        @Suppress("UNCHECKED_CAST")
        val majors = values[2] as List<SchoolMajor>
        val appState = (values[3] as SystemAppState?) ?: SystemAppState()
        val bundle = values[4] as ScopedOperationalBundle
        val period = values[5] as AnalyticsPeriod
        val majorFilter = values[6] as String

        AnalyticsCalculator.calculate(
            user = profile,
            labs = labs,
            majors = majors,
            bookings = bundle.bookings,
            assets = bundle.assets,
            loans = bundle.loans,
            schoolHours = appState.operationalHours,
            period = period,
            selectedMajorId = majorFilter
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AnalyticsSummary())

    // Reminder evaluation moved off Main thread and isolated cleanly
    private val reminderEvalFlow: StateFlow<ReminderEvalOutput> = combine(
        userProfileFlow,
        labsFlow,
        appStateFlow,
        reminderPrefsFlow,
        scopedDataFlow
    ) { profile, labs, rawAppState, remPrefs, bundle ->
        val hours = (rawAppState ?: SystemAppState()).operationalHours
        val summary = LabReminderEvaluator.evaluate(
            user = profile,
            labs = labs,
            loans = bundle.loans,
            bookings = bundle.bookings,
            schoolHours = hours,
            preferences = remPrefs
        )
        val nextDelayMs = LabReminderEvaluator.nextTriggerDelayMillis(
            user = profile,
            labs = labs,
            loans = bundle.loans,
            bookings = bundle.bookings,
            schoolHours = hours,
            preferences = remPrefs
        )
        val unreadTeamCount = bundle.teamNotifications.count { notif ->
            notif.id !in remPrefs.readNotificationIds &&
                (remPrefs.markAllReadBeforeMs <= 0L ||
                    (notif.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > remPrefs.markAllReadBeforeMs)
        }
        val unreadAlertCount =
            summary.kbmAlerts.count { "rem_${it.dedupeKey}" !in remPrefs.readNotificationIds } +
                summary.loanAlerts.count { "rem_${it.dedupeKey}" !in remPrefs.readNotificationIds }

        ReminderEvalOutput(
            summary = summary,
            nextDelayMs = nextDelayMs,
            unreadCount = unreadTeamCount + unreadAlertCount
        )
    }.flowOn(Dispatchers.Default)
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderEvalOutput())

    val uiState: StateFlow<SimlabAppUiState> = combine(
        userProfileFlow,
        masterMetadataFlow,
        reminderPrefsFlow,
        scopedDataFlow,
        reminderEvalFlow,
        analyticsSummaryFlow,
        analyticsPeriodState,
        analyticsMajorFilterState
    ) { values ->
        val profile = values[0] as UserProfile?
        val meta = values[1] as MasterMetadataBundle
        val remPrefs = values[2] as ReminderPreferences
        val bundle = values[3] as ScopedOperationalBundle
        val remEval = values[4] as ReminderEvalOutput
        val analytics = values[5] as AnalyticsSummary
        val period = values[6] as AnalyticsPeriod
        val majorFilter = values[7] as String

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
            isDummyCleaned = if (meta.hasLoadedAppState) meta.appState.isDummyCleaned else true,
            operationalHours = meta.appState.operationalHours,
            generalInfo = meta.generalInfo,
            pushConfig = meta.pushConfig,
            reminderPreferences = remPrefs,
            reminderSummary = remEval.summary,
            nextReminderTriggerDelayMs = remEval.nextDelayMs,
            teamNotifications = bundle.teamNotifications,
            unreadNotificationCount = remEval.unreadCount,
            recentLoginHistory = bundle.recentLoginHistory,
            activeSessions = bundle.activeSessions,
            analyticsSummary = analytics,
            analyticsPeriod = period,
            analyticsMajorFilterId = majorFilter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SimlabAppUiState())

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

    fun updateKbmLeadMinutes(minutes: Int) {
        viewModelScope.launch { reminderPreferencesRepository.setKbmLeadMinutes(minutes) }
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
        viewModelScope.launch { reminderPreferencesRepository.markNotificationsRead(ids) }
    }

    fun markAllNotificationsRead() {
        viewModelScope.launch {
            val snapshot = uiState.value
            val idsToRead = buildList {
                addAll(snapshot.teamNotifications.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } })
                addAll(snapshot.reminderSummary.kbmAlerts.map { "rem_${it.dedupeKey}" })
                addAll(snapshot.reminderSummary.loanAlerts.map { "rem_${it.dedupeKey}" })
            }
            if (idsToRead.isNotEmpty()) {
                reminderPreferencesRepository.markNotificationsRead(idsToRead)
            }
            reminderPreferencesRepository.markAllNotificationsRead(System.currentTimeMillis())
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
    private val securitySessionRepository: SecuritySessionRepository? = null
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
            securitySessionRepository = securitySessionRepository
        ) as T
    }
}
