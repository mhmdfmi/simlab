package com.example.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.QrLabelPreset
import com.example.data.repository.governance.SystemNumberingQrPolicy
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.launch

@Composable
fun SystemNumberingQrPolicyScreen(
    currentUserProfile: UserProfile?,
    numberingQrPolicy: SystemNumberingQrPolicy,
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
                    "Akses ditolak. Pengaturan format kode & QR hanya untuk Creator Web Permanen.",
                    "Access denied. Asset code & QR preset settings are restricted to Permanent Creator Web."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    var assetPrefix by remember(numberingQrPolicy.assetCodePrefix) { mutableStateOf(numberingQrPolicy.assetCodePrefix) }
    var loanPrefix by remember(numberingQrPolicy.loanCodePrefix) { mutableStateOf(numberingQrPolicy.loanCodePrefix) }
    var bookingPrefix by remember(numberingQrPolicy.bookingCodePrefix) { mutableStateOf(numberingQrPolicy.bookingCodePrefix) }
    var selectedPreset by remember(numberingQrPolicy.defaultQrPreset) {
        mutableStateOf(numberingQrPolicy.resolvedQrPreset)
    }
    var showSchoolLogo by remember(numberingQrPolicy.showSchoolLogoOnQr) { mutableStateOf(numberingQrPolicy.showSchoolLogoOnQr) }
    var showConditionBadge by remember(numberingQrPolicy.showConditionBadgeOnQr) { mutableStateOf(numberingQrPolicy.showConditionBadgeOnQr) }
    var isSaving by remember { mutableStateOf(false) }

    val cleanAssetPrefix = SystemPoliciesRepository.sanitizePrefix(assetPrefix, "AST")
    val cleanLoanPrefix = SystemPoliciesRepository.sanitizePrefix(loanPrefix, "PNJ")
    val cleanBookingPrefix = SystemPoliciesRepository.sanitizePrefix(bookingPrefix, "BKG")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = localizedText("Format Kode & Label QR", "Asset Code & QR Preset"),
            subtitle = localizedText(
                "Standarisasi awalan kode otomatis aset & tata letak cetak label A4",
                "Standardize automatic asset code prefixes & A4 QR print grid layout"
            ),
            leadingIcon = Icons.Default.QrCode2,
            trailingContent = {
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
        )

        // Live Code Format Preview
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(primary.copy(alpha = 0.08f))
                .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = localizedText("Pratinjau Format Penomoran", "Code Format Preview"),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = primary
            )
            Text(
                text = localizedText(
                    "Aset: $cleanAssetPrefix-TKJ1-001 • Pinjam: $cleanLoanPrefix-001 • Lab: $cleanBookingPrefix-001",
                    "Asset: $cleanAssetPrefix-TKJ1-001 • Loan: $cleanLoanPrefix-001 • Lab: $cleanBookingPrefix-001"
                ),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        // Code Prefix Inputs
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = localizedText("Awalan Kode Otomatis (Maks 6 Alfanumerik)", "Automatic Code Prefixes (Max 6 Alphanumeric)"),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = assetPrefix,
                onValueChange = { assetPrefix = it.uppercase().filter(Char::isLetterOrDigit).take(6) },
                label = { Text(localizedText("Prefix Kode Aset (Default: AST)", "Asset Code Prefix (Default: AST)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_prefix_asset")
            )
            OutlinedTextField(
                value = loanPrefix,
                onValueChange = { loanPrefix = it.uppercase().filter(Char::isLetterOrDigit).take(6) },
                label = { Text(localizedText("Prefix Peminjaman Alat (Default: PNJ)", "Equipment Loan Prefix (Default: PNJ)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_prefix_loan")
            )
            OutlinedTextField(
                value = bookingPrefix,
                onValueChange = { bookingPrefix = it.uppercase().filter(Char::isLetterOrDigit).take(6) },
                label = { Text(localizedText("Prefix Booking Lab (Default: BKG)", "Lab Booking Prefix (Default: BKG)")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_prefix_booking")
            )
        }

        // QR Layout Preset Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = localizedText("Ukuran Grid Label QR A4 Default", "Default A4 QR Label Grid Size"),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            QrLabelPreset.entries.forEach { preset ->
                val isSelected = selectedPreset == preset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.background)
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            haptic(HapticFeedbackType.TextHandleMove)
                            selectedPreset = preset
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("preset_qr_${preset.code.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = preset.localizedLabel(lang),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isSelected) primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${preset.columns} kolom × ${preset.rows} baris per halaman A4",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSelected) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Tampilkan Logo Sekolah pada Header Label", "Show School Logo on Label Header"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Menyematkan logo sekolah resmi pada pita atas setiap stiker QR",
                            "Embeds the official school logo on each QR sticker header bar"
                        ),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showSchoolLogo,
                    onCheckedChange = { showSchoolLogo = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_qr_show_logo")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Tampilkan Status Kondisi pada Label", "Show Asset Condition Footer on Label"),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Menampilkan ringkasan status aktif/perawatan di bawah stiker QR",
                            "Displays active/maintenance status summary at the bottom of QR stickers"
                        ),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = showConditionBadge,
                    onCheckedChange = { showConditionBadge = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_qr_show_condition")
                )
            }
        }

        Button(
            onClick = {
                haptic(HapticFeedbackType.LongPress)
                val next = SystemNumberingQrPolicy(
                    assetCodePrefix = cleanAssetPrefix,
                    loanCodePrefix = cleanLoanPrefix,
                    bookingCodePrefix = cleanBookingPrefix,
                    defaultQrPreset = selectedPreset.code,
                    showSchoolLogoOnQr = showSchoolLogo,
                    showConditionBadgeOnQr = showConditionBadge,
                    updatedByName = currentUserProfile.name
                )
                coroutineScope.launch {
                    isSaving = true
                    val res = systemPoliciesRepository.updateNumberingQrPolicy(
                        policy = next,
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
                            action = "UPDATE_NUMBERING_QR_POLICY",
                            entityType = "SYSTEM_CONFIG",
                            entityId = "numbering_qr_policy",
                            labId = "GLOBAL",
                            details = "Mengatur prefix ${saved.assetCodePrefix}/${saved.loanCodePrefix}/${saved.bookingCodePrefix} & preset QR ${saved.defaultQrPreset}"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Format kode & label QR disimpan!", "Code format & QR policy saved!"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan pengaturan.", "Failed to save settings."),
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
                .testTag("btn_save_numbering_qr_policy")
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
