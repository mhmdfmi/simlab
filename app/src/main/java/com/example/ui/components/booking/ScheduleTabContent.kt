package com.example.ui.components.booking

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizeDayName
import com.example.ui.theme.monthTitleForLanguage
import com.example.util.CalendarDayMeta
import com.example.util.EffectiveKbmEntry
import com.example.util.ScheduleTimeUtils
import com.example.ui.components.shared.SimlabEqualHeightRow

fun canUserActOnScheduleBooking(userProfile: UserProfile?, booking: LabBooking, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (userProfile.isPermanentCreatorWeb) return true
    if (booking.labId.equals("ALL", ignoreCase = true) || booking.applyToAllLabs) return false
    val matchedLab = labs.firstOrNull { it.code.equals(booking.labId, ignoreCase = true) }
    return if (matchedLab != null) userProfile.hasLabScope(matchedLab) else userProfile.hasLabScope(booking.labId)
}

fun canUserAdminScheduleBooking(userProfile: UserProfile?, booking: LabBooking, labs: List<Lab>): Boolean {
    if (userProfile == null || userProfile.banned) return false
    if (userProfile.isPermanentCreatorWeb) return true
    if (booking.labId.equals("ALL", ignoreCase = true) || booking.applyToAllLabs) return false
    return com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, booking.labId, labs)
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
    allBookings: List<LabBooking>,
    lang: AppLanguage = AppLanguage.INDONESIAN,
    kbmExclusions: List<KbmExclusion> = emptyList(),
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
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
                includeActivity = includeActivity,
                kbmExclusions = kbmExclusions,
                operationalPolicy = operationalPolicy
            )
            entries to SimlabStrings.pick(
                lang,
                "Harian: ${localizeDayName(dailyDayName, lang)} ($dailyIso)",
                "Daily: ${localizeDayName(dailyDayName, lang)} ($dailyIso)"
            )
        }
        ScheduleViewMode.WEEKLY -> {
            val entries = ScheduleTimeUtils.buildScheduleExportEntriesForDates(
                dates = weekDays,
                labFilter = labFilter,
                schoolHours = schoolHours,
                allBookings = allBookings,
                includeKbm = includeKbm,
                includeActivity = includeActivity,
                kbmExclusions = kbmExclusions,
                operationalPolicy = operationalPolicy
            )
            val start = weekDays.firstOrNull()?.isoDate.orEmpty()
            val end = weekDays.lastOrNull()?.isoDate.orEmpty()
            entries to SimlabStrings.pick(lang, "Mingguan ($start s.d. $end)", "Weekly ($start to $end)")
        }
        ScheduleViewMode.MONTHLY -> {
            val monthDays = ScheduleTimeUtils.monthDates(monthYear.first, monthYear.second)
            val monthTitle = monthTitleForLanguage(monthYear.first, monthYear.second, lang)
            val entries = ScheduleTimeUtils.buildScheduleExportEntriesForDates(
                dates = monthDays,
                labFilter = labFilter,
                schoolHours = schoolHours,
                allBookings = allBookings,
                includeKbm = includeKbm,
                includeActivity = includeActivity,
                kbmExclusions = kbmExclusions,
                operationalPolicy = operationalPolicy
            )
            entries to SimlabStrings.pick(lang, "Bulan $monthTitle (1 - ${monthDays.size})", "Month $monthTitle (1 - ${monthDays.size})")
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
        Box(modifier = Modifier.animateItem()) {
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
        Box(modifier = Modifier.animateItem()) {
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
}
