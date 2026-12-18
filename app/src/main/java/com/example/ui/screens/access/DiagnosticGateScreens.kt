package com.example.ui.screens.access

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.repository.governance.ClientVersionPolicy
import com.example.data.repository.access.ProfileSyncResult
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.util.CrashReportSummary
import com.example.util.StartupBreadcrumbs

private fun diagnosticBackgroundBrush(): Brush = Brush.verticalGradient(
    colors = listOf(
        Color(0xFF0F2A2E),
        Color(0xFF0B1C21),
        Color(0xFF09151A)
    )
)

@Composable
fun CrashReportScreen(
    crashSummary: CrashReportSummary,
    onContinue: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(diagnosticBackgroundBrush())
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF111D22))
                    .border(1.dp, Color(0x55F59E0B), RoundedCornerShape(22.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color(0x26F59E0B)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.BugReport,
                        contentDescription = SimlabStrings.pick(lang, "Laporan Crash", "Crash Report"),
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = SimlabStrings.pick(lang, "Aplikasi berhenti tiba-tiba", "App stopped unexpectedly"),
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Sesi sebelumnya terhenti karena kesalahan tak terduga. Anda dapat menyalin atau membagikan laporan diagnostik di bawah ini sebelum melanjutkan.",
                        "The previous session ended due to an unexpected error. You can copy or share the diagnostic report below before continuing."
                    ),
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 17.sp
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0D171C))
                        .border(1.dp, Color(0xFF233A45), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = crashSummary.exceptionSummary,
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.testTag("txt_crash_summary")
                    )
                    if (crashSummary.appVersionText.isNotBlank()) {
                        Text(
                            text = "${SimlabStrings.pick(lang, "Versi", "Version")}: ${crashSummary.appVersionText}",
                            color = Color(0xFFCBD5E1),
                            fontSize = 11.sp
                        )
                    }
                    if (crashSummary.androidVersionText.isNotBlank()) {
                        Text(
                            text = crashSummary.androidVersionText,
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                    if (crashSummary.timestampText.isNotBlank()) {
                        Text(
                            text = "${SimlabStrings.pick(lang, "Waktu", "Time")}: ${crashSummary.timestampText}",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("SIMLAB Crash Report", crashSummary.fullReport))
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Laporan crash disalin ke clipboard.", "Crash report copied to clipboard."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_crash_copy_report")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = TealLight, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = SimlabStrings.pick(lang, "Salin laporan", "Copy report"),
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "SIMLAB Crash Report v${BuildConfig.VERSION_NAME}")
                                    putExtra(Intent.EXTRA_TEXT, crashSummary.fullReport)
                                }
                                val chooser = Intent.createChooser(
                                    sendIntent,
                                    SimlabStrings.pick(lang, "Bagikan Laporan Crash", "Share Crash Report")
                                )
                                context.startActivity(chooser)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_crash_share_report")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, tint = TealLight, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = SimlabStrings.pick(lang, "Bagikan", "Share"),
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_crash_continue")
                ) {
                    Text(
                        text = SimlabStrings.pick(lang, "Lanjutkan", "Continue"),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun AuthSyncDiagnosticsScreen(
    uid: String,
    email: String,
    isEmailVerified: Boolean,
    firestoreDatabaseId: String,
    isOnline: Boolean,
    syncResult: ProfileSyncResult?,
    isSigningOut: Boolean = false,
    onRetry: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current

    val isTimeout = syncResult is ProfileSyncResult.Timeout
    val failure = syncResult as? ProfileSyncResult.Failure
    val errorCodeName = when (syncResult) {
        ProfileSyncResult.Timeout -> "TIMEOUT (>12s)"
        is ProfileSyncResult.Failure -> syncResult.firestoreCode?.name ?: "UNKNOWN_ERROR"
        else -> "SYNC_FAILED"
    }
    val explanation = when {
        !isOnline -> SimlabStrings.pick(
            lang,
            "Perangkat tampak sedang offline. Pastikan koneksi internet aktif lalu tekan Coba lagi.",
            "The device appears to be offline. Check your internet connection and tap Retry."
        )
        isTimeout -> SimlabStrings.pick(
            lang,
            "Sinkronisasi profil melebihi batas waktu 12 detik. Server Firestore atau jaringan mungkin lambat.",
            "Profile sync exceeded the 12-second limit. Firestore server or network may be slow."
        )
        else -> SimlabStrings.localizeMessage(
            failure?.reason,
            lang,
            "Gagal memuat izin akses profil dari server.",
            "Failed to load account access permissions from server."
        )
    }

    val diagnosticDump = buildString {
        appendLine("=== SIMLAB AUTH SYNC DIAGNOSTICS ===")
        appendLine("Version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("UID: $uid")
        appendLine("Email: $email (verified=$isEmailVerified)")
        appendLine("DatabaseID: $firestoreDatabaseId")
        appendLine("NetworkOnline: $isOnline")
        appendLine("ErrorCode: $errorCodeName")
        appendLine("Message: ${failure?.reason ?: if (isTimeout) "Timeout > 12s" else "Sync incomplete"}")
        appendLine("Breadcrumbs:")
        appendLine(StartupBreadcrumbs.snapshotText().ifBlank { "(none)" })
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(diagnosticBackgroundBrush())
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF111D22))
                    .border(1.dp, Color(0x55F59E0B), RoundedCornerShape(22.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color(0x26F59E0B)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudOff,
                        contentDescription = SimlabStrings.pick(lang, "Diagnostik Sinkronisasi", "Sync Diagnostics"),
                        tint = Color(0xFFF59E0B),
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Gagal Memuat Profil Akun",
                        "Failed to Load Account Profile"
                    ),
                    color = Color.White,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = explanation,
                    color = Color(0xFF94A3B8),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp,
                    modifier = Modifier.testTag("txt_sync_diag_message")
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFF0D171C))
                        .border(1.dp, Color(0xFF233A45), RoundedCornerShape(14.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    DiagLine("UID", uid.ifBlank { "-" })
                    DiagLine(
                        "Email",
                        "${email.ifBlank { "-" }} (${if (isEmailVerified) SimlabStrings.pick(lang, "Terverifikasi", "Verified") else SimlabStrings.pick(lang, "Belum verifikasi", "Unverified")})"
                    )
                    DiagLine("Database ID", firestoreDatabaseId.ifBlank { "-" })
                    DiagLine(
                        SimlabStrings.pick(lang, "Status Jaringan", "Network Status"),
                        if (isOnline) SimlabStrings.pick(lang, "Online", "Online") else SimlabStrings.pick(lang, "Offline", "Offline")
                    )
                    DiagLine(
                        SimlabStrings.pick(lang, "Kode Error Terakhir", "Last Error Code"),
                        errorCodeName,
                        highlightColor = Color(0xFFFCA5A5)
                    )
                }

                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_sync_diag_retry")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(SimlabStrings.pick(lang, "Coba lagi", "Retry"), fontWeight = FontWeight.Bold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("SIMLAB Sync Diagnostics", diagnosticDump))
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Diagnostik disalin ke clipboard.", "Diagnostics copied to clipboard."),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_sync_diag_copy")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, tint = TealLight, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = SimlabStrings.pick(lang, "Salin diagnostik", "Copy diagnostics"),
                            color = Color(0xFFE2E8F0),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onSignOut,
                        enabled = !isSigningOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_sync_diag_sign_out")
                    ) {
                        if (isSigningOut) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = Color(0xFFFCA5A5),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = SimlabStrings.pick(lang, "Keluar...", "Signing out..."),
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = SimlabStrings.pick(lang, "Keluar akun", "Sign out"),
                                color = Color(0xFFFCA5A5),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagLine(
    label: String,
    value: String,
    highlightColor: Color = Color(0xFFE2E8F0)
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label,
            color = Color(0xFF94A3B8),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = value,
            color = highlightColor,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace
        )
    }
}

@Composable
fun ClientUpdateRequiredScreen(
    policy: ClientVersionPolicy,
    currentVersionCode: Int = BuildConfig.VERSION_CODE,
    currentVersionName: String = BuildConfig.VERSION_NAME
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val safeUrl = if (ClientVersionPolicy.isValidHttpsUpdateUrl(policy.updateUrl)) {
        policy.updateUrl.trim()
    } else {
        ClientVersionPolicy.DEFAULT_UPDATE_URL
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color(0xFF0A1013)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(diagnosticBackgroundBrush())
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color(0xFF111D22))
                    .border(1.dp, Color(0x5514B8A6), RoundedCornerShape(22.dp))
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0x2614B8A6)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = SimlabStrings.pick(lang, "Perbarui aplikasi", "Update app"),
                        tint = TealLight,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Text(
                    text = SimlabStrings.pick(lang, "Perbarui aplikasi", "Update Required"),
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = policy.message.ifBlank {
                        SimlabStrings.pick(
                            lang,
                            "Versi SIMLAB ini sudah tidak didukung oleh server. Silakan perbarui ke versi terbaru untuk melanjutkan.",
                            "This SIMLAB version is no longer supported by the server. Please update to the latest version to continue."
                        )
                    },
                    color = Color(0xFF94A3B8),
                    fontSize = 12.5.sp,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp,
                    modifier = Modifier.testTag("txt_client_update_message")
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0D171C))
                        .border(1.dp, Color(0xFF233A45), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "${SimlabStrings.pick(lang, "Versi terpasang", "Installed version")}: v$currentVersionName (code $currentVersionCode)",
                        color = Color(0xFFCBD5E1),
                        fontSize = 11.5.sp
                    )
                    Text(
                        text = "${SimlabStrings.pick(lang, "Minimum didukung", "Minimum supported")}: code ${policy.minSupportedVersionCode}" +
                            if (policy.latestVersionCode >= policy.minSupportedVersionCode) " (${SimlabStrings.pick(lang, "Terbaru", "Latest")}: ${policy.latestVersionCode})" else "",
                        color = TealLight,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        if (!ClientVersionPolicy.isValidHttpsUpdateUrl(safeUrl)) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Tautan pembaruan tidak valid.", "Invalid update URL."),
                                Toast.LENGTH_LONG
                            ).show()
                            return@Button
                        }
                        runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl))
                            context.startActivity(intent)
                        }.onFailure {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Tidak ditemukan browser untuk membuka tautan.", "No browser found to open the update link."),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark, contentColor = Color.White),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_client_policy_update")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Perbarui aplikasi", "Update App"),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
