package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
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
fun EditAssetDialog(
    asset: Asset,
    labs: List<Lab>,
    categories: List<AssetCategory>,
    inventoryRepository: InventoryRepository,
    onDismiss: () -> Unit,
    onSave: (Asset) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val matchedCategory = remember(asset.categoryId, asset.categoryName, categories) {
        categories.firstOrNull {
            (asset.categoryId.isNotBlank() && it.id == asset.categoryId) ||
                it.name.equals(asset.categoryName.trim(), ignoreCase = true)
        }
    }
    var code by remember { mutableStateOf(asset.code) }
    var name by remember { mutableStateOf(asset.name) }
    var selectedLabId by remember { mutableStateOf(asset.labId) }
    var categoryId by remember { mutableStateOf(matchedCategory?.id ?: asset.categoryId) }
    var categoryName by remember {
        mutableStateOf(
            matchedCategory?.name ?: asset.categoryName.trim().uppercase().ifBlank {
                categories.firstOrNull()?.name ?: "PERANGKAT"
            }
        )
    }
    var brand by remember { mutableStateOf(asset.brand) }
    var model by remember { mutableStateOf(asset.model) }
    var condition by remember { mutableStateOf(asset.condition) }
    var status by remember { mutableStateOf(asset.status) }
    var totalStockStr by remember { mutableStateOf(asset.totalStock.toString()) }
    var availableStockStr by remember { mutableStateOf(asset.availableStock.toString()) }
    var goodCountStr by remember { mutableStateOf(asset.effectiveGoodCount().toString()) }
    var minorCountStr by remember { mutableStateOf(asset.effectiveMinorDamageCount().toString()) }
    var heavyCountStr by remember { mutableStateOf(asset.effectiveHeavyDamageCount().toString()) }
    var lostCountStr by remember { mutableStateOf(asset.effectiveLostCount().toString()) }
    var notes by remember { mutableStateOf(asset.notes) }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun syncTotalFromBreakdown(g: String, m: String, h: String, l: String) {
        val sum = (g.toIntOrNull() ?: 0) + (m.toIntOrNull() ?: 0) + (h.toIntOrNull() ?: 0) + (l.toIntOrNull() ?: 0)
        totalStockStr = sum.toString()
        validationError = null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = TealLight)
                Text("Ubah Data Inventaris", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x2014B8A6))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "Perbarui kondisi fisik, status pemeliharaan (maintenance), atau stok jika ada alat rusak.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Kode Aset") },
                    trailingIcon = {
                        IconButton(onClick = {
                            coroutineScope.launch { code = inventoryRepository.getNextAssetCode(selectedLabId) }
                        }) {
                            Icon(Icons.Default.Autorenew, contentDescription = "Generate Kode Aset Otomatis", tint = TealLight)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Barang") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Lokasi Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val labCodes = remember(labs, asset.labId) {
                    labs.map { it.code }.ifEmpty { listOf(asset.labId).filter { it.isNotBlank() } }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    labCodes.forEach { labCode ->
                        ConditionFilterChip(
                            label = labCode,
                            isSelected = selectedLabId == labCode,
                            onClick = { selectedLabId = labCode }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text("Merk") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text("Model / Tipe") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                CategoryDropdownField(
                    selectedCategoryName = categoryName,
                    categories = categories,
                    onCategorySelected = { selectedCat ->
                        categoryId = selectedCat.id
                        categoryName = selectedCat.name
                    }
                )

                Text("Kondisi Fisik Alat:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetCondition.entries.forEach { cond ->
                        ConditionFilterChip(
                            label = cond.displayName,
                            isSelected = condition == cond.code,
                            onClick = { condition = cond.code }
                        )
                    }
                }

                Text("Status Operasional:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetStatus.entries.forEach { st ->
                        ConditionFilterChip(
                            label = st.displayName,
                            isSelected = status == st.code,
                            onClick = {
                                status = st.code
                                if (st == AssetStatus.UNDER_REPAIR && (availableStockStr.toIntOrNull() ?: 0) > 0) {
                                    val cur = availableStockStr.toIntOrNull() ?: 1
                                    availableStockStr = (cur - 1).coerceAtLeast(0).toString()
                                }
                            }
                        )
                    }
                }

                if (status != AssetStatus.UNDER_REPAIR.code) {
                    OutlinedButton(
                        onClick = {
                            status = AssetStatus.UNDER_REPAIR.code
                            condition = AssetCondition.MINOR_DAMAGE.code
                            availableStockStr = "0"
                            if (notes.isBlank()) notes = "Sedang maintenance / perbaikan."
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFF59E0B))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Set ke Mode Maintenance (Stok Tersedia = 0)", fontSize = 11.sp, color = Color(0xFFF59E0B))
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        label = { Text("Total Stok") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = availableStockStr,
                        onValueChange = {
                            availableStockStr = it.filter { ch -> ch.isDigit() }
                            validationError = null
                        },
                        label = { Text("Stok Tersedia") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Rincian Kondisi Unit (Harus = Total Stok):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = goodCountStr,
                        onValueChange = {
                            val clean = it.filter { ch -> ch.isDigit() }
                            goodCountStr = clean
                            syncTotalFromBreakdown(clean, minorCountStr, heavyCountStr, lostCountStr)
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
                            syncTotalFromBreakdown(goodCountStr, clean, heavyCountStr, lostCountStr)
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
                            syncTotalFromBreakdown(goodCountStr, minorCountStr, clean, lostCountStr)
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
                            syncTotalFromBreakdown(goodCountStr, minorCountStr, heavyCountStr, clean)
                        },
                        label = { Text("Hilang") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan Kendala / Riwayat Perbaikan") },
                    placeholder = { Text("Contoh: Komponen bermasalah, dalam perbaikan teknisi...") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(text = validationError!!, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val tot = totalStockStr.toIntOrNull()
                    val avail = availableStockStr.toIntOrNull()
                    val g = goodCountStr.toIntOrNull() ?: 0
                    val m = minorCountStr.toIntOrNull() ?: 0
                    val h = heavyCountStr.toIntOrNull() ?: 0
                    val l = lostCountStr.toIntOrNull() ?: 0

                    when {
                        tot == null || tot < 0 -> {
                            validationError = "Total stok harus berupa angka >= 0."
                            return@Button
                        }
                        avail == null || avail < 0 || avail > tot -> {
                            validationError = "Stok tersedia harus di antara 0 s.d. $tot unit."
                            return@Button
                        }
                        g < 0 || m < 0 || h < 0 || l < 0 -> {
                            validationError = "Jumlah tiap kondisi tidak boleh negatif."
                            return@Button
                        }
                        g + m + h + l != tot -> {
                            validationError = "Jumlah rincian kondisi (${g + m + h + l}) harus sama dengan Total Stok ($tot)."
                            return@Button
                        }
                    }

                    val matchedLab = labs.firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }
                    onSave(
                        asset.copy(
                            code = code.ifBlank { asset.code },
                            name = name.ifBlank { asset.name },
                            labId = selectedLabId,
                            majorId = matchedLab?.effectiveMajorId() ?: asset.majorId,
                            majorCode = matchedLab?.effectiveMajorCode() ?: asset.majorCode,
                            categoryId = categoryId,
                            categoryName = categoryName,
                            brand = brand,
                            model = model,
                            condition = condition,
                            status = status,
                            totalStock = tot,
                            availableStock = avail,
                            goodCount = g,
                            minorDamageCount = m,
                            heavyDamageCount = h,
                            lostCount = l,
                            notes = notes
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

