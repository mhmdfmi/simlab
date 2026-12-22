package com.example.domain.governance

import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.shared.Lab
import com.example.data.repository.shared.AppLanguage
import com.example.domain.shared.HierarchyReferenceResolver
import com.example.ui.theme.SimlabStrings
import com.example.util.XlsxExportWriter
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipInputStream
import com.example.domain.inventory.AssetStockPolicy

private const val MAX_XLSX_ENTRY_BYTES = 5 * 1024 * 1024
private const val MAX_TOTAL_XLSX_BYTES = 12 * 1024 * 1024
private const val MAX_ZIP_ENTRIES = 100
private const val MAX_IMPORT_DATA_ROWS = 2000
private const val MAX_RAW_MATRIX_ROWS = MAX_IMPORT_DATA_ROWS + 16

enum class BulkImportType {
    ASSETS,
    KBM_SCHEDULES;

    fun label(lang: AppLanguage): String = when (this) {
        ASSETS -> SimlabStrings.pick(lang, "Aset Inventaris", "Inventory Assets")
        KBM_SCHEDULES -> SimlabStrings.pick(lang, "Jadwal KBM Lab", "Lab KBM Schedules")
    }
}

data class ParsedImportAssetRow(
    val rowNumber: Int,
    val code: String,
    val name: String,
    val labId: String,
    val majorId: String,
    val majorCode: String,
    val categoryName: String,
    val categoryId: String = "",
    val brand: String,
    val model: String,
    val goodCount: Int,
    val minorDamageCount: Int,
    val heavyDamageCount: Int,
    val lostCount: Int,
    val totalStock: Int,
    val availableStock: Int,
    val condition: String,
    val status: String,
    val notes: String
)

data class ParsedImportScheduleRow(
    val rowNumber: Int,
    val labId: String,
    val labName: String,
    val majorId: String,
    val majorCode: String,
    val dayOfWeek: String,
    val dateString: String,
    val lessonHour: String,
    val subjectName: String,
    val teacherName: String,
    val className: String,
    val purpose: String
)

data class ImportRowError(
    val rowNumber: Int,
    val columnHint: String,
    val messageId: String,
    val messageEn: String
) {
    fun message(lang: AppLanguage): String = SimlabStrings.pick(lang, messageId, messageEn)
}

data class BulkImportPreview<T>(
    val type: BulkImportType,
    val totalDataRows: Int,
    val validRows: List<T>,
    val errors: List<ImportRowError>
)

object BulkImportParser {

    fun parseCsvMatrix(csvText: String): List<List<String>> {
        val clean = csvText.removePrefix("\uFEFF")
        if (clean.isBlank()) return emptyList()
        val firstLine = clean.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = if (firstLine.count { it == ';' } > firstLine.count { it == ',' }) ';' else ','

        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        val cell = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < clean.length) {
            val ch = clean[i]
            when {
                inQuotes -> {
                    if (ch == '"') {
                        if (i + 1 < clean.length && clean[i + 1] == '"') {
                            cell.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        cell.append(ch)
                    }
                }
                ch == '"' -> inQuotes = true
                ch == delimiter -> {
                    currentRow.add(cell.toString().trim())
                    cell.clear()
                }
                ch == '\r' -> {
                    // skip CR; LF will finish row
                }
                ch == '\n' -> {
                    currentRow.add(cell.toString().trim())
                    if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
                    currentRow = mutableListOf()
                    cell.clear()
                }
                else -> cell.append(ch)
            }
            i++
        }
        if (cell.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(cell.toString().trim())
            if (currentRow.any { it.isNotBlank() }) rows.add(currentRow)
        }
        if (rows.size > MAX_RAW_MATRIX_ROWS) {
            throw IllegalArgumentException("Jumlah baris CSV melebihi batas maksimal $MAX_IMPORT_DATA_ROWS baris data.")
        }
        return rows
    }

    fun parseXlsxMatrix(inputStream: InputStream): List<List<String>> {
        var sharedStringsXml: ByteArray? = null
        var sheet1Xml: ByteArray? = null
        var entryCount = 0
        var totalBytesRead = 0L
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw IllegalArgumentException("Berkas XLSX melebihi batas aman jumlah entri ZIP ($MAX_ZIP_ENTRIES).")
                }
                val name = entry.name.lowercase()
                val shouldRead = !entry.isDirectory && (
                    name == "xl/sharedstrings.xml" ||
                        name == "xl/worksheets/sheet1.xml" ||
                        (sheet1Xml == null && name.startsWith("xl/worksheets/sheet") && name.endsWith(".xml"))
                    )
                if (shouldRead) {
                    val bytes = readZipEntryBounded(zip, MAX_XLSX_ENTRY_BYTES)
                    totalBytesRead += bytes.size
                    if (totalBytesRead > MAX_TOTAL_XLSX_BYTES) {
                        throw IllegalArgumentException("Total ukuran XML XLSX melebihi batas aman (12 MB).")
                    }
                    when {
                        name == "xl/sharedstrings.xml" -> sharedStringsXml = bytes
                        name == "xl/worksheets/sheet1.xml" -> sheet1Xml = bytes
                        sheet1Xml == null -> sheet1Xml = bytes
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        val targetSheet = sheet1Xml
            ?: throw IllegalArgumentException("File XLSX tidak memiliki worksheet yang valid.")
        val sharedStrings = sharedStringsXml?.let { parseSharedStringsXml(it) } ?: emptyList()
        return parseWorksheetXml(targetSheet, sharedStrings)
    }

    private fun readZipEntryBounded(zip: ZipInputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = zip.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                throw IllegalArgumentException("Ukuran isi XML XLSX melebihi batas aman (5 MB).")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun createSafePullParser(bytes: ByteArray): XmlPullParser {
        val xmlText = String(bytes, StandardCharsets.UTF_8)
        if (xmlText.contains("<!DOCTYPE", ignoreCase = true) || xmlText.contains("<!ENTITY", ignoreCase = true)) {
            throw IllegalArgumentException("Deklarasi DOCTYPE/entitas XML eksternal tidak diizinkan dalam berkas XLSX.")
        }
        val factory = XmlPullParserFactory.newInstance()
        val parser = factory.newPullParser()
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false) }
        runCatching { parser.setFeature("http://xml.org/sax/features/external-general-entities", false) }
        runCatching { parser.setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        runCatching { parser.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        parser.setInput(ByteArrayInputStream(bytes), "UTF-8")
        return parser
    }

    private fun parseSharedStringsXml(bytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = createSafePullParser(bytes)
        var inSi = false
        var inT = false
        val current = StringBuilder()
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.DOCDECL) {
                    throw IllegalArgumentException("Deklarasi DOCTYPE XML tidak diizinkan dalam berkas XLSX.")
                }
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "si" -> {
                            inSi = true
                            current.clear()
                        }
                        "t" -> if (inSi) inT = true
                    }
                    XmlPullParser.TEXT -> if (inSi && inT) current.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "t" -> inT = false
                        "si" -> {
                            list.add(current.toString())
                            inSi = false
                        }
                    }
                }
                event = parser.next()
            }
        } catch (e: org.xmlpull.v1.XmlPullParserException) {
            throw IllegalArgumentException("Isi sharedStrings XML pada berkas XLSX tidak valid atau ditolak.", e)
        }
        return list
    }

    private fun parseWorksheetXml(bytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = createSafePullParser(bytes)

        var currentRowMap = sortedMapOf<Int, String>()
        var currentColIdx = -1
        var cellType = ""
        var inValueTag = false
        var inInlineTag = false
        val textBuf = StringBuilder()

        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.DOCDECL) {
                    throw IllegalArgumentException("Deklarasi DOCTYPE XML tidak diizinkan dalam berkas XLSX.")
                }
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "row" -> currentRowMap = sortedMapOf()
                        "c" -> {
                            val ref = parser.getAttributeValue(null, "r").orEmpty()
                            currentColIdx = if (ref.isNotBlank()) columnIndexFromRef(ref) else (currentRowMap.keys.lastOrNull()?.plus(1) ?: 0)
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            textBuf.clear()
                        }
                        "v" -> inValueTag = true
                        "t" -> if (cellType == "inlineStr") inInlineTag = true
                    }
                    XmlPullParser.TEXT -> if (inValueTag || inInlineTag) textBuf.append(parser.text.orEmpty())
                    XmlPullParser.END_TAG -> when (parser.name) {
                        "v" -> inValueTag = false
                        "t" -> inInlineTag = false
                        "c" -> {
                            if (currentColIdx >= 0) {
                                val raw = textBuf.toString().trim()
                                val value = when (cellType) {
                                    "s" -> raw.toIntOrNull()?.let { idx -> sharedStrings.getOrElse(idx) { "" } }.orEmpty()
                                    "b" -> if (raw == "1") "TRUE" else "FALSE"
                                    else -> raw
                                }
                                if (value.isNotEmpty()) {
                                    currentRowMap[currentColIdx] = value
                                }
                            }
                            currentColIdx = -1
                        }
                        "row" -> {
                            if (currentRowMap.isNotEmpty()) {
                                val maxCol = currentRowMap.keys.maxOrNull() ?: 0
                                val rowList = (0..maxCol).map { idx -> currentRowMap[idx]?.trim().orEmpty() }
                                if (rowList.any { it.isNotBlank() }) {
                                    if (rows.size >= MAX_RAW_MATRIX_ROWS) {
                                        throw IllegalArgumentException("Jumlah baris XLSX melebihi batas maksimal $MAX_IMPORT_DATA_ROWS baris data.")
                                    }
                                    rows.add(rowList)
                                }
                            }
                        }
                    }
                }
                event = parser.next()
            }
        } catch (e: org.xmlpull.v1.XmlPullParserException) {
            throw IllegalArgumentException("Isi worksheet XML pada berkas XLSX tidak valid atau ditolak.", e)
        }
        return rows
    }

    internal fun columnIndexFromRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z' || ch in 'a'..'z') {
                col = col * 26 + (ch.uppercaseChar() - 'A' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    fun validateAssetsMatrix(
        rawMatrix: List<List<String>>,
        labs: List<Lab>,
        existingAssetCodes: Set<String>,
        existingAssetIdentitiesByLab: Set<String> = emptySet(),
        categories: List<AssetCategory> = emptyList()
    ): BulkImportPreview<ParsedImportAssetRow> {
        val headerIdx = rawMatrix.indexOfFirst { row ->
            val joined = row.joinToString("|").lowercase()
            joined.contains("name") || joined.contains("nama") || joined.contains("code") || joined.contains("kode")
        }
        if (headerIdx < 0 || headerIdx + 1 >= rawMatrix.size) {
            return BulkImportPreview(
                type = BulkImportType.ASSETS,
                totalDataRows = 0,
                validRows = emptyList(),
                errors = listOf(
                    ImportRowError(
                        rowNumber = 1,
                        columnHint = "Header",
                        messageId = "Header kolom wajib (code/kode, name/nama, labId) atau baris data tidak ditemukan.",
                        messageEn = "Required column header (code, name, labId) or data rows not found."
                    )
                )
            )
        }
        val headers = rawMatrix[headerIdx].map { normalizeHeader(it) }
        val labsByCode = labs.associateBy { it.code.trim().uppercase() }
        val categoryIndex = HierarchyReferenceResolver.indexCategories(categories)
        val seenCodes = existingAssetCodes.map { it.trim().uppercase() }.toMutableSet()
        val seenIdentities = existingIdentitiesNormalize(existingAssetIdentitiesByLab)
        val valid = mutableListOf<ParsedImportAssetRow>()
        val errors = mutableListOf<ImportRowError>()
        val dataRows = rawMatrix.drop(headerIdx + 1)

        dataRows.forEachIndexed { idx, row ->
            val rowNum = headerIdx + idx + 2
            val map = mapRow(headers, row)
            val code = map.pick("code", "kode", "kodeaset", "assetcode").uppercase()
            val name = map.pick("name", "nama", "namaaset", "assetname")
            val labId = map.pick("labid", "lab", "ruanglab", "kodelab").uppercase()
            val category = map.pick("category", "kategori", "categoryname").ifBlank { "Perangkat Keras" }
            val brand = map.pick("brand", "merek", "merk")
            val model = map.pick("model", "tipe", "type")
            val notes = map.pick("notes", "catatan")

            val goodRaw = map.pick("goodcount", "baik", "good")
            val minorRaw = map.pick("minordamagecount", "rusakringan", "minor")
            val heavyRaw = map.pick("heavydamagecount", "rusakberat", "heavy")
            val lostRaw = map.pick("lostcount", "hilang", "lost")
            val totalRaw = map.pick("totalstock", "total", "stok")

            val goodParsed = parseWholeIntCell(goodRaw)
            val minorParsed = parseWholeIntCell(minorRaw)
            val heavyParsed = parseWholeIntCell(heavyRaw)
            val lostParsed = parseWholeIntCell(lostRaw)
            val totalParsed = parseWholeIntCell(totalRaw)

            val hasInvalidNumericCell = (goodRaw.isNotBlank() && goodParsed == null) ||
                (minorRaw.isNotBlank() && minorParsed == null) ||
                (heavyRaw.isNotBlank() && heavyParsed == null) ||
                (lostRaw.isNotBlank() && lostParsed == null) ||
                (totalRaw.isNotBlank() && totalParsed == null)

            val good = goodParsed ?: 0
            val minor = minorParsed ?: 0
            val heavy = heavyParsed ?: 0
            val lost = lostParsed ?: 0
            val fallbackTotal = totalParsed ?: 0
            val rowIdentityKey = "$labId|${AssetStockPolicy.assetIdentityKey(name, brand, model)}"

            when {
                code.isBlank() -> errors.add(
                    ImportRowError(rowNum, "code", "Kode aset wajib diisi.", "Asset code is required.")
                )
                code in seenCodes -> errors.add(
                    ImportRowError(rowNum, "code", "Kode '$code' duplikat atau sudah terdaftar.", "Asset code '$code' is duplicated or already exists.")
                )
                name.isBlank() -> errors.add(
                    ImportRowError(rowNum, "name", "Nama aset wajib diisi.", "Asset name is required.")
                )
                labId.isBlank() || labId !in labsByCode -> errors.add(
                    ImportRowError(rowNum, "labId", "Kode Ruang Lab '$labId' tidak terdaftar.", "Lab Room '$labId' does not exist.")
                )
                rowIdentityKey in seenIdentities -> errors.add(
                    ImportRowError(
                        rowNum,
                        "name",
                        "Aset dengan nama, merek, dan model yang sama ('$name') duplikat atau sudah terdaftar di $labId.",
                        "Asset with identical name, brand, and model ('$name') is duplicated or already exists in $labId."
                    )
                )
                hasInvalidNumericCell -> errors.add(
                    ImportRowError(rowNum, "stock", "Jumlah stok/kondisi harus berupa bilangan bulat valid.", "Stock/condition quantities must be valid whole integers.")
                )
                good < 0 || minor < 0 || heavy < 0 || lost < 0 -> errors.add(
                    ImportRowError(rowNum, "stock", "Jumlah kondisi tidak boleh negatif.", "Condition counts cannot be negative.")
                )
                else -> {
                    val sum = good + minor + heavy + lost
                    val effGood = if (sum == 0 && fallbackTotal > 0) fallbackTotal else good
                    val total = effGood + minor + heavy + lost
                    if (total <= 0) {
                        errors.add(
                            ImportRowError(rowNum, "goodCount", "Total stok unit harus lebih dari 0.", "Total stock units must be greater than 0.")
                        )
                    } else {
                        val lab = labsByCode.getValue(labId)
                        val usable = effGood + minor
                        val cond = AssetStockPolicy.resolveSummaryCondition(effGood, minor, heavy, lost)
                        val status = if (usable > 0) AssetStatus.AVAILABLE.code else AssetStatus.DISPOSED.code
                        seenCodes.add(code)
                        seenIdentities.add(rowIdentityKey)
                        val matchedCat = categoryIndex.resolve(
                            categoryId = null,
                            categoryName = category,
                            preferredScope = CategoryScope.INVENTORY
                        )
                        val resolvedCategoryId = matchedCat?.id.orEmpty()
                        val resolvedCategoryName = matchedCat?.name ?: category.trim().uppercase()
                        valid.add(
                            ParsedImportAssetRow(
                                rowNumber = rowNum,
                                code = code,
                                name = name,
                                labId = lab.code,
                                majorId = lab.effectiveMajorId(),
                                majorCode = lab.effectiveMajorCode(),
                                categoryName = resolvedCategoryName,
                                categoryId = resolvedCategoryId,
                                brand = brand,
                                model = model,
                                goodCount = effGood,
                                minorDamageCount = minor,
                                heavyDamageCount = heavy,
                                lostCount = lost,
                                totalStock = total,
                                availableStock = usable,
                                condition = cond,
                                status = status,
                                notes = notes
                            )
                        )
                    }
                }
            }
        }
        return BulkImportPreview(BulkImportType.ASSETS, dataRows.size, valid, errors)
    }

    fun validateScheduleMatrix(
        rawMatrix: List<List<String>>,
        labs: List<Lab>
    ): BulkImportPreview<ParsedImportScheduleRow> {
        val headerIdx = rawMatrix.indexOfFirst { row ->
            val joined = row.joinToString("|").lowercase()
            joined.contains("subject") || joined.contains("mapel") || joined.contains("lab")
        }
        if (headerIdx < 0 || headerIdx + 1 >= rawMatrix.size) {
            return BulkImportPreview(
                type = BulkImportType.KBM_SCHEDULES,
                totalDataRows = 0,
                validRows = emptyList(),
                errors = listOf(
                    ImportRowError(
                        rowNumber = 1,
                        columnHint = "Header",
                        messageId = "Header kolom jadwal (labId, dayOfWeek, lessonHour, subjectName, teacherName, className) tidak ditemukan.",
                        messageEn = "Schedule header columns (labId, dayOfWeek, lessonHour, subjectName, teacherName, className) not found."
                    )
                )
            )
        }
        val headers = rawMatrix[headerIdx].map { normalizeHeader(it) }
        val labsByCode = labs.associateBy { it.code.trim().uppercase() }
        val valid = mutableListOf<ParsedImportScheduleRow>()
        val errors = mutableListOf<ImportRowError>()
        val dataRows = rawMatrix.drop(headerIdx + 1)

        dataRows.forEachIndexed { idx, row ->
            val rowNum = headerIdx + idx + 2
            val map = mapRow(headers, row)
            val labId = map.pick("labid", "lab", "ruanglab", "kodelab").uppercase()
            val day = map.pick("dayofweek", "hari", "day")
            val dateStr = map.pick("datestring", "tanggal", "date")
            val hour = map.pick("lessonhour", "jamke", "jam", "period")
            val subject = map.pick("subjectname", "mapel", "matapelajaran", "subject")
            val teacher = map.pick("teachername", "guru", "pengajar", "teacher")
            val className = map.pick("classname", "kelas", "class")
            val purpose = map.pick("purpose", "keperluan", "notes", "catatan").ifBlank { subject }

            when {
                labId.isBlank() || labId !in labsByCode -> errors.add(
                    ImportRowError(rowNum, "labId", "Kode Ruang Lab '$labId' tidak ditemukan.", "Lab Room '$labId' not found.")
                )
                day.isBlank() -> errors.add(
                    ImportRowError(rowNum, "dayOfWeek", "Hari KBM wajib diisi.", "Day of week is required.")
                )
                hour.isBlank() -> errors.add(
                    ImportRowError(rowNum, "lessonHour", "Jam pelajaran wajib diisi.", "Lesson period is required.")
                )
                subject.isBlank() -> errors.add(
                    ImportRowError(rowNum, "subjectName", "Nama mata pelajaran wajib diisi.", "Subject name is required.")
                )
                teacher.isBlank() -> errors.add(
                    ImportRowError(rowNum, "teacherName", "Nama guru pengajar wajib diisi.", "Teacher name is required.")
                )
                else -> {
                    val lab = labsByCode.getValue(labId)
                    valid.add(
                        ParsedImportScheduleRow(
                            rowNumber = rowNum,
                            labId = lab.code,
                            labName = lab.name.ifBlank { lab.code },
                            majorId = lab.effectiveMajorId(),
                            majorCode = lab.effectiveMajorCode(),
                            dayOfWeek = day,
                            dateString = dateStr,
                            lessonHour = hour,
                            subjectName = subject,
                            teacherName = teacher,
                            className = className,
                            purpose = purpose
                        )
                    )
                }
            }
        }
        return BulkImportPreview(BulkImportType.KBM_SCHEDULES, dataRows.size, valid, errors)
    }

    fun generateCsvTemplate(type: BulkImportType, sampleLabCode: String = "LAB-TKJ-1"): ByteArray {
        val text = when (type) {
            BulkImportType.ASSETS -> buildString {
                appendLine("code,name,labId,categoryName,brand,model,goodCount,minorDamageCount,heavyDamageCount,lostCount,notes")
                appendLine("PC-TMP-01,PC Praktikum Workstation,$sampleLabCode,Komputer,Lenovo,ThinkCentre M70q,20,2,0,0,Batch 2026")
                appendLine("SW-TMP-02,Switch Manageable 24 Port,$sampleLabCode,Jaringan,MikroTik,CRS326,4,0,0,0,Rak utama")
            }
            BulkImportType.KBM_SCHEDULES -> buildString {
                appendLine("labId,dayOfWeek,dateString,lessonHour,subjectName,teacherName,className,purpose")
                appendLine("$sampleLabCode,Senin,,Jam 1-3,Administrasi Sistem Jaringan,Budi Santoso S.Kom,XI TKJ A,Praktikum Routing")
                appendLine("$sampleLabCode,Selasa,,Jam 4-6,Keamanan Jaringan,Siti Aminah M.Pd,XII TKJ B,Konfigurasi Firewall")
            }
        }
        return text.toByteArray(StandardCharsets.UTF_8)
    }

    fun generateXlsxTemplate(type: BulkImportType, sampleLabCode: String = "LAB-TKJ-1"): ByteArray {
        val baos = ByteArrayOutputStream()
        val rows = when (type) {
            BulkImportType.ASSETS -> listOf(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        "code", "name", "labId", "categoryName", "brand", "model",
                        "goodCount", "minorDamageCount", "heavyDamageCount", "lostCount", "notes"
                    ).map { XlsxExportWriter.CellValue.Text(it) },
                    style = XlsxExportWriter.RowStyle.HEADER
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        XlsxExportWriter.CellValue.Text("PC-TMP-01"),
                        XlsxExportWriter.CellValue.Text("PC Praktikum Workstation"),
                        XlsxExportWriter.CellValue.Text(sampleLabCode),
                        XlsxExportWriter.CellValue.Text("Komputer"),
                        XlsxExportWriter.CellValue.Text("Lenovo"),
                        XlsxExportWriter.CellValue.Text("ThinkCentre M70q"),
                        XlsxExportWriter.CellValue.Number(20),
                        XlsxExportWriter.CellValue.Number(2),
                        XlsxExportWriter.CellValue.Number(0),
                        XlsxExportWriter.CellValue.Number(0),
                        XlsxExportWriter.CellValue.Text("Batch 2026")
                    )
                )
            )
            BulkImportType.KBM_SCHEDULES -> listOf(
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        "labId", "dayOfWeek", "dateString", "lessonHour",
                        "subjectName", "teacherName", "className", "purpose"
                    ).map { XlsxExportWriter.CellValue.Text(it) },
                    style = XlsxExportWriter.RowStyle.HEADER
                ),
                XlsxExportWriter.SheetRow(
                    cells = listOf(
                        sampleLabCode, "Senin", "", "Jam 1-3",
                        "Administrasi Sistem Jaringan", "Budi Santoso S.Kom", "XI TKJ A", "Praktikum Routing"
                    ).map { XlsxExportWriter.CellValue.Text(it) }
                )
            )
        }
        val widths = List(rows.first().cells.size) { 18.0 }
        XlsxExportWriter.writeXlsx(baos, "Template", widths, rows)
        return baos.toByteArray()
    }

    private fun normalizeHeader(raw: String): String =
        raw.lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun mapRow(headers: List<String>, row: List<String>): Map<String, String> =
        headers.mapIndexedNotNull { idx, key ->
            if (key.isBlank()) null else key to row.getOrElse(idx) { "" }.trim()
        }.toMap()

    private fun Map<String, String>.pick(vararg keys: String): String =
        keys.firstNotNullOfOrNull { k -> this[k]?.takeIf { it.isNotBlank() } } ?: ""

    private fun existingIdentitiesNormalize(raw: Set<String>): MutableSet<String> =
        raw.mapNotNull { key ->
            val clean = key.trim()
            if (clean.isEmpty()) null else clean.replaceFirst(clean.substringBefore('|'), clean.substringBefore('|').uppercase())
        }.toMutableSet()

    internal fun parseWholeIntCell(raw: String): Int? {
        val clean = raw.trim()
        if (clean.isBlank()) return null
        clean.toIntOrNull()?.let { return it }
        val normalized = clean.replace(',', '.')
        val d = normalized.toDoubleOrNull() ?: return null
        if (!d.isFinite() || d % 1.0 != 0.0) return null
        if (d < Int.MIN_VALUE.toDouble() || d > Int.MAX_VALUE.toDouble()) return null
        return d.toInt()
    }
}
