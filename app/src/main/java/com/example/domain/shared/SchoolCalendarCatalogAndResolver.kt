package com.example.domain.shared

import com.example.data.model.booking.KbmExclusion
import com.example.data.repository.governance.LabHoliday
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.util.ScheduleTimeUtils
import java.util.Locale

/**
 * Offline-first Indonesian & Muhammadiyah school calendar catalog and unified resolver.
 *
 * Fixed Gregorian national/observance/Muhammadiyah dates are generated deterministically
 * for any year. Lunar/SKB/KHGT dates for 2026–2027 are grounded in official SKB 3 Menteri
 * and PP Muhammadiyah Maklumat/KHGT references, and every date can be overridden manually
 * per school via [SystemOperationalPolicy.specialDayOverrides].
 */
object SchoolCalendarResolver {

    private data class FixedAnnualSpec(
        val month: Int,
        val day: Int,
        val titleId: String,
        val titleEn: String,
        val category: SpecialDayCategory,
        val defaultMode: CalendarDayOperationalMode,
        val noteId: String = "",
        val noteEn: String = ""
    )

    private val FIXED_ANNUAL_EVENTS: List<FixedAnnualSpec> = listOf(
        FixedAnnualSpec(
            month = 1, day = 1,
            titleId = "Tahun Baru Masehi",
            titleEn = "New Year's Day",
            category = SpecialDayCategory.NATIONAL_HOLIDAY,
            defaultMode = CalendarDayOperationalMode.FULL_HOLIDAY
        ),
        FixedAnnualSpec(
            month = 4, day = 21,
            titleId = "Hari Kartini",
            titleEn = "Kartini Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
            noteId = "Peringatan nasional — sekolah tetap masuk.",
            noteEn = "National observance — school remains open."
        ),
        FixedAnnualSpec(
            month = 5, day = 1,
            titleId = "Hari Buruh Internasional",
            titleEn = "International Labour Day",
            category = SpecialDayCategory.NATIONAL_HOLIDAY,
            defaultMode = CalendarDayOperationalMode.FULL_HOLIDAY
        ),
        FixedAnnualSpec(
            month = 5, day = 2,
            titleId = "Hari Pendidikan Nasional (Hardiknas)",
            titleEn = "National Education Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
            noteId = "Peringatan pendidikan — sekolah tetap masuk.",
            noteEn = "Education observance — school remains open."
        ),
        FixedAnnualSpec(
            month = 5, day = 20,
            titleId = "Hari Kebangkitan Nasional",
            titleEn = "National Awakening Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 6, day = 1,
            titleId = "Hari Lahir Pancasila",
            titleEn = "Pancasila Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
            noteId = "Default Tetap Masuk untuk upacara/peringatan (Keppres 24/2016) — dapat diubah ke Libur Penuh atau Tanpa KBM.",
            noteEn = "Default Open for observance (Presidential Decree 24/2016) — can be switched to Full Holiday or No-KBM."
        ),
        FixedAnnualSpec(
            month = 8, day = 14,
            titleId = "Hari Pramuka",
            titleEn = "Scout Day (Hari Pramuka)",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 8, day = 17,
            titleId = "HUT Kemerdekaan RI",
            titleEn = "Indonesia Independence Day",
            category = SpecialDayCategory.NATIONAL_HOLIDAY,
            defaultMode = CalendarDayOperationalMode.FULL_HOLIDAY,
            noteId = "Dapat diubah ke Masuk Tanpa KBM bila ada upacara sekolah.",
            noteEn = "Can be changed to Open (No-KBM) if holding school ceremony."
        ),
        FixedAnnualSpec(
            month = 9, day = 9,
            titleId = "Hari Olahraga Nasional",
            titleEn = "National Sports Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 10, day = 1,
            titleId = "Hari Kesaktian Pancasila",
            titleEn = "Pancasila Sanctity Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 10, day = 2,
            titleId = "Hari Batik Nasional",
            titleEn = "National Batik Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 10, day = 28,
            titleId = "Hari Sumpah Pemuda",
            titleEn = "Youth Pledge Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 11, day = 10,
            titleId = "Hari Pahlawan",
            titleEn = "Heroes' Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 11, day = 18,
            titleId = "Milad Muhammadiyah",
            titleEn = "Muhammadiyah Anniversary (Milad)",
            category = SpecialDayCategory.MUHAMMADIYAH_CALENDAR,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
            noteId = "Peringatan Milad Persyarikatan Muhammadiyah (18 Nov) — default tetap masuk.",
            noteEn = "Muhammadiyah founding anniversary (Nov 18) — open by default."
        ),
        FixedAnnualSpec(
            month = 11, day = 25,
            titleId = "Hari Guru Nasional",
            titleEn = "National Teachers' Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
            noteId = "Peringatan Hari Guru — sekolah tetap masuk.",
            noteEn = "Teachers' Day observance — school remains open."
        ),
        FixedAnnualSpec(
            month = 12, day = 22,
            titleId = "Hari Ibu Nasional",
            titleEn = "National Mother's Day",
            category = SpecialDayCategory.NATIONAL_OBSERVANCE,
            defaultMode = CalendarDayOperationalMode.OPEN_WITH_NOTICE
        ),
        FixedAnnualSpec(
            month = 12, day = 25,
            titleId = "Hari Raya Natal",
            titleEn = "Christmas Day",
            category = SpecialDayCategory.NATIONAL_HOLIDAY,
            defaultMode = CalendarDayOperationalMode.FULL_HOLIDAY
        )
    )

    private val DATED_CATALOG_EVENTS: List<SpecialCalendarEvent> = listOf(
        // === 2026: SKB 3 Menteri (Nomor 1497, 2, dan 5 Tahun 2025) ===
        SpecialCalendarEvent("2026-01-16", "Isra Mikraj Nabi Muhammad SAW", "Isra and Mi'raj", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "27 Rajab 1447 H"),
        SpecialCalendarEvent("2026-02-16", "Cuti Bersama Tahun Baru Imlek", "Chinese New Year Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-02-17", "Tahun Baru Imlek 2577 Kongzili", "Chinese New Year 2577", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-03-18", "Cuti Bersama Hari Suci Nyepi", "Nyepi Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-03-19", "Hari Suci Nyepi (Saka 1948)", "Nyepi Day (Saka 1948)", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-03-21", "Hari Raya Idul Fitri 1447 H (Hari 1)", "Eid al-Fitr 1447 H (Day 1)", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "1 Syawal 1447 H (SKB)"),
        SpecialCalendarEvent("2026-03-22", "Hari Raya Idul Fitri 1447 H (Hari 2)", "Eid al-Fitr 1447 H (Day 2)", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "2 Syawal 1447 H (SKB)"),
        SpecialCalendarEvent("2026-03-23", "Cuti Bersama Idul Fitri 1447 H", "Eid al-Fitr Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-03-24", "Cuti Bersama Idul Fitri 1447 H", "Eid al-Fitr Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-04-03", "Wafat Yesus Kristus (Jumat Agung)", "Good Friday", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-04-05", "Kebangkitan Yesus Kristus (Paskah)", "Easter Sunday", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-05-14", "Kenaikan Yesus Kristus", "Ascension Day", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-05-15", "Cuti Bersama Kenaikan Yesus Kristus", "Ascension Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-05-27", "Hari Raya Idul Adha 1447 H", "Eid al-Adha 1447 H", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "10 Zulhijah 1447 H"),
        SpecialCalendarEvent("2026-05-28", "Cuti Bersama Idul Adha 1447 H", "Eid al-Adha Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-05-31", "Hari Raya Waisak 2570 BE", "Vesak Day 2570 BE", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2026-06-16", "1 Muharram Tahun Baru Islam 1448 H", "Islamic New Year 1448 H", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "1 Muharram 1448 H"),
        SpecialCalendarEvent("2026-08-25", "Maulid Nabi Muhammad SAW", "Prophet's Birthday (Mawlid)", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "12 Rabiulawal 1448 H"),
        SpecialCalendarEvent("2026-12-24", "Cuti Bersama Natal", "Christmas Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),

        // === 2026: Maklumat / KHGT Muhammadiyah (1447 H) ===
        SpecialCalendarEvent("2026-02-18", "1 Ramadan 1447 H (Awal Puasa Muhammadiyah)", "1 Ramadan 1447 H (Muhammadiyah)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "1 Ramadan 1447 H", "Sesuai Maklumat/KHGT PP Muhammadiyah — sekolah tetap masuk kecuali diatur lain.", "Per PP Muhammadiyah Maklumat/KHGT — open unless overridden."),
        SpecialCalendarEvent("2026-03-06", "Nuzulul Qur'an (17 Ramadan 1447 H)", "Nuzulul Qur'an (17 Ramadan 1447 H)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.ESTIMATED, "17 Ramadan 1447 H", "Perkiraan dari awal Ramadan 18 Feb 2026 — dapat disesuaikan.", "Estimated from Feb 18 Ramadan start — editable."),
        SpecialCalendarEvent("2026-03-20", "1 Syawal 1447 H — Idul Fitri (Muhammadiyah)", "1 Shawwal 1447 H — Eid al-Fitr (Muhammadiyah)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "1 Syawal 1447 H", "Bertepatan Cuti Bersama SKB; ditetapkan sebagai Idul Fitri menurut Maklumat PP Muhammadiyah.", "Coincides with SKB joint leave; Eid al-Fitr per PP Muhammadiyah Maklumat."),
        SpecialCalendarEvent("2026-05-18", "1 Zulhijah 1447 H (Muhammadiyah)", "1 Dhu al-Hijjah 1447 H (Muhammadiyah)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "1 Zulhijah 1447 H"),
        SpecialCalendarEvent("2026-05-26", "Hari Arafah (9 Zulhijah 1447 H)", "Day of Arafah (9 Dhu al-Hijjah 1447 H)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "9 Zulhijah 1447 H"),

        // === 2027: SKB 3 Menteri ===
        SpecialCalendarEvent("2027-01-05", "Isra Mikraj Nabi Muhammad SAW", "Isra and Mi'raj", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "27 Rajab 1448 H"),
        SpecialCalendarEvent("2027-02-05", "Cuti Bersama Tahun Baru Imlek", "Chinese New Year Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-02-06", "Tahun Baru Imlek 2578 Kongzili", "Chinese New Year 2578", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-03-08", "Hari Suci Nyepi (Saka 1949)", "Nyepi Day (Saka 1949)", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-03-09", "1 Syawal 1448 H — Idul Fitri (Muhammadiyah)", "1 Shawwal 1448 H — Eid al-Fitr (Muhammadiyah)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "1 Syawal 1448 H"),
        SpecialCalendarEvent("2027-03-10", "Hari Raya Idul Fitri 1448 H (Hari 1)", "Eid al-Fitr 1448 H (Day 1)", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "1 Syawal 1448 H (SKB)"),
        SpecialCalendarEvent("2027-03-11", "Hari Raya Idul Fitri 1448 H (Hari 2)", "Eid al-Fitr 1448 H (Day 2)", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "2 Syawal 1448 H (SKB)"),
        SpecialCalendarEvent("2027-03-12", "Cuti Bersama Idul Fitri 1448 H", "Eid al-Fitr Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-03-15", "Cuti Bersama Idul Fitri 1448 H", "Eid al-Fitr Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-03-25", "Cuti Bersama Wafat Yesus Kristus", "Good Friday Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-03-26", "Wafat Yesus Kristus (Jumat Agung)", "Good Friday", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-03-28", "Kebangkitan Yesus Kristus (Paskah)", "Easter Sunday", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-05-06", "Kenaikan Yesus Kristus", "Ascension Day", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-05-17", "Hari Raya Idul Adha 1448 H (SKB)", "Eid al-Adha 1448 H (SKB)", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "10 Zulhijah 1448 H (SKB)"),
        SpecialCalendarEvent("2027-05-18", "Cuti Bersama Idul Adha 1448 H", "Eid al-Adha Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-05-19", "Cuti Bersama Waisak 2571 BE", "Vesak Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-05-20", "Hari Raya Waisak 2571 BE", "Vesak Day 2571 BE", SpecialDayCategory.NATIONAL_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL),
        SpecialCalendarEvent("2027-06-06", "1 Muharram Tahun Baru Islam 1449 H", "Islamic New Year 1449 H", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "1 Muharram 1449 H"),
        SpecialCalendarEvent("2027-08-15", "Maulid Nabi Muhammad SAW", "Prophet's Birthday (Mawlid)", SpecialDayCategory.ISLAMIC_HOLIDAY, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.SKB_OFFICIAL, "12 Rabiulawal 1449 H"),
        SpecialCalendarEvent("2027-12-24", "Cuti Bersama Natal", "Christmas Joint Leave", SpecialDayCategory.JOINT_LEAVE, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.SKB_OFFICIAL),

        // === 2027: KHGT Muhammadiyah (1448 H) ===
        SpecialCalendarEvent("2027-02-08", "1 Ramadan 1448 H (Awal Puasa Muhammadiyah)", "1 Ramadan 1448 H (Muhammadiyah)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "1 Ramadan 1448 H"),
        SpecialCalendarEvent("2027-02-24", "Nuzulul Qur'an (17 Ramadan 1448 H)", "Nuzulul Qur'an (17 Ramadan 1448 H)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.ESTIMATED, "17 Ramadan 1448 H", "Perkiraan dari awal Ramadan 8 Feb 2027 — dapat disesuaikan.", "Estimated from Feb 8 Ramadan start — editable."),
        SpecialCalendarEvent("2027-05-15", "Hari Arafah (9 Zulhijah 1448 H)", "Day of Arafah (9 Dhu al-Hijjah 1448 H)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.OPEN_WITH_NOTICE, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "9 Zulhijah 1448 H"),
        SpecialCalendarEvent("2027-05-16", "Idul Adha 1448 H (KHGT Muhammadiyah)", "Eid al-Adha 1448 H (Muhammadiyah KHGT)", SpecialDayCategory.MUHAMMADIYAH_CALENDAR, CalendarDayOperationalMode.FULL_HOLIDAY, CalendarDaySource.MUHAMMADIYAH_MAKLUMAT, "10 Zulhijah 1448 H")
    )

    fun catalogEventsForYear(
        year: Int,
        syncConfig: CalendarSyncConfig = CalendarSyncConfig(),
        apiHolidayCache: Map<Int, CachedHolidayDocument> = GlobalHolidayCacheStore.documents.value
    ): List<SpecialCalendarEvent> {
        val yearPrefix = String.format(Locale.US, "%04d-", year)
        val combined = mutableListOf<SpecialCalendarEvent>()
        val cachedDoc = apiHolidayCache[year]?.takeIf { it.holidays.isNotEmpty() }

        FIXED_ANNUAL_EVENTS.forEach { spec ->
            val iso = String.format(Locale.US, "%04d-%02d-%02d", year, spec.month, spec.day)
            val event = SpecialCalendarEvent(
                dateIso = iso,
                titleId = spec.titleId,
                titleEn = spec.titleEn,
                category = spec.category,
                defaultMode = spec.defaultMode,
                source = CalendarDaySource.STATUTORY_FIXED,
                noteId = spec.noteId,
                noteEn = spec.noteEn
            )
            if (isEventEnabledBySync(event, syncConfig)) {
                combined.add(event)
            }
        }

        if (cachedDoc != null) {
            val providerNoteId = "Disinkronkan dari ${cachedDoc.providerDisplayLabel} (SKB 3 Menteri)."
            val providerNoteEn = "Synced from ${cachedDoc.providerDisplayLabel} (Official SKB)."
            cachedDoc.holidays
                .filter { it.date.startsWith(yearPrefix) }
                .forEach { entry ->
                    val category = when {
                        entry.isJointLeave -> SpecialDayCategory.JOINT_LEAVE
                        isIslamicHolidayName(entry.name) -> SpecialDayCategory.ISLAMIC_HOLIDAY
                        else -> SpecialDayCategory.NATIONAL_HOLIDAY
                    }
                    val mode = if (entry.isJointLeave) {
                        syncConfig.sanitizedDefaultJointLeaveMode
                    } else {
                        CalendarDayOperationalMode.FULL_HOLIDAY
                    }
                    val event = SpecialCalendarEvent(
                        dateIso = entry.date,
                        titleId = entry.name,
                        titleEn = entry.name,
                        category = category,
                        defaultMode = mode,
                        source = CalendarDaySource.SKB_OFFICIAL,
                        noteId = providerNoteId,
                        noteEn = providerNoteEn
                    )
                    if (!isEventEnabledBySync(event, syncConfig)) return@forEach
                    val duplicateFixed = combined.any {
                        it.dateIso == event.dateIso &&
                            isSimilarEventTitle(it.titleId, event.titleId) &&
                            it.source == CalendarDaySource.STATUTORY_FIXED
                    }
                    if (!duplicateFixed) {
                        combined.add(event)
                    }
                }
        }

        DATED_CATALOG_EVENTS.asSequence()
            .filter { it.dateIso.startsWith(yearPrefix) }
            // Bila cache API resmi tersedia untuk tahun ini, ganti entri SKB statis dengan cache live,
            // sambil tetap mempertahankan kalender Muhammadiyah/KHGT & perkiraan.
            .filter { cachedDoc == null || it.source != CalendarDaySource.SKB_OFFICIAL }
            .filter { isEventEnabledBySync(it, syncConfig) }
            .forEach { raw ->
                val adjusted = if (raw.category == SpecialDayCategory.JOINT_LEAVE) {
                    raw.copy(defaultMode = syncConfig.sanitizedDefaultJointLeaveMode)
                } else {
                    raw
                }
                val duplicate = combined.any {
                    it.dateIso == adjusted.dateIso &&
                        isSimilarEventTitle(it.titleId, adjusted.titleId)
                }
                if (!duplicate) {
                    combined.add(adjusted)
                }
            }

        return combined.sortedWith(
            compareBy<SpecialCalendarEvent> { it.dateIso }
                .thenByDescending { modePriority(it.defaultMode) }
                .thenBy { it.titleId.lowercase() }
        )
    }

    fun allResolvedDaysForYear(
        year: Int,
        policy: SystemOperationalPolicy,
        kbmExclusions: List<KbmExclusion> = emptyList(),
        labId: String = "ALL",
        majorId: String? = null,
        majorCode: String? = null,
        apiHolidayCache: Map<Int, CachedHolidayDocument> = GlobalHolidayCacheStore.documents.value
    ): List<ResolvedCalendarDay> {
        val yearPrefix = String.format(Locale.US, "%04d-", year)
        val dateSet = sortedSetOf<String>()
        catalogEventsForYear(year, policy.calendarSyncConfig, apiHolidayCache).forEach { dateSet.add(it.dateIso) }
        policy.holidays.filter { it.dateIso.startsWith(yearPrefix) }.forEach { dateSet.add(it.dateIso) }
        policy.specialDayOverrides.filter { it.dateIso.startsWith(yearPrefix) }.forEach { dateSet.add(it.dateIso) }
        return dateSet.map { iso ->
            resolveDay(
                isoDate = iso,
                policy = policy,
                kbmExclusions = kbmExclusions,
                labId = labId,
                majorId = majorId,
                majorCode = majorCode,
                apiHolidayCache = apiHolidayCache
            )
        }
    }

    fun resolveDay(
        isoDate: String,
        policy: SystemOperationalPolicy,
        kbmExclusions: List<KbmExclusion> = emptyList(),
        labId: String = "ALL",
        majorId: String? = null,
        majorCode: String? = null,
        apiHolidayCache: Map<Int, CachedHolidayDocument> = GlobalHolidayCacheStore.documents.value
    ): ResolvedCalendarDay {
        val cleanIso = isoDate.trim()
        if (!DATE_ISO_REGEX.matches(cleanIso)) {
            return ResolvedCalendarDay(isoDate = cleanIso, mode = CalendarDayOperationalMode.NORMAL)
        }
        val year = cleanIso.substring(0, 4).toIntOrNull()
            ?: return ResolvedCalendarDay(isoDate = cleanIso, mode = CalendarDayOperationalMode.NORMAL)

        val syncConfig = policy.calendarSyncConfig
        val override = policy.specialDayOverrides.firstOrNull { it.dateIso.trim() == cleanIso }
        val legacyHoliday = policy.holidays.firstOrNull { it.dateIso.trim() == cleanIso }
        val matchedExclusion = if (kbmExclusions.isEmpty()) null else {
            ScheduleTimeUtils.findMatchingKbmExclusion(
                isoDate = cleanIso,
                labId = labId,
                exclusions = kbmExclusions,
                majorId = majorId,
                majorCode = majorCode
            )
        }

        val catalogMatches = catalogEventsForYear(year, syncConfig, apiHolidayCache).filter { it.dateIso == cleanIso }
        val events = mutableListOf<SpecialCalendarEvent>()

        if (override != null && override.hidden) {
            // Hidden suppresses catalog warnings & legacy holiday on this date unless KBM exclusion applies
            if (matchedExclusion != null) {
                return ResolvedCalendarDay(
                    isoDate = cleanIso,
                    mode = CalendarDayOperationalMode.NO_KBM_OPEN,
                    events = emptyList(),
                    primaryEvent = null,
                    isOverridden = true,
                    hasKbmExclusionRule = true,
                    kbmExclusionTitle = matchedExclusion.title,
                    blockReasonId = "Tanpa KBM (${matchedExclusion.title})",
                    blockReasonEn = "No-KBM (${matchedExclusion.title})"
                )
            }
            return ResolvedCalendarDay(
                isoDate = cleanIso,
                mode = CalendarDayOperationalMode.NORMAL,
                isOverridden = true
            )
        }

        events.addAll(catalogMatches)

        if (legacyHoliday != null) {
            val cleanLegacyLabel = legacyHoliday.label.trim().ifBlank { cleanIso }
            val duplicate = events.any { it.titleId.equals(cleanLegacyLabel, ignoreCase = true) }
            if (!duplicate) {
                events.add(
                    SpecialCalendarEvent(
                        dateIso = cleanIso,
                        titleId = cleanLegacyLabel,
                        titleEn = cleanLegacyLabel,
                        category = SpecialDayCategory.SCHOOL_CUSTOM,
                        defaultMode = CalendarDayOperationalMode.FULL_HOLIDAY,
                        source = CalendarDaySource.SCHOOL_MANUAL
                    )
                )
            }
        }

        if (override != null) {
            val labelOverride = override.customLabel.trim()
            if (labelOverride.isNotBlank() && events.none { it.titleId.equals(labelOverride, ignoreCase = true) }) {
                events.add(
                    0,
                    SpecialCalendarEvent(
                        dateIso = cleanIso,
                        titleId = labelOverride,
                        titleEn = labelOverride,
                        category = SpecialDayCategory.SCHOOL_CUSTOM,
                        defaultMode = override.mode,
                        source = CalendarDaySource.SCHOOL_MANUAL,
                        isManualOverride = true
                    )
                )
            } else if (events.isNotEmpty()) {
                val updatedFirst = events[0].copy(
                    defaultMode = override.mode,
                    isManualOverride = true
                )
                events[0] = updatedFirst
            } else {
                val fallback = "Hari Khusus Sekolah"
                events.add(
                    SpecialCalendarEvent(
                        dateIso = cleanIso,
                        titleId = fallback,
                        titleEn = "Custom School Day",
                        category = SpecialDayCategory.SCHOOL_CUSTOM,
                        defaultMode = override.mode,
                        source = CalendarDaySource.SCHOOL_MANUAL,
                        isManualOverride = true
                    )
                )
            }
        }

        val primaryEvent = events.maxByOrNull { event ->
            (if (event.isManualOverride) 10 else 0) + modePriority(event.defaultMode)
        }

        // Priority resolution:
        // 1. Manual per-date override (unless NO_KBM exclusion applies on an OPEN override)
        // 2. Active Tanpa KBM exclusion rule (if no FULL_HOLIDAY override)
        // 3. Legacy manual LabHoliday (FULL_HOLIDAY)
        // 4. Highest-priority built-in catalog event
        val resolvedMode: CalendarDayOperationalMode = when {
            override != null -> {
                if (override.mode == CalendarDayOperationalMode.OPEN_WITH_NOTICE && matchedExclusion != null) {
                    CalendarDayOperationalMode.NO_KBM_OPEN
                } else {
                    override.mode
                }
            }
            legacyHoliday != null -> CalendarDayOperationalMode.FULL_HOLIDAY
            matchedExclusion != null && primaryEvent?.defaultMode != CalendarDayOperationalMode.FULL_HOLIDAY ->
                CalendarDayOperationalMode.NO_KBM_OPEN
            primaryEvent != null -> primaryEvent.defaultMode
            else -> CalendarDayOperationalMode.NORMAL
        }

        val titleId = primaryEvent?.titleId.orEmpty().ifBlank { matchedExclusion?.title.orEmpty() }
        val titleEn = primaryEvent?.titleEn.orEmpty().ifBlank { matchedExclusion?.title.orEmpty() }

        val reasonId = when (resolvedMode) {
            CalendarDayOperationalMode.FULL_HOLIDAY -> "Libur Penuh ($titleId)"
            CalendarDayOperationalMode.NO_KBM_OPEN -> if (matchedExclusion != null) {
                "Tanpa KBM (${matchedExclusion.title})"
            } else {
                "Masuk Tanpa KBM ($titleId)"
            }
            CalendarDayOperationalMode.OPEN_WITH_NOTICE -> "$titleId • Tetap Masuk"
            CalendarDayOperationalMode.NORMAL -> ""
        }
        val reasonEn = when (resolvedMode) {
            CalendarDayOperationalMode.FULL_HOLIDAY -> "Full Holiday ($titleEn)"
            CalendarDayOperationalMode.NO_KBM_OPEN -> if (matchedExclusion != null) {
                "No-KBM (${matchedExclusion.title})"
            } else {
                "Open without KBM ($titleEn)"
            }
            CalendarDayOperationalMode.OPEN_WITH_NOTICE -> "$titleEn • Open"
            CalendarDayOperationalMode.NORMAL -> ""
        }

        return ResolvedCalendarDay(
            isoDate = cleanIso,
            mode = resolvedMode,
            events = events,
            primaryEvent = primaryEvent,
            isOverridden = override != null,
            hasKbmExclusionRule = matchedExclusion != null,
            kbmExclusionTitle = matchedExclusion?.title.orEmpty(),
            blockReasonId = reasonId,
            blockReasonEn = reasonEn
        )
    }

    fun isFullHolidayForQuietHours(
        isoDate: String,
        policy: SystemOperationalPolicy
    ): Boolean = resolveDay(isoDate = isoDate, policy = policy).silencesNotifications

    fun effectiveHolidaysPreview(
        policy: SystemOperationalPolicy,
        year: Int
    ): List<LabHoliday> = allResolvedDaysForYear(year = year, policy = policy)
        .filter { it.blocksOperations }
        .map { LabHoliday(it.isoDate, it.primaryEvent?.titleId.orEmpty().ifBlank { it.isoDate }) }

    private fun isEventEnabledBySync(
        event: SpecialCalendarEvent,
        config: CalendarSyncConfig
    ): Boolean = when (event.category) {
        SpecialDayCategory.NATIONAL_HOLIDAY -> config.syncNationalHolidays
        SpecialDayCategory.JOINT_LEAVE -> config.syncJointLeave
        SpecialDayCategory.NATIONAL_OBSERVANCE -> config.syncObservances
        SpecialDayCategory.ISLAMIC_HOLIDAY -> config.syncNationalHolidays || config.syncMuhammadiyahCalendar
        SpecialDayCategory.MUHAMMADIYAH_CALENDAR -> config.syncMuhammadiyahCalendar
        SpecialDayCategory.SCHOOL_CUSTOM -> true
    }

    private fun modePriority(mode: CalendarDayOperationalMode): Int = when (mode) {
        CalendarDayOperationalMode.FULL_HOLIDAY -> 3
        CalendarDayOperationalMode.NO_KBM_OPEN -> 2
        CalendarDayOperationalMode.OPEN_WITH_NOTICE -> 1
        CalendarDayOperationalMode.NORMAL -> 0
    }

    private fun isIslamicHolidayName(name: String): Boolean {
        val lower = name.lowercase(Locale.ROOT)
        return lower.contains("idul fitri") ||
            lower.contains("idul adha") ||
            lower.contains("isra") ||
            lower.contains("maulid") ||
            lower.contains("muharram") ||
            lower.contains("tahun baru islam") ||
            lower.contains("ramadan")
    }

    private fun isSimilarEventTitle(a: String, b: String): Boolean {
        val na = a.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
        val nb = b.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), " ").trim()
        if (na == nb) return true
        if (na.contains("tahun baru") && na.contains("masehi") && nb.contains("tahun baru") && nb.contains("masehi")) return true
        if (na.contains("buruh") && nb.contains("buruh")) return true
        if (na.contains("kemerdekaan") && nb.contains("kemerdekaan")) return true
        if (na.contains("natal") && nb.contains("natal") && !na.contains("cuti") && !nb.contains("cuti")) return true
        return false
    }

    private val DATE_ISO_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
}
