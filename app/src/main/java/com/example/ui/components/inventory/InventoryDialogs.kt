package com.example.ui.components.inventory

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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.testTag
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
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.AssetStatus
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.repository.inventory.InventoryRepository
import com.example.data.repository.inventory.WorkstationRepository
import com.example.domain.inventory.AssetStockPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ConditionFilterChip

@Composable
fun EditAssetDialog(
    asset: Asset,
    labs: List<Lab>,
    categories: List<AssetCategory>,
    inventoryRepository: InventoryRepository,
    activeLoans: List<EquipmentLoan> = emptyList(),
    assetCodePrefix: String = "AST",
    existingWorkstationCount: Int = 0,
    existingUnitPrefix: String = "",
    onDismiss: () -> Unit,
    onSave: (Asset) -> Unit = {},
    onSaveWithUnitSync: ((Asset, Boolean, String) -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val loanedQty = remember(asset.id, asset.name, asset.labId, activeLoans) {
        asset.activeLoanedQuantity(activeLoans)
    }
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
    var syncUnitsWithStock by remember { mutableStateOf(true) }
    var customUnitPrefix by remember { mutableStateOf(existingUnitPrefix) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val suggestedUnitPrefix = remember(name, categoryName) {
        WorkstationRepository.suggestUnitPrefix(name, categoryName)
    }
    val effectiveUnitPrefix = remember(customUnitPrefix, suggestedUnitPrefix) {
        if (customUnitPrefix.isNotBlank()) {
            WorkstationRepository.sanitizeUnitPrefix(customUnitPrefix)
        } else {
            suggestedUnitPrefix
        }
    }

    fun clampAvailableToUsable(g: Int, m: Int) {
        val maxUsable = ((g + m) - loanedQty).coerceAtLeast(0)
        val curAvail = availableStockStr.toIntOrNull() ?: 0
        if (curAvail > maxUsable) {
            availableStockStr = maxUsable.toString()
        }
    }

    fun syncTotalFromBreakdown(g: String, m: String, h: String, l: String) {
        val gInt = g.toIntOrNull() ?: 0
        val mInt = m.toIntOrNull() ?: 0
        val hInt = h.toIntOrNull() ?: 0
        val lInt = l.toIntOrNull() ?: 0
        val sum = gInt + mInt + hInt + lInt
        totalStockStr = sum.toString()
        clampAvailableToUsable(gInt, mInt)
        if ((gInt + mInt) == 0 && sum > 0) {
            status = AssetStatus.DISPOSED.code
            availableStockStr = "0"
        } else if (status == AssetStatus.DISPOSED.code && (gInt + mInt) > 0) {
            status = AssetStatus.AVAILABLE.code
        }
        validationError = null
    }

    val previewGood = goodCountStr.toIntOrNull() ?: 0
    val previewMinor = minorCountStr.toIntOrNull() ?: 0
    val previewHeavy = heavyCountStr.toIntOrNull() ?: 0
    val previewLost = lostCountStr.toIntOrNull() ?: 0
    val previewTotal = totalStockStr.toIntOrNull() ?: 0
    val previewUsable = (previewGood + previewMinor).coerceAtMost(previewTotal.coerceAtLeast(0))
    val previewMaxAvail = (previewUsable - loanedQty).coerceAtLeast(0)
    val previewNonActive = previewHeavy + previewLost

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Edit, contentDescription = null, tint = TealLight)
                Text(localizedText("Edit Data Aset", "Edit Asset Data"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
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
                        text = localizedText(
                            "Perbarui kondisi fisik, status perawatan, atau stok apabila ada unit rusak/hilang.",
                            "Update physical condition, maintenance status, or stock counts when units are damaged or lost."
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(localizedText("Kode Aset", "Asset Code")) },
                    trailingIcon = {
                        IconButton(onClick = {
                            coroutineScope.launch { code = inventoryRepository.getNextAssetCode(selectedLabId, prefix = assetCodePrefix) }
                        }) {
                            Icon(Icons.Default.Autorenew, contentDescription = localizedText("Buat Kode Aset Otomatis", "Auto-generate Asset Code"), tint = TealLight)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(localizedText("Nama Aset", "Asset Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(localizedText("Lokasi Ruang Lab:", "Lab Room Location:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        label = { Text(localizedText("Merk", "Brand")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = model,
                        onValueChange = { model = it },
                        label = { Text(localizedText("Model / Tipe", "Model / Type")) },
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

                Text(localizedText("Kondisi Fisik Aset:", "Physical Condition:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetCondition.entries.forEach { cond ->
                        ConditionFilterChip(
                            label = cond.labelFor(lang),
                            isSelected = condition == cond.code,
                            onClick = { condition = cond.code }
                        )
                    }
                }

                Text(localizedText("Status Operasional:", "Operational Status:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssetStatus.entries.forEach { st ->
                        ConditionFilterChip(
                            label = st.labelFor(lang),
                            isSelected = status == st.code,
                            onClick = {
                                status = st.code
                                if (st == AssetStatus.DISPOSED) {
                                    availableStockStr = "0"
                                } else if (st == AssetStatus.UNDER_REPAIR && (availableStockStr.toIntOrNull() ?: 0) > 0) {
                                    val cur = availableStockStr.toIntOrNull() ?: 1
                                    availableStockStr = (cur - 1).coerceAtLeast(0).toString()
                                }
                            }
                        )
                    }
                }

                if (status != AssetStatus.UNDER_REPAIR.code && previewUsable > 0) {
                    OutlinedButton(
                        onClick = {
                            status = AssetStatus.UNDER_REPAIR.code
                            availableStockStr = "0"
                            if (notes.isBlank()) notes = SimlabStrings.pick(lang, "Sedang dalam perawatan / perbaikan.", "Currently under maintenance / repair.")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFF59E0B))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            localizedText("Set ke Mode Perawatan (Tersedia = 0)", "Set to Maintenance Mode (Available = 0)"),
                            fontSize = 11.sp,
                            color = Color(0xFFF59E0B)
                        )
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
                                val mInt = minorCountStr.toIntOrNull() ?: 0
                                val hInt = heavyCountStr.toIntOrNull() ?: 0
                                val lInt = lostCountStr.toIntOrNull() ?: 0
                                val damagedSum = mInt + hInt + lInt
                                if (newTot >= damagedSum) {
                                    val newGood = newTot - damagedSum
                                    goodCountStr = newGood.toString()
                                    clampAvailableToUsable(newGood, mInt)
                                }
                            }
                            validationError = null
                        },
                        label = { Text(localizedText("Total Stok", "Total Stock")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = availableStockStr,
                        onValueChange = {
                            availableStockStr = it.filter { ch -> ch.isDigit() }
                            validationError = null
                        },
                        enabled = previewMaxAvail > 0 && status != AssetStatus.DISPOSED.code,
                        label = { Text(localizedText("Tersedia (Maks $previewMaxAvail)", "Available (Max $previewMaxAvail)")) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(localizedText("Rincian Kondisi Unit (Harus = Total Stok):", "Unit Condition Breakdown (Must equal Total Stock):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = goodCountStr,
                        onValueChange = {
                            val clean = it.filter { ch -> ch.isDigit() }
                            goodCountStr = clean
                            syncTotalFromBreakdown(clean, minorCountStr, heavyCountStr, lostCountStr)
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
                            syncTotalFromBreakdown(goodCountStr, clean, heavyCountStr, lostCountStr)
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
                            syncTotalFromBreakdown(goodCountStr, minorCountStr, clean, lostCountStr)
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
                            syncTotalFromBreakdown(goodCountStr, minorCountStr, heavyCountStr, clean)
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
                    Text(
                        text = localizedText(
                            "Siap Pakai: $previewUsable unit • Dipinjam: $loanedQty unit • Nonaktif/Hilang: $previewNonActive unit • Maks Tersedia: $previewMaxAvail unit",
                            "Usable: $previewUsable units • Borrowed: $loanedQty units • Inactive/Lost: $previewNonActive units • Max Available: $previewMaxAvail units"
                        ),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (previewUsable == 0 && previewTotal > 0) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurface
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(localizedText("Catatan Kendala / Riwayat Perawatan", "Issue / Maintenance Notes")) },
                    placeholder = { Text(localizedText("Contoh: Komponen bermasalah, dalam perbaikan teknisi...", "e.g. Hardware fault, technician servicing...")) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = localizedText("Sinkronkan Unit ke Stok", "Sync Units to Stock"),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = localizedText(
                                    "Terdaftar: $existingWorkstationCount unit • Target: ${previewTotal.coerceAtLeast(0)} unit",
                                    "Registered: $existingWorkstationCount units • Target: ${previewTotal.coerceAtLeast(0)} units"
                                ),
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = syncUnitsWithStock,
                            onCheckedChange = { syncUnitsWithStock = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = TealDark),
                            modifier = Modifier.testTag("switch_sync_units_stock")
                        )
                    }
                    if (syncUnitsWithStock) {
                        OutlinedTextField(
                            value = customUnitPrefix,
                            onValueChange = { customUnitPrefix = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) },
                            label = { Text(localizedText("Prefix Unit (Otomatis: $suggestedUnitPrefix)", "Unit Prefix (Auto: $suggestedUnitPrefix)")) },
                            placeholder = { Text(suggestedUnitPrefix) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_edit_unit_prefix")
                        )
                        val delta = previewTotal.coerceAtLeast(0) - existingWorkstationCount
                        val syncHint = when {
                            delta > 0 -> localizedText("Akan menambah $delta unit ($effectiveUnitPrefix).", "Will add $delta units ($effectiveUnitPrefix).")
                            delta < 0 -> localizedText("Akan mengurangi ${-delta} unit akhir yang bebas.", "Will remove ${-delta} unassigned trailing units.")
                            else -> localizedText("Jumlah unit sudah sesuai stok.", "Unit count already matches stock.")
                        }
                        Text(text = syncHint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
                    }
                }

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
                    val usable = (g + m).coerceAtLeast(0)
                    val maxAvail = (usable - loanedQty).coerceAtLeast(0)

                    when {
                        tot == null || tot < 0 -> {
                            validationError = SimlabStrings.pick(lang, "Total stok harus berupa angka >= 0.", "Total stock must be a number >= 0.")
                            return@Button
                        }
                        g < 0 || m < 0 || h < 0 || l < 0 -> {
                            validationError = SimlabStrings.pick(lang, "Jumlah tiap kondisi tidak boleh negatif.", "Condition counts cannot be negative.")
                            return@Button
                        }
                        g + m + h + l != tot -> {
                            validationError = SimlabStrings.pick(
                                lang,
                                "Jumlah rincian kondisi (${g + m + h + l}) harus sama dengan Total Stok ($tot).",
                                "Condition breakdown sum (${g + m + h + l}) must equal Total Stock ($tot)."
                            )
                            return@Button
                        }
                        usable < loanedQty -> {
                            validationError = SimlabStrings.pick(
                                lang,
                                "Unit siap pakai ($usable) tidak boleh lebih kecil dari unit sedang dipinjam ($loanedQty).",
                                "Usable units ($usable) cannot be less than currently borrowed units ($loanedQty)."
                            )
                            return@Button
                        }
                        avail == null || avail < 0 || avail > maxAvail -> {
                            validationError = SimlabStrings.pick(
                                lang,
                                "Stok tersedia maks $maxAvail unit ($tot total - $h rusak berat - $l hilang" +
                                    if (loanedQty > 0) " - $loanedQty dipinjam)." else ").",
                                "Available stock max $maxAvail units ($tot total - $h heavy damage - $l lost" +
                                    if (loanedQty > 0) " - $loanedQty borrowed)." else ")."
                            )
                            return@Button
                        }
                    }

                    val effectiveAvail = if (usable <= 0 || status == AssetStatus.DISPOSED.code) 0 else avail
                    val resolvedCond = AssetStockPolicy.resolveSummaryCondition(g, m, h, l, condition)
                    val resolvedStatus = AssetStockPolicy.resolveOperationalStatus(
                        requestedStatus = status,
                        totalStock = tot,
                        usableUnits = usable,
                        availableStock = effectiveAvail,
                        loanedQuantity = loanedQty
                    )
                    val matchedLab = labs.firstOrNull { it.code.equals(selectedLabId, ignoreCase = true) }
                    val updatedAsset = asset.copy(
                        code = code.ifBlank { asset.code },
                        name = name.ifBlank { asset.name },
                        labId = selectedLabId,
                        majorId = matchedLab?.effectiveMajorId() ?: asset.majorId,
                        majorCode = matchedLab?.effectiveMajorCode() ?: asset.majorCode,
                        categoryId = categoryId,
                        categoryName = categoryName,
                        brand = brand,
                        model = model,
                        condition = resolvedCond,
                        status = resolvedStatus,
                        totalStock = tot,
                        availableStock = effectiveAvail,
                        goodCount = g,
                        minorDamageCount = m,
                        heavyDamageCount = h,
                        lostCount = l,
                        notes = notes
                    )
                    if (onSaveWithUnitSync != null) {
                        onSaveWithUnitSync(updatedAsset, syncUnitsWithStock, effectiveUnitPrefix)
                    } else {
                        onSave(updatedAsset)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(localizedText("Simpan Perubahan", "Save Changes"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
