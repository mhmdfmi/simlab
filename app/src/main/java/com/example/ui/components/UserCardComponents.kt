package com.example.ui.components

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccessRequest
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.effectiveMajorLabelFor
import com.example.ui.theme.labelFor
import com.example.ui.theme.shortLabelFor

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
    val labsText = remember(user.assignedLabIds, user.hasGlobalLabAccess, labs, lang) {
        if (user.assignedLabIds.isEmpty()) {
            if (user.hasGlobalLabAccess) SimlabStrings.allLabRooms(lang) else SimlabStrings.pick(lang, "Belum ada Ruang Lab", "No Lab Room yet")
        } else {
            val labMap = labs.associateBy { it.code }
            user.assignedLabIds.joinToString(", ") { code -> labMap[code]?.name ?: code }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = if (isPermanentCreator) 1.5.dp else 1.dp,
                color = if (isPermanentCreator) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                shape = RoundedCornerShape(16.dp)
            )
            .padding(if (isCompact) 12.dp else 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = user.name.ifBlank { SimlabStrings.pick(lang, "Pengguna", "User") },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = if (isCompact) 13.5.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPermanentCreator) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                Icons.Default.Shield,
                                contentDescription = SimlabStrings.pick(lang, "Creator Permanen", "Permanent Creator"),
                                tint = Color(0xFFB45309),
                                modifier = Modifier.size(14.dp)
                            )
                        } else if (user.isSystemOwner) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Security, contentDescription = "Creator Web", tint = primary, modifier = Modifier.size(14.dp))
                        }
                    }
                    Text(
                        text = user.email,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isPermanentCreator || isSelf) {
                        IconButton(onClick = onEditDetails, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = SimlabStrings.pick(lang, "Edit Pengguna", "Edit User"),
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (!isPermanentCreator && !isSelf) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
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
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(SimlabStrings.pick(lang, "Role:", "Role:"), fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (isPermanentCreator || isSelf) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isPermanentCreator) Color(0xFFF59E0B).copy(alpha = 0.16f) else primary.copy(alpha = 0.12f))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (isPermanentCreator) Color(0xFFB45309) else primary,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPermanentCreator) {
                                SimlabStrings.pick(lang, "Creator Permanen", "Permanent Creator")
                            } else {
                                "${user.userRole.shortLabelFor(lang)} (${SimlabStrings.pick(lang, "Sendiri", "You")})"
                            },
                            color = if (isPermanentCreator) Color(0xFFB45309) else primary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(primary.copy(alpha = 0.14f))
                                .clickable { roleDropdownExpanded = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = user.userRole.shortLabelFor(lang),
                                color = primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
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

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${SimlabStrings.labRoom(lang)} (${user.effectiveMajorLabelFor(lang)}):",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.5.sp
                    )
                    Text(
                        text = labsText,
                        color = primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (canEditLabs) {
                    Spacer(modifier = Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = onOpenLabAssignment,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.MeetingRoom, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(SimlabStrings.pick(lang, "Jurusan & Ruang Lab", "Major & Lab Rooms"), fontSize = 10.5.sp)
                    }
                }
            }

            if (!isPermanentCreator && !isSelf) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = { onToggleBan(!user.banned) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (user.banned) Color(0xFF10B981) else Color(0xFFDC2626)
                        ),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(
                            if (user.banned) Icons.Default.CheckCircle else Icons.Default.Block,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (user.banned) SimlabStrings.pick(lang, "Aktifkan", "Activate") else SimlabStrings.pick(lang, "Nonaktifkan", "Deactivate"),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccessRequestCard(
    request: AccessRequest,
    nowMs: Long,
    isProcessing: Boolean,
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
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
            verticalAlignment = Alignment.Top
        ) {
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

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onApprove,
                enabled = !isProcessing && !isExpired,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F766E), contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(SimlabStrings.pick(lang, "Setujui & Atur Ruang Lab", "Approve & Assign Lab Rooms"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = onReject,
                enabled = !isProcessing,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(SimlabStrings.pick(lang, "Tolak & Hapus", "Reject & Delete"), color = Color(0xFFEF4444), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UserInvitationCard(
    invitation: com.example.data.model.UserInvitation,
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
        invitation.status == com.example.data.model.UserInvitation.STATUS_COMPLETED ->
            SimlabStrings.pick(lang, "Aktif", "Active") to BadgeVariant.SUCCESS
        invitation.status == com.example.data.model.UserInvitation.STATUS_REVOKED ->
            SimlabStrings.pick(lang, "Dicabut", "Revoked") to BadgeVariant.DANGER
        invitation.isExpired() || invitation.status == com.example.data.model.UserInvitation.STATUS_EXPIRED ->
            SimlabStrings.pick(lang, "Kedaluwarsa", "Expired") to BadgeVariant.DANGER
        else -> SimlabStrings.pick(lang, "Menunggu Setup Web", "Awaiting Web Setup") to BadgeVariant.WARNING
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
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

        if (invitation.status == com.example.data.model.UserInvitation.STATUS_INVITED && !invitation.isExpired()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = onResend,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        SimlabStrings.pick(lang, "Kirim Ulang Link", "Resend Link"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = onRevoke,
                    enabled = !isProcessing,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(
                        SimlabStrings.pick(lang, "Cabut Undangan", "Revoke Invite"),
                        color = Color(0xFFEF4444),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
