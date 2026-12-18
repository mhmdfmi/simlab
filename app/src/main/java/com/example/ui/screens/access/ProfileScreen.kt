package com.example.ui.screens.access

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.example.BuildConfig
import com.example.data.model.shared.Lab
import com.example.data.model.access.LoginHistoryEntry
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.access.AuthRepository
import com.example.data.repository.shared.CloudSyncMonitor
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.data.repository.governance.SystemConfigRepository
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.access.EditFullProfileDialog
import com.example.ui.components.shared.JurusanBadge
import com.example.ui.components.shared.LogoutConfirmDialog
import com.example.ui.components.reporting.SignaturePadDialog
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.encodeSchoolLogoFromUri
import com.example.ui.components.reporting.encodeSignatureImageFromUri
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveMajorLabelFor
import com.example.ui.theme.effectiveRoleShortLabelFor
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    userProfile: UserProfile?,
    authRepository: AuthRepository,
    auditRepository: AuditRepository,
    onSignOutComplete: () -> Unit,
    labs: List<Lab> = emptyList(),
    generalInfo: SystemGeneralInfo = SystemGeneralInfo(),
    recentLoginHistory: List<LoginHistoryEntry> = emptyList(),
    reportSignatureRepository: ReportSignatureRepository? = null
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showSignaturePadDialog by remember { mutableStateOf(false) }
    var showLogoutConfirm by remember { mutableStateOf(false) }
    var isSigningOut by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }
    var isSavingSignature by remember { mutableStateOf(false) }
    val cloudSyncStatus by CloudSyncMonitor.status.collectAsStateWithLifecycle()

    val isOperator = remember(userProfile) {
        userProfile != null && userProfile.isActiveApproved && (
            userProfile.isPermanentCreatorWeb ||
                userProfile.userRole in setOf(
                    UserRole.STAF_LAB,
                    UserRole.KEPALA_LAB_TIK,
                    UserRole.KAPROG,
                    UserRole.CREATOR_WEB
                )
            )
    }
    val signatureFlow = remember(reportSignatureRepository, userProfile?.id, isOperator) {
        if (reportSignatureRepository != null && isOperator && userProfile != null) {
            reportSignatureRepository.observe(userProfile.id)
        } else {
            flowOf(null)
        }
    }
    val mySignature by signatureFlow.collectAsStateWithLifecycle(initialValue = null)

    val signaturePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null && userProfile != null && reportSignatureRepository != null) {
            isSavingSignature = true
            coroutineScope.launch {
                val encodedRes = encodeSignatureImageFromUri(context, uri)
                encodedRes.fold(
                    onSuccess = { encoded ->
                        val res = reportSignatureRepository.save(
                            uid = userProfile.id,
                            name = userProfile.name,
                            nip = userProfile.nipNim,
                            role = userProfile.role,
                            pngBytes = encoded.pngBytes,
                            widthPx = encoded.widthPx,
                            heightPx = encoded.heightPx,
                            allowReportUse = mySignature?.allowReportUse ?: true
                        )
                        isSavingSignature = false
                        if (res.isSuccess) {
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Gambar tanda tangan berhasil diunggah.", "Signature image uploaded."),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Gagal mengunggah TTD: $err", "Failed to upload signature: $err"),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onFailure = { err ->
                        isSavingSignature = false
                        val msg = SimlabStrings.localizeMessage(err.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal memproses gambar TTD: $msg", "Failed to process signature image: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
            }
        }
    }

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
                        maxBase64Chars = 55_000
                    )
                    val base64String = encodedRes.getOrElse { err ->
                        val msg = SimlabStrings.localizeMessage(err.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal memproses gambar: $msg", "Failed to process image: $msg"),
                            Toast.LENGTH_SHORT
                        ).show()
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
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Foto profil berhasil diperbarui!", "Profile photo updated!"),
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal mengunggah foto profil", "Failed to upload profile photo"),
                            Toast.LENGTH_SHORT
                        ).show()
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
        ?: SimlabStrings.pick(lang, "Perangkat ini", "This device")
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
            title = SimlabStrings.pick(lang, "Profil Akun", "Account Profile"),
            trailingContent = {
                OutlinedButton(
                    onClick = { showEditProfileDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        SimlabStrings.pick(lang, "Edit Profil", "Edit Profile"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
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
                            Image(
                                bitmap = avatarBitmap,
                                contentDescription = SimlabStrings.pick(lang, "Foto Profil", "Profile Photo"),
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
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
                        Icon(
                            Icons.Default.CameraAlt,
                            contentDescription = SimlabStrings.pick(lang, "Ganti Foto", "Change Photo"),
                            tint = onAccentColor,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    userProfile?.name?.ifBlank { SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager") }
                        ?: SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!userProfile?.username.isNullOrBlank()) {
                    Text("@${userProfile!!.username}", fontSize = 12.sp, color = accentColor, fontWeight = FontWeight.SemiBold)
                }
                Text(userProfile?.email ?: "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(8.dp))

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SimlabStatusBadge(
                        text = userProfile?.effectiveRoleShortLabelFor(lang)
                            ?: SimlabStrings.pick(lang, "Staf Lab", "Lab Staff"),
                        variant = BadgeVariant.PURPLE
                    )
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
                        Text(
                            SimlabStrings.pick(lang, "Terakhir Login", "Last Login"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    SimlabStatusBadge(text = generalInfo.shortZoneTag, variant = BadgeVariant.INFO, fontSize = 10.sp)
                }
                DetailRow(label = SimlabStrings.pick(lang, "Waktu Login", "Login Time"), value = formattedLastLogin)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Perangkat: $effectiveLastDevice", "Device: $effectiveLastDevice"),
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
                    Text(
                        SimlabStrings.pick(lang, "Biodata & Kontak", "Profile & Contact"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                DetailRow(label = SimlabStrings.pick(lang, "Jurusan", "Major"), value = userProfile?.effectiveMajorLabelFor(lang) ?: "-")
                DetailRow(label = SimlabStrings.pick(lang, "NIP / NIM", "Employee / Student ID"), value = userProfile?.nipNim?.ifBlank { "-" } ?: "-")
                DetailRow(label = SimlabStrings.pick(lang, "Jabatan", "Position"), value = userProfile?.position?.ifBlank { "-" } ?: "-")
                DetailRow(label = SimlabStrings.pick(lang, "Telepon", "Phone"), value = userProfile?.phone?.ifBlank { "-" } ?: "-")
                DetailRow(label = SimlabStrings.pick(lang, "Alamat", "Address"), value = userProfile?.address?.ifBlank { "-" } ?: "-")
            }
        }

        // My Signature Card (Operators Only)
        if (isOperator && reportSignatureRepository != null && userProfile != null) {
            val signatureBitmap = rememberAsyncBase64ImageBitmap(mySignature?.signatureBase64.orEmpty())
            val allowReportUse = mySignature?.allowReportUse == true
            val switchContentDesc = SimlabStrings.pick(
                lang,
                "Izinkan tanda tangan saya dicetak otomatis pada laporan SIMLAB",
                "Allow my signature to be printed automatically on SIMLAB reports"
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                    .padding(16.dp)
                    .testTag("card_profile_my_signature")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Draw, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = SimlabStrings.pick(lang, "Tanda Tangan Saya", "My Signature"),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        SimlabStatusBadge(
                            text = when {
                                signatureBitmap == null -> SimlabStrings.pick(lang, "Belum Ada", "None")
                                allowReportUse -> SimlabStrings.pick(lang, "Aktif Cetak", "Print Allowed")
                                else -> SimlabStrings.pick(lang, "Izin Mati", "Print Off")
                            },
                            variant = when {
                                signatureBitmap == null -> BadgeVariant.NEUTRAL
                                allowReportUse -> BadgeVariant.SUCCESS
                                else -> BadgeVariant.WARNING
                            },
                            fontSize = 10.sp
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                            val cellPx = 10.dp.toPx()
                            val cols = kotlin.math.ceil(size.width / cellPx).toInt()
                            val rows = kotlin.math.ceil(size.height / cellPx).toInt()
                            for (r in 0 until rows) {
                                for (c in 0 until cols) {
                                    drawRect(
                                        color = if ((r + c) % 2 == 0) Color(0xFFFAFAFA) else Color(0xFFEDF0F5),
                                        topLeft = androidx.compose.ui.geometry.Offset(c * cellPx, r * cellPx),
                                        size = androidx.compose.ui.geometry.Size(cellPx, cellPx)
                                    )
                                }
                            }
                        }
                        if (signatureBitmap != null) {
                            Image(
                                bitmap = signatureBitmap,
                                contentDescription = SimlabStrings.pick(lang, "Pratinjau Tanda Tangan Saya", "My Signature Preview"),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Text(
                                text = SimlabStrings.pick(lang, "Belum ada gambar tanda tangan", "No saved signature image"),
                                fontSize = 11.5.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showSignaturePadDialog = true },
                                enabled = !isSavingSignature,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_draw_replace_signature")
                            ) {
                                Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = SimlabStrings.pick(lang, "Gambar / Ganti", "Draw / Replace"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    signaturePickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                enabled = !isSavingSignature,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_upload_signature_image")
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = SimlabStrings.pick(lang, "Unggah PNG/Foto", "Upload Image"),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (mySignature != null) {
                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch {
                                        isSavingSignature = true
                                        val res = reportSignatureRepository.delete(userProfile.id)
                                        isSavingSignature = false
                                        if (res.isSuccess) {
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.pick(lang, "Tanda tangan dihapus.", "Signature deleted."),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        } else {
                                            val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.pick(lang, "Gagal menghapus: $err", "Delete failed: $err"),
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isSavingSignature,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_delete_signature")
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = SimlabStrings.delete(lang),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = SimlabStrings.delete(lang),
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = switchContentDesc,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (mySignature == null) {
                                Text(
                                    text = SimlabStrings.pick(
                                        lang,
                                        "Gambar dan simpan tanda tangan terlebih dahulu untuk mengaktifkan izin ini.",
                                        "Draw and save your signature first to enable this permission."
                                    ),
                                    fontSize = 10.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = allowReportUse,
                            enabled = mySignature != null && !isSavingSignature,
                            onCheckedChange = { checked ->
                                coroutineScope.launch {
                                    isSavingSignature = true
                                    val res = reportSignatureRepository.setAllowReportUse(userProfile.id, checked)
                                    isSavingSignature = false
                                    if (res.isFailure) {
                                        val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                                        Toast.makeText(
                                            context,
                                            SimlabStrings.pick(lang, "Gagal mengubah izin: $err", "Failed to update permission: $err"),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = onAccentColor, checkedTrackColor = accentColor),
                            modifier = Modifier
                                .semantics {
                                    role = Role.Switch
                                    contentDescription = switchContentDesc
                                }
                                .testTag("switch_signature_allow_report")
                        )
                    }

                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Tanda tangan digital hanya berupa gambar (bukan tanda tangan elektronik tersertifikasi). Bila izin ini aktif, siapa pun operator lab yang mencetak laporan dapat menyertakannya. Anda dapat mematikan izin atau menghapusnya kapan saja.",
                            "Digital signature is an image only (not a certified electronic signature). When enabled, any lab operator printing official reports can include it. You can disable permission or delete it at any time."
                        ),
                        fontSize = 10.5.sp,
                        lineHeight = 14.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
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
                        Text(
                            SimlabStrings.pick(lang, "Ruang Lab Tanggung Jawab", "Assigned Lab Rooms"),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    when {
                        userProfile?.hasGlobalLabAccess == true -> SimlabStatusBadge(
                            text = SimlabStrings.pick(lang, "Akses Global", "Global Access"),
                            variant = BadgeVariant.PURPLE,
                            fontSize = 10.sp
                        )
                        assignedLabObjects.isNotEmpty() -> SimlabStatusBadge(
                            text = "${assignedLabObjects.size} ${SimlabStrings.labRoom(lang)}",
                            variant = BadgeVariant.SUCCESS,
                            fontSize = 10.sp
                        )
                        !userProfile?.assignedLabIds.isNullOrEmpty() -> SimlabStatusBadge(
                            text = "${userProfile!!.assignedLabIds.size} ${SimlabStrings.labRoom(lang)}",
                            variant = BadgeVariant.INFO,
                            fontSize = 10.sp
                        )
                    }
                }

                when {
                    userProfile?.isPermanentCreatorWeb == true -> {
                        val activeLabsCount = labs.count { it.isActive }
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Seluruh Ruang Lab & jurusan di ${generalInfo.schoolName} ($activeLabsCount ruang lab aktif).",
                                "All Lab Rooms & majors at ${generalInfo.schoolName} ($activeLabsCount active lab rooms)."
                            ),
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )
                    }
                    userProfile?.hasGlobalLabAccess == true -> {
                        val activeLabsCount = labs.count { it.isActive }
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Cakupan global seluruh Ruang Lab ($activeLabsCount ruang lab).",
                                "Global coverage across all Lab Rooms ($activeLabsCount lab rooms)."
                            ),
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
                                    val picText = if (lab.picName.isNotBlank()) {
                                        SimlabStrings.pick(lang, " • Penanggung Jawab: ${lab.picName}", " • PIC: ${lab.picName}")
                                    } else ""
                                    val seatLabel = SimlabStrings.pick(lang, "${lab.capacity} kursi", "${lab.capacity} seats")
                                    val locLabel = lab.location.ifBlank { SimlabStrings.pick(lang, "Gedung Lab", "Lab Building") }
                                    Text(
                                        text = "$locLabel • $seatLabel$picText",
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
                                SimlabStatusBadge(text = "${SimlabStrings.labRoom(lang)} $labCode", variant = BadgeVariant.INFO)
                            }
                        }
                    }
                    else -> {
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Jurusan ${userProfile?.effectiveMajorLabelFor(lang) ?: "-"} • Belum ada penugasan Ruang Lab spesifik.",
                                "Major ${userProfile?.effectiveMajorLabelFor(lang) ?: "-"} • No specific Lab Room assigned yet."
                            ),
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
            Text(
                SimlabStrings.pick(lang, "Keluar dari Akun", "Sign Out"),
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )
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
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Profil berhasil diperbarui!", "Profile updated!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        showEditProfileDialog = false
                    } else {
                        val msg = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal update: $msg", "Update failed: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (showSignaturePadDialog && userProfile != null && reportSignatureRepository != null) {
        SignaturePadDialog(
            isSavingExternal = isSavingSignature,
            onDismiss = { showSignaturePadDialog = false },
            onSave = { encoded ->
                coroutineScope.launch {
                    isSavingSignature = true
                    val res = reportSignatureRepository.save(
                        uid = userProfile.id,
                        name = userProfile.name,
                        nip = userProfile.nipNim,
                        role = userProfile.role,
                        pngBytes = encoded.pngBytes,
                        widthPx = encoded.widthPx,
                        heightPx = encoded.heightPx,
                        allowReportUse = mySignature?.allowReportUse ?: false
                    )
                    isSavingSignature = false
                    if (res.isSuccess) {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Tanda tangan berhasil disimpan.", "Signature saved."),
                            Toast.LENGTH_SHORT
                        ).show()
                        showSignaturePadDialog = false
                    } else {
                        val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal menyimpan tanda tangan: $err", "Failed to save signature: $err"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (showLogoutConfirm) {
        LogoutConfirmDialog(
            userEmail = userProfile?.email,
            hasPendingWrites = cloudSyncStatus.isPendingUpload,
            pendingWriteCount = cloudSyncStatus.pendingWriteCountEstimate,
            isSigningOut = isSigningOut,
            onDismiss = {
                if (!isSigningOut) showLogoutConfirm = false
            },
            onConfirmLogout = {
                if (isSigningOut) return@LogoutConfirmDialog
                isSigningOut = true
                coroutineScope.launch {
                    if (userProfile != null) {
                        withTimeoutOrNull(600L) {
                            auditRepository.logActivity(
                                userProfile.id,
                                userProfile.name,
                                userProfile.role,
                                "LOGOUT",
                                "AUTH",
                                userProfile.id,
                                "GLOBAL",
                                "Keluar dari akun (${userProfile.email})"
                            )
                        }
                    }
                    authRepository.signOut(
                        credentialManager = credentialManager,
                        scope = coroutineScope,
                        context = context,
                        onComplete = {
                            isSigningOut = false
                            showLogoutConfirm = false
                            onSignOutComplete()
                        }
                    )
                }
            }
        )
    }
}
