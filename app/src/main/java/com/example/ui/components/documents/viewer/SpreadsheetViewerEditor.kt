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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Functions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.documents.CellCoord
import com.example.domain.documents.ExcelFormulaEngine
import com.example.domain.documents.SpreadsheetRowStyle
import com.example.domain.documents.SpreadsheetWorkbook
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

private const val ROW_HEADER_WIDTH_DP = 44
private const val MIN_COL_WIDTH_DP = 92
private const val MAX_COL_WIDTH_DP = 210

@Composable
fun SpreadsheetViewerEditor(
    workbook: SpreadsheetWorkbook,
    isEditMode: Boolean,
    onWorkbookChange: (SpreadsheetWorkbook) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val activeSheet = workbook.activeSheet
    val hScroll = rememberScrollState()

    var selectedCoord by remember(workbook.safeActiveIndex) { mutableStateOf(CellCoord(0, 0)) }
    var formulaDraft by remember(workbook.safeActiveIndex, selectedCoord, workbook) {
        mutableStateOf(activeSheet.cellAt(selectedCoord.row, selectedCoord.col).rawInput)
    }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var showAddSheetDialog by remember { mutableStateOf(false) }
    var newSheetName by remember { mutableStateOf("") }

    LaunchedEffect(selectedCoord, workbook.safeActiveIndex) {
        formulaDraft = workbook.activeSheet.cellAt(selectedCoord.row, selectedCoord.col).rawInput
    }

    fun commitCellDraft(draft: String = formulaDraft) {
        val next = workbook.updateActiveSheet { sheet ->
            sheet.withCell(selectedCoord.row, selectedCoord.col, draft)
        }
        onWorkbookChange(ExcelFormulaEngine.recalculate(next))
    }

    val colWidthsDp = remember(activeSheet.colCount, activeSheet.columnWidths) {
        (0 until activeSheet.colCount).map { c ->
            val rawW = activeSheet.columnWidths.getOrNull(c) ?: 16.0
            (rawW * 6.5).toInt().coerceIn(MIN_COL_WIDTH_DP, MAX_COL_WIDTH_DP)
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Multi-sheet tab strip
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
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
            }
        }

        // Formula bar (always visible for formula inspection; editable in Edit mode)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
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
                                formulaDraft = activeSheet.cellAt(selectedCoord.row, selectedCoord.col).rawInput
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
                        val activeCell = activeSheet.cellAt(selectedCoord.row, selectedCoord.col)
                        Text(
                            text = if (activeCell.isFormula) {
                                "${activeCell.rawInput}  →  ${activeCell.displayText}"
                            } else {
                                activeCell.rawInput.ifBlank { "-" }
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            color = if (activeCell.errorCode != null) {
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

                // Quick row/column & formula template helpers in Edit mode
                if (isEditMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val insertFormula: (String) -> Unit = { tpl ->
                            formulaDraft = tpl
                        }
                        SpreadsheetMiniChip(label = "+ Baris", tag = "btn_add_row") {
                            commitCellDraft()
                            onWorkbookChange(
                                ExcelFormulaEngine.recalculate(
                                    workbook.updateActiveSheet { it.withInsertedRow(selectedCoord.row + 1) }
                                )
                            )
                        }
                        SpreadsheetMiniChip(label = "- Baris", tag = "btn_del_row") {
                            onWorkbookChange(
                                ExcelFormulaEngine.recalculate(
                                    workbook.updateActiveSheet { it.withDeletedRow(selectedCoord.row) }
                                )
                            )
                        }
                        SpreadsheetMiniChip(label = "+ Kolom", tag = "btn_add_col") {
                            commitCellDraft()
                            onWorkbookChange(
                                ExcelFormulaEngine.recalculate(
                                    workbook.updateActiveSheet { it.withInsertedColumn(selectedCoord.col + 1) }
                                )
                            )
                        }
                        SpreadsheetMiniChip(label = "- Kolom", tag = "btn_del_col") {
                            onWorkbookChange(
                                ExcelFormulaEngine.recalculate(
                                    workbook.updateActiveSheet { it.withDeletedColumn(selectedCoord.col) }
                                )
                            )
                        }
                        listOf("=SUM()", "=AVERAGE()", "=IF(,,)", "=SUMIF(,,)", "=COUNT()", "=MIN()", "=MAX()", "=ROUND(,0)").forEach { tpl ->
                            SpreadsheetMiniChip(label = tpl.removeSuffix("()").removeSuffix("(,,)").removeSuffix("(,0)"), tag = "btn_tpl_${tpl.filter { it.isLetter() }}") {
                                insertFormula(tpl)
                            }
                        }
                    }
                }
            }
        }

        // 2-finger pinch-to-zoom grid area
        TwoFingerZoomContainer(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentAlignment = Alignment.TopStart,
            resetKey = workbook.safeActiveIndex
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .horizontalScroll(hScroll)
            ) {
                // Column header row
                Row(
                    modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)
                ) {
                    Box(
                        modifier = Modifier
                            .width(ROW_HEADER_WIDTH_DP.dp)
                            .height(34.dp)
                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    )
                    for (c in 0 until activeSheet.colCount) {
                        val isColSelected = c == selectedCoord.col
                        Box(
                            modifier = Modifier
                                .width(colWidthsDp[c].dp)
                                .height(34.dp)
                                .background(
                                    if (isColSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = CellCoord.columnIndexToLetters(c),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (isColSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Data rows
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("spreadsheet_grid_rows")
                ) {
                    items(count = activeSheet.rowCount, key = { r -> "${workbook.safeActiveIndex}_r_$r" }) { r ->
                        val isRowSelected = r == selectedCoord.row
                        Row {
                            Box(
                                modifier = Modifier
                                    .width(ROW_HEADER_WIDTH_DP.dp)
                                    .height(38.dp)
                                    .background(
                                        if (isRowSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                                        else MaterialTheme.colorScheme.surfaceContainerHigh
                                    )
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${r + 1}",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isRowSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            for (c in 0 until activeSheet.colCount) {
                                val coord = CellCoord(r, c)
                                val cell = activeSheet.cellAt(r, c)
                                val isSelected = coord == selectedCoord
                                val bgColor = when {
                                    isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                    cell.errorCode != null -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                                    cell.style == SpreadsheetRowStyle.HEADER -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    cell.style == SpreadsheetRowStyle.SUMMARY -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                                    cell.style == SpreadsheetRowStyle.BODY_ALT -> MaterialTheme.colorScheme.surfaceContainerLow
                                    else -> MaterialTheme.colorScheme.surface
                                }
                                val borderColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                val borderW = if (isSelected) 1.5.dp else 0.5.dp
                                val isRightAligned = cell.numericValue != null || cell.isFormula

                                Box(
                                    modifier = Modifier
                                        .width(colWidthsDp[c].dp)
                                        .height(38.dp)
                                        .background(bgColor)
                                        .border(borderW, borderColor)
                                        .clickable {
                                            if (isEditMode && coord != selectedCoord) {
                                                commitCellDraft()
                                            }
                                            selectedCoord = coord
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    contentAlignment = if (isRightAligned && cell.style != SpreadsheetRowStyle.HEADER) {
                                        Alignment.CenterEnd
                                    } else {
                                        Alignment.CenterStart
                                    }
                                ) {
                                    Text(
                                        text = cell.displayText,
                                        fontSize = if (cell.style == SpreadsheetRowStyle.TITLE) 12.5.sp else 11.5.sp,
                                        fontWeight = when (cell.style) {
                                            SpreadsheetRowStyle.TITLE,
                                            SpreadsheetRowStyle.HEADER,
                                            SpreadsheetRowStyle.SUMMARY -> FontWeight.Bold
                                            else -> if (cell.isFormula) FontWeight.SemiBold else FontWeight.Normal
                                        },
                                        color = when {
                                            cell.errorCode != null -> MaterialTheme.colorScheme.error
                                            cell.isFormula -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        textAlign = if (isRightAligned && cell.style != SpreadsheetRowStyle.HEADER) TextAlign.End else TextAlign.Start,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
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
                                onWorkbookChange(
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
                    onWorkbookChange(ExcelFormulaEngine.recalculate(workbook.withRenamedActiveSheet(renameText)))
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
                    onWorkbookChange(workbook.withNewSheet(newSheetName))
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
