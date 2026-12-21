package com.example.report.builders

import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.domain.access.UserPosition
import java.util.Locale
import com.example.report.shared.CellAlign
import com.example.report.shared.CellParagraph
import com.example.report.shared.IndonesianNumber
import com.example.report.shared.InfoGridCell
import com.example.report.shared.InfoGridRow
import com.example.report.shared.Margins
import com.example.report.shared.Orientation
import com.example.report.shared.ReportBlock
import com.example.report.shared.ReportCell
import com.example.report.shared.ReportDocument
import com.example.report.shared.ReportFormat
import com.example.report.shared.ReportPalette
import com.example.report.shared.ResolvedSigner
import com.example.report.shared.RowStyle
import com.example.report.shared.SignerMode
import com.example.report.shared.SignerOptions
import com.example.report.shared.SignerResolver
import com.example.report.shared.TableRow
import com.example.report.shared.TextSpanStyle
import com.example.report.shared.VerticalAlign
import com.example.report.shared.defaultSignerOptions

data class ProcurementReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val request: ProcurementRequest,
    val majorName: String,
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object ProcurementReportBuilder {

    const val LOGO_IMAGE_KEY = "school_logo"
    const val MAJOR_LOGO_IMAGE_KEY = "major_logo"
    const val VERIFY_QR_IMAGE_KEY = "verify_qr"

    fun buildFileName(requestNo: String, format: ReportFormat): String {
        val cleanNo = requestNo.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "PENGAJUAN" }
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Formulir_Pengajuan_$cleanNo.$ext"
    }

    fun build(input: ProcurementReportInput): ReportDocument {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val req = input.request
        val statusEnum = req.statusEnum
        val isScreened = statusEnum == ProcurementStatus.SCREENED

        val majorCode = req.majorCode.trim().uppercase(Locale.ROOT).ifBlank { "UMUM" }
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val majorInfoText = if (majorDisplay.equals(majorCode, ignoreCase = true)) {
            majorCode
        } else {
            "$majorDisplay ($majorCode)"
        }

        val labCode = req.labId.trim().uppercase(Locale.ROOT)
        val labInfoText = when {
            req.labName.isNotBlank() && labCode.isNotBlank() -> "${req.labName.trim()} ($labCode)"
            req.labName.isNotBlank() -> req.labName.trim()
            labCode.isNotBlank() -> labCode
            else -> "-"
        }

        val submittedText = req.submittedAt?.toDate()?.time?.takeIf { it > 0L }?.let {
            IndonesianNumber.formatTanggalPendek(it, tz)
        } ?: "-"
        val neededByText = req.neededBy?.toDate()?.time?.takeIf { it > 0L }?.let {
            IndonesianNumber.formatTanggalPanjang(it, tz)
        } ?: "-"
        val pemohonName = req.createdByName.trim().ifBlank { ReportPalette.EMPTY_NAME_PLACEHOLDER }
        val pemohonPositionLabel = UserPosition.formatForReport(req.createdByPosition, majorCode)
        val pemohonText = "$pemohonName ($pemohonPositionLabel)"

        val images = linkedMapOf<String, ByteArray>()
        val logoKey = if (input.schoolLogoBytes != null && input.schoolLogoBytes.isNotEmpty()) {
            images[LOGO_IMAGE_KEY] = input.schoolLogoBytes
            LOGO_IMAGE_KEY
        } else null
        val majorLogoKey = if (input.majorLogoBytes != null && input.majorLogoBytes.isNotEmpty()) {
            images[MAJOR_LOGO_IMAGE_KEY] = input.majorLogoBytes
            MAJOR_LOGO_IMAGE_KEY
        } else null
        val cleanVerificationCode = input.verificationCode.trim().uppercase(Locale.ROOT)
        val verifyQrKey = if (cleanVerificationCode.isNotBlank() &&
            input.verificationQrBytes != null &&
            input.verificationQrBytes.isNotEmpty()
        ) {
            images[VERIFY_QR_IMAGE_KEY] = input.verificationQrBytes
            VERIFY_QR_IMAGE_KEY
        } else null

        for (signer in input.resolvedSigners) {
            if (signer.enabled &&
                signer.effectiveMode == SignerMode.DIGITAL &&
                signer.signatureImageKey != null &&
                signer.signaturePng != null &&
                signer.signaturePng.isNotEmpty()
            ) {
                images[signer.signatureImageKey] = signer.signaturePng
            }
        }

        val schoolName = input.generalInfo.schoolName.trim().ifBlank { SystemGeneralInfo.DEFAULT_SCHOOL_NAME }.uppercase(Locale.ROOT)
        val unitLine = "PROGRAM KEAHLIAN ${majorDisplay.uppercase(Locale.ROOT)}"
        val contactLine = listOfNotNull(
            input.generalInfo.npsn.trim().takeIf { it.isNotBlank() }?.let { "NPSN $it" },
            input.generalInfo.schoolAddress.trim().takeIf { it.isNotBlank() },
            input.generalInfo.schoolPhone.trim().takeIf { it.isNotBlank() }?.let { "Telp. $it" },
            input.generalInfo.schoolEmail.trim().takeIf { it.isNotBlank() }
        ).joinToString(" • ")

        val blocks = mutableListOf<ReportBlock>()
        blocks += ReportBlock.KopBlock(
            logoImageKey = logoKey,
            schoolName = schoolName,
            unitLine = unitLine,
            contactLine = contactLine,
            rightLogoImageKey = majorLogoKey
        )
        blocks += ReportBlock.SpacerBlock(0.25f)
        blocks += ReportBlock.TitleBlock(
            title = "FORMULIR PENGAJUAN ALAT DAN BAHAN LABORATORIUM"
        )
        blocks += ReportBlock.SpacerBlock(0.25f)

        blocks += ReportBlock.InfoGridBlock(
            colWidthsCm = listOf(3.5f, 6.1f, 3.7f, 3.7f),
            rows = listOf(
                InfoGridRow(
                    listOf(
                        InfoGridCell("Nomor Pengajuan", req.requestNo.trim().ifBlank { "-" }),
                        InfoGridCell("Tanggal Pengajuan", submittedText)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Laboratorium", labInfoText),
                        InfoGridCell("Dibutuhkan Sebelum", neededByText)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Program Keahlian", majorInfoText),
                        InfoGridCell("Prioritas", priorityLabelId(req.priorityEnum))
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Pemohon", pemohonText, valueColSpan = 3)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Perihal", req.title.trim().ifBlank { "-" }, valueColSpan = 3)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Alasan", req.reason.trim().ifBlank { "-" }, valueColSpan = 3)
                    )
                )
            ),
            fontSizePt = 10f
        )
        blocks += ReportBlock.SpacerBlock(0.32f)

        // Items Table
        var totalSubmitted = 0L
        var totalApproved = 0L
        var acceptedCount = 0
        var rejectedCount = 0

        val itemRows = mutableListOf<TableRow>()
        req.items.forEachIndexed { idx, item ->
            val subtotal = item.subtotalEstimate
            totalSubmitted += subtotal

            val decEntry = req.itemDecisions[idx.toString()]
            val decEnum = ProcurementDecision.fromCode(decEntry?.decision) ?: ProcurementDecision.ACCEPTED
            val isRejected = isScreened && decEnum == ProcurementDecision.REJECTED
            if (isRejected) {
                rejectedCount++
            } else {
                acceptedCount++
                totalApproved += subtotal
            }

            val textColor = if (isRejected) ReportPalette.TEXT_MUTED else ReportPalette.TEXT_DARK
            val fillHex = if (isRejected) ReportPalette.MUTED_FILL_HEX else null
            val rowStyle = if (isRejected) RowStyle.MUTED else RowStyle.NORMAL

            val subtitleParts = buildString {
                append(itemTypeLabelId(item.itemTypeEnum))
                if (item.category.isNotBlank()) {
                    append(" • ")
                    append(item.category.trim())
                }
            }
            val nameCell = ReportCell(
                paragraphs = listOf(
                    CellParagraph.plain(
                        text = item.name.trim().ifBlank { "-" },
                        colorHex = textColor,
                        fontSizePt = 9.5f,
                        align = CellAlign.LEFT
                    ),
                    CellParagraph.plain(
                        text = subtitleParts,
                        colorHex = ReportPalette.TEXT_MUTED,
                        fontSizePt = 8f,
                        align = CellAlign.LEFT
                    )
                ),
                fillHex = fillHex,
                align = CellAlign.LEFT,
                vAlign = VerticalAlign.CENTER
            )

            val specParas = buildList {
                val specText = item.specification.trim()
                val storeText = item.storeLocation.trim()
                val noteText = item.notes.trim()
                if (specText.isNotBlank()) {
                    add(
                        CellParagraph(
                            spans = listOf(
                                TextSpanStyle("Spesifikasi: ", bold = true, colorHex = textColor, fontSizePt = 8.5f),
                                TextSpanStyle(specText, colorHex = textColor, fontSizePt = 8.5f)
                            ),
                            align = CellAlign.LEFT
                        )
                    )
                }
                if (storeText.isNotBlank()) {
                    add(
                        CellParagraph(
                            spans = listOf(
                                TextSpanStyle("Toko/Link: ", bold = true, colorHex = textColor, fontSizePt = 8.5f),
                                TextSpanStyle(storeText, colorHex = textColor, fontSizePt = 8.5f)
                            ),
                            align = CellAlign.LEFT
                        )
                    )
                }
                if (noteText.isNotBlank()) {
                    add(
                        CellParagraph(
                            spans = listOf(
                                TextSpanStyle("Catatan: ", bold = true, colorHex = textColor, fontSizePt = 8.5f),
                                TextSpanStyle(noteText, colorHex = textColor, fontSizePt = 8.5f)
                            ),
                            align = CellAlign.LEFT
                        )
                    )
                }
                if (isEmpty()) {
                    add(CellParagraph.plain("-", colorHex = textColor, align = CellAlign.LEFT))
                }
            }
            val specCell = ReportCell(
                paragraphs = specParas,
                fillHex = fillHex,
                align = CellAlign.LEFT,
                vAlign = VerticalAlign.CENTER
            )

            val cells = mutableListOf(
                ReportCell.text("${idx + 1}.", colorHex = textColor, align = CellAlign.CENTER, fillHex = fillHex),
                nameCell,
                specCell,
                ReportCell.text("${item.quantity.coerceAtLeast(0)} ${item.unit.trim().ifBlank { "unit" }}", colorHex = textColor, align = CellAlign.CENTER, fillHex = fillHex),
                ReportCell.text(IndonesianNumber.formatRupiah(item.estUnitPrice.coerceAtLeast(0L)), colorHex = textColor, align = CellAlign.RIGHT, fillHex = fillHex),
                ReportCell.text(IndonesianNumber.formatRupiah(subtotal), colorHex = textColor, align = CellAlign.RIGHT, fillHex = fillHex)
            )

            if (isScreened) {
                val decParas = mutableListOf(
                    CellParagraph.plain(
                        text = decisionLabelId(decEnum),
                        bold = true,
                        colorHex = if (decEnum == ProcurementDecision.ACCEPTED) ReportPalette.TEXT_GREEN else ReportPalette.TEXT_RED,
                        fontSizePt = 9.5f,
                        align = CellAlign.CENTER
                    )
                )
                val noteText = decEntry?.note?.trim().orEmpty()
                if (noteText.isNotBlank()) {
                    decParas += CellParagraph.plain(
                        text = noteText,
                        italic = true,
                        colorHex = ReportPalette.TEXT_MUTED,
                        fontSizePt = 8f,
                        align = CellAlign.CENTER
                    )
                }
                cells += ReportCell(
                    paragraphs = decParas,
                    fillHex = fillHex,
                    align = CellAlign.CENTER,
                    vAlign = VerticalAlign.CENTER
                )
            }

            itemRows += TableRow(cells = cells, style = rowStyle, cantSplit = true)
        }

        if (req.items.isEmpty()) {
            itemRows += TableRow(
                cells = listOf(
                    ReportCell.text(
                        text = "Belum ada barang pada pengajuan ini.",
                        italic = true,
                        colorHex = ReportPalette.TEXT_MUTED,
                        align = CellAlign.CENTER,
                        colSpan = if (isScreened) 7 else 6
                    )
                ),
                cantSplit = true
            )
        }

        // Total submitted row
        val submittedTotalCells = mutableListOf(
            ReportCell.text(
                text = "Total estimasi diajukan",
                bold = true,
                align = CellAlign.RIGHT,
                colSpan = 5
            ),
            ReportCell.text(
                text = IndonesianNumber.formatRupiah(totalSubmitted),
                bold = true,
                align = CellAlign.RIGHT
            )
        )
        if (isScreened) {
            submittedTotalCells += ReportCell.text("", align = CellAlign.CENTER)
        }
        itemRows += TableRow(cells = submittedTotalCells, style = RowStyle.NORMAL, cantSplit = true)

        // Approved total row (SCREENED only)
        if (isScreened) {
            itemRows += TableRow(
                cells = listOf(
                    ReportCell.text(
                        text = "Total estimasi disetujui ($acceptedCount dari ${req.items.size} item diterima)",
                        bold = true,
                        align = CellAlign.RIGHT,
                        colSpan = 5,
                        fillHex = ReportPalette.HEADER_FILL_HEX
                    ),
                    ReportCell.text(
                        text = IndonesianNumber.formatRupiah(totalApproved),
                        bold = true,
                        align = CellAlign.RIGHT,
                        fillHex = ReportPalette.HEADER_FILL_HEX
                    ),
                    ReportCell.text("", align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                ),
                style = RowStyle.TOTAL,
                cantSplit = true
            )
        }

        val itemHeaders = mutableListOf(
            ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
            ReportCell.text("Nama Barang", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
            ReportCell.text("Spesifikasi, Toko & Catatan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
            ReportCell.text("Jumlah", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
            ReportCell.text("Est. Harga\nSatuan (Rp)", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
            ReportCell.text("Subtotal (Rp)", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
        )
        if (isScreened) {
            itemHeaders += ReportCell.text("Keputusan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
        }

        val itemWidths = if (isScreened) {
            listOf(0.8f, 3.6f, 4.0f, 1.6f, 2.1f, 2.3f, 2.6f)
        } else {
            listOf(0.8f, 4.4f, 4.6f, 1.8f, 2.6f, 2.8f)
        }

        blocks += ReportBlock.TableBlock(
            colWidthsCm = itemWidths,
            headerRows = listOf(TableRow(cells = itemHeaders, cantSplit = true)),
            dataRows = itemRows,
            repeatHeader = true,
            defaultFontSizePt = 9.5f
        )

        blocks += ReportBlock.SpacerBlock(0.18f)
        val terbilangAmount = if (isScreened) totalApproved else totalSubmitted
        val terbilangPrefix = if (isScreened) "Terbilang (disetujui): " else "Terbilang: "
        val words = IndonesianNumber.terbilang(terbilangAmount).replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
        }
        blocks += ReportBlock.NoteBlock(
            boldPrefix = terbilangPrefix,
            text = "$words rupiah",
            italic = true,
            fontSizePt = 9.5f
        )

        // Signature Block (without approval history across all approval modes)
        val sigBlock = SignerResolver.buildSignatureBlock(
            resolvedSigners = input.resolvedSigners,
            cityLine = input.generalInfo.city,
            dateLong = IndonesianNumber.formatTanggalPanjang(input.printedAtMs, tz),
            isProcurement = true
        )
        if (sigBlock != null) {
            blocks += ReportBlock.SpacerBlock(0.45f)
            blocks += sigBlock
        }

        val docNo = req.requestNo.trim().ifBlank { req.id.ifBlank { "-" } }
        val printerName = input.printedByName.trim().ifBlank { "Pengguna SIMLAB" }
        val printedAtStr = IndonesianNumber.formatDateTimeWib(input.printedAtMs, tz)
        if (cleanVerificationCode.isNotBlank()) {
            blocks += ReportBlock.SpacerBlock(0.35f)
            blocks += ReportBlock.VerificationBlock(
                verificationCode = cleanVerificationCode,
                docNo = docNo,
                qrImageKey = verifyQrKey,
                issuedAtText = printedAtStr,
                issuedByText = printerName,
                captionText = "Pindai QR atau masukkan Kode Verifikasi di menu Verifikasi Dokumen pada aplikasi SIMLAB untuk memastikan keaslian dokumen."
            )
        }
        val footerLeft = if (cleanVerificationCode.isNotBlank()) {
            "Dicetak oleh $printerName melalui SIMLAB • $printedAtStr • No. $docNo • Verifikasi: $cleanVerificationCode"
        } else {
            "Dicetak oleh $printerName melalui SIMLAB • $printedAtStr • No. $docNo"
        }

        return ReportDocument(
            orientation = Orientation.PORTRAIT,
            marginsCm = Margins(topCm = 2.0f, bottomCm = 1.9f, leftCm = 2.0f, rightCm = 2.0f),
            blocks = blocks,
            footerLeft = footerLeft,
            images = images
        )
    }


    fun itemTypeLabelId(type: ProcurementItemType): String = when (type) {
        ProcurementItemType.EQUIPMENT -> "Alat"
        ProcurementItemType.SUPPLY -> "Bahan"
    }

    fun priorityLabelId(priority: ProcurementPriority): String = when (priority) {
        ProcurementPriority.LOW -> "Rendah"
        ProcurementPriority.NORMAL -> "Normal"
        ProcurementPriority.HIGH -> "Tinggi"
        ProcurementPriority.URGENT -> "Mendesak"
    }

    fun statusLabelId(status: ProcurementStatus): String = when (status) {
        ProcurementStatus.DRAFT -> "Draft"
        ProcurementStatus.SUBMITTED -> "Menunggu ACC"
        ProcurementStatus.REVISION_REQUESTED -> "Perlu Revisi"
        ProcurementStatus.REJECTED -> "Ditolak"
        ProcurementStatus.CANCELLED -> "Dibatalkan"
        ProcurementStatus.APPROVED -> "Disetujui"
        ProcurementStatus.SCREENED -> "Disaring Creator"
    }

    fun approvalModeLabelId(mode: ProcurementApprovalMode): String = when (mode) {
        ProcurementApprovalMode.REQUIRED_BOTH -> "Wajib Keduanya"
        ProcurementApprovalMode.EITHER_ONE -> "Salah Satu"
        ProcurementApprovalMode.NONE -> "Tanpa Persetujuan"
    }

    fun stageStateLabelId(state: ProcurementStageState): String = when (state) {
        ProcurementStageState.PENDING -> "Menunggu"
        ProcurementStageState.APPROVED -> "Disetujui"
        ProcurementStageState.REJECTED -> "Ditolak"
        ProcurementStageState.REVISION -> "Revisi"
        ProcurementStageState.SKIPPED -> "Dilewati Kebijakan"
        ProcurementStageState.AUTO_PASSED_24H -> "Lolos Otomatis 24 Jam"
    }

    fun decisionLabelId(decision: ProcurementDecision): String = when (decision) {
        ProcurementDecision.ACCEPTED -> "Diterima"
        ProcurementDecision.REJECTED -> "Ditolak"
    }

    fun roleLabelId(roleCode: String): String = when (roleCode.trim().lowercase(Locale.ROOT)) {
        UserRole.CREATOR_WEB.code -> "Creator Web"
        UserRole.KAPROG.code -> "Kaprog"
        UserRole.KEPALA_LAB_TIK.code -> "Kepala Lab"
        UserRole.STAF_LAB.code -> "Staf Lab"
        else -> UserRole.fromCode(roleCode).shortName
    }
}
