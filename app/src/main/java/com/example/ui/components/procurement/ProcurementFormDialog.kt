package com.example.ui.components.procurement

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.inventory.AssetCategory
import com.example.data.model.inventory.CategoryScope
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementItem
import com.example.data.model.procurement.ProcurementItemType
import com.example.data.model.procurement.ProcurementPriority
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.model.procurement.ProcurementStatus
import com.example.domain.procurement.ProcurementWorkflow
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.components.shared.PickerTriggerField

private data class EditableProcurementItemState(
    val name: String = "",
    val itemType: ProcurementItemType = ProcurementItemType.EQUIPMENT,
    val category: String = "",
    val quantityText: String = "1",
    val unit: String = "unit",
    val estPriceText: String = "",
    val specification: String = "",
    val storeLocation: String = "",
    val notes: String = ""
)

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProcurementFormDialog(
    existingRequest: ProcurementRequest? = null,
    scopedLabs: List<Lab>,
    categories: List<AssetCategory> = emptyList(),
    defaultLabId: String = "",
    isSubmitting: Boolean = false,
    onSave: (draft: ProcurementRequest, submitNow: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEditing = existingRequest != null && existingRequest.id.isNotBlank()
    val initialLab = remember(existingRequest, scopedLabs, defaultLabId) {
        when {
            existingRequest != null -> scopedLabs.firstOrNull {
                it.code.equals(existingRequest.labId, ignoreCase = true)
            } ?: Lab(
                id = existingRequest.labId,
                code = existingRequest.labId,
                name = existingRequest.labName.ifBlank { existingRequest.labId },
                majorId = existingRequest.majorId,
                majorCode = existingRequest.majorCode
            )
            defaultLabId.isNotBlank() && !defaultLabId.equals("ALL", true) ->
                scopedLabs.firstOrNull { it.code.equals(defaultLabId, true) } ?: scopedLabs.firstOrNull()
            else -> scopedLabs.firstOrNull()
        }
    }

    var selectedLab by remember(existingRequest?.id) { mutableStateOf(initialLab) }
    var showLabMenu by remember { mutableStateOf(false) }
    var title by remember(existingRequest?.id) { mutableStateOf(existingRequest?.title.orEmpty()) }
    var reason by remember(existingRequest?.id) { mutableStateOf(existingRequest?.reason.orEmpty()) }
    var priority by remember(existingRequest?.id) {
        mutableStateOf(existingRequest?.priorityEnum ?: ProcurementPriority.NORMAL)
    }
    var neededByIso by remember(existingRequest?.id) {
        mutableStateOf(
            existingRequest?.neededBy?.toDate()?.let {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(it)
            }.orEmpty()
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val itemRows = remember(existingRequest?.id) {
        val initial = existingRequest?.items.orEmpty().ifEmpty { listOf(ProcurementItem()) }
        mutableStateListOf<EditableProcurementItemState>().apply {
            initial.forEach { item ->
                add(
                    EditableProcurementItemState(
                        name = item.name,
                        itemType = item.itemTypeEnum,
                        category = item.category,
                        quantityText = item.quantity.coerceAtLeast(1).toString(),
                        unit = item.unit.ifBlank { "unit" },
                        estPriceText = if (item.estUnitPrice > 0L) item.estUnitPrice.toString() else "",
                        specification = item.specification,
                        storeLocation = item.storeLocation,
                        notes = item.notes
                    )
                )
            }
        }
    }

    val builtItems = itemRows.map { row ->
        ProcurementItem(
            name = row.name.trim(),
            itemType = row.itemType.code,
            category = row.category.trim(),
            quantity = row.quantityText.toIntOrNull() ?: 0,
            unit = row.unit.trim().ifBlank { "unit" },
            estUnitPrice = row.estPriceText.toLongOrNull() ?: 0L,
            specification = row.specification.trim(),
            storeLocation = row.storeLocation.trim(),
            notes = row.notes.trim()
        )
    }
    val liveEstimate = ProcurementWorkflow.totalEstimatedCost(builtItems)
    val isRevisionResubmit = existingRequest?.statusEnum == ProcurementStatus.REVISION_REQUESTED

    fun buildRequestPayload(): ProcurementRequest? {
        val lab = selectedLab
        if (lab == null || lab.code.isBlank()) {
            validationError = SimlabStrings.pick(lang, "Pilih Ruang Lab terlebih dahulu.", "Select a Lab Room first.")
            return null
        }
        val errCode = ProcurementWorkflow.validateRequestInput(
            labId = lab.code,
            title = title,
            reason = reason,
            items = builtItems
        )
        if (errCode != null) {
            validationError = when (errCode.substringBefore(':')) {
                "TITLE_INVALID" -> SimlabStrings.pick(lang, "Judul harus 3-120 karakter.", "Title must be 3-120 characters.")
                "REASON_TOO_LONG" -> SimlabStrings.pick(lang, "Alasan maksimal 1000 karakter.", "Reason must be <= 1000 chars.")
                "ITEMS_COUNT_INVALID" -> SimlabStrings.pick(lang, "Minimal 1 item dan maksimal 30 item.", "Must have 1 to 30 items.")
                "ITEM_NAME_INVALID" -> SimlabStrings.pick(lang, "Semua nama item wajib diisi.", "Every item name is required.")
                "ITEM_QTY_INVALID" -> SimlabStrings.pick(lang, "Jumlah setiap item harus 1 - 100.000.", "Item quantity must be 1 - 100,000.")
                "ITEM_UNIT_INVALID" -> SimlabStrings.pick(lang, "Satuan item wajib diisi.", "Item unit is required.")
                "ITEM_PRICE_INVALID" -> SimlabStrings.pick(lang, "Estimasi harga tidak boleh negatif.", "Estimated price cannot be negative.")
                else -> SimlabStrings.pick(lang, "Periksa kembali isian pengajuan.", "Please check request fields.")
            }
            return null
        }
        validationError = null
        val neededTs = neededByIso.takeIf { it.isNotBlank() }?.let { iso ->
            runCatching {
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }.parse(iso)
                date?.let { Timestamp(it) }
            }.getOrNull()
        }
        return (existingRequest ?: ProcurementRequest()).copy(
            labId = lab.code,
            labName = lab.name.ifBlank { lab.code },
            majorId = lab.effectiveMajorId(),
            majorCode = lab.effectiveMajorCode(),
            title = title.trim(),
            reason = reason.trim(),
            priority = priority.code,
            neededBy = neededTs,
            items = builtItems
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isSubmitting,
            dismissOnClickOutside = !isSubmitting
        ),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .testTag("dialog_procurement_form"),
        title = {
            Text(
                text = when {
                    isRevisionResubmit -> SimlabStrings.pick(lang, "Revisi Pengajuan", "Revise Request")
                    isEditing -> SimlabStrings.pick(lang, "Ubah Draft Pengajuan", "Edit Draft Request")
                    else -> SimlabStrings.pick(lang, "Buat Pengajuan Alat & Bahan", "Create Equipment & Supply Request")
                },
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (isEditing) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${SimlabStrings.labRoom(lang)}: ${selectedLab?.name ?: existingRequest?.labId.orEmpty()}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = SimlabStrings.pick(
                                    lang,
                                    "Ruang Lab dikunci setelah pengajuan dibuat.",
                                    "Lab Room is locked once the request is created."
                                ),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showLabMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_select_procurement_lab")
                        ) {
                            Text(
                                text = selectedLab?.let { "${it.name} (${it.code})" }
                                    ?: SimlabStrings.pick(lang, "Pilih Ruang Lab", "Select Lab Room"),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        DropdownMenu(
                            expanded = showLabMenu,
                            onDismissRequest = { showLabMenu = false }
                        ) {
                            scopedLabs.forEach { lab ->
                                DropdownMenuItem(
                                    text = { Text("${lab.name} (${lab.code}) • ${lab.effectiveMajorCode()}") },
                                    onClick = {
                                        showLabMenu = false
                                        selectedLab = lab
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { if (it.length <= ProcurementWorkflow.MAX_TITLE_LEN) title = it },
                    label = { Text(SimlabStrings.pick(lang, "Judul Pengajuan *", "Request Title *")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_procurement_title")
                )

                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= ProcurementWorkflow.MAX_REASON_LEN) reason = it },
                    label = { Text(SimlabStrings.pick(lang, "Alasan & Kebutuhan", "Justification / Reason")) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_procurement_reason")
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = SimlabStrings.pick(lang, "Prioritas", "Priority"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProcurementPriority.entries.forEach { p ->
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                label = { Text(p.labelFor(lang), fontSize = 11.5.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("chip_form_priority_${p.code.lowercase()}")
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PickerTriggerField(
                        label = SimlabStrings.pick(lang, "Dibutuhkan Tanggal (Opsional)", "Needed By (Optional)"),
                        valueText = neededByIso.ifBlank { SimlabStrings.pick(lang, "Belum ditentukan", "Not specified") },
                        icon = Icons.Default.CalendarMonth,
                        onClick = { showDatePicker = true },
                        modifier = Modifier.weight(1f)
                    )
                    if (neededByIso.isNotBlank()) {
                        IconButton(
                            onClick = { neededByIso = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = SimlabStrings.pick(lang, "Hapus tanggal", "Clear date")
                            )
                        }
                    }
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Daftar Item (${itemRows.size}/${ProcurementWorkflow.MAX_ITEMS})",
                            "Items (${itemRows.size}/${ProcurementWorkflow.MAX_ITEMS})"
                        ),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (itemRows.size < ProcurementWorkflow.MAX_ITEMS) {
                        TextButton(
                            onClick = { itemRows.add(EditableProcurementItemState()) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_add_procurement_item")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(SimlabStrings.pick(lang, "Tambah Item", "Add Item"))
                        }
                    }
                }

                itemRows.forEachIndexed { idx, row ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = SimlabStrings.pick(lang, "Item #${idx + 1}", "Item #${idx + 1}"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (itemRows.size > 1) {
                                IconButton(
                                    onClick = { itemRows.removeAt(idx) },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = SimlabStrings.delete(lang),
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ProcurementItemType.entries.forEach { t ->
                                FilterChip(
                                    selected = row.itemType == t,
                                    onClick = { itemRows[idx] = row.copy(itemType = t) },
                                    label = { Text(t.labelFor(lang), fontSize = 11.sp) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = row.name,
                            onValueChange = { if (it.length <= 120) itemRows[idx] = row.copy(name = it) },
                            label = { Text(SimlabStrings.pick(lang, "Nama Alat / Bahan *", "Item Name *")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = row.quantityText,
                                onValueChange = { v ->
                                    val digits = v.filter { it.isDigit() }.take(6)
                                    itemRows[idx] = row.copy(quantityText = digits)
                                },
                                label = { Text(SimlabStrings.pick(lang, "Jumlah *", "Qty *")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = row.unit,
                                onValueChange = { if (it.length <= 30) itemRows[idx] = row.copy(unit = it) },
                                label = { Text(SimlabStrings.pick(lang, "Satuan *", "Unit *")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        val procurementCategories = remember(categories, row.category) {
                            val base = categories
                                .filter { it.effectiveScope() == CategoryScope.PROCUREMENT }
                                .ifEmpty { com.example.data.repository.inventory.CategoryRepository.DEFAULT_PROCUREMENT_CATEGORIES }
                            val existingCat = row.category.trim()
                            if (existingCat.isNotBlank() && base.none { it.name.equals(existingCat, ignoreCase = true) }) {
                                base + AssetCategory(
                                    id = "legacy_proc_${existingCat.lowercase()}",
                                    name = existingCat.uppercase(),
                                    scope = CategoryScope.PROCUREMENT.code
                                )
                            } else {
                                base
                            }
                        }
                        var catMenuExpanded by remember(idx) { mutableStateOf(false) }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExposedDropdownMenuBox(
                                expanded = catMenuExpanded,
                                onExpandedChange = { catMenuExpanded = !catMenuExpanded },
                                modifier = Modifier.weight(1f)
                            ) {
                                OutlinedTextField(
                                    value = row.category,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(SimlabStrings.pick(lang, "Kategori", "Category")) },
                                    placeholder = {
                                        Text(
                                            procurementCategories.firstOrNull()?.name ?: "PERANGKAT JARINGAN",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catMenuExpanded) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                )
                                ExposedDropdownMenu(
                                    expanded = catMenuExpanded,
                                    onDismissRequest = { catMenuExpanded = false }
                                ) {
                                    procurementCategories.forEach { catOpt ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(catOpt.name, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                            },
                                            onClick = {
                                                catMenuExpanded = false
                                                itemRows[idx] = row.copy(category = catOpt.name)
                                            }
                                        )
                                    }
                                }
                            }
                            OutlinedTextField(
                                value = row.estPriceText,
                                onValueChange = { v ->
                                    val digits = v.filter { it.isDigit() }.take(12)
                                    itemRows[idx] = row.copy(estPriceText = digits)
                                },
                                label = { Text(SimlabStrings.pick(lang, "Harga Satuan (Rp)", "Est. Price (IDR)")) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        OutlinedTextField(
                            value = row.specification,
                            onValueChange = { if (it.length <= 300) itemRows[idx] = row.copy(specification = it) },
                            label = { Text(SimlabStrings.pick(lang, "Spesifikasi", "Specification")) },
                            placeholder = {
                                Text(
                                    SimlabStrings.pick(lang, "Contoh: RAM 16GB DDR4, MikroTik RB750Gr3", "e.g., RAM 16GB DDR4, MikroTik RB750Gr3"),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_procurement_item_spec_$idx")
                        )

                        OutlinedTextField(
                            value = row.storeLocation,
                            onValueChange = { if (it.length <= 500) itemRows[idx] = row.copy(storeLocation = it) },
                            label = {
                                Text(
                                    SimlabStrings.pick(
                                        lang,
                                        "Link Toko Online / Alamat Toko Offline",
                                        "Online Store Link / Offline Store Address"
                                    )
                                )
                            },
                            placeholder = {
                                Text(
                                    SimlabStrings.pick(
                                        lang,
                                        "https://tokopedia.com/... atau Nama & Alamat Toko",
                                        "https://... or Store Name & Address"
                                    ),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_procurement_item_store_$idx")
                        )

                        OutlinedTextField(
                            value = row.notes,
                            onValueChange = { if (it.length <= 300) itemRows[idx] = row.copy(notes = it) },
                            label = { Text(SimlabStrings.pick(lang, "Catatan", "Notes")) },
                            placeholder = {
                                Text(
                                    SimlabStrings.pick(
                                        lang,
                                        "Opsional: garansi, warna, merek alternatif, dll.",
                                        "Optional: warranty, color, alternative brand, etc."
                                    ),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            maxLines = 2,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_procurement_item_notes_$idx")
                        )
                    }
                }

                if (liveEstimate > 0L) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = SimlabStrings.pick(lang, "Total Estimasi Biaya", "Total Estimated Cost"),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = formatRupiah(liveEstimate),
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!isRevisionResubmit) {
                    OutlinedButton(
                        enabled = !isSubmitting,
                        onClick = { buildRequestPayload()?.let { onSave(it, false) } },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_save_procurement_draft")
                    ) {
                        Text(SimlabStrings.pick(lang, "Simpan Draft", "Save Draft"))
                    }
                }
                Button(
                    enabled = !isSubmitting,
                    onClick = { buildRequestPayload()?.let { onSave(it, true) } },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_submit_procurement")
                ) {
                    if (isSubmitting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            text = if (isRevisionResubmit) {
                                SimlabStrings.pick(lang, "Ajukan Ulang", "Resubmit")
                            } else {
                                SimlabStrings.pick(lang, "Ajukan", "Submit")
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSubmitting,
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )

    if (showDatePicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = neededByIso.ifBlank {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            },
            onDismiss = { showDatePicker = false },
            onDateSelected = { iso, _, _, _ ->
                neededByIso = iso
                showDatePicker = false
            }
        )
    }
}
