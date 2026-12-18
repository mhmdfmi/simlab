package com.example.report.shared

import com.example.data.model.shared.Lab
import com.example.data.repository.governance.SystemGeneralInfo
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal object OperationalReportScaffold {
    const val LOGO_IMAGE_KEY = "school_logo"
    const val MAJOR_LOGO_IMAGE_KEY = "major_logo"
    const val VERIFY_QR_IMAGE_KEY = "verify_qr"

    fun buildImagesMap(
        schoolLogoBytes: ByteArray?,
        majorLogoBytes: ByteArray?,
        verificationCode: String,
        verificationQrBytes: ByteArray?,
        resolvedSigners: List<ResolvedSigner>
    ): MutableMap<String, ByteArray> {
        val images = linkedMapOf<String, ByteArray>()
        if (schoolLogoBytes != null && schoolLogoBytes.isNotEmpty()) {
            images[LOGO_IMAGE_KEY] = schoolLogoBytes
        }
        if (majorLogoBytes != null && majorLogoBytes.isNotEmpty()) {
            images[MAJOR_LOGO_IMAGE_KEY] = majorLogoBytes
        }
        val cleanCode = verificationCode.trim().uppercase(Locale.ROOT)
        if (cleanCode.isNotBlank() && verificationQrBytes != null && verificationQrBytes.isNotEmpty()) {
            images[VERIFY_QR_IMAGE_KEY] = verificationQrBytes
        }
        for (signer in resolvedSigners) {
            if (signer.enabled &&
                signer.effectiveMode == SignerMode.DIGITAL &&
                signer.signatureImageKey != null &&
                signer.signaturePng != null &&
                signer.signaturePng.isNotEmpty()
            ) {
                images[signer.signatureImageKey] = signer.signaturePng
            }
        }
        return images
    }

    fun buildKopBlock(
        generalInfo: SystemGeneralInfo,
        majorDisplay: String,
        images: Map<String, ByteArray>
    ): ReportBlock.KopBlock {
        val schoolName = generalInfo.schoolName.trim()
            .ifBlank { SystemGeneralInfo.DEFAULT_SCHOOL_NAME }
            .uppercase(Locale.ROOT)
        val unitLine = if (majorDisplay.isBlank() || majorDisplay.equals("ALL", true) || majorDisplay.equals("UMUM", true)) {
            "UNIT LABORATORIUM KEJURUAN"
        } else {
            "PROGRAM KEAHLIAN ${majorDisplay.uppercase(Locale.ROOT)}"
        }
        val contactLine = listOfNotNull(
            generalInfo.npsn.trim().takeIf { it.isNotBlank() }?.let { "NPSN $it" },
            generalInfo.schoolAddress.trim().takeIf { it.isNotBlank() },
            generalInfo.schoolPhone.trim().takeIf { it.isNotBlank() }?.let { "Telp. $it" },
            generalInfo.schoolEmail.trim().takeIf { it.isNotBlank() }
        ).joinToString(" • ")
        return ReportBlock.KopBlock(
            logoImageKey = LOGO_IMAGE_KEY.takeIf { images.containsKey(it) },
            schoolName = schoolName,
            unitLine = unitLine,
            contactLine = contactLine,
            rightLogoImageKey = MAJOR_LOGO_IMAGE_KEY.takeIf { images.containsKey(it) }
        )
    }

    fun appendSignatureAndVerification(
        blocks: MutableList<ReportBlock>,
        generalInfo: SystemGeneralInfo,
        resolvedSigners: List<ResolvedSigner>,
        printedAtMs: Long,
        printedByName: String,
        docNo: String,
        verificationCode: String,
        images: Map<String, ByteArray>,
        isProcurement: Boolean = false
    ): String {
        val tz = generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val dateLong = IndonesianNumber.formatTanggalPanjang(printedAtMs, tz)
        val sigBlock = SignerResolver.buildSignatureBlock(
            resolvedSigners = resolvedSigners,
            cityLine = generalInfo.city,
            dateLong = dateLong,
            isProcurement = isProcurement
        )
        if (sigBlock != null) {
            blocks += ReportBlock.SpacerBlock(0.55f)
            blocks += sigBlock
        }

        val cleanVerificationCode = verificationCode.trim().uppercase(Locale.ROOT)
        val printerName = printedByName.trim().ifBlank { "Pengguna SIMLAB" }
        val printedAtStr = IndonesianNumber.formatDateTimeWib(printedAtMs, tz)
        if (cleanVerificationCode.isNotBlank()) {
            blocks += ReportBlock.SpacerBlock(0.35f)
            blocks += ReportBlock.VerificationBlock(
                verificationCode = cleanVerificationCode,
                docNo = docNo,
                qrImageKey = VERIFY_QR_IMAGE_KEY.takeIf { images.containsKey(it) },
                issuedAtText = printedAtStr,
                issuedByText = printerName,
                captionText = "Pindai QR atau masukkan Kode Verifikasi di menu Verifikasi Dokumen pada aplikasi SIMLAB untuk memastikan keaslian dokumen."
            )
        }
        return if (cleanVerificationCode.isNotBlank()) {
            "Dicetak oleh $printerName melalui SIMLAB • $printedAtStr • No. $docNo • Verifikasi: $cleanVerificationCode"
        } else {
            "Dicetak oleh $printerName melalui SIMLAB • $printedAtStr • No. $docNo"
        }
    }

    fun labScopeLabel(lab: Lab?): String {
        if (lab == null) return "Semua Ruang Lab dalam Cakupan"
        val code = lab.code.trim().uppercase(Locale.ROOT)
        val name = lab.name.trim()
        return when {
            name.isNotBlank() && code.isNotBlank() -> "$name ($code)"
            name.isNotBlank() -> name
            else -> code.ifBlank { "-" }
        }
    }

    fun matchesLab(recordLabId: String, lab: Lab?): Boolean {
        if (lab == null) return true
        val targetCode = lab.code.trim()
        if (targetCode.isBlank() || targetCode.equals("ALL", ignoreCase = true)) return true
        return recordLabId.trim().equals(targetCode, ignoreCase = true)
    }

    fun toIsoDate(epochMs: Long, timeZoneId: String): String {
        if (epochMs <= 0L) return ""
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone(timeZoneId.ifBlank { "Asia/Jakarta" })
        }
        return sdf.format(Date(epochMs))
    }

    fun isEpochInIsoRange(
        epochMs: Long,
        startDateIso: String,
        endDateIso: String,
        timeZoneId: String
    ): Boolean {
        val cleanStart = startDateIso.trim()
        val cleanEnd = endDateIso.trim()
        if (cleanStart.isBlank() && cleanEnd.isBlank()) return true
        if (epochMs <= 0L) return false
        val iso = toIsoDate(epochMs, timeZoneId)
        if (cleanStart.isNotBlank() && iso < cleanStart) return false
        if (cleanEnd.isNotBlank() && iso > cleanEnd) return false
        return true
    }

    fun formatPeriodLabel(
        startDateIso: String,
        endDateIso: String,
        timeZoneId: String
    ): String {
        val s = formatIsoLong(startDateIso, timeZoneId)
        val e = formatIsoLong(endDateIso, timeZoneId)
        return when {
            s != "-" && e != "-" -> "$s s.d. $e"
            s != "-" -> "Mulai $s"
            e != "-" -> "Sampai $e"
            else -> "Semua Periode Tercatat"
        }
    }

    fun formatIsoLong(isoDate: String, timeZoneId: String): String {
        val clean = isoDate.trim()
        if (clean.isBlank()) return "-"
        return runCatching {
            val tz = TimeZone.getTimeZone(timeZoneId.ifBlank { "Asia/Jakarta" })
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = tz }
            val date = sdf.parse(clean) ?: return clean
            IndonesianNumber.formatTanggalPanjang(date.time, timeZoneId)
        }.getOrDefault(clean)
    }

    fun monthNameId(month1To12: Int): String = when (month1To12.coerceIn(1, 12)) {
        1 -> "Januari"
        2 -> "Februari"
        3 -> "Maret"
        4 -> "April"
        5 -> "Mei"
        6 -> "Juni"
        7 -> "Juli"
        8 -> "Agustus"
        9 -> "September"
        10 -> "Oktober"
        11 -> "November"
        else -> "Desember"
    }

    fun monthBoundsMs(month1To12: Int, year: Int, timeZoneId: String): Pair<Long, Long> {
        val tz = TimeZone.getTimeZone(timeZoneId.ifBlank { "Asia/Jakarta" })
        val cal = Calendar.getInstance(tz).apply {
            clear()
            set(year, (month1To12 - 1).coerceIn(0, 11), 1, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startMs = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        val endMs = cal.timeInMillis - 1L
        return startMs to endMs
    }
}
