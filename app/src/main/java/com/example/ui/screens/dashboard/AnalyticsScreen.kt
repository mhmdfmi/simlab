package com.example.ui.screens.dashboard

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
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.domain.analytics.AnalyticsPeriod
import com.example.domain.analytics.AnalyticsSummary
import com.example.domain.analytics.MajorComparisonStat
import com.example.ui.components.analytics.AssetHealthDonutChart
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.JurusanBadge
import com.example.ui.components.analytics.LabUtilizationBarChart
import com.example.ui.components.shared.SimlabAdaptiveCardGrid
import com.example.ui.components.shared.SimlabMiniStatItem
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.SimlabUniformStatGrid
import com.example.ui.components.analytics.WeekdayActivityTrendChart
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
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
    val lang = LocalAppLanguage.current
    val isPermanent = userProfile?.isPermanentCreatorWeb == true
    val roundedHours = ((analyticsSummary.totalUtilizationHours * 10f).roundToInt() / 10f)
    val displayMajorScope = when (analyticsSummary.activeMajorFilterCode) {
        "Semua Jurusan" -> localizedText("Semua Jurusan", "All Majors")
        "Jurusan" -> localizedText("Jurusan", "Major")
        "Semua" -> SimlabStrings.all(lang)
        else -> analyticsSummary.activeMajorFilterCode
    }

    val kpis = remember(analyticsSummary, roundedHours, lang, displayMajorScope) {
        listOf(
            SimlabMiniStatItem(
                title = SimlabStrings.pick(lang, "Total Jam Pakai Lab", "Total Lab Usage Hours"),
                value = SimlabStrings.pick(lang, "$roundedHours j", "$roundedHours h"),
                subtitle = SimlabStrings.pick(lang, "${analyticsSummary.totalBookings} jadwal", "${analyticsSummary.totalBookings} schedules"),
                accentColor = TealDark,
                icon = Icons.Default.Schedule
            ),
            SimlabMiniStatItem(
                title = SimlabStrings.pick(lang, "Peminjaman Alat Aktif", "Active Equipment Loans"),
                value = "${analyticsSummary.activeLoansCount}",
                subtitle = SimlabStrings.pick(lang, "${analyticsSummary.overdueLoansCount} terlambat", "${analyticsSummary.overdueLoansCount} overdue"),
                accentColor = if (analyticsSummary.overdueLoansCount > 0) Color(0xFFEF4444) else Color(0xFF0E7490),
                icon = Icons.Default.Handyman
            ),
            SimlabMiniStatItem(
                title = SimlabStrings.pick(lang, "Aset Kondisi Baik", "Assets in Good Condition"),
                value = "${analyticsSummary.assetHealth.goodUnits}",
                subtitle = SimlabStrings.pick(
                    lang,
                    "dari ${analyticsSummary.assetHealth.totalUnits} unit",
                    "of ${analyticsSummary.assetHealth.totalUnits} units"
                ),
                accentColor = Color(0xFF10B981),
                icon = Icons.Default.Build
            ),
            SimlabMiniStatItem(
                title = SimlabStrings.pick(lang, "Ruang Lab Terpantau", "Monitored Lab Rooms"),
                value = "${analyticsSummary.labUtilizations.size} Lab",
                subtitle = displayMajorScope,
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
                    title = localizedText("Analitik Utilisasi & Aset", "Utilization & Asset Analytics"),
                    trailingContent = {
                        JurusanBadge(majorCode = displayMajorScope)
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
                            label = period.labelFor(lang),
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
                            label = localizedText("Semua Jurusan", "All Majors"),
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
                        text = if (!isPermanent && analyticsSummary.majorComparisons.size <= 1) {
                            localizedText("Ringkasan Jurusan", "Major Summary")
                        } else {
                            localizedText("Perbandingan Jurusan", "Major Comparison")
                        },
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
                text = localizedText("Jurusan ${stat.majorCode}", "Major ${stat.majorCode}"),
                fontSize = if (isCompact) 13.5.sp else 14.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            SimlabStatusBadge(
                text = if (stat.damagedUnits > 0) {
                    localizedText("${stat.damagedUnits} rusak/hilang", "${stat.damagedUnits} damaged/lost")
                } else {
                    localizedText("Aset Sehat", "Healthy Assets")
                },
                variant = if (stat.damagedUnits > 0) BadgeVariant.WARNING else BadgeVariant.SUCCESS
            )
        }
        Text(
            text = localizedText(
                "${stat.bookingCount} peminjaman lab • ${stat.activeLoanCount} peminjaman alat aktif • ${stat.totalAssetUnits} unit aset",
                "${stat.bookingCount} lab bookings • ${stat.activeLoanCount} active equipment loans • ${stat.totalAssetUnits} asset units"
            ),
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
