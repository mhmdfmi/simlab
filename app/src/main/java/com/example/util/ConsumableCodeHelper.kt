package com.example.util

import java.text.Normalizer

/**
 * Generator & validator kode pintar untuk Bahan Habis Pakai (`BHP-[NAMA UPPERCASE]`).
 * Mendukung auto-generate saat user mengetik nama barang serta tetap mengizinkan
 * penyesuaian manual selama selalu diawali prefiks `BHP`.
 */
object ConsumableCodeHelper {
    const val PREFIX = "BHP"
    const val PREFIX_HYPHEN = "BHP-"
    private const val MAX_CODE_LEN = 48

    /**
     * Menghasilkan kode `BHP-<NAMA>` dari nama item secara pintar.
     * Contoh: "rj45" -> "BHP-RJ45", "Kabel UTP Cat 6" -> "BHP-KABEL-UTP-CAT-6".
     * Jika nama kosong/hanya simbol, mengembalikan string kosong.
     */
    fun generateCodeFromName(rawName: String): String {
        val cleanToken = sanitizeToken(rawName)
        if (cleanToken.isBlank()) return ""
        val withoutDuplicatePrefix = if (cleanToken == PREFIX) {
            ""
        } else if (cleanToken.startsWith(PREFIX_HYPHEN)) {
            cleanToken.removePrefix(PREFIX_HYPHEN).trim('-')
        } else {
            cleanToken
        }
        if (withoutDuplicatePrefix.isBlank()) return ""
        val maxBodyLen = (MAX_CODE_LEN - PREFIX_HYPHEN.length).coerceAtLeast(1)
        val clipped = withoutDuplicatePrefix.take(maxBodyLen).trimEnd('-')
        return if (clipped.isBlank()) "" else "$PREFIX_HYPHEN$clipped"
    }

    /**
     * Memastikan kode manual yang disimpan tetap diawali `BHP`.
     */
    fun ensureBhpPrefix(rawCode: String, fallbackName: String = ""): String {
        val normalized = Normalizer.normalize(rawCode.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .uppercase()
            .replace(Regex("[^A-Z0-9\\-_]+"), "-")
            .replace(Regex("-{2,}"), "-")
            .trim('-')

        if (normalized.isBlank()) {
            return generateCodeFromName(fallbackName)
        }
        return when {
            normalized.startsWith(PREFIX_HYPHEN) -> normalized.take(MAX_CODE_LEN)
            normalized == PREFIX -> {
                val generated = generateCodeFromName(fallbackName)
                generated.ifBlank { PREFIX }
            }
            normalized.startsWith(PREFIX) -> normalized.take(MAX_CODE_LEN)
            else -> "$PREFIX_HYPHEN$normalized".take(MAX_CODE_LEN)
        }
    }

    /**
     * Menghasilkan kode unik di dalam satu lab dengan menambahkan akhiran `-2`, `-3`, dst.
     * jika kode dasar sudah digunakan oleh item lain.
     */
    fun resolveUniqueCode(
        rawCode: String,
        existingCodes: Collection<String>,
        fallbackName: String = ""
    ): String {
        val base = ensureBhpPrefix(rawCode, fallbackName)
        if (base.isBlank()) return ""
        val used = existingCodes
            .map { it.trim().uppercase() }
            .filter { it.isNotBlank() }
            .toSet()
        if (base.uppercase() !in used) return base

        var seq = 2
        while (true) {
            val suffix = "-$seq"
            val maxBaseLen = (MAX_CODE_LEN - suffix.length).coerceAtLeast(PREFIX.length)
            val candidate = "${base.take(maxBaseLen).trimEnd('-')}$suffix"
            if (candidate.uppercase() !in used) {
                return candidate
            }
            seq++
        }
    }

    private fun sanitizeToken(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return decomposed
            .uppercase()
            .replace(Regex("[^A-Z0-9]+"), "-")
            .replace(Regex("-{2,}"), "-")
            .trim('-')
    }
}
