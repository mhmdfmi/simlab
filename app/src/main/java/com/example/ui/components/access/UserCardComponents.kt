package com.example.ui.components.access

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.access.AccessRequest
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveMajorLabelFor
import com.example.ui.theme.labelFor
import com.example.ui.theme.shortLabelFor
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.JurusanBadge
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap

private fun extractUserInitials(name: String, email: String): String {
    val cleanName = name.trim()
    val parts = cleanName.split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.size >= 2 -> "${parts.first().first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
        parts.size == 1 -> parts.first().take(2).uppercase()
        email.isNotBlank() -> email.trim().substringBefore('@').take(2).uppercase()
        else -> "US"
    }
}

@Composable
private fun UserAvatarWithStatus(
    name: String,
    email: String,
    avatarBase64: String,
    accentColor: Color,
    isActive: Boolean?,
    size: Dp = 48.dp,
    testTag: String? = null
) {
    val lang = LocalAppLanguage.current
    val avatarBitmap = rememberAsyncBase64ImageBitmap(avatarBase64)
    val initials = remember(name, email) { extractUserInitials(name, email) }

    Box(
        modifier = Modifier
            .size(size)
            .let { if (testTag != null) it.testTag(testTag) else it }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            accentColor.copy(alpha = 0.24f),
                            accentColor.copy(alpha = 0.10f)
                        )
                    )
                )
                .border(1.5.dp, accentColor.copy(alpha = 0.85f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Crossfade(
                targetState = avatarBitmap,
                animationSpec = tween(durationMillis = 180),
                label = "user_avatar_crossfade"
            ) { bitmap ->
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = SimlabStrings.pick(
                            lang,
                            "Foto profil ${name.ifBlank { email }}",
                            "Profile photo for ${name.ifBlank { email }}"
                        ),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Text(
                        text = initials,
                        color = accentColor,
                        fontSize = (size.value * 0.34f).sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                }
            }
        }

        if (isActive != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(2.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(if (isActive) Color(0xFF10B981) else Color(0xFFEF4444))
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserCardItem(
    user: UserProfile,
    currentUser: UserProfile?,
    labs: List<Lab>,
    isCompact: Boolean = false,
    onRoleChange: (String) -> Unit,
    onOpenLabAssignment: () -> Unit,
    onEditDetails: () -> Unit,
    onDelete: () -> Unit,
    onToggleBan: (Boolean) -> Unit
) {
    val lang = LocalAppLanguage.current
    var roleDropdownExpanded by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary

    val isSelf = currentUser?.id == user.id
    val isPermanentCreator = user.isPermanentCreatorWeb
    val currentIsPermanentCreator = currentUser?.isPermanentCreatorWeb == true
    val canEditLabs = !isPermanentCreator && !isSelf && currentIsPermanentCreator

    val roleAccent = when {
        isPermanentCreator -> Color(0xFFD97706)
        user.isSystemOwner || user.userRole == UserRole.CREATOR_WEB -> Color(0xFF0D9488)
        user.userRole == UserRole.KAPROG -> Color(0xFF7C3AED)
        user.userRole == UserRole.KEPALA_LAB_TIK -> Color(0xFF0284C7)
        else -> primary
    }

    val cardBorderColor = if (isPermanentCreator) {
        Color(0xFFF59E0B)
    } else {
        roleAccent.copy(alpha = 0.34f)
    }

    val labsText = remember(user.assignedLabIds, user.hasGlobalLabAccess, labs, lang) {
        if (user.assignedLabIds.isEmpty()) {
            if (user.hasGlobalLabAccess) SimlabStrings.allLabRooms(lang) else SimlabStrings.pick(lang, "Belum ada Ruang Lab", "No Lab Room yet")
        } else {
            val labMap = labs.associateBy { it.code }
            user.assignedLabIds.joinToString(", ") { code -> labMap[code]?.name ?: code }
        }
    }

    val cardKey = user.id.ifBlank { user.email }
    val outerPad = if (isCompact) 12.dp else 14.dp

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (isPermanentCreator) 1.5.dp else 1.dp,
                color = cardBorderColor,
                shape = RoundedCornerShape(18.dp)
            )
            .testTag("card_user_$cardKey"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            // Role-accented header strip with circular profile photo / initials + status dot
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                roleAccent.copy(alpha = 0.14f),
                                roleAccent.copy(alpha = 0.04f)
                            )
                        )
                    )
                    .padding(horizontal = outerPad, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarWithStatus(
                    name = user.name,
                    email = user.email,
                    avatarBase64 = user.avatarBase64,
                    accentColor = roleAccent,
                    isActive = !user.banned,
                    size = if (isCompact) 44.dp else 48.dp,
                    testTag = "avatar_user_$cardKey"
                )

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = user.name.ifBlank { SimlabStrings.pick(lang, "Pengguna", "User") },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = if (isCompact) 14.sp else 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPermanentCreator) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = SimlabStrings.pick(lang, "Creator Permanen", "Permanent Creator"),
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(15.dp)
                            )
                        } else if (user.isSystemOwner) {
                            Spacer(modifier = Modifier.width(5.dp))
                            Icon(
                                Icons.Default.Security,
                                contentDescription = "Creator Web",
                                tint = roleAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    Text(
                        text = user.email,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Text(
                        text = if (isPermanentCreator) {
                            SimlabStrings.pick(lang, "Creator Permanen", "Permanent Creator")
                        } else {
                            user.userRole.shortLabelFor(lang)
                        },
                        color = roleAccent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isPermanentCreator || isSelf) {
                        IconButton(
                            onClick = onEditDetails,
                            modifier = Modifier.testTag("btn_edit_user_$cardKey")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = SimlabStrings.pick(lang, "Edit Pengguna", "Edit User"),
                                tint = roleAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (!isPermanentCreator && !isSelf) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("btn_delete_user_$cardKey")
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = SimlabStrings.pick(lang, "Hapus Pengguna", "Delete User"),
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = roleAccent.copy(alpha = 0.16f))

            Column(
                modifier = Modifier.padding(horizontal = outerPad, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SimlabStatusBadge(
                        text = if (user.banned) SimlabStrings.pick(lang, "Nonaktif", "Inactive") else SimlabStrings.pick(lang, "Aktif", "Active"),
                        variant = if (user.banned) BadgeVariant.DANGER else BadgeVariant.SUCCESS
                    )
                    JurusanBadge(majorCode = user.effectiveMajorLabelFor(lang))
                    if (user.position.isNotBlank()) {
                        SimlabStatusBadge(text = user.position, variant = BadgeVariant.NEUTRAL)
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = SimlabStrings.pick(lang, "Peran Akun", "Account Role"),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (isPermanentCreator || isSelf) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(roleAccent.copy(alpha = 0.14f))
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = null,
                                tint = roleAccent,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isPermanentCreator) {
                                    SimlabStrings.pick(lang, "Creator Permanen", "Permanent Creator")
                                } else {
                                    "${user.userRole.shortLabelFor(lang)} (${SimlabStrings.pick(lang, "Sendiri", "You")})"
                                },
                                color = roleAccent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Box {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(roleAccent.copy(alpha = 0.14f))
                                    .clickable { roleDropdownExpanded = true }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                                    .testTag("btn_role_dropdown_$cardKey"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = user.userRole.shortLabelFor(lang),
                                    color = roleAccent,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = SimlabStrings.pick(lang, "Ubah peran", "Change role"),
                                    tint = roleAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            DisposableEffect(Unit) {
                                onDispose { roleDropdownExpanded = false }
                            }
                            DropdownMenu(
                                expanded = roleDropdownExpanded,
                                onDismissRequest = { roleDropdownExpanded = false }
                            ) {
                                UserRole.entries.forEach { roleEnum ->
                                    DropdownMenuItem(
                                        text = { Text("${roleEnum.shortLabelFor(lang)} (${roleEnum.labelFor(lang)})", fontSize = 12.sp) },
                                        onClick = {
                                            roleDropdownExpanded = false
                                            onRoleChange(roleEnum.code)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier.padding(start = outerPad, end = outerPad, bottom = outerPad),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.MeetingRoom,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "${SimlabStrings.labRoom(lang)} (${user.effectiveMajorLabelFor(lang)})",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = labsText,
                        color = primary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canEditLabs) {
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onOpenLabAssignment,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_assign_labs_$cardKey")
                    ) {
                        Icon(Icons.Default.MeetingRoom, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = SimlabStrings.pick(lang, "Atur Lab", "Assign Labs"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!isPermanentCreator && !isSelf) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Button(
                        onClick = { onToggleBan(!user.banned) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (user.banned) Color(0xFF10B981) else Color(0xFFDC2626),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_toggle_ban_$cardKey")
                    ) {
                        Icon(
                            if (user.banned) Icons.Default.CheckCircle else Icons.Default.Block,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (user.banned) {
                                SimlabStrings.pick(lang, "Aktifkan", "Activate")
                            } else {
                                SimlabStrings.pick(lang, "Nonaktifkan", "Deactivate")
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AccessRequestCard(
    request: AccessRequest,
    nowMs: Long,
    isProcessing: Boolean,
    isCompact: Boolean = false,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val remainingMs = request.remainingMillis(nowMs)
    val isExpired = request.isExpired(nowMs)
    val remainingLabel = remember(remainingMs, isExpired, lang) {
        if (isExpired) {
            SimlabStrings.pick(lang, "Kedaluwarsa", "Expired")
        } else {
            val totalMinutes = remainingMs / 60_000L
            val hours = totalMinutes / 60L
            val minutes = totalMinutes % 60L
            SimlabStrings.pick(lang, "Sisa ${hours}j ${minutes}m", "${hours}h ${minutes}m left")
        }
    }
    val accentColor = if (isExpired) Color(0xFFEF4444) else Color(0xFFD97706)
    val cardKey = request.uid.ifBlank { request.email }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_access_request_$cardKey")
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (isExpired) Color(0x55EF4444) else Color(0x55F59E0B),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            UserAvatarWithStatus(
                name = request.displayName,
                email = request.email,
                avatarBase64 = "",
                accentColor = accentColor,
                isActive = null,
                size = 42.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = request.displayName.ifBlank { SimlabStrings.pick(lang, "Pemohon Akses", "Access Applicant") },
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = request.email,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SimlabStatusBadge(
                text = remainingLabel,
                variant = if (isExpired || remainingMs <= 3_600_000L) BadgeVariant.DANGER else BadgeVariant.WARNING
            )
        }

        if (isCompact) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onApprove,
                    enabled = !isProcessing && !isExpired,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E), contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_approve_request_$cardKey")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Setujui & Atur Ruang Lab", "Approve & Assign Lab Rooms"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onReject,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_reject_request_$cardKey")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Tolak & Hapus", "Reject & Delete"),
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onApprove,
                    enabled = !isProcessing && !isExpired,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E), contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1.25f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_approve_request_$cardKey")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Setujui & Atur Ruang Lab", "Approve & Assign Lab Rooms"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onReject,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(0.95f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_reject_request_$cardKey")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = SimlabStrings.pick(lang, "Tolak & Hapus", "Reject & Delete"),
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserInvitationCard(
    invitation: com.example.data.model.access.UserInvitation,
    labs: List<Lab>,
    isProcessing: Boolean,
    onResend: () -> Unit,
    onRevoke: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val roleLabel = remember(invitation.role, lang) { UserRole.fromCode(invitation.role).shortLabelFor(lang) }
    val labNames = remember(invitation.assignedLabIds, labs, lang) {
        if (invitation.assignedLabIds.isEmpty()) {
            SimlabStrings.pick(lang, "Belum ada Ruang Lab", "No Lab Room yet")
        } else {
            val map = labs.associateBy { it.code }
            invitation.assignedLabIds.joinToString(", ") { code -> map[code]?.name ?: code }
        }
    }
    val (badgeLabel, badgeVariant) = when {
        invitation.status == com.example.data.model.access.UserInvitation.STATUS_COMPLETED ->
            SimlabStrings.pick(lang, "Aktif", "Active") to BadgeVariant.SUCCESS
        invitation.status == com.example.data.model.access.UserInvitation.STATUS_REVOKED ->
            SimlabStrings.pick(lang, "Dicabut", "Revoked") to BadgeVariant.DANGER
        invitation.isExpired() || invitation.status == com.example.data.model.access.UserInvitation.STATUS_EXPIRED ->
            SimlabStrings.pick(lang, "Kedaluwarsa", "Expired") to BadgeVariant.DANGER
        else -> SimlabStrings.pick(lang, "Menunggu Setup Web", "Awaiting Web Setup") to BadgeVariant.WARNING
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("card_invitation_${invitation.id}")
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = invitation.email,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Diundang oleh ${invitation.invitedByName.ifBlank { "Creator Web" }}",
                        "Invited by ${invitation.invitedByName.ifBlank { "Creator Web" }}"
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            SimlabStatusBadge(text = badgeLabel, variant = badgeVariant)
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            SimlabStatusBadge(text = roleLabel, variant = BadgeVariant.PURPLE)
            JurusanBadge(majorCode = invitation.assignedMajorCode.ifBlank { "-" })
            if (invitation.positionHint.isNotBlank()) {
                SimlabStatusBadge(text = invitation.positionHint, variant = BadgeVariant.NEUTRAL)
            }
        }

        Text(
            text = "${SimlabStrings.labRoom(lang)}: $labNames",
            color = primary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        val isExpiredInvite = invitation.isExpired() ||
            invitation.status == com.example.data.model.access.UserInvitation.STATUS_EXPIRED
        if (invitation.status == com.example.data.model.access.UserInvitation.STATUS_INVITED && !isExpiredInvite) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onResend,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_resend_invite_${invitation.id}")
                ) {
                    Text(
                        text = SimlabStrings.pick(lang, "Kirim Ulang Link", "Resend Link"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                OutlinedButton(
                    onClick = onRevoke,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_revoke_invite_${invitation.id}")
                ) {
                    Text(
                        text = SimlabStrings.pick(lang, "Cabut Undangan", "Revoke Invite"),
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        } else if (isExpiredInvite) {
            OutlinedButton(
                onClick = onRevoke,
                enabled = !isProcessing,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_cleanup_invite_${invitation.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = null,
                    tint = Color(0xFFEF4444),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    SimlabStrings.pick(lang, "Hapus Bersih", "Clean Up"),
                    color = Color(0xFFEF4444),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}
