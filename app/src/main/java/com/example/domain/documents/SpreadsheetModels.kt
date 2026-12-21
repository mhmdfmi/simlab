package com.example.domain.documents

enum class SpreadsheetRowStyle {
    TITLE,
    META,
    BLANK,
    HEADER,
    BODY,
    BODY_ALT,
    SUMMARY
}

enum class SpreadsheetCellAlign {
    AUTO, LEFT, CENTER, RIGHT
}

enum class SpreadsheetNumberFormat {
    GENERAL, NUMBER, CURRENCY_IDR, PERCENT
}

data class CellCoord(val row: Int, val col: Int) : Comparable<CellCoord> {
    override fun compareTo(other: CellCoord): Int {
        val rowCmp = row.compareTo(other.row)
        return if (rowCmp != 0) rowCmp else col.compareTo(other.col)
    }

    fun toA1(): String = "${columnIndexToLetters(col)}${row + 1}"

    companion object {
        private val REF_REGEX = Regex("""^\$?([A-Za-z]+)\$?(\d+)$""")

        fun columnIndexToLetters(colIndex: Int): String {
            var n = colIndex.coerceAtLeast(0)
            val sb = StringBuilder()
            while (n >= 0) {
                sb.append(('A' + (n % 26)))
                n = (n / 26) - 1
            }
            return sb.reverse().toString()
        }

        fun lettersToColumnIndex(letters: String): Int {
            var idx = 0
            for (ch in letters.uppercase()) {
                if (ch !in 'A'..'Z') return -1
                idx = idx * 26 + (ch - 'A' + 1)
            }
            return idx - 1
        }

        fun parseA1(raw: String): CellCoord? {
            val match = REF_REGEX.matchEntire(raw.trim()) ?: return null
            val col = lettersToColumnIndex(match.groupValues[1])
            val rowNum = match.groupValues[2].toIntOrNull() ?: return null
            if (col < 0 || rowNum <= 0) return null
            return CellCoord(row = rowNum - 1, col = col)
        }
    }
}

data class SpreadsheetCell(
    val rawInput: String = "",
    val computedText: String = "",
    val numericValue: Double? = null,
    val errorCode: String? = null,
    val isCurrency: Boolean = false,
    val style: SpreadsheetRowStyle = SpreadsheetRowStyle.BODY,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val align: SpreadsheetCellAlign = SpreadsheetCellAlign.AUTO,
    val textColorArgb: Int? = null,
    val fillColorArgb: Int? = null,
    val fontSizeSp: Float? = null,
    val numberFormat: SpreadsheetNumberFormat = SpreadsheetNumberFormat.GENERAL
) {
    val isFormula: Boolean
        get() = rawInput.trimStart().startsWith("=")

    val displayText: String
        get() {
            if (errorCode != null) return errorCode
            val base = if (isFormula) computedText else rawInput
            val num = numericValue ?: base.replace(",", "").toDoubleOrNull()
            return when {
                num != null && numberFormat == SpreadsheetNumberFormat.CURRENCY_IDR -> {
                    val rounded = kotlin.math.round(num).toLong()
                    val formatted = java.text.NumberFormat.getInstance(java.util.Locale.forLanguageTag("id-ID")).format(rounded)
                    "Rp $formatted"
                }
                num != null && numberFormat == SpreadsheetNumberFormat.PERCENT -> {
                    String.format(java.util.Locale.US, "%.1f%%", num * 100.0)
                }
                num != null && numberFormat == SpreadsheetNumberFormat.NUMBER -> {
                    java.text.NumberFormat.getInstance(java.util.Locale.forLanguageTag("id-ID")).apply {
                        maximumFractionDigits = 2
                    }.format(num)
                }
                else -> base
            }
        }
}

data class SpreadsheetSheet(
    val name: String,
    val columnWidths: List<Double> = emptyList(),
    val rowHeightsDp: Map<Int, Float> = emptyMap(),
    val cells: Map<CellCoord, SpreadsheetCell> = emptyMap(),
    val minRows: Int = 40,
    val minCols: Int = 12
) {
    val maxRowIndex: Int
        get() = maxOf(minRows - 1, cells.keys.maxOfOrNull { it.row } ?: 0)

    val maxColIndex: Int
        get() = maxOf(minCols - 1, columnWidths.lastIndex.coerceAtLeast(0), cells.keys.maxOfOrNull { it.col } ?: 0)

    val rowCount: Int get() = maxRowIndex + 1
    val colCount: Int get() = maxColIndex + 1

    fun cellAt(row: Int, col: Int): SpreadsheetCell =
        cells[CellCoord(row, col)] ?: SpreadsheetCell()

    fun withCell(row: Int, col: Int, rawInput: String): SpreadsheetSheet {
        val coord = CellCoord(row, col)
        val existing = cells[coord]
        val updated = cells.toMutableMap()
        if (rawInput.isEmpty() && existing?.style == SpreadsheetRowStyle.BODY && existing.isCurrency == false) {
            updated.remove(coord)
        } else {
            val trimmed = rawInput
            val parsedNum = if (!trimmed.trimStart().startsWith("=")) trimmed.trim().toDoubleOrNull() else null
            updated[coord] = (existing ?: SpreadsheetCell()).copy(
                rawInput = trimmed,
                computedText = if (trimmed.trimStart().startsWith("=")) existing?.computedText.orEmpty() else trimmed,
                numericValue = parsedNum,
                errorCode = null
            )
        }
        return copy(
            cells = updated,
            minRows = maxOf(minRows, row + 1),
            minCols = maxOf(minCols, col + 1)
        )
    }

    fun withCellFormat(row: Int, col: Int, transform: (SpreadsheetCell) -> SpreadsheetCell): SpreadsheetSheet {
        val coord = CellCoord(row, col)
        val existing = cells[coord] ?: SpreadsheetCell()
        val updated = cells.toMutableMap()
        updated[coord] = transform(existing)
        return copy(
            cells = updated,
            minRows = maxOf(minRows, row + 1),
            minCols = maxOf(minCols, col + 1)
        )
    }

    fun withInsertedRow(insertAt: Int): SpreadsheetSheet {
        val target = insertAt.coerceIn(0, rowCount)
        val shifted = mutableMapOf<CellCoord, SpreadsheetCell>()
        for ((coord, cell) in cells) {
            val nextRow = if (coord.row >= target) coord.row + 1 else coord.row
            shifted[coord.copy(row = nextRow)] = cell
        }
        return copy(cells = shifted, minRows = minRows + 1)
    }

    fun withDeletedRow(deleteAt: Int): SpreadsheetSheet {
        if (rowCount <= 1 || deleteAt !in 0 until rowCount) return this
        val shifted = mutableMapOf<CellCoord, SpreadsheetCell>()
        for ((coord, cell) in cells) {
            when {
                coord.row < deleteAt -> shifted[coord] = cell
                coord.row > deleteAt -> shifted[coord.copy(row = coord.row - 1)] = cell
            }
        }
        return copy(cells = shifted, minRows = (minRows - 1).coerceAtLeast(1))
    }

    fun withInsertedColumn(insertAt: Int): SpreadsheetSheet {
        val target = insertAt.coerceIn(0, colCount)
        val shifted = mutableMapOf<CellCoord, SpreadsheetCell>()
        for ((coord, cell) in cells) {
            val nextCol = if (coord.col >= target) coord.col + 1 else coord.col
            shifted[coord.copy(col = nextCol)] = cell
        }
        val nextWidths = columnWidths.toMutableList().apply {
            if (target <= size) add(target, 16.0) else add(16.0)
        }
        return copy(cells = shifted, columnWidths = nextWidths, minCols = minCols + 1)
    }

    fun withDeletedColumn(deleteAt: Int): SpreadsheetSheet {
        if (colCount <= 1 || deleteAt !in 0 until colCount) return this
        val shifted = mutableMapOf<CellCoord, SpreadsheetCell>()
        for ((coord, cell) in cells) {
            when {
                coord.col < deleteAt -> shifted[coord] = cell
                coord.col > deleteAt -> shifted[coord.copy(col = coord.col - 1)] = cell
            }
        }
        val nextWidths = columnWidths.toMutableList().apply {
            if (deleteAt in indices) removeAt(deleteAt)
        }
        return copy(cells = shifted, columnWidths = nextWidths, minCols = (minCols - 1).coerceAtLeast(1))
    }

    fun withColumnWidthChars(col: Int, widthChars: Double): SpreadsheetSheet {
        if (col < 0) return this
        val nextWidths = columnWidths.toMutableList()
        while (nextWidths.size <= col) nextWidths.add(14.0)
        nextWidths[col] = widthChars.coerceIn(4.0, 90.0)
        return copy(columnWidths = nextWidths, minCols = maxOf(minCols, col + 1))
    }

    fun withRowHeightDp(row: Int, heightDp: Float): SpreadsheetSheet {
        if (row < 0) return this
        val nextHeights = rowHeightsDp.toMutableMap()
        nextHeights[row] = heightDp.coerceIn(18f, 220f)
        return copy(rowHeightsDp = nextHeights, minRows = maxOf(minRows, row + 1))
    }
}

data class SpreadsheetWorkbook(
    val sheets: List<SpreadsheetSheet> = listOf(SpreadsheetSheet(name = "Sheet1")),
    val activeSheetIndex: Int = 0
) {
    val safeActiveIndex: Int
        get() = activeSheetIndex.coerceIn(0, (sheets.size - 1).coerceAtLeast(0))

    val activeSheet: SpreadsheetSheet
        get() = sheets.getOrNull(safeActiveIndex) ?: SpreadsheetSheet(name = "Sheet1")

    fun sheetByName(name: String): SpreadsheetSheet? {
        val target = name.trim().removeSurrounding("'")
        return sheets.firstOrNull { it.name.equals(target, ignoreCase = true) }
    }

    fun updateActiveSheet(transform: (SpreadsheetSheet) -> SpreadsheetSheet): SpreadsheetWorkbook {
        if (sheets.isEmpty()) return this
        val idx = safeActiveIndex
        val nextSheets = sheets.toMutableList()
        nextSheets[idx] = transform(nextSheets[idx])
        return copy(sheets = nextSheets)
    }

    fun withNewSheet(name: String): SpreadsheetWorkbook {
        val safeName = sanitizeUniqueSheetName(name, sheets.map { it.name }.toSet())
        val next = sheets + SpreadsheetSheet(name = safeName)
        return copy(sheets = next, activeSheetIndex = next.lastIndex)
    }

    fun withRenamedActiveSheet(newName: String): SpreadsheetWorkbook {
        if (sheets.isEmpty()) return this
        val idx = safeActiveIndex
        val otherNames = sheets.filterIndexed { i, _ -> i != idx }.map { it.name }.toSet()
        val safeName = sanitizeUniqueSheetName(newName, otherNames)
        val nextSheets = sheets.toMutableList()
        nextSheets[idx] = nextSheets[idx].copy(name = safeName)
        return copy(sheets = nextSheets)
    }

    companion object {
        fun sanitizeUniqueSheetName(raw: String, existingNames: Set<String>): String {
            val cleaned = raw.replace(Regex("[:\\\\/?*\\[\\]]"), " ").trim().ifBlank { "Sheet" }
            val base = cleaned.take(31)
            val lower = existingNames.map { it.lowercase() }.toSet()
            if (base.lowercase() !in lower) return base
            var suffix = 2
            while (true) {
                val tag = " $suffix"
                val candidate = (base.take(31 - tag.length) + tag).trim()
                if (candidate.lowercase() !in lower) return candidate
                suffix++
            }
        }
    }
}
