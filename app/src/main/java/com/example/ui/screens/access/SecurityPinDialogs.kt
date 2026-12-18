package com.example.ui.screens.access

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.LoginHistoryEntry
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserSession
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.access.SecuritySessionRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveRoleShortLabelFor
import com.example.ui.theme.localizedText
import com.example.ui.theme.shortLabelFor
import com.example.util.AppIntegrityGuard
import com.example.util.BiometricAvailability
import com.example.util.BiometricLockHelper
import kotlinx.coroutines.launch

@Composable
internal fun SetupAppPinDialog(
    hasExistingPin: Boolean,
    onVerifyCurrent: suspend (String) -> Boolean,
    onSaveNewPin: suspend (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = {
            Text(
                text = if (hasExistingPin) {
                    SimlabStrings.pick(lang, "Ubah PIN Aplikasi", "Change App PIN")
                } else {
                    SimlabStrings.pick(lang, "Atur PIN Aplikasi (6 Digit)", "Set App PIN (6 Digits)")
                },
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (hasExistingPin) {
                    OutlinedTextField(
                        value = currentPin,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { currentPin = it; errorMsg = null } },
                        label = { Text(SimlabStrings.pick(lang, "PIN Saat Ini", "Current PIN")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth().testTag("input_current_pin")
                    )
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { newPin = it; errorMsg = null } },
                    label = { Text(SimlabStrings.pick(lang, "PIN Baru (6 digit angka)", "New PIN (6 digits)")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("input_new_pin")
                )
                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { confirmPin = it; errorMsg = null } },
                    label = { Text(SimlabStrings.pick(lang, "Konfirmasi PIN Baru", "Confirm New PIN")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("input_confirm_pin")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (newPin.length != 6) {
                        errorMsg = SimlabStrings.pick(lang, "PIN baru harus tepat 6 digit angka.", "New PIN must be exactly 6 digits.")
                        return@Button
                    }
                    if (newPin != confirmPin) {
                        errorMsg = SimlabStrings.pick(lang, "Konfirmasi PIN tidak cocok.", "PIN confirmation does not match.")
                        return@Button
                    }
                    coroutineScope.launch {
                        isSaving = true
                        if (hasExistingPin && !onVerifyCurrent(currentPin)) {
                            isSaving = false
                            errorMsg = SimlabStrings.pick(lang, "PIN saat ini salah.", "Current PIN is incorrect.")
                            return@launch
                        }
                        val ok = onSaveNewPin(newPin)
                        isSaving = false
                        if (ok) onDismiss()
                    }
                },
                enabled = !isSaving,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("btn_save_app_pin")
            ) {
                Text(if (isSaving) SimlabStrings.saving(lang) else SimlabStrings.pick(lang, "Simpan PIN", "Save PIN"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}

@Composable
internal fun DisableAppPinDialog(
    onVerifyAndDisable: suspend (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isProcessing by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        title = {
            Text(
                SimlabStrings.pick(lang, "Nonaktifkan PIN Aplikasi?", "Disable App PIN?"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Masukkan PIN 6 digit saat ini untuk menonaktifkan kunci aplikasi.",
                        "Enter your current 6-digit PIN to disable the app lock."
                    ),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pin,
                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) { pin = it; errorMsg = null } },
                    label = { Text(SimlabStrings.pick(lang, "PIN Saat Ini", "Current PIN")) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth().testTag("input_disable_pin")
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (pin.length != 6) {
                        errorMsg = SimlabStrings.pick(lang, "Masukkan 6 digit PIN Anda.", "Enter your 6-digit PIN.")
                        return@Button
                    }
                    coroutineScope.launch {
                        isProcessing = true
                        val ok = onVerifyAndDisable(pin)
                        isProcessing = false
                        if (ok) onDismiss() else errorMsg = SimlabStrings.pick(lang, "PIN salah. Coba lagi.", "Incorrect PIN. Try again.")
                    }
                },
                enabled = !isProcessing,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626), contentColor = Color.White),
                modifier = Modifier.testTag("btn_confirm_disable_pin")
            ) {
                Text(if (isProcessing) SimlabStrings.pick(lang, "Memproses...", "Processing...") else SimlabStrings.pick(lang, "Nonaktifkan", "Disable"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isProcessing) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )
}

