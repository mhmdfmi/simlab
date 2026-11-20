package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuthRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.DetailRow
import com.example.ui.components.EditFullProfileDialog
import com.example.ui.components.JurusanBadge
import com.example.ui.components.LogoutConfirmDialog
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    userProfile: UserProfile?,
    authRepository: AuthRepository,
    auditRepository: AuditRepository,
    onSignOutComplete: () -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && userProfile != null) {
            coroutineScope.launch {
                try {
                    val inputStream = context.contentResolver.openInputStream(uri)
                    val originalBitmap = BitmapFactory.decodeStream(inputStream)
                    inputStream?.close()
                    if (originalBitmap != null) {
                        val scaledBitmap = Bitmap.createScaledBitmap(originalBitmap, 256, 256, true)
                        val outputStream = ByteArrayOutputStream()
                        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
                        val base64String = Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
                        val res = authRepository.updateUserProfile(
                            userId = userProfile.id,
                            name = userProfile.name,
                            phone = userProfile.phone,
                            position = userProfile.position,
                            nipNim = userProfile.nipNim,
                            username = userProfile.username,
                            address = userProfile.address,
                            avatarBase64 = base64String
                        )
                        if (res.isSuccess) {
                            auditRepository.logActivity(
                                actorId = userProfile.id,
                                actorName = userProfile.name,
                                actorRole = userProfile.role,
                                action = "UPDATE_AVATAR",
                                entityType = "USER",
                                entityId = userProfile.id,
                                labId = "GLOBAL",
                                details = "Memperbarui foto profil pengguna ${userProfile.name}"
                            )
                            Toast.makeText(context, "Foto profil berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Gagal mengunggah foto profil", Toast.LENGTH_SHORT).show()
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Gagal memproses gambar: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val avatarBitmap = remember(userProfile?.avatarBase64) {
        if (!userProfile?.avatarBase64.isNullOrBlank()) {
            runCatching {
                val decodedBytes = Base64.decode(userProfile!!.avatarBase64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(decodedBytes, 0, decodedBytes.size)
            }.getOrNull()
        } else null
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Profil & Pengaturan Akun", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text("Kelola biodata pengelola & pengaturan keamanan", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedButton(onClick = { showEditProfileDialog = true }, shape = RoundedCornerShape(10.dp)) {
                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Edit Profil", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Profile Card
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp)).padding(18.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier = Modifier.size(76.dp).clip(CircleShape).background(TealDark.copy(alpha = 0.2f))
                            .border(2.dp, TealLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (avatarBitmap != null) {
                            Image(bitmap = avatarBitmap.asImageBitmap(), contentDescription = "Foto Profil", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Default.AccountCircle, contentDescription = "Avatar", tint = TealLight, modifier = Modifier.size(60.dp))
                        }
                    }
                    Box(
                        modifier = Modifier.size(28.dp).clip(CircleShape).background(TealDark).border(1.5.dp, Color.White, CircleShape)
                            .clickable { imagePickerLauncher.launch("image/*") },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Ganti Foto", tint = Color.White, modifier = Modifier.size(14.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(userProfile?.name?.ifBlank { "Pengelola Lab" } ?: "Pengelola Lab", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (!userProfile?.username.isNullOrBlank()) {
                    Text("@${userProfile!!.username}", fontSize = 12.sp, color = TealLight, fontWeight = FontWeight.SemiBold)
                }
                Text(userProfile?.email ?: "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SimlabStatusBadge(text = userProfile?.userRole?.shortName ?: "Staf Lab", variant = BadgeVariant.PURPLE)
                    JurusanBadge(
                        majorCode = if (userProfile?.isPermanentCreatorWeb == true) "GLOBAL" else userProfile?.assignedMajorCode.orEmpty(),
                        isSharedRoom = userProfile?.isPermanentCreatorWeb == true
                    )
                }
            }
        }

        // Biodata Card
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = TealDark, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Informasi Biodata & Kontak", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                DetailRow(label = "Jurusan Utama", value = userProfile?.effectiveMajorLabel() ?: "Belum Diatur")
                DetailRow(label = "NIP / NIM", value = userProfile?.nipNim?.ifBlank { "Belum diisi" } ?: "Belum diisi")
                DetailRow(label = "Jabatan / Unit", value = userProfile?.position?.ifBlank { "Tenaga Pendidik / Staf" } ?: "Tenaga Pendidik / Staf")
                DetailRow(label = "WhatsApp / Telepon", value = userProfile?.phone?.ifBlank { "Belum diisi" } ?: "Belum diisi")
                DetailRow(label = "Alamat Domisili", value = userProfile?.address?.ifBlank { "Belum diisi" } ?: "Belum diisi")
            }
        }

        // Security Card
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Security, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pengaturan Keamanan & Sesi", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Text("• Mode Otentikasi: Google Cloud Identity (Single Sign-On SSO)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("• Status Akun: Aktif & Terverifikasi (Email Validated)", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("• Isolasi Jurusan: Data terfilter otomatis sesuai jurusan utama & ruang bersama", fontSize = 11.sp, color = TealLight, fontWeight = FontWeight.SemiBold)
                Text("• Keamanan Sesi: Enkripsi End-to-End dengan Firebase Firestore Rules", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Assigned Labs Scope
        Box(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = TealDark, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Cakupan Tanggung Jawab Laboratorium", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                Spacer(modifier = Modifier.height(8.dp))
                val majorLabel = userProfile?.effectiveMajorLabel() ?: "Belum Diatur"
                val labsDesc = when {
                    userProfile?.isPermanentCreatorWeb == true ->
                        "Akses Penuh Lintas Jurusan — Creator Web Permanen dapat memonitor dan mengelola seluruh laboratorium & ruang bersama."
                    userProfile?.userRole == UserRole.KAPROG ->
                        "Kaprog Jurusan $majorLabel — Mengawasi & menyetujui seluruh laboratorium milik jurusan $majorLabel serta Ruang Bersama."
                    userProfile?.assignedLabIds.isNullOrEmpty() ->
                        "Jurusan $majorLabel — Belum ada penugasan laboratorium spesifik (hubungi Creator Web Permanen)."
                    else ->
                        "Jurusan $majorLabel — Terbatas pada lab penugasan: ${userProfile!!.assignedLabIds.joinToString(", ")}"
                }
                Text(labsDesc, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 18.sp)
            }
        }

        if (userProfile?.isProgramAdmin == true) {
            Box(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(16.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Tune, contentDescription = null, tint = TealDark, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Parameter Sistem Operasional Lab", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    Text("• Jam Operasional Lab: Mengikuti konfigurasi jam kerja sekolah pada Pengaturan Sistem", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("• Batas Maksimal Pinjam Alat: 7 Hari Kalender", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("• Pengingat Otomatis: Jatuh tempo peminjaman & jadwal KBM terdekat", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Button(
            onClick = { showLogoutConfirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_sign_out")
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Keluar dari Akun", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Versi Aplikasi v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showEditProfileDialog && userProfile != null) {
        EditFullProfileDialog(
            user = userProfile,
            onDismiss = { showEditProfileDialog = false },
            onSubmit = { name, phone, position, nipNim, username, address ->
                coroutineScope.launch {
                    val res = authRepository.updateUserProfile(userProfile.id, name, phone, position, nipNim, username, address)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = userProfile.id,
                            actorName = name.trim().ifBlank { userProfile.name },
                            actorRole = userProfile.role,
                            action = "UPDATE_PROFILE",
                            entityType = "USER",
                            entityId = userProfile.id,
                            labId = "GLOBAL",
                            details = "Memperbarui profil & biodata akun ${userProfile.email}"
                        )
                        Toast.makeText(context, "Profil berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                        showEditProfileDialog = false
                    } else {
                        Toast.makeText(context, "Gagal update: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            userEmail = userProfile?.email,
            onDismiss = { showLogoutConfirm = false },
            onConfirmLogout = {
                showLogoutConfirm = false
                coroutineScope.launch {
                    if (userProfile != null) {
                        auditRepository.logActivity(userProfile.id, userProfile.name, userProfile.role, "LOGOUT", "AUTH", userProfile.id, "GLOBAL", "Keluar dari akun (${userProfile.email})")
                    }
                    authRepository.signOut(credentialManager = credentialManager, scope = coroutineScope, onComplete = onSignOutComplete)
                }
            }
        )
    }
}
