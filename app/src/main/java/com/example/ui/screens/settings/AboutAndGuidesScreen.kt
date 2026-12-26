package com.example.ui.screens.settings

import android.os.Build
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.SchoolLogoImage
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.localizedText
import com.example.util.AppIntegrityGuard
import com.example.util.AppUpdater
import com.example.util.GitHubReleaseInfo
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AboutAndGuidesScreen(
    userProfile: UserProfile?,
    schoolName: String,
    schoolLogoBase64: String,
    onCheckAppUpdates: () -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val updater = remember { AppUpdater() }
    val integrity = remember { AppIntegrityGuard.verifyAppSigningIntegrity(context) }

    var releases by remember {
        mutableStateOf(AppUpdater.getCachedReleaseHistory(context).take(AppUpdater.MAX_RELEASE_HISTORY))
    }
    var isLoadingReleases by remember { mutableStateOf(true) }
    var releaseLoadError by remember { mutableStateOf<String?>(null) }
    var expandedReleaseTag by remember { mutableStateOf<String?>(null) }
    var selectedGuideRole by remember(userProfile?.userRole) {
        mutableStateOf(userProfile?.userRole ?: UserRole.STAF_LAB)
    }

    fun loadChangelog() {
        coroutineScope.launch {
            isLoadingReleases = true
            releaseLoadError = null
            updater.fetchReleaseHistory(context = context, limit = AppUpdater.MAX_RELEASE_HISTORY)
                .onSuccess { list ->
                    if (list.isNotEmpty()) {
                        releases = list.take(AppUpdater.MAX_RELEASE_HISTORY)
                        if (expandedReleaseTag == null) {
                            expandedReleaseTag = releases.first().tagName
                        }
                    }
                    isLoadingReleases = false
                }
                .onFailure { err ->
                    isLoadingReleases = false
                    if (releases.isEmpty()) {
                        releaseLoadError = SimlabStrings.localizeMessage(
                            err.message,
                            lang,
                            "Gagal memuat riwayat rilis dari GitHub.",
                            "Failed to load release history from GitHub."
                        )
                    }
                }
        }
    }

    LaunchedEffect(Unit) {
        loadChangelog()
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
            title = localizedText("Tentang & Panduan", "About & Guides"),
            subtitle = localizedText(
                "Versi aplikasi, 5 rilis terbaru & hak akses peran",
                "App version, latest 5 releases & role permissions"
            ),
            leadingIcon = Icons.Default.Info
        )

        // Section 1: App Identity & Integrity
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(primary.copy(alpha = 0.12f))
                        .border(1.dp, primary.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    SchoolLogoImage(
                        logoBase64 = schoolLogoBase64,
                        contentDescription = "SIMLAB Logo",
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "SIMLAB",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = schoolName.ifBlank { "Sistem Informasi Manajemen Laboratorium" },
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    SimlabStatusBadge(
                        text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                        variant = BadgeVariant.INFO
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            DetailRow(
                label = localizedText("Perangkat", "Device"),
                value = "${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE})"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = primary, modifier = Modifier.size(17.dp))
                    Text(
                        text = localizedText("Integritas Penandatanganan APK", "APK Signing Integrity"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                SimlabStatusBadge(
                    text = if (integrity.isTrusted) {
                        localizedText("Terverifikasi", "Verified")
                    } else {
                        localizedText("Tidak Cocok", "Mismatch")
                    },
                    variant = if (integrity.isTrusted) BadgeVariant.SUCCESS else BadgeVariant.DANGER
                )
            }

            Button(
                onClick = onCheckAppUpdates,
                colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_about_check_updates")
            ) {
                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = localizedText("Periksa Pembaruan Aplikasi", "Check for App Updates"),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Section 2: GitHub Release Changelog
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
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.HistoryEdu, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                    Text(
                        text = localizedText("Changelog Rilis (5 Terbaru)", "Release Changelog (Latest 5)"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (isLoadingReleases) {
                    com.example.ui.components.shared.SimlabWaveDots(color = primary, dotSize = 5.dp, spacing = 4.dp)
                } else {
                    TextButton(
                        onClick = { loadChangelog() },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("btn_reload_changelog")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.refresh(lang), fontSize = 11.5.sp)
                    }
                }
            }

            if (isLoadingReleases && releases.isEmpty()) {
                com.example.ui.components.shared.SimlabShimmerList(
                    itemCount = 3,
                    itemHeight = 62.dp,
                    spacing = 8.dp,
                    testTag = "changelog_loading_skeleton"
                )
            } else if (releases.isEmpty()) {
                Text(
                    text = releaseLoadError ?: localizedText(
                        "Belum ada catatan rilis yang tersedia secara lokal maupun dari GitHub.",
                        "No release notes are available locally or from GitHub yet."
                    ),
                    fontSize = 12.sp,
                    color = if (releaseLoadError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                releases.forEach { release ->
                    val expanded = expandedReleaseTag == release.tagName
                    ReleaseChangelogRow(
                        release = release,
                        expanded = expanded,
                        isCurrent = release.tagName.removePrefix("v").equals(BuildConfig.VERSION_NAME, ignoreCase = true),
                        onToggle = {
                            expandedReleaseTag = if (expanded) null else release.tagName
                        }
                    )
                }
            }
        }

        // Section 3: Interactive Role & Permissions Guide
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Panduan Peran & Hak Akses", "Role & Permissions Guide"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                UserRole.entries.forEach { role ->
                    val selected = selectedGuideRole == role
                    FilterChip(
                        selected = selected,
                        onClick = { selectedGuideRole = role },
                        label = {
                            Text(
                                text = when (role) {
                                    UserRole.CREATOR_WEB -> "Creator Web"
                                    UserRole.KAPROG -> "Kaprog"
                                    UserRole.KEPALA_LAB_TIK -> localizedText("Kepala Lab", "Head of Lab")
                                    UserRole.STAF_LAB -> localizedText("Staf Lab", "Lab Staff")
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary,
                            selectedLabelColor = onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("chip_role_guide_${role.code}")
                    )
                }
            }

            val guidePoints = remember(selectedGuideRole, lang) {
                when (selectedGuideRole) {
                    UserRole.CREATOR_WEB -> listOf(
                        SimlabStrings.pick(lang, "Akses global ke seluruh jurusan dan seluruh ruang laboratorium.", "Global access across all majors and all laboratory rooms."),
                        SimlabStrings.pick(lang, "Mengelola master data, akun pengguna, undangan, pemblokiran, dan konfigurasi server.", "Manages master data, user accounts, invitations, bans, and server configs."),
                        SimlabStrings.pick(lang, "Satu-satunya peran yang dapat mengatur Kebijakan Sistem, Format Kode/QR, Mode Pemeliharaan, Kepala Lab & Kaprog Penandatangan Laporan, serta Pengelola Lab.", "Only role authorized to configure System Policies, Asset Code/QR presets, Maintenance Mode, Report Signatories (Kepala Lab & Kaprog), and Lab Managers."),
                        SimlabStrings.pick(lang, "Dapat mengakses Backup/Restore JSON, Data Health, Import Massal, dan Radar Keamanan Audit.", "Full access to JSON Backup/Restore, Data Health, Bulk Import, and Security Audit Radar."),
                        SimlabStrings.pick(lang, "Pengajuan Alat & Bahan & Cetak Laporan: menyaring item pengajuan disetujui serta mencetak Laporan Inventaris dan Formulir Pengajuan (PDF/Word) dengan tanda tangan opsional.", "Procurement & Official Reports: screens approved requests and generates Inventory Reports & Procurement Forms (PDF/Word) with configurable signatures.")
                    )
                    UserRole.KAPROG -> listOf(
                        SimlabStrings.pick(lang, "Memantau seluruh ruang laboratorium pada jurusan & ruang lab yang ditugaskan.", "Monitors all lab rooms within assigned major and lab scopes."),
                        SimlabStrings.pick(lang, "Menerima ringkasan analitik, status koneksi cloud di Dashboard, serta persetujuan laporan & peminjaman.", "Views analytics summaries, Dashboard cloud status, and approves reports & bookings."),
                        SimlabStrings.pick(lang, "Dapat mencetak Laporan Inventaris & Formulir Pengajuan resmi (PDF/Word) dalam scope serta mengatur tanda tangan digital opt-in di Profil.", "Can print official Inventory Reports & Procurement Forms (PDF/Word) within scope and configure opt-in digital signature in Profile."),
                        SimlabStrings.pick(lang, "Pengajuan Alat & Bahan: membuat pengajuan dan menyetujui tahap Kaprog pada pengajuan lab/jurusan tugasnya.", "Equipment & Supply Requests: submits requests and approves the Kaprog stage within assigned labs/majors."),
                        SimlabStrings.pick(lang, "Tidak dapat mengubah pengaturan master sistem Creator Web atau menghapus log audit permanen.", "Cannot modify Creator Web master settings or delete permanent audit logs.")
                    )
                    UserRole.KEPALA_LAB_TIK -> listOf(
                        SimlabStrings.pick(lang, "Mengelola inventaris aset, bahan habis pakai (BHP), workstation PC, dan opname stok di lab tugasnya.", "Manages asset inventory, consumables, PC workstations, and stock opname in assigned labs."),
                        SimlabStrings.pick(lang, "Menyetujui/menolak peminjaman alat, peminjaman ruang lab, serta memverifikasi laporan kerusakan.", "Approves/rejects equipment & room loans and verifies damage reports."),
                        SimlabStrings.pick(lang, "Menjadwalkan dan menyelesaikan tugas perawatan berkala, mencetak label QR aset, serta mencetak Laporan Resmi (PDF/Word) dan mengatur tanda tangan digital opt-in di Profil.", "Schedules & completes maintenance tasks, prints asset QR labels, prints Official Reports (PDF/Word), and manages opt-in digital signature in Profile."),
                        SimlabStrings.pick(lang, "Pengajuan Alat & Bahan: membuat pengajuan serta menyetujui tahap Kepala Lab di lab tugasnya.", "Equipment & Supply Requests: submits requests and approves the Kepala Lab stage in assigned labs."),
                        SimlabStrings.pick(lang, "Terkunci dalam mode baca-saja sementara apabila Creator Web mengaktifkan Mode Pemeliharaan.", "Temporarily placed in read-only mode when Creator Web enables Maintenance Mode.")
                    )
                    UserRole.STAF_LAB -> listOf(
                        SimlabStrings.pick(lang, "CRUD penuh pada 9 modul operasional lab dalam scope: Inventaris (+ workstation PC), BHP, Booking Ruang Lab, Peminjaman Alat, Jadwal & KBM, Buku Log Shift, Laporan Kerusakan, Opname Stok (draft/finalisasi), dan Perawatan.", "Full CRUD across 9 scoped operational modules: Inventory (+ PC workstations), Consumables, Lab Bookings, Equipment Loans, Schedules & KBM, Shift Logs, Damage Reports, Stock Opname (draft/finalize), and Maintenance."),
                        SimlabStrings.pick(lang, "Membuat, menyunting, menyetujui, mengembalikan pinjaman, hingga menghapus rekaman operasional sesuai batas keamanan (pinjaman hanya bisa dihapus saat status Kembali; opname Final tetap terkunci).", "Creates, edits, approves, processes returns, and deletes operational records within safety guards (loans require Returned status to delete; Finalized opname remains immutable)."),
                        SimlabStrings.pick(lang, "Pengajuan Alat & Bahan & Cetak Laporan: membuat pengajuan, mencetak Laporan Inventaris/Formulir Pengajuan (PDF/Word) untuk lab scope, serta mengatur tanda tangan digital opt-in di Profil.", "Procurement & Official Reports: creates requests, prints Inventory Reports/Procurement Forms (PDF/Word) for scoped labs, and manages opt-in digital signature in Profile."),
                        SimlabStrings.pick(lang, "Analitik terbuka khusus untuk lab & jurusan tugasnya, Dokumen mengikuti aturan admin lab, dan log audit menampilkan aktivitas milik sendiri.", "Analytics is scoped to assigned labs & major, Documents follow lab admin rules, and activity audit shows personal history.")
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                guidePoints.forEach { point ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(15.dp)
                        )
                        Text(
                            text = point,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun ReleaseChangelogRow(
    release: GitHubReleaseInfo,
    expanded: Boolean,
    isCurrent: Boolean,
    onToggle: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(
                1.dp,
                if (isCurrent) primary.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onToggle)
            .padding(12.dp)
            .testTag("changelog_item_${release.tagName}"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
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
                Text(
                    text = release.tagName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
                if (isCurrent) {
                    SimlabStatusBadge(
                        text = localizedText("Terpasang", "Installed"),
                        variant = BadgeVariant.SUCCESS,
                        fontSize = 9.5.sp
                    )
                }
                if (release.publishedAt.isNotBlank()) {
                    Text(
                        text = release.publishedAt,
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) localizedText("Tutup", "Collapse") else localizedText("Buka", "Expand"),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
        if (expanded) {
            Text(
                text = release.releaseNotes.ifBlank {
                    SimlabStrings.pick(lang, "Pembaruan stabilitas dan perbaikan bug.", "Stability updates and bug fixes.")
                },
                fontSize = 11.5.sp,
                lineHeight = 16.5.sp,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
