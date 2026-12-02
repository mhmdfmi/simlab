package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.SystemPoliciesRepository
import com.example.data.repository.SystemReportSignatory
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.encodeSchoolLogoFromUri
import com.example.ui.components.rememberAsyncBase64ImageBitmap
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.launch

@Composable
fun SystemReportSignatoryScreen(
    currentUserProfile: UserProfile?,
    reportSignatory: SystemReportSignatory,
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
                    "Akses ditolak. Identitas penandatangan & stempel PDF hanya untuk Creator Web Permanen.",
                    "Access denied. Report signatory & stamp settings are restricted to Permanent Creator Web."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    var headName by remember(reportSignatory.headOfLabName) { mutableStateOf(reportSignatory.headOfLabName) }
    var headNip by remember(reportSignatory.headOfLabNip) { mutableStateOf(reportSignatory.headOfLabNip) }
    var headTitle by remember(reportSignatory.headOfLabTitle) { mutableStateOf(reportSignatory.headOfLabTitle) }
    var signCity by remember(reportSignatory.signLocationCity) { mutableStateOf(reportSignatory.signLocationCity) }
    var stampBase64 by remember(reportSignatory.stampImageBase64) { mutableStateOf(reportSignatory.stampImageBase64) }
    var includeInPdf by remember(reportSignatory.includeSignatoryInPdf) { mutableStateOf(reportSignatory.includeSignatoryInPdf) }
    var isProcessingStamp by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    val stampBitmap = rememberAsyncBase64ImageBitmap(stampBase64)

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val stampPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isProcessingStamp = true
                val encodedResult = encodeSchoolLogoFromUri(
                    context = context,
                    uri = uri,
                    maxDimensionPx = 420,
                    maxBase64Chars = SystemConfigRepository.MAX_LOGO_BASE64_CHARS
                )
                isProcessingStamp = false
                encodedResult
                    .onSuccess { encoded ->
                        stampBase64 = encoded
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gambar stempel siap disimpan.", "Stamp image ready to save."),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal memproses gambar stempel.", "Failed to process stamp image."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }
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
            title = localizedText("Kepala Lab & Stempel PDF", "Head of Lab & PDF Stamp"),
            subtitle = localizedText(
                "Blok tanda tangan resmi dan stempel pengesahan pada cetak PDF & label QR",
                "Official signature block and lab stamp rendered on printed PDF & QR label sheets"
            ),
            leadingIcon = Icons.Default.Verified,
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Sertakan Blok Tanda Tangan di PDF", "Include Signature Block in PDFs"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Otomatis tampil pada halaman terakhir hasil cetak PDF",
                            "Automatically appears on the bottom of the final printed PDF page"
                        ),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = includeInPdf,
                    onCheckedChange = { includeInPdf = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_include_signatory_pdf")
                )
            }

            OutlinedTextField(
                value = headTitle,
                onValueChange = { headTitle = it.take(80) },
                label = { Text(localizedText("Jabatan Penandatangan", "Signatory Title")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_title")
            )

            OutlinedTextField(
                value = headName,
                onValueChange = { headName = it.take(120) },
                label = { Text(localizedText("Nama Lengkap & Gelar Kepala Lab", "Full Name & Academic Titles")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_name")
            )

            OutlinedTextField(
                value = headNip,
                onValueChange = { headNip = it.take(50) },
                label = { Text(localizedText("NIP / NBM / NIY", "Employee ID / NIP / NBM")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_nip")
            )

            OutlinedTextField(
                value = signCity,
                onValueChange = { signCity = it.take(80) },
                label = { Text(localizedText("Kota / Lokasi Pengesahan", "Signing City / Location")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_signatory_city")
            )
        }

        // Stamp / Signature Image Upload Card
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
                text = localizedText("Gambar Stempel / Tanda Tangan Digital", "Digital Stamp / Signature Image"),
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.background)
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    if (stampBitmap != null) {
                        Image(
                            bitmap = stampBitmap,
                            contentDescription = localizedText("Pratinjau Stempel", "Stamp Preview"),
                            modifier = Modifier.fillMaxSize().padding(4.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Text(
                            text = localizedText("Kosong", "Empty"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = localizedText(
                        "Pilih PNG transparan atau foto stempel/paraf yang bersih untuk disematkan di footer PDF.",
                        "Pick a transparent PNG or clean stamp/signature image to render on PDF footers."
                    ),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        stampPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isProcessingStamp && !isSaving,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_pick_stamp_image")
                ) {
                    if (isProcessingStamp) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = primary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Upload, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(localizedText("Unggah Stempel", "Upload Stamp"), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = primary)
                    }
                }

                if (stampBase64.isNotBlank()) {
                    OutlinedButton(
                        onClick = { stampBase64 = "" },
                        enabled = !isProcessingStamp && !isSaving,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_clear_stamp_image")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.reset(lang), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Button(
            onClick = {
                haptic(HapticFeedbackType.LongPress)
                val next = SystemReportSignatory(
                    headOfLabName = headName.trim(),
                    headOfLabNip = headNip.trim(),
                    headOfLabTitle = headTitle.trim().ifBlank { "Kepala Laboratorium" },
                    signLocationCity = signCity.trim().ifBlank { "Cileungsi, Kab. Bogor" },
                    stampImageBase64 = stampBase64,
                    includeSignatoryInPdf = includeInPdf,
                    updatedByName = currentUserProfile.name
                )
                coroutineScope.launch {
                    isSaving = true
                    val res = systemPoliciesRepository.updateReportSignatory(
                        signatory = next,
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
                            action = "UPDATE_REPORT_SIGNATORY",
                            entityType = "SYSTEM_CONFIG",
                            entityId = "report_signatory",
                            labId = "GLOBAL",
                            details = "Memperbarui identitas Kepala Lab PDF (${saved.headOfLabName.ifBlank { "-" }}, stempel=${saved.stampImageBase64.isNotBlank()})"
                        )
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Identitas & stempel laporan disimpan!", "Signatory & stamp saved!"),
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { err ->
                        Toast.makeText(
                            context,
                            SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan identitas laporan.", "Failed to save signatory."),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            enabled = !isSaving && !isProcessingStamp,
            colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_save_report_signatory")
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
