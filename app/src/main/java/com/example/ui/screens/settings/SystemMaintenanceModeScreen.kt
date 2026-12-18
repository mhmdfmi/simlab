package com.example.ui.screens.settings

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Engineering
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.governance.SystemMaintenanceMode
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.MaintenanceModeGlobalBanner
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.launch

@Composable
fun SystemMaintenanceModeScreen(
    currentUserProfile: UserProfile?,
    maintenanceMode: SystemMaintenanceMode,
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
                    "Akses ditolak. Mode pemeliharaan hanya dapat diatur Creator Web Permanen.",
                    "Access denied. Maintenance mode can only be managed by Permanent Creator Web."
                ),
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    var enabled by remember(maintenanceMode.enabled) { mutableStateOf(maintenanceMode.enabled) }
    var readOnlyForNonCreator by remember(maintenanceMode.readOnlyForNonCreator) {
        mutableStateOf(maintenanceMode.readOnlyForNonCreator)
    }
    var title by remember(maintenanceMode.title) { mutableStateOf(maintenanceMode.title) }
    var message by remember(maintenanceMode.message) { mutableStateOf(maintenanceMode.message) }
    var estimatedEndLabel by remember(maintenanceMode.estimatedEndLabel) { mutableStateOf(maintenanceMode.estimatedEndLabel) }
    var isSaving by remember { mutableStateOf(false) }
    var showEnableConfirm by remember { mutableStateOf(false) }

    fun saveMaintenanceState() {
        val next = SystemMaintenanceMode(
            enabled = enabled,
            readOnlyForNonCreator = readOnlyForNonCreator,
            title = title.trim().ifBlank { "Pemeliharaan Sistem Terjadwal" },
            message = message.trim().ifBlank { "Sistem sedang dalam pemeliharaan sementara oleh Creator Web." },
            estimatedEndLabel = estimatedEndLabel.trim(),
            updatedByName = currentUserProfile.name
        )
        coroutineScope.launch {
            isSaving = true
            val res = systemPoliciesRepository.updateMaintenanceMode(
                mode = next,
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
                    action = if (saved.enabled) "ENABLE_MAINTENANCE_MODE" else "DISABLE_MAINTENANCE_MODE",
                    entityType = "SYSTEM_CONFIG",
                    entityId = "maintenance_mode",
                    labId = "GLOBAL",
                    details = if (saved.enabled) {
                        "Mengaktifkan Mode Pemeliharaan (${saved.title}, readOnly=${saved.readOnlyForNonCreator})"
                    } else {
                        "Menonaktifkan Mode Pemeliharaan Sistem"
                    }
                )
                Toast.makeText(
                    context,
                    SimlabStrings.pick(lang, "Status pemeliharaan sistem diperbarui!", "Maintenance mode updated!"),
                    Toast.LENGTH_SHORT
                ).show()
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    SimlabStrings.localizeMessage(err.message, lang, "Gagal menyimpan mode pemeliharaan.", "Failed to save maintenance mode."),
                    Toast.LENGTH_LONG
                ).show()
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
            title = localizedText("Mode Pemeliharaan Sistem", "System Maintenance Mode"),
            subtitle = localizedText(
                "Tampilkan banner darurat global & kunci ubah data sementara saat perawatan database",
                "Show global maintenance banner & enforce temporary read-only lock during DB updates"
            ),
            leadingIcon = Icons.Default.Engineering,
            trailingContent = {
                SimlabStatusBadge(
                    text = if (enabled) localizedText("Aktif", "Active") else localizedText("Normal", "Normal"),
                    variant = if (enabled) BadgeVariant.WARNING else BadgeVariant.SUCCESS
                )
            }
        )

        // Banner Preview
        Text(
            text = localizedText("Pratinjau Banner di Layar Pengguna:", "Banner Preview on User Screens:"),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            color = primary
        )
        MaintenanceModeGlobalBanner(
            maintenanceMode = SystemMaintenanceMode(
                enabled = true,
                readOnlyForNonCreator = readOnlyForNonCreator,
                title = title.ifBlank { "Pemeliharaan Sistem Terjadwal" },
                message = message.ifBlank { "Sistem sedang dalam pemeliharaan sementara." },
                estimatedEndLabel = estimatedEndLabel
            ),
            isReadOnly = readOnlyForNonCreator,
            modifier = Modifier.fillMaxWidth()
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
                        text = localizedText("Aktifkan Mode Pemeliharaan", "Enable Maintenance Mode"),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Menampilkan banner peringatan real-time ke seluruh perangkat SIMLAB",
                            "Broadcasts a real-time maintenance banner to all connected SIMLAB devices"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = Color(0xFFD97706)),
                    modifier = Modifier.testTag("switch_maintenance_enabled")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Mode Baca-Saja untuk Non-Creator", "Read-Only Lock for Non-Creators"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Kaprog, Kepala Lab, dan Staf Lab hanya dapat melihat data; Creator Web tetap bebas mengedit",
                            "Kaprog, Head of Lab, and Staff remain read-only; Creator Web retains full write access"
                        ),
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = readOnlyForNonCreator,
                    onCheckedChange = { readOnlyForNonCreator = it },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_maintenance_readonly")
                )
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(100) },
                label = { Text(localizedText("Judul Banner Pemeliharaan", "Banner Title")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_maintenance_title")
            )

            OutlinedTextField(
                value = message,
                onValueChange = { message = it.take(300) },
                label = { Text(localizedText("Pesan Pemberitahuan", "Maintenance Message")) },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth().testTag("input_maintenance_message")
            )

            OutlinedTextField(
                value = estimatedEndLabel,
                onValueChange = { estimatedEndLabel = it.take(60) },
                label = { Text(localizedText("Estimasi Selesai (Opsional)", "Estimated End (Optional)")) },
                placeholder = { Text(localizedText("Contoh: Selesai pukul 16:30 WIB", "e.g. Expected back at 16:30")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_maintenance_eta")
            )
        }

        Button(
            onClick = {
                haptic(HapticFeedbackType.LongPress)
                if (enabled && !maintenanceMode.enabled) {
                    showEnableConfirm = true
                } else {
                    saveMaintenanceState()
                }
            },
            enabled = !isSaving,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (enabled) Color(0xFFD97706) else primary,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("btn_save_maintenance_mode")
        ) {
            if (isSaving) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
            } else {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = localizedText("Simpan Mode Pemeliharaan", "Save Maintenance Mode"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showEnableConfirm) {
        SimlabConfirmDialog(
            title = localizedText("Aktifkan Mode Pemeliharaan?", "Activate Maintenance Mode?"),
            message = localizedText(
                if (readOnlyForNonCreator) {
                    "Seluruh pengguna non-Creator Web akan melihat banner pemeliharaan dan tombol tambah/ubah data dikunci sementara."
                } else {
                    "Seluruh pengguna akan melihat banner pengumuman pemeliharaan sistem."
                },
                if (readOnlyForNonCreator) {
                    "All non-Creator users will see the maintenance banner and create/edit actions will be temporarily locked."
                } else {
                    "All users will see the system maintenance banner."
                }
            ),
            confirmText = localizedText("Aktifkan Sekarang", "Activate Now"),
            icon = Icons.Default.WarningAmber,
            accentColor = Color(0xFFD97706),
            confirmButtonTag = "btn_confirm_enable_maintenance",
            onDismiss = { showEnableConfirm = false },
            onConfirm = {
                showEnableConfirm = false
                saveMaintenanceState()
            }
        )
    }
}
