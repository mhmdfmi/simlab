package com.example.ui.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight

enum class SimlabNavDestination(
    val route: String,
    val title: String,
    val icon: ImageVector,
    val requiresCreatorWeb: Boolean = false,
    val inBottomNav: Boolean = false,
    val inDrawer: Boolean = true
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Default.Dashboard, false, true, true),
    ANALYTICS("analytics", "Analitik", Icons.Default.BarChart, false, false, true),
    INVENTORY("inventory", "Inventaris", Icons.Default.Inventory2, false, true, true),
    BOOKING("booking", "Pinjam Lab", Icons.Default.MeetingRoom, false, true, true),
    LOAN("loan", "Pinjam Alat", Icons.Default.Handyman, false, true, true),
    SCHEDULE("schedule", "Jadwal Lab", Icons.Default.CalendarToday, false, false, true),
    DOCUMENTS("documents", "Dokumen", Icons.Default.Folder, false, false, true),
    REPORTS("reports", "Laporan", Icons.Default.ReportProblem, false, true, true),
    AUDIT("audit", "Riwayat", Icons.Default.History, false, false, true),
    USERS("users", "Pengguna", Icons.Default.AdminPanelSettings, true, false, true),
    SETTINGS("settings", "Pengaturan", Icons.Default.Settings, false, false, true),
    SYSTEM_SETTINGS("system_settings", "Pengaturan Sistem", Icons.Default.AdminPanelSettings, true, false, false),
    ROOMS("rooms", "Ruangan", Icons.Default.Domain, true, false, false),
    CATEGORIES("categories", "Kategori Aset", Icons.Default.Category, true, false, false),
    DOCUMENT_MANAGEMENT("document_management", "File & Folder Dok.", Icons.Default.FolderShared, true, false, false),
    SCHOOL_PERSONNEL("school_personnel", "Guru & Staff", Icons.Default.Group, true, false, false),
    SCHOOL_CLASSES_MAJORS("school_classes_majors", "Kelas & Jurusan", Icons.Default.Class, true, false, false),
    SCHOOL_SUBJECTS("school_subjects", "Mata Pelajaran", Icons.AutoMirrored.Filled.MenuBook, true, false, false),
    NOTIFICATIONS("notifications", "Notifikasi", Icons.Default.Notifications, false, false, false),
    PROFILE("profile", "Profil", Icons.Default.AccountCircle, false, false, false)
}

@Composable
fun SimlabNavigationRail(
    currentDestination: SimlabNavDestination,
    onNavigate: (SimlabNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val railItems = SimlabNavDestination.entries.filter { it.inBottomNav || it == SimlabNavDestination.ANALYTICS }
    NavigationRail(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        railItems.forEach { destination ->
            val isSelected = destination == currentDestination
            NavigationRailItem(
                selected = isSelected,
                onClick = { onNavigate(destination) },
                icon = {
                    Icon(
                        imageVector = destination.icon,
                        contentDescription = destination.title,
                        modifier = Modifier.size(20.dp)
                    )
                },
                label = {
                    Text(
                        text = destination.title,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = TealDark,
                    selectedTextColor = TealDark,
                    indicatorColor = TealDark.copy(alpha = 0.14f)
                )
            )
        }
    }
}

@Composable
fun SimlabBottomNavBar(
    currentDestination: SimlabNavDestination,
    onNavigate: (SimlabNavDestination) -> Unit,
    modifier: Modifier = Modifier
) {
    val bottomItems = SimlabNavDestination.entries.filter { it.inBottomNav }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
            )
            .navigationBarsPadding()
            .padding(horizontal = 4.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            bottomItems.forEach { destination ->
                val isSelected = destination == currentDestination
                val activeColor = if (MaterialTheme.colorScheme.background.value == 0xFF0A1013UL) TealLight else TealDark

                Column(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onNavigate(destination) }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                        .testTag("nav_item_${destination.route}"),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSelected) activeColor.copy(alpha = 0.15f) else androidx.compose.ui.graphics.Color.Transparent)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = destination.title,
                            tint = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = destination.title,
                        color = if (isSelected) activeColor else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}
