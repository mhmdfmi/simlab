package com.example.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo

class SystemGeneralInfoTest {

    @Test
    fun timeZoneDisplayAndShortZoneTag_matchAllSupportedIndonesianZones() {
        val wib = SystemGeneralInfo(timeZoneId = "Asia/Jakarta")
        assertEquals("WIB (UTC+7)", wib.timeZoneDisplay)
        assertEquals("WIB", wib.shortZoneTag)

        val wita = SystemGeneralInfo(timeZoneId = "Asia/Makassar")
        assertEquals("WITA (UTC+8)", wita.timeZoneDisplay)
        assertEquals("WITA", wita.shortZoneTag)

        val wit = SystemGeneralInfo(timeZoneId = "Asia/Jayapura")
        assertEquals("WIT (UTC+9)", wit.timeZoneDisplay)
        assertEquals("WIT", wit.shortZoneTag)

        val fallback = SystemGeneralInfo(timeZoneId = "Invalid/Zone")
        assertEquals("WIB (UTC+7)", fallback.timeZoneDisplay)
        assertEquals("WIB", fallback.shortZoneTag)
    }

    @Test
    fun formatTimestampInZone_formatsCorrectHourOffsetPerTimeZone() {
        // 2026-07-15 05:30:00 UTC -> 12:30 WIB, 13:30 WITA, 14:30 WIT
        val utcMs = 1784093400000L

        val wibFormatted = SystemConfigRepository.formatTimestampInZone(utcMs, "Asia/Jakarta")
        val witaFormatted = SystemConfigRepository.formatTimestampInZone(utcMs, "Asia/Makassar")
        val witFormatted = SystemConfigRepository.formatTimestampInZone(utcMs, "Asia/Jayapura")

        assertTrue(wibFormatted.endsWith("WIB"))
        assertTrue(wibFormatted.contains("12:30"))

        assertTrue(witaFormatted.endsWith("WITA"))
        assertTrue(witaFormatted.contains("13:30"))

        assertTrue(witFormatted.endsWith("WIT"))
        assertTrue(witFormatted.contains("14:30"))

        assertEquals("Belum tercatat", SystemConfigRepository.formatTimestampInZone(0L, "Asia/Jakarta"))
    }
}
