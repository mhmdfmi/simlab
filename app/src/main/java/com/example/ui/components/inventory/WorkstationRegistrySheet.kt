package com.example.ui.components.inventory

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.inventory.WorkstationRepository
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import kotlinx.coroutines.launch
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkstationRegistrySheet(
    asset: Asset,
    workstations: List<WorkstationUnit>,
    userProfile: UserProfile?,
    canEdit: Boolean,
    canDelete: Boolean,
    workstationRepository: WorkstationRepository,
    auditRepository: AuditRepository,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    val assetUnits = remember(workstations, asset.id) {
        workstations
            .filter { it.assetId == asset.id }
            .sortedWith(compareBy(WorkstationRepository.naturalUnitComparator()) { it.unitLabel })
    }
    var searchQuery by remember { mutableStateOf("") }
    var conditionFilter by remember { mutableStateOf<String?>(null) }
    var editingUnit by remember { mutableStateOf<WorkstationUnit?>(null) }
    var showCreateUnit by remember { mutableStateOf(false) }
    var showBatchGenerate by remember { mutableStateOf(false) }
    var deletingUnit by remember { mutableStateOf<WorkstationUnit?>(null) }
    var isBusy by remember { mutableStateOf(false) }

    val filteredUnits = remember(assetUnits, searchQuery, conditionFilter) {
        val q = searchQuery.trim()
        assetUnits.filter { unit ->
            val matchesQ = q.isBlank() ||
                unit.unitLabel.contains(q, ignoreCase = true) ||
                unit.serialNumber.contains(q, ignoreCase = true) ||
                unit.specsSummary.contains(q, ignoreCase = true) ||
                unit.notes.contains(q, ignoreCase = true)
            val matchesCond = conditionFilter == null || unit.condition == conditionFilter
            matchesQ && matchesCond
        }
    }

    val goodCount = remember(assetUnits) { assetUnits.count { it.unitCondition == AssetCondition.GOOD } }
    val minorCount = remember(assetUnits) { assetUnits.count { it.unitCondition == AssetCondition.MINOR_DAMAGE } }
    val heavyCount = remember(assetUnits) { assetUnits.count { it.unitCondition == AssetCondition.HEAVY_DAMAGE } }
    val lostCount = remember(assetUnits) { assetUnits.count { it.unitCondition == AssetCondition.LOST } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BackHandler(onBack = onDismiss)
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Computer, contentDescription = null, tint = TealDark)
                        Column {
                            Text(
                                text = "${SimlabStrings.workstations(lang)} • ${asset.name}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${asset.code} • ${SimlabStrings.labRoom(lang)} ${asset.labId} • ${assetUnits.size} ${localizedText("unit terdaftar", "units registered")}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("btn_close_workstation_sheet")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = SimlabStrings.close(lang))
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SimlabStatusBadge(text = "${localizedText("Baik", "Good")}: $goodCount", variant = BadgeVariant.SUCCESS)
                    SimlabStatusBadge(text = "${localizedText("R.Ringan", "Minor")}: $minorCount", variant = BadgeVariant.WARNING)
                    SimlabStatusBadge(text = "${localizedText("R.Berat", "Heavy")}: $heavyCount", variant = BadgeVariant.DANGER)
                    SimlabStatusBadge(text = "${localizedText("Hilang", "Lost")}: $lostCount", variant = BadgeVariant.NEUTRAL)
                }

                SimlabSearchFilterBar(
                    query = searchQuery,
                    onQueryChanged = { searchQuery = it },
                    placeholder = localizedText("Cari unit PC-01, SN, atau spesifikasi...", "Search PC-01, serial no., or specs...")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ConditionFilterChip(
                        label = SimlabStrings.all(lang),
                        count = assetUnits.size,
                        isSelected = conditionFilter == null,
                        onClick = { conditionFilter = null }
                    )
                    AssetCondition.entries.forEach { cond ->
                        ConditionFilterChip(
                            label = cond.labelFor(lang),
                            count = assetUnits.count { it.unitCondition == cond },
                            isSelected = conditionFilter == cond.code,
                            onClick = {
                                conditionFilter = if (conditionFilter == cond.code) null else cond.code
                            }
                        )
                    }
                }

                if (canEdit) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showCreateUnit = true },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                            modifier = Modifier.heightIn(min = 44.dp).testTag("btn_add_workstation_unit")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedText("Tambah Unit", "Add Unit"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showBatchGenerate = true },
                            enabled = !isBusy,
                            modifier = Modifier.heightIn(min = 44.dp).testTag("btn_generate_workstations")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(localizedText("Generate PC-01..N", "Generate PC-01..N"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (assetUnits.isNotEmpty()) {
                            OutlinedButton(
                                onClick = {
                                    isBusy = true
                                    scope.launch {
                                        val res = workstationRepository.syncWorkstationsToParentAsset(asset.id)
                                        isBusy = false
                                        res.onSuccess {
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.pick(
                                                    lang,
                                                    "Stok aset induk disinkronkan dari ${assetUnits.size} unit.",
                                                    "Parent asset counts synced from ${assetUnits.size} units."
                                                ),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.localizeMessage(err.message, lang),
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                modifier = Modifier.heightIn(min = 44.dp).testTag("btn_sync_workstations_parent")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(localizedText("Sinkron ke Aset", "Sync to Asset"), fontSize = 12.sp)
                            }
                        }
                    }
                }

                if (filteredUnits.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        SimlabEmptyState(
                            icon = Icons.Default.Computer,
                            title = localizedText("Belum Ada Unit Workstation", "No Workstation Units Yet"),
                            subtitle = localizedText(
                                "Tambahkan unit per-PC (misal PC-01 s.d. PC-36) untuk melacak kondisi dan spesifikasi tiap perangkat.",
                                "Add individual PC units (e.g., PC-01 to PC-36) to track each workstation's condition and specs."
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredUnits, key = { it.id.ifBlank { it.unitLabel } }) { unit ->
                            val variant = when (unit.unitCondition) {
                                AssetCondition.GOOD -> BadgeVariant.SUCCESS
                                AssetCondition.MINOR_DAMAGE -> BadgeVariant.WARNING
                                AssetCondition.HEAVY_DAMAGE, AssetCondition.LOST -> BadgeVariant.DANGER
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = unit.unitLabel,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        SimlabStatusBadge(text = unit.unitCondition.labelFor(lang), variant = variant)
                                    }
                                    if (unit.specsSummary.isNotBlank()) {
                                        Text(
                                            text = unit.specsSummary,
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val meta = listOfNotNull(
                                        unit.serialNumber.takeIf { it.isNotBlank() }?.let { "SN: $it" },
                                        unit.notes.takeIf { it.isNotBlank() }
                                    ).joinToString(" • ")
                                    if (meta.isNotBlank()) {
                                        Text(
                                            text = meta,
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                if (canEdit || canDelete) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (canEdit) {
                                            IconButton(onClick = { editingUnit = unit }) {
                                                Icon(
                                                    Icons.Default.Edit,
                                                    contentDescription = SimlabStrings.edit(lang),
                                                    tint = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (canDelete) {
                                            IconButton(onClick = { deletingUnit = unit }) {
                                                Icon(
                                                    Icons.Default.DeleteOutline,
                                                    contentDescription = SimlabStrings.delete(lang),
                                                    tint = Color(0xFFEF4444)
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
        }
    }

    if (showCreateUnit || editingUnit != null) {
        WorkstationUnitFormDialog(
            asset = asset,
            initial = editingUnit,
            isSubmitting = isBusy,
            onDismiss = {
                showCreateUnit = false
                editingUnit = null
            },
            onSave = { unit ->
                isBusy = true
                scope.launch {
                    val res = workstationRepository.upsertWorkstation(
                        unit.copy(createdBy = unit.createdBy.ifBlank { userProfile?.id.orEmpty() }),
                        syncToParentAsset = true
                    )
                    isBusy = false
                    res.onSuccess { docId ->
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = if (editingUnit == null) "CREATE_WORKSTATION" else "UPDATE_WORKSTATION",
                            entityType = "ASSET_WORKSTATION",
                            entityId = docId,
                            labId = asset.labId,
                            details = "Unit ${unit.unitLabel} (${asset.code}) -> ${unit.condition}"
                        )
                        showCreateUnit = false
                        editingUnit = null
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showBatchGenerate) {
        WorkstationBatchGenerateDialog(
            asset = asset,
            suggestedStart = assetUnits.size + 1,
            isSubmitting = isBusy,
            onDismiss = { showBatchGenerate = false },
            onGenerate = { prefix, startNum, count, specs ->
                isBusy = true
                scope.launch {
                    val res = workstationRepository.generateWorkstationsRange(
                        asset = asset,
                        prefix = prefix,
                        startNumber = startNum,
                        count = count,
                        specsSummary = specs,
                        createdBy = userProfile?.id.orEmpty(),
                        syncToParentAsset = true
                    )
                    isBusy = false
                    res.onSuccess { createdCount ->
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "BATCH_GENERATE_WORKSTATIONS",
                            entityType = "ASSET_WORKSTATION",
                            entityId = asset.id,
                            labId = asset.labId,
                            details = "Membuat $createdCount unit $prefix mulai nomor $startNum untuk ${asset.code}"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "$createdCount unit workstation berhasil dibuat.", "$createdCount workstation units created."),
                            Toast.LENGTH_SHORT
                        ).show()
                        showBatchGenerate = false
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    deletingUnit?.let { target ->
        SimlabConfirmDialog(
            title = localizedText("Hapus Unit ${target.unitLabel}?", "Delete Unit ${target.unitLabel}?"),
            message = localizedText(
                "Unit ${target.unitLabel} akan dihapus dan jumlah stok aset induk akan diperbarui otomatis.",
                "Unit ${target.unitLabel} will be deleted and parent asset stock counts will update automatically."
            ),
            confirmText = SimlabStrings.delete(lang),
            dismissText = SimlabStrings.cancel(lang),
            accentColor = Color(0xFFDC2626),
            onConfirm = {
                deletingUnit = null
                scope.launch {
                    val res = workstationRepository.deleteWorkstation(target.id, asset.id, syncToParentAsset = true)
                    res.onSuccess {
                        auditRepository.logActivity(
                            actorId = userProfile?.id.orEmpty(),
                            actorName = userProfile?.name ?: "Staf Lab",
                            actorRole = userProfile?.role ?: "staf_lab",
                            action = "DELETE_WORKSTATION",
                            entityType = "ASSET_WORKSTATION",
                            entityId = target.id,
                            labId = asset.labId,
                            details = "Menghapus unit ${target.unitLabel} (${asset.code})"
                        )
                    }.onFailure { err ->
                        Toast.makeText(context, SimlabStrings.localizeMessage(err.message, lang), Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { deletingUnit = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkstationUnitFormDialog(
    asset: Asset,
    initial: WorkstationUnit?,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (WorkstationUnit) -> Unit
) {
    val lang = LocalAppLanguage.current
    var label by remember(initial) { mutableStateOf(initial?.unitLabel.orEmpty()) }
    var serial by remember(initial) { mutableStateOf(initial?.serialNumber.orEmpty()) }
    var specs by remember(initial) { mutableStateOf(initial?.specsSummary.orEmpty()) }
    var notes by remember(initial) { mutableStateOf(initial?.notes.orEmpty()) }
    var selectedCondition by remember(initial) { mutableStateOf(initial?.unitCondition ?: AssetCondition.GOOD) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(
                text = if (initial == null) localizedText("Tambah Unit Workstation", "Add Workstation Unit")
                else localizedText("Ubah Unit ${initial.unitLabel}", "Edit Unit ${initial.unitLabel}"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.uppercase() },
                    label = { Text(localizedText("Label Unit (misal PC-01)", "Unit Label (e.g. PC-01)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = serial,
                    onValueChange = { serial = it },
                    label = { Text(localizedText("Nomor Seri / Service Tag (Opsional)", "Serial Number / Tag (Optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = specs,
                    onValueChange = { specs = it },
                    label = { Text(localizedText("Ringkasan Spesifikasi (CPU/RAM/SSD)", "Specs Summary (CPU/RAM/SSD)")) },
                    modifier = Modifier.fillMaxWidth()
                )
                Text(localizedText("Kondisi Unit", "Unit Condition"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    AssetCondition.entries.forEach { cond ->
                        FilterChip(
                            selected = selectedCondition == cond,
                            onClick = { selectedCondition = cond },
                            label = { Text(cond.labelFor(lang), fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(localizedText("Catatan Teknisi", "Technician Notes")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val base = initial ?: WorkstationUnit(
                        assetId = asset.id,
                        assetCode = asset.code,
                        assetName = asset.name,
                        labId = asset.labId,
                        majorId = asset.majorId,
                        majorCode = asset.majorCode
                    )
                    onSave(
                        base.copy(
                            unitLabel = label.trim().uppercase(),
                            serialNumber = serial.trim(),
                            specsSummary = specs.trim(),
                            notes = notes.trim(),
                            condition = selectedCondition.code
                        )
                    )
                },
                enabled = !isSubmitting && label.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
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
private fun WorkstationBatchGenerateDialog(
    asset: Asset,
    suggestedStart: Int,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onGenerate: (prefix: String, startNum: Int, count: Int, specs: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var prefix by remember { mutableStateOf("PC") }
    var startText by remember { mutableStateOf(suggestedStart.coerceAtLeast(1).toString()) }
    var countText by remember { mutableStateOf(asset.totalStock.coerceIn(1, WorkstationRepository.MAX_BATCH_GENERATE_UNITS).toString()) }
    var specs by remember { mutableStateOf("") }

    val startVal = startText.toIntOrNull() ?: 1
    val countVal = countText.toIntOrNull() ?: 0

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Text(localizedText("Generate Unit Workstation Massal", "Batch Generate Workstation Units"), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = localizedText(
                        "Membuat unit berurutan otomatis (contoh PC-01, PC-02...) tanpa menimpa label yang sudah ada.",
                        "Automatically generates sequential units (e.g., PC-01, PC-02...) without overwriting existing labels."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = prefix,
                    onValueChange = { prefix = it.uppercase() },
                    label = { Text(localizedText("Prefix Label (misal PC / WS / LAP)", "Label Prefix (e.g. PC / WS / LAP)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { startText = it.filter { c -> c.isDigit() } },
                        label = { Text(localizedText("Mulai Nomor", "Start No.")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = countText,
                        onValueChange = { countText = it.filter { c -> c.isDigit() } },
                        label = { Text(localizedText("Jumlah (1-${WorkstationRepository.MAX_BATCH_GENERATE_UNITS})", "Count (1-${WorkstationRepository.MAX_BATCH_GENERATE_UNITS})")) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = specs,
                    onValueChange = { specs = it },
                    label = { Text(localizedText("Spesifikasi Default (Opsional)", "Default Specs (Optional)")) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onGenerate(prefix.ifBlank { "PC" }, startVal.coerceAtLeast(1), countVal, specs) },
                enabled = !isSubmitting && countVal in 1..WorkstationRepository.MAX_BATCH_GENERATE_UNITS,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(localizedText("Generate", "Generate"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
