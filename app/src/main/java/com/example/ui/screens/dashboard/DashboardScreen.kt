package com.example.ui.screens.dashboard

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.inventory.Asset
import com.example.data.model.booking.BookingStatus
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.DamageReport
import com.example.data.model.inventory.DamageReportStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.GlobalAnnouncement
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.inventory.DamageReportRepository
import com.example.data.repository.documents.DocumentRepository
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.LoanRepository
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemAppState
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.domain.shared.AccessAction
import com.example.domain.shared.AccessPolicy
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.booking.ReminderSummary
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.dashboard.ClearDummyConfirmationDialog
import com.example.ui.components.dashboard.ClearDummyPromptCard
import com.example.ui.components.dashboard.DashboardAnalyticsShortcutCard
import com.example.ui.components.dashboard.DashboardAnnouncementsSection
import com.example.ui.components.dashboard.DashboardInfrastructureMonitorSection
import com.example.ui.components.dashboard.DashboardLowStockConsumablesCard
import com.example.ui.components.dashboard.DashboardOperationalKbmCard
import com.example.ui.components.dashboard.DashboardReminderBannerCard
import com.example.ui.components.shared.SimlabEqualHeightRow
import com.example.ui.components.shared.SimlabHeroCard
import com.example.ui.components.shared.SimlabSectionHeader
import com.example.ui.components.shared.SimlabSpeedDialAction
import com.example.ui.components.shared.SimlabSpeedDialFabColumn
import com.example.ui.components.shared.SimlabSpeedDialScrim
import com.example.ui.components.shared.SimlabStatChip
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.simlabPressScale
import com.example.ui.components.shared.simlabStaggeredReveal
import com.example.ui.navigation.SimlabNavDestination
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
fun DashboardScreen(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    onLabSelected: (String) -> Unit,
    inventoryRepository: InventoryRepository,
    bookingRepository: BookingRepository,
    loanRepository: LoanRepository,
    damageReportRepository: DamageReportRepository,
    documentRepository: DocumentRepository,
    auditRepository: AuditRepository,
    systemConfigRepository: SystemConfigRepository,
    onNavigate: (SimlabNavDestination) -> Unit,
    onOpenQrScanner: () -> Unit = {},
    reminderSummary: ReminderSummary = ReminderSummary(),
    sharedAssets: List<Asset>? = null,
    sharedBookings: List<LabBooking>? = null,
    sharedLoans: List<EquipmentLoan>? = null,
    sharedReports: List<DamageReport>? = null,
    sharedIsDummyCleaned: Boolean? = null,
    sharedOperationalHours: SchoolOperationalHours? = null,
    sharedGeneralInfo: SystemGeneralInfo? = null,
    sharedConsumables: List<ConsumableItem> = emptyList(),
    sharedAnnouncements: List<GlobalAnnouncement> = emptyList(),
    sharedCloudSyncStatus: CloudSyncStatus = CloudSyncStatus(),
    sharedPushConfig: PushDispatcherConfig = PushDispatcherConfig(),
    sharedSchoolLogoBase64: String? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val hasSharedAppState = sharedIsDummyCleaned != null && sharedOperationalHours != null
    val appStateFlow = remember(hasSharedAppState, systemConfigRepository) {
        if (hasSharedAppState) emptyFlow()
        else systemConfigRepository.observeAppState().map<SystemAppState, SystemAppState?> { it }
    }
    val appState by appStateFlow.collectAsStateWithLifecycle(initialValue = null)
    val isDummyCleaned = sharedIsDummyCleaned ?: appState?.isDummyCleaned ?: true
    val operationalHours = sharedOperationalHours ?: appState?.operationalHours ?: SchoolOperationalHours()
    val cachedGeneralInfoFallback by produceState(
        initialValue = SystemGeneralInfo(),
        sharedGeneralInfo == null,
        systemConfigRepository,
        context
    ) {
        if (sharedGeneralInfo == null) {
            value = withContext(Dispatchers.IO) {
                systemConfigRepository.getCachedGeneralInfo(context)
            }
        }
    }
    val generalInfoFallbackFlow = remember(sharedGeneralInfo == null, systemConfigRepository, context) {
        if (sharedGeneralInfo != null) emptyFlow()
        else systemConfigRepository.observeGeneralInfo(context)
    }
    val observedGeneralInfo by generalInfoFallbackFlow.collectAsStateWithLifecycle(
        initialValue = SystemGeneralInfo()
    )
    val effectiveGeneralInfo = sharedGeneralInfo ?: if (observedGeneralInfo != SystemGeneralInfo()) {
        observedGeneralInfo
    } else {
        cachedGeneralInfoFallback
    }
    val cachedSchoolLogoFallback by produceState(
        initialValue = "",
        sharedSchoolLogoBase64 == null,
        systemConfigRepository,
        context
    ) {
        if (sharedSchoolLogoBase64 == null) {
            value = withContext(Dispatchers.IO) {
                systemConfigRepository.getCachedSchoolLogoBase64(context)
            }
        }
    }
    val schoolLogoFallbackFlow = remember(sharedSchoolLogoBase64 == null, systemConfigRepository, context) {
        if (sharedSchoolLogoBase64 != null) emptyFlow()
        else systemConfigRepository.observeSchoolLogoBase64(context)
    }
    val observedSchoolLogo by schoolLogoFallbackFlow.collectAsStateWithLifecycle(initialValue = "")
    val schoolLogoBase64 = sharedSchoolLogoBase64 ?: observedSchoolLogo.ifBlank { cachedSchoolLogoFallback }
    var showClearDummyDialog by remember { mutableStateOf(false) }
    var isCleaningDummy by remember { mutableStateOf(false) }
    var dismissedAnnouncementIds by remember { mutableStateOf(setOf<String>()) }
    var isQuickMenuOpen by remember { mutableStateOf(false) }

    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }
    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
    }
    val scopedLabSet = remember(scopedLabs) {
        scopedLabs.map { it.code.uppercase() }.toSet()
    }

    val assetsFallbackFlow = remember(sharedAssets == null, selectedLabId, allowedLabIds, inventoryRepository) {
        if (sharedAssets != null) emptyFlow() else inventoryRepository.observeAssets(selectedLabId, allowedLabIds)
    }
    val bookingsFallbackFlow = remember(sharedBookings == null, selectedLabId, allowedLabIds, bookingRepository) {
        if (sharedBookings != null) emptyFlow() else bookingRepository.observeActiveBookings(selectedLabId, allowedLabIds)
    }
    val loansFallbackFlow = remember(sharedLoans == null, selectedLabId, allowedLabIds, loanRepository) {
        if (sharedLoans != null) emptyFlow() else loanRepository.observeActiveLoans(selectedLabId, allowedLabIds)
    }
    val reportsFallbackFlow = remember(sharedReports == null, selectedLabId, allowedLabIds, damageReportRepository) {
        if (sharedReports != null) emptyFlow() else damageReportRepository.observeReports(selectedLabId, allowedLabIds)
    }

    val observedAssets by assetsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedBookings by bookingsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedLoans by loansFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val observedReports by reportsFallbackFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    val assets = remember(sharedAssets, observedAssets, selectedLabId, userProfile, labs) {
        val base = if (sharedAssets != null) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedAssets
            else sharedAssets.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedAssets
        MultiMajorScopePolicy.filterScopedAssets(base, userProfile, labs)
    }
    val activeBookings = remember(sharedBookings, observedBookings, selectedLabId, userProfile, labs) {
        val base = if (sharedBookings != null) {
            sharedBookings.filter { b ->
                val isActive = b.status == BookingStatus.PENDING.code || b.status == BookingStatus.APPROVED.code
                val matchesLab = selectedLabId.isBlank() || selectedLabId == "ALL" ||
                    b.labId.equals(selectedLabId, ignoreCase = true) ||
                    b.labId.equals("ALL", ignoreCase = true) ||
                    b.applyToAllLabs
                isActive && matchesLab
            }.sortedByDescending { it.startTime?.seconds ?: it.createdAt?.seconds ?: 0L }
        } else observedBookings
        MultiMajorScopePolicy.filterScopedBookings(base, userProfile, labs)
    }
    val activeLoans = remember(sharedLoans, observedLoans, selectedLabId, userProfile, labs) {
        val base = if (sharedLoans != null) {
            sharedLoans.filter { l ->
                val isActive = l.status == LoanStatus.BORROWED.code ||
                    l.status == LoanStatus.OVERDUE.code ||
                    l.status == LoanStatus.PARTIALLY_RETURNED.code
                val matchesLab = selectedLabId.isBlank() || selectedLabId == "ALL" ||
                    l.labId.equals(selectedLabId, ignoreCase = true)
                isActive && matchesLab
            }.sortedByDescending { it.loanDate?.seconds ?: 0L }
        } else observedLoans
        MultiMajorScopePolicy.filterScopedLoans(base, userProfile, labs)
    }
    val damageReports = remember(sharedReports, observedReports, selectedLabId, userProfile, labs) {
        val base = if (sharedReports != null) {
            if (selectedLabId.isBlank() || selectedLabId == "ALL") sharedReports
            else sharedReports.filter { it.labId.equals(selectedLabId, ignoreCase = true) }
        } else observedReports
        MultiMajorScopePolicy.filterScopedReports(base, userProfile, labs)
    }

    val visibleAnnouncements = remember(sharedAnnouncements, userProfile, scopedLabSet, dismissedAnnouncementIds) {
        val now = System.currentTimeMillis()
        sharedAnnouncements.filter { ann ->
            ann.id !in dismissedAnnouncementIds &&
                ann.isVisibleToUser(userProfile, scopedLabSet, now)
        }
    }

    val lowStockConsumables = remember(sharedConsumables, selectedLabId, userProfile, scopedLabSet) {
        sharedConsumables.filter { item ->
            val inScope = userProfile?.hasGlobalLabAccess == true || item.labId.uppercase() in scopedLabSet
            val matchesSelected = selectedLabId.isBlank() || selectedLabId == "ALL" || item.labId.equals(selectedLabId, ignoreCase = true)
            inScope && matchesSelected && item.isLowStock
        }
    }

    val totalAssetsCount = remember(assets) { assets.sumOf { it.totalStock } }
    val loanedItemsCount = remember(activeLoans) { activeLoans.sumOf { loan -> loan.items.sumOf { it.quantity } } }
    val pendingReports = remember(damageReports) {
        damageReports.filter {
            it.status == DamageReportStatus.PENDING.code ||
                it.status == DamageReportStatus.VERIFIED.code ||
                it.status == DamageReportStatus.IN_REPAIR.code
        }
    }
    val recentBookings = remember(activeBookings) { activeBookings.take(3) }
    val topPendingReports = remember(pendingReports) { pendingReports.take(2) }
    val totalCapacity = remember(scopedLabs) { scopedLabs.sumOf { it.capacity } }
    val canClearDummy = userProfile?.canClearDummyData == true
    val canSeeOpname = remember(userProfile) { AccessPolicy.canSee(SimlabNavDestination.STOCK_OPNAME, userProfile) }
    val canSeeMaintenance = remember(userProfile) { AccessPolicy.canSee(SimlabNavDestination.MAINTENANCE, userProfile) }
    val canSeeAnalytics = remember(userProfile) { AccessPolicy.canSee(SimlabNavDestination.ANALYTICS, userProfile) }
    val canManageAnnouncements = remember(userProfile) {
        AccessPolicy.canAct(AccessAction.MANAGE_GLOBAL_ANNOUNCEMENTS, userProfile)
    }

    val deviceModel = remember {
        val mfg = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val mdl = Build.MODEL
        if (mdl.startsWith(mfg, ignoreCase = true)) mdl else "$mfg $mdl"
    }
    val androidVersion = remember { "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" }
    val memoryInfo = remember(lang) {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val tGb = "%.1f".format(Locale.US, mi.totalMem.toDouble() / (1024 * 1024 * 1024))
            val aGb = "%.1f".format(Locale.US, mi.availMem.toDouble() / (1024 * 1024 * 1024))
            "RAM: $aGb / $tGb GB"
        }.getOrDefault(SimlabStrings.pick(lang, "RAM: Sistem Aktif", "RAM: System Active"))
    }
    val storageInfo = remember {
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            val tBytes = stat.blockSizeLong * stat.blockCountLong
            val aBytes = stat.blockSizeLong * stat.availableBlocksLong
            val tGb = "%.1f".format(Locale.US, tBytes.toDouble() / (1024 * 1024 * 1024))
            val aGb = "%.1f".format(Locale.US, aBytes.toDouble() / (1024 * 1024 * 1024))
            "Storage: $aGb / $tGb GB"
        }.getOrDefault("Storage: Internal OK")
    }

    val quickDialActions = remember(
        userProfile,
        lang,
        canSeeOpname,
        canSeeMaintenance,
        onNavigate
    ) {
        buildList {
            if (AccessPolicy.canSee(SimlabNavDestination.BOOKING, userProfile)) {
                add(
                    SimlabSpeedDialAction(
                        label = SimlabStrings.labBookings(lang),
                        icon = Icons.Default.CalendarToday,
                        accentColor = Color(0xFFF59E0B),
                        testTag = "btn_dashboard_booking",
                        onClick = { onNavigate(SimlabNavDestination.BOOKING) }
                    )
                )
            }
            if (AccessPolicy.canSee(SimlabNavDestination.LOAN, userProfile)) {
                add(
                    SimlabSpeedDialAction(
                        label = SimlabStrings.equipmentLoans(lang),
                        icon = Icons.Default.Handyman,
                        accentColor = Color(0xFF10B981),
                        testTag = "btn_dashboard_loan",
                        onClick = { onNavigate(SimlabNavDestination.LOAN) }
                    )
                )
            }
            if (AccessPolicy.canSee(SimlabNavDestination.SCHEDULE, userProfile)) {
                add(
                    SimlabSpeedDialAction(
                        label = SimlabStrings.pick(lang, "Jadwal", "Schedule"),
                        icon = Icons.Default.Schedule,
                        accentColor = Color(0xFF0284C7),
                        testTag = "btn_dashboard_schedule",
                        onClick = { onNavigate(SimlabNavDestination.SCHEDULE) }
                    )
                )
            }
            if (canSeeOpname) {
                add(
                    SimlabSpeedDialAction(
                        label = "Stock Opname",
                        icon = Icons.AutoMirrored.Filled.FactCheck,
                        accentColor = Color(0xFF7C3AED),
                        testTag = "btn_dashboard_stock_opname",
                        onClick = { onNavigate(SimlabNavDestination.STOCK_OPNAME) }
                    )
                )
            }
            if (canSeeMaintenance) {
                add(
                    SimlabSpeedDialAction(
                        label = SimlabStrings.maintenance(lang),
                        icon = Icons.Default.Build,
                        accentColor = Color(0xFFD97706),
                        testTag = "btn_dashboard_maintenance",
                        onClick = { onNavigate(SimlabNavDestination.MAINTENANCE) }
                    )
                )
            }
            if (AccessPolicy.canSee(SimlabNavDestination.CONSUMABLES, userProfile)) {
                add(
                    SimlabSpeedDialAction(
                        label = SimlabStrings.consumables(lang),
                        icon = Icons.Default.Cable,
                        accentColor = Color(0xFF0D9488),
                        testTag = "btn_dashboard_consumables",
                        onClick = { onNavigate(SimlabNavDestination.CONSUMABLES) }
                    )
                )
            }
            if (AccessPolicy.canSee(SimlabNavDestination.SHIFT_LOGBOOK, userProfile)) {
                add(
                    SimlabSpeedDialAction(
                        label = SimlabNavDestination.SHIFT_LOGBOOK.localizedShortTitle(lang),
                        icon = Icons.Default.EditNote,
                        accentColor = Color(0xFF475569),
                        testTag = "btn_dashboard_shift_log",
                        onClick = { onNavigate(SimlabNavDestination.SHIFT_LOGBOOK) }
                    )
                )
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            SimlabSpeedDialFabColumn(
                actions = quickDialActions,
                expanded = isQuickMenuOpen,
                onExpandedChange = { isQuickMenuOpen = it },
                toggleTestTag = "fab_speed_dial_dashboard",
                mainFab = {
                    val qrFabInteraction = remember { MutableInteractionSource() }
                    FloatingActionButton(
                        onClick = {
                            isQuickMenuOpen = false
                            onOpenQrScanner()
                        },
                        interactionSource = qrFabInteraction,
                        shape = CircleShape,
                        containerColor = TealDark,
                        contentColor = Color.White,
                        modifier = Modifier
                            .simlabPressScale(qrFabInteraction, pressedScale = 0.92f)
                            .testTag("btn_dashboard_scan_qr")
                    ) {
                        Icon(
                            imageVector = Icons.Default.QrCodeScanner,
                            contentDescription = SimlabStrings.scanQr(lang)
                        )
                    }
                }
            )
        }
    ) { scaffoldPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(scaffoldPadding)
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("dashboard_scroll_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
        item(key = "hero") {
            SimlabHeroCard(
                userProfile = userProfile,
                labs = labs,
                selectedLabId = selectedLabId,
                onLabSelected = onLabSelected,
                schoolLogoBase64 = schoolLogoBase64,
                schoolName = effectiveGeneralInfo.schoolName,
                appTitle = effectiveGeneralInfo.appTitle,
                modifier = Modifier.simlabStaggeredReveal(index = 0)
            )
        }

        if (visibleAnnouncements.isNotEmpty()) {
            item(key = "global_announcements") {
                DashboardAnnouncementsSection(
                    announcements = visibleAnnouncements,
                    isCreatorWeb = canManageAnnouncements,
                    onDismissAnnouncement = { id -> dismissedAnnouncementIds = dismissedAnnouncementIds + id },
                    onManageAnnouncements = { onNavigate(SimlabNavDestination.GLOBAL_ANNOUNCEMENTS) }
                )
            }
        }

        item(key = "reminder_banner") {
            AnimatedVisibility(
                visible = reminderSummary.hasAnyAlert,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                DashboardReminderBannerCard(
                    reminderSummary = reminderSummary,
                    onNavigate = onNavigate
                )
            }
        }

        if (lowStockConsumables.isNotEmpty()) {
            item(key = "low_stock_consumables") {
                DashboardLowStockConsumablesCard(
                    lowStockItems = lowStockConsumables,
                    onOpenConsumables = { onNavigate(SimlabNavDestination.CONSUMABLES) }
                )
            }
        }

        item(key = "infra_monitor") {
            Box(modifier = Modifier.simlabStaggeredReveal(index = 1)) {
                DashboardInfrastructureMonitorSection(
                    deviceModel = deviceModel,
                    androidVersion = androidVersion,
                    memoryInfo = memoryInfo,
                    storageInfo = storageInfo,
                    cloudSyncStatus = sharedCloudSyncStatus,
                    pushConfig = sharedPushConfig,
                    timeZoneTag = effectiveGeneralInfo.shortZoneTag,
                    onOpenStorageSync = { onNavigate(SimlabNavDestination.STORAGE_SYNC) }
                )
            }
        }

        item(key = "kpi_grid") {
            Column(
                modifier = Modifier.simlabStaggeredReveal(index = 2),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SimlabEqualHeightRow(horizontalSpacing = 10.dp) {
                    SimlabStatChip(
                        title = localizedText("Total Aset", "Total Assets"),
                        value = SimlabStrings.unitCount(totalAssetsCount, lang),
                        subtitle = localizedText("${assets.size} jenis aset", "${assets.size} asset types"),
                        icon = Icons.Default.Inventory2,
                        iconTint = Color(0xFF0F766E),
                        iconBgColor = Color(0x2614B8A6),
                        animatedNumericValue = totalAssetsCount,
                        valueFormatter = { count -> SimlabStrings.unitCount(count, lang) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    SimlabStatChip(
                        title = SimlabStrings.labRooms(lang),
                        value = "${scopedLabs.size} Lab",
                        subtitle = "$totalCapacity ${localizedText("kursi", "seats")}",
                        icon = Icons.Default.MeetingRoom,
                        iconTint = Color(0xFF0284C7),
                        iconBgColor = Color(0x260284C7),
                        animatedNumericValue = scopedLabs.size,
                        valueFormatter = { count -> "$count Lab" },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }

                SimlabEqualHeightRow(horizontalSpacing = 10.dp) {
                    SimlabStatChip(
                        title = SimlabStrings.labBookings(lang),
                        value = "${activeBookings.size} ${localizedText("Jadwal", "Bookings")}",
                        subtitle = if (activeBookings.isEmpty()) localizedText("Kosong", "Empty") else localizedText("Aktif", "Active"),
                        icon = Icons.Default.CalendarToday,
                        iconTint = Color(0xFFF59E0B),
                        iconBgColor = Color(0x26F59E0B),
                        animatedNumericValue = activeBookings.size,
                        valueFormatter = { count -> "$count ${SimlabStrings.pick(lang, "Jadwal", "Bookings")}" },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    SimlabStatChip(
                        title = SimlabStrings.equipmentLoans(lang),
                        value = SimlabStrings.unitCount(loanedItemsCount, lang),
                        subtitle = "${activeLoans.size} ${localizedText("peminjam", "borrowers")}",
                        icon = Icons.Default.Handyman,
                        iconTint = Color(0xFF10B981),
                        iconBgColor = Color(0x2610B981),
                        animatedNumericValue = loanedItemsCount,
                        valueFormatter = { count -> SimlabStrings.unitCount(count, lang) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }

        item(key = "quick_actions") {
            Column(
                modifier = Modifier.simlabStaggeredReveal(index = 3),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (canSeeAnalytics) {
                    DashboardAnalyticsShortcutCard(onClick = { onNavigate(SimlabNavDestination.ANALYTICS) })
                }
                DashboardOperationalKbmCard(operationalHours = operationalHours) { onNavigate(SimlabNavDestination.SCHEDULE) }
            }
        }

        if (canClearDummy && !isDummyCleaned) {
            item(key = "clear_dummy") {
                ClearDummyPromptCard(onClickClear = { showClearDummyDialog = true })
            }
        }

        item(key = "recent_bookings_header") {
            SimlabSectionHeader(
                title = SimlabStrings.labBookings(lang),
                actionLabel = localizedText("Lihat Semua", "View All"),
                onActionClick = { onNavigate(SimlabNavDestination.BOOKING) }
            )
        }

        if (recentBookings.isEmpty()) {
            item(key = "recent_bookings_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(localizedText("Belum ada peminjaman aktif", "No active lab bookings"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        } else {
            items(
                items = recentBookings,
                key = { b -> "dash_bk_${b.id.ifBlank { "${b.labId}_${b.borrowerName}_${b.dateString}" }}" }
            ) { booking ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(14.dp)
                ) {
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(booking.labName.ifBlank { booking.labId }, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            val badgeVariant = when (booking.bookingStatus) {
                                BookingStatus.APPROVED -> BadgeVariant.SUCCESS
                                BookingStatus.PENDING -> BadgeVariant.WARNING
                                BookingStatus.REJECTED -> BadgeVariant.DANGER
                                BookingStatus.COMPLETED -> BadgeVariant.INFO
                                BookingStatus.CANCELLED -> BadgeVariant.NEUTRAL
                            }
                            SimlabStatusBadge(text = booking.bookingStatus.labelFor(lang), variant = badgeVariant)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(booking.purpose.ifBlank { booking.subjectName }, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("${localizedText("Peminjam:", "Borrower:")} ${booking.borrowerName} • ${booking.borrowerClass}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                    }
                }
            }
        }

        item(key = "pending_reports_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(localizedText("Laporan Kerusakan", "Damage Reports"), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (pendingReports.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(modifier = Modifier.size(18.dp).background(MaterialTheme.colorScheme.error, CircleShape), contentAlignment = Alignment.Center) {
                            Text("${pendingReports.size}", color = MaterialTheme.colorScheme.onError, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                TextButton(
                    onClick = { onNavigate(SimlabNavDestination.REPORTS) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(localizedText("Lihat Semua", "View All"), color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (topPendingReports.isEmpty()) {
            item(key = "pending_reports_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(localizedText("Tidak ada kendala aktif", "No active issues"), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                }
            }
        } else {
            items(
                items = topPendingReports,
                key = { rep -> "dash_rep_${rep.id.ifBlank { "${rep.assetName}_${rep.reporterName}" }}" }
            ) { rep ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .animateItem()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .padding(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(36.dp).background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.ReportProblem, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rep.assetName, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                SimlabStatusBadge(text = rep.reportStatus.labelFor(lang), variant = BadgeVariant.DANGER)
                            }
                            Text(rep.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(120.dp)) }
            }

            if (quickDialActions.isNotEmpty()) {
                SimlabSpeedDialScrim(
                    visible = isQuickMenuOpen,
                    onDismiss = { isQuickMenuOpen = false }
                )
            }
        }
    }

    if (showClearDummyDialog) {
        ClearDummyConfirmationDialog(
            isCleaningDummy = isCleaningDummy,
            onDismiss = { showClearDummyDialog = false },
            onConfirm = {
                isCleaningDummy = true
                coroutineScope.launch {
                    try {
                        val invRes = inventoryRepository.clearDummyData()
                        val bRes = bookingRepository.clearDummyData()
                        val lRes = loanRepository.clearDummyData()
                        val rRes = damageReportRepository.clearDummyData()
                        val dRes = documentRepository.clearDummyData()
                        val aRes = auditRepository.clearDummySeedLogs()
                        val failed = listOf(invRes, bRes, lRes, rRes, dRes, aRes).firstOrNull { it.isFailure }
                        if (failed != null) {
                            Toast.makeText(
                                context,
                                SimlabStrings.localizeMessage(failed.exceptionOrNull()?.message, lang),
                                Toast.LENGTH_LONG
                            ).show()
                            return@launch
                        }
                        val actorId = userProfile?.id.orEmpty()
                        val actorEmail = userProfile?.email.orEmpty()
                        val cloudMark = systemConfigRepository.markDummyCleaned(actorId, actorEmail)
                        if (cloudMark.isSuccess) {
                            auditRepository.logActivity(
                                actorId = actorId,
                                actorName = userProfile?.name ?: "Creator Web",
                                actorRole = userProfile?.role ?: "creator_web",
                                action = "CLEAR_DUMMY_DATA",
                                entityType = "SYSTEM",
                                entityId = "app_state",
                                labId = "ALL",
                                details = "Membersihkan data dummy cloud (${invRes.getOrDefault(0)} inventaris, ${bRes.getOrDefault(0)} jadwal, ${lRes.getOrDefault(0)} pinjaman, ${rRes.getOrDefault(0)} laporan, ${dRes.getOrDefault(0)} berkas, ${aRes.getOrDefault(0)} log)"
                            )
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Pembersihan data demo selesai.", "Demo data cleanup complete."),
                                Toast.LENGTH_LONG
                            ).show()
                            showClearDummyDialog = false
                        } else {
                            Toast.makeText(
                                context,
                                SimlabStrings.localizeMessage(cloudMark.exceptionOrNull()?.message, lang),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    } finally {
                        isCleaningDummy = false
                    }
                }
            }
        )
    }
}
