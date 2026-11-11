package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.UserRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch

@Composable
fun UserManagementScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    userRepository: UserRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allUsers by userRepository.observeAllUsers().collectAsState(initial = emptyList())
    var userForLabAssignment by remember { mutableStateOf<UserProfile?>(null) }

    val isCreator = currentUserProfile?.canManageUsers == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Column {
                Text(
                    text = "Manajemen Pengguna (User)",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Khusus Creator Web: penetapan role dan assignment laboratorium (PRD F09)",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (!isCreator) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0x20EF4444))
                    .border(1.dp, Color(0x40EF4444), RoundedCornerShape(16.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Akses Terbatas: Menu Manajemen Pengguna hanya dapat diakses oleh akun Creator Web (Super Admin).",
                    color = Color(0xFFEF4444),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = "Total Pengguna Terdaftar (${allUsers.size} Akun)",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                items(allUsers, key = { it.id }) { user ->
                    UserCardItem(
                        user = user,
                        labs = labs,
                        onRoleChange = { newRole ->
                            coroutineScope.launch {
                                val res = userRepository.updateUserRole(user.id, newRole)
                                if (res.isSuccess) {
                                    Toast.makeText(context, "Role ${user.name} diperbarui ke $newRole", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onOpenLabAssignment = {
                            userForLabAssignment = user
                        },
                        onToggleBan = { banned ->
                            coroutineScope.launch {
                                userRepository.toggleUserBan(user.id, banned)
                                Toast.makeText(context, if (banned) "Pengguna dinonaktifkan" else "Pengguna diaktifkan", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
                item {
                    Spacer(modifier = Modifier.height(60.dp))
                }
            }
        }
    }

    userForLabAssignment?.let { targetUser ->
        AssignLabsDialog(
            user = targetUser,
            labs = labs,
            onDismiss = { userForLabAssignment = null },
            onSubmit = { updatedAssignedLabs ->
                coroutineScope.launch {
                    val res = userRepository.updateUserAssignedLabs(targetUser.id, updatedAssignedLabs)
                    if (res.isSuccess) {
                        Toast.makeText(context, "Penugasan lab untuk ${targetUser.name} disimpan!", Toast.LENGTH_SHORT).show()
                        userForLabAssignment = null
                    } else {
                        Toast.makeText(context, "Gagal update: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@Composable
fun UserCardItem(
    user: UserProfile,
    labs: List<Lab>,
    onRoleChange: (String) -> Unit,
    onOpenLabAssignment: () -> Unit,
    onToggleBan: (Boolean) -> Unit
) {
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = user.name,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (user.isSystemOwner) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Default.Security, contentDescription = "Creator Web", tint = TealLight, modifier = Modifier.size(16.dp))
                        }
                    }
                    Text(
                        text = user.email,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }

                SimlabStatusBadge(
                    text = if (user.banned) "Nonaktif" else "Aktif",
                    variant = if (user.banned) BadgeVariant.DANGER else BadgeVariant.SUCCESS
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Role selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Role Sistem:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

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
                            text = user.userRole.displayName,
                            color = TealDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(Icons.Default.ArrowDropDown, contentDescription = null, tint = TealDark)
                    }

                    DropdownMenu(
                        expanded = roleDropdownExpanded,
                        onDismissRequest = { roleDropdownExpanded = false }
                    ) {
                        UserRole.entries.forEach { roleEnum ->
                            DropdownMenuItem(
                                text = { Text(roleEnum.displayName, fontSize = 12.sp) },
                                onClick = {
                                    onRoleChange(roleEnum.code)
                                    roleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Assigned Labs Row with button to edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Penugasan Lab:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp
                    )
                    Text(
                        text = if (user.assignedLabIds.isEmpty()) "Semua Lab (Global)" else user.assignedLabIds.joinToString(", "),
                        color = TealLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                OutlinedButton(
                    onClick = onOpenLabAssignment,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(Icons.Default.MeetingRoom, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ubah Lab", fontSize = 10.sp)
                }
            }

            // Ban/Unban action (protected for system owner)
            if (!user.isSystemOwner) {
                Spacer(modifier = Modifier.height(8.dp))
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

@Composable
fun AssignLabsDialog(
    user: UserProfile,
    labs: List<Lab>,
    onDismiss: () -> Unit,
    onSubmit: (List<String>) -> Unit
) {
    var selectedLabs by remember { mutableStateOf(user.assignedLabIds.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Penugasan Lab: ${user.name}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Pilih satu atau beberapa laboratorium yang berada di bawah wewenang operasional pengguna ini. Kosongkan semua jika ingin memberi akses global.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(4.dp))

                labs.forEach { lab ->
                    val isChecked = selectedLabs.contains(lab.code)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedLabs = if (isChecked) {
                                    selectedLabs - lab.code
                                } else {
                                    selectedLabs + lab.code
                                }
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                selectedLabs = if (checked) {
                                    selectedLabs + lab.code
                                } else {
                                    selectedLabs - lab.code
                                }
                            },
                            colors = CheckboxDefaults.colors(checkedColor = TealDark)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(text = "${lab.name} (${lab.code})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text(text = lab.location, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selectedLabs.toList()) },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Penugasan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
