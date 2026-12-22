package com.example.domain.access

import com.example.data.model.access.AddressDetail

/**
 * Shared profile validation & input sanitization rules mirrored strictly on
 * vercel-push-backend/lib/profile-validation.js.
 */
object ProfileValidation {

    const val MIN_NAME_LENGTH = 3
    const val MAX_NAME_LENGTH = 120
    const val MIN_PHONE_DIGITS = 10
    const val MAX_PHONE_DIGITS = 15
    const val MIN_NIP_DIGITS = 4
    const val MAX_NIP_LENGTH = 30
    const val MAX_POSITION_LENGTH = 100
    const val MAX_ADDRESS_LENGTH = 400
    const val MAX_REGION_NAME_LENGTH = 100
    const val MAX_PROVINCE_NAME_LENGTH = 80
    const val MAX_STREET_LENGTH = 140
    const val MAX_HOUSE_NUMBER_LENGTH = 40
    const val MAX_ADDRESS_NOTES_LENGTH = 160

    private val AUTO_USERNAME_REGEX = Regex("^SLB-[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{6}$")
    private val DANGEROUS_CHARS_REGEX = Regex("[<>\\{\\};\\u0000-\\u001F\\u007F]")
    private val VALID_NAME_REGEX = Regex("^[\\p{L}][\\p{L}\\s.'\\-,]*$")
    private val VALID_NIP_REGEX = Regex("^[0-9][0-9\\s.\\-]*$")
    private val REGION_ID_REGEX = Regex("^[0-9.]{1,20}$")
    private val POSTAL_CODE_REGEX = Regex("^[0-9]{5}$")
    private val RT_RW_REGEX = Regex("^[0-9]{1,3}$")
    private val WHITESPACE_REGEX = Regex("\\s+")
    private val PHONE_ALLOWED_STRIP_REGEX = Regex("[\\s\\-.()]")

    data class AddressFieldErrors(
        val provinceError: String? = null,
        val regencyError: String? = null,
        val districtError: String? = null,
        val villageError: String? = null,
        val postalCodeError: String? = null,
        val streetError: String? = null,
        val houseNumberError: String? = null,
        val rtError: String? = null,
        val rwError: String? = null,
        val notesError: String? = null
    ) {
        val firstError: String?
            get() = provinceError
                ?: regencyError
                ?: districtError
                ?: villageError
                ?: postalCodeError
                ?: streetError
                ?: houseNumberError
                ?: rtError
                ?: rwError
                ?: notesError

        val hasError: Boolean
            get() = firstError != null
    }

    sealed class AddressValidationResult {
        data class Valid(
            val addressDetail: AddressDetail,
            val formattedAddress: String
        ) : AddressValidationResult()

        data class Invalid(
            val fieldErrors: AddressFieldErrors
        ) : AddressValidationResult() {
            val firstError: String
                get() = fieldErrors.firstError ?: "Alamat lengkap tidak valid."
        }
    }

    data class SanitizedProfile(
        val name: String,
        val phone: String,
        val nipNim: String,
        val position: String,
        val address: String,
        val addressDetail: AddressDetail
    )

    sealed class ValidationResult {
        data class Valid(val profile: SanitizedProfile) : ValidationResult()
        data class Invalid(
            val nameError: String? = null,
            val phoneError: String? = null,
            val nipNimError: String? = null,
            val positionError: String? = null,
            val addressError: String? = null,
            val addressFieldErrors: AddressFieldErrors = AddressFieldErrors()
        ) : ValidationResult() {
            val firstError: String
                get() = nameError
                    ?: phoneError
                    ?: nipNimError
                    ?: positionError
                    ?: addressError
                    ?: addressFieldErrors.firstError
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

    fun validateAddressDetail(
        detail: AddressDetail?,
        isEnglish: Boolean = false
    ): AddressValidationResult {
        if (detail == null) {
            val msg = if (isEnglish) {
                "Full address (Province through RT/RW) is required."
            } else {
                "Alamat lengkap (Provinsi hingga RT/RW) wajib diisi."
            }
            return AddressValidationResult.Invalid(
                AddressFieldErrors(provinceError = msg)
            )
        }

        fun checkText(
            raw: String,
            labelId: String,
            labelEn: String,
            minLen: Int,
            maxLen: Int,
            required: Boolean
        ): Pair<String, String?> {
            if (containsDangerousInput(raw)) {
                return "" to if (isEnglish) {
                    "$labelEn contains disallowed characters."
                } else {
                    "$labelId mengandung karakter yang tidak diizinkan."
                }
            }
            val clean = sanitizePlainText(raw, maxLen)
            if (required && clean.length < minLen) {
                return clean to if (isEnglish) {
                    if (minLen > 1) "$labelEn is required (at least $minLen characters)." else "$labelEn is required."
                } else {
                    if (minLen > 1) "$labelId wajib diisi (minimal $minLen karakter)." else "$labelId wajib dipilih/diisi."
                }
            }
            return clean to null
        }

        fun checkRegion(idRaw: String, nameRaw: String, labelId: String, labelEn: String, maxLen: Int): Triple<String, String, String?> {
            val id = idRaw.trim()
            if (id.isEmpty() || !REGION_ID_REGEX.matches(id)) {
                return Triple(
                    "",
                    "",
                    if (isEnglish) "$labelEn must be selected from the region list."
                    else "$labelId wajib dipilih dari daftar wilayah Kemendagri."
                )
            }
            val (name, err) = checkText(nameRaw, labelId, labelEn, 1, maxLen, required = true)
            return Triple(id, name, err)
        }

        val (provId, provName, provErr) = checkRegion(detail.provinceId, detail.provinceName, "Provinsi", "Province", MAX_PROVINCE_NAME_LENGTH)
        val (regId, regName, regErr) = checkRegion(detail.regencyId, detail.regencyName, "Kabupaten / Kota", "Regency / City", MAX_REGION_NAME_LENGTH)
        val (distId, distName, distErr) = checkRegion(detail.districtId, detail.districtName, "Kecamatan", "District", MAX_REGION_NAME_LENGTH)
        val (villId, villName, villErr) = checkRegion(detail.villageId, detail.villageName, "Kelurahan / Desa", "Village", MAX_REGION_NAME_LENGTH)

        val rawPostal = detail.postalCode.trim()
        val postalErr = if (!POSTAL_CODE_REGEX.matches(rawPostal)) {
            if (isEnglish) "Postal code must be exactly 5 digits."
            else "Kode Pos wajib diisi tepat 5 digit angka."
        } else null

        val (street, streetErr) = checkText(
            detail.street,
            "Nama Jalan / Perumahan / Kampung",
            "Street / Housing / Area",
            minLen = 2,
            maxLen = MAX_STREET_LENGTH,
            required = true
        )

        val (houseNumber, houseErr) = checkText(
            detail.houseNumber,
            "Nomor Rumah / Blok",
            "House Number / Block",
            minLen = 0,
            maxLen = MAX_HOUSE_NUMBER_LENGTH,
            required = false
        )

        val rawRt = detail.rt.trim()
        val rtErr = if (!RT_RW_REGEX.matches(rawRt)) {
            if (isEnglish) "RT must be 1–3 digits (e.g. 004)."
            else "RT wajib diisi angka (maksimal 3 digit, contoh: 004)."
        } else null
        val rt = if (rtErr == null) rawRt.padStart(3, '0') else rawRt

        val rawRw = detail.rw.trim()
        val rwErr = if (!RT_RW_REGEX.matches(rawRw)) {
            if (isEnglish) "RW must be 1–3 digits (e.g. 012)."
            else "RW wajib diisi angka (maksimal 3 digit, contoh: 012)."
        } else null
        val rw = if (rwErr == null) rawRw.padStart(3, '0') else rawRw

        val (notes, notesErr) = checkText(
            detail.notes,
            "Catatan / Patokan",
            "Notes / Landmark",
            minLen = 0,
            maxLen = MAX_ADDRESS_NOTES_LENGTH,
            required = false
        )

        val errors = AddressFieldErrors(
            provinceError = provErr,
            regencyError = regErr,
            districtError = distErr,
            villageError = villErr,
            postalCodeError = postalErr,
            streetError = streetErr,
            houseNumberError = houseErr,
            rtError = rtErr,
            rwError = rwErr,
            notesError = notesErr
        )
        if (errors.hasError) {
            return AddressValidationResult.Invalid(errors)
        }

        val cleanDetail = AddressDetail(
            provinceId = provId,
            provinceName = provName,
            regencyId = regId,
            regencyName = regName,
            districtId = distId,
            districtName = distName,
            villageId = villId,
            villageName = villName,
            postalCode = rawPostal,
            street = street,
            houseNumber = houseNumber,
            rt = rt,
            rw = rw,
            notes = notes
        )
        return AddressValidationResult.Valid(
            addressDetail = cleanDetail,
            formattedAddress = cleanDetail.toFormattedAddress(MAX_ADDRESS_LENGTH)
        )
    }

    fun validateProfile(
        name: String?,
        phone: String?,
        nipNim: String?,
        position: String?,
        addressDetail: AddressDetail?,
        isEnglish: Boolean = false
    ): ValidationResult {
        val (cleanName, nameErr) = validateName(name, isEnglish)
        val (cleanPhone, phoneErr) = validateWhatsApp(phone, isEnglish)
        val (cleanNip, nipErr) = validateNipNbm(nipNim, isEnglish)
        val (cleanPos, posErr) = validateOptionalField(position, MAX_POSITION_LENGTH, "Jabatan", "Position", isEnglish)
        val addrResult = validateAddressDetail(addressDetail, isEnglish)

        val addrErr = (addrResult as? AddressValidationResult.Invalid)?.firstError
        val addrFieldErrors = (addrResult as? AddressValidationResult.Invalid)?.fieldErrors ?: AddressFieldErrors()

        return if (
            nameErr == null &&
            phoneErr == null &&
            nipErr == null &&
            posErr == null &&
            addrResult is AddressValidationResult.Valid
        ) {
            ValidationResult.Valid(
                SanitizedProfile(
                    name = cleanName,
                    phone = cleanPhone,
                    nipNim = cleanNip,
                    position = cleanPos,
                    address = addrResult.formattedAddress,
                    addressDetail = addrResult.addressDetail
                )
            )
        } else {
            ValidationResult.Invalid(
                nameError = nameErr,
                phoneError = phoneErr,
                nipNimError = nipErr,
                positionError = posErr,
                addressError = addrErr,
                addressFieldErrors = addrFieldErrors
            )
        }
    }
}
