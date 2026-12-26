package com.example.ui.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.domain.shared.AccessPolicy
import com.example.ui.components.shared.simlabPressScale
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.LocalReduceMotion

enum class SimlabNavDestination(
    val route: String,
    val titleId: String,
    val titleEn: String,
    val shortTitleId: String,
    val shortTitleEn: String,
    val icon: ImageVector,
    val requiresCreatorWeb: Boolean = false,
    val inBottomNav: Boolean = false,
    val inDrawer: Boolean = true
) {
    DASHBOARD("dashboard", "Dashboard", "Dashboard", "Dashboard", "Home", Icons.Default.Dashboard, false, true, true),
    ANALYTICS("analytics", "Analitik", "Analytics", "Analitik", "Analytics", Icons.Default.BarChart, false, false, true),
    INVENTORY("inventory", "Inventaris Aset", "Asset Inventory", "Aset", "Assets", Icons.Default.Inventory2, false, true, true),
    CONSUMABLES("consumables", "Bahan Habis Pakai", "Consumables", "BHP", "Supplies", Icons.Default.Inventory, false, false, true),
    BOOKING("booking", "Peminjaman Lab", "Lab Bookings", "Pinjam Lab", "Bookings", Icons.Default.MeetingRoom, false, true, true),
    LOAN("loan", "Peminjaman Alat", "Equipment Loans", "Pinjam Alat", "Loans", Icons.Default.Handyman, false, true, true),
    SCHEDULE("schedule", "Jadwal Lab", "Lab Schedule", "Jadwal Lab", "Schedule", Icons.Default.CalendarToday, false, false, true),
    SHIFT_LOGBOOK("shift_logbook", "Buku Log & Shift Lab", "Lab Shift Logbook", "Log Shift", "Shift Log", Icons.Default.EditNote, false, false, true),
    DOCUMENTS("documents", "Dokumen", "Documents", "Dokumen", "Docs", Icons.Default.Folder, false, false, true),
    REPORTS("reports", "Laporan Kerusakan", "Damage Reports", "Laporan", "Reports", Icons.Default.ReportProblem, false, true, true),
    PROCUREMENT("procurement", "Pengajuan Alat & Bahan", "Equipment & Supply Requests", "Pengajuan", "Requests", Icons.Default.ShoppingCart, false, false, true),
    STOCK_OPNAME("stock_opname", "Opname Stok", "Stock Opname", "Opname Stok", "Opname", Icons.AutoMirrored.Filled.FactCheck, false, false, true),
    MAINTENANCE("maintenance", "Perawatan", "Maintenance", "Perawatan", "Maintenance", Icons.Default.Build, false, false, true),
    AUDIT("audit", "Riwayat Aktivitas", "Activity Audit", "Riwayat", "Audit", Icons.Default.History, false, false, true),
    OFFICIAL_REPORTS("official_reports", "Cetak Laporan", "Print Reports", "Cetak", "Print", Icons.Default.Print, false, false, true),
    USERS("users", "Manajemen Pengguna", "User Management", "Pengguna", "Users", Icons.Default.AdminPanelSettings, true, false, true),
    SETTINGS("settings", "Pengaturan", "Settings", "Pengaturan", "Settings", Icons.Default.Settings, false, false, true),
    STORAGE_SYNC("storage_sync", "Penyimpanan & Sinkronisasi", "Storage & Offline Sync", "Penyimpanan", "Storage", Icons.Default.CloudSync, false, false, false),
    ABOUT_GUIDES("about_guides", "Tentang, Changelog & Panduan", "About, Changelog & Guides", "Tentang", "About", Icons.Default.Info, false, false, false),
    LEGAL_POLICIES("legal_policies", "Hak Cipta, Kebijakan & Legal", "Copyright, Policies & Legal", "Legal", "Legal", Icons.Default.Gavel, false, false, false),
    NOTIFICATION_SETTINGS("notification_settings", "Pengaturan Notifikasi", "Notification Settings", "Notifikasi", "Notifications", Icons.Default.Notifications, false, false, false),
    NOTIFICATION_SOUND("notification_sound", "Suara, Getar & Nada", "Sound, Vibration & Tone", "Suara", "Sound", Icons.AutoMirrored.Filled.VolumeUp, false, false, false),
    NOTIFICATION_REMINDERS("notification_reminders", "Jadwal & Filter Kategori", "Schedule & Category Filters", "Pengingat", "Reminders", Icons.Default.Schedule, false, false, false),
    NOTIFICATION_QUIET_HOURS("notification_quiet_hours", "Jam Tenang & Hari Libur", "Quiet Hours & Holidays", "Jam Tenang", "Quiet Hours", Icons.Default.NotificationsPaused, false, false, false),
    NOTIFICATION_DIAGNOSTICS("notification_diagnostics", "Diagnosa & Push Server", "Push Server Diagnostics", "Diagnosa", "Diagnostics", Icons.Default.CloudQueue, true, false, false),
    SECURITY_SETTINGS("security_settings", "Keamanan Akun", "Account Security", "Keamanan", "Security", Icons.Default.Security, false, false, false),
    PREFERENCES_SETTINGS("preferences_settings", "Preferensi Tampilan", "Display Preferences", "Preferensi", "Preferences", Icons.Default.Palette, false, false, false),
    SYSTEM_SETTINGS("system_settings", "Pengaturan Sistem", "System Settings", "Sistem", "System", Icons.Default.AdminPanelSettings, true, false, false),
    SYSTEM_GENERAL_INFO("system_general_info", "Informasi Umum", "General Information", "Info Umum", "General", Icons.Default.Domain, true, false, false),
    SYSTEM_OPERATIONAL_POLICY("system_operational_policy", "Kebijakan Lab & Tanpa KBM", "Lab Policy & No-KBM", "Kebijakan Lab", "Lab Policy", Icons.Default.EventBusy, true, false, false),
    SYSTEM_NUMBERING_QR("system_numbering_qr", "Format Kode & Label QR", "Asset Code & QR Preset", "Kode & QR", "Code & QR", Icons.Default.QrCode2, true, false, false),
    SYSTEM_MAINTENANCE_MODE("system_maintenance_mode", "Mode Pemeliharaan Sistem", "System Maintenance Mode", "Pemeliharaan", "Maintenance", Icons.Default.Engineering, true, false, false),
    SYSTEM_REPORT_SIGNATORY("system_report_signatory", "Identitas Kepala Lab & Stempel", "Head of Lab & PDF Stamp", "Stempel PDF", "PDF Stamp", Icons.Default.Verified, true, false, false),
    ROOMS("rooms", "Ruang Lab", "Lab Rooms", "Ruang Lab", "Lab Rooms", Icons.Default.Domain, true, false, false),
    CATEGORIES("categories", "Master Data Kategori", "Master Category Data", "Kategori", "Categories", Icons.Default.Category, true, false, false),
    DOCUMENT_MANAGEMENT("document_management", "File & Folder Dokumen", "Files & Doc Folders", "Dokumen", "Doc Admin", Icons.Default.FolderShared, true, false, false),
    SCHOOL_PERSONNEL("school_personnel", "Guru & Staf", "Teachers & Staff", "Guru & Staf", "Personnel", Icons.Default.Group, true, false, false),
    SCHOOL_CLASSES_MAJORS("school_classes_majors", "Kelas & Jurusan", "Classes & Majors", "Kelas", "Classes", Icons.Default.Class, true, false, false),
    SCHOOL_SUBJECTS("school_subjects", "Mata Pelajaran", "Subjects", "Mapel", "Subjects", Icons.AutoMirrored.Filled.MenuBook, true, false, false),
    BACKUP_RESTORE("backup_restore", "Backup & Restore Data", "Backup & Restore", "Backup", "Backup", Icons.Default.Backup, true, false, false),
    DATA_HEALTH("data_health", "Pemeriksa Data Health", "Data Health Inspector", "Data Health", "Data Health", Icons.Default.HealthAndSafety, true, false, false),
    BULK_IMPORT("bulk_import", "Import Massal CSV/XLSX", "Bulk CSV/XLSX Import", "Import", "Import", Icons.Default.UploadFile, true, false, false),
    GLOBAL_ANNOUNCEMENTS("global_announcements", "Pengumuman Global", "Global Announcements", "Pengumuman", "Broadcasts", Icons.Default.Campaign, true, false, false),
    SECURITY_AUDIT_RADAR("security_audit_radar", "Radar Keamanan & Audit", "Security & Audit Radar", "Radar Audit", "Audit Radar", Icons.Default.Shield, true, false, false),
    NOTIFICATIONS("notifications", "Notifikasi", "Notifications", "Notifikasi", "Alerts", Icons.Default.Notifications, false, false, false),
    PROFILE("profile", "Profil", "Profile", "Profil", "Profile", Icons.Default.AccountCircle, false, false, false);

    val title: String
        get() = titleId

    fun localizedTitle(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) titleEn else titleId

    fun localizedShortTitle(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) shortTitleEn else shortTitleId
}

@Composable
fun SimlabNavigationRail(
    currentDestination: SimlabNavDestination,
    onNavigate: (SimlabNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    userProfile: UserProfile? = null
) {
    val lang = LocalAppLanguage.current
    val railItems = remember(userProfile) {
        SimlabNavDestination.entries.filter {
            (it.inBottomNav || it == SimlabNavDestination.ANALYTICS) &&
                (userProfile == null || AccessPolicy.canSee(it, userProfile))
        }
    }
    val activeColor = MaterialTheme.colorScheme.primary

    NavigationRail(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        railItems.forEach { destination ->
            val isSelected = destination == currentDestination
            val labelText = destination.localizedShortTitle(lang)
            val interactionSource = remember { MutableInteractionSource() }
            NavigationRailItem(
                selected = isSelected,
                onClick = { onNavigate(destination) },
                interactionSource = interactionSource,
                modifier = Modifier.simlabPressScale(interactionSource, pressedScale = 0.92f),
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.localizedTitle(lang),
                        modifier = Modifier.size(20.dp)
                    )
                },
                label = {
                    Text(
                        text = labelText,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = activeColor,
                    selectedTextColor = activeColor,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    indicatorColor = activeColor.copy(alpha = 0.14f)
                )
            )
        }
    }
}

@Composable
fun SimlabBottomNavBar(
    currentDestination: SimlabNavDestination,
    onNavigate: (SimlabNavDestination) -> Unit,
    modifier: Modifier = Modifier,
    userProfile: UserProfile? = null
) {
    val lang = LocalAppLanguage.current
    val reduceMotion = LocalReduceMotion.current
    val bottomItems = remember(userProfile) {
        SimlabNavDestination.entries.filter {
            it.inBottomNav && (userProfile == null || AccessPolicy.canSee(it, userProfile))
        }
    }
    val activeColor = MaterialTheme.colorScheme.primary

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .navigationBarsPadding()
    ) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            bottomItems.forEach { destination ->
                val isSelected = destination == currentDestination
                val fullTitle = destination.localizedTitle(lang)
                val shortLabel = destination.localizedShortTitle(lang)
                val pillProgress by animateFloatAsState(
                    targetValue = if (isSelected) 1f else 0f,
                    animationSpec = if (reduceMotion) tween(0) else spring(stiffness = Spring.StiffnessMediumLow),
                    label = "nav_pill_progress"
                )
                val itemColor by animateColorAsState(
                    targetValue = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(durationMillis = if (reduceMotion) 0 else 150),
                    label = "nav_item_color"
                )

                val interactionSource = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .simlabPressScale(interactionSource, pressedScale = 0.92f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(
                            interactionSource = interactionSource,
                            indication = LocalIndication.current,
                            onClick = { onNavigate(destination) }
                        )
                        .padding(horizontal = 2.dp, vertical = 4.dp)
                        .testTag("nav_item_${destination.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .width(52.dp)
                            .height(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .graphicsLayer {
                                    scaleX = 0.68f + (0.32f * pillProgress)
                                    alpha = pillProgress
                                }
                                .clip(RoundedCornerShape(10.dp))
                                .background(activeColor.copy(alpha = 0.16f))
                        )
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = fullTitle,
                            tint = itemColor,
                            modifier = Modifier
                                .size(20.dp)
                                .graphicsLayer {
                                    val s = 0.96f + (0.10f * pillProgress)
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = shortLabel,
                        color = itemColor,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
