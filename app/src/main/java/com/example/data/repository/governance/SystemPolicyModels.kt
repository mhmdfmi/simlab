package com.example.data.repository.governance

import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.repository.shared.AppLanguage
import com.example.domain.shared.CalendarOverrideEntry
import com.example.domain.shared.CalendarSyncConfig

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
    val calendarSyncConfig: CalendarSyncConfig = CalendarSyncConfig(),
    val specialDayOverrides: List<CalendarOverrideEntry> = emptyList(),
    val procurementApprovalModesByMajor: Map<String, ProcurementApprovalMode> = emptyMap(),
    val requireProcurementKepalaLabApproval: Boolean = true,
    val requireProcurementKaprogApproval: Boolean = true,
    val autoPassProcurementAfter24h: Boolean = false,
    val updatedByName: String = ""
) {
    fun resolveProcurementApprovalMode(
        majorId: String = "",
        majorCode: String = ""
    ): ProcurementApprovalMode {
        val idKey = majorId.trim()
        val codeKey = majorCode.trim().uppercase()
        if (idKey.isNotBlank()) {
            procurementApprovalModesByMajor[idKey]?.let { return it }
            procurementApprovalModesByMajor.entries.firstOrNull {
                it.key.equals(idKey, ignoreCase = true)
            }?.value?.let { return it }
        }
        if (codeKey.isNotBlank()) {
            procurementApprovalModesByMajor[codeKey]?.let { return it }
            procurementApprovalModesByMajor.entries.firstOrNull {
                it.key.equals(codeKey, ignoreCase = true)
            }?.value?.let { return it }
        }
        procurementApprovalModesByMajor["DEFAULT"]?.let { return it }
        return when {
            requireProcurementKepalaLabApproval && requireProcurementKaprogApproval -> ProcurementApprovalMode.REQUIRED_BOTH
            !requireProcurementKepalaLabApproval && !requireProcurementKaprogApproval -> ProcurementApprovalMode.NONE
            else -> ProcurementApprovalMode.EITHER_ONE
        }
    }
}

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

data class ReportTypeSignatoryConfig(
    val useDefault: Boolean = true,
    val enablePengelola: Boolean = true,
    val enableKepalaLab: Boolean = true,
    val enableKaprog: Boolean = true,
    val headOfLabUid: String = "",
    val headOfLabName: String = "",
    val headOfLabNip: String = "",
    val headOfLabTitle: String = "",
    val kaprogUid: String = "",
    val kaprogName: String = "",
    val kaprogNip: String = "",
    val kaprogPosition: String = ""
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
    val kaprogSignatories: Map<String, ReportSignatoryPerson> = emptyMap(),
    val perReportSignatories: Map<String, ReportTypeSignatoryConfig> = emptyMap()
) {
    fun configForReport(reportTypeCode: String): ReportTypeSignatoryConfig {
        val key = reportTypeCode.trim().uppercase()
        if (key.isBlank()) return ReportTypeSignatoryConfig()
        return perReportSignatories[key]
            ?: perReportSignatories.entries.firstOrNull { it.key.equals(key, ignoreCase = true) }?.value
            ?: ReportTypeSignatoryConfig()
    }
}
