package com.example.domain.shared

import com.example.data.repository.shared.AppLanguage

enum class SpecialDayCategory(
    val code: String,
    val labelId: String,
    val labelEn: String
) {
    NATIONAL_HOLIDAY("NATIONAL_HOLIDAY", "Libur Nasional", "National Holiday"),
    JOINT_LEAVE("JOINT_LEAVE", "Cuti Bersama", "Joint Leave"),
    NATIONAL_OBSERVANCE("NATIONAL_OBSERVANCE", "Peringatan Nasional", "National Observance"),
    ISLAMIC_HOLIDAY("ISLAMIC_HOLIDAY", "Hari Besar Islam", "Islamic Holiday"),
    MUHAMMADIYAH_CALENDAR("MUHAMMADIYAH_CALENDAR", "Kalender Muhammadiyah", "Muhammadiyah Calendar"),
    SCHOOL_CUSTOM("SCHOOL_CUSTOM", "Khusus Sekolah", "School Custom");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) labelEn else labelId

    companion object {
        fun fromCode(raw: String?): SpecialDayCategory =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: SCHOOL_CUSTOM
    }
}

enum class CalendarDayOperationalMode(
    val code: String,
    val labelId: String,
    val labelEn: String,
    val shortId: String,
    val shortEn: String
) {
    NORMAL(
        code = "NORMAL",
        labelId = "Hari Normal",
        labelEn = "Regular Day",
        shortId = "Normal",
        shortEn = "Regular"
    ),
    OPEN_WITH_NOTICE(
        code = "OPEN_WITH_NOTICE",
        labelId = "Tetap Masuk (Peringatan)",
        labelEn = "Open (Observance)",
        shortId = "Tetap Masuk",
        shortEn = "Open"
    ),
    NO_KBM_OPEN(
        code = "NO_KBM_OPEN",
        labelId = "Masuk Tanpa KBM",
        labelEn = "Open (No-KBM)",
        shortId = "Tanpa KBM",
        shortEn = "No-KBM"
    ),
    FULL_HOLIDAY(
        code = "FULL_HOLIDAY",
        labelId = "Libur Penuh",
        labelEn = "Full Holiday",
        shortId = "Libur",
        shortEn = "Holiday"
    );

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) labelEn else labelId
    fun shortLabel(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) shortEn else shortId

    val blocksOperations: Boolean get() = this == FULL_HOLIDAY
    val suppressesRegularKbm: Boolean get() = this == FULL_HOLIDAY || this == NO_KBM_OPEN
    val silencesNotifications: Boolean get() = this == FULL_HOLIDAY

    companion object {
        val selectableOverrideModes: List<CalendarDayOperationalMode> = listOf(
            FULL_HOLIDAY,
            OPEN_WITH_NOTICE,
            NO_KBM_OPEN
        )

        fun fromCode(raw: String?): CalendarDayOperationalMode =
            entries.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL

        fun parseOverrideMode(raw: String?): CalendarDayOperationalMode =
            selectableOverrideModes.firstOrNull { it.code.equals(raw?.trim(), ignoreCase = true) }
                ?: OPEN_WITH_NOTICE
    }
}

enum class CalendarDaySource(
    val code: String,
    val labelId: String,
    val labelEn: String
) {
    STATUTORY_FIXED("STATUTORY_FIXED", "Tanggal Tetap", "Fixed Date"),
    SKB_OFFICIAL("SKB_OFFICIAL", "Resmi SKB", "Official SKB"),
    MUHAMMADIYAH_MAKLUMAT("MUHAMMADIYAH_MAKLUMAT", "Maklumat / KHGT", "Maklumat / KHGT"),
    ESTIMATED("ESTIMATED", "Perkiraan", "Estimated"),
    SCHOOL_MANUAL("SCHOOL_MANUAL", "Diatur Manual", "Manual Override");

    fun label(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) labelEn else labelId
}

data class CalendarSyncConfig(
    val syncNationalHolidays: Boolean = true,
    val syncJointLeave: Boolean = true,
    val syncObservances: Boolean = true,
    val syncMuhammadiyahCalendar: Boolean = true,
    val defaultJointLeaveMode: CalendarDayOperationalMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
) {
    val sanitizedDefaultJointLeaveMode: CalendarDayOperationalMode
        get() = if (defaultJointLeaveMode in CalendarDayOperationalMode.selectableOverrideModes) {
            defaultJointLeaveMode
        } else {
            CalendarDayOperationalMode.OPEN_WITH_NOTICE
        }
}

data class CalendarOverrideEntry(
    val dateIso: String = "",
    val mode: CalendarDayOperationalMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
    val customLabel: String = "",
    val hidden: Boolean = false
)

data class SpecialCalendarEvent(
    val dateIso: String,
    val titleId: String,
    val titleEn: String,
    val category: SpecialDayCategory,
    val defaultMode: CalendarDayOperationalMode,
    val source: CalendarDaySource,
    val hijriLabel: String = "",
    val noteId: String = "",
    val noteEn: String = "",
    val isManualOverride: Boolean = false
) {
    fun title(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) titleEn else titleId
    fun note(lang: AppLanguage): String = if (lang == AppLanguage.ENGLISH) noteEn else noteId

    val isMuhammadiyahOrIslamic: Boolean
        get() = category == SpecialDayCategory.MUHAMMADIYAH_CALENDAR ||
            category == SpecialDayCategory.ISLAMIC_HOLIDAY
}

data class ResolvedCalendarDay(
    val isoDate: String,
    val mode: CalendarDayOperationalMode,
    val events: List<SpecialCalendarEvent> = emptyList(),
    val primaryEvent: SpecialCalendarEvent? = null,
    val isOverridden: Boolean = false,
    val hasKbmExclusionRule: Boolean = false,
    val kbmExclusionTitle: String = "",
    val blockReasonId: String = "",
    val blockReasonEn: String = ""
) {
    val hasSpecialEvents: Boolean get() = events.isNotEmpty()
    val hasMuhammadiyahEvent: Boolean get() = events.any { it.isMuhammadiyahOrIslamic }
    val hijriLabel: String get() = events.firstOrNull { it.hijriLabel.isNotBlank() }?.hijriLabel.orEmpty()

    fun primaryTitle(lang: AppLanguage): String =
        primaryEvent?.title(lang).orEmpty().ifBlank { kbmExclusionTitle }

    fun displayBlockReason(lang: AppLanguage): String =
        if (lang == AppLanguage.ENGLISH) blockReasonEn else blockReasonId

    val blocksOperations: Boolean get() = mode.blocksOperations
    val suppressesRegularKbm: Boolean get() = mode.suppressesRegularKbm
    val silencesNotifications: Boolean get() = mode.silencesNotifications
}
