package com.example.ui.components.shared

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.localizedText

@Composable
fun SimlabConfirmDialog(
    title: String,
    message: String,
    confirmText: String? = null,
    dismissText: String? = null,
    icon: ImageVector = Icons.Default.WarningAmber,
    accentColor: Color = TealDark,
    confirmButtonTag: String = "btn_confirm_action",
    isProcessing: Boolean = false,
    processingText: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val resolvedConfirm = confirmText ?: SimlabStrings.pick(lang, "Ya, Lanjutkan", "Yes, Continue")
    val resolvedDismiss = dismissText ?: SimlabStrings.cancel(lang)
    val resolvedProcessing = processingText ?: SimlabStrings.pick(lang, "Memproses...", "Processing...")

    AlertDialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isProcessing,
            dismissOnClickOutside = !isProcessing
        ),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        text = {
            Text(
                text = message,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            val confirmInteraction = remember { MutableInteractionSource() }
            Button(
                onClick = { if (!isProcessing) onConfirm() },
                enabled = !isProcessing,
                interactionSource = confirmInteraction,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier
                    .simlabPressScale(confirmInteraction, pressedScale = 0.96f, enabled = !isProcessing)
                    .testTag(confirmButtonTag)
            ) {
                SimlabButtonContent(
                    isLoading = isProcessing,
                    loadingText = resolvedProcessing,
                    indicatorColor = Color.White,
                    modifier = if (isProcessing) Modifier.testTag("logout_loading_indicator") else Modifier
                ) {
                    Text(resolvedConfirm, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            val dismissInteraction = remember { MutableInteractionSource() }
            TextButton(
                onClick = { if (!isProcessing) onDismiss() },
                enabled = !isProcessing,
                interactionSource = dismissInteraction,
                modifier = Modifier
                    .simlabPressScale(dismissInteraction, pressedScale = 0.95f, enabled = !isProcessing)
                    .testTag("btn_dismiss_confirm_action")
            ) {
                Text(resolvedDismiss)
            }
        }
    )
}

@Composable
fun LogoutConfirmDialog(
    userEmail: String?,
    hasPendingWrites: Boolean = false,
    pendingWriteCount: Int = 0,
    isSigningOut: Boolean = false,
    onConfirmLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val emailSuffix = if (!userEmail.isNullOrBlank()) " ($userEmail)" else ""
    val baseMessage = localizedText(
        "Apakah Anda yakin ingin keluar dari akun SIMLAB$emailSuffix? Anda perlu masuk kembali dengan Google untuk mengakses sistem.",
        "Are you sure you want to sign out of SIMLAB$emailSuffix? You will need to sign in again with Google to access the system."
    )
    val message = if (hasPendingWrites || pendingWriteCount > 0) {
        val countInfo = if (pendingWriteCount > 0) " ($pendingWriteCount)" else ""
        val warningText = localizedText(
            "\n\nPERINGATAN: Masih ada data offline$countInfo yang belum selesai disinkronkan ke cloud. Menunggu online sebelum keluar mencegah perubahan tertunda hilang dari perangkat ini.",
            "\n\nWARNING: There are unsynced offline changes$countInfo waiting to upload to the cloud. Wait until sync completes before signing out to avoid losing queued updates on this device."
        )
        baseMessage + warningText
    } else {
        baseMessage
    }
    SimlabConfirmDialog(
        title = localizedText("Konfirmasi Keluar Akun", "Confirm Sign Out"),
        message = message,
        confirmText = localizedText("Ya, Keluar", "Yes, Sign Out"),
        dismissText = SimlabStrings.cancel(lang),
        icon = Icons.AutoMirrored.Filled.ExitToApp,
        accentColor = Color(0xFFDC2626),
        confirmButtonTag = "btn_confirm_logout",
        isProcessing = isSigningOut,
        processingText = localizedText("Sedang keluar...", "Signing out..."),
        onConfirm = onConfirmLogout,
        onDismiss = onDismiss
    )
}
