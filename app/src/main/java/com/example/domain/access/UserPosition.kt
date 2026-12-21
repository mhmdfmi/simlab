package com.example.domain.access

import java.util.Locale

/**
 * Single source of truth for standardized user positions (`jabatan`) used across
 * user management dropdowns, profile locking, submission headers, and signatures.
 */
object UserPosition {
    const val STAFF_LAB = "Staff Lab"
    const val KEPALA_LABORATORIUM = "Kepala Laboratorium"
    const val KEPALA_PROGRAM = "Kepala Program"

    val ALL_OPTIONS: List<String> = listOf(
        STAFF_LAB,
        KEPALA_LABORATORIUM,
        KEPALA_PROGRAM
    )

    /**
     * Normalizes legacy or free-text position values into one of the 3 canonical options.
     * Returns empty string when [raw] is blank.
     */
    fun normalizeOrBlank(raw: String?): String {
        val clean = raw.orEmpty().trim()
        if (clean.isBlank()) return ""
        val lower = clean.lowercase(Locale.ROOT)
        return when {
            lower == "kepala program" ||
                lower.contains("kaprog") ||
                lower.contains("kepala program") ||
                lower.contains("ketua program") -> KEPALA_PROGRAM

            lower == "kepala laboratorium" ||
                lower.contains("kepala lab") ||
                lower.contains("kalab") ||
                lower.contains("head of lab") -> KEPALA_LABORATORIUM

            lower == "staff lab" ||
                lower.contains("staf") ||
                lower.contains("staff") ||
                lower.contains("pengelola") ||
                lower.contains("teknisi") ||
                lower.contains("laboran") -> STAFF_LAB

            else -> clean
        }
    }

    /**
     * Normalizes [raw] into one of the 3 exact dropdown options (defaults to [STAFF_LAB]
     * if blank or unrecognized legacy text).
     */
    fun normalizeCanonical(raw: String?): String {
        return when (normalizeOrBlank(raw)) {
            KEPALA_PROGRAM -> KEPALA_PROGRAM
            KEPALA_LABORATORIUM -> KEPALA_LABORATORIUM
            else -> STAFF_LAB
        }
    }

    fun isKepalaLaboratorium(raw: String?): Boolean =
        normalizeOrBlank(raw) == KEPALA_LABORATORIUM

    fun isKepalaProgram(raw: String?): Boolean =
        normalizeOrBlank(raw) == KEPALA_PROGRAM

    /**
     * Formats a user's position strictly for submission reports & signature blocks:
     * - `Staff Lab`
     * - `Kepala Laboratorium`
     * - `Kepala Program <MAJOR_CODE>` (when majorCode is provided and not ALL/GLOBAL)
     */
    fun formatForReport(rawPosition: String?, majorCode: String? = null): String {
        val canonical = normalizeCanonical(rawPosition)
        if (canonical != KEPALA_PROGRAM) return canonical
        val cleanMajor = majorCode.orEmpty().trim().uppercase(Locale.ROOT)
        return if (cleanMajor.isNotBlank() && cleanMajor != "ALL" && cleanMajor != "GLOBAL" && cleanMajor != "UMUM") {
            "$KEPALA_PROGRAM $cleanMajor"
        } else {
            KEPALA_PROGRAM
        }
    }
}
