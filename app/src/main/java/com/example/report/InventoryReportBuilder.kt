package com.example.report

import com.example.data.model.Asset
import com.example.data.model.AssetStatus
import com.example.data.model.ConsumableItem
import com.example.data.model.Lab
import com.example.data.model.WorkstationUnit
import com.example.data.repository.SystemGeneralInfo
import java.util.Locale

data class InventoryReportInput(
    val generalInfo: SystemGeneralInfo,
    val schoolLogoBytes: ByteArray? = null,
    val majorLogoBytes: ByteArray? = null,
    val lab: Lab,
    val majorName: String,
    val assets: List<Asset>,
    val consumables: List<ConsumableItem> = emptyList(),
    val workstations: List<WorkstationUnit> = emptyList(),
    val includeConsumables: Boolean = true,
    val includeWorkstations: Boolean = true,
    val options: SignerOptions = defaultSignerOptions(),
    val resolvedSigners: List<ResolvedSigner> = emptyList(),
    val printedAtMs: Long = System.currentTimeMillis(),
    val printedByName: String = "",
    val verificationCode: String = "",
    val verificationQrBytes: ByteArray? = null
)

object InventoryReportBuilder {

    const val LOGO_IMAGE_KEY = "school_logo"
    const val MAJOR_LOGO_IMAGE_KEY = "major_logo"
    const val VERIFY_QR_IMAGE_KEY = "verify_qr"

    fun buildDocNo(labCode: String, printedAtMs: Long, timeZoneId: String = "Asia/Jakarta"): String {
        val cleanCode = labCode.trim().uppercase(Locale.ROOT).ifBlank { "LAB" }
        val ts = IndonesianNumber.formatDocNoTimestamp(printedAtMs, timeZoneId)
        return "INV/$cleanCode/$ts"
    }

    fun buildFileName(
        labCode: String,
        printedAtMs: Long,
        format: ReportFormat,
        timeZoneId: String = "Asia/Jakarta"
    ): String {
        val cleanCode = labCode.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9_-]"), "_").ifBlank { "LAB" }
        val date = IndonesianNumber.formatFileDate(printedAtMs, timeZoneId)
        val ext = if (format == ReportFormat.DOCX) "docx" else "pdf"
        return "Laporan_Inventaris_${cleanCode}_$date.$ext"
    }

    fun build(input: InventoryReportInput): ReportDocument {
        val tz = input.generalInfo.timeZoneId.ifBlank { "Asia/Jakarta" }
        val labCode = input.lab.code.trim().uppercase(Locale.ROOT).ifBlank { input.lab.id.trim().uppercase(Locale.ROOT) }
        val majorCode = input.lab.effectiveMajorCode()
        val majorDisplay = input.majorName.trim().ifBlank { majorCode }
        val docNo = buildDocNo(labCode, input.printedAtMs, tz)

        val activeAssets = input.assets.filter {
            it.assetStatus != AssetStatus.DISPOSED && !it.isDummyData
        }

        // Group categories case-insensitively, preserving first display name (or trimmed)
        val categoryBuckets = linkedMapOf<String, MutableList<Asset>>()
        val categoryLabels = linkedMapOf<String, String>()
        for (asset in activeAssets) {
            val rawCat = asset.categoryName.trim().ifBlank { "Lainnya" }
            val key = rawCat.lowercase(Locale.ROOT)
            categoryBuckets.getOrPut(key) { mutableListOf() }.add(asset)
            categoryLabels.putIfAbsent(key, rawCat)
        }
        val sortedCategoryKeys = categoryBuckets.keys.sortedWith { k1, k2 ->
            String.CASE_INSENSITIVE_ORDER.compare(categoryLabels[k1].orEmpty(), categoryLabels[k2].orEmpty())
        }

        data class CategoryRecap(
            val categoryDisplay: String,
            val kindCount: Int,
            val totalUnits: Int,
            val good: Int,
            val minor: Int,
            val heavy: Int,
            val lost: Int,
            val usable: Int
        )

        val assetRows = mutableListOf<TableRow>()
        val recaps = mutableListOf<CategoryRecap>()

        for (catKey in sortedCategoryKeys) {
            val catDisplay = categoryLabels[catKey].orEmpty()
            val catAssets = categoryBuckets[catKey].orEmpty()

            // Banner row
            assetRows += TableRow(
                cells = listOf(
                    ReportCell.text(
                        text = catDisplay.uppercase(Locale.ROOT),
                        bold = true,
                        colorHex = ReportPalette.TEXT_WHITE,
                        fontSizePt = 9.5f,
                        align = CellAlign.CENTER,
                        colSpan = 9,
                        fillHex = ReportPalette.BANNER_FILL_HEX
                    )
                ),
                style = RowStyle.BANNER,
                cantSplit = true,
                keepWithNext = true
            )

            // Group by asset.name within category
            val nameBuckets = linkedMapOf<String, MutableList<Asset>>()
            val nameLabels = linkedMapOf<String, String>()
            for (a in catAssets) {
                val rawName = a.name.trim().ifBlank { "-" }
                val nKey = rawName.lowercase(Locale.ROOT)
                nameBuckets.getOrPut(nKey) { mutableListOf() }.add(a)
                nameLabels.putIfAbsent(nKey, rawName)
            }
            val sortedNameKeys = nameBuckets.keys.sortedWith { k1, k2 ->
                String.CASE_INSENSITIVE_ORDER.compare(nameLabels[k1].orEmpty(), nameLabels[k2].orEmpty())
            }

            var catKinds = 0
            var catUnits = 0
            var catGood = 0
            var catMinor = 0
            var catHeavy = 0
            var catLost = 0
            var catUsable = 0

            sortedNameKeys.forEachIndexed { idx, nameKey ->
                catKinds++
                val itemNo = "${idx + 1}."
                val groupDisplayName = nameLabels[nameKey].orEmpty()
                val groupAssets = nameBuckets[nameKey].orEmpty().sortedWith(
                    compareBy<Asset, String>(String.CASE_INSENSITIVE_ORDER) { it.brand.trim() }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.model.trim() }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.code.trim() }
                )

                val gUnits = groupAssets.sumOf { it.totalStock.coerceAtLeast(0) }
                val gGood = groupAssets.sumOf { it.effectiveGoodCount() }
                val gMinor = groupAssets.sumOf { it.effectiveMinorDamageCount() }
                val gHeavy = groupAssets.sumOf { it.effectiveHeavyDamageCount() }
                val gLost = groupAssets.sumOf { it.effectiveLostCount() }
                val gUsable = groupAssets.sumOf { it.usableUnits() }

                catUnits += gUnits
                catGood += gGood
                catMinor += gMinor
                catHeavy += gHeavy
                catLost += gLost
                catUsable += gUsable

                val hasAnyBrand = groupAssets.any { it.brand.trim().isNotBlank() }
                val useParentDetail = groupAssets.size > 1 || hasAnyBrand

                if (useParentDetail) {
                    val distinctNotes = groupAssets.map { it.notes.trim() }.distinct()
                    val sharedNote = if (distinctNotes.size == 1 && distinctNotes[0].isNotBlank()) distinctNotes[0] else ""

                    assetRows += TableRow(
                        cells = listOf(
                            ReportCell.text(itemNo, align = CellAlign.CENTER, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text("", align = CellAlign.CENTER, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text(groupDisplayName, bold = true, align = CellAlign.LEFT, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text(countOrDash(gUnits), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text(countOrDash(gGood), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text(countOrDash(gMinor), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text(countOrDash(gHeavy), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text(countOrDash(gLost), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.PARENT_FILL_HEX),
                            ReportCell.text(sharedNote, align = CellAlign.LEFT, fillHex = ReportPalette.PARENT_FILL_HEX)
                        ),
                        style = RowStyle.PARENT,
                        cantSplit = true,
                        keepWithNext = true
                    )

                    for (asset in groupAssets) {
                        val brandModel = listOf(asset.brand.trim(), asset.model.trim())
                            .filter { it.isNotBlank() }
                            .joinToString(" ")
                            .ifBlank { asset.name.trim() }
                        val detailNote = if (sharedNote.isNotBlank()) "" else asset.notes.trim()
                        assetRows += TableRow(
                            cells = listOf(
                                ReportCell.text("", align = CellAlign.CENTER),
                                ReportCell.text(asset.code.trim(), align = CellAlign.CENTER),
                                ReportCell.text(brandModel, align = CellAlign.LEFT, indentCm = 0.45f),
                                ReportCell.text(countOrDash(asset.totalStock.coerceAtLeast(0)), align = CellAlign.CENTER),
                                ReportCell.text(countOrDash(asset.effectiveGoodCount()), align = CellAlign.CENTER),
                                ReportCell.text(countOrDash(asset.effectiveMinorDamageCount()), align = CellAlign.CENTER),
                                ReportCell.text(countOrDash(asset.effectiveHeavyDamageCount()), align = CellAlign.CENTER),
                                ReportCell.text(countOrDash(asset.effectiveLostCount()), align = CellAlign.CENTER),
                                ReportCell.text(detailNote, align = CellAlign.LEFT)
                            ),
                            style = RowStyle.NORMAL,
                            cantSplit = true
                        )
                    }
                } else {
                    val single = groupAssets.first()
                    val displayName = if (single.model.trim().isNotBlank()) {
                        "${groupDisplayName} (${single.model.trim()})"
                    } else {
                        groupDisplayName
                    }
                    assetRows += TableRow(
                        cells = listOf(
                            ReportCell.text(itemNo, align = CellAlign.CENTER),
                            ReportCell.text(single.code.trim(), align = CellAlign.CENTER),
                            ReportCell.text(displayName, align = CellAlign.LEFT),
                            ReportCell.text(countOrDash(gUnits), align = CellAlign.CENTER),
                            ReportCell.text(countOrDash(gGood), align = CellAlign.CENTER),
                            ReportCell.text(countOrDash(gMinor), align = CellAlign.CENTER),
                            ReportCell.text(countOrDash(gHeavy), align = CellAlign.CENTER),
                            ReportCell.text(countOrDash(gLost), align = CellAlign.CENTER),
                            ReportCell.text(single.notes.trim(), align = CellAlign.LEFT)
                        ),
                        style = RowStyle.NORMAL,
                        cantSplit = true
                    )
                }
            }

            recaps += CategoryRecap(
                categoryDisplay = catDisplay,
                kindCount = catKinds,
                totalUnits = catUnits,
                good = catGood,
                minor = catMinor,
                heavy = catHeavy,
                lost = catLost,
                usable = catUsable
            )
        }

        if (assetRows.isEmpty()) {
            assetRows += TableRow(
                cells = listOf(
                    ReportCell.text(
                        text = "Belum ada data aset aktif pada laboratorium ini.",
                        italic = true,
                        colorHex = ReportPalette.TEXT_MUTED,
                        align = CellAlign.CENTER,
                        colSpan = 9
                    )
                ),
                style = RowStyle.NORMAL,
                cantSplit = true
            )
        }

        val totalKinds = recaps.sumOf { it.kindCount }
        val totalUnits = recaps.sumOf { it.totalUnits }
        val totalGood = recaps.sumOf { it.good }
        val totalMinor = recaps.sumOf { it.minor }
        val totalHeavy = recaps.sumOf { it.heavy }
        val totalLost = recaps.sumOf { it.lost }
        val totalUsable = recaps.sumOf { it.usable }

        val recapRows = recaps.map { r ->
            TableRow(
                cells = listOf(
                    ReportCell.text(r.categoryDisplay, align = CellAlign.LEFT),
                    ReportCell.text(r.kindCount.toString(), align = CellAlign.CENTER),
                    ReportCell.text(r.totalUnits.toString(), align = CellAlign.CENTER),
                    ReportCell.text(r.good.toString(), align = CellAlign.CENTER),
                    ReportCell.text(r.minor.toString(), align = CellAlign.CENTER),
                    ReportCell.text(r.heavy.toString(), align = CellAlign.CENTER),
                    ReportCell.text(r.lost.toString(), align = CellAlign.CENTER),
                    ReportCell.text("${r.usable} (${IndonesianNumber.formatPercent(r.usable, r.totalUnits)})", align = CellAlign.CENTER)
                ),
                style = RowStyle.NORMAL,
                cantSplit = true
            )
        }.toMutableList()

        recapRows += TableRow(
            cells = listOf(
                ReportCell.text("TOTAL", bold = true, align = CellAlign.LEFT, fillHex = ReportPalette.HEADER_FILL_HEX),
                ReportCell.text(totalKinds.toString(), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                ReportCell.text(totalUnits.toString(), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                ReportCell.text(totalGood.toString(), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                ReportCell.text(totalMinor.toString(), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                ReportCell.text(totalHeavy.toString(), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                ReportCell.text(totalLost.toString(), bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                ReportCell.text(
                    "$totalUsable (${IndonesianNumber.formatPercent(totalUsable, totalUnits)})",
                    bold = true,
                    align = CellAlign.CENTER,
                    fillHex = ReportPalette.HEADER_FILL_HEX
                )
            ),
            style = RowStyle.TOTAL,
            cantSplit = true
        )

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

        val pengelolaInfoName = input.lab.picName.trim().ifBlank { ReportPalette.EMPTY_NAME_PLACEHOLDER }
        val acadYear = input.generalInfo.academicYear.trim().ifBlank { "-" }
        val semester = input.generalInfo.semester.trim().ifBlank { "-" }
        val dateLong = IndonesianNumber.formatTanggalPanjang(input.printedAtMs, tz)
        val majorInfoText = if (majorDisplay.equals(majorCode, ignoreCase = true)) {
            majorCode
        } else {
            "$majorDisplay ($majorCode)"
        }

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
            title = "LAPORAN INVENTARIS LABORATORIUM",
            subtitle = input.lab.name.trim().ifBlank { labCode }.uppercase(Locale.ROOT)
        )
        blocks += ReportBlock.SpacerBlock(0.25f)
        blocks += ReportBlock.InfoGridBlock(
            colWidthsCm = listOf(4.4f, 8.0f, 3.6f, 9.7f),
            rows = listOf(
                InfoGridRow(
                    listOf(
                        InfoGridCell("Nomor Dokumen", docNo),
                        InfoGridCell("Laboratorium", "${input.lab.name.trim().ifBlank { labCode }} ($labCode)")
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Tahun Ajaran / Semester", "$acadYear – $semester"),
                        InfoGridCell("Program Keahlian", majorInfoText)
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Posisi Data", dateLong),
                        InfoGridCell("Lokasi", input.lab.location.trim().ifBlank { "-" })
                    )
                ),
                InfoGridRow(
                    listOf(
                        InfoGridCell("Pengelola Lab", pengelolaInfoName),
                        InfoGridCell(
                            "Ringkasan Aset",
                            "$totalUnits unit ($totalKinds jenis) – Baik $totalGood, R. Ringan $totalMinor, R. Berat $totalHeavy, Hilang $totalLost"
                        )
                    )
                )
            ),
            fontSizePt = 10f
        )
        blocks += ReportBlock.SpacerBlock(0.3f)

        // Section A
        blocks += ReportBlock.SectionTitleBlock("A. DAFTAR ASET LABORATORIUM", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(1.0f, 3.3f, 7.2f, 1.7f, 1.5f, 1.9f, 1.9f, 1.5f, 5.7f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("No", bold = true, align = CellAlign.CENTER, rowSpan = 2, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kode Aset", bold = true, align = CellAlign.CENTER, rowSpan = 2, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Nama Barang / Merek-Model", bold = true, align = CellAlign.CENTER, rowSpan = 2, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Jumlah", bold = true, align = CellAlign.CENTER, rowSpan = 2, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Kondisi", bold = true, align = CellAlign.CENTER, colSpan = 4, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Keterangan", bold = true, align = CellAlign.CENTER, rowSpan = 2, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                ),
                TableRow(
                    cells = listOf(
                        ReportCell.text("Baik", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Rusak\nRingan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Rusak\nBerat", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Hilang", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = assetRows,
            repeatHeader = true,
            defaultFontSizePt = 9.5f
        )
        blocks += ReportBlock.SpacerBlock(0.12f)
        blocks += ReportBlock.NoteBlock(
            text = "Catatan: jumlah dan kondisi pada baris induk dihitung otomatis dari rincian merek/model. Aset berstatus Dihapus/Afkir tidak ikut dihitung.",
            italic = true,
            fontSizePt = 8.5f
        )
        blocks += ReportBlock.SpacerBlock(0.28f)

        // Recap
        blocks += ReportBlock.SectionTitleBlock("REKAPITULASI KONDISI ASET", fontSizePt = 11f, keepWithNext = true)
        blocks += ReportBlock.SpacerBlock(0.12f)
        blocks += ReportBlock.TableBlock(
            colWidthsCm = listOf(6.9f, 2.6f, 2.6f, 2.4f, 2.6f, 2.6f, 2.4f, 3.6f),
            headerRows = listOf(
                TableRow(
                    cells = listOf(
                        ReportCell.text("Kategori", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Jenis Barang", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Total Unit", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Baik", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Rusak Ringan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Rusak Berat", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Hilang", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                        ReportCell.text("Dapat Dipakai (Baik +\nR. Ringan)", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                    ),
                    cantSplit = true
                )
            ),
            dataRows = recapRows,
            repeatHeader = true,
            defaultFontSizePt = 9.5f
        )

        // Optional Section B: Consumables (BHP)
        if (input.includeConsumables) {
            blocks += ReportBlock.SpacerBlock(0.4f)
            blocks += ReportBlock.SectionTitleBlock("B. DAFTAR BAHAN HABIS PAKAI (BHP)", fontSizePt = 11f, keepWithNext = true)
            blocks += ReportBlock.SpacerBlock(0.12f)

            val sortedConsumables = input.consumables.sortedWith(
                compareBy<ConsumableItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name.trim() }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.code.trim() }
            )
            val bhpRows = if (sortedConsumables.isEmpty()) {
                listOf(
                    TableRow(
                        cells = listOf(
                            ReportCell.text(
                                text = "Belum ada data bahan habis pakai (BHP) pada laboratorium ini.",
                                italic = true,
                                colorHex = ReportPalette.TEXT_MUTED,
                                align = CellAlign.CENTER,
                                colSpan = 9
                            )
                        ),
                        cantSplit = true
                    )
                )
            } else {
                sortedConsumables.mapIndexed { idx, item ->
                    val (statusLabel, statusColor) = when {
                        item.isOutOfStock -> "Habis" to ReportPalette.TEXT_RED
                        item.isLowStock -> "Menipis" to ReportPalette.TEXT_AMBER
                        else -> "Aman" to ReportPalette.TEXT_GREEN
                    }
                    TableRow(
                        cells = listOf(
                            ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                            ReportCell.text(item.code.trim().ifBlank { "-" }, align = CellAlign.CENTER),
                            ReportCell.text(item.name.trim().ifBlank { "-" }, align = CellAlign.LEFT),
                            ReportCell.text(item.category.trim().ifBlank { "-" }, align = CellAlign.LEFT),
                            ReportCell.text(item.unit.trim().ifBlank { "pcs" }, align = CellAlign.CENTER),
                            ReportCell.text(item.currentStock.coerceAtLeast(0).toString(), align = CellAlign.CENTER),
                            ReportCell.text(item.minStock.coerceAtLeast(0).toString(), align = CellAlign.CENTER),
                            ReportCell.text(statusLabel, bold = true, colorHex = statusColor, align = CellAlign.CENTER),
                            ReportCell.text(item.notes.trim(), align = CellAlign.LEFT)
                        ),
                        cantSplit = true
                    )
                }
            }

            blocks += ReportBlock.TableBlock(
                colWidthsCm = listOf(1.0f, 3.4f, 6.0f, 3.5f, 2.0f, 2.0f, 2.2f, 2.5f, 3.1f),
                headerRows = listOf(
                    TableRow(
                        cells = listOf(
                            ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Kode", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Nama Bahan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Kategori", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Satuan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Stok", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Stok\nMinimum", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Status", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Keterangan", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                        ),
                        cantSplit = true
                    )
                ),
                dataRows = bhpRows,
                repeatHeader = true,
                defaultFontSizePt = 9.5f
            )
            blocks += ReportBlock.SpacerBlock(0.12f)
            blocks += ReportBlock.NoteBlock(
                text = "Status: Aman = stok di atas minimum; Menipis = stok sama dengan atau di bawah minimum; Habis = stok 0.",
                italic = true,
                fontSizePt = 8.5f
            )
        }

        // Signature block (after section B / recap)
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

        // Optional Lampiran A: Workstation Units
        if (input.includeWorkstations) {
            blocks += ReportBlock.SpacerBlock(0.55f)
            blocks += ReportBlock.SectionTitleBlock("LAMPIRAN A. DAFTAR UNIT WORKSTATION", fontSizePt = 11f, keepWithNext = true)
            blocks += ReportBlock.SpacerBlock(0.12f)

            val sortedUnits = input.workstations.sortedWith { u1, u2 ->
                val nameCmp = String.CASE_INSENSITIVE_ORDER.compare(u1.assetName.trim(), u2.assetName.trim())
                if (nameCmp != 0) nameCmp
                else {
                    val labelCmp = IndonesianNumber.compareNatural(u1.unitLabel, u2.unitLabel)
                    if (labelCmp != 0) labelCmp else String.CASE_INSENSITIVE_ORDER.compare(u1.serialNumber.trim(), u2.serialNumber.trim())
                }
            }

            val unitRows = if (sortedUnits.isEmpty()) {
                listOf(
                    TableRow(
                        cells = listOf(
                            ReportCell.text(
                                text = "Belum ada data unit workstation pada laboratorium ini.",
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
                sortedUnits.mapIndexed { idx, unit ->
                    val maintDate = if (unit.lastMaintenanceAtMs > 0L) {
                        IndonesianNumber.formatTanggalPendek(unit.lastMaintenanceAtMs, tz)
                    } else {
                        "-"
                    }
                    TableRow(
                        cells = listOf(
                            ReportCell.text("${idx + 1}.", align = CellAlign.CENTER),
                            ReportCell.text(unit.unitLabel.trim().ifBlank { "-" }, align = CellAlign.CENTER),
                            ReportCell.text(unit.assetCode.trim().ifBlank { "-" }, align = CellAlign.CENTER),
                            ReportCell.text(unit.assetName.trim().ifBlank { "-" }, align = CellAlign.LEFT),
                            ReportCell.text(unit.serialNumber.trim().ifBlank { "-" }, align = CellAlign.CENTER),
                            ReportCell.text(unit.specsSummary.trim().ifBlank { "-" }, align = CellAlign.LEFT),
                            ReportCell.text(unit.unitCondition.displayName, align = CellAlign.CENTER),
                            ReportCell.text(maintDate, align = CellAlign.CENTER)
                        ),
                        cantSplit = true
                    )
                }
            }

            blocks += ReportBlock.TableBlock(
                colWidthsCm = listOf(1.0f, 2.6f, 3.3f, 4.6f, 3.2f, 6.0f, 2.5f, 2.5f),
                headerRows = listOf(
                    TableRow(
                        cells = listOf(
                            ReportCell.text("No", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Label Unit", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Kode Aset", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Nama Aset", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("No. Seri", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Spesifikasi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Kondisi", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX),
                            ReportCell.text("Perawatan\nTerakhir", bold = true, align = CellAlign.CENTER, fillHex = ReportPalette.HEADER_FILL_HEX)
                        ),
                        cantSplit = true
                    )
                ),
                dataRows = unitRows,
                repeatHeader = true,
                defaultFontSizePt = 9.5f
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

    private fun countOrDash(count: Int): String = if (count <= 0) "-" else count.toString()
}
