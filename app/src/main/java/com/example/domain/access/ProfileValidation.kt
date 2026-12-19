package com.example.domain.access

/**
 * Shared profile validation & input sanitization rules mirrored strictly on
 * vercel-push-backend/lib/profile-validation.js.
 */
object ProfileValidation {

    const val MIN_NAME_LENGTH = 3
    const val MAX_NAME_LENGTH = 120
    const val MIN_PHONE_DIGITS = 10
    const val MAX_PHONE_DIGITS = 15
    const val MIN_NIP_DIGITS = 5
    const val MAX_NIP_LENGTH = 30
    const val MAX_POSITION_LENGTH = 100
    const val MAX_ADDRESS_LENGTH = 240

    private val AUTO_USERNAME_REGEX = Regex("^SLB-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}$")
    private val DANGEROUS_CHARS_REGEX = Regex("[<>\\{\\};\\u0000-\\u001F\\u007F]")
    private val VALID_NAME_REGEX = Regex("^[\\p{L}][\\p{L}\\s.'\\-,]*$")
    private val VALID_NIP_REGEX = Regex("^[0-9][0-9\\s.\\-]*$")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val PHONE_ALLOWED_STRIP_REGEX = Regex("[\\s\\-.()]")

    data class SanitizedProfile(
        val name: String,
        val phone: String,
        val nipNim: String,
        val position: String,
        val address: String
    )

    sealed class ValidationResult {
        data class Valid(val profile: SanitizedProfile) : ValidationResult()
        data class Invalid(
            val nameError: String? = null,
            val phoneError: String? = null,
            val nipNimError: String? = null,
            val positionError: String? = null,
            val addressError: String? = null
        ) : ValidationResult() {
            val firstError: String
                get() = nameError ?: phoneError ?: nipNimError ?: positionError ?: addressError
                    ?: "Data profil tidak valid."
        }
    }

    fun isValidAutoUsername(raw: String?): Boolean =
        AUTO_USERNAME_REGEX.matches(raw.orEmpty().trim().uppercase())

    fun sanitizePlainText(raw: String?, maxLen: Int): String {
        return raw.orEmpty()
            .replace(DANGEROUS_CHARS_REGEX, "")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .take(maxLen)
    }

    fun containsDangerousInput(raw: String?): Boolean =
        DANGEROUS_CHARS_REGEX.containsMatchIn(raw.orEmpty())

    fun validateName(raw: String?, isEnglish: Boolean = false): Pair<String, String?> {
        val source = raw.orEmpty()
        if (containsDangerousInput(source)) {
            return "" to if (isEnglish) {
                "Full name contains disallowed characters."
            } else {
                "Nama lengkap mengandung karakter yang tidak diizinkan."
            }
        }
        val clean = sanitizePlainText(source, MAX_NAME_LENGTH)
        if (clean.length < MIN_NAME_LENGTH) {
            return clean to if (isEnglish) {
                "Full name is required (at least $MIN_NAME_LENGTH characters)."
            } else {
                "Nama lengkap wajib diisi (minimal $MIN_NAME_LENGTH karakter)."
            }
        }
        if (!VALID_NAME_REGEX.matches(clean)) {
            return clean to if (isEnglish) {
                "Full name may only contain letters, spaces, and standard punctuation (. ' - ,)."
            } else {
                "Nama lengkap hanya boleh berisi huruf, spasi, dan tanda baca wajar (. ' - ,)."
            }
        }
        return clean to null
    }

    fun validateWhatsApp(raw: String?, isEnglish: Boolean = false): Pair<String, String?> {
        val source = raw.orEmpty().trim()
        if (source.isBlank()) {
            return "" to if (isEnglish) {
                "WhatsApp contact number is required."
            } else {
                "Nomor WhatsApp wajib diisi."
            }
        }
        if (containsDangerousInput(source)) {
            return "" to if (isEnglish) {
                "WhatsApp number contains disallowed characters."
            } else {
                "Nomor WhatsApp mengandung karakter yang tidak diizinkan."
            }
        }
        val stripped = source.replace(PHONE_ALLOWED_STRIP_REGEX, "")
        val hasLeadingPlus = stripped.startsWith("+")
        val digits = if (hasLeadingPlus) stripped.substring(1) else stripped
        if (!digits.all { it.isDigit() } || digits.length !in MIN_PHONE_DIGITS..MAX_PHONE_DIGITS) {
            return stripped to if (isEnglish) {
                "Enter a valid WhatsApp number ($MIN_PHONE_DIGITS–$MAX_PHONE_DIGITS digits)."
            } else {
                "Masukkan nomor WhatsApp yang valid ($MIN_PHONE_DIGITS–$MAX_PHONE_DIGITS digit)."
            }
        }
        val normalized = when {
            hasLeadingPlus -> "+$digits"
            digits.startsWith("62") -> "+$digits"
            digits.startsWith("0") -> digits
            else -> digits
        }
        return normalized to null
    }

    fun validateNipNbm(raw: String?, isEnglish: Boolean = false): Pair<String, String?> {
        val source = raw.orEmpty().trim()
        if (source.isBlank()) {
            return "" to if (isEnglish) {
                "NIP / NBM is required."
            } else {
                "NIP / NBM wajib diisi."
            }
        }
        if (containsDangerousInput(source)) {
            return "" to if (isEnglish) {
                "NIP / NBM contains disallowed characters."
            } else {
                "NIP / NBM mengandung karakter yang tidak diizinkan."
            }
        }
        val clean = sanitizePlainText(source, MAX_NIP_LENGTH)
        val digitsCount = clean.count { it.isDigit() }
        if (!VALID_NIP_REGEX.matches(clean) || digitsCount < MIN_NIP_DIGITS) {
            return clean to if (isEnglish) {
                "NIP / NBM must contain at least $MIN_NIP_DIGITS digits (numbers, spaces, dots, or hyphens)."
            } else {
                "NIP / NBM minimal $MIN_NIP_DIGITS digit (hanya angka, spasi, titik, atau strip)."
            }
        }
        return clean to null
    }

    fun validateOptionalField(
        raw: String?,
        maxLen: Int,
        labelId: String,
        labelEn: String,
        isEnglish: Boolean = false
    ): Pair<String, String?> {
        val source = raw.orEmpty()
        if (containsDangerousInput(source)) {
            return "" to if (isEnglish) {
                "$labelEn contains disallowed characters."
            } else {
                "$labelId mengandung karakter yang tidak diizinkan."
            }
        }
        return sanitizePlainText(source, maxLen) to null
    }

    fun validateProfile(
        name: String?,
        phone: String?,
        nipNim: String?,
        position: String?,
        address: String?,
        isEnglish: Boolean = false
    ): ValidationResult {
        val (cleanName, nameErr) = validateName(name, isEnglish)
        val (cleanPhone, phoneErr) = validateWhatsApp(phone, isEnglish)
        val (cleanNip, nipErr) = validateNipNbm(nipNim, isEnglish)
        val (cleanPos, posErr) = validateOptionalField(position, MAX_POSITION_LENGTH, "Jabatan", "Position", isEnglish)
        val (cleanAddr, addrErr) = validateOptionalField(address, MAX_ADDRESS_LENGTH, "Alamat", "Address", isEnglish)

        return if (nameErr == null && phoneErr == null && nipErr == null && posErr == null && addrErr == null) {
            ValidationResult.Valid(
                SanitizedProfile(
                    name = cleanName,
                    phone = cleanPhone,
                    nipNim = cleanNip,
                    position = cleanPos,
                    address = cleanAddr
                )
            )
        } else {
            ValidationResult.Invalid(
                nameError = nameErr,
                phoneError = phoneErr,
                nipNimError = nipErr,
                positionError = posErr,
                addressError = addrErr
            )
        }
    }
}
