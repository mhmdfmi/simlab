package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Asset
import com.example.data.model.AssetCategory
import com.example.data.model.AssetCondition
import com.example.data.model.AssetStatus
import com.example.data.model.Lab
import com.example.data.repository.InventoryRepository
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch

@Composable
fun CategoryDropdownField(
    selectedCategoryName: String,
    categories: List<AssetCategory>,
    onCategorySelected: (AssetCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedCategoryName.ifBlank { categories.firstOrNull()?.name ?: "PERANGKAT" },
            onValueChange = {},
            readOnly = true,
            label = { Text("Kategori Aset") },
            trailingIcon = {
                Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih Kategori", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dropdown_asset_category")
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            categories.forEach { cat ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(text = cat.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            if (cat.description.isNotBlank()) {
                                Text(
                                    text = cat.description,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    onClick = {
                        onCategorySelected(cat)
                        expanded = false
                    },
                    modifier = Modifier.testTag("dropdown_category_option_${cat.name}")
                )
            }
        }
    }
}

@Composable
fun AddAssetDialog(
    labs: List<Lab>,
    defaultLabId: String,
    existingAssets: List<Asset>,
    categories: List<AssetCategory>,
    inventoryRepository: InventoryRepository,
    onDismiss: () -> Unit,
    onSave: (Asset) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val fallbackLab = defaultLabId.ifBlank { labs.firstOrNull()?.code.orEmpty() }
    var labId by remember { mutableStateOf(fallbackLab) }
    var isAutoCode by remember { mutableStateOf(true) }
    var code by remember {
        mutableStateOf(
            if (fallbackLab.isNotBlank()) {
                InventoryRepository.computeNextAssetCode(
                    fallbackLab,
                    existingAssets.filter { it.labId.equals(fallbackLab, ignoreCase = true) }.map { it.code }
                )
            } else {
                ""
            }
        )
    }
    var name by remember { mutableStateOf("") }
    var brand by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf(categories.firstOrNull()?.id ?: "") }
    var categoryName by remember { mutableStateOf(categories.firstOrNull()?.name ?: "PERANGKAT") }
    var totalStockStr by remember { mutableStateOf("1") }
    var goodCountStr by remember { mutableStateOf("1") }
    var minorCountStr by remember { mutableStateOf("0") }
    var heavyCountStr by remember { mutableStateOf("0") }
    var lostCountStr by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(labId, isAutoCode) {
        if (isAutoCode && labId.isNotBlank()) {
            val localCodes = existingAssets.filter { it.labId.equals(labId, ignoreCase = true) }.map { it.code }
            code = InventoryRepository.computeNextAssetCode(labId, localCodes)
            val serverSuggestion = inventoryRepository.getNextAssetCode(labId)
            if (isAutoCode) {
                code = serverSuggestion
            }
        }
    }

    fun syncTotal(g: String, m: String, h: String, l: String) {
        val sum = (g.toIntOrNull() ?: 0) + (m.toIntOrNull() ?: 0) + (h.toIntOrNull() ?: 0) + (l.toIntOrNull() ?: 0)
        totalStockStr = sum.toString()
        validationError = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Aset Inventaris", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val labCodes = remember(labs) { labs.map { it.code } }
                if (labCodes.isEmpty()) {
                    Text("Belum ada ruangan lab pada cakupan Anda.", color = Color(0xFFEF4444), fontSize = 11.sp)
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        labCodes.forEach { lCode ->
                            ConditionFilterChip(label = lCode, isSelected = labId == lCode, onClick = { labId = lCode })
                        }
                    }
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        isAutoCode = false
                    },
                    label = { Text("Kode Aset (Otomatis: AST-${labId.uppercase()}-NNN)") },
                    supportingText = {
                        Text(
                            text = if (isAutoCode) "Terisi otomatis menyesuaikan Lab $labId" else "Mode manual — ketuk ikon muat ulang untuk kode otomatis",
                            fontSize = 10.sp
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                isAutoCode = true
                                coroutineScope.launch {
                                    if (labId.isNotBlank()) code = inventoryRepository.getNextAssetCode(labId)
                                }
                            },
                            modifier = Modifier.testTag("btn_refresh_auto_code")
                        ) {
                            Icon(Icons.Default.Autorenew, contentDescription = "Reset Kode Otomatis", tint = TealLight)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_asset_code")
                )
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Barang") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CategoryDropdownField(
                    selectedCategoryName = categoryName,
                    categories = categories,
                    onCategorySelected = { selectedCat ->
                        selectedCategoryId = selectedCat.id
                        categoryName = selectedCat.name
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Merk") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text("Model / Tipe") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = totalStockStr,
                    onValueChange = { raw ->
                        val clean = raw.filter { it.isDigit() }
                        totalStockStr = clean
                        val newTot = clean.toIntOrNull()
                        if (newTot != null) {
                            val damagedSum = (minorCountStr.toIntOrNull() ?: 0) +
                                (heavyCountStr.toIntOrNull() ?: 0) +
                                (lostCountStr.toIntOrNull() ?: 0)
                            if (newTot >= damagedSum) goodCountStr = (newTot - damagedSum).toString()
                        }
                        validationError = null
                    },
                    label = { Text("Jumlah Total Stok") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Rincian Kondisi Unit:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = goodCountStr,
                        onValueChange = {
                            val clean = it.filter { ch -> ch.isDigit() }
                            goodCountStr = clean
                            syncTotal(clean, minorCountStr, heavyCountStr, lostCountStr)
                        },
                        label = { Text("Baik") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minorCountStr,
                        onValueChange = {
                            val clean = it.filter { ch -> ch.isDigit() }
                            minorCountStr = clean
                            syncTotal(goodCountStr, clean, heavyCountStr, lostCountStr)
                        },
                        label = { Text("Rusak Ringan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = heavyCountStr,
                        onValueChange = {
                            val clean = it.filter { ch -> ch.isDigit() }
                            heavyCountStr = clean
                            syncTotal(goodCountStr, minorCountStr, clean, lostCountStr)
                        },
                        label = { Text("Rusak Berat") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lostCountStr,
                        onValueChange = {
                            val clean = it.filter { ch -> ch.isDigit() }
                            lostCountStr = clean
                            syncTotal(goodCountStr, minorCountStr, heavyCountStr, clean)
                        },
                        label = { Text("Hilang") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan / Keterangan") }, modifier = Modifier.fillMaxWidth())
                if (validationError != null) {
                    Text(text = validationError!!, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = labId.isNotBlank(),
                onClick = {
                    val stock = totalStockStr.toIntOrNull()
                    val g = goodCountStr.toIntOrNull() ?: 0
                    val m = minorCountStr.toIntOrNull() ?: 0
                    val h = heavyCountStr.toIntOrNull() ?: 0
                    val l = lostCountStr.toIntOrNull() ?: 0
                    if (stock == null || stock < 0) {
                        validationError = "Total stok harus angka >= 0."
                        return@Button
                    }
                    if (g + m + h + l != stock) {
                        validationError = "Jumlah rincian kondisi (${g + m + h + l}) harus sama dengan Total Stok ($stock)."
                        return@Button
                    }
                    val avail = (g + m).coerceAtMost(stock)
                    val summaryCond = when {
                        g > 0 -> AssetCondition.GOOD.code
                        m > 0 -> AssetCondition.MINOR_DAMAGE.code
                        h > 0 -> AssetCondition.HEAVY_DAMAGE.code
                        l > 0 -> AssetCondition.LOST.code
                        else -> AssetCondition.GOOD.code
                    }
                    val fallbackNextCode = InventoryRepository.computeNextAssetCode(
                        labId,
                        existingAssets.filter { it.labId.equals(labId, ignoreCase = true) }.map { it.code }
                    )
                    val matchedLab = labs.firstOrNull { it.code.equals(labId, ignoreCase = true) }
                    onSave(
                        Asset(
                            labId = labId,
                            majorId = matchedLab?.effectiveMajorId().orEmpty(),
                            majorCode = matchedLab?.effectiveMajorCode().orEmpty(),
                            categoryId = selectedCategoryId,
                            categoryName = categoryName,
                            code = code.trim().ifBlank { fallbackNextCode },
                            name = name.ifBlank { "Aset Baru" },
                            brand = brand,
                            model = model,
                            totalStock = stock,
                            availableStock = avail,
                            goodCount = g,
                            minorDamageCount = m,
                            heavyDamageCount = h,
                            lostCount = l,
                            condition = summaryCond,
                            status = AssetStatus.AVAILABLE.code,
                            notes = notes
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
