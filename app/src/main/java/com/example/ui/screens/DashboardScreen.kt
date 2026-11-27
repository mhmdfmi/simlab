package com.example.ui.screens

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.Asset
import com.example.data.model.BookingStatus
import com.example.data.model.DamageReport
import com.example.data.model.DamageReportStatus
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.DamageReportRepository
import com.example.data.repository.DocumentRepository
import com.example.data.repository.InventoryRepository
import com.example.data.repository.LoanRepository
import com.example.data.repository.SchoolOperationalHours
import com.example.data.repository.SystemAppState
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.SystemGeneralInfo
import com.example.domain.MultiMajorScopePolicy
import com.example.domain.ReminderSummary
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ClearDummyConfirmationDialog
import com.example.ui.components.ClearDummyPromptCard
import com.example.ui.components.DashboardAnalyticsShortcutCard
import com.example.ui.components.DashboardInfrastructureMonitorSection
import com.example.ui.components.DashboardOperationalKbmCard
import com.example.ui.components.DashboardReminderBannerCard
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabHeroCard
import com.example.ui.components.SimlabSectionHeader
import com.example.ui.components.SimlabStatChip
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.navigation.SimlabNavDestination
import com.example.ui.theme.TealDark
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
    reminderSummary: ReminderSummary = ReminderSummary(),
    sharedAssets: List<Asset>? = null,
    sharedBookings: List<LabBooking>? = null,
    sharedLoans: List<EquipmentLoan>? = null,
    sharedReports: List<DamageReport>? = null,
    sharedIsDummyCleaned: Boolean? = null,
    sharedOperationalHours: SchoolOperationalHours? = null,
    sharedGeneralInfo: SystemGeneralInfo? = null
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val hasSharedAppState = sharedIsDummyCleaned != null && sharedOperationalHours != null
    val appStateFlow = remember(hasSharedAppState, systemConfigRepository) {
        if (hasSharedAppState) emptyFlow()
        else systemConfigRepository.observeAppState().map<SystemAppState, SystemAppState?> { it }
    }
    val appState by appStateFlow.collectAsStateWithLifecycle(initialValue = null)
    val isDummyCleaned = sharedIsDummyCleaned ?: appState?.isDummyCleaned ?: true
    val operationalHours = sharedOperationalHours ?: appState?.operationalHours ?: SchoolOperationalHours()
    val generalInfoFallbackFlow = remember(sharedGeneralInfo == null, systemConfigRepository) {
        if (sharedGeneralInfo != null) emptyFlow()
        else systemConfigRepository.observeGeneralInfo(context)
    }
    val observedGeneralInfo by generalInfoFallbackFlow.collectAsStateWithLifecycle(
        initialValue = systemConfigRepository.getCachedGeneralInfo(context)
    )
    val effectiveGeneralInfo = sharedGeneralInfo ?: observedGeneralInfo
    val cachedSchoolLogo = remember { systemConfigRepository.getCachedSchoolLogoBase64(context) }
    val schoolLogoBase64 by systemConfigRepository.observeSchoolLogoBase64(context)
        .collectAsStateWithLifecycle(initialValue = cachedSchoolLogo)
    var showClearDummyDialog by remember { mutableStateOf(false) }
    var isCleaningDummy by remember { mutableStateOf(false) }

    val allowedLabIds = remember(userProfile, labs) {
        MultiMajorScopePolicy.scopedLabCodesForUser(userProfile, labs)
    }
    val scopedLabs = remember(labs, userProfile) {
        MultiMajorScopePolicy.scopedLabsForUser(userProfile, labs)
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
                val isActive = l.status == com.example.data.model.LoanStatus.BORROWED.code ||
                    l.status == com.example.data.model.LoanStatus.OVERDUE.code ||
                    l.status == com.example.data.model.LoanStatus.PARTIALLY_RETURNED.code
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
    val isServerAdmin = userProfile?.isProgramAdmin == true
    val canClearDummy = userProfile?.canClearDummyData == true

    val deviceModel = remember {
        val mfg = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val mdl = Build.MODEL
        if (mdl.startsWith(mfg, ignoreCase = true)) mdl else "$mfg $mdl"
    }
    val androidVersion = remember { "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})" }
    val memoryInfo = remember {
        runCatching {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val mi = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(mi)
            val tGb = "%.1f".format(Locale.US, mi.totalMem.toDouble() / (1024 * 1024 * 1024))
            val aGb = "%.1f".format(Locale.US, mi.availMem.toDouble() / (1024 * 1024 * 1024))
            "RAM: $aGb / $tGb GB"
        }.getOrDefault("RAM: Sistem Aktif")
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

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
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
                appTitle = effectiveGeneralInfo.appTitle
            )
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

        if (isServerAdmin) {
            item(key = "infra_monitor") {
                DashboardInfrastructureMonitorSection(
                    deviceModel = deviceModel,
                    androidVersion = androidVersion,
                    memoryInfo = memoryInfo,
                    storageInfo = storageInfo
                )
            }
        }

        item(key = "kpi_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SimlabEqualHeightRow(horizontalSpacing = 10.dp) {
                    SimlabStatChip(
                        title = "Total Aset",
                        value = "$totalAssetsCount Unit",
                        subtitle = "${assets.size} jenis",
                        icon = Icons.Default.Inventory2,
                        iconTint = Color(0xFF0F766E),
                        iconBgColor = Color(0x2614B8A6),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    SimlabStatChip(
                        title = "Ruang Lab",
                        value = "${scopedLabs.size} Lab",
                        subtitle = "$totalCapacity kursi",
                        icon = Icons.Default.MeetingRoom,
                        iconTint = Color(0xFF0284C7),
                        iconBgColor = Color(0x260284C7),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }

                SimlabEqualHeightRow(horizontalSpacing = 10.dp) {
                    SimlabStatChip(
                        title = "Pinjam Lab",
                        value = "${activeBookings.size} Jadwal",
                        subtitle = if (activeBookings.isEmpty()) "Kosong" else "Aktif",
                        icon = Icons.Default.CalendarToday,
                        iconTint = Color(0xFFF59E0B),
                        iconBgColor = Color(0x26F59E0B),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    SimlabStatChip(
                        title = "Alat Dipinjam",
                        value = "$loanedItemsCount Item",
                        subtitle = "${activeLoans.size} peminjam",
                        icon = Icons.Default.Handyman,
                        iconTint = Color(0xFF10B981),
                        iconBgColor = Color(0x2610B981),
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
        }

        item(key = "quick_actions") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Aksi Cepat", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onNavigate(SimlabNavDestination.BOOKING) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pinjam Lab", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onNavigate(SimlabNavDestination.LOAN) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Pinjam Alat", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = { onNavigate(SimlabNavDestination.SCHEDULE) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Jadwal", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                DashboardAnalyticsShortcutCard(onClick = { onNavigate(SimlabNavDestination.ANALYTICS) })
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
                title = "Peminjaman Ruangan",
                actionLabel = "Lihat Semua",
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
                    Text("Belum ada peminjaman aktif", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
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
                            SimlabStatusBadge(text = booking.bookingStatus.displayName, variant = badgeVariant)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(booking.purpose.ifBlank { booking.subjectName }, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text("Peminjam: ${booking.borrowerName} • ${booking.borrowerClass}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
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
                    Text("Laporan Kerusakan", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (pendingReports.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(modifier = Modifier.size(18.dp).background(Color(0xFFEF4444), CircleShape), contentAlignment = Alignment.Center) {
                            Text("${pendingReports.size}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                TextButton(
                    onClick = { onNavigate(SimlabNavDestination.REPORTS) },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Lihat Semua", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                    Text("Tidak ada kendala aktif", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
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
                        Box(modifier = Modifier.size(36.dp).background(Color(0x20EF4444), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.ReportProblem, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rep.assetName, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                SimlabStatusBadge(text = rep.reportStatus.displayName, variant = BadgeVariant.DANGER)
                            }
                            Text(rep.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(12.dp)) }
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
                            Toast.makeText(context, "Pembersihan gagal: ${failed.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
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
                            Toast.makeText(context, "Pembersihan data demo selesai.", Toast.LENGTH_LONG).show()
                            showClearDummyDialog = false
                        } else {
                            Toast.makeText(context, "Gagal menyimpan status: ${cloudMark.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                        }
                    } finally {
                        isCleaningDummy = false
                    }
                }
            }
        )
    }
}
