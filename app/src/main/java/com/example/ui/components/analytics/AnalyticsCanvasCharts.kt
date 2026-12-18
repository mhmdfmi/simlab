package com.example.ui.components.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.analytics.AssetConditionSummary
import com.example.domain.analytics.LabUtilizationStat
import com.example.domain.analytics.WeekdayActivityPoint
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.localizeWeekdayShortLabel
import com.example.ui.theme.localizedText
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge

@Composable
fun LabUtilizationBarChart(
    stats: List<LabUtilizationStat>,
    modifier: Modifier = Modifier
) {
    var selectedIndex by remember(stats) { mutableIntStateOf(if (stats.isNotEmpty()) 0 else -1) }
    val surfaceColor = MaterialTheme.colorScheme.surface
    val outlineColor = MaterialTheme.colorScheme.outline
    val textColor = MaterialTheme.colorScheme.onSurface
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant
    val primaryColor = MaterialTheme.colorScheme.primary

    val progress = remember(stats) { Animatable(0f) }
    LaunchedEffect(stats) {
        progress.snapTo(0f)
        progress.animateTo(1f, animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(surfaceColor)
            .border(1.dp, outlineColor.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = localizedText("Utilisasi Jam Pemakaian per Ruang Lab", "Usage Hours per Lab Room"),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = textColor
        )
        if (stats.isEmpty() || stats.all { it.totalMinutes == 0 }) {
            Text(
                text = localizedText(
                    "Belum ada aktivitas jadwal atau peminjaman lab pada periode ini.",
                    "No schedule or lab booking activity in this period."
                ),
                fontSize = 12.sp,
                color = mutedColor
            )
            return
        }

        val displayStats = remember(stats) { stats.take(8) }
        val maxHours = remember(displayStats) { displayStats.maxOf { it.totalHours }.coerceAtLeast(1f) }
        val animFactor = progress.value

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .pointerInput(displayStats) {
                    detectTapGestures { offset ->
                        val slotWidth = size.width / displayStats.size.toFloat()
                        val idx = (offset.x / slotWidth).toInt().coerceIn(0, displayStats.lastIndex)
                        selectedIndex = idx
                    }
                }
        ) {
            val gridLines = 3
            val chartBottom = size.height - 8.dp.toPx()
            val chartHeight = (chartBottom - 10.dp.toPx()).coerceAtLeast(20f)
            for (i in 0..gridLines) {
                val y = chartBottom - (chartHeight * i / gridLines.toFloat())
                drawLine(
                    color = outlineColor.copy(alpha = 0.28f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx()
                )
            }

            val slotW = size.width / displayStats.size.toFloat()
            val barW = (slotW * 0.56f).coerceIn(14.dp.toPx(), 42.dp.toPx())
            displayStats.forEachIndexed { idx, item ->
                val ratio = (item.totalHours / maxHours).coerceIn(0f, 1f)
                val targetBarH = (chartHeight * ratio).coerceAtLeast(if (item.totalMinutes > 0) 6.dp.toPx() else 0f)
                val barH = targetBarH * animFactor
                val left = idx * slotW + (slotW - barW) / 2f
                val top = chartBottom - barH
                val isSelected = idx == selectedIndex
                val brush = if (isSelected) {
                    Brush.verticalGradient(listOf(TealLight, TealDark))
                } else {
                    Brush.verticalGradient(listOf(Color(0xFF38BDF8).copy(alpha = 0.85f), Color(0xFF0E7490).copy(alpha = 0.85f)))
                }
                if (barH > 0f) {
                    drawRoundRect(
                        brush = brush,
                        topLeft = Offset(left, top),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            displayStats.forEachIndexed { idx, stat ->
                Text(
                    text = stat.labCode,
                    fontSize = 10.sp,
                    fontWeight = if (idx == selectedIndex) FontWeight.Bold else FontWeight.Normal,
                    color = if (idx == selectedIndex) primaryColor else mutedColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        val selected = displayStats.getOrNull(selectedIndex)
        if (selected != null) {
            AnimatedContent(
                targetState = selected,
                transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
                label = "selected_lab_detail"
            ) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(primaryColor.copy(alpha = 0.10f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${item.labName} (${item.labCode}) • ${item.majorCode}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = localizedText(
                                "${item.bookingCount} jadwal (${item.kbmSessionCount} KBM tetap)",
                                "${item.bookingCount} bookings (${item.kbmSessionCount} regular classes)"
                            ),
                            fontSize = 11.sp,
                            color = mutedColor
                        )
                    }
                    Text(
                        text = localizedText(
                            item.roundedHoursLabel,
                            item.roundedHoursLabel.replace(" jam", " hrs")
                        ),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = primaryColor
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AssetHealthDonutChart(
    health: AssetConditionSummary,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val slices = remember(health, lang) {
        listOf(
            Triple(SimlabStrings.pick(lang, "Baik", "Good"), health.goodUnits, Color(0xFF10B981)),
            Triple(SimlabStrings.pick(lang, "Rusak Ringan", "Minor Damage"), health.minorDamageUnits, Color(0xFFF59E0B)),
            Triple(SimlabStrings.pick(lang, "Rusak Berat", "Heavy Damage"), health.heavyDamageUnits, Color(0xFFEF4444)),
            Triple(SimlabStrings.pick(lang, "Hilang", "Lost"), health.lostUnits, Color(0xFF64748B))
        )
    }
    val total = health.totalUnits
    val sweepProgress = remember(health) { Animatable(0f) }
    LaunchedEffect(health) {
        sweepProgress.snapTo(0f)
        sweepProgress.animateTo(1f, animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = localizedText("Kondisi & Ketersediaan Aset", "Asset Condition & Availability"),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (total == 0) {
            Text(
                text = localizedText(
                    "Belum ada data unit aset pada cakupan jurusan ini.",
                    "No asset unit data available in this major scope."
                ),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            return
        }

        val factor = sweepProgress.value
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(modifier = Modifier.size(116.dp), contentAlignment = Alignment.Center) {
                Canvas(modifier = Modifier.size(116.dp)) {
                    val strokeWidth = 18.dp.toPx()
                    val inset = strokeWidth / 2f
                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                    var startAngle = -90f
                    slices.filter { it.second > 0 }.forEach { (_, count, color) ->
                        val fullSweep = (count.toFloat() / total.toFloat()) * 360f
                        val sweep = (fullSweep * factor).coerceAtLeast(if (factor > 0.05f) 2f else 0f)
                        drawArc(
                            color = color,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                        )
                        startAngle += fullSweep
                    }
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$total", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    Text(localizedText("Total Unit", "Total Units"), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                slices.forEach { (label, count, color) ->
                    val pct = if (total > 0) (count * 100 / total) else 0
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(color))
                            Text(label, fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Text(
                            text = "$count ($pct%)",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SimlabStatusBadge(
                text = localizedText("Sedang Dipinjam: ${health.borrowedUnits} unit", "Currently Borrowed: ${health.borrowedUnits} units"),
                variant = BadgeVariant.INFO
            )
            SimlabStatusBadge(
                text = localizedText("Perlu Perhatian: ${health.damagedOrLostUnits} unit", "Needs Attention: ${health.damagedOrLostUnits} units"),
                variant = if (health.damagedOrLostUnits > 0) BadgeVariant.WARNING else BadgeVariant.SUCCESS
            )
        }
    }
}

@Composable
fun WeekdayActivityTrendChart(
    points: List<WeekdayActivityPoint>,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val maxVal = remember(points) { points.maxOfOrNull { it.count }?.coerceAtLeast(1) ?: 1 }
    val accent = Color(0xFF0E7490)
    val labelAccent = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val barProgress = remember(points) { Animatable(0f) }
    LaunchedEffect(points) {
        barProgress.snapTo(0f)
        barProgress.animateTo(1f, animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing))
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = localizedText("Sebaran Aktivitas Praktikum (Senin–Sabtu)", "Practicum Activity Distribution (Mon–Sat)"),
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (points.all { it.count == 0 }) {
            Text(
                text = localizedText(
                    "Belum ada distribusi jadwal pada hari operasional.",
                    "No schedule distribution on operational days yet."
                ),
                fontSize = 12.sp,
                color = muted
            )
            return
        }

        val factor = barProgress.value
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp)
        ) {
            val slotW = size.width / points.size.coerceAtLeast(1).toFloat()
            val barW = (slotW * 0.48f).coerceIn(14.dp.toPx(), 34.dp.toPx())
            val maxH = size.height - 12.dp.toPx()
            points.forEachIndexed { idx, point ->
                val targetH = if (point.count == 0) 4.dp.toPx() else (point.count.toFloat() / maxVal.toFloat()) * maxH
                val h = if (point.count == 0) targetH else (targetH * factor).coerceAtLeast(4.dp.toPx())
                val left = idx * slotW + (slotW - barW) / 2f
                drawRoundRect(
                    color = if (point.count == 0) accent.copy(alpha = 0.2f) else accent,
                    topLeft = Offset(left, size.height - h),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                )
            }
        }

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            points.forEach { p ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${p.count}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = labelAccent)
                    Text(localizeWeekdayShortLabel(p.dayLabel, lang), fontSize = 10.sp, color = muted)
                }
            }
        }
    }
}
