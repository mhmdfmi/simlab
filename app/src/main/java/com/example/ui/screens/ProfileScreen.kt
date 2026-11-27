package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.data.model.Lab
import com.example.data.model.LoginHistoryEntry
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.SystemConfigRepository
import com.example.data.repository.SystemGeneralInfo
import com.example.ui.components.BadgeVariant
import com.example.ui.components.DetailRow
import com.example.ui.components.EditFullProfileDialog
import com.example.ui.components.JurusanBadge
import com.example.ui.components.LogoutConfirmDialog
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.encodeSchoolLogoFromUri
import com.example.ui.components.rememberAsyncBase64ImageBitmap
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    userProfile: UserProfile?,
    authRepository: AuthRepository,
    auditRepository: AuditRepository,
    onSignOutComplete: () -> Unit,
    labs: List<Lab> = emptyList(),
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    recentLoginHistory: List<LoginHistoryEntry> = emptyList()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null && userProfile != null) {
            isUploadingAvatar = true
            coroutineScope.launch {
                try {
                    val encodedRes = encodeSchoolLogoFromUri(
                        context = context,
                        uri = uri,
                        maxDimensionPx = 256,
                        maxBase64Chars = 250_000
                    )
                    val base64String = encodedRes.getOrElse { err ->
                        Toast.makeText(context, "Gagal memproses gambar: ${err.message}", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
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
                } finally {
                    isUploadingAvatar = false
                }
            }
        }
    }

    val avatarBitmap = rememberAsyncBase64ImageBitmap(userProfile?.avatarBase64.orEmpty())
    val accentColor = MaterialTheme.colorScheme.primary
    val onAccentColor = MaterialTheme.colorScheme.onPrimary

    val latestHistory = recentLoginHistory.firstOrNull()
    val effectiveLastLoginMs = when {
        (userProfile?.lastLoginAtMs ?: 0L) > 0L -> userProfile!!.lastLoginAtMs
        (latestHistory?.timestampMs ?: 0L) > 0L -> latestHistory!!.timestampMs
        else -> 0L
    }
    val effectiveLastDevice = userProfile?.lastLoginDevice?.ifBlank { null }
        ?: latestHistory?.deviceName?.ifBlank { null }
        ?: "Perangkat ini"
    val formattedLastLogin = remember(effectiveLastLoginMs, generalInfo.timeZoneId) {
        SystemConfigRepository.formatTimestampInZone(effectiveLastLoginMs, generalInfo.timeZoneId)
    }

    val assignedLabObjects = remember(userProfile, labs) {
        if (userProfile == null) {
            emptyList()
        } else {
            val codes = userProfile.assignedLabIds.filter { it.isNotBlank() && !it.equals("ALL", ignoreCase = true) }
            labs.filter { lab ->
                codes.any { ref ->
                    lab.code.equals(ref, ignoreCase = true) || lab.id.equals(ref, ignoreCase = true)
                }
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
            title = "Profil Akun",
            trailingContent = {
                OutlinedButton(
                    onClick = { showEditProfileDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Edit Profil", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        )

        // Profile Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
                .padding(18.dp)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.2f))
                            .border(2.dp, accentColor, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isUploadingAvatar) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.dp, color = accentColor)
                        } else if (avatarBitmap != null) {
                            Image(bitmap = avatarBitmap, contentDescription = "Foto Profil", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        } else {
                            Icon(Icons.Default.AccountCircle, contentDescription = "Avatar", tint = accentColor, modifier = Modifier.size(60.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                            .border(1.5.dp, onAccentColor, CircleShape)
                            .clickable(enabled = !isUploadingAvatar) {
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = "Ganti Foto", tint = onAccentColor, modifier = Modifier.size(15.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(userProfile?.name?.ifBlank { "Pengelola Lab" } ?: "Pengelola Lab", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                if (!userProfile?.username.isNullOrBlank()) {
                    Text("@${userProfile!!.username}", fontSize = 12.sp, color = accentColor, fontWeight = FontWeight.SemiBold)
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

        // Last Login Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp)
                .testTag("card_profile_last_login")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AccessTime, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Terakhir Login", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    SimlabStatusBadge(text = generalInfo.shortZoneTag, variant = BadgeVariant.INFO, fontSize = 10.sp)
                }
                DetailRow(label = "Waktu Login", value = formattedLastLogin)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Text(
                        text = "Perangkat: $effectiveLastDevice",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Biodata Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Biodata & Kontak", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                }
                DetailRow(label = "Jurusan", value = userProfile?.effectiveMajorLabel() ?: "-")
                DetailRow(label = "NIP / NIM", value = userProfile?.nipNim?.ifBlank { "-" } ?: "-")
                DetailRow(label = "Jabatan", value = userProfile?.position?.ifBlank { "-" } ?: "-")
                DetailRow(label = "Telepon", value = userProfile?.phone?.ifBlank { "-" } ?: "-")
                DetailRow(label = "Alamat", value = userProfile?.address?.ifBlank { "-" } ?: "-")
            }
        }

        // Assigned Labs / Lab Responsibilities Card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp)
                .testTag("card_profile_lab_responsibilities")
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Laboratorium Tanggung Jawab", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                    when {
                        userProfile?.hasGlobalLabAccess == true -> SimlabStatusBadge(text = "Akses Global", variant = BadgeVariant.PURPLE, fontSize = 10.sp)
                        assignedLabObjects.isNotEmpty() -> SimlabStatusBadge(text = "${assignedLabObjects.size} Lab", variant = BadgeVariant.SUCCESS, fontSize = 10.sp)
                        !userProfile?.assignedLabIds.isNullOrEmpty() -> SimlabStatusBadge(text = "${userProfile!!.assignedLabIds.size} Lab", variant = BadgeVariant.INFO, fontSize = 10.sp)
                    }
                }

                when {
                    userProfile?.isPermanentCreatorWeb == true -> {
                        Text(
                            text = "Seluruh laboratorium & jurusan di ${generalInfo.schoolName} (${labs.count { it.isActive }} lab aktif).",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                    userProfile?.hasGlobalLabAccess == true -> {
                        Text(
                            text = "Cakupan global seluruh laboratorium (${labs.count { it.isActive }} ruangan lab).",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                    assignedLabObjects.isNotEmpty() -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            assignedLabObjects.forEach { lab ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.background)
                                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${lab.name} (${lab.code})",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        JurusanBadge(majorCode = lab.effectiveMajorCode(), isSharedRoom = lab.isSharedRoom)
                                    }
                                    val picText = if (lab.picName.isNotBlank()) " • Penanggung Jawab: ${lab.picName}" else ""
                                    Text(
                                        text = "${lab.location.ifBlank { "Gedung Lab" }} • ${lab.capacity} kursi$picText",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    !userProfile?.assignedLabIds.isNullOrEmpty() -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            userProfile!!.assignedLabIds.filter { it.isNotBlank() }.forEach { labCode ->
                                SimlabStatusBadge(text = "Lab $labCode", variant = BadgeVariant.INFO)
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = "Jurusan ${userProfile?.effectiveMajorLabel() ?: "-"} • Belum ada penugasan lab spesifik.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Button(
            onClick = { showLogoutConfirm = true },
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("btn_sign_out")
        ) {
            Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Keluar dari Akun", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        }
        Text(
            text = "${generalInfo.appTitle.ifBlank { "SIMLAB" }} v${BuildConfig.VERSION_NAME}",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Spacer(modifier = Modifier.height(16.dp))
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
                    authRepository.signOut(credentialManager = credentialManager, scope = coroutineScope, context = context, onComplete = onSignOutComplete)
                }
            }
        )
    }
}
