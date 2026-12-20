package com.example.ui.components.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.governance.LabHoliday
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.CachedHolidayDocument
import com.example.domain.shared.CalendarDayOperationalMode
import com.example.domain.shared.CalendarOverrideEntry
import com.example.domain.shared.CalendarSyncConfig
import com.example.domain.shared.SchoolCalendarResolver
import com.example.domain.shared.SchoolCalendarYearBounds
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.localizedText
import java.util.Calendar

private enum class CalendarListFilter(val labelId: String, val labelEn: String) {
    ALL("Semua", "All"),
    HOLIDAY("Libur", "Holiday"),
    OPEN("Tetap Masuk", "Open"),
    MUHAMMADIYAH("Muhammadiyah", "Muhammadiyah"),
    OVERRIDDEN("Manual", "Manual")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SchoolCalendarSyncCard(
    basePolicy: SystemOperationalPolicy,
    syncConfig: CalendarSyncConfig,
    overrides: List<CalendarOverrideEntry>,
    legacyHolidays: List<LabHoliday>,
    onSyncConfigChange: (CalendarSyncConfig) -> Unit,
    onOverridesChange: (List<CalendarOverrideEntry>) -> Unit,
    onLegacyHolidaysChange: (List<LabHoliday>) -> Unit,
    holidayCacheByYear: Map<Int, CachedHolidayDocument> = emptyMap(),
    isSyncingApi: Boolean = false,
    apiSyncMessage: String = "",
    canForceRefreshApi: Boolean = false,
    onRefreshApiClick: ((Int) -> Unit)? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val currentYear = remember { SchoolCalendarYearBounds.currentYearWib() }
    val allowedYears = remember(currentYear) { SchoolCalendarYearBounds.allowedYears(currentYear) }
    var selectedYear by remember(currentYear) { mutableIntStateOf(currentYear) }
    var activeFilter by remember { mutableStateOf(CalendarListFilter.ALL) }
    var showAllItems by remember { mutableStateOf(false) }

    var customDateIso by remember { mutableStateOf("") }
    var customLabel by remember { mutableStateOf("") }
    var customMode by remember { mutableStateOf(CalendarDayOperationalMode.OPEN_WITH_NOTICE) }
    var showDatePicker by remember { mutableStateOf(false) }

    val activeYearCache = holidayCacheByYear[selectedYear]
    val isCacheStale = remember(activeYearCache) {
        activeYearCache == null || SchoolCalendarYearBounds.isCacheOlderThanDays(activeYearCache.updatedAt, 7L)
    }

    val previewPolicy = remember(basePolicy, syncConfig, overrides, legacyHolidays) {
        basePolicy.copy(
            calendarSyncConfig = syncConfig,
            specialDayOverrides = overrides,
            holidays = legacyHolidays
        )
    }
    val resolvedDays = remember(selectedYear, previewPolicy, holidayCacheByYear) {
        SchoolCalendarResolver.allResolvedDaysForYear(
            year = selectedYear,
            policy = previewPolicy,
            apiHolidayCache = holidayCacheByYear
        )
    }
    val filteredDays = remember(resolvedDays, activeFilter) {
        when (activeFilter) {
            CalendarListFilter.ALL -> resolvedDays
            CalendarListFilter.HOLIDAY -> resolvedDays.filter { it.mode == CalendarDayOperationalMode.FULL_HOLIDAY }
            CalendarListFilter.OPEN -> resolvedDays.filter {
                it.mode == CalendarDayOperationalMode.OPEN_WITH_NOTICE || it.mode == CalendarDayOperationalMode.NO_KBM_OPEN
            }
            CalendarListFilter.MUHAMMADIYAH -> resolvedDays.filter { it.hasMuhammadiyahEvent }
            CalendarListFilter.OVERRIDDEN -> resolvedDays.filter { it.isOverridden }
        }
    }

    val fullHolidayCount = remember(resolvedDays) {
        resolvedDays.count { it.mode == CalendarDayOperationalMode.FULL_HOLIDAY }
    }

    fun upsertOverride(dateIso: String, mode: CalendarDayOperationalMode, label: String = "") {
        val existing = overrides.firstOrNull { it.dateIso == dateIso }
        val updated = CalendarOverrideEntry(
            dateIso = dateIso,
            mode = mode,
            customLabel = label.ifBlank { existing?.customLabel.orEmpty() }.take(80),
            hidden = false
        )
        onOverridesChange(
            (overrides.filterNot { it.dateIso == dateIso } + updated)
                .sortedBy { it.dateIso }
                .take(120)
        )
    }

    fun clearOverride(dateIso: String) {
        onOverridesChange(overrides.filterNot { it.dateIso == dateIso })
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = localizedText("Sinkronisasi Kalender Indonesia & Muhammadiyah", "Indonesia & Muhammadiyah Calendar Sync"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Tersinkron ke Jadwal, Booking, Pinjam Alat, Pengingat KBM & Jam Tenang",
                        "Synced to Schedule, Bookings, Loans, KBM Reminders & Quiet Hours"
                    ),
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SimlabStatusBadge(
                text = localizedText("$fullHolidayCount Libur", "$fullHolidayCount Hol"),
                variant = BadgeVariant.INFO
            )
        }

        // Status cache Firestore & sinkronisasi API server-side
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (activeYearCache != null) {
                            localizedText(
                                "Cache $selectedYear: ${activeYearCache.providerDisplayLabel}",
                                "Cache $selectedYear: ${activeYearCache.providerDisplayLabel}"
                            )
                        } else {
                            localizedText(
                                "Cache $selectedYear: Katalog Bawaan",
                                "Cache $selectedYear: Built-in Catalog"
                            )
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when {
                            activeYearCache != null && activeYearCache.updatedAt.isNotBlank() ->
                                localizedText(
                                    "Pembaruan: ${activeYearCache.updatedAt.take(10)} • Fokus $currentYear–${currentYear + 1}",
                                    "Updated: ${activeYearCache.updatedAt.take(10)} • Locked to $currentYear–${currentYear + 1}"
                                )
                            else -> localizedText(
                                "Hemat kuota Spark (1 dok/tahun) • Tahun lalu dikunci",
                                "Spark-optimized (1 doc/year) • Past years locked"
                            )
                        },
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SimlabStatusBadge(
                    text = when {
                        activeYearCache == null -> localizedText("Lokal", "Local")
                        activeYearCache.cacheStatus == "stale_fallback" -> localizedText("Cache Lama", "Stale")
                        isCacheStale -> localizedText("Perlu Segar", "Needs Sync")
                        else -> localizedText("Tersinkron", "Synced")
                    },
                    variant = when {
                        activeYearCache == null || isCacheStale || activeYearCache.cacheStatus == "stale_fallback" -> BadgeVariant.WARNING
                        else -> BadgeVariant.SUCCESS
                    }
                )
            }
            if (apiSyncMessage.isNotBlank()) {
                Text(
                    text = apiSyncMessage,
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (canForceRefreshApi && onRefreshApiClick != null) {
                OutlinedButton(
                    onClick = { onRefreshApiClick(selectedYear) },
                    enabled = !isSyncingApi,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_sync_holiday_api")
                ) {
                    if (isSyncingApi) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isSyncingApi) {
                            localizedText("Menyinkronkan $selectedYear...", "Syncing $selectedYear...")
                        } else {
                            localizedText("Sinkronkan API SKB $selectedYear", "Sync SKB API $selectedYear")
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Sync preset toggles
        SyncToggleRow(
            title = localizedText("Libur Nasional Indonesia (SKB 3 Menteri)", "Indonesian National Holidays (SKB)"),
            checked = syncConfig.syncNationalHolidays,
            testTag = "switch_cal_sync_national",
            onCheckedChange = { onSyncConfigChange(syncConfig.copy(syncNationalHolidays = it)) }
        )
        SyncToggleRow(
            title = localizedText("Peringatan Nasional (Default: Tetap Masuk)", "National Observances (Default: Open)"),
            checked = syncConfig.syncObservances,
            testTag = "switch_cal_sync_observances",
            onCheckedChange = { onSyncConfigChange(syncConfig.copy(syncObservances = it)) }
        )
        SyncToggleRow(
            title = localizedText("Kalender Muhammadiyah & Hari Besar Islam (KHGT)", "Muhammadiyah & Islamic Calendar (KHGT)"),
            checked = syncConfig.syncMuhammadiyahCalendar,
            testTag = "switch_cal_sync_muhammadiyah",
            onCheckedChange = { onSyncConfigChange(syncConfig.copy(syncMuhammadiyahCalendar = it)) }
        )
        SyncToggleRow(
            title = localizedText("Cuti Bersama (SKB 3 Menteri)", "Joint Leave Dates (SKB)"),
            checked = syncConfig.syncJointLeave,
            testTag = "switch_cal_sync_joint_leave",
            onCheckedChange = { onSyncConfigChange(syncConfig.copy(syncJointLeave = it)) }
        )

        if (syncConfig.syncJointLeave) {
            Text(
                text = localizedText("Perilaku default Cuti Bersama:", "Default Joint Leave mode:"),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                CalendarDayOperationalMode.selectableOverrideModes.forEach { mode ->
                    FilterChip(
                        selected = syncConfig.sanitizedDefaultJointLeaveMode == mode,
                        onClick = { onSyncConfigChange(syncConfig.copy(defaultJointLeaveMode = mode)) },
                        label = { Text(mode.shortLabel(lang), fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = primary, selectedLabelColor = onPrimary),
                        modifier = Modifier.testTag("chip_joint_leave_default_${mode.code.lowercase()}")
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        // Add / adjust custom date override
        Text(
            text = localizedText("Tambah / Koreksi Tanggal Khusus Sekolah", "Add / Adjust Custom School Date"),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = customDateIso,
                onValueChange = { customDateIso = it.take(10) },
                label = { Text("YYYY-MM-DD", fontSize = 11.5.sp) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("input_cal_override_date")
            )
            OutlinedButton(
                onClick = { showDatePicker = true },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 52.dp).testTag("btn_pick_cal_override_date")
            ) {
                Icon(Icons.Default.CalendarMonth, contentDescription = localizedText("Pilih Tanggal", "Pick Date"), modifier = Modifier.size(18.dp))
            }
        }
        OutlinedTextField(
            value = customLabel,
            onValueChange = { customLabel = it.take(80) },
            label = { Text(localizedText("Keterangan (opsional untuk override)", "Label (optional for override)"), fontSize = 11.5.sp) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_cal_override_label")
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            CalendarDayOperationalMode.selectableOverrideModes.forEach { mode ->
                FilterChip(
                    selected = customMode == mode,
                    onClick = { customMode = mode },
                    label = { Text(mode.shortLabel(lang), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = primary, selectedLabelColor = onPrimary),
                    modifier = Modifier.testTag("chip_cal_override_mode_${mode.code.lowercase()}")
                )
            }
        }
        Button(
            onClick = {
                val cleanDate = customDateIso.trim()
                if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(cleanDate)) {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(lang, "Isi tanggal dengan format YYYY-MM-DD.", "Enter date in YYYY-MM-DD format."),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@Button
                }
                if (!SchoolCalendarYearBounds.isDateIsoAllowed(cleanDate, currentYear)) {
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Tahun sebelum $currentYear dikunci. Pilih tanggal di tahun $currentYear atau ${currentYear + 1}.",
                            "Years before $currentYear are locked. Pick a date in $currentYear or ${currentYear + 1}."
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@Button
                }
                upsertOverride(cleanDate, customMode, customLabel.trim())
                if (customMode == CalendarDayOperationalMode.FULL_HOLIDAY && customLabel.isNotBlank()) {
                    onLegacyHolidaysChange(
                        (legacyHolidays.filterNot { it.dateIso == cleanDate } + LabHoliday(cleanDate, customLabel.trim()))
                            .sortedBy { it.dateIso }
                            .take(60)
                    )
                }
                selectedYear = (cleanDate.substring(0, 4).toIntOrNull() ?: selectedYear)
                    .coerceIn(currentYear, currentYear + 1)
                customDateIso = ""
                customLabel = ""
            },
            colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_add_cal_override")
        ) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(localizedText("Terapkan Pengaturan Tanggal", "Apply Date Setting"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

        // Year switcher & filters (locked to currentYear & currentYear + 1)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (selectedYear > allowedYears.first()) selectedYear -= 1 },
                enabled = selectedYear > allowedYears.first(),
                modifier = Modifier.size(48.dp).testTag("btn_cal_prev_year")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = localizedText("Tahun Sebelumnya", "Previous Year")
                )
            }
            Text(
                text = localizedText("Daftar Hari Spesial $selectedYear (${filteredDays.size})", "Special Days $selectedYear (${filteredDays.size})"),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(
                onClick = { if (selectedYear < allowedYears.last()) selectedYear += 1 },
                enabled = selectedYear < allowedYears.last(),
                modifier = Modifier.size(48.dp).testTag("btn_cal_next_year")
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = localizedText("Tahun Berikutnya", "Next Year")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CalendarListFilter.entries.forEach { f ->
                FilterChip(
                    selected = activeFilter == f,
                    onClick = { activeFilter = f; showAllItems = false },
                    label = { Text(SimlabStrings.pick(lang, f.labelId, f.labelEn), fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = primary, selectedLabelColor = onPrimary),
                    modifier = Modifier.testTag("chip_cal_filter_${f.name.lowercase()}")
                )
            }
        }

        val visibleDays = if (showAllItems) filteredDays else filteredDays.take(12)
        if (visibleDays.isEmpty()) {
            Text(
                text = localizedText("Tidak ada tanggal pada filter ini.", "No dates match this filter."),
                fontSize = 11.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            visibleDays.forEachIndexed { idx, day ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                val modeColor = when (day.mode) {
                    CalendarDayOperationalMode.FULL_HOLIDAY -> Color(0xFFDC2626)
                    CalendarDayOperationalMode.NO_KBM_OPEN -> StatusAmberText
                    CalendarDayOperationalMode.OPEN_WITH_NOTICE -> if (day.hasMuhammadiyahEvent) Color(0xFF059669) else Color(0xFF0284C7)
                    CalendarDayOperationalMode.NORMAL -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                val sourceLabel = if (day.isOverridden) {
                    localizedText("Diatur Manual", "Manual Override")
                } else {
                    day.primaryEvent?.source?.label(lang).orEmpty()
                }
                val subLine = buildList {
                    add(day.isoDate)
                    if (day.hijriLabel.isNotBlank()) add(day.hijriLabel)
                    if (sourceLabel.isNotBlank()) add(sourceLabel)
                }.joinToString(" • ")

                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = day.primaryTitle(lang).ifBlank { day.isoDate },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = modeColor
                            )
                            Text(
                                text = subLine,
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (day.isOverridden) {
                            IconButton(
                                onClick = { clearOverride(day.isoDate) },
                                modifier = Modifier.size(48.dp).testTag("btn_reset_cal_override_${day.isoDate}")
                            ) {
                                Icon(
                                    Icons.Default.RestartAlt,
                                    contentDescription = localizedText("Kembalikan Default", "Reset to Default"),
                                    tint = primary
                                )
                            }
                        } else if (legacyHolidays.any { it.dateIso == day.isoDate }) {
                            IconButton(
                                onClick = { onLegacyHolidaysChange(legacyHolidays.filterNot { it.dateIso == day.isoDate }) },
                                modifier = Modifier.size(48.dp).testTag("btn_remove_holiday_${day.isoDate}")
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = localizedText("Hapus Libur", "Delete Holiday"),
                                    tint = Color(0xFFDC2626)
                                )
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        CalendarDayOperationalMode.selectableOverrideModes.forEach { mode ->
                            val isSelected = day.mode == mode
                            val chipAccent = when (mode) {
                                CalendarDayOperationalMode.FULL_HOLIDAY -> Color(0xFFDC2626)
                                CalendarDayOperationalMode.NO_KBM_OPEN -> StatusAmberText
                                CalendarDayOperationalMode.OPEN_WITH_NOTICE -> Color(0xFF059669)
                                CalendarDayOperationalMode.NORMAL -> primary
                            }
                            FilterChip(
                                selected = isSelected,
                                onClick = { upsertOverride(day.isoDate, mode) },
                                label = { Text(mode.shortLabel(lang), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = chipAccent,
                                    selectedLabelColor = Color.White
                                ),
                                modifier = Modifier.testTag("chip_cal_mode_${day.isoDate}_${mode.code.lowercase()}")
                            )
                        }
                    }
                }
            }
            if (filteredDays.size > 12) {
                TextButton(
                    onClick = { showAllItems = !showAllItems },
                    modifier = Modifier.align(Alignment.CenterHorizontally).testTag("btn_toggle_cal_show_all")
                ) {
                    Text(
                        text = if (showAllItems) {
                            localizedText("Tampilkan Ringkas (12)", "Show Compact (12)")
                        } else {
                            localizedText("Tampilkan Semua (${filteredDays.size})", "Show All (${filteredDays.size})")
                        },
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }

    if (showDatePicker) {
        val fallbackIso = remember(selectedYear) { "$selectedYear-01-01" }
        MaterialCalendarDatePickerModal(
            initialIsoDate = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(customDateIso.trim())) {
                customDateIso.trim()
            } else {
                fallbackIso
            },
            onDismiss = { showDatePicker = false },
            policyOverride = previewPolicy,
            onDateSelected = { iso, _, _, _ ->
                customDateIso = iso
                showDatePicker = false
            }
        )
    }
}

@Composable
private fun SyncToggleRow(
    title: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
