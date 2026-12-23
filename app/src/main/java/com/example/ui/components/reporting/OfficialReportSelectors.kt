package com.example.ui.components.reporting

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.procurement.ProcurementRequest
import com.example.data.repository.shared.AppLanguage
import com.example.report.shared.OperationalReportScaffold
import com.example.report.shared.ReportFileHelper
import com.example.report.shared.ReportPalette
import com.example.report.shared.ReportType
import com.example.report.shared.ResolvedSigner
import com.example.report.shared.SignerKey
import com.example.report.shared.SignerMode
import com.example.report.shared.SignerOption
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.StatusAmberBg
import com.example.ui.theme.StatusAmberText
import com.example.ui.theme.StatusGreenBg
import com.example.ui.theme.StatusGreenText
import com.example.ui.theme.labelFor
import com.example.util.ScheduleTimeUtils
import com.example.ui.components.shared.PickerTriggerField

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportTypeSelectorSection(
    selectedType: ReportType,
    isGenerating: Boolean,
    supportsType: (ReportType) -> Boolean,
    lang: AppLanguage,
    onSelectType: (ReportType) -> Unit
) {
    Text(
        text = SimlabStrings.pick(lang, "Jenis Dokumen", "Document Type"),
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        (ReportType.INDIVIDUAL_TYPES + ReportType.COMBINED)
            .filter(supportsType)
            .forEach { type ->
                val label = if (lang == AppLanguage.ENGLISH) type.titleEn() else type.titleId()
                FilterChip(
                    selected = selectedType == type,
                    onClick = { if (!isGenerating) onSelectType(type) },
                    label = { Text(label, fontSize = 11.5.sp) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_report_type_${type.code.lowercase()}")
                )
            }
    }
}

@Composable
internal fun CombinedReportSectionsSelector(
    availableTypes: List<ReportType>,
    selectedTypes: Set<ReportType>,
    hasProcurementRequests: Boolean,
    isGenerating: Boolean,
    lang: AppLanguage,
    onToggleType: (ReportType) -> Unit,
    onToggleAll: () -> Unit
) {
    val selectable = remember(availableTypes, hasProcurementRequests) {
        availableTypes.filter { it != ReportType.PROCUREMENT || hasProcurementRequests }
    }
    val allSelected = selectable.isNotEmpty() && selectable.all { it in selectedTypes }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = SimlabStrings.pick(
                lang,
                "Pilih Laporan untuk Digabungkan (${selectedTypes.size})",
                "Select Reports to Combine (${selectedTypes.size})"
            ),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
        TextButton(
            enabled = !isGenerating && selectable.isNotEmpty(),
            onClick = onToggleAll,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("btn_combined_select_all")
        ) {
            Text(
                text = if (allSelected) {
                    SimlabStrings.pick(lang, "Hapus Semua", "Clear All")
                } else {
                    SimlabStrings.pick(lang, "Pilih Semua", "Select All")
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f))
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        availableTypes.forEach { type ->
            val enabled = !isGenerating && (type != ReportType.PROCUREMENT || hasProcurementRequests)
            val checked = type in selectedTypes
            val label = if (lang == AppLanguage.ENGLISH) type.titleEn() else type.titleId()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = enabled) { onToggleType(type) }
                    .testTag("chk_combined_${type.code.lowercase()}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = checked,
                    enabled = enabled,
                    onCheckedChange = { if (enabled) onToggleType(type) }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (type == ReportType.PROCUREMENT && !hasProcurementRequests) {
                        Text(
                            text = SimlabStrings.pick(lang, "Belum ada data pengajuan tersedia.", "No procurement requests available."),
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReportLabScopeSelector(
    operableLabs: List<Lab>,
    selectedLabCode: String,
    allowAllScope: Boolean,
    isGenerating: Boolean,
    lang: AppLanguage,
    onSelectLabCode: (String) -> Unit
) {
    Text(
        text = SimlabStrings.pick(lang, "Cakupan Laboratorium", "Laboratory Scope"),
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold
    )
    if (operableLabs.isEmpty()) {
        Text(
            text = SimlabStrings.pick(
                lang,
                "Tidak ada laboratorium dalam akses Anda.",
                "No laboratories in your scope."
            ),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.error
        )
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (allowAllScope && operableLabs.size > 1) {
                FilterChip(
                    selected = selectedLabCode.isBlank() || selectedLabCode.equals("ALL", ignoreCase = true),
                    onClick = { if (!isGenerating) onSelectLabCode("ALL") },
                    label = {
                        Text(
                            SimlabStrings.pick(lang, "Semua Lab dalam Cakupan", "All Scoped Labs"),
                            fontSize = 12.sp
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_report_lab_ALL")
                )
            }
            operableLabs.forEach { lab ->
                FilterChip(
                    selected = lab.code.equals(selectedLabCode, ignoreCase = true),
                    onClick = { if (!isGenerating) onSelectLabCode(lab.code) },
                    label = { Text("${lab.name} (${lab.code})", fontSize = 12.sp) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_report_lab_${lab.code}")
                )
            }
        }
    }
}

@Composable
internal fun ReportMonthYearSelector(
    selectedMonth: Int,
    selectedYear: Int,
    isGenerating: Boolean,
    lang: AppLanguage,
    onMonthChange: (Int) -> Unit,
    onYearChange: (Int) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = SimlabStrings.pick(lang, "Bulan & Tahun Perawatan", "Maintenance Month & Year"),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                enabled = !isGenerating && selectedYear > 2020,
                onClick = { onYearChange(selectedYear - 1) },
                modifier = Modifier.testTag("btn_maint_prev_year")
            ) {
                Icon(Icons.Default.Remove, contentDescription = SimlabStrings.pick(lang, "Tahun Sebelumnya", "Previous Year"))
            }
            Text(
                text = selectedYear.toString(),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            IconButton(
                enabled = !isGenerating && selectedYear < 2040,
                onClick = { onYearChange(selectedYear + 1) },
                modifier = Modifier.testTag("btn_maint_next_year")
            ) {
                Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Tahun Berikutnya", "Next Year"))
            }
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        (1..12).forEach { m ->
            FilterChip(
                selected = selectedMonth == m,
                onClick = { if (!isGenerating) onMonthChange(m) },
                label = { Text(OperationalReportScaffold.monthNameId(m).take(3), fontSize = 12.sp) },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("chip_maint_month_$m")
            )
        }
    }
}

@Composable
internal fun ReportDateRangeSelector(
    startDateIso: String,
    endDateIso: String,
    isSemesterConstrained: Boolean,
    rangeError: String?,
    todayIso: String,
    isGenerating: Boolean,
    lang: AppLanguage,
    onApplyPresetRange: (startIso: String, endIso: String) -> Unit,
    onPickStartDate: () -> Unit,
    onPickEndDate: () -> Unit
) {
    val currentYear = remember(todayIso) { ScheduleTimeUtils.yearMonthFromIsoDate(todayIso).first }
    val oddStart = "%04d-07-01".format(currentYear)
    val evenStart = "%04d-01-01".format(currentYear)

    Text(
        text = if (isSemesterConstrained) {
            SimlabStrings.pick(lang, "Periode Laporan (Maks. 1 Semester / 6 Bln)", "Report Period (Max 1 Semester / 6 Mo)")
        } else {
            SimlabStrings.pick(lang, "Periode Laporan Global", "Global Report Period")
        },
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilterChip(
            selected = false,
            onClick = {
                if (!isGenerating) {
                    val cal = java.util.Calendar.getInstance()
                    cal.add(java.util.Calendar.DAY_OF_YEAR, -29)
                    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                    onApplyPresetRange(fmt.format(cal.time), todayIso)
                }
            },
            label = { Text(SimlabStrings.pick(lang, "30 Hari Terakhir", "Last 30 Days"), fontSize = 11.5.sp) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("chip_period_preset_30d")
        )
        FilterChip(
            selected = startDateIso == oddStart || startDateIso == "%04d-07-01".format(currentYear - 1),
            onClick = {
                if (!isGenerating) {
                    var s = oddStart
                    var e = minOf(todayIso, "%04d-12-31".format(currentYear))
                    if (e < s) {
                        s = "%04d-07-01".format(currentYear - 1)
                        e = "%04d-12-31".format(currentYear - 1)
                    }
                    onApplyPresetRange(s, e)
                }
            },
            label = { Text(SimlabStrings.pick(lang, "Semester Ganjil", "Odd Semester"), fontSize = 11.5.sp) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("chip_period_preset_ganjil")
        )
        FilterChip(
            selected = startDateIso == evenStart,
            onClick = {
                if (!isGenerating) {
                    onApplyPresetRange(evenStart, minOf(todayIso, "%04d-06-30".format(currentYear)))
                }
            },
            label = { Text(SimlabStrings.pick(lang, "Semester Genap", "Even Semester"), fontSize = 11.5.sp) },
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("chip_period_preset_genap")
        )
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PickerTriggerField(
            label = SimlabStrings.pick(lang, "Tanggal Mulai", "Start Date"),
            valueText = ScheduleTimeUtils.formatIndonesianDate(startDateIso),
            icon = Icons.Default.DateRange,
            onClick = { if (!isGenerating) onPickStartDate() },
            modifier = Modifier
                .weight(1f)
                .testTag("btn_report_start_date")
        )
        PickerTriggerField(
            label = SimlabStrings.pick(lang, "Tanggal Selesai", "End Date"),
            valueText = ScheduleTimeUtils.formatIndonesianDate(endDateIso),
            icon = Icons.Default.DateRange,
            onClick = { if (!isGenerating) onPickEndDate() },
            modifier = Modifier
                .weight(1f)
                .testTag("btn_report_end_date")
        )
    }

    if (rangeError != null) {
        Text(
            text = rangeError,
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.error,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
internal fun ReportProcurementRequestSelector(
    requests: List<ProcurementRequest>,
    activeRequest: ProcurementRequest?,
    canSwitchRequest: Boolean,
    isGenerating: Boolean,
    lang: AppLanguage,
    onSelectRequest: (ProcurementRequest) -> Unit
) {
    Text(
        text = SimlabStrings.pick(lang, "Pengajuan Terpilih", "Selected Request"),
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Bold
    )
    if (activeRequest == null) {
        Text(
            text = SimlabStrings.pick(
                lang,
                "Belum ada pengajuan yang dapat dicetak.",
                "No procurement requests available to print."
            ),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.error
        )
        return
    }

    if (canSwitchRequest && requests.size > 1) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            requests.forEach { req ->
                FilterChip(
                    selected = req.id == activeRequest.id,
                    onClick = { if (!isGenerating) onSelectRequest(req) },
                    label = {
                        Text(
                            text = req.requestNo.ifBlank { req.title.take(18) },
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("chip_report_req_${req.id}")
                )
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "${activeRequest.requestNo} • ${activeRequest.statusEnum.labelFor(lang)}",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(text = activeRequest.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text(
            text = "${activeRequest.labName.ifBlank { activeRequest.labId }} • ${activeRequest.createdByName}",
            fontSize = 11.5.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun ReportSignerControlsSection(
    resolvedSigners: List<ResolvedSigner>,
    isLoadingSignatures: Boolean,
    isGenerating: Boolean,
    reduceMotion: Boolean,
    lang: AppLanguage,
    onUpdateOption: (SignerKey, (SignerOption) -> SignerOption) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = SimlabStrings.pick(lang, "Blok Tanda Tangan", "Signature Block"),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold
        )
        if (isLoadingSignatures) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
        }
    }

    resolvedSigners.forEach { signer ->
        val roleDisplay = when (signer.key) {
            SignerKey.PENGELOLA -> SimlabStrings.pick(lang, "Pengelola Lab", "Lab Staff")
            SignerKey.KEPALA_LAB -> SimlabStrings.pick(lang, "Kepala Lab", "Head of Lab")
            SignerKey.KAPROG -> SimlabStrings.pick(lang, "Kaprog", "Head of Program")
        }
        val cardAlpha by animateFloatAsState(
            targetValue = if (signer.enabled) 1f else 0.58f,
            animationSpec = tween(if (reduceMotion) 0 else 180),
            label = "signer_alpha_${signer.key.name}"
        )
        val switchLockedByDedup = signer.autoDisabledReason != null

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
                    shape = RoundedCornerShape(12.dp)
                )
                .padding(10.dp)
                .alpha(cardAlpha),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = roleDisplay, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                    Text(
                        text = signer.name.ifBlank { ReportPalette.EMPTY_NAME_PLACEHOLDER },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = signer.enabled,
                    enabled = !isGenerating && !switchLockedByDedup,
                    onCheckedChange = { checked ->
                        onUpdateOption(signer.key) { it.copy(enabled = checked) }
                    },
                    modifier = Modifier
                        .semantics { role = Role.Switch }
                        .testTag("switch_signer_${signer.key.name.lowercase()}")
                )
            }

            if (signer.autoDisabledReason != null) {
                Text(
                    text = signer.autoDisabledReason,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = signer.requestedMode == SignerMode.MANUAL,
                        enabled = signer.enabled && !isGenerating,
                        onClick = { onUpdateOption(signer.key) { it.copy(mode = SignerMode.MANUAL) } },
                        label = { Text(SimlabStrings.pick(lang, "Manual (Basah)", "Manual (Wet)"), fontSize = 11.5.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mode_manual_${signer.key.name.lowercase()}")
                    )
                    FilterChip(
                        selected = signer.requestedMode == SignerMode.DIGITAL,
                        enabled = signer.enabled && !isGenerating,
                        onClick = { onUpdateOption(signer.key) { it.copy(mode = SignerMode.DIGITAL) } },
                        label = { Text(SimlabStrings.pick(lang, "Digital (Gambar)", "Digital (Image)"), fontSize = 11.5.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("mode_digital_${signer.key.name.lowercase()}")
                    )
                }
            }

            if (signer.warning != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = StatusAmberText,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(text = signer.warning, fontSize = 11.sp, color = StatusAmberText)
                }
            }
        }
    }
}

@Composable
internal fun GeneratedReportResultView(
    artifact: GeneratedReportArtifact,
    context: Context,
    lang: AppLanguage,
    onOpenInAppViewer: () -> Unit,
    onSaveToDevice: () -> Unit,
    isBusy: Boolean = false
) {
    val externalViewers = remember(artifact.file.absolutePath, artifact.format) {
        ReportFileHelper.detectInstalledViewers(context, artifact.format, artifact.file)
    }
    val requestTag = remember(artifact.verificationCode, artifact.file.name) {
        if (artifact.verificationCode.isNotBlank()) "print_${artifact.verificationCode}" else "print_${artifact.file.name}"
    }
    val isActive = artifact.isConfirmedActive
    val proofSummary = remember(artifact, lang) {
        buildList {
            if (artifact.savedToDevice) add(SimlabStrings.pick(lang, "Tersimpan di perangkat", "Saved to device"))
            if (artifact.sharedConfirmed) add(SimlabStrings.pick(lang, "Terkonfirmasi dikirim", "Confirmed sent"))
            if (artifact.openedExternally) add(SimlabStrings.pick(lang, "Dibuka di aplikasi lain", "Opened externally"))
        }.joinToString(" • ")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = if (isActive) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            contentDescription = null,
            tint = if (isActive) StatusGreenText else StatusAmberText,
            modifier = Modifier.size(48.dp)
        )
        Text(
            text = if (isActive) {
                SimlabStrings.pick(lang, "Laporan Aktif & Terkonfirmasi", "Report Active & Confirmed")
            } else {
                SimlabStrings.pick(lang, "Laporan Siap (Menunggu Simpan / Kirim)", "Report Ready (Pending Save / Send)")
            },
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            textAlign = TextAlign.Center
        )
        Text(
            text = artifact.file.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center
        )
        Text(
            text = SimlabStrings.pick(
                lang,
                "No. Dokumen: ${artifact.docNo} • ${(artifact.file.length() / 1024L).coerceAtLeast(1)} KB",
                "Document No: ${artifact.docNo} • ${(artifact.file.length() / 1024L).coerceAtLeast(1)} KB"
            ),
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (artifact.verificationCode.isNotBlank()) {
            val boxBg = if (artifact.verificationRegistered && isActive) StatusGreenBg else StatusAmberBg
            val boxAccent = if (artifact.verificationRegistered && isActive) StatusGreenText else StatusAmberText
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(boxBg)
                    .border(
                        1.dp,
                        boxAccent.copy(alpha = 0.45f),
                        RoundedCornerShape(12.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = if (artifact.verificationRegistered && isActive) Icons.Default.VerifiedUser else Icons.Default.WarningAmber,
                            contentDescription = null,
                            tint = boxAccent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${if (isActive) "ACTIVE" else "PENDING"} • ${artifact.verificationCode}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = boxAccent,
                            modifier = Modifier.testTag("txt_generated_verification_code")
                        )
                    }
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("Kode Verifikasi SIMLAB", artifact.verificationCode))
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Kode verifikasi disalin", "Verification code copied"),
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.testTag("btn_copy_generated_verification_code")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = SimlabStrings.pick(lang, "Salin Kode Verifikasi", "Copy Verification Code"),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = when {
                        artifact.verificationError != null -> SimlabStrings.pick(
                            lang,
                            "Gagal mendaftarkan verifikasi ke server: ${artifact.verificationError}",
                            "Failed to register verification on server: ${artifact.verificationError}"
                        )
                        artifact.verificationRegistered && isActive -> buildString {
                            append(
                                SimlabStrings.pick(
                                    lang,
                                    "Kode verifikasi sudah AKTIF dan sah dipindai QR.",
                                    "Verification code is ACTIVE and valid for QR scanning."
                                )
                            )
                            if (proofSummary.isNotBlank()) {
                                append(" ($proofSummary")
                                if (artifact.deliveryTarget.isNotBlank()) append(" • ${artifact.deliveryTarget}")
                                append(")")
                            }
                        }
                        artifact.verificationRegistered && !isActive -> SimlabStrings.pick(
                            lang,
                            "Status masih PENDING. Simpan ke perangkat atau konfirmasi kirim/buka di aplikasi lain agar kode aktif. Jika keluar tanpa menyimpan, kode akan dihapus otomatis.",
                            "Status is PENDING. Save to device or confirm send/external open to activate this code. Exiting without saving deletes it."
                        )
                        else -> SimlabStrings.pick(
                            lang,
                            "QR verifikasi disematkan di dokumen.",
                            "Verification QR embedded in document."
                        )
                    },
                    fontSize = 10.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = if (externalViewers.isEmpty()) {
                SimlabStrings.pick(
                    lang,
                    "Pembaca internal SIMLAB siap membuka dokumen langsung (tidak ada aplikasi pembaca eksternal terdeteksi).",
                    "SIMLAB built-in reader is ready to open this document directly (no external viewer app detected)."
                )
            } else {
                val names = externalViewers.take(2).joinToString(", ") { it.appLabel } +
                    if (externalViewers.size > 2) " +${externalViewers.size - 2}" else ""
                SimlabStrings.pick(
                    lang,
                    "Dibuka langsung di aplikasi • ${externalViewers.size} aplikasi pembaca eksternal terdeteksi ($names).",
                    "Opens directly in-app • ${externalViewers.size} external viewer app(s) detected ($names)."
                )
            },
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag("txt_detected_external_viewers")
        )
        Button(
            enabled = !isBusy,
            onClick = onSaveToDevice,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_save_generated_report")
        ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(6.dp))
            Text(
                text = if (artifact.savedToDevice) {
                    SimlabStrings.pick(lang, "Simpan Ulang ke Perangkat", "Save Copy to Device")
                } else {
                    SimlabStrings.pick(lang, "Simpan ke Perangkat", "Save to Device")
                },
                fontWeight = FontWeight.Bold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                enabled = !isBusy,
                onClick = onOpenInAppViewer,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_open_generated_report")
            ) {
                Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(SimlabStrings.pick(lang, "Buka", "Open"), fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                enabled = !isBusy,
                onClick = {
                    ReportFileHelper.shareReport(
                        context = context,
                        file = artifact.file,
                        format = artifact.format,
                        subject = artifact.docNo,
                        language = lang,
                        verificationCode = artifact.verificationCode,
                        requestTag = requestTag
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("btn_share_generated_report")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                Text(SimlabStrings.pick(lang, "Bagikan", "Share"), fontWeight = FontWeight.Bold)
            }
        }
        if (externalViewers.isNotEmpty()) {
            OutlinedButton(
                enabled = !isBusy,
                onClick = {
                    ReportFileHelper.openInExternalViewer(
                        context = context,
                        file = artifact.file,
                        format = artifact.format,
                        targetPackageName = null,
                        language = lang,
                        verificationCode = artifact.verificationCode,
                        requestTag = requestTag
                    ).onFailure { err ->
                        Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_LONG).show()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_open_external_viewer")
            ) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(6.dp))
                val firstLabel = externalViewers.first().appLabel
                Text(
                    text = if (externalViewers.size == 1) {
                        SimlabStrings.pick(lang, "Buka di $firstLabel", "Open in $firstLabel")
                    } else {
                        SimlabStrings.pick(
                            lang,
                            "Buka di Aplikasi Lain (${externalViewers.size})",
                            "Open in External App (${externalViewers.size})"
                        )
                    },
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp
                )
            }
        }
    }
}
