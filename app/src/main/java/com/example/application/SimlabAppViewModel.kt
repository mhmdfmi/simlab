package com.example.application

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.Asset
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.LabNotification
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.SchoolSubject
import com.example.data.model.UserProfile
import com.example.data.repository.BookingRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LabNotificationRepository
import com.example.data.repository.LabRepository
import com.example.data.repository.LoanRepository
import com.example.data.repository.ReminderPreferences
import com.example.data.repository.ReminderPreferencesRepository
import com.example.data.repository.SchoolAcademicRepository
import com.example.data.repository.SchoolOperationalHours
import com.example.data.repository.SchoolPersonnelRepository
import com.example.data.repository.SystemConfigRepository
import com.example.domain.AnalyticsCalculator
import com.example.domain.AnalyticsPeriod
import com.example.domain.AnalyticsSummary
import com.example.domain.LabReminderEvaluator
import com.example.domain.MultiMajorScopePolicy
import com.example.domain.ReminderSummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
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
    val operationalHours: SchoolOperationalHours = SchoolOperationalHours(),
    val reminderPreferences: ReminderPreferences = ReminderPreferences(),
    val reminderSummary: ReminderSummary = ReminderSummary(),
    val nextReminderTriggerDelayMs: Long? = null,
    val teamNotifications: List<LabNotification> = emptyList(),
    val unreadNotificationCount: Int = 0,
    val analyticsSummary: AnalyticsSummary = AnalyticsSummary(),
    val analyticsPeriod: AnalyticsPeriod = AnalyticsPeriod.MONTH_30D,
    val analyticsMajorFilterId: String = "ALL"
)

private data class ScopedOperationalBundle(
    val assets: List<Asset> = emptyList(),
    val bookings: List<LabBooking> = emptyList(),
    val loans: List<EquipmentLoan> = emptyList(),
    val teamNotifications: List<LabNotification> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class SimlabAppViewModel(
    private val userProfileFlow: StateFlow<UserProfile?>,
    labRepository: LabRepository,
    schoolAcademicRepository: SchoolAcademicRepository,
    schoolPersonnelRepository: SchoolPersonnelRepository,
    systemConfigRepository: SystemConfigRepository,
    inventoryRepository: InventoryRepository,
    bookingRepository: BookingRepository,
    loanRepository: LoanRepository,
    private val reminderPreferencesRepository: ReminderPreferencesRepository,
    private val labNotificationRepository: LabNotificationRepository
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
    private val appStateFlow = systemConfigRepository.observeAppState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.example.data.repository.SystemAppState())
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
            combine(
                inventoryRepository.observeAssets(labIdFilter = "ALL", allowedLabIds = allowedLabCodes),
                bookingRepository.observeAllBookings(labIdFilter = "ALL", allowedLabIds = allowedLabCodes),
                loanRepository.observeAllLoans(labIdFilter = "ALL", allowedLabIds = allowedLabCodes),
                labNotificationRepository.observeTeamNotifications(profile, labs)
            ) { assets, bookings, loans, teamNotifications ->
                ScopedOperationalBundle(
                    assets = assets,
                    bookings = bookings,
                    loans = loans,
                    teamNotifications = teamNotifications
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ScopedOperationalBundle())

    val uiState: StateFlow<SimlabAppUiState> = combine(
        userProfileFlow,
        labsFlow,
        majorsFlow,
        classesFlow,
        subjectsFlow,
        personnelFlow,
        appStateFlow,
        reminderPrefsFlow,
        scopedDataFlow,
        analyticsPeriodState,
        analyticsMajorFilterState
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
        val appState = values[6] as com.example.data.repository.SystemAppState
        val remPrefs = values[7] as ReminderPreferences
        val bundle = values[8] as ScopedOperationalBundle
        val period = values[9] as AnalyticsPeriod
        val majorFilter = values[10] as String

        val scopedLabs = MultiMajorScopePolicy.scopedLabsForUser(profile, labs)
        val reminderSummary = LabReminderEvaluator.evaluate(
            user = profile,
            labs = labs,
            loans = bundle.loans,
            bookings = bundle.bookings,
            schoolHours = appState.operationalHours,
            preferences = remPrefs
        )
        val nextReminderDelayMs = LabReminderEvaluator.nextTriggerDelayMillis(
            user = profile,
            labs = labs,
            loans = bundle.loans,
            bookings = bundle.bookings,
            schoolHours = appState.operationalHours,
            preferences = remPrefs
        )
        val analyticsSummary = AnalyticsCalculator.calculate(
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

        val unreadTeamCount = bundle.teamNotifications.count { notif ->
            notif.id !in remPrefs.readNotificationIds &&
                (remPrefs.markAllReadBeforeMs <= 0L ||
                    (notif.createdAt?.toDate()?.time ?: Long.MAX_VALUE) > remPrefs.markAllReadBeforeMs)
        }
        val unreadAlertCount =
            reminderSummary.kbmAlerts.count { "rem_${it.dedupeKey}" !in remPrefs.readNotificationIds } +
                reminderSummary.loanAlerts.count { "rem_${it.dedupeKey}" !in remPrefs.readNotificationIds }

        SimlabAppUiState(
            userProfile = profile,
            allLabs = labs,
            scopedLabs = scopedLabs,
            majors = majors,
            classes = classes,
            subjects = subjects,
            personnel = personnel,
            operationalHours = appState.operationalHours,
            reminderPreferences = remPrefs,
            reminderSummary = reminderSummary,
            nextReminderTriggerDelayMs = nextReminderDelayMs,
            teamNotifications = bundle.teamNotifications,
            unreadNotificationCount = unreadTeamCount + unreadAlertCount,
            analyticsSummary = analyticsSummary,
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
    private val userProfileFlow: StateFlow<UserProfile?>,
    private val labRepository: LabRepository,
    private val schoolAcademicRepository: SchoolAcademicRepository,
    private val schoolPersonnelRepository: SchoolPersonnelRepository,
    private val systemConfigRepository: SystemConfigRepository,
    private val inventoryRepository: InventoryRepository,
    private val bookingRepository: BookingRepository,
    private val loanRepository: LoanRepository,
    private val reminderPreferencesRepository: ReminderPreferencesRepository,
    private val labNotificationRepository: LabNotificationRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SimlabAppViewModel(
            userProfileFlow = userProfileFlow,
            labRepository = labRepository,
            schoolAcademicRepository = schoolAcademicRepository,
            schoolPersonnelRepository = schoolPersonnelRepository,
            systemConfigRepository = systemConfigRepository,
            inventoryRepository = inventoryRepository,
            bookingRepository = bookingRepository,
            loanRepository = loanRepository,
            reminderPreferencesRepository = reminderPreferencesRepository,
            labNotificationRepository = labNotificationRepository
        ) as T
    }
}
