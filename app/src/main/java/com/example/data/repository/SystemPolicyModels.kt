package com.example.data.repository

data class LabHoliday(
    val dateIso: String = "",
    val label: String = ""
)

data class SystemOperationalPolicy(
    val maxLoanDurationDays: Int = 7,
    val requireApprovalForLoans: Boolean = false,
    val autoApproveSameDayLoans: Boolean = false,
    val defaultConsumableMinStock: Int = 5,
    val holidays: List<LabHoliday> = emptyList(),
    val updatedByName: String = ""
)

enum class QrLabelPreset(
    val code: String,
    val columns: Int,
    val rows: Int,
    val labelId: String,
    val labelEn: String
) {
    A4_2X5(
        code = "A4_2X5",
        columns = 2,
        rows = 5,
        labelId = "A4 Standar (2×5 • 10 Label)",
        labelEn = "A4 Standard (2×5 • 10 Labels)"
    ),
    A4_3X8(
        code = "A4_3X8",
        columns = 3,
        rows = 8,
        labelId = "A4 Padat / Mini (3×8 • 24 Label)",
        labelEn = "A4 Compact / Mini (3×8 • 24 Labels)"
    ),
    A4_2X3(
        code = "A4_2X3",
        columns = 2,
        rows = 3,
        labelId = "A4 Besar (2×3 • 6 Label)",
        labelEn = "A4 Large (2×3 • 6 Labels)"
    );

    val labelsPerPage: Int get() = columns * rows

    fun localizedLabel(language: AppLanguage): String =
        if (language == AppLanguage.ENGLISH) labelEn else labelId

    companion object {
        fun fromCode(code: String?): QrLabelPreset =
            entries.firstOrNull { it.code.equals(code?.trim(), ignoreCase = true) } ?: A4_2X5
    }
}

data class SystemNumberingQrPolicy(
    val assetCodePrefix: String = "AST",
    val loanCodePrefix: String = "PNJ",
    val bookingCodePrefix: String = "BKG",
    val defaultQrPreset: String = QrLabelPreset.A4_2X5.code,
    val showSchoolLogoOnQr: Boolean = false,
    val showConditionBadgeOnQr: Boolean = true,
    val updatedByName: String = ""
) {
    val resolvedQrPreset: QrLabelPreset
        get() = QrLabelPreset.fromCode(defaultQrPreset)
}

data class SystemMaintenanceMode(
    val enabled: Boolean = false,
    val readOnlyForNonCreator: Boolean = true,
    val title: String = "Pemeliharaan Sistem Terjadwal",
    val message: String = "Sistem sedang dalam pemeliharaan sementara oleh Creator Web. Fitur ubah data dikunci sementara.",
    val estimatedEndLabel: String = "",
    val updatedByName: String = ""
)

data class ReportSignatoryPerson(
    val uid: String = "",
    val name: String = "",
    val nip: String = "",
    val position: String = ""
)

data class SystemReportSignatory(
    val headOfLabName: String = "",
    val headOfLabNip: String = "",
    val headOfLabTitle: String = "Kepala Laboratorium",
    val signLocationCity: String = "Cileungsi, Kab. Bogor",
    val stampImageBase64: String = "",
    val includeSignatoryInPdf: Boolean = true,
    val updatedByName: String = "",
    val headOfLabUid: String = "",
    val kaprogSignatories: Map<String, ReportSignatoryPerson> = emptyMap()
)
