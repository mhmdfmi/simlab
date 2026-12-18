package com.example.ui.components.shared

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SecurityUpdateGood
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.util.ApkDownloadProgress
import com.example.util.AppUpdater
import com.example.util.GitHubReleaseInfo
import com.example.util.UpdateCheckResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpdateAvailable(val release: GitHubReleaseInfo) : AppUpdateUiState
    data class PermissionRequired(val release: GitHubReleaseInfo) : AppUpdateUiState
    data class Downloading(
        val release: GitHubReleaseInfo,
        val progress: ApkDownloadProgress
    ) : AppUpdateUiState
    data class Error(
        val message: String,
        val retryRelease: GitHubReleaseInfo? = null
    ) : AppUpdateUiState
}

@Composable
fun AppAutoUpdateHost(
    appUpdater: AppUpdater = remember { AppUpdater() },
    autoCheckEnabled: Boolean = true,
    manualCheckTrigger: Int = 0
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()

    var uiState by remember { mutableStateOf<AppUpdateUiState>(AppUpdateUiState.Idle) }
    var pendingPermissionRelease by remember { mutableStateOf<GitHubReleaseInfo?>(null) }
    var activeDownloadJob by remember { mutableStateOf<Job?>(null) }
    val downloadProgressFlow = remember {
        MutableStateFlow(ApkDownloadProgress(percent = 0, downloadedBytes = 0L, totalBytes = -1L))
    }
    val liveDownloadProgress by downloadProgressFlow.collectAsStateWithLifecycle()

    fun startDownload(release: GitHubReleaseInfo) {
        activeDownloadJob?.cancel()
        val initialProgress = ApkDownloadProgress(
            percent = 0,
            downloadedBytes = 0L,
            totalBytes = release.apkSizeBytes.takeIf { it > 0L } ?: -1L
        )
        downloadProgressFlow.value = initialProgress
        uiState = AppUpdateUiState.Downloading(
            release = release,
            progress = initialProgress
        )
        activeDownloadJob = coroutineScope.launch {
            val downloadResult = appUpdater.downloadApk(
                context = context,
                downloadUrl = release.apkDownloadUrl,
                expectedTotalBytes = release.apkSizeBytes,
                sha256SumsUrl = release.sha256SumsUrl,
                apkFileName = release.apkFileName
            ) { progress ->
                downloadProgressFlow.value = progress
            }

            downloadResult.fold(
                onSuccess = { apkFile ->
                    val installResult = appUpdater.installApk(context, apkFile)
                    installResult.fold(
                        onSuccess = {
                            uiState = AppUpdateUiState.Idle
                        },
                        onFailure = { error ->
                            uiState = AppUpdateUiState.Error(
                                message = SimlabStrings.pick(
                                    lang,
                                    "Unduhan selesai, tetapi gagal membuka pemasang APK: ${error.localizedMessage ?: "Kesalahan sistem"}",
                                    "Download finished, but failed to launch the APK installer: ${error.localizedMessage ?: "System error"}"
                                ),
                                retryRelease = release
                            )
                        }
                    )
                },
                onFailure = { error ->
                    uiState = AppUpdateUiState.Error(
                        message = SimlabStrings.pick(
                            lang,
                            "Gagal mengunduh file pembaruan: ${error.localizedMessage ?: "Periksa koneksi internet Anda."}",
                            "Failed to download update package: ${error.localizedMessage ?: "Please check your internet connection."}"
                        ),
                        retryRelease = release
                    )
                }
            )
        }
    }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val pending = pendingPermissionRelease
        pendingPermissionRelease = null
        if (pending != null) {
            if (appUpdater.canRequestPackageInstalls(context)) {
                startDownload(pending)
            } else {
                uiState = AppUpdateUiState.PermissionRequired(pending)
            }
        }
    }

    fun requestUpdateDownload(release: GitHubReleaseInfo) {
        if (appUpdater.canRequestPackageInstalls(context)) {
            startDownload(release)
        } else {
            pendingPermissionRelease = release
            try {
                installPermissionLauncher.launch(appUpdater.createInstallPermissionIntent(context))
            } catch (e: Exception) {
                pendingPermissionRelease = null
                uiState = AppUpdateUiState.Error(
                    message = SimlabStrings.pick(
                        lang,
                        "Tidak dapat membuka pengaturan izin instalasi aplikasi: ${e.localizedMessage ?: ""}",
                        "Unable to open unknown app install permission settings: ${e.localizedMessage ?: ""}"
                    ),
                    retryRelease = release
                )
            }
        }
    }

    LaunchedEffect(autoCheckEnabled) {
        if (autoCheckEnabled && uiState == AppUpdateUiState.Idle) {
            when (val result = appUpdater.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    uiState = AppUpdateUiState.UpdateAvailable(result.release)
                }
                else -> Unit
            }
        }
    }

    LaunchedEffect(manualCheckTrigger) {
        if (manualCheckTrigger > 0) {
            uiState = AppUpdateUiState.Checking
            when (val result = appUpdater.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    uiState = AppUpdateUiState.UpdateAvailable(result.release)
                }
                is UpdateCheckResult.UpToDate -> {
                    uiState = AppUpdateUiState.Idle
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Aplikasi sudah menggunakan versi terbaru (v${BuildConfig.VERSION_NAME}).",
                            "App is already on the latest version (v${BuildConfig.VERSION_NAME})."
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                UpdateCheckResult.NotConfigured -> {
                    uiState = AppUpdateUiState.Error(
                        message = SimlabStrings.pick(
                            lang,
                            "Konfigurasi repository GitHub (OWNER/REPO) belum diisi pada AppUpdater.kt.",
                            "GitHub repository OWNER/REPO placeholder is not configured yet in AppUpdater.kt."
                        )
                    )
                }
                is UpdateCheckResult.Error -> {
                    uiState = AppUpdateUiState.Error(message = result.localizedMessage(lang))
                }
            }
        }
    }

    val renderedState = when (val current = uiState) {
        is AppUpdateUiState.Downloading -> current.copy(progress = liveDownloadProgress)
        else -> current
    }

    AppUpdateAlertDialog(
        state = renderedState,
        onConfirmUpdate = { release -> requestUpdateDownload(release) },
        onOpenInstallPermissionSettings = { release -> requestUpdateDownload(release) },
        onRetryDownload = { release -> requestUpdateDownload(release) },
        onCancelDownload = {
            activeDownloadJob?.cancel()
            activeDownloadJob = null
            uiState = AppUpdateUiState.Idle
        },
        onDismiss = {
            if (uiState !is AppUpdateUiState.Downloading) {
                uiState = AppUpdateUiState.Idle
            }
        }
    )
}

@Composable
fun AppUpdateAlertDialog(
    state: AppUpdateUiState,
    currentVersionName: String = BuildConfig.VERSION_NAME,
    onConfirmUpdate: (GitHubReleaseInfo) -> Unit,
    onOpenInstallPermissionSettings: (GitHubReleaseInfo) -> Unit,
    onRetryDownload: (GitHubReleaseInfo) -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    when (state) {
        AppUpdateUiState.Idle -> Unit

        AppUpdateUiState.Checking -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                },
                title = {
                    Text(
                        text = localizedText("Memeriksa Pembaruan", "Checking for Updates"),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = localizedText(
                            "Menghubungi rilis terbaru di GitHub...",
                            "Checking the latest release on GitHub..."
                        ),
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_update_checking_cancel")
                    ) {
                        Text(localizedText("Tutup", "Close"))
                    }
                }
            )
        }

        is AppUpdateUiState.UpdateAvailable -> {
            val release = state.release
            val notesText = release.releaseNotes.ifBlank {
                localizedText(
                    "Pembaruan stabil dengan peningkatan performa dan perbaikan bug.",
                    "Stable update with performance improvements and bug fixes."
                )
            }
            AlertDialog(
                onDismissRequest = onDismiss,
                properties = DialogProperties(dismissOnClickOutside = false),
                icon = {
                    Icon(
                        imageVector = Icons.Default.SystemUpdate,
                        contentDescription = localizedText("Pembaruan Tersedia", "Update Available"),
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(30.dp)
                    )
                },
                title = {
                    Text(
                        text = localizedText("Pembaruan Tersedia", "Update Available"),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_app_update_available"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                    RoundedCornerShape(12.dp)
                                )
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = localizedText(
                                        "v$currentVersionName -> ${release.tagName}",
                                        "v$currentVersionName -> ${release.tagName}"
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (release.apkSizeBytes > 0L) {
                                    Text(
                                        text = "${release.apkFileName} (${AppUpdater.formatByteSize(release.apkSizeBytes)})",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Text(
                            text = localizedText("Catatan Rilis:", "Release Notes:"),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(10.dp)
                                .verticalScroll(rememberScrollState())
                        ) {
                            Text(
                                text = notesText,
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("text_update_release_notes")
                            )
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onConfirmUpdate(release) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_update_now")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = localizedText("Update Sekarang", "Update Now"),
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_update_later")
                    ) {
                        Text(localizedText("Nanti", "Later"))
                    }
                }
            )
        }

        is AppUpdateUiState.PermissionRequired -> {
            val release = state.release
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Default.SecurityUpdateGood,
                        contentDescription = localizedText("Izin Instalasi Diperlukan", "Install Permission Required"),
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = localizedText("Izinkan Instalasi Aplikasi", "Allow App Installation"),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = localizedText(
                            "Android memerlukan izin \"Instal aplikasi yang tidak dikenal\" agar SIMLAB dapat memasang pembaruan ${release.tagName}. Aktifkan izin di pengaturan, lalu unduhan akan dilanjutkan otomatis.",
                            "Android requires the \"Install unknown apps\" permission so SIMLAB can install update ${release.tagName}. Enable it in Settings and the download will resume automatically."
                        ),
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("dialog_update_permission_required")
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { onOpenInstallPermissionSettings(release) },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_open_install_permission_settings")
                    ) {
                        Text(localizedText("Buka Pengaturan", "Open Settings"))
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_cancel_install_permission")
                    ) {
                        Text(localizedText("Batal", "Cancel"))
                    }
                }
            )
        }

        is AppUpdateUiState.Downloading -> {
            val progress = state.progress
            val progressLabel = if (progress.isIndeterminate) {
                localizedText("Mengunduh...", "Downloading...")
            } else {
                "${progress.percent}%"
            }
            val sizeLabel = buildString {
                append(AppUpdater.formatByteSize(progress.downloadedBytes))
                if (progress.totalBytes > 0L) {
                    append(" / ")
                    append(AppUpdater.formatByteSize(progress.totalBytes))
                }
            }

            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                ),
                icon = {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = localizedText("Mengunduh Pembaruan", "Downloading Update"),
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = {
                    Text(
                        text = localizedText(
                            "Mengunduh ${state.release.tagName}",
                            "Downloading ${state.release.tagName}"
                        ),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dialog_app_update_progress"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (progress.isIndeterminate) {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .testTag("progress_app_update")
                            )
                        } else {
                            LinearProgressIndicator(
                                progress = { (progress.percent / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .testTag("progress_app_update")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sizeLabel,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = progressLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("text_update_progress_percent")
                            )
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    OutlinedButton(
                        onClick = onCancelDownload,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_cancel_update_download")
                    ) {
                        Text(localizedText("Batal", "Cancel"))
                    }
                }
            )
        }

        is AppUpdateUiState.Error -> {
            AlertDialog(
                onDismissRequest = onDismiss,
                icon = {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = localizedText("Gagal Memperbarui", "Update Error"),
                        tint = MaterialTheme.colorScheme.error
                    )
                },
                title = {
                    Text(
                        text = localizedText("Pembaruan Gagal", "Update Failed"),
                        fontWeight = FontWeight.Bold
                    )
                },
                text = {
                    Text(
                        text = state.message,
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("dialog_app_update_error")
                    )
                },
                confirmButton = {
                    if (state.retryRelease != null) {
                        Button(
                            onClick = { onRetryDownload(state.retryRelease) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_retry_update_download")
                        ) {
                            Text(localizedText("Coba Lagi", "Retry"))
                        }
                    } else {
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_close_update_error")
                        ) {
                            Text(localizedText("Tutup", "Close"))
                        }
                    }
                },
                dismissButton = {
                    if (state.retryRelease != null) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_dismiss_update_error")
                        ) {
                            Text(localizedText("Tutup", "Close"))
                        }
                    }
                }
            )
        }
    }
}
