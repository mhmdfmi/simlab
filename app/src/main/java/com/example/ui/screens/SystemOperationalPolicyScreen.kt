package com.example.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.LabHoliday
import com.example.data.repository.SystemOperationalPolicy
import com.example.data.repository.SystemPoliciesRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

@Composable
fun SystemOperationalPolicyScreen(
    currentUserProfile: UserProfile?,
    operationalPolicy: SystemOperationalPolicy,
    systemPoliciesRepository: SystemPoliciesRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val haptic = rememberAppHaptic()
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    if (currentUserProfile?.isPermanentCreatorWeb != true) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                text = localizedText(
                    "Akses ditolak. Pengaturan kebijakan hanya untuk Creator Web Permanen.",
                    "Access denied. Policy configuration is restricted to Permanent Creator Web."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    var maxLoanDaysText by remember(operationalPolicy.maxLoanDurationDays) {
        mutableStateOf(operationalPolicy.maxLoanDurationDays.toString())
    }
    var minStockText by remember(operationalPolicy.defaultConsumableMinStock) {
        mutableStateOf(operationalPolicy.defaultConsumableMinStock.toString())
    }
    var requireApproval by remember(operationalPolicy.requireApprovalForLoans) {
        mutableStateOf(operationalPolicy.requireApprovalForLoans)
    }
    var autoApproveSameDay by remember(operationalPolicy.autoApproveSameDayLoans) {
        mutableStateOf(operationalPolicy.autoApproveSameDayLoans)
    }
    var holidays by remember(operationalPolicy.holidays) {
        mutableStateOf(operationalPolicy.holidays)
    }

    var newHolidayDate by remember { mutableStateOf("") }
    var newHolidayLabel by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    fun openHolidayDatePicker() {
        val cal = Calendar.getInstance()
        DatePickerDialog(
            context,
            { _, year, month, day ->
                newHolidayDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day)
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = localizedText("Kebijakan Pinjam & Libur Lab", "Loan Policy & Lab Holidays"),
            subtitle = localizedText(
                "Batas durasi peminjaman, persetujuan, stok minimal BHP, & kalender libur",
                "Max loan duration, approval rules, default consumable threshold, & holidays"
            ),
            leadingIcon = Icons.Default.EventBusy,
            trailingContent = {
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = localizedText("Aturan Peminjaman & Stok Default", "Loan & Default Stock Rules"),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = maxLoanDaysText,
                onValueChange = { if (it.length <= 2 && it.all(Char::isDigit)) maxLoanDaysText = it },
                label = { Text(localizedText("Durasi Peminjaman Maksimal (1–30 Hari)", "Max Loan Duration (1–30 Days)")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("input_policy_max_loan_days")
            )

            OutlinedTextField(
                value = minStockText,
                onValueChange = { if (it.length <= 3 && it.all(Char::isDigit)) minStockText = it },
                label = { Text(localizedText("Batas Minimum Default BHP (0–500)", "Default Consumable Min Stock (0–500)")) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth().testTag("input_policy_default_min_stock")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Wajib Persetujuan Kepala Lab/Kaprog", "Require Approval for Loans"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Peminjaman ruang & alat memerlukan verifikasi admin lab",
                            "Lab & equipment bookings require lab admin confirmation"
                        ),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = requireApproval,
                    onCheckedChange = { requireApproval = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_policy_require_approval")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Otomatis Setujui Pinjaman Hari yang Sama", "Auto-Approve Same-Day Loans"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Khusus peminjaman singkat yang selesai pada hari yang sama",
                            "Applies to short loans returned within the same day"
                        ),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoApproveSameDay,
                    onCheckedChange = { autoApproveSameDay = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_policy_auto_same_day")
                )
            }
        }

        // Lab Holidays Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = localizedText("Kalender Hari Libur Lab", "Lab Holidays Calendar"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SimlabStatusBadge(text = "${holidays.size}/60", variant = BadgeVariant.INFO)
            }

            Text(
                text = localizedText(
                    "Tanggal yang didaftarkan akan memblokir booking lab pada hari libur dan otomatis diikuti Jam Tenang notifikasi.",
                    "Registered dates block lab bookings on holidays and sync with Notification Quiet Hours."
                ),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newHolidayDate,
                    onValueChange = { newHolidayDate = it.take(10) },
                    label = { Text("YYYY-MM-DD", fontSize = 11.5.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("input_holiday_date")
                )
                OutlinedButton(
                    onClick = { openHolidayDatePicker() },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 52.dp).testTag("btn_pick_holiday_date")
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = localizedText("Pilih Tanggal", "Pick Date"), modifier = Modifier.size(18.dp))
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = newHolidayLabel,
                    onValueChange = { newHolidayLabel = it.take(80) },
                    label = { Text(localizedText("Keterangan Hari Libur", "Holiday Label"), fontSize = 11.5.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("input_holiday_label")
                )
                Button(
                    onClick = {
                        val cleanDate = newHolidayDate.trim()
                        val cleanLabel = newHolidayLabel.trim()
                        if (!Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(cleanDate) || cleanLabel.isBlank()) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Isi tanggal (YYYY-MM-DD) & nama hari libur.", "Enter valid YYYY-MM-DD date & holiday label."),
                                Toast.LENGTH_SHORT
                            ).show()
                            return@Button
                        }
                        holidays = (holidays.filterNot { it.dateIso == cleanDate } + LabHoliday(cleanDate, cleanLabel))
                            .sortedBy { it.dateIso }
                            .take(60)
                        newHolidayDate = ""
                        newHolidayLabel = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 52.dp).testTag("btn_add_holiday")
                ) {
                    Icon(Icons.Default.Add, contentDescription = localizedText("Tambah Libur", "Add Holiday"), modifier = Modifier.size(18.dp))
                }
            }

            if (holidays.isEmpty()) {
                Text(
                    text = localizedText("Belum ada hari libur lab terdaftar.", "No lab holidays registered yet."),
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                holidays.forEachIndexed { idx, h ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(h.dateIso, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primary)
                            Text(h.label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(
                            onClick = { holidays = holidays.filterNot { it.dateIso == h.dateIso } },
                            modifier = Modifier.size(48.dp).testTag("btn_remove_holiday_${h.dateIso}")
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = localizedText("Hapus Libur", "Delete Holiday"),
                                tint = Color(0xFFDC2626)
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = {
                haptic(HapticFeedbackType.LongPress)
                val maxDays = (maxLoanDaysText.toIntOrNull() ?: 7).coerceIn(1, 30)
                val minStock = (minStockText.toIntOrNull() ?: 5).coerceIn(0, 500)
                val nextPolicy = SystemOperationalPolicy(
                    maxLoanDurationDays = maxDays,
                    requireApprovalForLoans = requireApproval,
                    autoApproveSameDayLoans = autoApproveSameDay,
                    defaultConsumableMinStock = minStock,
                    holidays = holidays,
                    updatedByName = currentUserProfile.name
                )
                coroutineScope.launch {
                    isSaving = true
                    val res = systemPoliciesRepository.updateOperationalPolicy(
                        policy = nextPolicy,
                        actorId = currentUserProfile.id,
                        actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                        context = context
                    )
                    isSaving = false
                    res.onSuccess { saved ->
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = "UPDATE_OPERATIONAL_POLICY",
                            entityType = "SYSTEM_CONFIG",
                            entityId = "operational_policy",
                            labId = "GLOBAL",
                            details = "Memperbarui kebijakan pinjam maks ${saved.maxLoanDurationDays} hari, min BHP ${saved.defaultConsumableMinStock}, & ${saved.holidays.size} hari libur"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Kebijakan operasional disimpan!", "Operational policy saved!"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan kebijakan.", "Failed to save policy."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_save_operational_policy")
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = onPrimary, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(SimlabStrings.save(lang), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
