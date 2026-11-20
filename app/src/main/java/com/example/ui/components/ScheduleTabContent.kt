package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.SchoolOperationalHours
import com.example.domain.MultiMajorScopePolicy
import com.example.util.CalendarDayMeta
import com.example.util.EffectiveKbmEntry
import com.example.util.ScheduleTimeUtils

fun canUserActOnScheduleBooking(userProfile: UserProfile?, booking: LabBooking, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (userProfile.isPermanentCreatorWeb) return true
    if (booking.labId.equals("ALL", ignoreCase = true) || booking.applyToAllLabs) {
        return when (booking.effectiveScopeType()) {
            LabBooking.SCOPE_MAJOR_ALL -> userProfile.assignedMajorId.isBlank() || booking.majorId == userProfile.assignedMajorId
            LabBooking.SCOPE_SHARED_GLOBAL -> false
            else -> userProfile.userRole == UserRole.KAPROG && (userProfile.assignedMajorId.isBlank() || booking.majorId == userProfile.assignedMajorId)
        }
    }
    val matchedLab = labs.firstOrNull { it.code.equals(booking.labId, ignoreCase = true) }
    return if (matchedLab != null) userProfile.hasLabScope(matchedLab) else userProfile.hasLabScope(booking.labId)
}

fun canUserAdminScheduleBooking(userProfile: UserProfile?, booking: LabBooking, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (userProfile.isPermanentCreatorWeb) return true
    if (booking.labId.equals("ALL", ignoreCase = true) || booking.applyToAllLabs) {
        return userProfile.userRole == UserRole.KAPROG &&
            (userProfile.assignedMajorId.isBlank() || booking.majorId == userProfile.assignedMajorId)
    }
    val matchedLab = labs.firstOrNull { it.code.equals(booking.labId, ignoreCase = true) }
    return if (matchedLab != null) {
        MultiMajorScopePolicy.canUserApproveInLab(userProfile, matchedLab)
    } else {
        userProfile.canAdminLab(booking.labId)
    }
}

fun buildScheduleExportPayload(
    viewMode: ScheduleViewMode,
    categoryFilter: ScheduleCategoryFilter,
    dailyIso: String,
    dailyDayName: String,
    weekDays: List<CalendarDayMeta>,
    monthYear: Pair<Int, Int>,
    labFilter: String,
    schoolHours: SchoolOperationalHours,
    allBookings: List<LabBooking>
): Pair<List<LabBooking>, String> {
    val includeKbm = categoryFilter != ScheduleCategoryFilter.ACTIVITY_ONLY
    val includeActivity = categoryFilter != ScheduleCategoryFilter.KBM_ONLY

    return when (viewMode) {
        ScheduleViewMode.DAILY -> {
            val entries = ScheduleTimeUtils.buildScheduleExportEntriesForDates(
                dates = listOf(CalendarDayMeta(isoDate = dailyIso, dayOfMonth = 0, dayName = dailyDayName)),
                labFilter = labFilter,
                schoolHours = schoolHours,
                allBookings = allBookings,
                includeKbm = includeKbm,
                includeActivity = includeActivity
            )
            entries to "Harian: $dailyDayName ($dailyIso)"
        }
        ScheduleViewMode.WEEKLY -> {
            val entries = ScheduleTimeUtils.buildScheduleExportEntriesForDates(
                dates = weekDays,
                labFilter = labFilter,
                schoolHours = schoolHours,
                allBookings = allBookings,
                includeKbm = includeKbm,
                includeActivity = includeActivity
            )
            val start = weekDays.firstOrNull()?.isoDate.orEmpty()
            val end = weekDays.lastOrNull()?.isoDate.orEmpty()
            entries to "Mingguan ($start s.d. $end)"
        }
        ScheduleViewMode.MONTHLY -> {
            val monthDays = ScheduleTimeUtils.monthDates(monthYear.first, monthYear.second)
            val monthTitle = ScheduleTimeUtils.monthTitleIndonesian(monthYear.first, monthYear.second)
            val entries = ScheduleTimeUtils.buildScheduleExportEntriesForDates(
                dates = monthDays,
                labFilter = labFilter,
                schoolHours = schoolHours,
                allBookings = allBookings,
                includeKbm = includeKbm,
                includeActivity = includeActivity
            )
            entries to "Bulan $monthTitle (1 - ${monthDays.size})"
        }
    }
}

fun LazyListScope.renderAdaptiveSpecialActivityRows(
    keyPrefix: String,
    activities: List<LabBooking>,
    columns: Int,
    isCompact: Boolean,
    isoDate: String,
    operationalHours: SchoolOperationalHours,
    labs: List<Lab>,
    userProfile: UserProfile?,
    onViewDetail: (LabBooking) -> Unit,
    onEdit: (LabBooking) -> Unit,
    onSwapClass: (LabBooking) -> Unit,
    onDelete: (LabBooking) -> Unit
) {
    val rows = activities.chunked(columns)
    items(rows, key = { row -> "${keyPrefix}_sp_${row.joinToString("|") { it.id }}" }) { rowItems ->
        SimlabEqualHeightRow(rowItems = rowItems, columns = columns, isCompact = isCompact) { activity, _ ->
            val canAct = canUserActOnScheduleBooking(userProfile, activity, labs)
            val canAdmin = canUserAdminScheduleBooking(userProfile, activity, labs)
            SpecialActivityCardItem(
                booking = activity,
                isoDate = isoDate,
                operationalHours = operationalHours,
                canEdit = canAct,
                canSwapClass = canAct,
                canDelete = canAdmin || (userProfile?.banned != true && activity.createdBy == userProfile?.id),
                onClick = { onViewDetail(activity) },
                onEdit = { onEdit(activity) },
                onSwapClass = { onSwapClass(activity) },
                onDelete = { onDelete(activity) }
            )
        }
    }
}

fun LazyListScope.renderAdaptiveKbmRows(
    keyPrefix: String,
    kbmEntries: List<EffectiveKbmEntry>,
    columns: Int,
    isCompact: Boolean,
    labs: List<Lab>,
    userProfile: UserProfile?,
    onViewDetail: (LabBooking) -> Unit,
    onEdit: (LabBooking) -> Unit,
    onSwapClass: (LabBooking) -> Unit,
    onDelete: (LabBooking) -> Unit
) {
    val rows = kbmEntries.chunked(columns)
    items(rows, key = { row -> "${keyPrefix}_kbm_${row.joinToString("|") { it.masterBooking.id }}" }) { rowItems ->
        SimlabEqualHeightRow(rowItems = rowItems, columns = columns, isCompact = isCompact) { entry, _ ->
            val booking = entry.masterBooking
            val canAdmin = canUserAdminScheduleBooking(userProfile, booking, labs)
            val canAct = canUserActOnScheduleBooking(userProfile, booking, labs)
            EffectiveKbmCardItem(
                entry = entry,
                canEdit = canAdmin,
                canSwapClass = canAct,
                canDelete = canAdmin,
                onClick = { onViewDetail(booking) },
                onEdit = { onEdit(booking) },
                onSwapClass = { onSwapClass(booking) },
                onDelete = { onDelete(booking) }
            )
        }
    }
}
