package com.example.ui.components.inventory

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.OpnameItemCheckStatus
import com.example.data.model.inventory.OpnameSessionStatus
import com.example.data.model.inventory.StockOpnameItem
import com.example.data.model.access.UserProfile
import com.example.data.model.inventory.StockOpnameSession
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.domain.shared.AcademicSemesterCalendar
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.TableHeaderCell
import com.example.ui.components.shared.rememberSimlabLookaheadLazyListState

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CreateOpnameSessionDialog(
    labs: List<Lab>,
    defaultLabId: String,
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (lab: Lab, title: String, periodLabel: String, notes: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEn = lang == com.example.data.repository.shared.AppLanguage.ENGLISH
    val defaultLab = remember(labs, defaultLabId) {
        labs.firstOrNull { it.code.equals(defaultLabId, ignoreCase = true) } ?: labs.firstOrNull()
    }
    var selectedLab by remember(defaultLab) { mutableStateOf(defaultLab) }
    val resolvedSem = remember(generalInfo) { generalInfo.resolvedSemester() }
    val semesterPeriodLabel = remember(resolvedSem, isEn) { resolvedSem.formattedPeriod(isEn) }
    val todayIso = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }
    var useSystemSemester by remember { mutableStateOf(true) }
    var startDateIso by remember { mutableStateOf(todayIso) }
    var endDateIso by remember { mutableStateOf("") }
    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }
    val customDatePeriodLabel = remember(startDateIso, endDateIso, isEn) {
        val startText = AcademicSemesterCalendar.formatIsoDateIndonesian(startDateIso, isEn)
        if (endDateIso.isBlank() || endDateIso == startDateIso) startText
        else "$startText – ${AcademicSemesterCalendar.formatIsoDateIndonesian(endDateIso, isEn)}"
    }
    val effectivePeriodLabel = if (useSystemSemester) semesterPeriodLabel else customDatePeriodLabel
    var title by remember(defaultLab) {
        mutableStateOf(
            defaultLab?.let { "Stock Opname ${it.code}" } ?: "Stock Opname Lab"
        )
    }
    var notes by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.AutoMirrored.Filled.FactCheck, contentDescription = null, tint = TealDark)
                Text(SimlabStrings.pick(lang, "Mulai Sesi Stock Opname", "Start Stock Opname Session"), fontWeight = FontWeight.Bold)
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
                    text = SimlabStrings.pick(lang, "Pilih Ruang Lab *", "Select Lab Room *"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (labs.isEmpty()) {
                    Text(
                        text = SimlabStrings.pick(lang, "Tidak ada Ruang Lab yang tersedia di cakupan akun Anda.", "No Lab Rooms available within your account scope."),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        labs.forEach { lab ->
                            ConditionFilterChip(
                                label = "${lab.code} • ${lab.name}",
                                isSelected = selectedLab?.code == lab.code,
                                onClick = {
                                    val prevDefault = selectedLab?.let { "Stock Opname ${it.code}" }
                                    selectedLab = lab
                                    if (title.isBlank() || title == prevDefault) {
                                        title = "Stock Opname ${lab.code}"
                                    }
                                    validationError = null
                                },
                                modifier = Modifier.testTag("chip_opname_lab_${lab.code}")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; validationError = null },
                    label = { Text(SimlabStrings.pick(lang, "Judul Sesi Audit *", "Audit Session Title *")) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_opname_title")
                )

                Text(
                    text = SimlabStrings.pick(lang, "Periode Stock Opname", "Stock Opname Period"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = useSystemSemester,
                        onClick = { useSystemSemester = true },
                        label = { Text(SimlabStrings.pick(lang, "Ikuti Semester Sistem", "Use System Semester"), fontSize = 11.5.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("chip_opname_period_semester")
                    )
                    FilterChip(
                        selected = !useSystemSemester,
                        onClick = { useSystemSemester = false },
                        label = { Text(SimlabStrings.pick(lang, "Pilih Tanggal", "Pick Date / Range"), fontSize = 11.5.sp) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("chip_opname_period_date")
                    )
                }

                if (useSystemSemester) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = semesterPeriodLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${AcademicSemesterCalendar.formatIsoDateIndonesian(resolvedSem.startIso, isEn)} – ${AcademicSemesterCalendar.formatIsoDateIndonesian(resolvedSem.endIso, isEn)}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (generalInfo.isAutoSemester) SimlabStrings.pick(lang, "Otomatis", "Auto") else "Manual",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealDark
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                .clickable { showStartPicker = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("input_opname_start_date"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(SimlabStrings.pick(lang, "Tanggal Mulai", "Start Date"), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    AcademicSemesterCalendar.formatIsoDateIndonesian(startDateIso, isEn),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = TealDark)
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(10.dp))
                                .clickable { showEndPicker = true }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("input_opname_end_date"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(SimlabStrings.pick(lang, "Tanggal Selesai (Opsional)", "End Date (Optional)"), fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    if (endDateIso.isBlank()) SimlabStrings.pick(lang, "Satu hari (opsional)", "Single day (optional)")
                                    else AcademicSemesterCalendar.formatIsoDateIndonesian(endDateIso, isEn),
                                    fontSize = 13.sp,
                                    fontWeight = if (endDateIso.isBlank()) FontWeight.Normal else FontWeight.SemiBold,
                                    color = if (endDateIso.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = TealDark)
                        }
                        if (endDateIso.isNotBlank()) {
                            TextButton(
                                onClick = { endDateIso = "" },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(SimlabStrings.pick(lang, "Hapus tanggal selesai", "Clear end date"), fontSize = 11.5.sp)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(SimlabStrings.pick(lang, "Catatan Petugas (Opsional)", "Staff Notes (Optional)")) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_opname_notes")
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
                enabled = !isSubmitting && selectedLab != null,
                onClick = {
                    val lab = selectedLab
                    if (lab == null) {
                        validationError = SimlabStrings.pick(lang, "Pilih Ruang Lab terlebih dahulu.", "Select a Lab Room first.")
                        return@Button
                    }
                    if (title.trim().isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Judul sesi opname wajib diisi.", "Opname session title is required.")
                        return@Button
                    }
                    if (!useSystemSemester && endDateIso.isNotBlank() && endDateIso < startDateIso) {
                        validationError = SimlabStrings.pick(lang, "Tanggal selesai tidak boleh sebelum tanggal mulai.", "End date cannot be before start date.")
                        return@Button
                    }
                    onSubmit(lab, title.trim(), effectivePeriodLabel.trim(), notes.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_confirm_create_opname")
            ) {
                Text(if (isSubmitting) SimlabStrings.pick(lang, "Menyiapkan...", "Preparing...") else SimlabStrings.pick(lang, "Buat Checklist", "Create Checklist"))
            }
        },
        dismissButton = {
            TextButton(enabled = !isSubmitting, onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )

    if (showStartPicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = startDateIso,
            onDismiss = { showStartPicker = false },
            onDateSelected = { iso, _, _, _ ->
                startDateIso = iso
                if (endDateIso.isNotBlank() && endDateIso < iso) endDateIso = iso
                validationError = null
                showStartPicker = false
            }
        )
    }
    if (showEndPicker) {
        MaterialCalendarDatePickerModal(
            initialIsoDate = endDateIso.ifBlank { startDateIso },
            onDismiss = { showEndPicker = false },
            onDateSelected = { iso, _, _, _ ->
                endDateIso = iso
                validationError = null
                showEndPicker = false
            }
        )
    }
}

@Composable
fun OpnameItemCheckDialog(
    item: StockOpnameItem,
    isQrVerified: Boolean,
    isReadOnly: Boolean,
    isSaving: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (updated: StockOpnameItem) -> Unit
) {
    val lang = LocalAppLanguage.current
    var goodCount by remember(item) { mutableIntStateOf(item.physicalGoodCount.coerceAtLeast(0)) }
    var minorCount by remember(item) { mutableIntStateOf(item.physicalMinorCount.coerceAtLeast(0)) }
    var heavyCount by remember(item) { mutableIntStateOf(item.physicalHeavyCount.coerceAtLeast(0)) }
    var lostCount by remember(item) { mutableIntStateOf(item.physicalLostCount.coerceAtLeast(0)) }
    var notes by remember(item) { mutableStateOf(item.notes) }

    val physicalTotal = goodCount + minorCount + heavyCount + lostCount
    val physicalUsable = goodCount + minorCount
    val physicalNonActive = heavyCount + lostCount
    val diffFromSystem = physicalTotal - item.systemTotalStock
    val hasBreakdownChange = goodCount != item.systemGoodCount ||
        minorCount != item.systemMinorCount ||
        heavyCount != item.systemHeavyCount ||
        lostCount != item.systemLostCount

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.assetName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.5.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${item.assetCode} • ${SimlabStrings.labRoom(lang)} ${item.labId}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (isQrVerified || item.scannedViaQr) {
                        SimlabStatusBadge(text = SimlabStrings.pick(lang, "Terpindai QR", "QR Verified"), variant = BadgeVariant.SUCCESS)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = SimlabStrings.pick(lang, "Catatan Sistem (${item.systemTotalStock} unit)", "System Record (${SimlabStrings.unitCount(item.systemTotalStock, lang)})"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Baik: ${item.systemGoodCount} • R.Ringan: ${item.systemMinorCount} • R.Berat: ${item.systemHeavyCount} • Hilang: ${item.systemLostCount}",
                                "Good: ${item.systemGoodCount} • Minor: ${item.systemMinorCount} • Heavy: ${item.systemHeavyCount} • Lost: ${item.systemLostCount}"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = SimlabStrings.pick(lang, "Hasil Hitung Fisik di Ruang Lab:", "Physical Count in Lab Room:"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OpnameUnitStepperRow(
                    label = SimlabStrings.pick(lang, "Kondisi Baik", "Good Condition"),
                    accent = Color(0xFF059669),
                    value = goodCount,
                    enabled = !isReadOnly && !isSaving,
                    testTagPrefix = "opname_good",
                    onValueChange = { goodCount = it }
                )
                OpnameUnitStepperRow(
                    label = SimlabStrings.pick(lang, "Rusak Ringan (Masih Bisa Dipakai)", "Minor Damage (Still Usable)"),
                    accent = Color(0xFFD97706),
                    value = minorCount,
                    enabled = !isReadOnly && !isSaving,
                    testTagPrefix = "opname_minor",
                    onValueChange = { minorCount = it }
                )
                OpnameUnitStepperRow(
                    label = SimlabStrings.pick(lang, "Rusak Berat (Nonaktif)", "Heavy Damage (Decommissioned)"),
                    accent = Color(0xFFDC2626),
                    value = heavyCount,
                    enabled = !isReadOnly && !isSaving,
                    testTagPrefix = "opname_heavy",
                    onValueChange = { heavyCount = it }
                )
                OpnameUnitStepperRow(
                    label = SimlabStrings.pick(lang, "Hilang / Tidak Ditemukan", "Lost / Missing"),
                    accent = Color(0xFF64748B),
                    value = lostCount,
                    enabled = !isReadOnly && !isSaving,
                    testTagPrefix = "opname_lost",
                    onValueChange = { lostCount = it }
                )

                val summaryBg = if (hasBreakdownChange) Color(0x1AF59E0B) else Color(0x1410B981)
                val summaryColor = if (hasBreakdownChange) Color(0xFFD97706) else Color(0xFF059669)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(summaryBg)
                        .border(1.dp, summaryColor.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Total Fisik: $physicalTotal unit • Layak Pakai: $physicalUsable • Nonaktif/Hilang: $physicalNonActive",
                                "Physical Total: ${SimlabStrings.unitCount(physicalTotal, lang)} • Usable: $physicalUsable • Non-Active/Lost: $physicalNonActive"
                            ),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = summaryColor
                        )
                        Text(
                            text = when {
                                !hasBreakdownChange -> SimlabStrings.pick(lang, "Cocok 100% dengan catatan sistem.", "100% matches system record.")
                                diffFromSystem == 0 -> SimlabStrings.pick(lang, "Total unit sama ($physicalTotal), tetapi rincian kondisi berubah.", "Total units match ($physicalTotal), but condition breakdown changed.")
                                diffFromSystem > 0 -> SimlabStrings.pick(lang, "Selisih +$diffFromSystem unit dibanding catatan sistem.", "Variance +$diffFromSystem units vs system record.")
                                else -> SimlabStrings.pick(lang, "Selisih $diffFromSystem unit dibanding catatan sistem.", "Variance $diffFromSystem units vs system record.")
                            },
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { if (!isReadOnly) notes = it },
                    readOnly = isReadOnly,
                    label = { Text(SimlabStrings.pick(lang, "Catatan Audit Item (mis. PC-04 PSU Mati)", "Item Audit Notes (e.g. PC-04 Dead PSU)")) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_opname_item_notes")
                )
            }
        },
        confirmButton = {
            if (!isReadOnly) {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        onSave(
                            item.copy(
                                physicalGoodCount = goodCount,
                                physicalMinorCount = minorCount,
                                physicalHeavyCount = heavyCount,
                                physicalLostCount = lostCount,
                                scannedViaQr = item.scannedViaQr || isQrVerified,
                                notes = notes.trim()
                            )
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                    modifier = Modifier.testTag("btn_save_opname_item")
                ) {
                    Text(if (isSaving) SimlabStrings.saving(lang) else SimlabStrings.pick(lang, "Simpan Verifikasi", "Save Verification"))
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSaving, onClick = onDismiss) {
                Text(if (isReadOnly) SimlabStrings.close(lang) else SimlabStrings.cancel(lang))
            }
        }
    )
}

@Composable
private fun OpnameUnitStepperRow(
    label: String,
    accent: Color,
    value: Int,
    enabled: Boolean,
    testTagPrefix: String,
    onValueChange: (Int) -> Unit
) {
    val lang = LocalAppLanguage.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            modifier = Modifier.weight(1f).padding(end = 6.dp)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(
                onClick = { if (value > 0) onValueChange(value - 1) },
                enabled = enabled && value > 0,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_dec")
            ) {
                Icon(Icons.Default.Remove, contentDescription = SimlabStrings.pick(lang, "Kurangi $label", "Decrease $label"), modifier = Modifier.size(18.dp))
            }
            OutlinedTextField(
                value = value.toString(),
                onValueChange = { raw ->
                    val parsed = raw.filter { it.isDigit() }.toIntOrNull()
                    if (parsed != null) onValueChange(parsed.coerceAtMost(9999))
                    else if (raw.isEmpty()) onValueChange(0)
                },
                enabled = enabled,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .width(64.dp)
                    .testTag("${testTagPrefix}_input")
            )
            IconButton(
                onClick = { onValueChange((value + 1).coerceAtMost(9999)) },
                enabled = enabled,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_inc")
            ) {
                Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Tambah $label", "Increase $label"), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OpnameSessionCard(
    session: StockOpnameSession,
    canDeleteDraft: Boolean,
    onOpenSession: (StockOpnameSession) -> Unit,
    onDeleteDraft: (StockOpnameSession) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isDraft = session.sessionStatus == OpnameSessionStatus.DRAFT
    val progress = if (session.totalItems > 0) {
        (session.checkedItems.toFloat() / session.totalItems.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val statusVariant = if (isDraft) BadgeVariant.WARNING else BadgeVariant.SUCCESS

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clickable { onOpenSession(session) }
            .padding(14.dp)
            .testTag("card_opname_session_${session.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = session.title,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = listOf(session.labName.ifBlank { session.labId }, session.periodLabel)
                        .filter { it.isNotBlank() }
                        .joinToString(" • "),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
            }
            SimlabStatusBadge(text = session.sessionStatus.labelFor(lang), variant = statusVariant)
        }

        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = if (isDraft) TealDark else Color(0xFF10B981)
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = SimlabStrings.pick(
                    lang,
                    "Dicek: ${session.checkedItems}/${session.totalItems} aset",
                    "Checked: ${session.checkedItems}/${session.totalItems} assets"
                ),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (session.discrepancyItems > 0) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "• ${session.discrepancyItems} penyesuaian",
                        "• ${session.discrepancyItems} adjustments"
                    ),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD97706)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isDraft) {
                    val creator = session.createdByName.ifBlank { SimlabStrings.pick(lang, "Petugas Lab", "Lab Staff") }
                    SimlabStrings.pick(lang, "Dibuat oleh $creator", "Created by $creator")
                } else {
                    val finalizer = session.finalizedByName.ifBlank { session.createdByName }
                    SimlabStrings.pick(lang, "Difinalisasi oleh $finalizer", "Finalized by $finalizer")
                },
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            if (isDraft && canDeleteDraft) {
                IconButton(
                    onClick = { onDeleteDraft(session) },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("btn_delete_opname_${session.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = SimlabStrings.pick(lang, "Hapus Draft Opname", "Delete Opname Draft"),
                        tint = Color(0xFFEF4444),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun OpnameChecklistItemCard(
    item: StockOpnameItem,
    isEditable: Boolean,
    onClick: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val badgeVariant = when (item.itemStatus) {
        OpnameItemCheckStatus.PENDING -> BadgeVariant.NEUTRAL
        OpnameItemCheckStatus.MATCH -> BadgeVariant.SUCCESS
        OpnameItemCheckStatus.ADJUSTED -> BadgeVariant.WARNING
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("card_opname_item_${item.assetId}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text(
                    text = item.assetName,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.assetCode,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (item.scannedViaQr) {
                        Icon(
                            imageVector = Icons.Default.QrCode2,
                            contentDescription = SimlabStrings.pick(lang, "Diverifikasi via QR", "Verified via QR"),
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
            SimlabStatusBadge(text = item.itemStatus.labelFor(lang), variant = badgeVariant)
        }

        Text(
            text = SimlabStrings.pick(
                lang,
                "Sistem: ${item.systemTotalStock} (B:${item.systemGoodCount} RR:${item.systemMinorCount} RB:${item.systemHeavyCount} H:${item.systemLostCount})",
                "System: ${item.systemTotalStock} (G:${item.systemGoodCount} M:${item.systemMinorCount} H:${item.systemHeavyCount} L:${item.systemLostCount})"
            ),
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = SimlabStrings.pick(
                lang,
                "Fisik: ${item.physicalTotalStock} (B:${item.physicalGoodCount} RR:${item.physicalMinorCount} RB:${item.physicalHeavyCount} H:${item.physicalLostCount})",
                "Physical: ${item.physicalTotalStock} (G:${item.physicalGoodCount} M:${item.physicalMinorCount} H:${item.physicalHeavyCount} L:${item.physicalLostCount})"
            ),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (item.hasAnyBreakdownDifference) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurface
        )
        if (item.notes.isNotBlank()) {
            Text(
                text = SimlabStrings.pick(lang, "Catatan: ${item.notes}", "Notes: ${item.notes}"),
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (isEditable) {
            Text(
                text = SimlabStrings.pick(lang, "Ketuk untuk perbarui hitung fisik", "Tap to update physical count"),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
fun OpnameSessionItemsDataTable(
    items: List<StockOpnameItem>,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onItemClick: (StockOpnameItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val scrollState = rememberScrollState()
    val wScale = if (isWideMode) 1.25f else 1f
    val colCode = 115.dp * wScale
    val colName = 200.dp * wScale
    val colSys = 165.dp * wScale
    val colPhys = 165.dp * wScale
    val colDiff = 80.dp * wScale
    val colStatus = 120.dp * wScale
    val colQr = 85.dp * wScale
    val colNotes = 190.dp * wScale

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
                TableHeaderCell(SimlabStrings.pick(lang, "KODE", "CODE"), colCode)
                TableHeaderCell(SimlabStrings.pick(lang, "NAMA ASET", "ASSET NAME"), colName)
                TableHeaderCell(SimlabStrings.pick(lang, "SISTEM (B/RR/RB/H)", "SYSTEM (G/M/H/L)"), colSys)
                TableHeaderCell(SimlabStrings.pick(lang, "FISIK (B/RR/RB/H)", "PHYSICAL (G/M/H/L)"), colPhys)
                TableHeaderCell(SimlabStrings.pick(lang, "SELISIH", "VARIANCE"), colDiff)
                TableHeaderCell("STATUS", colStatus)
                TableHeaderCell(SimlabStrings.pick(lang, "METODE", "METHOD"), colQr)
                TableHeaderCell(SimlabStrings.pick(lang, "CATATAN", "NOTES"), colNotes)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            val tableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(state = tableListState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(
                    items = items,
                    key = { _, it -> it.assetId.ifBlank { it.id } },
                    contentType = { _, _ -> "opname_item_table_row" }
                ) { idx, item ->
                    val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f) else Color.Transparent
                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .clickable { onItemClick(item) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.assetCode, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(colCode))
                        Text(item.assetName, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(colName))
                        Text("${item.systemTotalStock} (${item.systemGoodCount}/${item.systemMinorCount}/${item.systemHeavyCount}/${item.systemLostCount})", fontSize = 11.sp, modifier = Modifier.width(colSys))
                        Text("${item.physicalTotalStock} (${item.physicalGoodCount}/${item.physicalMinorCount}/${item.physicalHeavyCount}/${item.physicalLostCount})", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.width(colPhys))
                        val diffLabel = when {
                            item.unitDifference > 0 -> "+${item.unitDifference}"
                            else -> item.unitDifference.toString()
                        }
                        Text(
                            text = diffLabel,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (item.unitDifference != 0) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(colDiff)
                        )
                        Box(modifier = Modifier.width(colStatus)) {
                            SimlabStatusBadge(
                                text = item.itemStatus.labelFor(lang),
                                variant = when (item.itemStatus) {
                                    OpnameItemCheckStatus.PENDING -> BadgeVariant.NEUTRAL
                                    OpnameItemCheckStatus.MATCH -> BadgeVariant.SUCCESS
                                    OpnameItemCheckStatus.ADJUSTED -> BadgeVariant.WARNING
                                }
                            )
                        }
                        Text(
                            text = if (item.scannedViaQr) SimlabStrings.pick(lang, "Scan QR", "QR Scan") else "Manual",
                            fontSize = 11.sp,
                            color = if (item.scannedViaQr) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = if (item.scannedViaQr) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.width(colQr)
                        )
                        Text(
                            text = item.notes.ifBlank { "-" },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colNotes)
                        )
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                }
                item { Spacer(modifier = Modifier.height(if (isFocusMode) 16.dp else 40.dp)) }
            }
        }
    }
}

@Composable
fun OpnameSessionsDataTable(
    sessions: List<StockOpnameSession>,
    labs: List<Lab>,
    userProfile: UserProfile?,
    canOperate: Boolean,
    isWideMode: Boolean = false,
    isFocusMode: Boolean = false,
    onOpenSession: (StockOpnameSession) -> Unit,
    onDeleteDraft: (StockOpnameSession) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val scrollState = rememberScrollState()
    val wScale = if (isWideMode) 1.22f else 1f
    val colTitle = 210.dp * wScale
    val colLab = 120.dp * wScale
    val colPeriod = 140.dp * wScale
    val colProgress = 120.dp * wScale
    val colAdjust = 110.dp * wScale
    val colStatus = 120.dp * wScale
    val colActor = 155.dp * wScale
    val colActions = if (canOperate) 84.dp else 0.dp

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
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell(SimlabStrings.pick(lang, "JUDUL SESI", "SESSION TITLE"), colTitle)
                TableHeaderCell(SimlabStrings.pick(lang, "RUANG LAB", "LAB ROOM"), colLab)
                TableHeaderCell(SimlabStrings.pick(lang, "PERIODE", "PERIOD"), colPeriod)
                TableHeaderCell(SimlabStrings.pick(lang, "DICEK", "CHECKED"), colProgress)
                TableHeaderCell(SimlabStrings.pick(lang, "SELISIH", "ADJUSTMENTS"), colAdjust)
                TableHeaderCell("STATUS", colStatus)
                TableHeaderCell(SimlabStrings.pick(lang, "PETUGAS", "STAFF"), colActor)
                if (canOperate) {
                    TableHeaderCell(SimlabStrings.pick(lang, "AKSI", "ACTIONS"), colActions)
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            val sessionsTableListState = rememberSimlabLookaheadLazyListState()
            LazyColumn(
                state = sessionsTableListState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("opname_sessions_data_table")
            ) {
                itemsIndexed(
                    items = sessions,
                    key = { _, it -> it.id },
                    contentType = { _, _ -> "opname_session_table_row" }
                ) { idx, session ->
                    val rowBg = if (idx % 2 == 1) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f) else Color.Transparent
                    val isDraft = session.sessionStatus == OpnameSessionStatus.DRAFT
                    val canDeleteDraft = isDraft && canOperate &&
                        com.example.domain.shared.AccessPolicy.canOperateLab(userProfile, session.labId, labs)

                    Row(
                        modifier = Modifier
                            .background(rowBg)
                            .clickable { onOpenSession(session) }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("row_opname_session_${session.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = session.title,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colTitle).padding(end = 8.dp)
                        )
                        Text(
                            text = session.labName.ifBlank { session.labId },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colLab).padding(end = 6.dp)
                        )
                        Text(
                            text = session.periodLabel.ifBlank { "-" },
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colPeriod).padding(end = 6.dp)
                        )
                        Text(
                            text = "${session.checkedItems}/${session.totalItems}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.width(colProgress)
                        )
                        Text(
                            text = if (session.discrepancyItems > 0) "${session.discrepancyItems}" else "0",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (session.discrepancyItems > 0) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(colAdjust)
                        )
                        Box(modifier = Modifier.width(colStatus)) {
                            SimlabStatusBadge(
                                text = session.sessionStatus.labelFor(lang),
                                variant = if (isDraft) BadgeVariant.WARNING else BadgeVariant.SUCCESS
                            )
                        }
                        Text(
                            text = if (isDraft) session.createdByName.ifBlank { "-" } else session.finalizedByName.ifBlank { session.createdByName },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.width(colActor).padding(end = 6.dp)
                        )
                        if (canOperate) {
                            Box(modifier = Modifier.width(colActions), contentAlignment = Alignment.CenterStart) {
                                if (canDeleteDraft) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0x18EF4444))
                                            .clickable { onDeleteDraft(session) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = SimlabStrings.pick(lang, "Hapus Draft Opname", "Delete Opname Draft"),
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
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

