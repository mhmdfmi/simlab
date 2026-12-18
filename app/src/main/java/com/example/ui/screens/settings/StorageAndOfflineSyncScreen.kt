package com.example.ui.screens.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FolderDelete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.shared.CloudSyncState
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.shared.FirestoreProvider
import com.example.data.repository.shared.SyncErrorCategory
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import com.example.util.AppUpdater
import com.example.util.CacheStorageManager
import com.example.util.StorageScanSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StorageAndOfflineSyncScreen(
    cloudSyncStatus: CloudSyncStatus,
    generalInfo: SystemGeneralInfo
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val haptic = rememberAppHaptic()
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    var scanSummary by remember { mutableStateOf(StorageScanSummary()) }
    var isScanning by remember { mutableStateOf(true) }
    var isSyncingCloud by remember { mutableStateOf(false) }
    var showClearAllConfirm by remember { mutableStateOf(false) }
    var clearingBucketId by remember { mutableStateOf<String?>(null) }

    fun rescanStorage() {
        coroutineScope.launch {
            isScanning = true
            val result = withContext(Dispatchers.IO) { CacheStorageManager.scan(context) }
            scanSummary = result
            isScanning = false
        }
    }

    LaunchedEffect(Unit) {
        rescanStorage()
    }

    val syncBadgeVariant = when (cloudSyncStatus.state) {
        CloudSyncState.ONLINE_SYNCED -> BadgeVariant.SUCCESS
        CloudSyncState.SYNCING_PENDING_WRITES -> BadgeVariant.WARNING
        CloudSyncState.OFFLINE_CACHE -> BadgeVariant.DANGER
        CloudSyncState.SERVER_ERROR -> BadgeVariant.DANGER
    }
    val syncStatusIcon = when (cloudSyncStatus.state) {
        CloudSyncState.ONLINE_SYNCED -> Icons.Default.CloudDone
        CloudSyncState.SYNCING_PENDING_WRITES -> Icons.Default.CloudSync
        CloudSyncState.OFFLINE_CACHE -> Icons.Default.CloudOff
        CloudSyncState.SERVER_ERROR -> Icons.Default.ErrorOutline
    }
    val syncTitle = when (cloudSyncStatus.state) {
        CloudSyncState.ONLINE_SYNCED -> localizedText("Cloud Firebase Tersinkronisasi", "Firebase Cloud Synced")
        CloudSyncState.SYNCING_PENDING_WRITES -> localizedText("Mengirim Antrean Data Offline...", "Syncing Offline Queue...")
        CloudSyncState.OFFLINE_CACHE -> localizedText("Mode Cache Offline Aktif", "Offline Cache Mode Active")
        CloudSyncState.SERVER_ERROR -> when (cloudSyncStatus.errorCategory) {
            SyncErrorCategory.PERMISSION_DENIED -> localizedText(
                "Akses Cloud Ditolak (PERMISSION_DENIED)",
                "Cloud Access Denied (PERMISSION_DENIED)"
            )
            SyncErrorCategory.UNAUTHENTICATED -> localizedText(
                "Sesi Autentikasi Cloud Berakhir (UNAUTHENTICATED)",
                "Cloud Authentication Required (UNAUTHENTICATED)"
            )
            SyncErrorCategory.UNAVAILABLE -> localizedText(
                "Layanan Server Firestore Tidak Tersedia",
                "Firestore Server Unavailable"
            )
            SyncErrorCategory.NETWORK -> localizedText(
                "Gangguan Jaringan / Timeout Sinkronisasi",
                "Sync Network / Timeout Issue"
            )
            else -> localizedText("Sinkronisasi Cloud Bermasalah", "Cloud Sync Error")
        }
    }
    val lastSyncLabel = remember(cloudSyncStatus.lastServerSyncAtMs, generalInfo.timeZoneId, lang) {
        if (cloudSyncStatus.lastServerSyncAtMs > 0L) {
            SystemConfigRepository.formatTimestampInZone(cloudSyncStatus.lastServerSyncAtMs, generalInfo.timeZoneId)
        } else {
            SimlabStrings.pick(lang, "Menunggu sinkronisasi server", "Waiting for server sync")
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
            title = localizedText("Penyimpanan & Sinkronisasi", "Storage & Offline Sync"),
            subtitle = localizedText(
                "Pantau antrean tulis offline Firebase Cloud & bersihkan cache sementara",
                "Monitor Firebase Cloud offline write queue & clear temporary caches"
            ),
            leadingIcon = Icons.Default.Storage,
            trailingContent = {
                SimlabStatusBadge(
                    text = when (cloudSyncStatus.state) {
                        CloudSyncState.ONLINE_SYNCED -> localizedText("Online", "Online")
                        CloudSyncState.SYNCING_PENDING_WRITES -> localizedText("Antrean", "Queued")
                        CloudSyncState.OFFLINE_CACHE -> localizedText("Offline", "Offline")
                        CloudSyncState.SERVER_ERROR -> localizedText("Gangguan", "Error")
                    },
                    variant = syncBadgeVariant
                )
            }
        )

        // Cloud Sync Live Card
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(syncStatusIcon, contentDescription = null, tint = primary, modifier = Modifier.size(22.dp))
                    Text(
                        text = syncTitle,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (cloudSyncStatus.pendingWriteCountEstimate > 0 || cloudSyncStatus.hasPendingWrites) {
                    SimlabStatusBadge(
                        text = localizedText(
                            "${cloudSyncStatus.pendingWriteCountEstimate.coerceAtLeast(1)} Antrean",
                            "${cloudSyncStatus.pendingWriteCountEstimate.coerceAtLeast(1)} Queued"
                        ),
                        variant = BadgeVariant.WARNING
                    )
                }
            }

            DetailRow(
                label = localizedText("Koneksi Jaringan", "Network Connection"),
                value = if (cloudSyncStatus.isNetworkOnline) {
                    localizedText("Terhubung Internet", "Internet Connected")
                } else {
                    localizedText("Terputus (Offline)", "Disconnected (Offline)")
                }
            )
            DetailRow(
                label = localizedText("Sumber Bacaan Data", "Active Read Source"),
                value = if (cloudSyncStatus.isServingFromCache) {
                    localizedText("Cache Lokal SQLite", "Local SQLite Cache")
                } else {
                    localizedText("Server Firebase Real-Time", "Firebase Real-Time Server")
                }
            )
            DetailRow(
                label = localizedText("Sinkron Server Terakhir", "Last Server Sync"),
                value = "$lastSyncLabel (${generalInfo.shortZoneTag})"
            )
            if (cloudSyncStatus.lastError.isNotBlank() ||
                cloudSyncStatus.errorCode.isNotBlank() ||
                cloudSyncStatus.heartbeatAuthHalted
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(12.dp)
                        .testTag("sync_diagnostic_card")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = localizedText("Diagnostik Gangguan Sinkronisasi", "Sync Failure Diagnostics"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        if (cloudSyncStatus.errorSourceKey.isNotBlank()) {
                            DetailRow(
                                label = localizedText("Sumber", "Source"),
                                value = cloudSyncStatus.errorSourceKey
                            )
                        }
                        if (cloudSyncStatus.errorCode.isNotBlank()) {
                            DetailRow(
                                label = localizedText("Kode / Kategori", "Code / Category"),
                                value = "${cloudSyncStatus.errorCode} (${cloudSyncStatus.errorCategory.name})"
                            )
                        }
                        if (cloudSyncStatus.errorOperation.isNotBlank()) {
                            DetailRow(
                                label = localizedText("Operasi", "Operation"),
                                value = cloudSyncStatus.errorOperation
                            )
                        }
                        if (cloudSyncStatus.errorDocumentPath.isNotBlank()) {
                            DetailRow(
                                label = localizedText("Dokumen / Path", "Document / Path"),
                                value = cloudSyncStatus.errorDocumentPath
                            )
                        }
                        if (cloudSyncStatus.heartbeatAuthHalted) {
                            Text(
                                text = localizedText(
                                    "Retry otomatis dihentikan setelah 1x refresh token gagal. Verifikasi email/status akun aktif di /users/{uid}, atau tekan Sinkronkan Ulang Cloud untuk mencoba manual.",
                                    "Automatic retries halted after single token refresh failed. Verify active approved /users/{uid} profile or tap Resync Cloud manually."
                                ),
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        if (cloudSyncStatus.lastError.isNotBlank()) {
                            Text(
                                text = "${localizedText("Detail error:", "Error detail:")} ${cloudSyncStatus.lastError}",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            }

            // Offline Write Behavior Guide Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(primary.copy(alpha = 0.08f))
                    .border(1.dp, primary.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                    .padding(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = localizedText("Cara Kerja Perubahan Data Saat Offline", "How Offline Data Changes Work"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = primary
                    )
                    Text(
                        text = localizedText(
                            "• Perubahan standar (buku log, pengaturan, catatan) otomatis masuk antrean lokal dan langsung diunggah ke Cloud Firebase begitu internet tersambung.\n• Operasi stok & approval kritikal (stok aset, pinjam/kembali alat, lapor kerusakan, stok BHP) mewajibkan koneksi server aktif agar tidak terjadi bentrok jumlah stok antar staf.",
                            "• Standard edits (shift logs, settings, notes) are queued locally and automatically synced to Firebase Cloud once internet returns.\n• Critical stock & approval actions (asset stock, equipment loans/returns, damage reports, consumables) require an active server connection to prevent stock collisions across staff."
                        ),
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = {
                        haptic(HapticFeedbackType.LongPress)
                        coroutineScope.launch {
                            isSyncingCloud = true
                            FirestoreProvider.resetNetworkAndWait(context)
                            isSyncingCloud = false
                            rescanStorage()
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(
                                    lang,
                                    "Sinkronisasi cloud Firebase dijalankan.",
                                    "Firebase cloud resync triggered."
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    },
                    enabled = !isSyncingCloud,
                    colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_force_cloud_sync")
                ) {
                    if (isSyncingCloud) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), color = onPrimary, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = localizedText("Sinkronkan Ulang Cloud", "Resync Cloud"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                OutlinedButton(
                    onClick = {
                        haptic(HapticFeedbackType.TextHandleMove)
                        val diag = CacheStorageManager.buildDiagnosticsText(scanSummary, cloudSyncStatus, lang)
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(ClipData.newPlainText("SIMLAB Diagnostics", diag))
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Ringkasan diagnostik disalin ke papan klip.",
                                "Diagnostics summary copied to clipboard."
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_copy_sync_diagnostics")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = primary, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = localizedText("Salin Diagnostik", "Copy Diagnostics"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = primary
                    )
                }
            }
        }

        // Protected Offline Database Card
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF059669).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = Color(0xFF059669), modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = localizedText("Basis Data Offline Dilindungi", "Protected Offline Database"),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Cache SQLite Firestore & preferensi pengguna (${AppUpdater.formatByteSize(scanSummary.protectedOfflineDataBytes)}) tidak pernah ikut terhapus saat membersihkan cache.",
                        "Firestore SQLite cache & user preferences (${AppUpdater.formatByteSize(scanSummary.protectedOfflineDataBytes)}) are never deleted when clearing caches."
                    ),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Disposable Caches Section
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = localizedText("Cache Sementara Aplikasi", "Temporary App Caches"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Total dapat dibersihkan: ${AppUpdater.formatByteSize(scanSummary.totalClearableBytes)}",
                            "Total clearable: ${AppUpdater.formatByteSize(scanSummary.totalClearableBytes)}"
                        ),
                        fontSize = 11.5.sp,
                        color = primary,
                        fontWeight = FontWeight.Medium
                    )
                }
                if (isScanning) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            }

            scanSummary.buckets.forEachIndexed { index, bucket ->
                if (index > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = bucket.localizedTitle(lang),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = bucket.localizedDescription(lang),
                            fontSize = 10.5.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${AppUpdater.formatByteSize(bucket.sizeBytes)} • ${bucket.fileCount} ${localizedText("berkas", "files")}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = primary
                        )
                    }

                    TextButton(
                        onClick = {
                            haptic(HapticFeedbackType.LongPress)
                            coroutineScope.launch {
                                clearingBucketId = bucket.id
                                val freed = withContext(Dispatchers.IO) {
                                    CacheStorageManager.clearBucket(context, bucket.id)
                                }
                                clearingBucketId = null
                                rescanStorage()
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(
                                        lang,
                                        "Cache dibersihkan (${AppUpdater.formatByteSize(freed)}).",
                                        "Cache cleared (${AppUpdater.formatByteSize(freed)})."
                                    ),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        enabled = bucket.sizeBytes > 0L && clearingBucketId == null,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_clear_bucket_${bucket.id}")
                    ) {
                        Icon(
                            Icons.Default.FolderDelete,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = localizedText("Hapus", "Clear"),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = { showClearAllConfirm = true },
                enabled = scanSummary.totalClearableBytes > 0L && clearingBucketId == null,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_clear_all_caches")
            ) {
                Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = localizedText("Hapus Semua Cache Sementara", "Clear All Temporary Caches"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFDC2626)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    if (showClearAllConfirm) {
        SimlabConfirmDialog(
            title = localizedText("Hapus Semua Cache Sementara?", "Clear All Temporary Caches?"),
            message = localizedText(
                "File ekspor laporan sementara, pratinjau dokumen, gambar kamera sementara, dan installer APK lama akan dihapus. Data Firebase offline Anda tetap aman.",
                "Temporary report exports, document previews, camera temp images, and old APK installers will be deleted. Your offline Firebase data remains untouched."
            ),
            confirmText = localizedText("Hapus Cache", "Clear Caches"),
            icon = Icons.Default.DeleteSweep,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_clear_all_caches",
            onDismiss = { showClearAllConfirm = false },
            onConfirm = {
                showClearAllConfirm = false
                haptic(HapticFeedbackType.LongPress)
                coroutineScope.launch {
                    clearingBucketId = "ALL"
                    val freed = withContext(Dispatchers.IO) {
                        CacheStorageManager.clearAllDisposableCaches(context)
                    }
                    clearingBucketId = null
                    rescanStorage()
                    Toast.makeText(
                        context,
                        SimlabStrings.pick(
                            lang,
                            "Berhasil membebaskan ${AppUpdater.formatByteSize(freed)}.",
                            "Freed ${AppUpdater.formatByteSize(freed)}."
                        ),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
    }
}
