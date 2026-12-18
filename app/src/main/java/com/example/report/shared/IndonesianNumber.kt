package com.example.report.shared

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object IndonesianNumber {
    private val ID_LOCALE: Locale = Locale.forLanguageTag("id-ID")
    private val BASIC_WORDS = arrayOf(
        "", "satu", "dua", "tiga", "empat", "lima",
        "enam", "tujuh", "delapan", "sembilan", "sepuluh", "sebelas"
    )
    private val MONTH_NAMES = arrayOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )
    private val SHORT_MONTH_NAMES = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )
    private val ROMAN_MONTHS = arrayOf(
        "I", "II", "III", "IV", "V", "VI",
        "VII", "VIII", "IX", "X", "XI", "XII"
    )

    fun terbilang(n: Long): String {
        if (n == 0L) return "nol"
        if (n < 0L) {
            return if (n == Long.MIN_VALUE) {
                "minus sembilan kuintiliun"
            } else {
                "minus ${terbilang(-n)}"
            }
        }
        return convertPositive(n).trim().replace(Regex("\\s+"), " ")
    }

    private fun convertPositive(n: Long): String = when {
        n < 12L -> BASIC_WORDS[n.toInt()]
        n < 20L -> "${convertPositive(n - 10L)} belas"
        n < 100L -> "${convertPositive(n / 10L)} puluh ${convertPositive(n % 10L)}"
        n < 200L -> "seratus ${convertPositive(n - 100L)}"
        n < 1_000L -> "${convertPositive(n / 100L)} ratus ${convertPositive(n % 100L)}"
        n < 2_000L -> "seribu ${convertPositive(n - 1_000L)}"
        n < 1_000_000L -> "${convertPositive(n / 1_000L)} ribu ${convertPositive(n % 1_000L)}"
        n < 1_000_000_000L -> "${convertPositive(n / 1_000_000L)} juta ${convertPositive(n % 1_000_000L)}"
        n < 1_000_000_000_000L -> "${convertPositive(n / 1_000_000_000L)} miliar ${convertPositive(n % 1_000_000_000L)}"
        else -> "${convertPositive(n / 1_000_000_000_000L)} triliun ${convertPositive(n % 1_000_000_000_000L)}"
    }

    fun formatRupiah(amount: Long): String {
        val formatter = NumberFormat.getIntegerInstance(ID_LOCALE)
        return formatter.format(amount)
    }

    fun formatPercent(part: Int, total: Int): String {
        if (total <= 0) return "0,0%"
        val pct = (part.toDouble() * 100.0) / total.toDouble()
        return String.format(Locale.US, "%.1f", pct).replace('.', ',') + "%"
    }

    fun formatTanggalPanjang(epochMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        if (epochMs <= 0L) return "-"
        val cal = Calendar.getInstance(resolveTimeZone(timeZoneId)).apply { timeInMillis = epochMs }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = MONTH_NAMES[cal.get(Calendar.MONTH).coerceIn(0, 11)]
        val year = cal.get(Calendar.YEAR)
        return "$day $month $year"
    }

    fun formatTanggalPendek(epochMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        if (epochMs <= 0L) return "-"
        val cal = Calendar.getInstance(resolveTimeZone(timeZoneId)).apply { timeInMillis = epochMs }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val paddedDay = if (day < 10) "0$day" else "$day"
        val month = SHORT_MONTH_NAMES[cal.get(Calendar.MONTH).coerceIn(0, 11)]
        val year = cal.get(Calendar.YEAR)
        return "$paddedDay $month $year"
    }

    fun formatDateTimeWib(epochMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        if (epochMs <= 0L) return "-"
        val tz = resolveTimeZone(timeZoneId)
        val cal = Calendar.getInstance(tz).apply { timeInMillis = epochMs }
        val dateStr = formatTanggalPendek(epochMs, timeZoneId)
        val hour = cal.get(Calendar.HOUR_OF_DAY).toString().padStart(2, '0')
        val min = cal.get(Calendar.MINUTE).toString().padStart(2, '0')
        val zoneTag = when (tz.id) {
            "Asia/Makassar" -> "WITA"
            "Asia/Jayapura" -> "WIT"
            else -> "WIB"
        }
        return "$dateStr $hour:$min $zoneTag"
    }

    fun formatDocNoTimestamp(epochMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val sdf = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).apply {
            timeZone = resolveTimeZone(timeZoneId)
        }
        return sdf.format(Date(epochMs))
    }

    fun formatFileDate(epochMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val sdf = SimpleDateFormat("yyyyMMdd", Locale.US).apply {
            timeZone = resolveTimeZone(timeZoneId)
        }
        return sdf.format(Date(epochMs))
    }

    fun romawi(month1To12: Int): String =
        ROMAN_MONTHS[(month1To12 - 1).coerceIn(0, 11)]

    fun cityPart(signLocationCity: String): String {
        val raw = signLocationCity.trim()
        if (raw.isBlank()) return "Cileungsi"
        return raw.substringBefore(',').trim().ifBlank { raw }
    }

    fun compareNatural(a: String, b: String): Int {
        val s1 = a.trim().lowercase()
        val s2 = b.trim().lowercase()
        var i1 = 0
        var i2 = 0
        while (i1 < s1.length && i2 < s2.length) {
            val c1 = s1[i1]
            val c2 = s2[i2]
            if (c1.isDigit() && c2.isDigit()) {
                var end1 = i1
                while (end1 < s1.length && s1[end1].isDigit()) end1++
                var end2 = i2
                while (end2 < s2.length && s2[end2].isDigit()) end2++
                val num1 = s1.substring(i1, end1).toBigInteger()
                val num2 = s2.substring(i2, end2).toBigInteger()
                val cmp = num1.compareTo(num2)
                if (cmp != 0) return cmp
                // tie-breaker on leading zero count
                val lenCmp = (end1 - i1).compareTo(end2 - i2)
                if (lenCmp != 0) return lenCmp
                i1 = end1
                i2 = end2
            } else {
                val cmp = c1.compareTo(c2)
                if (cmp != 0) return cmp
                i1++
                i2++
            }
        }
        return s1.length.compareTo(s2.length)
    }

    private fun resolveTimeZone(timeZoneId: String): TimeZone =
        TimeZone.getTimeZone(timeZoneId.ifBlank { "Asia/Jakarta" })
}
