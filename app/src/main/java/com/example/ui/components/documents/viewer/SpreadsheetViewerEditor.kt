package com.example.ui.components.documents.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.documents.CellCoord
import com.example.domain.documents.ExcelFormulaEngine
import com.example.domain.documents.SpreadsheetCell
import com.example.domain.documents.SpreadsheetCellAlign
import com.example.domain.documents.SpreadsheetNumberFormat
import com.example.domain.documents.SpreadsheetRowStyle
import com.example.domain.documents.SpreadsheetWorkbook
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

private const val ROW_HEADER_WIDTH_DP = 44
private const val MIN_COL_WIDTH_DP = 94
private const val MAX_COL_WIDTH_DP = 220

private val CellTextColorCycle = listOf(
    null,
    0xFF0F766E.toInt(),
    0xFFDC2626.toInt(),
    0xFF2563EB.toInt(),
    0xFFB45309.toInt()
)

private val CellFillColorCycle = listOf(
    null,
    0xFFCCFBF1.toInt(),
    0xFFFEF3C7.toInt(),
    0xFFDBEAFE.toInt(),
    0xFFFEE2E2.toInt()
)

@Composable
fun SpreadsheetViewerEditor(
    workbook: SpreadsheetWorkbook,
    isEditMode: Boolean,
    onWorkbookChange: (SpreadsheetWorkbook) -> Unit,
    modifier: Modifier = Modifier,
    zoomController: DocumentZoomController = rememberDocumentZoomController(resetKey = workbook.safeActiveIndex)
) {
    val lang = LocalAppLanguage.current
    val activeSheet = workbook.activeSheet
    val hScroll = rememberScrollState()

    val undoStack = remember { mutableStateListOf<SpreadsheetWorkbook>() }
    val redoStack = remember { mutableStateListOf<SpreadsheetWorkbook>() }

    var selectedCoord by remember(workbook.safeActiveIndex) { mutableStateOf(CellCoord(0, 0)) }
    var isInlineEditing by remember(workbook.safeActiveIndex, isEditMode) { mutableStateOf(false) }
    var formulaDraft by remember(workbook.safeActiveIndex, selectedCoord, workbook) {
        mutableStateOf(activeSheet.cellAt(selectedCoord.row, selectedCoord.col).rawInput)
    }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showAddSheetDialog by remember { mutableStateOf(false) }
    var newSheetName by remember { mutableStateOf("") }

    LaunchedEffect(selectedCoord, workbook.safeActiveIndex) {
        formulaDraft = workbook.activeSheet.cellAt(selectedCoord.row, selectedCoord.col).rawInput
        isInlineEditing = false
    }

    fun pushWorkbook(next: SpreadsheetWorkbook, recordUndo: Boolean = true) {
        if (recordUndo && next.sheets != workbook.sheets) {
            undoStack.add(workbook)
            if (undoStack.size > 30) undoStack.removeAt(0)
            redoStack.clear()
        }
        onWorkbookChange(next)
    }

    fun commitCellDraft(draft: String = formulaDraft) {
        val currentRaw = workbook.activeSheet.cellAt(selectedCoord.row, selectedCoord.col).rawInput
        if (draft == currentRaw) {
            isInlineEditing = false
            return
        }
        val next = workbook.updateActiveSheet { sheet ->
            sheet.withCell(selectedCoord.row, selectedCoord.col, draft)
        }
        pushWorkbook(ExcelFormulaEngine.recalculate(next))
        isInlineEditing = false
    }

    fun updateActiveCellFormat(transform: (SpreadsheetCell) -> SpreadsheetCell) {
        val next = workbook.updateActiveSheet { sheet ->
            sheet.withCellFormat(selectedCoord.row, selectedCoord.col, transform)
        }
        pushWorkbook(ExcelFormulaEngine.recalculate(next))
    }

    val colWidthsDp = remember(activeSheet.colCount, activeSheet.columnWidths) {
        (0 until activeSheet.colCount).map { c ->
            val rawW = activeSheet.columnWidths.getOrNull(c) ?: 16.0
            (rawW * 6.5).toInt().coerceIn(MIN_COL_WIDTH_DP, MAX_COL_WIDTH_DP)
        }
    }

    val selectedCell = activeSheet.cellAt(selectedCoord.row, selectedCoord.col)

    Column(modifier = modifier.fillMaxSize()) {
        // Enhanced Formula Bar (Spreadsheets style)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 9.dp, vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = selectedCoord.toA1(),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.testTag("spreadsheet_active_coord")
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.Functions,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    if (isEditMode) {
                        OutlinedTextField(
                            value = formulaDraft,
                            onValueChange = { formulaDraft = it },
                            singleLine = true,
                            placeholder = {
                                Text(
                                    text = SimlabStrings.pick(lang, "Nilai atau rumus =SUM(A1:A5)", "Value or formula =SUM(A1:A5)"),
                                    fontSize = 11.5.sp
                                )
                            },
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { commitCellDraft() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("spreadsheet_formula_input")
                        )
                        IconButton(
                            onClick = { commitCellDraft() },
                            modifier = Modifier.testTag("btn_apply_formula")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = SimlabStrings.pick(lang, "Terapkan Sel", "Apply Cell"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(
                            onClick = {
                                formulaDraft = selectedCell.rawInput
                                isInlineEditing = false
                            },
                            modifier = Modifier.testTag("btn_cancel_formula")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = SimlabStrings.cancel(lang),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text(
                            text = if (selectedCell.isFormula) {
                                "${selectedCell.rawInput}  →  ${selectedCell.displayText}"
                            } else {
                                selectedCell.displayText.ifBlank { "-" }
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = if (selectedCell.errorCode != null) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (isEditMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("=SUM()", "=AVERAGE()", "=IF(,,)", "=SUMIF(,,)", "=COUNT()", "=MIN()", "=MAX()", "=ROUND(,0)").forEach { tpl ->
                            val cleanTag = tpl.filter { it.isLetter() }
                            SpreadsheetMiniChip(
                                label = tpl.removeSuffix("()").removeSuffix("(,,)").removeSuffix("(,0)"),
                                tag = "btn_tpl_$cleanTag"
                            ) {
                                formulaDraft = tpl
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }

        // Main Zoomable Grid with Sticky Row Headers (left) & Sticky Column Headers (top)
        ZoomableDocumentContainer(
            controller = zoomController,
            lockSingleFingerGestures = isEditMode && isInlineEditing,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentAlignment = Alignment.TopStart
        ) { _ ->
            Column(modifier = Modifier.fillMaxSize()) {
                // Sticky Top Column Header Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    // Frozen top-left corner cell
                    Box(
                        modifier = Modifier
                            .width(ROW_HEADER_WIDTH_DP.dp)
                            .height(34.dp)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    )
                    // Horizontally synced column headers
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(hScroll)
                    ) {
                        for (c in 0 until activeSheet.colCount) {
                            val isColSelected = c == selectedCoord.col
                            Box(
                                modifier = Modifier
                                    .width(colWidthsDp[c].dp)
                                    .height(34.dp)
                                    .background(
                                        if (isColSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = CellCoord.columnIndexToLetters(c),
                                    style = TextStyle(
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        fontFeatureSettings = "tnum",
                                        color = if (isColSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }

                // Body Rows: Sticky Left Row Numbers + Horizontally Scrollable Data Grid
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("spreadsheet_grid_rows")
                ) {
                    items(count = activeSheet.rowCount, key = { r -> "${workbook.safeActiveIndex}_r_$r" }) { r ->
                        val isRowSelected = r == selectedCoord.row
                        Row(modifier = Modifier.fillMaxWidth()) {
                            // Sticky Left Row Number Header
                            Box(
                                modifier = Modifier
                                    .width(ROW_HEADER_WIDTH_DP.dp)
                                    .height(40.dp)
                                    .background(
                                        if (isRowSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${r + 1}",
                                    style = TextStyle(
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        fontFeatureSettings = "tnum",
                                        color = if (isRowSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }

                            // Synchronized Data Cells Row
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(hScroll)
                            ) {
                                for (c in 0 until activeSheet.colCount) {
                                    val coord = CellCoord(r, c)
                                    val cell = activeSheet.cellAt(r, c)
                                    val isSelected = coord == selectedCoord
                                    val isEditingThisCell = isEditMode && isSelected && isInlineEditing

                                    val bgColor = when {
                                        cell.fillColorArgb != null -> Color(cell.fillColorArgb)
                                        isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                                        cell.errorCode != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                        cell.style == SpreadsheetRowStyle.HEADER -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        cell.style == SpreadsheetRowStyle.SUMMARY -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                        cell.style == SpreadsheetRowStyle.BODY_ALT -> MaterialTheme.colorScheme.surfaceContainerLow
                                        else -> MaterialTheme.colorScheme.surface
                                    }
                                    val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                    val borderW = if (isSelected) 2.dp else 0.5.dp

                                    val resolvedAlign = when (cell.align) {
                                        SpreadsheetCellAlign.LEFT -> TextAlign.Start
                                        SpreadsheetCellAlign.CENTER -> TextAlign.Center
                                        SpreadsheetCellAlign.RIGHT -> TextAlign.End
                                        SpreadsheetCellAlign.AUTO -> {
                                            if ((cell.numericValue != null || cell.isFormula) && cell.style != SpreadsheetRowStyle.HEADER) {
                                                TextAlign.End
                                            } else TextAlign.Start
                                        }
                                    }
                                    val boxAlign = when (resolvedAlign) {
                                        TextAlign.Center -> Alignment.Center
                                        TextAlign.End -> Alignment.CenterEnd
                                        else -> Alignment.CenterStart
                                    }
                                    val textColor = when {
                                        cell.errorCode != null -> MaterialTheme.colorScheme.error
                                        cell.textColorArgb != null -> Color(cell.textColorArgb)
                                        cell.isFormula -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(colWidthsDp[c].dp)
                                            .height(40.dp)
                                            .background(bgColor)
                                            .border(borderW, borderColor)
                                            .clickable {
                                                if (isEditMode && coord == selectedCoord) {
                                                    isInlineEditing = true
                                                } else {
                                                    if (isEditMode && coord != selectedCoord) {
                                                        commitCellDraft()
                                                    }
                                                    selectedCoord = coord
                                                }
                                            }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                        contentAlignment = boxAlign
                                    ) {
                                        if (isEditingThisCell) {
                                            BasicTextField(
                                                value = formulaDraft,
                                                onValueChange = { formulaDraft = it },
                                                singleLine = true,
                                                textStyle = TextStyle(
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    fontSize = 11.5.sp,
                                                    fontFamily = if (formulaDraft.startsWith("=")) FontFamily.Monospace else FontFamily.Default,
                                                    textAlign = resolvedAlign
                                                ),
                                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                                keyboardActions = KeyboardActions(onDone = { commitCellDraft() }),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        } else {
                                            Text(
                                                text = cell.displayText,
                                                style = TextStyle(
                                                    fontSize = if (cell.style == SpreadsheetRowStyle.TITLE) 12.5.sp else 11.5.sp,
                                                    fontWeight = when {
                                                        cell.bold -> FontWeight.Bold
                                                        cell.style == SpreadsheetRowStyle.TITLE ||
                                                            cell.style == SpreadsheetRowStyle.HEADER ||
                                                            cell.style == SpreadsheetRowStyle.SUMMARY -> FontWeight.Bold
                                                        cell.isFormula -> FontWeight.SemiBold
                                                        else -> FontWeight.Normal
                                                    },
                                                    fontStyle = if (cell.italic) FontStyle.Italic else FontStyle.Normal,
                                                    fontFeatureSettings = if (cell.numericValue != null || cell.isFormula) "tnum" else null,
                                                    color = textColor,
                                                    textAlign = resolvedAlign
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        // Google Sheets-like selection corner handle dot
                                        if (isSelected && !isEditingThisCell) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(7.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Contextual Bottom Formatting Toolbar (only in Edit mode)
        if (isEditMode) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                modifier = Modifier.testTag("spreadsheet_contextual_toolbar")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            val prev = undoStack.removeAt(undoStack.lastIndex)
                            redoStack.add(workbook)
                            onWorkbookChange(prev)
                        },
                        modifier = Modifier.testTag("btn_sheet_undo")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = SimlabStrings.pick(lang, "Urungkan", "Undo"))
                    }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            val next = redoStack.removeAt(redoStack.lastIndex)
                            undoStack.add(workbook)
                            onWorkbookChange(next)
                        },
                        modifier = Modifier.testTag("btn_sheet_redo")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = SimlabStrings.pick(lang, "Ulangi", "Redo"))
                    }
                    FilterChip(
                        selected = selectedCell.bold,
                        onClick = { updateActiveCellFormat { it.copy(bold = !it.bold) } },
                        label = { Icon(Icons.Default.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = selectedCell.italic,
                        onClick = { updateActiveCellFormat { it.copy(italic = !it.italic) } },
                        label = { Icon(Icons.Default.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = selectedCell.align == SpreadsheetCellAlign.LEFT,
                        onClick = { updateActiveCellFormat { it.copy(align = SpreadsheetCellAlign.LEFT) } },
                        label = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = "Left", modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = selectedCell.align == SpreadsheetCellAlign.CENTER,
                        onClick = { updateActiveCellFormat { it.copy(align = SpreadsheetCellAlign.CENTER) } },
                        label = { Icon(Icons.Default.FormatAlignCenter, contentDescription = "Center", modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    FilterChip(
                        selected = selectedCell.align == SpreadsheetCellAlign.RIGHT,
                        onClick = { updateActiveCellFormat { it.copy(align = SpreadsheetCellAlign.RIGHT) } },
                        label = { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, contentDescription = "Right", modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                    IconButton(
                        onClick = {
                            val idx = CellTextColorCycle.indexOf(selectedCell.textColorArgb)
                            val nextColor = CellTextColorCycle[(idx + 1) % CellTextColorCycle.size]
                            updateActiveCellFormat { it.copy(textColorArgb = nextColor) }
                        }
                    ) {
                        Icon(
                            Icons.Default.FormatColorText,
                            contentDescription = SimlabStrings.pick(lang, "Ganti warna teks sel", "Cycle cell text color"),
                            tint = selectedCell.textColorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(
                        onClick = {
                            val idx = CellFillColorCycle.indexOf(selectedCell.fillColorArgb)
                            val nextFill = CellFillColorCycle[(idx + 1) % CellFillColorCycle.size]
                            updateActiveCellFormat { it.copy(fillColorArgb = nextFill) }
                        }
                    ) {
                        Icon(
                            Icons.Default.FormatColorFill,
                            contentDescription = SimlabStrings.pick(lang, "Ganti warna latar sel", "Cycle cell fill color"),
                            tint = selectedCell.fillColorArgb?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
                        )
                    }
                    listOf(
                        SpreadsheetNumberFormat.GENERAL to "Gen",
                        SpreadsheetNumberFormat.NUMBER to "123",
                        SpreadsheetNumberFormat.CURRENCY_IDR to "Rp",
                        SpreadsheetNumberFormat.PERCENT to "%"
                    ).forEach { (fmt, label) ->
                        FilterChip(
                            selected = selectedCell.numberFormat == fmt,
                            onClick = { updateActiveCellFormat { it.copy(numberFormat = fmt) } },
                            label = { Text(label, fontSize = 11.sp) },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                    SpreadsheetMiniChip(label = "+ Baris", tag = "btn_add_row") {
                        commitCellDraft()
                        pushWorkbook(
                            ExcelFormulaEngine.recalculate(
                                workbook.updateActiveSheet { it.withInsertedRow(selectedCoord.row + 1) }
                            )
                        )
                    }
                    SpreadsheetMiniChip(label = "- Baris", tag = "btn_del_row") {
                        pushWorkbook(
                            ExcelFormulaEngine.recalculate(
                                workbook.updateActiveSheet { it.withDeletedRow(selectedCoord.row) }
                            )
                        )
                    }
                    SpreadsheetMiniChip(label = "+ Kolom", tag = "btn_add_col") {
                        commitCellDraft()
                        pushWorkbook(
                            ExcelFormulaEngine.recalculate(
                                workbook.updateActiveSheet { it.withInsertedColumn(selectedCoord.col + 1) }
                            )
                        )
                    }
                    SpreadsheetMiniChip(label = "- Kolom", tag = "btn_del_col") {
                        pushWorkbook(
                            ExcelFormulaEngine.recalculate(
                                workbook.updateActiveSheet { it.withDeletedColumn(selectedCoord.col) }
                            )
                        )
                    }
                }
            }
        }

        // Google Sheets-style Bottom Sheet Tabs Bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isEditMode) {
                        IconButton(
                            onClick = {
                                newSheetName = "Sheet${workbook.sheets.size + 1}"
                                showAddSheetDialog = true
                            },
                            modifier = Modifier.testTag("btn_add_sheet")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = SimlabStrings.pick(lang, "Tambah Sheet", "Add Sheet"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    workbook.sheets.forEachIndexed { idx, sheet ->
                        val isSelected = idx == workbook.safeActiveIndex
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (isEditMode) commitCellDraft()
                                onWorkbookChange(workbook.copy(activeSheetIndex = idx))
                            },
                            label = {
                                Text(
                                    text = sheet.name,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            trailingIcon = if (isEditMode && isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = SimlabStrings.pick(lang, "Ubah nama sheet", "Rename sheet"),
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable {
                                                renameText = sheet.name
                                                showRenameDialog = true
                                            }
                                    )
                                }
                            } else null,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("sheet_tab_$idx")
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text(SimlabStrings.pick(lang, "Ubah Nama Sheet", "Rename Sheet")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it },
                        singleLine = true,
                        label = { Text(SimlabStrings.pick(lang, "Nama Sheet", "Sheet Name")) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (workbook.sheets.size > 1) {
                        TextButton(
                            onClick = {
                                val nextSheets = workbook.sheets.toMutableList().apply {
                                    removeAt(workbook.safeActiveIndex)
                                }
                                pushWorkbook(
                                    ExcelFormulaEngine.recalculate(
                                        workbook.copy(
                                            sheets = nextSheets,
                                            activeSheetIndex = (workbook.safeActiveIndex - 1).coerceAtLeast(0)
                                        )
                                    )
                                )
                                showRenameDialog = false
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                SimlabStrings.pick(lang, "Hapus Sheet Ini", "Delete This Sheet"),
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    pushWorkbook(ExcelFormulaEngine.recalculate(workbook.withRenamedActiveSheet(renameText)))
                    showRenameDialog = false
                }) { Text(SimlabStrings.save(lang)) }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }

    if (showAddSheetDialog) {
        AlertDialog(
            onDismissRequest = { showAddSheetDialog = false },
            title = { Text(SimlabStrings.pick(lang, "Tambah Sheet Baru", "Add New Sheet")) },
            text = {
                OutlinedTextField(
                    value = newSheetName,
                    onValueChange = { newSheetName = it },
                    singleLine = true,
                    label = { Text(SimlabStrings.pick(lang, "Nama Sheet", "Sheet Name")) },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    pushWorkbook(workbook.withNewSheet(newSheetName))
                    showAddSheetDialog = false
                }) { Text(SimlabStrings.pick(lang, "Tambah", "Add")) }
            },
            dismissButton = {
                TextButton(onClick = { showAddSheetDialog = false }) { Text(SimlabStrings.cancel(lang)) }
            }
        )
    }
}

@Composable
private fun SpreadsheetMiniChip(
    label: String,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .heightIn(min = 48.dp)
            .testTag(tag)
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
