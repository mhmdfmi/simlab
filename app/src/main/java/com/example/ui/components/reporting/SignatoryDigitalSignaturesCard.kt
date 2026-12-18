package com.example.ui.components.reporting

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.example.data.model.reporting.ReportSignature
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.reporting.ReportSignatureRepository
import com.example.domain.reporting.ReportSignatoryLinker
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveRoleShortLabelFor
import com.example.ui.theme.localizedText
import kotlinx.coroutines.launch
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap

/**
 * Creator Web management card inside SystemReportSignatoryScreen to optionally upload or draw
 * digital signatures (`report_signatures/{uid}`) for any linked signer or active operator.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SignatoryDigitalSignaturesCard(
    activeUsers: List<UserProfile>,
    reportSignatureRepository: ReportSignatureRepository
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val allSigners = remember(activeUsers) { ReportSignatoryLinker.allOperatorSigners(activeUsers) }
    var selectedRoleFilter by remember { mutableStateOf("ALL") }
    var searchQuery by remember { mutableStateOf("") }
    val signaturesByUid = remember { mutableStateMapOf<String, ReportSignature?>() }
    val loadingUids = remember { mutableStateMapOf<String, Boolean>() }
    var isRefreshingAll by remember { mutableStateOf(false) }

    var pendingUploadUser by remember { mutableStateOf<UserProfile?>(null) }
    var signaturePadTargetUser by remember { mutableStateOf<UserProfile?>(null) }

    LaunchedEffect(allSigners) {
        if (allSigners.isEmpty()) return@LaunchedEffect
        isRefreshingAll = true
        for (u in allSigners) {
            if (u.id !in signaturesByUid) {
                signaturesByUid[u.id] = reportSignatureRepository.get(u.id)
            }
        }
        isRefreshingAll = false
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val targetUser = pendingUploadUser
        pendingUploadUser = null
        if (uri != null && targetUser != null) {
            loadingUids[targetUser.id] = true
            coroutineScope.launch {
                val encodedRes = encodeSignatureImageFromUri(context, uri)
                encodedRes.fold(
                    onSuccess = { encoded ->
                        val existing = signaturesByUid[targetUser.id]
                        val res = reportSignatureRepository.save(
                            uid = targetUser.id,
                            name = targetUser.name,
                            nip = targetUser.nipNim,
                            role = targetUser.role,
                            pngBytes = encoded.pngBytes,
                            widthPx = encoded.widthPx,
                            heightPx = encoded.heightPx,
                            allowReportUse = existing?.allowReportUse ?: true
                        )
                        if (res.isSuccess) {
                            signaturesByUid[targetUser.id] = reportSignatureRepository.get(targetUser.id)
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(
                                    lang,
                                    "TTD digital ${targetUser.name.ifBlank { targetUser.email }} berhasil diunggah.",
                                    "Digital signature uploaded for ${targetUser.name.ifBlank { targetUser.email }}."
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                            Toast.makeText(
                                context,
                                SimlabStrings.pick(lang, "Gagal menyimpan TTD: $err", "Failed to save signature: $err"),
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onFailure = { err ->
                        val msg = SimlabStrings.localizeMessage(err.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal memproses gambar TTD: $msg", "Failed to process signature image: $msg"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                )
                loadingUids[targetUser.id] = false
            }
        }
    }

    val filteredSigners = remember(allSigners, selectedRoleFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allSigners.filter { u ->
            val roleMatches = selectedRoleFilter == "ALL" || u.userRole.code == selectedRoleFilter
            val queryMatches = q.isBlank() ||
                u.name.lowercase().contains(q) ||
                u.email.lowercase().contains(q) ||
                u.assignedMajorCode.lowercase().contains(q) ||
                u.assignedLabIds.any { it.lowercase().contains(q) }
            roleMatches && queryMatches
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(16.dp)
            .testTag("card_creator_digital_signatures"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = localizedText("Unggah & Kelola TTD Digital (Semua Peran)", "Upload & Manage Digital Signatures (All Roles)"),
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = localizedText(
                        "Opsional oleh Creator Web: unggah PNG/foto atau gambar langsung TTD Staf Lab, Kepala Lab, Kaprog, & Creator.",
                        "Optional by Creator Web: upload PNG/photo or draw signatures for Lab Staff, Head of Lab, Kaprog, & Creator."
                    ),
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                enabled = !isRefreshingAll,
                onClick = {
                    coroutineScope.launch {
                        isRefreshingAll = true
                        for (u in allSigners) {
                            signaturesByUid[u.id] = reportSignatureRepository.get(u.id)
                        }
                        isRefreshingAll = false
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                if (isRefreshingAll) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Refresh, contentDescription = localizedText("Muat ulang TTD", "Refresh signatures"), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(localizedText("Segarkan", "Refresh"), fontSize = 11.sp)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val filters = listOf(
                "ALL" to localizedText("Semua (${allSigners.size})", "All (${allSigners.size})"),
                UserRole.KEPALA_LAB_TIK.code to localizedText("Kepala Lab", "Head of Lab"),
                UserRole.KAPROG.code to "Kaprog",
                UserRole.STAF_LAB.code to localizedText("Staf Lab", "Lab Staff"),
                UserRole.CREATOR_WEB.code to "Creator Web"
            )
            filters.forEach { (code, label) ->
                FilterChip(
                    selected = selectedRoleFilter == code,
                    onClick = { selectedRoleFilter = code },
                    label = { Text(label, fontSize = 11.5.sp) },
                    modifier = Modifier.heightIn(min = 48.dp)
                )
            }
        }

        if (allSigners.size > 4) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text(localizedText("Cari nama, lab, atau jurusan...", "Search name, lab, or major..."), fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        if (filteredSigners.isEmpty()) {
            Text(
                text = localizedText("Tidak ada akun operator aktif pada filter ini.", "No active operator accounts match this filter."),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            filteredSigners.forEachIndexed { idx, user ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                }
                val sig = signaturesByUid[user.id]
                val sigBitmap = rememberAsyncBase64ImageBitmap(sig?.signatureBase64.orEmpty())
                val isBusy = loadingUids[user.id] == true

                val scopeParts = buildList {
                    if (user.assignedMajorCode.isNotBlank()) add(user.assignedMajorCode)
                    if (user.assignedLabIds.isNotEmpty()) add(user.assignedLabIds.joinToString(", "))
                    if (user.nipNim.isNotBlank()) add("NIP: ${user.nipNim}")
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag("creator_sig_row_${user.id}"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = user.name.ifBlank { user.email },
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${user.effectiveRoleShortLabelFor(lang)}${if (scopeParts.isNotEmpty()) " • ${scopeParts.joinToString(" • ")}" else ""}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        SimlabStatusBadge(
                            text = when {
                                sig == null -> localizedText("Belum Ada", "None")
                                sig.allowReportUse -> localizedText("Siap Cetak", "Active")
                                else -> localizedText("Izin Mati", "Disabled")
                            },
                            variant = when {
                                sig == null -> BadgeVariant.NEUTRAL
                                sig.allowReportUse -> BadgeVariant.SUCCESS
                                else -> BadgeVariant.WARNING
                            },
                            fontSize = 10.sp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .width(116.dp)
                                .height(54.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF8FAFC))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isBusy -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                sigBitmap != null -> Image(
                                    bitmap = sigBitmap,
                                    contentDescription = localizedText("Pratinjau TTD ${user.name}", "Signature preview for ${user.name}"),
                                    modifier = Modifier.fillMaxSize().padding(4.dp),
                                    contentScale = ContentScale.Fit
                                )
                                else -> Text(
                                    text = localizedText("Kosong", "Empty"),
                                    fontSize = 10.5.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }

                        if (sig != null) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = localizedText("Izinkan Cetak", "Allow Print"),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Switch(
                                    checked = sig.allowReportUse,
                                    enabled = !isBusy,
                                    onCheckedChange = { checked ->
                                        loadingUids[user.id] = true
                                        coroutineScope.launch {
                                            val res = reportSignatureRepository.setAllowReportUse(user.id, checked)
                                            if (res.isSuccess) {
                                                signaturesByUid[user.id] = reportSignatureRepository.get(user.id)
                                            } else {
                                                val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                                                Toast.makeText(
                                                    context,
                                                    SimlabStrings.pick(lang, "Gagal mengubah izin: $err", "Failed to update: $err"),
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }
                                            loadingUids[user.id] = false
                                        }
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                                    modifier = Modifier.testTag("switch_creator_sig_allow_${user.id}")
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = {
                                pendingUploadUser = user
                                imagePickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_creator_upload_sig_${user.id}")
                        ) {
                            Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(localizedText("Unggah PNG/Foto", "Upload Image"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            enabled = !isBusy,
                            onClick = { signaturePadTargetUser = user },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_creator_draw_sig_${user.id}")
                        ) {
                            Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(localizedText("Gambar TTD", "Draw"), fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }

                        if (sig != null) {
                            OutlinedButton(
                                enabled = !isBusy,
                                onClick = {
                                    loadingUids[user.id] = true
                                    coroutineScope.launch {
                                        val res = reportSignatureRepository.delete(user.id)
                                        if (res.isSuccess) {
                                            signaturesByUid[user.id] = null
                                            Toast.makeText(
                                                context,
                                                SimlabStrings.pick(lang, "TTD dihapus.", "Signature deleted."),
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
                                        loadingUids[user.id] = false
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_creator_delete_sig_${user.id}")
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = SimlabStrings.delete(lang),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    SimlabStrings.delete(lang),
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    signaturePadTargetUser?.let { targetUser ->
        val isBusy = loadingUids[targetUser.id] == true
        SignaturePadDialog(
            isSavingExternal = isBusy,
            onDismiss = { if (!isBusy) signaturePadTargetUser = null },
            onSave = { encoded ->
                loadingUids[targetUser.id] = true
                coroutineScope.launch {
                    val existing = signaturesByUid[targetUser.id]
                    val res = reportSignatureRepository.save(
                        uid = targetUser.id,
                        name = targetUser.name,
                        nip = targetUser.nipNim,
                        role = targetUser.role,
                        pngBytes = encoded.pngBytes,
                        widthPx = encoded.widthPx,
                        heightPx = encoded.heightPx,
                        allowReportUse = existing?.allowReportUse ?: true
                    )
                    if (res.isSuccess) {
                        signaturesByUid[targetUser.id] = reportSignatureRepository.get(targetUser.id)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "TTD digital ${targetUser.name.ifBlank { targetUser.email }} disimpan.",
                                "Digital signature saved for ${targetUser.name.ifBlank { targetUser.email }}."
                            ),
                            Toast.LENGTH_SHORT
                        ).show()
                        signaturePadTargetUser = null
                    } else {
                        val err = SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Gagal menyimpan: $err", "Failed to save: $err"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    loadingUids[targetUser.id] = false
                }
            }
        )
    }
}
