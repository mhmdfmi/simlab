package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.domain.AnalyticsPeriod
import com.example.domain.AnalyticsSummary
import com.example.domain.MajorComparisonStat
import com.example.ui.components.AssetHealthDonutChart
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.JurusanBadge
import com.example.ui.components.LabUtilizationBarChart
import com.example.ui.components.SimlabAdaptiveCardGrid
import com.example.ui.components.SimlabStatMiniCard
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.WeekdayActivityTrendChart
import com.example.ui.theme.TealDark
import kotlin.math.roundToInt

private data class AnalyticsKpiItem(
    val title: String,
    val value: String,
    val subtitle: String,
    val accent: Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)

@Composable
fun AnalyticsScreen(
    userProfile: UserProfile?,
    majors: List<SchoolMajor>,
    analyticsSummary: AnalyticsSummary,
    selectedPeriod: AnalyticsPeriod,
    selectedMajorId: String,
    onPeriodSelected: (AnalyticsPeriod) -> Unit,
    onMajorSelected: (String) -> Unit
) {
    val isPermanent = userProfile?.isPermanentCreatorWeb == true
    val roundedHours = ((analyticsSummary.totalUtilizationHours * 10f).roundToInt() / 10f)

    val kpis = listOf(
        AnalyticsKpiItem(
            title = "Total Jam Pakai Lab",
            value = "$roundedHours j",
            subtitle = "${analyticsSummary.totalBookings} jadwal tercatat",
            accent = TealDark,
            icon = Icons.Default.Schedule
        ),
        AnalyticsKpiItem(
            title = "Peminjaman Alat Aktif",
            value = "${analyticsSummary.activeLoansCount}",
            subtitle = "${analyticsSummary.overdueLoansCount} terlambat",
            accent = if (analyticsSummary.overdueLoansCount > 0) Color(0xFFEF4444) else Color(0xFF0E7490),
            icon = Icons.Default.Handyman
        ),
        AnalyticsKpiItem(
            title = "Unit Aset Baik",
            value = "${analyticsSummary.assetHealth.goodUnits}",
            subtitle = "dari ${analyticsSummary.assetHealth.totalUnits} total unit",
            accent = Color(0xFF10B981),
            icon = Icons.Default.Build
        ),
        AnalyticsKpiItem(
            title = "Jadwal Terpantau",
            value = "${analyticsSummary.labUtilizations.size} Lab",
            subtitle = analyticsSummary.activeMajorFilterCode,
            accent = Color(0xFF7C3AED),
            icon = Icons.Default.CalendarMonth
        )
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
            .testTag("analytics_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Analitik Utilisasi & Aset",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Pemantauan pemakaian ruang lab & kesehatan inventaris per jurusan",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                JurusanBadge(majorCode = analyticsSummary.activeMajorFilterCode)
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AnalyticsPeriod.entries.forEach { period ->
                    ConditionFilterChip(
                        label = period.label,
                        isSelected = selectedPeriod == period,
                        onClick = { onPeriodSelected(period) }
                    )
                }
            }
        }

        if (isPermanent && majors.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConditionFilterChip(
                        label = "Semua Jurusan",
                        isSelected = selectedMajorId == "ALL",
                        onClick = { onMajorSelected("ALL") }
                    )
                    majors.forEach { major ->
                        ConditionFilterChip(
                            label = major.code,
                            isSelected = selectedMajorId == major.id,
                            onClick = { onMajorSelected(major.id) }
                        )
                    }
                }
            }
        }

        item {
            SimlabAdaptiveCardGrid(
                items = kpis,
                minCardWidth = 160.dp,
                maxColumns = 4
            ) { kpi, isCompact ->
                SimlabStatMiniCard(
                    title = kpi.title,
                    value = kpi.value,
                    subtitle = kpi.subtitle,
                    icon = kpi.icon,
                    accentColor = kpi.accent,
                    isCompact = isCompact
                )
            }
        }

        item {
            LabUtilizationBarChart(stats = analyticsSummary.labUtilizations)
        }

        item {
            AssetHealthDonutChart(health = analyticsSummary.assetHealth)
        }

        item {
            WeekdayActivityTrendChart(points = analyticsSummary.weekdayTrend)
        }

        if (analyticsSummary.majorComparisons.isNotEmpty()) {
            item {
                Text(
                    text = "Ringkasan Perbandingan per Jurusan",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            item {
                SimlabAdaptiveCardGrid(
                    items = analyticsSummary.majorComparisons,
                    minCardWidth = 260.dp,
                    maxColumns = 2,
                    keySelector = { it.majorId }
                ) { item, isCompact ->
                    MajorAnalyticsComparisonCard(stat = item, isCompact = isCompact)
                }
            }
        }

        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun MajorAnalyticsComparisonCard(
    stat: MajorComparisonStat,
    isCompact: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(if (isCompact) 12.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Jurusan ${stat.majorCode}",
                fontSize = if (isCompact) 13.5.sp else 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            SimlabStatusBadge(
                text = if (stat.damagedUnits > 0) "${stat.damagedUnits} rusak/hilang" else "Aset Sehat",
                variant = if (stat.damagedUnits > 0) BadgeVariant.WARNING else BadgeVariant.SUCCESS
            )
        }
        Text(
            text = "${stat.bookingCount} jadwal lab • ${stat.activeLoanCount} pinjaman aktif • ${stat.totalAssetUnits} unit aset",
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
