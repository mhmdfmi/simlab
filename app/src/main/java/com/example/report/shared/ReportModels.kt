package com.example.report.shared

enum class ReportType(val code: String) {
    INVENTORY("INVENTORY"),
    PROCUREMENT("PROCUREMENT"),
    MAINTENANCE("MAINTENANCE"),
    LAB_BOOKING("LAB_BOOKING"),
    EQUIPMENT_LOAN("EQUIPMENT_LOAN"),
    DAMAGE_REPORT("DAMAGE_REPORT"),
    CONSUMABLE("CONSUMABLE"),
    STOCK_OPNAME("STOCK_OPNAME"),
    SHIFT_LOGBOOK("SHIFT_LOGBOOK"),
    COMBINED("COMBINED");

    fun titleId(): String = when (this) {
        INVENTORY -> "Laporan Inventaris Lab"
        PROCUREMENT -> "Formulir Pengajuan Alat & Bahan"
        MAINTENANCE -> "Laporan Bulanan Perawatan"
        LAB_BOOKING -> "Laporan Peminjaman Ruang Lab"
        EQUIPMENT_LOAN -> "Laporan Peminjaman Alat"
        DAMAGE_REPORT -> "Laporan Kerusakan Aset"
        CONSUMABLE -> "Laporan Bahan Habis Pakai"
        STOCK_OPNAME -> "Laporan Stock Opname"
        SHIFT_LOGBOOK -> "Laporan Logbook Shift Lab"
        COMBINED -> "Laporan Gabungan (1 Dokumen)"
    }

    fun titleEn(): String = when (this) {
        INVENTORY -> "Laboratory Inventory Report"
        PROCUREMENT -> "Equipment & Supply Request Form"
        MAINTENANCE -> "Monthly Maintenance Report"
        LAB_BOOKING -> "Lab Room Booking Report"
        EQUIPMENT_LOAN -> "Equipment Loan Report"
        DAMAGE_REPORT -> "Damage & Repair Report"
        CONSUMABLE -> "Consumable Supplies Report"
        STOCK_OPNAME -> "Stock Opname Report"
        SHIFT_LOGBOOK -> "Lab Shift Logbook Report"
        COMBINED -> "Combined Official Report (1 File)"
    }

    companion object {
        val INDIVIDUAL_TYPES: List<ReportType> = listOf(
            INVENTORY,
            PROCUREMENT,
            MAINTENANCE,
            LAB_BOOKING,
            EQUIPMENT_LOAN,
            DAMAGE_REPORT,
            CONSUMABLE,
            STOCK_OPNAME,
            SHIFT_LOGBOOK
        )

        fun fromCode(code: String?): ReportType? {
            val clean = code?.trim()?.uppercase().orEmpty()
            return entries.firstOrNull { it.name == clean || it.code == clean }
        }
    }
}

enum class ReportFormat { PDF, DOCX }

enum class SignerKey { PENGELOLA, KEPALA_LAB, KAPROG } // declaration order == print order

enum class SignerMode { MANUAL, DIGITAL }

data class SignerOption(
    val enabled: Boolean = true,
    val mode: SignerMode = SignerMode.MANUAL
)

typealias SignerOptions = Map<SignerKey, SignerOption>

fun defaultSignerOptions(): SignerOptions = mapOf(
    SignerKey.PENGELOLA to SignerOption(enabled = true, mode = SignerMode.MANUAL),
    SignerKey.KEPALA_LAB to SignerOption(enabled = true, mode = SignerMode.MANUAL),
    SignerKey.KAPROG to SignerOption(enabled = true, mode = SignerMode.MANUAL)
)

enum class Orientation { PORTRAIT, LANDSCAPE }

data class Margins(
    val topCm: Float = 2.0f,
    val bottomCm: Float = 1.9f,
    val leftCm: Float = 2.0f,
    val rightCm: Float = 2.0f
)

enum class CellAlign { LEFT, CENTER, RIGHT }

enum class VerticalAlign { TOP, CENTER, BOTTOM }

data class TextSpanStyle(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val colorHex: String = "#111111",
    val fontSizePt: Float? = null
)

data class CellParagraph(
    val spans: List<TextSpanStyle>,
    val align: CellAlign = CellAlign.LEFT,
    val indentCm: Float = 0f,
    val spaceBeforePt: Float = 0f,
    val spaceAfterPt: Float = 0f
) {
    companion object {
        fun plain(
            text: String,
            bold: Boolean = false,
            italic: Boolean = false,
            underline: Boolean = false,
            colorHex: String = "#111111",
            fontSizePt: Float? = null,
            align: CellAlign = CellAlign.LEFT,
            indentCm: Float = 0f
        ): CellParagraph = CellParagraph(
            spans = listOf(
                TextSpanStyle(
                    text = text,
                    bold = bold,
                    italic = italic,
                    underline = underline,
                    colorHex = colorHex,
                    fontSizePt = fontSizePt
                )
            ),
            align = align,
            indentCm = indentCm
        )
    }
}

data class ReportCell(
    val paragraphs: List<CellParagraph>,
    val colSpan: Int = 1,
    val rowSpan: Int = 1,
    val fillHex: String? = null,
    val align: CellAlign = CellAlign.LEFT,
    val vAlign: VerticalAlign = VerticalAlign.CENTER
) {
    companion object {
        fun text(
            text: String,
            bold: Boolean = false,
            italic: Boolean = false,
            colorHex: String = "#111111",
            fontSizePt: Float? = null,
            align: CellAlign = CellAlign.LEFT,
            indentCm: Float = 0f,
            colSpan: Int = 1,
            rowSpan: Int = 1,
            fillHex: String? = null
        ): ReportCell = ReportCell(
            paragraphs = listOf(
                CellParagraph.plain(
                    text = text,
                    bold = bold,
                    italic = italic,
                    colorHex = colorHex,
                    fontSizePt = fontSizePt,
                    align = align,
                    indentCm = indentCm
                )
            ),
            colSpan = colSpan,
            rowSpan = rowSpan,
            fillHex = fillHex,
            align = align
        )
    }
}

enum class RowStyle { NORMAL, BANNER, PARENT, MUTED, TOTAL }

data class TableRow(
    val cells: List<ReportCell>,
    val style: RowStyle = RowStyle.NORMAL,
    val cantSplit: Boolean = true,
    val keepWithNext: Boolean = false
)

data class InfoGridCell(
    val label: String,
    val value: String,
    val valueColSpan: Int = 1
)

data class InfoGridRow(
    val items: List<InfoGridCell>
)

data class SignatureColumn(
    val key: SignerKey,
    val dateLine: String,
    val preText: String,
    val roleTitle: String,
    val mode: SignerMode,
    val signatureImageKey: String?,
    val captionText: String,
    val nameText: String,
    val nipText: String
)

data class ResolvedSigner(
    val key: SignerKey,
    val enabled: Boolean,
    val requestedMode: SignerMode,
    val effectiveMode: SignerMode,
    val preLabel: String,
    val roleTitle: String,
    val name: String,
    val nip: String,
    val signatureImageKey: String? = null,
    val signaturePng: ByteArray? = null,
    val signedAtText: String = "",
    val warning: String? = null,
    val autoDisabledReason: String? = null
)

sealed interface ReportBlock {
    data class KopBlock(
        val logoImageKey: String?,
        val schoolName: String,
        val unitLine: String,
        val contactLine: String,
        val rightLogoImageKey: String? = null
    ) : ReportBlock

    data class TitleBlock(
        val title: String,
        val subtitle: String = ""
    ) : ReportBlock

    data class NoticeBlock(
        val text: String,
        val italic: Boolean = true,
        val align: CellAlign = CellAlign.CENTER,
        val fontSizePt: Float = 9.5f
    ) : ReportBlock

    data class InfoGridBlock(
        val colWidthsCm: List<Float>,
        val rows: List<InfoGridRow>,
        val fontSizePt: Float = 10f
    ) : ReportBlock

    data class SectionTitleBlock(
        val text: String,
        val fontSizePt: Float = 11f,
        val keepWithNext: Boolean = true
    ) : ReportBlock

    data class TableBlock(
        val colWidthsCm: List<Float>,
        val headerRows: List<TableRow>,
        val dataRows: List<TableRow>,
        val repeatHeader: Boolean = true,
        val defaultFontSizePt: Float = 9.5f,
        val keepWithNext: Boolean = false
    ) : ReportBlock

    data class NoteBlock(
        val text: String,
        val boldPrefix: String = "",
        val italic: Boolean = true,
        val fontSizePt: Float = 8.5f,
        val keepWithNext: Boolean = false
    ) : ReportBlock

    data class SignatureBlock(
        val columns: List<SignatureColumn>,
        val singleColumnRightThird: Boolean = true
    ) : ReportBlock

    data class VerificationBlock(
        val verificationCode: String,
        val docNo: String,
        val qrImageKey: String?,
        val issuedAtText: String,
        val issuedByText: String,
        val captionText: String
    ) : ReportBlock

    data class SpacerBlock(
        val heightCm: Float
    ) : ReportBlock

    data object PageBreakBlock : ReportBlock
}

data class ReportDocument(
    val orientation: Orientation,
    val marginsCm: Margins,
    val blocks: List<ReportBlock>,
    val footerLeft: String,
    val images: Map<String, ByteArray> = emptyMap()
) {
    val contentWidthCm: Float
        get() {
            val pageWidthCm = if (orientation == Orientation.LANDSCAPE) 29.7f else 21.0f
            return pageWidthCm - marginsCm.leftCm - marginsCm.rightCm
        }
}

object ReportPalette {
    const val HEADER_FILL_HEX = "DCE3EE"
    const val BANNER_FILL_HEX = "8496B0"
    const val PARENT_FILL_HEX = "F3F6FA"
    const val MUTED_FILL_HEX = "F3F3F3"
    const val FOOTER_LINE_HEX = "9AA5B4"

    const val TEXT_DARK = "#111111"
    const val TEXT_CONTACT = "#555555"
    const val TEXT_MUTED = "#666666"
    const val TEXT_FOOTER = "#666666"
    const val TEXT_WHITE = "#FFFFFF"
    const val TEXT_GREEN = "#1B5E20"
    const val TEXT_AMBER = "#92400E"
    const val TEXT_RED = "#9B1C1C"

    const val EMPTY_NAME_PLACEHOLDER = "(................................)"
    const val EMPTY_NIP_PLACEHOLDER = "...................."
}
