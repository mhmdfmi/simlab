package com.example.ui.components.documents

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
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
import com.example.data.model.documents.DocumentUploadPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import java.util.Locale
import kotlin.math.roundToInt
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UploadPolicySettingsTab(
    currentPolicy: DocumentUploadPolicy,
    onSavePolicy: (allowedExtensions: List<String>, maxFileSizeMb: Double) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    var selectedExtensions by remember(currentPolicy) { mutableStateOf(currentPolicy.normalizedExtensions.toSet()) }
    var customExtInput by remember { mutableStateOf("") }
    var maxSizeMb by remember(currentPolicy) { mutableDoubleStateOf(currentPolicy.clampedMaxFileSizeMb) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = Color(0xFF0284C7))
                        Column {
                            Text(SimlabStrings.pick(lang, "Kapasitas Maksimal", "Maximum File Size"), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(SimlabStrings.pick(lang, "Maks. 8 MB", "Max 8 MB"), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    SimlabStatusBadge(
                        text = if (maxSizeMb % 1.0 == 0.0) "${maxSizeMb.toInt()} MB" else String.format(Locale.US, "%.1f MB", maxSizeMb),
                        variant = BadgeVariant.INFO
                    )
                }

                Slider(
                    value = maxSizeMb.toFloat(),
                    onValueChange = { raw ->
                        maxSizeMb = ((raw * 2f).roundToInt() / 2.0)
                            .coerceIn(DocumentUploadPolicy.MIN_FILE_SIZE_MB, DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB)
                        errorMsg = null
                    },
                    valueRange = DocumentUploadPolicy.MIN_FILE_SIZE_MB.toFloat()..DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB.toFloat(),
                    steps = 14,
                    colors = SliderDefaults.colors(thumbColor = primary, activeTrackColor = primary),
                    modifier = Modifier.testTag("slider_max_upload_mb")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0.5, 1.0, 2.0, 4.0, 5.0, 8.0).forEach { preset ->
                        ConditionFilterChip(
                            label = if (preset % 1.0 == 0.0) "${preset.toInt()} MB" else "$preset MB",
                            isSelected = kotlin.math.abs(maxSizeMb - preset) < 0.05,
                            onClick = {
                                maxSizeMb = preset
                                errorMsg = null
                            }
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Extension, contentDescription = null, tint = primary)
                    Text(SimlabStrings.pick(lang, "Ekstensi Diizinkan", "Allowed Extensions"), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(onClick = { selectedExtensions = setOf("pdf"); errorMsg = null }, shape = RoundedCornerShape(8.dp), modifier = Modifier.heightIn(min = 36.dp)) {
                        Text(SimlabStrings.pick(lang, "Hanya PDF", "PDF Only"), fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { selectedExtensions = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt"); errorMsg = null }, shape = RoundedCornerShape(8.dp), modifier = Modifier.heightIn(min = 36.dp)) {
                        Text(SimlabStrings.pick(lang, "Dokumen Kantor", "Office Docs"), fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = { selectedExtensions = DocumentUploadPolicy.DEFAULT_ALLOWED_EXTENSIONS.toSet(); errorMsg = null }, shape = RoundedCornerShape(8.dp), modifier = Modifier.heightIn(min = 36.dp)) {
                        Text(SimlabStrings.pick(lang, "Reset Standar", "Reset Default"), fontSize = 11.sp)
                    }
                }

                val allKnownExts = remember(selectedExtensions) {
                    (DocumentUploadPolicy.COMMON_EXTENSIONS + selectedExtensions).distinct()
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    allKnownExts.forEach { ext ->
                        val active = ext in selectedExtensions
                        val chipBg by animateColorAsState(
                            targetValue = if (active) primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            animationSpec = tween(durationMillis = 160),
                            label = "ext_chip_bg"
                        )
                        val chipBorder by animateColorAsState(
                            targetValue = if (active) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                            animationSpec = tween(durationMillis = 160),
                            label = "ext_chip_border"
                        )
                        val chipFg by animateColorAsState(
                            targetValue = if (active) primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(durationMillis = 160),
                            label = "ext_chip_fg"
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(chipBg)
                                .border(1.dp, chipBorder, RoundedCornerShape(10.dp))
                                .clickable {
                                    selectedExtensions = if (active) selectedExtensions - ext else selectedExtensions + ext
                                    errorMsg = null
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                .testTag("chip_ext_$ext"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (active) Icons.Default.CheckCircle else Icons.Default.Close,
                                contentDescription = null,
                                tint = chipFg,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = ".${ext.uppercase()}",
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                color = chipFg
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customExtInput,
                        onValueChange = { customExtInput = it },
                        label = { Text(SimlabStrings.pick(lang, "Tambah Ekstensi Kustom", "Add Custom Extension")) },
                        placeholder = { Text(SimlabStrings.pick(lang, "mis. pkt, ova, md", "e.g. pkt, ova, md")) },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_custom_extension")
                    )
                    Button(
                        onClick = {
                            val normalized = DocumentUploadPolicy.normalizeExtension(customExtInput)
                            if (normalized == null) {
                                errorMsg = SimlabStrings.pick(
                                    lang,
                                    "Ekstensi tidak valid (gunakan huruf/angka saja, mis. pkt).",
                                    "Invalid extension (use letters/numbers only, e.g. pkt)."
                                )
                            } else {
                                selectedExtensions = selectedExtensions + normalized
                                customExtInput = ""
                                errorMsg = null
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.add(lang), fontSize = 12.sp)
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = errorMsg != null,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(150))
        ) {
            errorMsg?.let { msg ->
                Text(msg, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        Button(
            onClick = {
                if (selectedExtensions.isEmpty()) {
                    errorMsg = SimlabStrings.pick(lang, "Minimal 1 ekstensi file wajib diaktifkan.", "At least 1 file extension must be enabled.")
                    return@Button
                }
                if (maxSizeMb > DocumentUploadPolicy.SYSTEM_MAX_FILE_SIZE_MB) {
                    errorMsg = SimlabStrings.pick(lang, "Kapasitas maksimal sistem adalah 8 MB.", "Maximum system upload limit is 8 MB.")
                    return@Button
                }
                onSavePolicy(selectedExtensions.toList().sorted(), maxSizeMb)
            },
            colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_save_upload_policy")
        ) {
            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(SimlabStrings.pick(lang, "Simpan Kebijakan", "Save Policy"), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
