package com.example.ui.components.booking

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.access.UserProfile
import com.example.data.repository.booking.BookingRepository
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.StatusRedText
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ExcelExportHelper
import com.example.util.ScheduleTimeUtils
import kotlinx.coroutines.launch
import java.util.Calendar
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.shared.PickerTriggerField

@Composable
fun BookingSemesterHistoryDialog(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    allowedLabIds: List<String>,
    operationalHours: SchoolOperationalHours,
    kbmExclusions: List<KbmExclusion>,
    bookingRepository: BookingRepository,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    val todayIso = remember { ScheduleTimeUtils.todayIsoDate() }
    val defaultRange = remember(todayIso) { ScheduleTimeUtils.defaultSemesterRange(todayIso) }
    val currentYear = remember(todayIso) { ScheduleTimeUtils.yearMonthFromIsoDate(todayIso).first }

    var startDateIso by remember { mutableStateOf(defaultRange.first) }
    var endDateIso by remember { mutableStateOf(defaultRange.second) }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var loadedBookings by remember { mutableStateOf<List<LabBooking>>(emptyList()) }
    var effectiveKbmCount by remember { mutableStateOf(0) }
    var excludedKbmCount by remember { mutableStateOf(0) }

    suspend fun reloadSemesterData(start: String, end: String) {
        val rangeErr = ScheduleTimeUtils.validateSemesterRange(start, end)
        if (rangeErr != null) {
            errorMsg = rangeErr
            return
        }
        isLoading = true
        errorMsg = null
        try {
            val result = bookingRepository.loadSemesterBookingsForReport(
                startIso = start,
                endIso = end,
                labIdFilter = selectedLabId,
                allowedLabIds = if (userProfile?.isPermanentCreatorWeb == true) null else allowedLabIds
            )
            loadedBookings = result

            val dates = ScheduleTimeUtils.enumerateDates(start, end)
            val intersectingExclusions = kbmExclusions.filter { ex ->
                ex.isActive && ex.intersectsRange(start, end)
            }
            var held = 0
            var excluded = 0
            dates.forEach { dayMeta ->
                val resolved = ScheduleTimeUtils.resolveEffectiveDaySchedule(
                    isoDate = dayMeta.isoDate,
                    dayName = dayMeta.dayName,
                    labFilter = selectedLabId,
                    schoolHours = operationalHours,
                    allBookings = result,
                    kbmExclusions = intersectingExclusions,
                    operationalPolicy = operationalPolicy
                )
                resolved.effectiveKbmEntries.forEach { entry ->
                    val labMeta = labs.firstOrNull { it.code.equals(entry.masterBooking.labId, ignoreCase = true) }
                    val resolvedMajorId = entry.masterBooking.majorId.ifBlank { labMeta?.effectiveMajorId() }
                    val resolvedMajorCode = entry.masterBooking.majorCode.ifBlank { labMeta?.effectiveMajorCode() }
                    val dayCal = SchoolCalendarResolver.resolveDay(
                        isoDate = dayMeta.isoDate,
                        policy = operationalPolicy,
                        kbmExclusions = intersectingExclusions,
                        labId = entry.masterBooking.labId,
                        majorId = resolvedMajorId,
                        majorCode = resolvedMajorCode
                    )
                    if (!entry.isCompletelyReplaced && !dayCal.suppressesRegularKbm) {
                        held += 1
                    } else if (dayCal.suppressesRegularKbm || ScheduleTimeUtils.findMatchingKbmExclusion(
                            isoDate = dayMeta.isoDate,
                            labId = entry.masterBooking.labId,
                            exclusions = intersectingExclusions,
                            majorId = resolvedMajorId,
                            majorCode = resolvedMajorCode
                        ) != null
                    ) {
                        excluded += 1
                    }
                }
            }
            effectiveKbmCount = held
            excludedKbmCount = excluded
        } catch (e: Exception) {
            errorMsg = e.message ?: SimlabStrings.pick(lang, "Gagal memuat riwayat semester.", "Failed to load semester history.")
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(selectedLabId, startDateIso, endDateIso) {
        reloadSemesterData(startDateIso, endDateIso)
    }

    val regularBookings = remember(loadedBookings) {
        loadedBookings.filter { !it.isKbmSchedule() }
    }
    val kbmMasters = remember(loadedBookings) {
        loadedBookings.filter { it.isKbmSchedule() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .testTag("dialog_booking_semester_history"),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null, tint = TealDark)
                Text(
                    text = localizedText("Riwayat Lab 1 Semester (Maks. 6 Bln)", "Semester Lab History (Max 6 Mo)"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConditionFilterChip(
                        label = localizedText("Ganjil (Jul–Des)", "Odd (Jul–Dec)"),
                        isSelected = startDateIso.endsWith("-07-01"),
                        onClick = {
                            startDateIso = "%04d-07-01".format(currentYear)
                            endDateIso = minOf(todayIso, "%04d-12-31".format(currentYear))
                            if (endDateIso < startDateIso) {
                                startDateIso = "%04d-07-01".format(currentYear - 1)
                                endDateIso = "%04d-12-31".format(currentYear - 1)
                            }
                        }
                    )
                    ConditionFilterChip(
                        label = localizedText("Genap (Jan–Jun)", "Even (Jan–Jun)"),
                        isSelected = startDateIso.endsWith("-01-01"),
                        onClick = {
                            startDateIso = "%04d-01-01".format(currentYear)
                            endDateIso = minOf(todayIso, "%04d-06-30".format(currentYear))
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PickerTriggerField(
                        label = localizedText("Mulai", "Start"),
                        valueText = ScheduleTimeUtils.formatIndonesianDate(startDateIso),
                        icon = Icons.Default.DateRange,
                        onClick = { showStartPicker = true },
                        modifier = Modifier.weight(1f).testTag("btn_sem_hist_start")
                    )
                    PickerTriggerField(
                        label = localizedText("Selesai", "End"),
                        valueText = ScheduleTimeUtils.formatIndonesianDate(endDateIso),
                        icon = Icons.Default.DateRange,
                        onClick = { showEndPicker = true },
                        modifier = Modifier.weight(1f).testTag("btn_sem_hist_end")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(10.dp)
                    ) {
                        Text(localizedText("Booking Non-KBM", "Non-KBM Bookings"), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${regularBookings.size}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = TealDark)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StatusGreenBg.copy(alpha = 0.65f))
                            .padding(10.dp)
                    ) {
                        Text(localizedText("KBM Terlaksana", "Effective KBM"), fontSize = 10.5.sp, color = StatusGreenText)
                        Text("$effectiveKbmCount (${kbmMasters.size} master)", fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, color = StatusGreenText)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(StatusAmberBg.copy(alpha = 0.65f))
                            .padding(10.dp)
                    ) {
                        Text(localizedText("Tanpa KBM", "Skipped"), fontSize = 10.5.sp, color = StatusAmberText)
                        Text("$excludedKbmCount sesi", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = StatusAmberText)
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                HorizontalDivider()

                if (isLoading) {
                    Box(modifier = Modifier.fillMaxWidth().height(140.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = TealDark)
                    }
                } else if (loadedBookings.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                        Text(
                            text = localizedText("Tidak ada riwayat peminjaman atau KBM pada rentang ini.", "No booking or KBM history found in this range."),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(loadedBookings, key = { it.id.ifBlank { "${it.labId}_${it.dateString}_${it.purpose}" } }) { b ->
                            val statusEnum = b.bookingStatus
                            val (bgColor, fgColor) = when (statusEnum) {
                                BookingStatus.APPROVED, BookingStatus.COMPLETED -> StatusGreenBg to StatusGreenText
                                BookingStatus.PENDING -> StatusAmberBg to StatusAmberText
                                BookingStatus.REJECTED, BookingStatus.CANCELLED -> StatusRedBg to StatusRedText
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (b.isKbmSchedule()) {
                                            "KBM Tetap • ${b.dayOfWeek} ${b.lessonHour}"
                                        } else {
                                            "${b.dateString.ifBlank { b.dayOfWeek }} • ${b.lessonHour.ifBlank { "Full" }}"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = TealDark,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = statusEnum.labelFor(lang),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = fgColor,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(bgColor)
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = b.subjectName.ifBlank { b.purpose }.ifBlank { "-" },
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${b.labName.ifBlank { b.labId }} • ${b.borrowerName.ifBlank { b.teacherName }} (${b.borrowerClass.ifBlank { "-" }})",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(SimlabStrings.close(lang))
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && loadedBookings.isNotEmpty() && errorMsg == null,
                onClick = {
                    scope.launch {
                        val periodLabel = "$startDateIso s.d. $endDateIso"
                        val res = ExcelExportHelper.exportLabBookings(
                            context = context,
                            bookings = loadedBookings,
                            labFilter = selectedLabId,
                            actorName = userProfile?.name ?: "Pengelola Lab",
                            categoryLabel = "Riwayat Semester ($periodLabel)",
                            language = lang
                        )
                        if (res.isSuccess) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Riwayat semester berhasil diekspor ke Excel!", "Semester history exported to Excel!"),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, res.exceptionOrNull()?.message ?: "Export error", Toast.LENGTH_LONG).show()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_export_semester_history")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(localizedText("Ekspor Excel Semester", "Export Semester Excel"), fontWeight = FontWeight.Bold)
            }
        }
    )

    if (showStartPicker) {
        MaterialCalendarDatePickerModal(startDateIso, { showStartPicker = false }) { chosenIso, _, _, _ ->
            startDateIso = chosenIso
            if (endDateIso < chosenIso) endDateIso = chosenIso
            showStartPicker = false
        }
    }
    if (showEndPicker) {
        MaterialCalendarDatePickerModal(endDateIso, { showEndPicker = false }) { chosenIso, _, _, _ ->
            endDateIso = chosenIso
            showEndPicker = false
        }
    }
}
