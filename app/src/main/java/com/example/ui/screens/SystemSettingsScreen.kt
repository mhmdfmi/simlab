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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Domain
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.SystemConfigRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SchoolLogoImage
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.decodeLogoBitmapSafely
import com.example.ui.components.encodeSchoolLogoFromUri
import com.example.ui.theme.TealDark
import kotlinx.coroutines.launch

@Composable
fun SystemSettingsScreen(
    currentUserProfile: UserProfile?,
    systemConfigRepository: SystemConfigRepository,
    auditRepository: AuditRepository,
    onNavigateToRooms: () -> Unit,
    onNavigateToCategories: () -> Unit,
    onNavigateToDocumentManagement: () -> Unit,
    onNavigateToPersonnel: () -> Unit,
    onNavigateToClassesMajors: () -> Unit,
    onNavigateToSubjects: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val cachedLogo = remember { systemConfigRepository.getCachedSchoolLogoBase64(context) }
    val schoolLogoBase64 by systemConfigRepository
        .observeSchoolLogoBase64(context)
        .collectAsState(initial = cachedLogo)

    var pendingLogoBase64 by remember { mutableStateOf<String?>(null) }
    var isProcessingLogo by remember { mutableStateOf(false) }
    var showResetLogoConfirm by remember { mutableStateOf(false) }

    // Zero-permission Android Photo Picker (Play Policy compliant)
    val logoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isProcessingLogo = true
                val encodedResult = encodeSchoolLogoFromUri(context, uri)
                isProcessingLogo = false
                encodedResult
                    .onSuccess { encoded ->
                        pendingLogoBase64 = encoded
                    }
                    .onFailure { err ->
                        Toast.makeText(
                            context,
                            err.message ?: "Gagal memproses file logo sekolah.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
        }
    }

    if (currentUserProfile?.canManageSystemSettings != true) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Akses ditolak. Menu Pengaturan Sistem hanya tersedia untuk akun Creator Web.",
                color = Color(0xFFEF4444),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Column {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Pengaturan Sistem",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                SimlabStatusBadge(text = "Creator Web", variant = BadgeVariant.PURPLE)
            }
            Text(
                text = "Konfigurasi logo sekolah dan master data sistem laboratorium",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Section 1: Branding & School Logo Management (Creator Web Only)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = TealDark,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Logo Sekolah & Branding",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    SimlabStatusBadge(
                        text = if (schoolLogoBase64.isNotBlank()) "Logo Kustom" else "Default Sistem",
                        variant = if (schoolLogoBase64.isNotBlank()) BadgeVariant.SUCCESS else BadgeVariant.INFO
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(TealDark.copy(alpha = 0.12f))
                            .border(1.5.dp, TealDark.copy(alpha = 0.45f), RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        SchoolLogoImage(
                            logoBase64 = schoolLogoBase64,
                            contentDescription = "Preview Logo Sekolah",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "SMK Muhammadiyah 2 Cileungsi",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Logo ini tampil di layar login, header drawer navigasi, dan kartu dashboard seluruh pengguna.",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            logoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !isProcessingLogo,
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("btn_upload_school_logo")
                    ) {
                        if (isProcessingLogo) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ubah Logo", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (schoolLogoBase64.isNotBlank()) {
                        OutlinedButton(
                            onClick = { showResetLogoConfirm = true },
                            enabled = !isProcessingLogo,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("btn_reset_school_logo")
                        ) {
                            Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Section 2: Master Data & Infrastructure Sub-Menus
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "SUB MENU PENGATURAN SISTEM",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            SettingsMenuCard(
                title = "Ruangan Laboratorium",
                subtitle = "Tambah, ubah, atur kapasitas, lokasi, & penanggung jawab ruang lab",
                icon = Icons.Default.Domain,
                accentColor = TealDark,
                testTag = "btn_sys_rooms",
                onClick = onNavigateToRooms
            )

            SettingsMenuCard(
                title = "Kategori Aset",
                subtitle = "Kelola daftar kategori dropdown untuk inventaris alat & perangkat lab",
                icon = Icons.Default.Category,
                accentColor = Color(0xFF0284C7),
                testTag = "btn_sys_categories",
                onClick = onNavigateToCategories
            )

            SettingsMenuCard(
                title = "File & Folder Dokumen",
                subtitle = "Atur folder, hak akses per role/pengguna, ekstensi berkas, & batas kapasitas maks 8 MB",
                icon = Icons.Default.FolderShared,
                accentColor = Color(0xFF7C3AED),
                testTag = "btn_sys_doc_management",
                onClick = onNavigateToDocumentManagement
            )

            SettingsMenuCard(
                title = "Management Guru & Staff",
                subtitle = "Kelola daftar guru (wajib mapel & opsional wali kelas) serta staff",
                icon = Icons.Default.Group,
                accentColor = Color(0xFF059669),
                testTag = "btn_sys_personnel",
                onClick = onNavigateToPersonnel
            )

            SettingsMenuCard(
                title = "Management Kelas & Jurusan",
                subtitle = "Kelola jurusan, tingkatan letter (A-C, D, dst.), & kelas X-XII <Jurusan> <Letter>",
                icon = Icons.Default.Class,
                accentColor = Color(0xFFD97706),
                testTag = "btn_sys_classes_majors",
                onClick = onNavigateToClassesMajors
            )

            SettingsMenuCard(
                title = "Management Mata Pelajaran",
                subtitle = "Kelola master kode mapel, relasi kelas (Umum Romawi / checklist kelas), & jadwal KBM",
                icon = Icons.Default.MenuBook,
                accentColor = Color(0xFFDB2777),
                testTag = "btn_sys_subjects",
                onClick = onNavigateToSubjects
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // Confirmation Dialog for Applying New School Logo
    pendingLogoBase64?.let { newBase64 ->
        val previewBitmap = remember(newBase64) { decodeLogoBitmapSafely(newBase64) }
        AlertDialog(
            onDismissRequest = { if (!isProcessingLogo) pendingLogoBase64 = null },
            title = { Text("Terapkan Logo Sekolah Baru?", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (previewBitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(110.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(TealDark.copy(alpha = 0.1f))
                                .border(1.5.dp, TealDark, RoundedCornerShape(20.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewBitmap.asImageBitmap(),
                                contentDescription = "Preview Logo Baru",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }
                    Text(
                        text = "Logo sekolah di seluruh perangkat pengguna akan langsung diperbarui menggunakan gambar yang Anda unggah.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            isProcessingLogo = true
                            val res = systemConfigRepository.updateSchoolLogo(
                                logoBase64 = newBase64,
                                actorId = currentUserProfile.id,
                                actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                                context = context
                            )
                            isProcessingLogo = false
                            if (res.isSuccess) {
                                auditRepository.logActivity(
                                    actorId = currentUserProfile.id,
                                    actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                                    actorRole = currentUserProfile.role,
                                    action = "UPDATE_SCHOOL_LOGO",
                                    entityType = "SYSTEM_CONFIG",
                                    entityId = "branding",
                                    labId = "GLOBAL",
                                    details = "Memperbarui logo resmi sekolah pada pengaturan sistem"
                                )
                                pendingLogoBase64 = null
                                Toast.makeText(context, "Logo sekolah berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Gagal menyimpan logo: ${res.exceptionOrNull()?.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    enabled = !isProcessingLogo,
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                    modifier = Modifier.testTag("btn_confirm_save_logo")
                ) {
                    Text(if (isProcessingLogo) "Menyimpan..." else "Simpan Logo")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingLogoBase64 = null },
                    enabled = !isProcessingLogo
                ) {
                    Text("Batal")
                }
            }
        )
    }

    // Confirmation Dialog for Resetting Logo to Default
    if (showResetLogoConfirm) {
        SimlabConfirmDialog(
            title = "Reset Logo Sekolah?",
            message = "Apakah Anda yakin ingin mengembalikan logo sekolah ke gambar bawaan sistem?",
            confirmText = "Ya, Reset Default",
            icon = Icons.Default.RestartAlt,
            accentColor = Color(0xFFDC2626),
            confirmButtonTag = "btn_confirm_reset_logo",
            onDismiss = { showResetLogoConfirm = false },
            onConfirm = {
                showResetLogoConfirm = false
                coroutineScope.launch {
                    isProcessingLogo = true
                    val res = systemConfigRepository.resetSchoolLogo(
                        actorId = currentUserProfile.id,
                        actorName = currentUserProfile.name.ifBlank { currentUserProfile.email },
                        context = context
                    )
                    isProcessingLogo = false
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile.id,
                            actorName = currentUserProfile.name.ifBlank { "Creator Web" },
                            actorRole = currentUserProfile.role,
                            action = "RESET_SCHOOL_LOGO",
                            entityType = "SYSTEM_CONFIG",
                            entityId = "branding",
                            labId = "GLOBAL",
                            details = "Mengembalikan logo sekolah ke ikon bawaan sistem"
                        )
                        Toast.makeText(context, "Logo sekolah dikembalikan ke default.", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(
                            context,
                            "Gagal mereset logo: ${res.exceptionOrNull()?.message}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }
}
