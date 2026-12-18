package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AssignmentReturn
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.Asset
import com.example.data.model.inventory.AssetCondition
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.inventory.WorkstationUnit
import com.example.data.repository.inventory.LoanReturnAssetAssessment
import com.example.domain.inventory.AssetDamageSyncPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText

private data class ReturnItemGroup(
    val assetId: String,
    val assetName: String,
    val assetCode: String,
    val totalQuantity: Int
)

private data class ReturnCountDraft(
    val good: Int,
    val minor: Int,
    val heavy: Int,
    val lost: Int,
    val notes: String = "",
    val minorLabels: List<String> = emptyList(),
    val heavyLabels: List<String> = emptyList(),
    val lostLabels: List<String> = emptyList()
) {
    val sum: Int get() = good + minor + heavy + lost
    val hasIssues: Boolean get() = minor > 0 || heavy > 0 || lost > 0
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReturnLoanDialog(
    loan: EquipmentLoan,
    allSystemAssets: List<Asset>,
    sharedWorkstations: List<WorkstationUnit> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (List<LoanReturnAssetAssessment>) -> Unit
) {
    val lang = LocalAppLanguage.current
    val assetById = remember(allSystemAssets) { allSystemAssets.associateBy { it.id } }
    val workstationsByAssetId = remember(sharedWorkstations, loan.labId) {
        sharedWorkstations
            .filter { it.labId.equals(loan.labId, ignoreCase = true) && it.assetId.isNotBlank() }
            .sortedBy { it.unitLabel }
            .groupBy { it.assetId }
    }

    val groupedItems = remember(loan.id, loan.items, assetById) {
        loan.items
            .filter { it.assetId.isNotBlank() && it.quantity > 0 }
            .groupBy { it.assetId }
            .map { (assetId, rows) ->
                val matched = assetById[assetId]
                ReturnItemGroup(
                    assetId = assetId,
                    assetName = matched?.name ?: rows.first().assetName,
                    assetCode = matched?.code.orEmpty(),
                    totalQuantity = rows.sumOf { it.quantity }
                )
            }
    }

    val drafts = remember(loan.id, groupedItems) {
        mutableStateMapOf<String, ReturnCountDraft>().apply {
            groupedItems.forEach { group ->
                put(group.assetId, ReturnCountDraft(good = group.totalQuantity, minor = 0, heavy = 0, lost = 0))
            }
        }
    }

    val allValid = groupedItems.all { group ->
        val d = drafts[group.assetId] ?: ReturnCountDraft(group.totalQuantity, 0, 0, 0)
        val countValid = d.good >= 0 && d.minor >= 0 && d.heavy >= 0 && d.lost >= 0 && d.sum == group.totalQuantity
        val units = workstationsByAssetId[group.assetId].orEmpty()
        val unitValid = if (units.isEmpty() || !d.hasIssues) {
            true
        } else {
            val minorOk = d.minor == 0 || d.minorLabels.size == d.minor
            val heavyOk = d.heavy == 0 || d.heavyLabels.size == d.heavy
            val lostOk = d.lost == 0 || d.lostLabels.size == d.lost
            val allChosen = d.minorLabels + d.heavyLabels + d.lostLabels
            minorOk && heavyOk && lostOk && allChosen.size == allChosen.distinct().size
        }
        countValid && unitValid
    }
    val hasAnyDamagedOrLost = groupedItems.any { group ->
        drafts[group.assetId]?.hasIssues == true
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.AssignmentReturn, contentDescription = null, tint = Color(0xFF10B981))
                Text(
                    localizedText("Pengembalian & Kondisi Alat", "Equipment Return & Condition"),
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp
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
                Text(
                    text = localizedText(
                        "Periksa dan catat kondisi fisik setiap aset yang dikembalikan oleh ${loan.borrowerName}.",
                        "Inspect and record the physical condition of each asset returned by ${loan.borrowerName}."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (groupedItems.isEmpty()) {
                    Text(
                        text = localizedText(
                            "Peminjaman ini tidak memiliki item terhubung ke aset inventaris. Tekan konfirmasi untuk menandai dikembalikan.",
                            "This loan has no linked inventory asset items. Confirm to mark it returned."
                        ),
                        fontSize = 12.sp
                    )
                } else {
                    groupedItems.forEach { group ->
                        val draft = drafts[group.assetId] ?: ReturnCountDraft(group.totalQuantity, 0, 0, 0)
                        val isGroupValid = draft.sum == group.totalQuantity

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                .border(
                                    1.dp,
                                    if (isGroupValid) MaterialTheme.colorScheme.outline.copy(alpha = 0.35f) else Color(0xFFEF4444),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (group.assetCode.isNotBlank()) "${group.assetCode} • ${group.assetName}" else group.assetName,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = localizedText(
                                            "Total dipinjam: ${group.totalQuantity} unit • Terisi: ${draft.sum}/${group.totalQuantity}",
                                            "Total borrowed: ${group.totalQuantity} units • Entered: ${draft.sum}/${group.totalQuantity}"
                                        ),
                                        fontSize = 11.sp,
                                        color = if (isGroupValid) MaterialTheme.colorScheme.primary else Color(0xFFEF4444),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        drafts[group.assetId] = draft.copy(
                                            good = group.totalQuantity,
                                            minor = 0,
                                            heavy = 0,
                                            lost = 0,
                                            notes = ""
                                        )
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.testTag("btn_all_good_${group.assetId}")
                                ) {
                                    Text(localizedText("Semua Baik", "All Good"), fontSize = 11.sp)
                                }
                            }

                            ReturnConditionStepperRow(
                                label = SimlabStrings.pick(lang, "Baik", "Good"),
                                value = draft.good,
                                maxTotal = group.totalQuantity,
                                accentColor = Color(0xFF10B981),
                                tagPrefix = "return_${group.assetId}_good",
                                onValueChange = { drafts[group.assetId] = draft.copy(good = it) }
                            )
                            ReturnConditionStepperRow(
                                label = SimlabStrings.pick(lang, "Rusak Ringan", "Minor Damage"),
                                value = draft.minor,
                                maxTotal = group.totalQuantity,
                                accentColor = Color(0xFFF59E0B),
                                tagPrefix = "return_${group.assetId}_minor",
                                onValueChange = { drafts[group.assetId] = draft.copy(minor = it) }
                            )
                            ReturnConditionStepperRow(
                                label = SimlabStrings.pick(lang, "Rusak Berat", "Heavy Damage"),
                                value = draft.heavy,
                                maxTotal = group.totalQuantity,
                                accentColor = Color(0xFFEF4444),
                                tagPrefix = "return_${group.assetId}_heavy",
                                onValueChange = { drafts[group.assetId] = draft.copy(heavy = it) }
                            )
                            ReturnConditionStepperRow(
                                label = SimlabStrings.pick(lang, "Hilang", "Lost"),
                                value = draft.lost,
                                maxTotal = group.totalQuantity,
                                accentColor = Color(0xFF6B7280),
                                tagPrefix = "return_${group.assetId}_lost",
                                onValueChange = { drafts[group.assetId] = draft.copy(lost = it) }
                            )

                            if (!isGroupValid) {
                                Text(
                                    text = localizedText(
                                        "Jumlah semua kondisi (${draft.sum}) harus sama dengan ${group.totalQuantity} unit.",
                                        "Sum of all conditions (${draft.sum}) must equal ${group.totalQuantity} unit(s)."
                                    ),
                                    fontSize = 11.sp,
                                    color = Color(0xFFEF4444),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            if (draft.hasIssues) {
                                val registeredUnits = workstationsByAssetId[group.assetId].orEmpty()
                                if (registeredUnits.isNotEmpty()) {
                                    @Composable
                                    fun UnitLabelSelector(
                                        title: String,
                                        requiredQty: Int,
                                        targetCondition: AssetCondition,
                                        selectedLabels: List<String>,
                                        excludedLabels: Set<String>,
                                        accent: Color,
                                        onToggle: (String) -> Unit
                                    ) {
                                        if (requiredQty <= 0) return
                                        val eligibleUnits = registeredUnits.filter { unit ->
                                            val upper = unit.unitLabel.trim().uppercase()
                                            AssetDamageSyncPolicy.isWorkstationUnitEligible(unit.unitCondition, targetCondition) &&
                                                (upper in selectedLabels || upper !in excludedLabels)
                                        }
                                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(
                                                text = "$title (${selectedLabels.size}/$requiredQty)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selectedLabels.size == requiredQty) accent else Color(0xFFEF4444)
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                eligibleUnits.forEach { unit ->
                                                    val label = unit.unitLabel.trim().uppercase()
                                                    val selected = label in selectedLabels
                                                    FilterChip(
                                                        selected = selected,
                                                        onClick = { onToggle(label) },
                                                        label = { Text(label, fontSize = 11.sp) },
                                                        colors = FilterChipDefaults.filterChipColors(
                                                            selectedContainerColor = accent.copy(alpha = 0.2f),
                                                            selectedLabelColor = accent
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    fun toggleLabel(current: List<String>, label: String, maxQty: Int): List<String> =
                                        if (label in current) current - label
                                        else if (current.size < maxQty) current + label
                                        else current

                                    UnitLabelSelector(
                                        title = localizedText("Pilih Unit Rusak Ringan", "Select Minor Damage Units"),
                                        requiredQty = draft.minor,
                                        targetCondition = AssetCondition.MINOR_DAMAGE,
                                        selectedLabels = draft.minorLabels,
                                        excludedLabels = (draft.heavyLabels + draft.lostLabels).toSet(),
                                        accent = Color(0xFFF59E0B),
                                        onToggle = { label ->
                                            drafts[group.assetId] = draft.copy(
                                                minorLabels = toggleLabel(draft.minorLabels, label, draft.minor)
                                            )
                                        }
                                    )
                                    UnitLabelSelector(
                                        title = localizedText("Pilih Unit Rusak Berat", "Select Heavy Damage Units"),
                                        requiredQty = draft.heavy,
                                        targetCondition = AssetCondition.HEAVY_DAMAGE,
                                        selectedLabels = draft.heavyLabels,
                                        excludedLabels = (draft.minorLabels + draft.lostLabels).toSet(),
                                        accent = Color(0xFFEF4444),
                                        onToggle = { label ->
                                            drafts[group.assetId] = draft.copy(
                                                heavyLabels = toggleLabel(draft.heavyLabels, label, draft.heavy)
                                            )
                                        }
                                    )
                                    UnitLabelSelector(
                                        title = localizedText("Pilih Unit Hilang", "Select Lost Units"),
                                        requiredQty = draft.lost,
                                        targetCondition = AssetCondition.LOST,
                                        selectedLabels = draft.lostLabels,
                                        excludedLabels = (draft.minorLabels + draft.heavyLabels).toSet(),
                                        accent = Color(0xFF6B7280),
                                        onToggle = { label ->
                                            drafts[group.assetId] = draft.copy(
                                                lostLabels = toggleLabel(draft.lostLabels, label, draft.lost)
                                            )
                                        }
                                    )
                                }

                                OutlinedTextField(
                                    value = draft.notes,
                                    onValueChange = { drafts[group.assetId] = draft.copy(notes = it) },
                                    label = { Text(localizedText("Catatan Kerusakan / Kehilangan (Opsional)", "Damage / Loss Notes (Optional)")) },
                                    singleLine = false,
                                    minLines = 2,
                                    modifier = Modifier.fillMaxWidth().testTag("input_return_notes_${group.assetId}")
                                )
                            }
                        }
                    }
                }

                if (hasAnyDamagedOrLost) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x18F59E0B))
                            .border(1.dp, Color(0x45F59E0B), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = localizedText(
                                "Terdapat unit rusak/hilang. Stok inventaris akan otomatis disesuaikan dan Laporan Kerusakan akan dibuat otomatis.",
                                "Damaged or lost units detected. Inventory stock will be updated and Damage Reports will be auto-created."
                            ),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = allValid,
                onClick = {
                    val assessments = groupedItems.map { group ->
                        val d = drafts[group.assetId] ?: ReturnCountDraft(group.totalQuantity, 0, 0, 0)
                        LoanReturnAssetAssessment(
                            assetId = group.assetId,
                            goodQty = d.good,
                            minorDamageQty = d.minor,
                            heavyDamageQty = d.heavy,
                            lostQty = d.lost,
                            damageNotes = d.notes.trim(),
                            minorUnitLabels = d.minorLabels.take(d.minor),
                            heavyUnitLabels = d.heavyLabels.take(d.heavy),
                            lostUnitLabels = d.lostLabels.take(d.lost)
                        )
                    }
                    onConfirm(assessments)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                modifier = Modifier.testTag("btn_confirm_return_loan")
            ) {
                Text(localizedText("Proses Pengembalian", "Process Return"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}

@Composable
private fun ReturnConditionStepperRow(
    label: String,
    value: Int,
    maxTotal: Int,
    accentColor: Color,
    tagPrefix: String,
    onValueChange: (Int) -> Unit
) {
    val lang = LocalAppLanguage.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = accentColor,
            modifier = Modifier.weight(1f)
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            IconButton(
                onClick = { if (value > 0) onValueChange(value - 1) },
                enabled = value > 0,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag("${tagPrefix}_minus")
            ) {
                Icon(Icons.Default.Remove, contentDescription = SimlabStrings.pick(lang, "Kurangi $label", "Decrease $label"), modifier = Modifier.size(16.dp))
            }
            Text(
                text = value.toString(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.width(28.dp).padding(horizontal = 4.dp)
            )
            IconButton(
                onClick = { if (value < maxTotal) onValueChange(value + 1) },
                enabled = value < maxTotal,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag("${tagPrefix}_plus")
            ) {
                Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Tambah $label", "Increase $label"), modifier = Modifier.size(16.dp))
            }
        }
    }
}
