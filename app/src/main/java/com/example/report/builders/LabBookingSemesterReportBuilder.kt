package com.example.report.builders

import com.example.data.model.booking.BookingStatus
import com.example.data.model.booking.KbmExclusion
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.repository.governance.SchoolOperationalHours
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.util.ScheduleTimeUtils
import java.text.SimpleDateFormat
import java.util.Locale
import com.example.report.shared.CellAlign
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
import com.example.report.shared.SignerMode
import com.example.report.shared.SignerOptions
import com.example.report.shared.SignerResolver
import com.example.report.shared.TableRow
import com.example.report.shared.defaultSignerOptions

data class LabBookingSemesterReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab? = null, // null = Semua Ruang Lab dalam scope
    val majorName: String,
    val startDateIso: String,
    val endDateIso: String,
    val schoolHours: SchoolOperationalHours,
    val bookings: List<LabBooking>,
    val kbmExclusions: List<KbmExclusion> = emptyList(),
    val allLabs: List<Lab> = emptyList(),
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null,
    val operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy()
)

object LabBookingSemesterReportBuilder {

    const val LOGO_IMAGE_KEY = "school_logo"
    const val MAJOR_LOGO_IMAGE_KEY = "major_logo"
    const val VERIFY_QR_IMAGE_KEY = "verify_qr"

    fun buildDocNo(
        labCode: String?,
        printedAtMs: Long,
        timeZoneId: String = "Asia/Jakarta"
    ): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.ifBlank { "ALL" } ?: "ALL"
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "LAB-SEM/$cleanCode/$ts"
    }

    fun buildFileName(
        labCode: String?,
        startDateIso: String,
        endDateIso: String,
        format: ReportFormat
    ): String {
        val cleanCode = labCode?.trim()?.uppercase(Locale.ROOT)?.replace(Regex("[^A-Z0-9_-]"), "_")?.ifBlank { "ALL" } ?: "ALL"
        val cleanStart = startDateIso.replace("-", "")
        val cleanEnd = endDateIso.replace("-", "")
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Peminjaman_Lab_${cleanCode}_${cleanStart}_${cleanEnd}.$ext"
    }

    fun build(input: LabBookingSemesterReportInput): ReportDocument {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val targetLabCode = input.lab?.code?.trim()?.uppercase(Locale.ROOT).orEmpty().ifBlank { "ALL" }
        val targetLabName = input.lab?.name?.trim()?.ifBlank { targetLabCode } ?: "Semua Ruang Lab dalam Cakupan"
        val majorCode = input.lab?.effectiveMajorCode()?.ifBlank { "ALL" } ?: "UMUM"
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val docNo = buildDocNo(targetLabCode, input.printedAtMs, tz)

        val dateRangeError = ScheduleTimeUtils.validateSemesterRange(input.startDateIso, input.endDateIso)
        require(dateRangeError == null) { dateRangeError ?: "Rentang tanggal semester tidak valid." }

        val periodDays = ScheduleTimeUtils.enumerateDates(input.startDateIso, input.endDateIso)
        val intersectingExclusions = input.kbmExclusions.filter { ex ->
            ex.isActive &&
                ex.intersectsRange(input.startDateIso, input.endDateIso) &&
                ex.appliesToLab(
                    targetLabId = targetLabCode,
                    targetMajorId = input.lab?.effectiveMajorId(),
                    targetMajorCode = input.lab?.effectiveMajorCode()
                )
        }.sortedBy { it.startDateIso }

        val scopedBookings = input.bookings.filter { b ->
            !b.isDummyData && (
                targetLabCode == "ALL" ||
                    b.labId.equals(targetLabCode, ignoreCase = true) ||
                    b.labId.equals("ALL", ignoreCase = true) ||
                    b.applyToAllLabs
                )
        }

        val kbmMasters = scopedBookings
            .filter { it.isKbmSchedule() && (it.status == BookingStatus.APPROVED.code || it.status == BookingStatus.PENDING.code) }
            .sortedWith(
                compareBy<LabBooking>(
                    { ScheduleTimeUtils.WORK_DAYS.indexOfFirst { d -> d.equals(it.dayOfWeek, true) }.let { idx -> if (idx < 0) 99 else idx } },
                    { ScheduleTimeUtils.parseTimeRange(it.lessonHour)?.startMinutes ?: 0 },
                    { it.labId }
                )
            )

        data class KbmSemesterSummary(
            val booking: LabBooking,
            val heldSessions: Int,
            val excludedByTanpaKbm: Int,
            val excludedByEventOrHours: Int
        )

        val heldCounts = mutableMapOf<String, Int>()
        val tanpaKbmSkipCounts = mutableMapOf<String, Int>()
        val overrideSkipCounts = mutableMapOf<String, Int>()

        periodDays.forEach { dayMeta ->
            val res = ScheduleTimeUtils.resolveEffectiveDaySchedule(
                isoDate = dayMeta.isoDate,
                dayName = dayMeta.dayName,
                labFilter = targetLabCode,
                schoolHours = input.schoolHours,
                allBookings = scopedBookings,
                kbmExclusions = intersectingExclusions,
                operationalPolicy = input.operationalPolicy
            )
            res.effectiveKbmEntries.forEach { entry ->
                val key = entry.masterBooking.id.ifBlank {
                    "${entry.masterBooking.labId}_${entry.masterBooking.dayOfWeek}_${entry.masterBooking.lessonHour}_${entry.masterBooking.subjectName}"
                }
                val labMeta = input.lab ?: input.allLabs.firstOrNull {
                    it.code.equals(entry.masterBooking.labId, ignoreCase = true)
                }
                val resolvedMajorId = entry.masterBooking.majorId.ifBlank { labMeta?.effectiveMajorId() }
                val resolvedMajorCode = entry.masterBooking.majorCode.ifBlank { labMeta?.effectiveMajorCode() }
                val dayCal = SchoolCalendarResolver.resolveDay(
                    isoDate = dayMeta.isoDate,
                    policy = input.operationalPolicy,
                    kbmExclusions = intersectingExclusions,
                    labId = entry.masterBooking.labId,
                    majorId = resolvedMajorId,
                    majorCode = resolvedMajorCode
                )
                if (!entry.isCompletelyReplaced && !dayCal.suppressesRegularKbm) {
                    heldCounts[key] = (heldCounts[key] ?: 0) + 1
                } else if (dayCal.suppressesRegularKbm || ScheduleTimeUtils.findMatchingKbmExclusion(
                        isoDate = dayMeta.isoDate,
                        labId = entry.masterBooking.labId,
                        exclusions = intersectingExclusions,
                        majorId = resolvedMajorId,
                        majorCode = resolvedMajorCode
                    ) != null
                ) {
                    tanpaKbmSkipCounts[key] = (tanpaKbmSkipCounts[key] ?: 0) + 1
                } else {
                    overrideSkipCounts[key] = (overrideSkipCounts[key] ?: 0) + 1
                }
            }
        }

        val kbmSummaries = kbmMasters.map { kbm ->
            val key = kbm.id.ifBlank { "${kbm.labId}_${kbm.dayOfWeek}_${kbm.lessonHour}_${kbm.subjectName}" }
            KbmSemesterSummary(
                booking = kbm,
                heldSessions = heldCounts[key] ?: 0,
                excludedByTanpaKbm = tanpaKbmSkipCounts[key] ?: 0,
                excludedByEventOrHours = overrideSkipCounts[key] ?: 0
            )
        }

        val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val regularBookings = scopedBookings
            .filter { !it.isKbmSchedule() }
            .mapNotNull { b ->
                val iso = b.dateString.trim().ifBlank {
                    val ts = b.startTime ?: b.createdAt
                    ts?.toDate()?.let { isoFmt.format(it) }.orEmpty()
                }
                if (iso.isBlank() || iso < input.startDateIso || iso > input.endDateIso) null else (iso to b)
            }
            .sortedWith(
                compareBy<Pair<String, LabBooking>>(
                    { it.first },
                    { ScheduleTimeUtils.extractBookingWindowOnDate(it.second, it.first, input.schoolHours)?.startMinutes ?: 0 },
                    { it.second.labId }
                )
            )

        val totalKbmHeld = kbmSummaries.sumOf { it.heldSessions }
        val totalTanpaKbmSkipped = kbmSummaries.sumOf { it.excludedByTanpaKbm }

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

        val dateLong = IndonesianNumber.formatTanggalPanjang(input.printedAtMs, tz)
        val periodLabel = "${ScheduleTimeUtils.formatIndonesianDate(input.startDateIso)} s.d. ${ScheduleTimeUtils.formatIndonesianDate(input.endDateIso)} (${periodDays.size} hari)"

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
            title = "LAPORAN PEMINJAMAN & KEGIATAN LABORATORIUM (SEMESTER)",
            subtitle = targetLabName.uppercase(Locale.ROOT)
        )
        blocks += ReportBlock.SpacerBlock(0.25f)
        blocks += ReportBlock.InfoGridBlock(
            colWidthsCm = listOf(4.4f, 8.2f, 4.0f, 9.1f),
            rows = listOf(
                InfoGridRow(
                    listOf(
                        InfoGridCell("Nomor Dokumen", docNo),
                        InfoGridCell("Periode Laporan", periodLabel)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Cakupan Ruang Lab", if (targetLabCode == "ALL") targetLabName else "$targetLabName ($targetLabCode)"),
                        InfoGridCell("Tahun Ajaran / Semester", "${input.generalInfo.academicYear.ifBlank { "-" }} – ${input.generalInfo.semester.ifBlank { "-" }}")
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Rekap KBM Tetap", "$totalKbmHeld pertemuan terlaksana ($totalTanpaKbmSkipped sesi dikecualikan Tanpa KBM)"),
                        InfoGridCell("Peminjaman & Kegiatan", "${regularBookings.size} riwayat tercatat (${intersectingExclusions.size} aturan Tanpa KBM)")
                    )
                )
            ),
            fontSizePt = 10f
        )
        blocks += ReportBlock.SpacerBlock(0.3f)

        // Section A: Tanpa KBM Exclusions
        blocks += ReportBlock.SectionTitleBlock("A. PERIODE PENGECUALIAN KBM (TANPA KBM)", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val exclusionRows = if (intersectingExclusions.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Tidak ada aturan Tanpa KBM aktif pada rentang semester ini.",
                            italic = true,
                            colorHex = ReportPalette.TEXT_MUTED,
                            align = CellAlign.CENTER,
                            colSpan = 5
                        )
                    ),
                    cantSplit = true
                )
            )
        } else {
            intersectingExclusions.mapIndexed { idx, ex ->
                val scopeLabel = when (ex.resolvedScopeType()) {
                    KbmExclusion.SCOPE_SCHOOL -> "Seluruh Sekolah"
                    KbmExclusion.SCOPE_MAJOR -> "Jurusan ${ex.majorCode.ifBlank { ex.majorId }}"
                    else -> ex.labName.ifBlank { ex.labId }
                }
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        ReportCell.text("${ScheduleTimeUtils.formatIndonesianDate(ex.startDateIso)} – ${ScheduleTimeUtils.formatIndonesianDate(ex.endDateIso)}", align = CellAlign.CENTER),
                        ReportCell.text(scopeLabel, align = CellAlign.CENTER),
                        ReportCell.text(ex.title, bold = true, align = CellAlign.LEFT),
                        ReportCell.text(ex.reason.ifBlank { "-" }, align = CellAlign.LEFT)
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.1f, 5.4f, 4.0f, 7.2f, 8.0f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Rentang Tanggal", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Cakupan Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Nama Kegiatan / Kondisi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Keterangan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = exclusionRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.1f)
        blocks += ReportBlock.NoteBlock(
            text = "Catatan: Jadwal KBM Tetap pada rentang tanggal Tanpa KBM tidak dihitung sebagai pertemuan terlaksana, namun master jadwal KBM tetap tersimpan.",
            italic = true,
            fontSizePt = 8.5f
        )
        blocks += ReportBlock.SpacerBlock(0.3f)

        // Section B: KBM Summary
        blocks += ReportBlock.SectionTitleBlock("B. REKAP PELAKSANAAN JADWAL KBM TETAP", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val kbmRows = if (kbmSummaries.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada jadwal KBM Tetap pada cakupan ruang lab ini.",
                            italic = true,
                            colorHex = ReportPalette.TEXT_MUTED,
                            align = CellAlign.CENTER,
                            colSpan = 7
                        )
                    ),
                    cantSplit = true
                )
            )
        } else {
            kbmSummaries.mapIndexed { idx, s ->
                val b = s.booking
                val teacher = b.teacherName.ifBlank { b.borrowerName }.ifBlank { "-" }
                val skipNote = when {
                    s.excludedByTanpaKbm > 0 || s.excludedByEventOrHours > 0 ->
                        "Tanpa KBM: ${s.excludedByTanpaKbm}, Event/Libur: ${s.excludedByEventOrHours}"
                    else -> "-"
                }
                TableRow(
                    cells = listOf(
                        ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                        ReportCell.text(b.labName.ifBlank { b.labId }, align = CellAlign.CENTER),
                        ReportCell.text("${b.dayOfWeek}\n${b.lessonHour}", align = CellAlign.CENTER),
                        ReportCell.text("${b.subjectName.ifBlank { b.purpose }}\nGuru: $teacher", align = CellAlign.LEFT),
                        ReportCell.text(b.borrowerClass.ifBlank { "-" }, align = CellAlign.CENTER),
                        ReportCell.text("${s.heldSessions}x", bold = true, colorHex = ReportPalette.TEXT_GREEN, align = CellAlign.CENTER),
                        ReportCell.text(skipNote, align = CellAlign.LEFT)
                    ),
                    cantSplit = true
                )
            }
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.1f, 3.0f, 3.3f, 6.8f, 3.0f, 2.7f, 5.8f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Ruang Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Hari & Jam", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Mata Pelajaran & Guru", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kelas", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Terlaksana", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Dikecualikan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = kbmRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )
        blocks += ReportBlock.SpacerBlock(0.32f)

        // Section C: Regular Bookings & Special Activities History
        blocks += ReportBlock.SectionTitleBlock("C. RIWAYAT LENGKAP PEMINJAMAN LAB & KEGIATAN", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        val regularRows = if (regularBookings.isEmpty()) {
            listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text(
                            text = "Belum ada riwayat peminjaman lab atau kegiatan khusus pada periode ini.",
                            italic = true,
                            colorHex = ReportPalette.TEXT_MUTED,
                            align = CellAlign.CENTER,
                            colSpan = 8
                        )
                    ),
                    cantSplit = true
                )
            )
        } else {
            regularRowsForReport(regularBookings, input.schoolHours)
        }
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 2.8f, 2.5f, 4.4f, 5.8f, 3.0f, 2.6f, 3.6f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tanggal", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Ruang Lab", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Peminjam / Kelas", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Keperluan / Kegiatan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Waktu", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Tipe", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Status", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = regularRows,
            repeatHeader = true,
            defaultFontSizePt = 9.0f
        )

        val sigBlock = SignerResolver.buildSignatureBlock(
            resolvedSigners = input.resolvedSigners,
            cityLine = input.generalInfo.city,
            dateLong = dateLong,
            isProcurement = false
        )
        if (sigBlock != null) {
            blocks += ReportBlock.SpacerBlock(0.55f)
            blocks += sigBlock
        }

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
            orientation = Orientation.LANDSCAPE,
            marginsCm = Margins(topCm = 2.0f, bottomCm = 1.9f, leftCm = 2.0f, rightCm = 2.0f),
            blocks = blocks,
            footerLeft = footerLeft,
            images = images
        )
    }

    private fun regularRowsForReport(
        rows: List<Pair<String, LabBooking>>,
        schoolHours: SchoolOperationalHours
    ): List<TableRow> {
        return rows.mapIndexed { idx, (isoDate, b) ->
            val windowLabel = when {
                b.isFullDay -> "Sehari Penuh"
                else -> ScheduleTimeUtils.extractBookingWindowOnDate(b, isoDate, schoolHours)?.format()
                    ?: b.lessonHour.ifBlank { "-" }
            }
            val typeLabel = when {
                b.isFullDay -> "Event Full-Day"
                b.overrideKbm -> "Kegiatan Khusus"
                else -> "Peminjaman Lab"
            }
            val statusEnum = b.bookingStatus
            val statusColor = when (statusEnum) {
                BookingStatus.APPROVED, BookingStatus.COMPLETED -> ReportPalette.TEXT_GREEN
                BookingStatus.PENDING -> ReportPalette.TEXT_AMBER
                BookingStatus.REJECTED, BookingStatus.CANCELLED -> ReportPalette.TEXT_RED
            }
            val borrowerInfo = buildString {
                append(b.borrowerName.ifBlank { b.teacherName }.ifBlank { "-" })
                if (b.borrowerClass.isNotBlank()) {
                    append("\n(${b.borrowerClass})")
                }
            }
            val labDisplay = when {
                b.labId.equals("ALL", ignoreCase = true) || b.applyToAllLabs -> "Semua Lab"
                else -> b.labName.ifBlank { b.labId }
            }
            TableRow(
                cells = listOf(
                    ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                    ReportCell.text(ScheduleTimeUtils.formatIndonesianDate(isoDate), align = CellAlign.CENTER),
                    ReportCell.text(labDisplay, align = CellAlign.CENTER),
                    ReportCell.text(borrowerInfo, align = CellAlign.LEFT),
                    ReportCell.text(b.purpose.ifBlank { b.subjectName }.ifBlank { "-" }, align = CellAlign.LEFT),
                    ReportCell.text(windowLabel, align = CellAlign.CENTER),
                    ReportCell.text(typeLabel, align = CellAlign.CENTER),
                    ReportCell.text(statusEnum.displayName, bold = true, colorHex = statusColor, align = CellAlign.CENTER)
                ),
                cantSplit = true
            )
        }
    }
}
