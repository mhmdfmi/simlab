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
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
    val inBottomNav: Boolean = false
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Default.Dashboard, false, true),
    INVENTORY("inventory", "Inventaris", Icons.Default.Inventory2, false, true),
    BOOKING("booking", "Pinjam Lab", Icons.Default.MeetingRoom, false, true),
    LOAN("loan", "Pinjam Alat", Icons.Default.Handyman, false, true),
    SCHEDULE("schedule", "Jadwal Lab", Icons.Default.CalendarToday, false, false),
    DOCUMENTS("documents", "Dokumen", Icons.Default.Folder, false, false),
    REPORTS("reports", "Laporan", Icons.Default.ReportProblem, false, true),
    AUDIT("audit", "Riwayat", Icons.Default.History, false, false),
    ROOMS("rooms", "Ruangan", Icons.Default.Domain, true, false),
    USERS("users", "Pengguna", Icons.Default.AdminPanelSettings, true, false),
    PROFILE("profile", "Profil", Icons.Default.AccountCircle, false, false)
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
