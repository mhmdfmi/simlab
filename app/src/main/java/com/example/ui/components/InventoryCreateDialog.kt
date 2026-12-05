package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.domain.AssetStockPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import kotlinx.coroutines.launch

@Composable
fun CategoryDropdownField(
    selectedCategoryName: String,
    categories: List<AssetCategory>,
    onCategorySelected: (AssetCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedCategoryName.ifBlank { categories.firstOrNull()?.name ?: "PERANGKAT" },
            onValueChange = {},
            readOnly = true,
            label = { Text(localizedText("Kategori Aset", "Asset Category")) },
            trailingIcon = {
                Icon(Icons.Default.ArrowDropDown, contentDescription = localizedText("Pilih Kategori", "Select Category"), tint = MaterialTheme.colorScheme.onSurfaceVariant)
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
    assetCodePrefix: String = "AST",
    onDismiss: () -> Unit,
    onSave: (Asset) -> Unit
) {
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val cleanPrefix = remember(assetCodePrefix) {
        assetCodePrefix.trim().uppercase().replace(Regex("[^A-Z0-9]"), "").take(8).ifBlank { "AST" }
    }
    val fallbackLab = defaultLabId.ifBlank { labs.firstOrNull()?.code.orEmpty() }
    var labId by rememberSaveable { mutableStateOf(fallbackLab) }
    var isAutoCode by rememberSaveable { mutableStateOf(true) }
    var code by rememberSaveable {
        mutableStateOf(
            if (fallbackLab.isNotBlank()) {
                InventoryRepository.computeNextAssetCode(
                    fallbackLab,
                    existingAssets.filter { it.labId.equals(fallbackLab, ignoreCase = true) }.map { it.code },
                    prefix = cleanPrefix
                )
            } else {
                ""
            }
        )
    }
    var name by rememberSaveable { mutableStateOf("") }
    var brand by rememberSaveable { mutableStateOf("") }
    var model by rememberSaveable { mutableStateOf("") }
    var selectedCategoryId by rememberSaveable { mutableStateOf(categories.firstOrNull()?.id ?: "") }
    var categoryName by rememberSaveable { mutableStateOf(categories.firstOrNull()?.name ?: "PERANGKAT") }
    var totalStockStr by rememberSaveable { mutableStateOf("1") }
    var goodCountStr by rememberSaveable { mutableStateOf("1") }
    var minorCountStr by rememberSaveable { mutableStateOf("0") }
    var heavyCountStr by rememberSaveable { mutableStateOf("0") }
    var lostCountStr by rememberSaveable { mutableStateOf("0") }
    var notes by rememberSaveable { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(labId, isAutoCode, cleanPrefix) {
        if (isAutoCode && labId.isNotBlank()) {
            val localCodes = existingAssets.filter { it.labId.equals(labId, ignoreCase = true) }.map { it.code }
            code = InventoryRepository.computeNextAssetCode(labId, localCodes, prefix = cleanPrefix)
            val serverSuggestion = inventoryRepository.getNextAssetCode(labId, prefix = cleanPrefix)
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

    val previewGood = goodCountStr.toIntOrNull() ?: 0
    val previewMinor = minorCountStr.toIntOrNull() ?: 0
    val previewHeavy = heavyCountStr.toIntOrNull() ?: 0
    val previewLost = lostCountStr.toIntOrNull() ?: 0
    val previewTotal = totalStockStr.toIntOrNull() ?: 0
    val previewUsable = (previewGood + previewMinor).coerceAtMost(previewTotal)
    val previewNonActive = previewHeavy + previewLost

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedText("Tambah Aset Inventaris", "Add Inventory Asset"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${SimlabStrings.labRoom(lang)}:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                val labCodes = remember(labs) { labs.map { it.code } }
                if (labCodes.isEmpty()) {
                    Text(localizedText("Belum ada Ruang Lab pada cakupan Anda.", "No Lab Rooms available in your scope."), color = Color(0xFFEF4444), fontSize = 11.sp)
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
                    label = { Text(localizedText("Kode Aset (Otomatis: $cleanPrefix-${labId.uppercase()}-NNN)", "Asset Code (Auto: $cleanPrefix-${labId.uppercase()}-NNN)")) },
                    supportingText = {
                        Text(
                            text = if (isAutoCode) {
                                localizedText("Terisi otomatis menyesuaikan ${SimlabStrings.labRoom(lang)} $labId", "Auto-filled for ${SimlabStrings.labRoom(lang)} $labId")
                            } else {
                                localizedText("Mode manual — ketuk ikon muat ulang untuk kode otomatis", "Manual mode — tap refresh icon for auto code")
                            },
                            fontSize = 10.sp
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                isAutoCode = true
                                coroutineScope.launch {
                                    if (labId.isNotBlank()) code = inventoryRepository.getNextAssetCode(labId, prefix = cleanPrefix)
                                }
                            },
                            modifier = Modifier.testTag("btn_refresh_auto_code")
                        ) {
                            Icon(Icons.Default.Autorenew, contentDescription = localizedText("Reset Kode Otomatis", "Reset Auto Code"), tint = TealLight)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_asset_code")
                )
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(localizedText("Nama Aset", "Asset Name")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                CategoryDropdownField(
                    selectedCategoryName = categoryName,
                    categories = categories,
                    onCategorySelected = { selectedCat ->
                        selectedCategoryId = selectedCat.id
                        categoryName = selectedCat.name
                    }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text(localizedText("Merk", "Brand")) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = model, onValueChange = { model = it }, label = { Text(localizedText("Model / Tipe", "Model / Type")) }, singleLine = true, modifier = Modifier.weight(1f))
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
                    label = { Text(localizedText("Jumlah Total Stok", "Total Stock Quantity")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(localizedText("Rincian Kondisi Unit:", "Unit Condition Breakdown:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = goodCountStr,
                        onValueChange = {
                            val clean = it.filter { ch -> ch.isDigit() }
                            goodCountStr = clean
                            syncTotal(clean, minorCountStr, heavyCountStr, lostCountStr)
                        },
                        label = { Text(AssetCondition.GOOD.labelFor(lang)) },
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
                        label = { Text(AssetCondition.MINOR_DAMAGE.labelFor(lang)) },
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
                        label = { Text(AssetCondition.HEAVY_DAMAGE.labelFor(lang)) },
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
                        label = { Text(AssetCondition.LOST.labelFor(lang)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = localizedText(
                                "Siap Pakai (Baik+R.Ringan): $previewUsable unit • Nonaktif/Hilang: $previewNonActive unit",
                                "Usable (Good+Minor): $previewUsable units • Inactive/Lost: $previewNonActive units"
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (previewUsable == 0 && previewTotal > 0) {
                                localizedText(
                                    "Seluruh unit rusak berat/hilang -> status otomatis Nonaktif/Afkir (Tersedia = 0)",
                                    "All units heavily damaged/lost -> status automatically set to Decommissioned (Available = 0)"
                                )
                            } else {
                                localizedText(
                                    "Stok Tersedia awal = $previewUsable unit (Rusak Ringan tetap masuk stok siap pakai & kartu Perlu Perbaikan)",
                                    "Initial Available Stock = $previewUsable units (Minor damage remains usable & flagged Needs Repair)"
                                )
                            },
                            fontSize = 10.sp,
                            color = if (previewUsable == 0 && previewTotal > 0) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text(localizedText("Catatan / Keterangan", "Notes / Remarks")) }, modifier = Modifier.fillMaxWidth())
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
                        validationError = SimlabStrings.pick(lang, "Total stok harus angka >= 0.", "Total stock must be >= 0.")
                        return@Button
                    }
                    if (g + m + h + l != stock) {
                        validationError = SimlabStrings.pick(
                            lang,
                            "Jumlah rincian kondisi (${g + m + h + l}) harus sama dengan Total Stok ($stock).",
                            "Condition breakdown sum (${g + m + h + l}) must equal Total Stock ($stock)."
                        )
                        return@Button
                    }
                    val usable = (g + m).coerceAtMost(stock)
                    val avail = if (usable <= 0) 0 else usable
                    val summaryCond = AssetStockPolicy.resolveSummaryCondition(g, m, h, l)
                    val resolvedStatus = AssetStockPolicy.resolveOperationalStatus(
                        requestedStatus = AssetStatus.AVAILABLE.code,
                        totalStock = stock,
                        usableUnits = usable,
                        availableStock = avail,
                        loanedQuantity = 0
                    )
                    val fallbackNextCode = InventoryRepository.computeNextAssetCode(
                        labId,
                        existingAssets.filter { it.labId.equals(labId, ignoreCase = true) }.map { it.code },
                        prefix = cleanPrefix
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
                            name = name.ifBlank { SimlabStrings.pick(lang, "Aset Baru", "New Asset") },
                            brand = brand,
                            model = model,
                            totalStock = stock,
                            availableStock = avail,
                            goodCount = g,
                            minorDamageCount = m,
                            heavyDamageCount = h,
                            lostCount = l,
                            condition = summaryCond,
                            status = resolvedStatus,
                            notes = notes
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(SimlabStrings.save(lang))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}
