package com.example.domain.documents

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * Pure-Kotlin Excel-compatible formula evaluator supporting intermediate formulas:
 * - Arithmetic: +, -, *, /, ^, unary +/-, parentheses, & concatenation
 * - Comparisons: =, <>, !=, <, <=, >, >=
 * - References & ranges: A1, $A$1, A1:B10, Sheet1!A1, 'My Sheet'!A1:B5
 * - Functions (case-insensitive): SUM, AVERAGE, COUNT, COUNTA, MIN, MAX, IF, SUMIF, ROUND
 * - Cycle detection (#CYCLE!) and standard error codes (#DIV/0!, #VALUE!, #REF!, #NAME?)
 */
object ExcelFormulaEngine {

    private const val MAX_EVAL_DEPTH = 64

    sealed interface EvalValue {
        data class Num(val value: Double) : EvalValue
        data class Str(val value: String) : EvalValue
        data class Bool(val value: Boolean) : EvalValue
        data object Blank : EvalValue
        data class Err(val code: String) : EvalValue
    }

    private data class CellKey(val sheetNameLower: String, val coord: CellCoord)

    fun recalculate(workbook: SpreadsheetWorkbook): SpreadsheetWorkbook {
        val sheetMap = workbook.sheets.associateBy { it.name.lowercase() }
        val resolvedCache = mutableMapOf<CellKey, EvalValue>()
        val visiting = mutableSetOf<CellKey>()

        fun evalCell(sheet: SpreadsheetSheet, coord: CellCoord, depth: Int): EvalValue {
            if (depth > MAX_EVAL_DEPTH) return EvalValue.Err("#CYCLE!")
            val key = CellKey(sheet.name.lowercase(), coord)
            resolvedCache[key]?.let { return it }

            val cell = sheet.cells[coord] ?: return EvalValue.Blank
            val raw = cell.rawInput.trim()
            if (raw.isEmpty()) return EvalValue.Blank

            val result = if (raw.startsWith("=")) {
                if (!visiting.add(key)) {
                    return EvalValue.Err("#CYCLE!")
                }
                try {
                    val expr = raw.removePrefix("=").trim()
                    if (expr.isEmpty()) {
                        EvalValue.Blank
                    } else {
                        evaluateExpression(
                            expression = expr,
                            currentSheet = sheet,
                            sheetLookup = sheetMap,
                            evalCellRef = { targetSheet, targetCoord ->
                                evalCell(targetSheet, targetCoord, depth + 1)
                            }
                        )
                    }
                } finally {
                    visiting.remove(key)
                }
            } else {
                parseLiteral(raw)
            }
            resolvedCache[key] = result
            return result
        }

        val updatedSheets = workbook.sheets.map { sheet ->
            val updatedCells = sheet.cells.mapValues { (coord, cell) ->
                if (!cell.isFormula) {
                    val parsed = cell.rawInput.trim().toDoubleOrNull()
                    cell.copy(
                        computedText = cell.rawInput,
                        numericValue = parsed,
                        errorCode = null
                    )
                } else {
                    when (val value = evalCell(sheet, coord, 0)) {
                        is EvalValue.Err -> cell.copy(
                            computedText = value.code,
                            numericValue = null,
                            errorCode = value.code
                        )
                        is EvalValue.Num -> cell.copy(
                            computedText = formatDisplayNumber(value.value, cell.isCurrency),
                            numericValue = value.value,
                            errorCode = null
                        )
                        is EvalValue.Bool -> cell.copy(
                            computedText = if (value.value) "TRUE" else "FALSE",
                            numericValue = if (value.value) 1.0 else 0.0,
                            errorCode = null
                        )
                        is EvalValue.Str -> cell.copy(
                            computedText = value.value,
                            numericValue = value.value.trim().toDoubleOrNull(),
                            errorCode = null
                        )
                        EvalValue.Blank -> cell.copy(
                            computedText = "",
                            numericValue = 0.0,
                            errorCode = null
                        )
                    }
                }
            }
            sheet.copy(cells = updatedCells)
        }
        return workbook.copy(sheets = updatedSheets)
    }

    fun evaluateSingleExpression(
        expression: String,
        workbook: SpreadsheetWorkbook,
        sheetIndex: Int = workbook.safeActiveIndex
    ): EvalValue {
        val sheet = workbook.sheets.getOrNull(sheetIndex) ?: return EvalValue.Err("#REF!")
        val recalc = recalculate(workbook)
        val targetSheet = recalc.sheets.getOrNull(sheetIndex) ?: sheet
        val sheetMap = recalc.sheets.associateBy { it.name.lowercase() }
        val clean = expression.trim().removePrefix("=").trim()
        if (clean.isEmpty()) return EvalValue.Blank
        return evaluateExpression(clean, targetSheet, sheetMap) { s, coord ->
            val c = s.cells[coord] ?: return@evaluateExpression EvalValue.Blank
            when {
                c.errorCode != null -> EvalValue.Err(c.errorCode)
                c.numericValue != null -> EvalValue.Num(c.numericValue)
                c.displayText.isBlank() -> EvalValue.Blank
                else -> parseLiteral(c.displayText)
            }
        }
    }

    fun formatDisplayNumber(value: Double, isCurrency: Boolean = false): String {
        if (!value.isFinite()) return "#NUM!"
        val normalized = if (abs(value) < 1e-12) 0.0 else value
        if (isCurrency) {
            val symbols = DecimalFormatSymbols(Locale.US).apply {
                groupingSeparator = ','
                decimalSeparator = '.'
            }
            val fmt = if (normalized % 1.0 == 0.0) {
                DecimalFormat("#,##0", symbols)
            } else {
                DecimalFormat("#,##0.##", symbols)
            }
            return fmt.format(normalized)
        }
        return if (normalized % 1.0 == 0.0 && abs(normalized) < 1e15) {
            normalized.toLong().toString()
        } else {
            val symbols = DecimalFormatSymbols(Locale.US)
            DecimalFormat("0.##########", symbols).format(normalized)
        }
    }

    private fun parseLiteral(raw: String): EvalValue {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return EvalValue.Blank
        if (trimmed.equals("TRUE", ignoreCase = true)) return EvalValue.Bool(true)
        if (trimmed.equals("FALSE", ignoreCase = true)) return EvalValue.Bool(false)
        val cleanedNum = trimmed.replace(",", "").toDoubleOrNull()
        if (cleanedNum != null && cleanedNum.isFinite() && !trimmed.contains(" ") && trimmed.matches(Regex("""^[+-]?\d[\d,]*(\.\d+)?$"""))) {
            return EvalValue.Num(cleanedNum)
        }
        val plain = trimmed.toDoubleOrNull()
        if (plain != null && plain.isFinite()) return EvalValue.Num(plain)
        return EvalValue.Str(raw)
    }

    private sealed interface Token {
        data class NumberTok(val value: Double) : Token
        data class StringTok(val value: String) : Token
        data class BoolTok(val value: Boolean) : Token
        data class IdentTok(val value: String) : Token
        data class RefTok(val sheetName: String?, val rawRef: String) : Token
        data class OpTok(val op: String) : Token
        data object LParen : Token
        data object RParen : Token
        data object Sep : Token
        data object Colon : Token
        data object Eof : Token
    }

    private fun tokenize(input: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        val n = input.length

        while (i < n) {
            val ch = input[i]
            when {
                ch.isWhitespace() -> i++
                ch == '(' -> { tokens += Token.LParen; i++ }
                ch == ')' -> { tokens += Token.RParen; i++ }
                ch == ',' || ch == ';' -> { tokens += Token.Sep; i++ }
                ch == ':' -> { tokens += Token.Colon; i++ }
                ch == '+' || ch == '-' || ch == '*' || ch == '/' || ch == '^' || ch == '&' || ch == '=' -> {
                    tokens += Token.OpTok(ch.toString())
                    i++
                }
                ch == '<' -> {
                    val next = input.getOrNull(i + 1)
                    if (next == '=' || next == '>') {
                        tokens += Token.OpTok("<$next")
                        i += 2
                    } else {
                        tokens += Token.OpTok("<")
                        i++
                    }
                }
                ch == '>' -> {
                    if (input.getOrNull(i + 1) == '=') {
                        tokens += Token.OpTok(">=")
                        i += 2
                    } else {
                        tokens += Token.OpTok(">")
                        i++
                    }
                }
                ch == '!' && input.getOrNull(i + 1) == '=' -> {
                    tokens += Token.OpTok("<>")
                    i += 2
                }
                ch == '"' -> {
                    val sb = StringBuilder()
                    i++
                    while (i < n) {
                        val c = input[i]
                        if (c == '"') {
                            if (input.getOrNull(i + 1) == '"') {
                                sb.append('"')
                                i += 2
                            } else {
                                i++
                                break
                            }
                        } else {
                            sb.append(c)
                            i++
                        }
                    }
                    tokens += Token.StringTok(sb.toString())
                }
                ch == '\'' -> {
                    // Quoted sheet reference: 'Sheet Name'!A1
                    val sb = StringBuilder()
                    i++
                    while (i < n) {
                        val c = input[i]
                        if (c == '\'') {
                            if (input.getOrNull(i + 1) == '\'') {
                                sb.append('\'')
                                i += 2
                            } else {
                                i++
                                break
                            }
                        } else {
                            sb.append(c)
                            i++
                        }
                    }
                    if (input.getOrNull(i) == '!') {
                        i++
                        val refStart = i
                        while (i < n && (input[i].isLetterOrDigit() || input[i] == '$')) i++
                        tokens += Token.RefTok(sb.toString(), input.substring(refStart, i))
                    } else {
                        tokens += Token.StringTok(sb.toString())
                    }
                }
                ch.isDigit() || (ch == '.' && input.getOrNull(i + 1)?.isDigit() == true) -> {
                    val start = i
                    while (i < n && (input[i].isDigit() || input[i] == '.')) i++
                    if (i < n && (input[i] == 'e' || input[i] == 'E')) {
                        i++
                        if (i < n && (input[i] == '+' || input[i] == '-')) i++
                        while (i < n && input[i].isDigit()) i++
                    }
                    val numStr = input.substring(start, i)
                    tokens += Token.NumberTok(numStr.toDoubleOrNull() ?: Double.NaN)
                }
                ch.isLetter() || ch == '_' || ch == '$' -> {
                    val start = i
                    while (i < n && (input[i].isLetterOrDigit() || input[i] == '_' || input[i] == '$' || input[i] == '.')) i++
                    val word = input.substring(start, i)
                    if (input.getOrNull(i) == '!') {
                        i++
                        val refStart = i
                        while (i < n && (input[i].isLetterOrDigit() || input[i] == '$')) i++
                        tokens += Token.RefTok(word, input.substring(refStart, i))
                    } else if (word.equals("TRUE", ignoreCase = true)) {
                        tokens += Token.BoolTok(true)
                    } else if (word.equals("FALSE", ignoreCase = true)) {
                        tokens += Token.BoolTok(false)
                    } else if (CellCoord.parseA1(word) != null && input.getOrNull(i) != '(') {
                        tokens += Token.RefTok(null, word)
                    } else {
                        tokens += Token.IdentTok(word.uppercase(Locale.US))
                    }
                }
                else -> {
                    tokens += Token.IdentTok(ch.toString())
                    i++
                }
            }
        }
        tokens += Token.Eof
        return tokens
    }

    private sealed interface ArgValue {
        data class Scalar(val value: EvalValue) : ArgValue
        data class Range(val values: List<EvalValue>) : ArgValue
    }

    private fun evaluateExpression(
        expression: String,
        currentSheet: SpreadsheetSheet,
        sheetLookup: Map<String, SpreadsheetSheet>,
        evalCellRef: (SpreadsheetSheet, CellCoord) -> EvalValue
    ): EvalValue {
        val tokens = tokenize(expression)
        var pos = 0

        fun peek(): Token = tokens.getOrElse(pos) { Token.Eof }
        fun advance(): Token = tokens.getOrElse(pos++) { Token.Eof }

        fun resolveSheet(name: String?): SpreadsheetSheet? {
            return if (name.isNullOrBlank()) currentSheet else sheetLookup[name.trim().lowercase()]
        }

        fun resolveRangeValues(startTok: Token.RefTok, endTok: Token.RefTok): List<EvalValue>? {
            val targetSheet = resolveSheet(startTok.sheetName ?: endTok.sheetName) ?: return null
            val c1 = CellCoord.parseA1(startTok.rawRef) ?: return null
            val c2 = CellCoord.parseA1(endTok.rawRef) ?: return null
            val minR = minOf(c1.row, c2.row)
            val maxR = maxOf(c1.row, c2.row)
            val minC = minOf(c1.col, c2.col)
            val maxC = maxOf(c1.col, c2.col)
            // Safety cap for accidental huge ranges
            if ((maxR - minR + 1).toLong() * (maxC - minC + 1).toLong() > 20_000L) {
                return listOf(EvalValue.Err("#REF!"))
            }
            val list = mutableListOf<EvalValue>()
            for (r in minR..maxR) {
                for (c in minC..maxC) {
                    list += evalCellRef(targetSheet, CellCoord(r, c))
                }
            }
            return list
        }

        fun resolveSingleRef(tok: Token.RefTok): EvalValue {
            val targetSheet = resolveSheet(tok.sheetName) ?: return EvalValue.Err("#REF!")
            val coord = CellCoord.parseA1(tok.rawRef) ?: return EvalValue.Err("#REF!")
            return evalCellRef(targetSheet, coord)
        }

        lateinit var parseComparison: () -> EvalValue
        lateinit var parseFunctionArg: () -> ArgValue

        fun callFunction(name: String, args: List<ArgValue>): EvalValue {
            val flatValues = args.flatMap { arg ->
                when (arg) {
                    is ArgValue.Scalar -> listOf(arg.value)
                    is ArgValue.Range -> arg.values
                }
            }
            val firstError = flatValues.firstOrNull { it is EvalValue.Err }
            return when (name) {
                "SUM" -> {
                    if (firstError != null) return firstError
                    var sum = 0.0
                    for (arg in args) {
                        when (arg) {
                            is ArgValue.Range -> arg.values.forEach { v -> if (v is EvalValue.Num) sum += v.value }
                            is ArgValue.Scalar -> sum += asNumber(arg.value) ?: return EvalValue.Err("#VALUE!")
                        }
                    }
                    EvalValue.Num(sum)
                }
                "AVERAGE" -> {
                    if (firstError != null) return firstError
                    var sum = 0.0
                    var cnt = 0
                    for (arg in args) {
                        when (arg) {
                            is ArgValue.Range -> arg.values.forEach { v -> if (v is EvalValue.Num) { sum += v.value; cnt++ } }
                            is ArgValue.Scalar -> {
                                if (arg.value !is EvalValue.Blank) {
                                    sum += asNumber(arg.value) ?: return EvalValue.Err("#VALUE!")
                                    cnt++
                                }
                            }
                        }
                    }
                    if (cnt == 0) EvalValue.Err("#DIV/0!") else EvalValue.Num(sum / cnt)
                }
                "COUNT" -> {
                    var cnt = 0
                    for (arg in args) {
                        when (arg) {
                            is ArgValue.Range -> cnt += arg.values.count { it is EvalValue.Num }
                            is ArgValue.Scalar -> if (arg.value is EvalValue.Num) cnt++
                        }
                    }
                    EvalValue.Num(cnt.toDouble())
                }
                "COUNTA" -> {
                    val cnt = flatValues.count { v ->
                        when (v) {
                            EvalValue.Blank -> false
                            is EvalValue.Str -> v.value.isNotEmpty()
                            else -> true
                        }
                    }
                    EvalValue.Num(cnt.toDouble())
                }
                "MIN" -> {
                    if (firstError != null) return firstError
                    val nums = mutableListOf<Double>()
                    for (arg in args) {
                        when (arg) {
                            is ArgValue.Range -> arg.values.forEach { v -> if (v is EvalValue.Num) nums += v.value }
                            is ArgValue.Scalar -> {
                                if (arg.value !is EvalValue.Blank) {
                                    nums += asNumber(arg.value) ?: return EvalValue.Err("#VALUE!")
                                }
                            }
                        }
                    }
                    EvalValue.Num(nums.minOrNull() ?: 0.0)
                }
                "MAX" -> {
                    if (firstError != null) return firstError
                    val nums = mutableListOf<Double>()
                    for (arg in args) {
                        when (arg) {
                            is ArgValue.Range -> arg.values.forEach { v -> if (v is EvalValue.Num) nums += v.value }
                            is ArgValue.Scalar -> {
                                if (arg.value !is EvalValue.Blank) {
                                    nums += asNumber(arg.value) ?: return EvalValue.Err("#VALUE!")
                                }
                            }
                        }
                    }
                    EvalValue.Num(nums.maxOrNull() ?: 0.0)
                }
                "IF" -> {
                    if (args.size < 2 || args.size > 3) return EvalValue.Err("#VALUE!")
                    val condVal = (args[0] as? ArgValue.Scalar)?.value ?: return EvalValue.Err("#VALUE!")
                    if (condVal is EvalValue.Err) return condVal
                    val truthy = asBoolean(condVal) ?: return EvalValue.Err("#VALUE!")
                    if (truthy) {
                        (args[1] as? ArgValue.Scalar)?.value ?: EvalValue.Err("#VALUE!")
                    } else {
                        if (args.size == 3) {
                            (args[2] as? ArgValue.Scalar)?.value ?: EvalValue.Err("#VALUE!")
                        } else {
                            EvalValue.Bool(false)
                        }
                    }
                }
                "SUMIF" -> {
                    if (args.size < 2 || args.size > 3) return EvalValue.Err("#VALUE!")
                    val rangeList = when (val a0 = args[0]) {
                        is ArgValue.Range -> a0.values
                        is ArgValue.Scalar -> listOf(a0.value)
                    }
                    val criteria = (args[1] as? ArgValue.Scalar)?.value ?: return EvalValue.Err("#VALUE!")
                    if (criteria is EvalValue.Err) return criteria
                    val sumList = if (args.size == 3) {
                        when (val a2 = args[2]) {
                            is ArgValue.Range -> a2.values
                            is ArgValue.Scalar -> listOf(a2.value)
                        }
                    } else {
                        rangeList
                    }
                    var total = 0.0
                    for (idx in rangeList.indices) {
                        val candidate = rangeList[idx]
                        if (matchesCriteria(candidate, criteria)) {
                            val sumVal = sumList.getOrNull(idx)
                            if (sumVal is EvalValue.Num) total += sumVal.value
                        }
                    }
                    EvalValue.Num(total)
                }
                "ROUND" -> {
                    if (args.isEmpty() || args.size > 2) return EvalValue.Err("#VALUE!")
                    val numVal = (args[0] as? ArgValue.Scalar)?.value ?: return EvalValue.Err("#VALUE!")
                    if (numVal is EvalValue.Err) return numVal
                    val n = asNumber(numVal) ?: return EvalValue.Err("#VALUE!")
                    val digits = if (args.size == 2) {
                        val dVal = (args[1] as? ArgValue.Scalar)?.value ?: return EvalValue.Err("#VALUE!")
                        if (dVal is EvalValue.Err) return dVal
                        (asNumber(dVal) ?: return EvalValue.Err("#VALUE!")).toInt()
                    } else {
                        0
                    }
                    val factor = 10.0.pow(digits.coerceIn(-10, 10))
                    EvalValue.Num((n * factor).roundToLong() / factor)
                }
                else -> EvalValue.Err("#NAME?")
            }
        }

        fun parsePrimary(): EvalValue {
            return when (val tok = peek()) {
                is Token.NumberTok -> {
                    advance()
                    if (tok.value.isFinite()) EvalValue.Num(tok.value) else EvalValue.Err("#NUM!")
                }
                is Token.StringTok -> {
                    advance()
                    EvalValue.Str(tok.value)
                }
                is Token.BoolTok -> {
                    advance()
                    EvalValue.Bool(tok.value)
                }
                is Token.RefTok -> {
                    advance()
                    resolveSingleRef(tok)
                }
                is Token.IdentTok -> {
                    advance()
                    if (peek() is Token.LParen) {
                        advance() // consume (
                        val args = mutableListOf<ArgValue>()
                        if (peek() !is Token.RParen && peek() !is Token.Eof) {
                            while (true) {
                                args += parseFunctionArg()
                                if (peek() is Token.Sep) {
                                    advance()
                                } else {
                                    break
                                }
                            }
                        }
                        if (peek() is Token.RParen) {
                            advance()
                        } else {
                            return EvalValue.Err("#VALUE!")
                        }
                        callFunction(tok.value, args)
                    } else {
                        EvalValue.Err("#NAME?")
                    }
                }
                Token.LParen -> {
                    advance()
                    val inner = parseComparison()
                    if (peek() is Token.RParen) advance()
                    inner
                }
                else -> EvalValue.Err("#VALUE!")
            }
        }

        fun parseUnary(): EvalValue {
            val tok = peek()
            if (tok is Token.OpTok && (tok.op == "+" || tok.op == "-")) {
                advance()
                val inner = parseUnary()
                if (inner is EvalValue.Err) return inner
                val num = asNumber(inner) ?: return EvalValue.Err("#VALUE!")
                return EvalValue.Num(if (tok.op == "-") -num else num)
            }
            return parsePrimary()
        }

        fun parsePower(): EvalValue {
            var left = parseUnary()
            if (peek() is Token.OpTok && (peek() as Token.OpTok).op == "^") {
                advance()
                val right = parsePower()
                if (left is EvalValue.Err) return left
                if (right is EvalValue.Err) return right
                val lNum = asNumber(left) ?: return EvalValue.Err("#VALUE!")
                val rNum = asNumber(right) ?: return EvalValue.Err("#VALUE!")
                val res = lNum.pow(rNum)
                left = if (res.isFinite()) EvalValue.Num(res) else EvalValue.Err("#NUM!")
            }
            return left
        }

        fun parseMulDiv(): EvalValue {
            var left = parsePower()
            while (peek() is Token.OpTok && (peek() as Token.OpTok).op in setOf("*", "/")) {
                val op = (advance() as Token.OpTok).op
                val right = parsePower()
                if (left is EvalValue.Err) return left
                if (right is EvalValue.Err) return right
                val lNum = asNumber(left) ?: return EvalValue.Err("#VALUE!")
                val rNum = asNumber(right) ?: return EvalValue.Err("#VALUE!")
                left = if (op == "*") {
                    EvalValue.Num(lNum * rNum)
                } else {
                    if (rNum == 0.0) EvalValue.Err("#DIV/0!") else EvalValue.Num(lNum / rNum)
                }
            }
            return left
        }

        fun parseAddSub(): EvalValue {
            var left = parseMulDiv()
            while (peek() is Token.OpTok && (peek() as Token.OpTok).op in setOf("+", "-")) {
                val op = (advance() as Token.OpTok).op
                val right = parseMulDiv()
                if (left is EvalValue.Err) return left
                if (right is EvalValue.Err) return right
                val lNum = asNumber(left) ?: return EvalValue.Err("#VALUE!")
                val rNum = asNumber(right) ?: return EvalValue.Err("#VALUE!")
                left = EvalValue.Num(if (op == "+") lNum + rNum else lNum - rNum)
            }
            return left
        }

        fun parseConcat(): EvalValue {
            var left = parseAddSub()
            while (peek() is Token.OpTok && (peek() as Token.OpTok).op == "&") {
                advance()
                val right = parseAddSub()
                if (left is EvalValue.Err) return left
                if (right is EvalValue.Err) return right
                left = EvalValue.Str(asText(left) + asText(right))
            }
            return left
        }

        parseComparison = {
            var left = parseConcat()
            while (peek() is Token.OpTok && (peek() as Token.OpTok).op in setOf("=", "<>", "<", "<=", ">", ">=")) {
                val op = (advance() as Token.OpTok).op
                val right = parseConcat()
                if (left is EvalValue.Err) {
                    // keep first error
                } else if (right is EvalValue.Err) {
                    left = right
                } else {
                    val cmp = compareEvalValues(left, right)
                    val res = when (op) {
                        "=" -> cmp == 0
                        "<>" -> cmp != 0
                        "<" -> cmp < 0
                        "<=" -> cmp <= 0
                        ">" -> cmp > 0
                        ">=" -> cmp >= 0
                        else -> false
                    }
                    left = EvalValue.Bool(res)
                }
            }
            left
        }

        parseFunctionArg = {
            val current = peek()
            val after = tokens.getOrNull(pos + 1)
            val after2 = tokens.getOrNull(pos + 2)
            if (current is Token.RefTok && after is Token.Colon && after2 is Token.RefTok) {
                advance() // start ref
                advance() // :
                advance() // end ref
                val rangeVals = resolveRangeValues(current, after2)
                if (rangeVals == null) {
                    ArgValue.Scalar(EvalValue.Err("#REF!"))
                } else {
                    ArgValue.Range(rangeVals)
                }
            } else {
                ArgValue.Scalar(parseComparison())
            }
        }

        val finalValue = parseComparison()
        return if (peek() is Token.Eof) finalValue else EvalValue.Err("#VALUE!")
    }

    private fun asNumber(value: EvalValue): Double? = when (value) {
        is EvalValue.Num -> value.value
        is EvalValue.Bool -> if (value.value) 1.0 else 0.0
        EvalValue.Blank -> 0.0
        is EvalValue.Str -> value.value.trim().replace(",", "").toDoubleOrNull()
        is EvalValue.Err -> null
    }

    private fun asBoolean(value: EvalValue): Boolean? = when (value) {
        is EvalValue.Bool -> value.value
        is EvalValue.Num -> value.value != 0.0
        EvalValue.Blank -> false
        is EvalValue.Str -> when {
            value.value.equals("TRUE", ignoreCase = true) -> true
            value.value.equals("FALSE", ignoreCase = true) -> false
            else -> null
        }
        is EvalValue.Err -> null
    }

    private fun asText(value: EvalValue): String = when (value) {
        is EvalValue.Num -> formatDisplayNumber(value.value)
        is EvalValue.Str -> value.value
        is EvalValue.Bool -> if (value.value) "TRUE" else "FALSE"
        EvalValue.Blank -> ""
        is EvalValue.Err -> value.code
    }

    private fun compareEvalValues(a: EvalValue, b: EvalValue): Int {
        if (a is EvalValue.Blank && b is EvalValue.Blank) return 0
        if (a is EvalValue.Num && b is EvalValue.Num) return a.value.compareTo(b.value)
        if ((a is EvalValue.Num && b is EvalValue.Blank) || (a is EvalValue.Blank && b is EvalValue.Num)) {
            val av = if (a is EvalValue.Num) a.value else 0.0
            val bv = if (b is EvalValue.Num) b.value else 0.0
            return av.compareTo(bv)
        }
        if (a is EvalValue.Bool && b is EvalValue.Bool) return a.value.compareTo(b.value)
        return asText(a).lowercase().compareTo(asText(b).lowercase())
    }

    private fun matchesCriteria(candidate: EvalValue, criteria: EvalValue): Boolean {
        if (criteria is EvalValue.Err || candidate is EvalValue.Err) return false
        if (criteria is EvalValue.Num) {
            val candNum = asNumber(candidate)
            return candNum != null && abs(candNum - criteria.value) < 1e-9
        }
        val critStr = asText(criteria).trim()
        val opMatch = Regex("""^(<=|>=|<>|!=|=|<|>)(.*)$""").matchEntire(critStr)
        if (opMatch != null) {
            val op = opMatch.groupValues[1]
            val rhsRaw = opMatch.groupValues[2].trim()
            val rhsVal = parseLiteral(rhsRaw)
            val cmp = compareEvalValues(candidate, rhsVal)
            return when (op) {
                "=" -> cmp == 0
                "<>", "!=" -> cmp != 0
                "<" -> cmp < 0
                "<=" -> cmp <= 0
                ">" -> cmp > 0
                ">=" -> cmp >= 0
                else -> false
            }
        }
        return asText(candidate).trim().equals(critStr, ignoreCase = true)
    }
}
