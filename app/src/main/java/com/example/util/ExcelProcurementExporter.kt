package com.example.util

import android.content.Context
import android.util.Log
import com.example.data.model.procurement.ProcurementApprovalMode
import com.example.data.model.procurement.ProcurementDecision
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStage
import com.example.data.model.procurement.ProcurementStageState
import com.example.data.model.procurement.ProcurementStatus
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.shared.AppLanguage
import com.example.domain.procurement.ProcurementWorkflow
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.ExcelExportFormatters.buildExcelFilename
import com.example.util.ExcelExportFormatters.buildHeaderRows
import com.example.util.ExcelExportFormatters.dateOnlyFormat
import com.example.util.ExcelExportFormatters.humanDateFormat
import com.example.util.ExcelExportFormatters.shareFile
import com.example.util.ExcelExportFormatters.textCells
import com.example.util.ExcelExportFormatters.writeMultiSheetXlsxFile
import com.example.util.ExcelExportFormatters.writeXlsxFile
import java.io.File

internal object ExcelProcurementExporter {

    fun exportProcurementCreatorQueue(
        context: Context,
        requests: List<ProcurementRequest>,
        labFilter: String = "ALL",
        majorFilter: String = "ALL",
        priorityFilter: String = "ALL",
        itemTypeFilter: String = "ALL",
        actorName: String = "Creator Web",
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> = exportProcurementMultiWorkbook(
        context = context,
        requests = requests,
        reportTitleId = "ANTREAN PENGAJUAN ALAT & BAHAN (CREATOR WEB)",
        reportTitleEn = "EQUIPMENT & SUPPLY REQUESTS CREATOR QUEUE",
        filenamePrefixId = "SIMLAB_AntreanPengajuan",
        filenamePrefixEn = "SIMLAB_ProcurementQueue",
        shareTitleId = "Ekspor Antrean Pengajuan Alat & Bahan",
        shareTitleEn = "Procurement Queue Export",
        labFilter = labFilter,
        majorFilter = majorFilter,
        priorityFilter = priorityFilter,
        itemTypeFilter = itemTypeFilter,
        actorName = actorName,
        language = language,
        shareAfterExport = shareAfterExport
    )

    fun exportProcurementRequests(
        context: Context,
        requests: List<ProcurementRequest>,
        labFilter: String = "ALL",
        majorFilter: String = "ALL",
        priorityFilter: String = "ALL",
        itemTypeFilter: String = "ALL",
        actorName: String = "Lab Manager",
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> = exportProcurementMultiWorkbook(
        context = context,
        requests = requests,
        reportTitleId = "DAFTAR PENGAJUAN ALAT & BAHAN LABORATORIUM",
        reportTitleEn = "LABORATORY EQUIPMENT & SUPPLY REQUESTS LIST",
        filenamePrefixId = "SIMLAB_DaftarPengajuan",
        filenamePrefixEn = "SIMLAB_ProcurementRequests",
        shareTitleId = "Laporan Daftar Pengajuan Alat & Bahan",
        shareTitleEn = "Procurement Requests Report",
        labFilter = labFilter,
        majorFilter = majorFilter,
        priorityFilter = priorityFilter,
        itemTypeFilter = itemTypeFilter,
        actorName = actorName,
        language = language,
        shareAfterExport = shareAfterExport
    )

    private fun exportProcurementMultiWorkbook(
        context: Context,
        requests: List<ProcurementRequest>,
        reportTitleId: String,
        reportTitleEn: String,
        filenamePrefixId: String,
        filenamePrefixEn: String,
        shareTitleId: String,
        shareTitleEn: String,
        labFilter: String,
        majorFilter: String,
        priorityFilter: String,
        itemTypeFilter: String,
        actorName: String,
        language: AppLanguage?,
        shareAfterExport: Boolean = true
    ): Result<File> {
        val lang = ExcelExportHelper.resolveLanguage(context, language)
        return try {
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val dateFmt = dateOnlyFormat(lang)
            val totalItems = requests.sumOf { req ->
                if (itemTypeFilter == "ALL") req.items.size
                else req.items.count { it.itemType.equals(itemTypeFilter, ignoreCase = true) }
            }
            val totalItemQty = requests.sumOf { req ->
                req.items
                    .filter { itemTypeFilter == "ALL" || it.itemType.equals(itemTypeFilter, ignoreCase = true) }
                    .sumOf { it.quantity.coerceAtLeast(0) }
            }
            val grandEstimatedCost = requests.sumOf { req ->
                req.items
                    .filter { itemTypeFilter == "ALL" || it.itemType.equals(itemTypeFilter, ignoreCase = true) }
                    .sumOf { it.subtotalEstimate }
            }
            val filterSummary = buildString {
                if (majorFilter != "ALL") append("Jurusan: $majorFilter")
                if (priorityFilter != "ALL") {
                    if (isNotEmpty()) append(" • ")
                    append("Prioritas: $priorityFilter")
                }
                if (itemTypeFilter != "ALL") {
                    if (isNotEmpty()) append(" • ")
                    append("Jenis: $itemTypeFilter")
                }
            }.ifBlank { null }

            val summarySheetName = SimlabStrings.pick(lang, "Ringkasan Pengajuan", "Requests Summary")
            val itemSheetName = SimlabStrings.pick(lang, "Rincian Item", "Itemized Details")
            val safeItemSheetName = XlsxExportWriter.sanitizeSheetName(
                itemSheetName,
                setOf(summarySheetName.lowercase())
            )
            val itemSheetRef = "'${safeItemSheetName.replace("'", "''")}'"

            // Sheet 2: Itemized Breakdown (built first so we know exact item row range for Sheet 1 cross-sheet formulas)
            val itemRows = mutableListOf<XlsxExportWriter.SheetRow>()
            itemRows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(
                        lang,
                        "RINCIAN ITEM PENGAJUAN ALAT & BAHAN",
                        "ITEMIZED EQUIPMENT & SUPPLY REQUESTS"
                    ),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Total Item Terfilter: $totalItems | Estimasi Total: Rp $grandEstimatedCost",
                        "Total Filtered Items: $totalItems | Total Estimate: IDR $grandEstimatedCost"
                    ),
                    categoryLabel = filterSummary,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )
            itemRows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No",
                        SimlabStrings.pick(lang, "No. Pengajuan", "Request No"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Jurusan", "Major"),
                        SimlabStrings.pick(lang, "Prioritas", "Priority"),
                        SimlabStrings.pick(lang, "Nama Item", "Item Name"),
                        SimlabStrings.pick(lang, "Jenis", "Type"),
                        SimlabStrings.pick(lang, "Kategori", "Category"),
                        SimlabStrings.pick(lang, "Jumlah", "Qty"),
                        SimlabStrings.pick(lang, "Satuan", "Unit"),
                        SimlabStrings.pick(lang, "Estimasi Harga (Rp)", "Est. Unit Price (IDR)"),
                        SimlabStrings.pick(lang, "Subtotal (Rp)", "Subtotal (IDR)"),
                        SimlabStrings.pick(lang, "Spesifikasi", "Specification"),
                        SimlabStrings.pick(lang, "Link / Alamat Toko", "Store Link / Address"),
                        SimlabStrings.pick(lang, "Catatan", "Notes"),
                        SimlabStrings.pick(lang, "Keputusan Saring", "Screening Decision"),
                        SimlabStrings.pick(lang, "Catatan Saring", "Screening Note")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )
            val itemFirstDataRow = itemRows.size + 1
            var itemRowIdx = 0
            requests.forEach { req ->
                val reqNoKey = req.requestNo.ifBlank { req.id }
                req.items.forEachIndexed { idx, item ->
                    if (itemTypeFilter == "ALL" || item.itemType.equals(itemTypeFilter, ignoreCase = true)) {
                        itemRowIdx++
                        val excelRowNum = itemRows.size + 1
                        val decisionEntry = req.itemDecisions[idx.toString()]
                        val decisionLabel = ProcurementDecision.fromCode(decisionEntry?.decision)?.labelFor(lang)
                            ?: SimlabStrings.pick(lang, "Belum Disaring", "Pending Screening")
                        val rowStyle = if (itemRowIdx % 2 == 0) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                        itemRows.add(
                            XlsxExportWriter.SheetRow(
                                cells = listOf(
                                    XlsxExportWriter.CellValue.Number(itemRowIdx),
                                    XlsxExportWriter.CellValue.Text(reqNoKey),
                                    XlsxExportWriter.CellValue.Text(req.labName.ifBlank { req.labId }),
                                    XlsxExportWriter.CellValue.Text(req.majorCode.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(req.priorityEnum.labelFor(lang)),
                                    XlsxExportWriter.CellValue.Text(item.name),
                                    XlsxExportWriter.CellValue.Text(item.itemTypeEnum.labelFor(lang)),
                                    XlsxExportWriter.CellValue.Text(item.category.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Number(item.quantity.coerceAtLeast(0)),
                                    XlsxExportWriter.CellValue.Text(item.unit.ifBlank { "unit" }),
                                    XlsxExportWriter.CellValue.Number(item.estUnitPrice.coerceAtLeast(0L).toDouble(), isCurrency = true),
                                    XlsxExportWriter.CellValue.Formula("I$excelRowNum*K$excelRowNum", item.subtotalEstimate.toDouble(), isCurrency = true),
                                    XlsxExportWriter.CellValue.Text(item.specification.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(item.storeLocation.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(item.notes.ifBlank { "-" }),
                                    XlsxExportWriter.CellValue.Text(decisionLabel),
                                    XlsxExportWriter.CellValue.Text(decisionEntry?.note.orEmpty().ifBlank { "-" })
                                ),
                                style = rowStyle
                            )
                        )
                    }
                }
            }
            val itemLastDataRow = itemRows.size
            itemRows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL ITEM", "TOTAL ITEMS")),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (itemRowIdx > 0) {
                            XlsxExportWriter.CellValue.Formula("COUNTA(F$itemFirstDataRow:F$itemLastDataRow)", itemRowIdx.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (itemRowIdx > 0) {
                            XlsxExportWriter.CellValue.Formula("SUM(I$itemFirstDataRow:I$itemLastDataRow)", totalItemQty.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (itemRowIdx > 0) {
                            XlsxExportWriter.CellValue.Formula("SUM(L$itemFirstDataRow:L$itemLastDataRow)", grandEstimatedCost.toDouble(), isCurrency = true)
                        } else {
                            XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text("")
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            // Sheet 1: Requests Summary
            val summaryRows = mutableListOf<XlsxExportWriter.SheetRow>()
            summaryRows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(lang, reportTitleId, reportTitleEn),
                    labFilter = labFilter,
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Total Pengajuan: ${requests.size} | Total Item: $totalItems | Estimasi Total: Rp $grandEstimatedCost",
                        "Total Requests: ${requests.size} | Total Items: $totalItems | Total Estimate: IDR $grandEstimatedCost"
                    ),
                    categoryLabel = filterSummary,
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )
            summaryRows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(
                        "No",
                        SimlabStrings.pick(lang, "No. Pengajuan", "Request No"),
                        SimlabStrings.labRoom(lang),
                        SimlabStrings.pick(lang, "Jurusan", "Major"),
                        SimlabStrings.pick(lang, "Judul Pengajuan", "Request Title"),
                        SimlabStrings.pick(lang, "Prioritas", "Priority"),
                        SimlabStrings.pick(lang, "Status", "Status"),
                        SimlabStrings.pick(lang, "Pengaju", "Requester"),
                        SimlabStrings.pick(lang, "Dibutuhkan", "Needed By"),
                        SimlabStrings.pick(lang, "Jumlah Item", "Items"),
                        SimlabStrings.pick(lang, "Estimasi Biaya (Rp)", "Estimated Cost (IDR)"),
                        SimlabStrings.pick(lang, "Catatan Creator", "Creator Note")
                    ),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )
            val sumFirstDataRow = summaryRows.size + 1
            requests.forEachIndexed { idx, req ->
                val r = summaryRows.size + 1
                val filteredItems = req.items.filter {
                    itemTypeFilter == "ALL" || it.itemType.equals(itemTypeFilter, ignoreCase = true)
                }
                val filteredSubtotal = filteredItems.sumOf { it.subtotalEstimate }
                val itemCountFormula = if (itemRowIdx > 0) {
                    XlsxExportWriter.CellValue.Formula(
                        "COUNTIF($itemSheetRef!\$B\$${itemFirstDataRow}:\$B\$${itemLastDataRow},B$r)",
                        filteredItems.size.toDouble()
                    )
                } else {
                    XlsxExportWriter.CellValue.Number(0)
                }
                val subtotalFormula = if (itemRowIdx > 0) {
                    XlsxExportWriter.CellValue.Formula(
                        "SUMIF($itemSheetRef!\$B\$${itemFirstDataRow}:\$B\$${itemLastDataRow},B$r,$itemSheetRef!\$L\$${itemFirstDataRow}:\$L\$${itemLastDataRow})",
                        filteredSubtotal.toDouble(),
                        isCurrency = true
                    )
                } else {
                    XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                }
                summaryRows.add(
                    XlsxExportWriter.SheetRow(
                        cells = listOf(
                            XlsxExportWriter.CellValue.Number(idx + 1),
                            XlsxExportWriter.CellValue.Text(req.requestNo.ifBlank { req.id }),
                            XlsxExportWriter.CellValue.Text(req.labName.ifBlank { req.labId }),
                            XlsxExportWriter.CellValue.Text(req.majorCode.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(req.title),
                            XlsxExportWriter.CellValue.Text(req.priorityEnum.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(req.statusEnum.labelFor(lang)),
                            XlsxExportWriter.CellValue.Text(req.createdByName.ifBlank { "-" }),
                            XlsxExportWriter.CellValue.Text(req.neededBy?.toDate()?.let { dateFmt.format(it) } ?: "-"),
                            itemCountFormula,
                            subtotalFormula,
                            XlsxExportWriter.CellValue.Text(req.creatorReview.note.ifBlank { "-" })
                        ),
                        style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                    )
                )
            }
            val sumLastDataRow = summaryRows.size
            summaryRows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL KESELURUHAN", "GRAND TOTAL")),
                        if (requests.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("COUNTA(B$sumFirstDataRow:B$sumLastDataRow)", requests.size.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        XlsxExportWriter.CellValue.Text(""),
                        if (requests.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("SUM(J$sumFirstDataRow:J$sumLastDataRow)", totalItems.toDouble())
                        } else {
                            XlsxExportWriter.CellValue.Number(0)
                        },
                        if (requests.isNotEmpty()) {
                            XlsxExportWriter.CellValue.Formula("SUM(K$sumFirstDataRow:K$sumLastDataRow)", grandEstimatedCost.toDouble(), isCurrency = true)
                        } else {
                            XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                        },
                        XlsxExportWriter.CellValue.Text("")
                    ),
                    style = XlsxExportWriter.RowStyle.SUMMARY
                )
            )

            val sheets = listOf(
                XlsxExportWriter.WorkbookSheet(
                    name = summarySheetName,
                    columnWidths = listOf(6.0, 18.0, 18.0, 10.0, 28.0, 14.0, 16.0, 20.0, 14.0, 12.0, 18.0, 28.0),
                    rows = summaryRows
                ),
                XlsxExportWriter.WorkbookSheet(
                    name = itemSheetName,
                    columnWidths = listOf(6.0, 18.0, 16.0, 10.0, 12.0, 24.0, 12.0, 14.0, 10.0, 10.0, 18.0, 18.0, 24.0, 28.0, 24.0, 16.0, 24.0),
                    rows = itemRows
                )
            )
            val filename = buildExcelFilename(
                SimlabStrings.pick(lang, filenamePrefixId, filenamePrefixEn),
                filterSummary
            )
            val file = writeMultiSheetXlsxFile(context, filename, sheets)
            if (shareAfterExport) {
                shareFile(
                    context,
                    file,
                    SimlabStrings.pick(lang, shareTitleId, shareTitleEn),
                    generalInfo.schoolName,
                    generalInfo.appTitle,
                    lang
                )
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed procurement workbook export", e)
            Result.failure(e)
        }
    }

    fun exportProcurementRequest(
        context: Context,
        request: ProcurementRequest,
        actorName: String = "Lab Manager",
        language: AppLanguage? = null,
        shareAfterExport: Boolean = true
    ): Result<File> {
        val lang = ExcelExportHelper.resolveLanguage(context, language)
        return try {
            val generalInfo = SystemConfigRepository.getCachedGeneralInfoStatic(context)
            val dateFmt = dateOnlyFormat(lang)
            val humanFmt = humanDateFormat(lang, generalInfo.timeZoneId)
            val isScreened = request.statusEnum == ProcurementStatus.SCREENED
            val reqNo = request.requestNo.ifBlank { request.id.ifBlank { "PENGAJUAN" } }
            val acceptedLabel = ProcurementDecision.ACCEPTED.labelFor(lang)
            val rows = mutableListOf<XlsxExportWriter.SheetRow>()

            rows.addAll(
                buildHeaderRows(
                    reportTitle = SimlabStrings.pick(
                        lang,
                        "FORMULIR PENGAJUAN ALAT & BAHAN LABORATORIUM ($reqNo)",
                        "LABORATORY EQUIPMENT & SUPPLY REQUEST FORM ($reqNo)"
                    ),
                    labFilter = request.labId.ifBlank { "ALL" },
                    actorName = actorName,
                    totalRowsLabel = SimlabStrings.pick(
                        lang,
                        "Status: ${request.statusEnum.labelFor(lang)} (${request.approvalModeEnum.labelFor(lang)}) | Prioritas: ${request.priorityEnum.labelFor(lang)}",
                        "Status: ${request.statusEnum.labelFor(lang)} (${request.approvalModeEnum.labelFor(lang)}) | Priority: ${request.priorityEnum.labelFor(lang)}"
                    ),
                    categoryLabel = request.majorCode.takeIf { it.isNotBlank() },
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    timeZoneId = generalInfo.timeZoneId,
                    language = lang
                )
            )

            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Judul Pengajuan", "Request Title")),
                        XlsxExportWriter.CellValue.Text(request.title.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Pemohon", "Requester")),
                        XlsxExportWriter.CellValue.Text(request.createdByName.ifBlank { "-" })
                    ),
                    style = XlsxExportWriter.RowStyle.META
                )
            )
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Alasan / Kebutuhan", "Justification")),
                        XlsxExportWriter.CellValue.Text(request.reason.ifBlank { "-" }),
                        XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "Dibutuhkan Sebelum", "Needed By")),
                        XlsxExportWriter.CellValue.Text(request.neededBy?.toDate()?.let { dateFmt.format(it) } ?: "-")
                    ),
                    style = XlsxExportWriter.RowStyle.META
                )
            )
            rows.add(XlsxExportWriter.SheetRow(cells = emptyList(), style = XlsxExportWriter.RowStyle.BLANK))

            val headers = mutableListOf(
                "No",
                SimlabStrings.pick(lang, "Nama Barang", "Item Name"),
                SimlabStrings.pick(lang, "Jenis", "Type"),
                SimlabStrings.pick(lang, "Kategori", "Category"),
                SimlabStrings.pick(lang, "Jumlah", "Qty"),
                SimlabStrings.pick(lang, "Satuan", "Unit"),
                SimlabStrings.pick(lang, "Est. Harga Satuan (Rp)", "Est. Unit Price (IDR)"),
                SimlabStrings.pick(lang, "Subtotal (Rp)", "Subtotal (IDR)"),
                SimlabStrings.pick(lang, "Spesifikasi", "Specification"),
                SimlabStrings.pick(lang, "Link Toko Online / Alamat Toko", "Store Link / Address"),
                SimlabStrings.pick(lang, "Catatan", "Notes")
            )
            if (isScreened) {
                headers += SimlabStrings.pick(lang, "Keputusan Saring", "Screening Decision")
                headers += SimlabStrings.pick(lang, "Catatan Saring", "Screening Note")
            }
            rows.add(
                XlsxExportWriter.SheetRow(
                    cells = textCells(*headers.toTypedArray()),
                    style = XlsxExportWriter.RowStyle.HEADER
                )
            )

            val firstItemRow = rows.size + 1
            var totalQty = 0
            var acceptedCount = 0
            var acceptedQty = 0
            var approvedTotal = 0L
            request.items.forEachIndexed { idx, item ->
                val r = rows.size + 1
                val qty = item.quantity.coerceAtLeast(0)
                val unitPrice = item.estUnitPrice.coerceAtLeast(0L)
                val subtotal = item.subtotalEstimate
                totalQty += qty

                val decEntry = request.itemDecisions[idx.toString()]
                val decEnum = ProcurementDecision.fromCode(decEntry?.decision) ?: ProcurementDecision.ACCEPTED
                if (!isScreened || decEnum == ProcurementDecision.ACCEPTED) {
                    acceptedCount++
                    acceptedQty += qty
                    approvedTotal += subtotal
                }

                val rowCells = mutableListOf<XlsxExportWriter.CellValue>(
                    XlsxExportWriter.CellValue.Number(idx + 1),
                    XlsxExportWriter.CellValue.Text(item.name.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Text(item.itemTypeEnum.labelFor(lang)),
                    XlsxExportWriter.CellValue.Text(item.category.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Number(qty),
                    XlsxExportWriter.CellValue.Text(item.unit.ifBlank { "unit" }),
                    XlsxExportWriter.CellValue.Number(unitPrice.toDouble(), isCurrency = true),
                    XlsxExportWriter.CellValue.Formula("E$r*G$r", subtotal.toDouble(), isCurrency = true),
                    XlsxExportWriter.CellValue.Text(item.specification.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Text(item.storeLocation.ifBlank { "-" }),
                    XlsxExportWriter.CellValue.Text(item.notes.ifBlank { "-" })
                )
                if (isScreened) {
                    rowCells += XlsxExportWriter.CellValue.Text(decEnum.labelFor(lang))
                    rowCells += XlsxExportWriter.CellValue.Text(decEntry?.note.orEmpty().ifBlank { "-" })
                }
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = rowCells,
                        style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                    )
                )
            }
            val lastItemRow = rows.size

            // Total Estimasi Diajukan row (uses SUM formulas)
            val totalSubmittedCells = mutableListOf<XlsxExportWriter.CellValue>(
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL ESTIMASI DIAJUKAN", "TOTAL SUBMITTED ESTIMATE")),
                if (request.items.isNotEmpty()) {
                    XlsxExportWriter.CellValue.Formula("COUNTA(B$firstItemRow:B$lastItemRow)", request.items.size.toDouble())
                } else {
                    XlsxExportWriter.CellValue.Number(0)
                },
                XlsxExportWriter.CellValue.Text(""),
                if (request.items.isNotEmpty()) {
                    XlsxExportWriter.CellValue.Formula("SUM(E$firstItemRow:E$lastItemRow)", totalQty.toDouble())
                } else {
                    XlsxExportWriter.CellValue.Number(0)
                },
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text(""),
                if (request.items.isNotEmpty()) {
                    XlsxExportWriter.CellValue.Formula("SUM(H$firstItemRow:H$lastItemRow)", request.totalEstimatedCost.toDouble(), isCurrency = true)
                } else {
                    XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                },
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text(""),
                XlsxExportWriter.CellValue.Text("")
            )
            if (isScreened) {
                totalSubmittedCells += XlsxExportWriter.CellValue.Text("")
                totalSubmittedCells += XlsxExportWriter.CellValue.Text("")
            }
            rows.add(XlsxExportWriter.SheetRow(cells = totalSubmittedCells, style = XlsxExportWriter.RowStyle.SUMMARY))

            // Total Estimasi Disetujui row for screened requests (uses COUNTIF & SUMIF formulas)
            if (isScreened) {
                val approvedRowCells = mutableListOf<XlsxExportWriter.CellValue>(
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(SimlabStrings.pick(lang, "TOTAL ESTIMASI DISETUJUI", "TOTAL APPROVED ESTIMATE")),
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    if (request.items.isNotEmpty()) {
                        XlsxExportWriter.CellValue.Formula("SUMIF(L$firstItemRow:L$lastItemRow,\"$acceptedLabel\",E$firstItemRow:E$lastItemRow)", acceptedQty.toDouble())
                    } else {
                        XlsxExportWriter.CellValue.Number(0)
                    },
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    if (request.items.isNotEmpty()) {
                        XlsxExportWriter.CellValue.Formula("SUMIF(L$firstItemRow:L$lastItemRow,\"$acceptedLabel\",H$firstItemRow:H$lastItemRow)", approvedTotal.toDouble(), isCurrency = true)
                    } else {
                        XlsxExportWriter.CellValue.Number(0.0, isCurrency = true)
                    },
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    XlsxExportWriter.CellValue.Text(""),
                    if (request.items.isNotEmpty()) {
                        XlsxExportWriter.CellValue.Formula("COUNTIF(L$firstItemRow:L$lastItemRow,\"$acceptedLabel\")", acceptedCount.toDouble())
                    } else {
                        XlsxExportWriter.CellValue.Number(0)
                    },
                    XlsxExportWriter.CellValue.Text("")
                )
                rows.add(XlsxExportWriter.SheetRow(cells = approvedRowCells, style = XlsxExportWriter.RowStyle.SUMMARY))
            }

            // Approval history section (following visibility rules: omitted for NONE, decided stage for EITHER_ONE, both for REQUIRED_BOTH, never Creator Web)
            val kepalaStage = request.approvals[ProcurementWorkflow.STAGE_KEPALA_LAB] ?: ProcurementStage()
            val kaprogStage = request.approvals[ProcurementWorkflow.STAGE_KAPROG] ?: ProcurementStage()
            val decidedStates = setOf(
                ProcurementStageState.APPROVED,
                ProcurementStageState.REJECTED,
                ProcurementStageState.REVISION
            )
            val approvalEntries: List<Pair<String, ProcurementStage>> = when (request.approvalModeEnum) {
                ProcurementApprovalMode.NONE -> emptyList()
                ProcurementApprovalMode.EITHER_ONE -> {
                    val decided = buildList {
                        if (kepalaStage.stageState in decidedStates) add(SimlabStrings.pick(lang, "ACC Kepala Lab", "Lab Head Approval") to kepalaStage)
                        if (kaprogStage.stageState in decidedStates) add(SimlabStrings.pick(lang, "ACC Kaprog", "Program Head Approval") to kaprogStage)
                    }
                    decided.ifEmpty {
                        val autoPassed = buildList {
                            if (kepalaStage.stageState == ProcurementStageState.AUTO_PASSED_24H) add(SimlabStrings.pick(lang, "ACC Kepala Lab", "Lab Head Approval") to kepalaStage)
                            if (kaprogStage.stageState == ProcurementStageState.AUTO_PASSED_24H) add(SimlabStrings.pick(lang, "ACC Kaprog", "Program Head Approval") to kaprogStage)
                        }
                        autoPassed.ifEmpty {
                            listOf(SimlabStrings.pick(lang, "ACC Salah Satu (Kepala Lab / Kaprog)", "Single Approval (Lab Head / Program Head)") to ProcurementStage(state = ProcurementStageState.PENDING.code))
                        }
                    }
                }
                ProcurementApprovalMode.REQUIRED_BOTH -> listOf(
                    SimlabStrings.pick(lang, "ACC Kepala Lab", "Lab Head Approval") to kepalaStage,
                    SimlabStrings.pick(lang, "ACC Kaprog", "Program Head Approval") to kaprogStage
                )
            }

            if (approvalEntries.isNotEmpty()) {
                rows.add(XlsxExportWriter.SheetRow(cells = emptyList(), style = XlsxExportWriter.RowStyle.BLANK))
                rows.add(
                    XlsxExportWriter.SheetRow(
                        cells = textCells(
                            SimlabStrings.pick(lang, "Tahap Persetujuan", "Approval Stage"),
                            SimlabStrings.pick(lang, "Pejabat", "Official"),
                            SimlabStrings.pick(lang, "Keputusan", "Decision"),
                            SimlabStrings.pick(lang, "Waktu", "Timestamp"),
                            SimlabStrings.pick(lang, "Catatan", "Note")
                        ),
                        style = XlsxExportWriter.RowStyle.HEADER
                    )
                )
                approvalEntries.forEachIndexed { idx, (label, stage) ->
                    val isPending = stage.stageState == ProcurementStageState.PENDING
                    val official = if (isPending) "-" else stage.byName.ifBlank { "-" }
                    val timeStr = if (isPending) "-" else stage.at?.toDate()?.let { humanFmt.format(it) } ?: "-"
                    val noteStr = if (isPending) "-" else stage.note.ifBlank { "-" }
                    rows.add(
                        XlsxExportWriter.SheetRow(
                            cells = textCells(label, official, stage.stageState.labelFor(lang), timeStr, noteStr),
                            style = if (idx % 2 == 1) XlsxExportWriter.RowStyle.BODY_ALT else XlsxExportWriter.RowStyle.BODY
                        )
                    )
                }
            }

            val widths = buildList {
                addAll(listOf(6.0, 26.0, 12.0, 18.0, 10.0, 10.0, 18.0, 18.0, 28.0, 32.0, 26.0))
                if (isScreened) {
                    add(16.0)
                    add(26.0)
                }
            }
            val filename = buildExcelFilename("SIMLAB_Pengajuan", reqNo)
            val file = writeXlsxFile(
                context = context,
                filename = filename,
                sheetName = SimlabStrings.pick(lang, "Formulir Pengajuan", "Procurement Form"),
                columnWidths = widths,
                rows = rows
            )
            if (shareAfterExport) {
                shareFile(
                    context = context,
                    file = file,
                    subject = SimlabStrings.pick(lang, "Formulir Pengajuan $reqNo", "Procurement Form $reqNo"),
                    schoolName = generalInfo.schoolName,
                    appTitle = generalInfo.appTitle,
                    language = lang
                )
            }
            Result.success(file)
        } catch (e: Exception) {
            Log.e("ExcelExport", "Failed single procurement export", e)
            Result.failure(e)
        }
    }
}
