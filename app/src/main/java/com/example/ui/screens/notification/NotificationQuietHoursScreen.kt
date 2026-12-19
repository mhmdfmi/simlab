package com.example.ui.screens.notification

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.NotificationsPaused
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.notification.ReminderPreferences
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.booking.QuietHoursPolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic

@Composable
fun NotificationQuietHoursScreen(
    preferences: ReminderPreferences,
    operationalPolicy: SystemOperationalPolicy,
    timeZoneId: String,
    onToggleQuietHours: (Boolean) -> Unit,
    onUpdateSchedule: (startMinutes: Int, endMinutes: Int) -> Unit,
    onToggleWeekendsAndHolidays: (Boolean) -> Unit,
    onToggleBypassSecurityAlerts: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val haptic = rememberAppHaptic()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val startLabel = remember(preferences.quietStartMinutes) {
        QuietHoursPolicy.formatMinutes(preferences.quietStartMinutes)
    }
    val endLabel = remember(preferences.quietEndMinutes) {
        QuietHoursPolicy.formatMinutes(preferences.quietEndMinutes)
    }
    val currentYear = remember { java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) }
    val effectiveHolidays = remember(operationalPolicy, currentYear) {
        SchoolCalendarResolver.effectiveHolidaysPreview(operationalPolicy, currentYear)
    }
    val isCurrentlyQuiet = remember(preferences, operationalPolicy, timeZoneId) {
        QuietHoursPolicy.shouldSuppressNotification(
            preferences = preferences,
            holidays = operationalPolicy.holidays,
            isCriticalSecurityAlert = false,
            timeZoneId = timeZoneId,
            operationalPolicy = operationalPolicy
        )
    }

    fun openTimePicker(initialMinutes: Int, onSelected: (Int) -> Unit) {
        val clamped = QuietHoursPolicy.clampMinutes(initialMinutes)
        TimePickerDialog(
            context,
            { _, hour, minute ->
                onSelected(hour * 60 + minute)
            },
            clamped / 60,
            clamped % 60,
            true
        ).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = localizedText("Jam Tenang & Hari Libur", "Quiet Hours & Holidays"),
            subtitle = localizedText(
                "Heningkan notifikasi di luar jam kerja serta hari Minggu / libur lab",
                "Silence notifications outside working hours and on Sundays / lab holidays"
            ),
            leadingIcon = Icons.Default.NotificationsPaused,
            trailingContent = {
                SimlabStatusBadge(
                    text = if (isCurrentlyQuiet) {
                        localizedText("Sedang Hening", "Quiet Now")
                    } else {
                        localizedText("Normal", "Normal")
                    },
                    variant = if (isCurrentlyQuiet) BadgeVariant.WARNING else BadgeVariant.SUCCESS
                )
            }
        )

        // Live Quiet Hours Status Banner
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (isCurrentlyQuiet) Color(0xFFD97706).copy(alpha = 0.12f) else primary.copy(alpha = 0.08f)
                )
                .border(
                    1.dp,
                    if (isCurrentlyQuiet) Color(0xFFD97706).copy(alpha = 0.4f) else primary.copy(alpha = 0.35f),
                    RoundedCornerShape(14.dp)
                )
                .padding(14.dp)
        ) {
            Text(
                text = if (isCurrentlyQuiet) {
                    localizedText(
                        "Mode Jam Tenang sedang aktif saat ini. Notifikasi lokal non-kritis akan diredam otomatis.",
                        "Quiet schedule is currently active. Non-critical local notifications are automatically silenced."
                    )
                } else {
                    localizedText(
                        "Saat ini berada di luar rentang Jam Tenang. Notifikasi berbunyi normal sesuai pengaturan suara.",
                        "Currently outside Quiet Hours. Notifications ring normally according to your sound preferences."
                    )
                },
                fontSize = 11.5.sp,
                lineHeight = 16.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Daily Quiet Schedule Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = localizedText("Aktifkan Jam Tenang Harian", "Enable Daily Quiet Hours"),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Default malam hari ($startLabel – $endLabel)",
                                "Overnight quiet window ($startLabel – $endLabel)"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.quietHoursEnabled,
                    onCheckedChange = {
                        haptic(HapticFeedbackType.TextHandleMove)
                        onToggleQuietHours(it)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_quiet_hours_master")
                )
            }

            if (preferences.quietHoursEnabled) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable {
                                openTimePicker(preferences.quietStartMinutes) { newStart ->
                                    onUpdateSchedule(newStart, preferences.quietEndMinutes)
                                }
                            }
                            .padding(12.dp)
                            .testTag("btn_quiet_start_time"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = localizedText("Mulai Hening", "Quiet Starts"),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = startLabel,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primary
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .clickable {
                                openTimePicker(preferences.quietEndMinutes) { newEnd ->
                                    onUpdateSchedule(preferences.quietStartMinutes, newEnd)
                                }
                            }
                            .padding(12.dp)
                            .testTag("btn_quiet_end_time"),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = localizedText("Selesai Hening", "Quiet Ends"),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = endLabel,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = primary
                        )
                    }
                }
            }
        }

        // Holidays & Bypass Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.EventBusy, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = localizedText("Heningkan di Minggu & Hari Libur", "Silence on Sundays & Holidays"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Tersinkron dengan ${effectiveHolidays.size} hari libur penuh ($currentYear) — Nasional, Muhammadiyah & override sekolah",
                                "Synced with ${effectiveHolidays.size} full holidays ($currentYear) — National, Muhammadiyah & school overrides"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.quietOnWeekendsAndHolidays,
                    onCheckedChange = {
                        haptic(HapticFeedbackType.TextHandleMove)
                        onToggleWeekendsAndHolidays(it)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_quiet_weekends_holidays")
                )
            }

            if (effectiveHolidays.isNotEmpty()) {
                val todayIso = remember {
                    java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
                }
                val upcoming = effectiveHolidays.filter { it.dateIso >= todayIso }.ifEmpty { effectiveHolidays }
                val preview = upcoming.take(4).joinToString(" • ") { "${it.dateIso} (${it.label})" }
                Text(
                    text = SimlabStrings.pick(lang, "Libur penuh terdekat: $preview", "Upcoming full holidays: $preview"),
                    fontSize = 10.5.sp,
                    color = primary
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(20.dp))
                    Column {
                        Text(
                            text = localizedText("Terobos untuk Peringatan Keamanan Kritis", "Bypass for Critical Security Alerts"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = localizedText(
                                "Notifikasi akses mencurigakan atau darurat tetap masuk saat Jam Tenang",
                                "Suspicious access or emergency security alerts remain audible during Quiet Hours"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = preferences.bypassQuietForSecurityAlerts,
                    onCheckedChange = {
                        haptic(HapticFeedbackType.TextHandleMove)
                        onToggleBypassSecurityAlerts(it)
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_quiet_bypass_security")
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
