package com.example.ui.components.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizeWeekdayShortLabel
import com.example.ui.theme.localizedText

@Composable
fun DashboardOperationalKbmCard(
    operationalHours: SchoolOperationalHours,
    onClick: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val compactDaysLabel = remember(operationalHours.workDays, lang) {
        val clean = operationalHours.workDays.map { it.trim() }.filter { it.isNotBlank() }
        when {
            clean == listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu") ->
                SimlabStrings.pick(lang, "Senin–Sabtu", "Mon–Sat")
            clean == listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat") ->
                SimlabStrings.pick(lang, "Senin–Jumat", "Mon–Fri")
            clean.isEmpty() ->
                SimlabStrings.pick(lang, "Senin–Sabtu", "Mon–Sat")
            else -> clean.joinToString(", ") { localizeWeekdayShortLabel(it.take(3), lang) }
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0x140F766E))
            .border(1.dp, TealDark.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(TealDark.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.EventRepeat, contentDescription = null, tint = TealLight, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(localizedText("Jadwal KBM & Jam Operasional", "Class Schedule & Operating Hours"), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(TealDark.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.Schedule, contentDescription = null, tint = TealLight, modifier = Modifier.size(11.dp))
                        Text("${operationalHours.startTime}–${operationalHours.endTime} WIB", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = TealLight, softWrap = false, maxLines = 1)
                    }
                    Row(
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(11.dp))
                        Text(compactDaysLabel, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant, softWrap = false, maxLines = 1)
                    }
                }
            }
            Row(
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(TealDark.copy(alpha = 0.2f)).padding(horizontal = 9.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(localizedText("Kelola", "Manage"), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = TealLight)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = localizedText("Kelola Jadwal KBM", "Manage Class Schedule"), tint = TealLight, modifier = Modifier.size(14.dp))
            }
        }
    }
}
