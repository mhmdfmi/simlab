package com.example.ui.components.inventory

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.inventory.ConsumableItem
import com.example.data.model.inventory.ConsumableTxType
import com.example.data.model.shared.Lab
import com.example.data.repository.inventory.CategoryRepository
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.util.ConsumableCodeHelper

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ConsumableFormDialog(
    labs: List<Lab>,
    defaultLabId: String,
    initial: ConsumableItem?,
    isSubmitting: Boolean,
    categories: List<AssetCategory> = emptyList(),
    existingConsumables: List<ConsumableItem> = emptyList(),
    defaultMinStock: Int = 5,
    onDismiss: () -> Unit,
    onSave: (ConsumableItem) -> Unit
) {
    val lang = LocalAppLanguage.current
    val initialLab = remember(initial, labs, defaultLabId) {
        initial?.labId?.takeIf { it.isNotBlank() }
            ?: defaultLabId.takeIf { it.isNotBlank() && it != "ALL" }
            ?: labs.firstOrNull()?.code.orEmpty()
    }
    val scopedCategoryOptions = remember(categories, initial?.category) {
        val base = categories
            .filter { it.effectiveScope() == CategoryScope.CONSUMABLE }
            .ifEmpty { CategoryRepository.DEFAULT_CONSUMABLE_CATEGORIES }
        val existingCat = initial?.category?.trim().orEmpty()
        if (existingCat.isNotBlank() && base.none { it.name.equals(existingCat, ignoreCase = true) }) {
            base + AssetCategory(
                id = "legacy_${existingCat.lowercase()}",
                name = existingCat.uppercase(),
                description = "",
                scope = CategoryScope.CONSUMABLE.code
            )
        } else {
            base
        }
    }

    var selectedLabId by remember { mutableStateOf(initialLab) }
    var labExpanded by remember { mutableStateOf(false) }
    val sameLabCodes = remember(selectedLabId, existingConsumables, initial?.id) {
        existingConsumables
            .filter { it.labId.equals(selectedLabId, ignoreCase = true) && it.id != initial?.id }
            .map { it.code }
    }
    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var hasManuallyEditedCode by remember(initial?.id) {
        mutableStateOf(initial != null && initial.code.isNotBlank())
    }
    var code by remember(initial?.id) {
        mutableStateOf(
            initial?.code?.takeIf { it.isNotBlank() }
                ?: ConsumableCodeHelper.resolveUniqueCode(
                    rawCode = ConsumableCodeHelper.generateCodeFromName(initial?.name.orEmpty()),
                    existingCodes = sameLabCodes,
                    fallbackName = initial?.name.orEmpty()
                )
        )
    }
    var category by remember(initial?.id, scopedCategoryOptions) {
        mutableStateOf(
            initial?.category?.takeIf { it.isNotBlank() }?.uppercase()
                ?: scopedCategoryOptions.firstOrNull()?.name
                ?: "KABEL & KONEKTOR"
        )
    }
    var categoryExpanded by remember { mutableStateOf(false) }
    var unit by remember(initial?.id) { mutableStateOf(initial?.unit ?: "pcs") }
    var currentStockStr by remember(initial?.id) { mutableStateOf((initial?.currentStock ?: 10).toString()) }
    var minStockStr by remember(initial?.id, defaultMinStock) {
        mutableStateOf((initial?.minStock ?: defaultMinStock.coerceAtLeast(0)).toString())
    }
    var notes by remember(initial?.id) { mutableStateOf(initial?.notes.orEmpty()) }

    val unitSuggestions = remember { listOf("pcs", "meter", "box", "roll", "pack") }
    val curStock = currentStockStr.toIntOrNull() ?: -1
    val minStock = minStockStr.toIntOrNull() ?: -1
    val normalizedCode = ConsumableCodeHelper.ensureBhpPrefix(code, name)
    val isValid = selectedLabId.isNotBlank() &&
        normalizedCode.isNotBlank() &&
        name.isNotBlank() &&
        category.isNotBlank() &&
        curStock >= 0 &&
        minStock >= 0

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
                                    labExpanded = false
                                    selectedLabId = lab.code
                                    if (!hasManuallyEditedCode && name.isNotBlank()) {
                                        val nextLabCodes = existingConsumables
                                            .filter { it.labId.equals(lab.code, ignoreCase = true) && it.id != initial?.id }
                                            .map { it.code }
                                        code = ConsumableCodeHelper.resolveUniqueCode(
                                            rawCode = ConsumableCodeHelper.generateCodeFromName(name),
                                            existingCodes = nextLabCodes,
                                            fallbackName = name
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { updatedName ->
                        name = updatedName
                        if (!hasManuallyEditedCode) {
                            code = ConsumableCodeHelper.resolveUniqueCode(
                                rawCode = ConsumableCodeHelper.generateCodeFromName(updatedName),
                                existingCodes = sameLabCodes,
                                fallbackName = updatedName
                            )
                        }
                    },
                    label = { Text(localizedText("Nama Bahan (misal RJ45 / Kabel UTP)", "Item Name (e.g. RJ45 / UTP Cable)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_consumable_name")
                )

                OutlinedTextField(
                    value = code,
                    onValueChange = { typedCode ->
                        hasManuallyEditedCode = true
                        code = typedCode.uppercase()
                    },
                    label = { Text(localizedText("Kode Bahan (Diawali BHP)", "Item Code (Prefixed with BHP)")) },
                    placeholder = { Text("BHP-RJ45") },
                    supportingText = {
                        Text(
                            text = when {
                                !hasManuallyEditedCode -> localizedText(
                                    "Terisi otomatis dari nama bahan (BHP-[NAMA]), tetap dapat diubah manual",
                                    "Auto-generated from item name (BHP-[NAME]), still editable"
                                )
                                code.isNotBlank() && normalizedCode != code.trim().uppercase() -> localizedText(
                                    "Akan disimpan sebagai $normalizedCode • Ketuk reset untuk otomatis",
                                    "Will save as $normalizedCode • Tap reset for auto-code"
                                )
                                else -> localizedText(
                                    "Mode manual aktif • Ketuk ikon reset untuk mengikuti nama bahan",
                                    "Manual mode • Tap reset icon to sync from item name"
                                )
                            },
                            fontSize = 10.sp
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                hasManuallyEditedCode = false
                                code = ConsumableCodeHelper.resolveUniqueCode(
                                    rawCode = ConsumableCodeHelper.generateCodeFromName(name),
                                    existingCodes = sameLabCodes,
                                    fallbackName = name
                                )
                            },
                            modifier = Modifier.testTag("btn_reset_consumable_code")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = localizedText("Generate ulang kode dari nama", "Regenerate code from name"),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_consumable_code")
                )

                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(localizedText("Kategori Bahan Habis Pakai", "Consumable Category")) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .testTag("dropdown_consumable_category")
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        scopedCategoryOptions.forEach { opt ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(opt.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        if (opt.description.isNotBlank()) {
                                            Text(
                                                text = opt.description,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                },
                                onClick = {
                                    categoryExpanded = false
                                    category = opt.name
                                },
                                modifier = Modifier.testTag("dropdown_consumable_cat_${opt.name}")
                            )
                        }
                    }
                }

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
                    val finalCode = ConsumableCodeHelper.ensureBhpPrefix(code, name)
                    onSave(
                        base.copy(
                            labId = selectedLabId,
                            code = finalCode,
                            name = name.trim(),
                            category = category.trim().ifBlank { "KABEL & KONEKTOR" },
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
