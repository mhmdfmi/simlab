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
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight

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
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    val isSelf = currentUser?.id == user.id
    val isPermanentCreator = user.isPermanentCreatorWeb
    val currentIsPermanentCreator = currentUser?.isPermanentCreatorWeb == true
    val canEditLabs = !isPermanentCreator && !isSelf && (!user.isCreatorWeb || currentIsPermanentCreator)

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
                            text = user.name.ifBlank { "Pengguna Belum Bernama" },
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = if (isCompact) 13.5.sp else 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isPermanentCreator) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Shield, contentDescription = "Creator Permanen", tint = Color(0xFFB45309), modifier = Modifier.size(14.dp))
                        } else if (user.isSystemOwner) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Security, contentDescription = "Creator Web", tint = TealLight, modifier = Modifier.size(14.dp))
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
                            Icon(Icons.Default.Edit, contentDescription = "Edit User", tint = TealDark, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (!isPermanentCreator && !isSelf) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus User", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                SimlabStatusBadge(
                    text = if (user.banned) "Nonaktif" else "Aktif",
                    variant = if (user.banned) BadgeVariant.DANGER else BadgeVariant.SUCCESS
                )
                JurusanBadge(majorCode = user.effectiveMajorLabel())
                if (user.position.isNotBlank()) {
                    SimlabStatusBadge(text = user.position, variant = BadgeVariant.NEUTRAL)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Role Sistem:", fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)

                if (isPermanentCreator || isSelf) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isPermanentCreator) Color(0xFFFEF3C7) else Color(0x150F766E))
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = if (isPermanentCreator) Color(0xFFB45309) else TealDark,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPermanentCreator) "Creator Permanen" else "${user.userRole.shortName} (Sendiri)",
                            color = if (isPermanentCreator) Color(0xFFB45309) else TealDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                } else {
                    Box {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0x200F766E))
                                .clickable { roleDropdownExpanded = true }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = user.userRole.shortName,
                                color = TealDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                        }
                        DropdownMenu(
                            expanded = roleDropdownExpanded,
                            onDismissRequest = { roleDropdownExpanded = false }
                        ) {
                            UserRole.entries.forEach { roleEnum ->
                                DropdownMenuItem(
                                    text = { Text("${roleEnum.shortName} (${roleEnum.displayName})", fontSize = 12.sp) },
                                    onClick = {
                                        onRoleChange(roleEnum.code)
                                        roleDropdownExpanded = false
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
                        text = "Penugasan Lab (${user.effectiveMajorLabel()}):",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.5.sp
                    )
                    val labsText = if (user.assignedLabIds.isEmpty()) {
                        if (user.hasGlobalLabAccess) "Semua Lab (Global)" else "Belum ada Lab"
                    } else {
                        user.assignedLabIds.joinToString(", ") { code ->
                            labs.firstOrNull { it.code == code }?.name ?: code
                        }
                    }
                    Text(
                        text = labsText,
                        color = TealLight,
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
                        Text("Jurusan & Lab", fontSize = 10.5.sp)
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
                        Text(if (user.banned) "Aktifkan User" else "Nonaktifkan", fontSize = 11.sp)
                    }
                }
            }
        }
    }
}
