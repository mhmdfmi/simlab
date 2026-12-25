package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.MaintenanceInterval
import com.example.data.model.inventory.MaintenanceScope
import com.example.data.model.inventory.MaintenanceStatus
import com.example.data.model.inventory.MaintenanceTask
import com.example.data.model.inventory.MaintenanceType
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.inventory.MaintenanceCompletionAssetSync
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.example.ui.theme.scopeSummaryFor
import com.example.ui.theme.shortLabelFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.CalendarDateTimeRow
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateOrEditMaintenanceDialog(
    labs: List<Lab>,
    assets: List<Asset>,
    workstations: List<WorkstationUnit> = emptyList(),
    defaultLabId: String,
    userProfile: UserProfile?,
    initialAsset: Asset? = null,
    editingTask: MaintenanceTask? = null,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (MaintenanceTask) -> Unit
) {
    val lang = LocalAppLanguage.current
    val labCodes = remember(labs) { labs.map { it.code }.distinct() }
    var selectedLabCode by remember(editingTask, initialAsset, defaultLabId, labCodes) {
        val preferred = editingTask?.labId?.takeIf { it in labCodes }
            ?: initialAsset?.labId?.takeIf { it in labCodes }
            ?: defaultLabId.takeIf { it.isNotBlank() && it in labCodes }
            ?: labCodes.firstOrNull().orEmpty()
        mutableStateOf(preferred)
    }
    var selectedScope by remember(editingTask, initialAsset) {
        val initScope = when {
            editingTask != null -> editingTask.scope
            initialAsset != null && initialAsset.totalStock > 1 -> MaintenanceScope.SPECIFIC_UNITS
            initialAsset != null -> MaintenanceScope.ALL_UNITS
            else -> MaintenanceScope.SPECIFIC_UNITS
        }
        mutableStateOf(initScope)
    }

    val labAssets = remember(assets, selectedLabCode) {
        assets.filter { it.labId.equals(selectedLabCode, ignoreCase = true) }
    }
    var selectedAsset by remember(editingTask, initialAsset, labAssets) {
        val targetId = editingTask?.assetId?.takeIf { it.isNotBlank() } ?: initialAsset?.id
        val found = targetId?.let { id -> labAssets.firstOrNull { it.id == id } }
        mutableStateOf(found ?: labAssets.firstOrNull())
    }
    var selectedUnitLabels by remember(editingTask) {
        mutableStateOf(editingTask?.targetUnitLabels ?: emptyList())
    }
    var customUnitInput by remember { mutableStateOf("") }
    var unitSearchQuery by remember { mutableStateOf("") }
    var selectedType by remember(editingTask) {
        mutableStateOf(editingTask?.typeEnum ?: MaintenanceType.PREVENTIVE)
    }
    var selectedInterval by remember(editingTask) {
        mutableStateOf(editingTask?.intervalEnum ?: MaintenanceInterval.MONTHLY)
    }
    var title by remember(editingTask, initialAsset, lang) {
        val initTitle = editingTask?.title
            ?: initialAsset?.let { SimlabStrings.pick(lang, "Perawatan ${it.name}", "Maintenance ${it.name}") }
            ?: ""
        mutableStateOf(initTitle)
    }
    var scheduledAtMs by remember(editingTask) {
        mutableLongStateOf(
            editingTask?.scheduledAtMs?.takeIf { it > 0L }
                ?: (System.currentTimeMillis() + TimeUnit.DAYS.toMillis(1))
        )
    }
    var notes by remember(editingTask) { mutableStateOf(editingTask?.technicianNotes.orEmpty()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val registeredUnitsForAsset = remember(selectedAsset?.id, workstations) {
        val targetId = selectedAsset?.id.orEmpty()
        if (targetId.isBlank()) emptyList()
        else workstations
            .filter { it.assetId == targetId }
            .map { it.unitLabel }
            .distinct()
            .sortedWith(com.example.data.repository.inventory.WorkstationRepository.naturalUnitComparator())
    }

    val quickUnitSuggestions = remember(selectedAsset, registeredUnitsForAsset) {
        if (registeredUnitsForAsset.isNotEmpty()) {
            registeredUnitsForAsset
        } else {
            val stockCount = (selectedAsset?.totalStock ?: 0)
            val maxCount = if (stockCount > 0) stockCount.coerceAtMost(40) else 8
            val prefix = com.example.data.repository.inventory.WorkstationRepository.suggestUnitPrefix(
                selectedAsset?.name.orEmpty(),
                selectedAsset?.categoryName.orEmpty()
            )
            (1..maxCount).map { num ->
                com.example.data.repository.inventory.WorkstationRepository.formatUnitLabel(prefix, num)
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Build, contentDescription = null, tint = TealDark)
                Text(
                    text = if (editingTask != null) {
                        localizedText("Edit Jadwal Perawatan", "Edit Maintenance Schedule")
                    } else {
                        localizedText("Jadwalkan Perawatan", "Schedule Maintenance")
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${SimlabStrings.labRoom(lang)} *", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    labs.forEach { lab ->
                        ConditionFilterChip(
                            label = lab.code,
                            isSelected = selectedLabCode == lab.code,
                            onClick = {
                                selectedLabCode = lab.code
                                selectedAsset = assets.firstOrNull { it.labId.equals(lab.code, ignoreCase = true) }
                                validationError = null
                            }
                        )
                    }
                }

                Text(localizedText("Cakupan Target *", "Target Scope *"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MaintenanceScope.entries.forEach { scopeOpt ->
                        ConditionFilterChip(
                            label = scopeOpt.labelFor(lang),
                            isSelected = selectedScope == scopeOpt,
                            onClick = { selectedScope = scopeOpt; validationError = null },
                            modifier = Modifier.testTag("chip_maint_scope_${scopeOpt.code}")
                        )
                    }
                }

                if (selectedScope != MaintenanceScope.LAB_WIDE) {
                    Text(localizedText("Pilih Aset Target *", "Select Target Asset *"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (labAssets.isEmpty()) {
                        Text(
                            text = localizedText(
                                "Belum ada aset di ${SimlabStrings.labRoom(lang)} $selectedLabCode. Pilih cakupan Seluruh Ruang Lab atau tambah aset dahulu.",
                                "No assets in ${SimlabStrings.labRoom(lang)} $selectedLabCode. Choose Entire Lab Room or add an asset first."
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            labAssets.forEach { asset ->
                                ConditionFilterChip(
                                    label = "${asset.name} (${SimlabStrings.unitCount(asset.totalStock, lang)})",
                                    isSelected = selectedAsset?.id == asset.id,
                                    onClick = {
                                        selectedAsset = asset
                                        if (title.isBlank()) title = SimlabStrings.pick(lang, "Perawatan ${asset.name}", "Maintenance ${asset.name}")
                                        validationError = null
                                    }
                                )
                            }
                        }
                    }
                }

                if (selectedScope == MaintenanceScope.SPECIFIC_UNITS) {
                    Text(
                        text = localizedText(
                            "Unit / Nomor PC Target * (${selectedUnitLabels.size} dipilih)",
                            "Target Unit / PC * (${selectedUnitLabels.size} selected)"
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (registeredUnitsForAsset.isNotEmpty()) {
                        Text(
                            text = localizedText(
                                "${registeredUnitsForAsset.size} unit terdaftar siap dipilih.",
                                "${registeredUnitsForAsset.size} registered units ready."
                            ),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (quickUnitSuggestions.size > 12) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = unitSearchQuery,
                                onValueChange = { unitSearchQuery = it },
                                label = { Text(localizedText("Cari Nomor Unit", "Filter Unit")) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("input_maint_unit_search")
                            )
                            TextButton(
                                onClick = {
                                    selectedUnitLabels = if (selectedUnitLabels.size == quickUnitSuggestions.size) {
                                        emptyList()
                                    } else {
                                        quickUnitSuggestions
                                    }
                                    validationError = null
                                }
                            ) {
                                Text(
                                    if (selectedUnitLabels.size == quickUnitSuggestions.size) {
                                        localizedText("Reset", "Clear")
                                    } else {
                                        localizedText("Semua", "All")
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                    val visibleUnits = remember(quickUnitSuggestions, unitSearchQuery) {
                        val q = unitSearchQuery.trim()
                        if (q.isBlank()) quickUnitSuggestions
                        else quickUnitSuggestions.filter { it.contains(q, ignoreCase = true) }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        visibleUnits.forEach { unitTag ->
                            val selected = unitTag in selectedUnitLabels
                            ConditionFilterChip(
                                label = unitTag,
                                isSelected = selected,
                                onClick = {
                                    selectedUnitLabels = if (selected) {
                                        selectedUnitLabels - unitTag
                                    } else {
                                        (selectedUnitLabels + unitTag).distinct()
                                    }
                                    validationError = null
                                },
                                modifier = Modifier.testTag("chip_unit_$unitTag")
                            )
                        }
                        selectedUnitLabels.filter { it !in quickUnitSuggestions }.forEach { customTag ->
                            ConditionFilterChip(
                                label = "$customTag ×",
                                isSelected = true,
                                onClick = { selectedUnitLabels = selectedUnitLabels - customTag }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customUnitInput,
                            onValueChange = { customUnitInput = it },
                            label = { Text(localizedText("Label Unit Lain (mis. PC-18)", "Other Unit Label (e.g. PC-18)")) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("input_maint_custom_unit")
                        )
                        OutlinedButton(
                            onClick = {
                                val trimmed = customUnitInput.trim()
                                if (trimmed.isNotBlank()) {
                                    selectedUnitLabels = (selectedUnitLabels + trimmed).distinct()
                                    customUnitInput = ""
                                    validationError = null
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_add_maint_unit")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = localizedText("Tambah Unit", "Add Unit"), modifier = Modifier.size(16.dp))
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text(localizedText("Judul Pekerjaan Perawatan *", "Maintenance Task Title *")) },
                    placeholder = { Text(localizedText("mis. Pembersihan Debu & Ganti Pasta CPU", "e.g. Dust Cleaning & CPU Thermal Paste")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_maint_title")
                )

                Text(localizedText("Jenis Perawatan:", "Maintenance Type:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MaintenanceType.entries.forEach { typeOpt ->
                        ConditionFilterChip(
                            label = typeOpt.labelFor(lang),
                            isSelected = selectedType == typeOpt,
                            onClick = { selectedType = typeOpt }
                        )
                    }
                }

                CalendarDateTimeRow(
                    sectionLabel = localizedText("Jadwal Pelaksanaan", "Scheduled Date & Time"),
                    timeInMillis = scheduledAtMs,
                    onTimeChanged = { scheduledAtMs = it }
                )

                Text(localizedText("Siklus Pengulangan:", "Recurrence Interval:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    MaintenanceInterval.entries.forEach { intOpt ->
                        ConditionFilterChip(
                            label = intOpt.labelFor(lang),
                            isSelected = selectedInterval == intOpt,
                            onClick = { selectedInterval = intOpt }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(localizedText("Catatan / Checklist Teknisi (Opsional)", "Technician Notes / Checklist (Optional)")) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val cleanTitle = title.trim()
                    if (cleanTitle.isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Judul pekerjaan perawatan wajib diisi.", "Maintenance task title is required.")
                        return@Button
                    }
                    if (selectedLabCode.isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Ruang Lab wajib dipilih.", "Lab Room is required.")
                        return@Button
                    }
                    if (selectedScope != MaintenanceScope.LAB_WIDE && selectedAsset == null) {
                        validationError = SimlabStrings.pick(lang, "Pilih aset target perawatan terlebih dahulu.", "Select a target asset first.")
                        return@Button
                    }
                    if (selectedScope == MaintenanceScope.SPECIFIC_UNITS && selectedUnitLabels.isEmpty()) {
                        validationError = SimlabStrings.pick(lang, "Pilih minimal 1 nomor unit / PC target.", "Select at least 1 target unit / PC.")
                        return@Button
                    }
                    val labName = labs.firstOrNull { it.code == selectedLabCode }?.name ?: selectedLabCode
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(selectedLabCode, labs, userProfile)
                    val task = (editingTask ?: MaintenanceTask()).copy(
                        labId = selectedLabCode,
                        labName = labName,
                        majorId = scopeMeta.majorId,
                        majorCode = scopeMeta.majorCode,
                        assetId = if (selectedScope == MaintenanceScope.LAB_WIDE) "" else selectedAsset?.id.orEmpty(),
                        assetCode = if (selectedScope == MaintenanceScope.LAB_WIDE) "" else selectedAsset?.code.orEmpty(),
                        assetName = if (selectedScope == MaintenanceScope.LAB_WIDE) "" else selectedAsset?.name.orEmpty(),
                        scopeType = selectedScope.code,
                        targetUnitLabels = if (selectedScope == MaintenanceScope.SPECIFIC_UNITS) selectedUnitLabels else emptyList(),
                        title = cleanTitle,
                        taskType = selectedType.code,
                        intervalDays = selectedInterval.days,
                        recurring = selectedInterval.days > 0,
                        scheduledAtMs = scheduledAtMs,
                        technicianNotes = notes.trim(),
                        createdBy = editingTask?.createdBy?.ifBlank { userProfile?.id.orEmpty() } ?: userProfile?.id.orEmpty(),
                        createdByName = editingTask?.createdByName?.ifBlank { userProfile?.name ?: "Teknisi" } ?: (userProfile?.name ?: "Teknisi")
                    )
                    onSubmit(task)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_submit_maintenance")
            ) {
                Text(
                    if (isSubmitting) SimlabStrings.saving(lang)
                    else if (editingTask != null) localizedText("Simpan Perubahan", "Save Changes")
                    else localizedText("Buat Jadwal", "Create Schedule")
                )
            }
        },
        dismissButton = {
            TextButton(enabled = !isSubmitting, onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}

@Composable
fun CompleteMaintenanceDialog(
    task: MaintenanceTask,
    linkedAsset: Asset?,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (notes: String, scheduleNextCycle: Boolean, assetSync: MaintenanceCompletionAssetSync?) -> Unit
) {
    val lang = LocalAppLanguage.current
    var technicianNotes by remember(task) { mutableStateOf(task.technicianNotes) }
    var scheduleNextCycle by remember(task) { mutableStateOf(task.recurring && task.intervalDays > 0) }
    var syncToAsset by remember(linkedAsset) { mutableStateOf(false) }

    var goodStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveGoodCount() ?: 0).toString()) }
    var minorStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveMinorDamageCount() ?: 0).toString()) }
    var heavyStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveHeavyDamageCount() ?: 0).toString()) }
    var lostStr by remember(linkedAsset) { mutableStateOf((linkedAsset?.effectiveLostCount() ?: 0).toString()) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF059669))
                Text(localizedText("Selesaikan Perawatan", "Complete Maintenance"), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(task.title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                Text("${task.labName.ifBlank { task.labId }} • ${task.scopeSummaryFor(lang)}", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.primary)

                OutlinedTextField(
                    value = technicianNotes,
                    onValueChange = { technicianNotes = it },
                    label = { Text(localizedText("Laporan / Tindakan Teknisi", "Technician Report / Actions")) },
                    placeholder = { Text(localizedText("mis. Pasta diganti, kipas normal, PC-04 perlu PSU", "e.g. Thermal paste replaced, fan normal, PC-04 needs PSU")) },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("input_complete_maint_notes")
                )

                if (task.recurring && task.intervalDays > 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                localizedText("Buat Siklus Berikutnya (+${task.intervalDays} Hari)", "Schedule Next Cycle (+${task.intervalDays} Days)"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                localizedText("Otomatis menjadwalkan perawatan periode berikutnya.", "Automatically schedules the next maintenance cycle."),
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = scheduleNextCycle, onCheckedChange = { scheduleNextCycle = it })
                    }
                }

                if (linkedAsset != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                localizedText("Sinkronkan Kondisi ke Inventaris Aset", "Sync Condition to Asset Inventory"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                localizedText(
                                    "Perbarui jumlah Baik / Rusak Ringan / Rusak Berat / Hilang pada '${linkedAsset.name}'.",
                                    "Update Good / Minor / Heavy Damage / Lost counts on '${linkedAsset.name}'."
                                ),
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = syncToAsset,
                            onCheckedChange = { syncToAsset = it; validationError = null },
                            modifier = Modifier.testTag("switch_complete_maint_sync_asset")
                        )
                    }

                    if (syncToAsset) {
                        val g = goodStr.toIntOrNull() ?: 0
                        val m = minorStr.toIntOrNull() ?: 0
                        val h = heavyStr.toIntOrNull() ?: 0
                        val l = lostStr.toIntOrNull() ?: 0
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = goodStr, onValueChange = { goodStr = it.filter(Char::isDigit) }, label = { Text(AssetCondition.GOOD.labelFor(lang)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = minorStr, onValueChange = { minorStr = it.filter(Char::isDigit) }, label = { Text(localizedText("R.Ringan", "Minor")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedTextField(value = heavyStr, onValueChange = { heavyStr = it.filter(Char::isDigit) }, label = { Text(localizedText("R.Berat", "Heavy")) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = lostStr, onValueChange = { lostStr = it.filter(Char::isDigit) }, label = { Text(AssetCondition.LOST.labelFor(lang)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                        }
                        Text(
                            text = localizedText(
                                "Total: ${g + m + h + l} • Siap Pakai: ${g + m} • Nonaktif/Hilang: ${h + l}",
                                "Total: ${g + m + h + l} • Usable: ${g + m} • Inactive/Lost: ${h + l}"
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                if (validationError != null) {
                    Text(validationError!!, color = MaterialTheme.colorScheme.error, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val sync = if (syncToAsset && linkedAsset != null) {
                        val g = goodStr.toIntOrNull()
                        val m = minorStr.toIntOrNull()
                        val h = heavyStr.toIntOrNull()
                        val l = lostStr.toIntOrNull()
                        if (g == null || m == null || h == null || l == null) {
                            validationError = SimlabStrings.pick(lang, "Angka rincian unit tidak valid.", "Invalid unit breakdown numbers.")
                            return@Button
                        }
                        MaintenanceCompletionAssetSync(
                            goodCount = g,
                            minorDamageCount = m,
                            heavyDamageCount = h,
                            lostCount = l
                        )
                    } else null
                    onConfirm(technicianNotes.trim(), scheduleNextCycle, sync)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                modifier = Modifier.testTag("btn_confirm_complete_maint")
            ) {
                Text(if (isSubmitting) localizedText("Memproses...", "Processing...") else localizedText("Tandai Selesai", "Mark Completed"))
            }
        },
        dismissButton = {
            TextButton(enabled = !isSubmitting, onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaintenanceTaskCard(
    task: MaintenanceTask,
    canOperate: Boolean,
    canDelete: Boolean,
    onComplete: (MaintenanceTask) -> Unit,
    onEdit: (MaintenanceTask) -> Unit,
    onDelete: (MaintenanceTask) -> Unit
) {
    val lang = LocalAppLanguage.current
    val effStatus = remember(task) { task.effectiveStatus() }
    val statusVariant = when (effStatus) {
        MaintenanceStatus.SCHEDULED -> BadgeVariant.INFO
        MaintenanceStatus.OVERDUE -> BadgeVariant.DANGER
        MaintenanceStatus.COMPLETED -> BadgeVariant.SUCCESS
        MaintenanceStatus.CANCELLED -> BadgeVariant.NEUTRAL
    }
    val dateFmt = remember(lang) {
        val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
        SimpleDateFormat("dd MMM yyyy, HH:mm", locale)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(14.dp)
            .testTag("card_maint_${task.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(task.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${task.labName.ifBlank { task.labId }} • ${task.scopeSummaryFor(lang)}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            }
            SimlabStatusBadge(text = effStatus.labelFor(lang), variant = statusVariant)
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SimlabStatusBadge(text = task.scope.shortLabelFor(lang), variant = BadgeVariant.PURPLE)
            SimlabStatusBadge(text = task.typeEnum.labelFor(lang), variant = BadgeVariant.NEUTRAL)
            if (task.recurring && task.intervalDays > 0) {
                SimlabStatusBadge(
                    text = localizedText("Tiap ${task.intervalDays} hari", "Every ${task.intervalDays}d"),
                    variant = BadgeVariant.INFO
                )
            }
        }

        if (task.scope == MaintenanceScope.SPECIFIC_UNITS && task.targetUnitLabels.isNotEmpty()) {
            Text(
                text = localizedText("Unit target: ${task.targetUnitLabels.joinToString(", ")}", "Target units: ${task.targetUnitLabels.joinToString(", ")}"),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        if (task.scheduledAtMs > 0L) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Text(
                    text = localizedText("Jadwal: ${dateFmt.format(Date(task.scheduledAtMs))}", "Scheduled: ${dateFmt.format(Date(task.scheduledAtMs))}"),
                    fontSize = 11.sp,
                    color = if (effStatus == MaintenanceStatus.OVERDUE) Color(0xFFEF4444) else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (effStatus == MaintenanceStatus.OVERDUE) FontWeight.Bold else FontWeight.Normal
                )
            }
        }

        if (task.technicianNotes.isNotBlank()) {
            Text(
                text = localizedText("Catatan: ${task.technicianNotes}", "Notes: ${task.technicianNotes}"),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if ((canOperate && effStatus != MaintenanceStatus.COMPLETED) || canDelete) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canOperate && effStatus != MaintenanceStatus.COMPLETED) {
                    Button(
                        onClick = { onComplete(task) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(localizedText("Selesaikan", "Complete"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { onEdit(task) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.Edit, contentDescription = localizedText("Edit Jadwal", "Edit Schedule"), tint = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                if (canDelete) {
                    IconButton(onClick = { onDelete(task) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = localizedText("Hapus Jadwal", "Delete Schedule"), tint = Color(0xFFEF4444))
                    }
                }
            }
        }
    }
}

@Composable
fun MaintenanceDataTable(
    tasks: List<MaintenanceTask>,
    canOperate: Boolean,
    canDelete: Boolean,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onComplete: (MaintenanceTask) -> Unit,
    onEdit: (MaintenanceTask) -> Unit,
    onDelete: (MaintenanceTask) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val scrollState = rememberScrollState()
    val wScale = if (isWideMode) 1.25f else 1f
    val colTitle = 190.dp * wScale
    val colLab = 90.dp * wScale
    val colScope = 185.dp * wScale
    val colType = 140.dp * wScale
    val colSchedule = 140.dp * wScale
    val colStatus = 125.dp * wScale
    val colNotes = 180.dp * wScale
    val colActions = 135.dp
    val dateFmt = remember(lang) {
        val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
        SimpleDateFormat("dd MMM yy HH:mm", locale)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.fillMaxSize().horizontalScroll(scrollState)) {
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(localizedText("PEKERJAAN", "TASK"), colTitle)
                TableHeaderCell(localizedText("RUANG LAB", "LAB ROOM"), colLab)
                TableHeaderCell(localizedText("CAKUPAN / UNIT PC", "SCOPE / PC UNITS"), colScope)
                TableHeaderCell(localizedText("JENIS", "TYPE"), colType)
                TableHeaderCell(localizedText("JADWAL", "SCHEDULE"), colSchedule)
                TableHeaderCell("STATUS", colStatus)
                TableHeaderCell(localizedText("CATATAN", "NOTES"), colNotes)
                TableHeaderCell(localizedText("AKSI", "ACTIONS"), colActions)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(state = tableListState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = tasks,
                    key = { _, t -> t.id },
                    contentType = { _, _ -> "maintenance_table_row" }
                ) { idx, task ->
                    val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f) else Color.Transparent
                    val effStatus = task.effectiveStatus()
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(task.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(colTitle))
                        Text(task.labId, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(colLab))
                        Text(task.scopeSummaryFor(lang), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(colScope))
                        Text(task.typeEnum.labelFor(lang), fontSize = 11.sp, modifier = Modifier.width(colType))
                        Text(
                            text = if (task.scheduledAtMs > 0L) dateFmt.format(Date(task.scheduledAtMs)) else "-",
                            fontSize = 11.sp,
                            modifier = Modifier.width(colSchedule)
                        )
                        Box(modifier = Modifier.width(colStatus)) {
                            SimlabStatusBadge(
                                text = effStatus.labelFor(lang),
                                variant = when (effStatus) {
                                    MaintenanceStatus.SCHEDULED -> BadgeVariant.INFO
                                    MaintenanceStatus.OVERDUE -> BadgeVariant.DANGER
                                    MaintenanceStatus.COMPLETED -> BadgeVariant.SUCCESS
                                    MaintenanceStatus.CANCELLED -> BadgeVariant.NEUTRAL
                                }
                            )
                        }
                        Text(task.technicianNotes.ifBlank { "-" }, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(colNotes))
                        Row(modifier = Modifier.width(colActions), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (canOperate && effStatus != MaintenanceStatus.COMPLETED) {
                                IconButton(onClick = { onComplete(task) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = localizedText("Selesaikan", "Complete"), tint = Color(0xFF059669), modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onEdit(task) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Default.Edit, contentDescription = SimlabStrings.edit(lang), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                }
                            }
                            if (canDelete) {
                                IconButton(onClick = { onDelete(task) }, modifier = Modifier.minimumInteractiveComponentSize()) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = SimlabStrings.delete(lang), tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
                item { Spacer(modifier = Modifier.height(if (isFocusMode) 16.dp else 84.dp)) }
            }
        }
    }
}
