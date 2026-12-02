package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ConsumableItem
import com.example.data.model.ConsumableTxType
import com.example.data.model.Lab
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConsumableFormDialog(
    labs: List<Lab>,
    defaultLabId: String,
    initial: ConsumableItem?,
    isSubmitting: Boolean,
    defaultMinStock: Int = 5,
    onDismiss: () -> Unit,
    onSave: (ConsumableItem) -> Unit
) {
    val lang = LocalAppLanguage.current
    val initialLab = remember(initial, labs, defaultLabId) {
        val cand = initial?.labId?.takeIf { it.isNotBlank() }
            ?: defaultLabId.takeIf { it.isNotBlank() && it != "ALL" }
            ?: labs.firstOrNull()?.code.orEmpty()
        cand
    }
    var selectedLabId by remember { mutableStateOf(initialLab) }
    var labExpanded by remember { mutableStateOf(false) }
    var code by remember(initial) { mutableStateOf(initial?.code.orEmpty()) }
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var category by remember(initial) { mutableStateOf(initial?.category ?: "Kabel & Konektor") }
    var unit by remember(initial) { mutableStateOf(initial?.unit ?: "pcs") }
    var currentStockStr by remember(initial) { mutableStateOf((initial?.currentStock ?: 10).toString()) }
    var minStockStr by remember(initial, defaultMinStock) {
        mutableStateOf((initial?.minStock ?: defaultMinStock.coerceAtLeast(0)).toString())
    }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }

    val unitSuggestions = remember { listOf("pcs", "meter", "box", "roll", "pack") }
    val curStock = currentStockStr.toIntOrNull() ?: -1
    val minStock = minStockStr.toIntOrNull() ?: -1
    val isValid = selectedLabId.isNotBlank() && code.isNotBlank() && name.isNotBlank() && curStock >= 0 && minStock >= 0

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (initial == null) {
                    localizedText("Tambah Bahan Habis Pakai", "Add Consumable Item")
                } else {
                    localizedText("Ubah Bahan Habis Pakai", "Edit Consumable Item")
                },
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = labExpanded,
                    onExpandedChange = { labExpanded = !labExpanded }
                ) {
                    val labLabel = labs.firstOrNull { it.code == selectedLabId }?.let { "${it.name} (${it.code})" } ?: selectedLabId
                    OutlinedTextField(
                        value = labLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(SimlabStrings.labRoom(lang)) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = labExpanded) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = labExpanded,
                        onDismissRequest = { labExpanded = false }
                    ) {
                        labs.forEach { lab ->
                            DropdownMenuItem(
                                text = { Text("${lab.name} (${lab.code})") },
                                onClick = {
                                    selectedLabId = lab.code
                                    labExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text(localizedText("Kode Bahan (misal BHP-RJ45)", "Item Code (e.g. BHP-RJ45)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_consumable_code")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(localizedText("Nama Bahan (misal Konektor RJ45 Cat6)", "Item Name (e.g. RJ45 Cat6 Connector)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_consumable_name")
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(localizedText("Kategori", "Category")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(localizedText("Satuan", "Unit"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    unitSuggestions.forEach { u ->
                        FilterChip(
                            selected = unit.equals(u, ignoreCase = true),
                            onClick = { unit = u },
                            label = { Text(u, fontSize = 11.sp) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = currentStockStr,
                        onValueChange = { currentStockStr = it.filter { c -> c.isDigit() } },
                        label = { Text(localizedText("Stok Awal/Saat Ini", "Current Stock")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("input_consumable_stock")
                    )
                    OutlinedTextField(
                        value = minStockStr,
                        onValueChange = { minStockStr = it.filter { c -> c.isDigit() } },
                        label = { Text(localizedText("Batas Minimum", "Min Threshold")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("input_consumable_min")
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(localizedText("Catatan Lokasi / Rak (Opsional)", "Shelf / Storage Notes (Optional)")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val base = initial ?: ConsumableItem()
                    onSave(
                        base.copy(
                            labId = selectedLabId,
                            code = code.trim().uppercase(),
                            name = name.trim(),
                            category = category.trim().ifBlank { "Kabel & Konektor" },
                            unit = unit.trim().ifBlank { "pcs" },
                            currentStock = curStock,
                            minStock = minStock,
                            notes = notes.trim()
                        )
                    )
                },
                enabled = !isSubmitting && isValid,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_consumable")
            ) {
                if (isSubmitting) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                else Text(SimlabStrings.save(lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}

@Composable
fun ConsumableTransactionDialog(
    item: ConsumableItem,
    txType: ConsumableTxType,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (quantity: Int, purposeOrSource: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var qtyStr by remember { mutableStateOf("1") }
    var purpose by remember { mutableStateOf("") }
    val qty = qtyStr.toIntOrNull() ?: 0
    val exceedsStock = txType == ConsumableTxType.OUT && qty > item.currentStock
    val isValid = qty > 0 && !exceedsStock && purpose.isNotBlank()

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = "${txType.labelFor(lang)} • ${item.name}",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = localizedText(
                        "Stok saat ini: ${item.currentStock} ${item.unit} • ${SimlabStrings.labRoom(lang)} ${item.labId}",
                        "Current stock: ${item.currentStock} ${item.unit} • ${SimlabStrings.labRoom(lang)} ${item.labId}"
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = qtyStr,
                    onValueChange = { qtyStr = it.filter { c -> c.isDigit() } },
                    label = { Text(localizedText("Jumlah (${item.unit})", "Quantity (${item.unit})")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = exceedsStock,
                    supportingText = if (exceedsStock) {
                        {
                            Text(
                                localizedText(
                                    "Melebihi stok tersedia (${item.currentStock} ${item.unit})",
                                    "Exceeds available stock (${item.currentStock} ${item.unit})"
                                )
                            )
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_consumable_tx_qty")
                )
                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it },
                    label = {
                        Text(
                            if (txType == ConsumableTxType.IN) {
                                localizedText("Sumber Pengadaan / Restock", "Procurement / Restock Source")
                            } else {
                                localizedText("Keperluan Praktikum / Perbaikan", "Practicum / Repair Purpose")
                            }
                        )
                    },
                    modifier = Modifier.fillMaxWidth().testTag("input_consumable_tx_purpose")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(qty, purpose.trim()) },
                enabled = !isSubmitting && isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (txType == ConsumableTxType.IN) Color(0xFF059669) else Color(0xFF0284C7)
                ),
                modifier = Modifier.testTag("btn_confirm_consumable_tx")
            ) {
                Text(SimlabStrings.confirm(lang))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
