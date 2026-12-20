package com.example.domain.shared

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Representasi 1 hari libur / cuti bersama yang dinormalisasi dari dokumen
 * Firestore `holidays_cache/{YEAR}`.
 */
data class CachedHolidayEntry(
    val date: String = "",
    val name: String = "",
    val isJointLeave: Boolean = false
)

/**
 * Representasi 1 dokumen cache tahunan dari Firestore (`holidays_cache/{YEAR}`),
 * hemat kuota Firebase Spark (1 read / 1 write per tahun).
 */
data class CachedHolidayDocument(
    val year: Int = 0,
    val provider: String = "apiindonesia",
    val updatedAt: String = "",
    val holidays: List<CachedHolidayEntry> = emptyList(),
    val cacheStatus: String = "fresh",
    val warning: String = ""
) {
    val providerDisplayLabel: String
        get() = when (provider.lowercase(Locale.ROOT)) {
            "apiindonesia" -> "API Indonesia"
            "glianalabs" -> "GlianaAI"
            else -> provider.ifBlank { "API SKB" }
        }
}

/**
 * Pembatas tahun resmi SIMLAB (mengikuti zona waktu WIB / Asia/Jakarta agar selaras dengan server).
 * Semua input kalender dikunci hanya pada [currentYear, currentYear + 1].
 */
object SchoolCalendarYearBounds {
    const val WIB_TIME_ZONE_ID = "Asia/Jakarta"
    private val ISO_REGEX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")

    fun currentYearWib(): Int =
        Calendar.getInstance(TimeZone.getTimeZone(WIB_TIME_ZONE_ID)).get(Calendar.YEAR)

    fun allowedYears(referenceYear: Int = currentYearWib()): List<Int> =
        listOf(referenceYear, referenceYear + 1)

    fun minYearMonth(referenceYear: Int = currentYearWib()): Pair<Int, Int> =
        referenceYear to 0

    fun maxYearMonth(referenceYear: Int = currentYearWib()): Pair<Int, Int> =
        (referenceYear + 1) to 11

    fun isYearAllowed(year: Int, referenceYear: Int = currentYearWib()): Boolean =
        year in referenceYear..(referenceYear + 1)

    fun isYearMonthAllowed(year: Int, monthZeroBased: Int, referenceYear: Int = currentYearWib()): Boolean {
        if (!isYearAllowed(year, referenceYear)) return false
        return monthZeroBased in 0..11
    }

    fun isDateIsoAllowed(isoDate: String, referenceYear: Int = currentYearWib()): Boolean {
        val match = ISO_REGEX.matchEntire(isoDate.trim()) ?: return false
        val year = match.groupValues[1].toIntOrNull() ?: return false
        val month = match.groupValues[2].toIntOrNull() ?: return false
        val day = match.groupValues[3].toIntOrNull() ?: return false
        if (!isYearAllowed(year, referenceYear)) return false
        if (month !in 1..12 || day !in 1..31) return false
        val cal = Calendar.getInstance(TimeZone.getTimeZone(WIB_TIME_ZONE_ID)).apply {
            isLenient = false
            clear()
            set(year, month - 1, day)
        }
        return runCatching {
            cal.get(Calendar.YEAR) == year &&
                cal.get(Calendar.MONTH) == month - 1 &&
                cal.get(Calendar.DAY_OF_MONTH) == day
        }.getOrDefault(false)
    }

    fun clampYearMonth(
        year: Int,
        monthZeroBased: Int,
        referenceYear: Int = currentYearWib()
    ): Pair<Int, Int> {
        val total = year * 12 + monthZeroBased
        val minTotal = referenceYear * 12
        val maxTotal = (referenceYear + 1) * 12 + 11
        val clamped = total.coerceIn(minTotal, maxTotal)
        return (clamped / 12) to (clamped % 12)
    }

    fun clampIsoDate(
        isoDate: String,
        referenceYear: Int = currentYearWib()
    ): String {
        val trimmed = isoDate.trim()
        val match = ISO_REGEX.matchEntire(trimmed) ?: return String.format(Locale.US, "%04d-01-01", referenceYear)
        val year = match.groupValues[1].toIntOrNull() ?: referenceYear
        if (year < referenceYear) {
            return String.format(Locale.US, "%04d-01-01", referenceYear)
        }
        if (year > referenceYear + 1) {
            return String.format(Locale.US, "%04d-12-31", referenceYear + 1)
        }
        return trimmed
    }

    fun isCacheOlderThanDays(updatedAtIso: String, maxAgeDays: Long = 7L, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (updatedAtIso.isBlank()) return true
        val parsedMs = runCatching { java.time.Instant.parse(updatedAtIso).toEpochMilli() }.getOrNull()
            ?: return true
        val ageMs = nowMs - parsedMs
        if (ageMs < 0L) return true
        return ageMs >= maxAgeDays * 24L * 60L * 60L * 1000L
    }
}

/**
 * Penyimpan in-memory ringan untuk dokumen `holidays_cache/{YEAR}` aktif
 * agar seluruh resolver, modal pemilih tanggal, jadwal, dan laporan otomatis
 * memakai data terbaru tanpa extra Firestore reads.
 */
object GlobalHolidayCacheStore {
    private val _documents = MutableStateFlow<Map<Int, CachedHolidayDocument>>(emptyMap())
    val documents: StateFlow<Map<Int, CachedHolidayDocument>> = _documents.asStateFlow()

    fun replaceAll(docs: Map<Int, CachedHolidayDocument>) {
        val allowed = SchoolCalendarYearBounds.allowedYears().toSet()
        _documents.value = docs.filterKeys { it in allowed }
    }

    fun upsert(doc: CachedHolidayDocument) {
        if (!SchoolCalendarYearBounds.isYearAllowed(doc.year)) return
        _documents.value = _documents.value + (doc.year to doc)
    }

    fun clearForTests() {
        _documents.value = emptyMap()
    }
}
