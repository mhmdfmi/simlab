package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.remember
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
import com.example.ui.components.SimlabMiniStatItem
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.SimlabUniformStatGrid
import com.example.ui.components.WeekdayActivityTrendChart
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import com.example.ui.theme.TealDark
import kotlin.math.roundToInt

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

    val kpis = remember(analyticsSummary, roundedHours) {
        listOf(
            SimlabMiniStatItem(
                title = "Total Jam Pakai Lab",
                value = "$roundedHours j",
                subtitle = "${analyticsSummary.totalBookings} jadwal",
                accentColor = TealDark,
                icon = Icons.Default.Schedule
            ),
            SimlabMiniStatItem(
                title = "Pinjam Alat Aktif",
                value = "${analyticsSummary.activeLoansCount}",
                subtitle = "${analyticsSummary.overdueLoansCount} terlambat",
                accentColor = if (analyticsSummary.overdueLoansCount > 0) Color(0xFFEF4444) else Color(0xFF0E7490),
                icon = Icons.Default.Handyman
            ),
            SimlabMiniStatItem(
                title = "Aset Kondisi Baik",
                value = "${analyticsSummary.assetHealth.goodUnits}",
                subtitle = "dari ${analyticsSummary.assetHealth.totalUnits} unit",
                accentColor = Color(0xFF10B981),
                icon = Icons.Default.Build
            ),
            SimlabMiniStatItem(
                title = "Lab Terpantau",
                value = "${analyticsSummary.labUtilizations.size} Lab",
                subtitle = analyticsSummary.activeMajorFilterCode,
                accentColor = Color(0xFF7C3AED),
                icon = Icons.Default.CalendarMonth
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val isCompact = maxWidth < 380.dp
        val compColumns = computeAdaptiveColumns(maxWidth - 32.dp, minCardWidth = 260.dp, maxColumns = 2)

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("analytics_screen"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "analytics_header") {
                SimlabPageHeader(
                    title = "Analitik Utilisasi & Aset",
                    trailingContent = {
                        JurusanBadge(majorCode = analyticsSummary.activeMajorFilterCode)
                    }
                )
            }

            item(key = "period_filters") {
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
                item(key = "major_filters") {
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

            item(key = "kpi_grid") {
                SimlabUniformStatGrid(stats = kpis)
            }

            item(key = "bar_chart") {
                LabUtilizationBarChart(stats = analyticsSummary.labUtilizations)
            }

            item(key = "donut_chart") {
                AssetHealthDonutChart(health = analyticsSummary.assetHealth)
            }

            item(key = "weekday_trend") {
                WeekdayActivityTrendChart(points = analyticsSummary.weekdayTrend)
            }

            if (analyticsSummary.majorComparisons.isNotEmpty()) {
                item(key = "major_comp_header") {
                    Text(
                        text = "Perbandingan Jurusan",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                simlabAdaptiveGridRows(
                    items = analyticsSummary.majorComparisons,
                    columns = compColumns,
                    isCompact = isCompact,
                    keyPrefix = "major_comp",
                    keySelector = { it.majorId }
                ) { item, compact ->
                    MajorAnalyticsComparisonCard(stat = item, isCompact = compact)
                }
            }

            item(key = "analytics_footer_space") { Spacer(modifier = Modifier.height(16.dp)) }
        }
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
