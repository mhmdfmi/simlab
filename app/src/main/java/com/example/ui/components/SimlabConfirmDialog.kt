package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.TealDark

@Composable
fun SimlabConfirmDialog(
    title: String,
    message: String,
    confirmText: String = "Ya, Lanjutkan",
    dismissText: String = "Batal",
    icon: ImageVector = Icons.Default.WarningAmber,
    accentColor: Color = TealDark,
    confirmButtonTag: String = "btn_confirm_action",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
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
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                modifier = Modifier.testTag(confirmButtonTag)
            ) {
                Text(confirmText, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(dismissText)
            }
        }
    )
}

@Composable
fun LogoutConfirmDialog(
    userEmail: String?,
    onConfirmLogout: () -> Unit,
    onDismiss: () -> Unit
) {
    val emailSuffix = if (!userEmail.isNullOrBlank()) " ($userEmail)" else ""
    SimlabConfirmDialog(
        title = "Konfirmasi Keluar Akun",
        message = "Apakah Anda yakin ingin keluar dari akun SIMLAB$emailSuffix? Anda perlu masuk kembali dengan Google untuk mengakses sistem.",
        confirmText = "Ya, Keluar",
        dismissText = "Batal",
        icon = Icons.AutoMirrored.Filled.ExitToApp,
        accentColor = Color(0xFFDC2626),
        confirmButtonTag = "btn_confirm_logout",
        onConfirm = onConfirmLogout,
        onDismiss = onDismiss
    )
}
