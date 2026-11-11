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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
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

    var searchQuery by remember { mutableStateOf("") }
    var selectedRoleFilter by remember { mutableStateOf("ALL") }

    var showAddUserDialog by remember { mutableStateOf(false) }
    var userForLabAssignment by remember { mutableStateOf<UserProfile?>(null) }
    var userForEditDetails by remember { mutableStateOf<UserProfile?>(null) }
    var userForDeleteConfirm by remember { mutableStateOf<UserProfile?>(null) }

    val isCreator = currentUserProfile?.canManageUsers == true

    val filteredUsers = allUsers.filter { user ->
        val matchesQuery = searchQuery.isBlank() ||
                user.name.contains(searchQuery, ignoreCase = true) ||
                user.email.contains(searchQuery, ignoreCase = true) ||
                user.position.contains(searchQuery, ignoreCase = true)
        val matchesRole = selectedRoleFilter == "ALL" || user.role.equals(selectedRoleFilter, ignoreCase = true)
        matchesQuery && matchesRole
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

        // Header with Add Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Manajemen Pengguna",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Kelola akun pengelola, role sistem, & penugasan lab",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (isCreator) {
                Button(
                    onClick = { showAddUserDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Tambah", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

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
            // Search and Role Filter Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Cari nama, email, atau jabatan...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            // Role chips filter
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RoleFilterChip(
                    title = "Semua (${allUsers.size})",
                    isSelected = selectedRoleFilter == "ALL",
                    onClick = { selectedRoleFilter = "ALL" }
                )
                UserRole.entries.forEach { roleEnum ->
                    val count = allUsers.count { it.role.equals(roleEnum.code, ignoreCase = true) }
                    RoleFilterChip(
                        title = "${roleEnum.shortName} ($count)",
                        isSelected = selectedRoleFilter == roleEnum.code,
                        onClick = { selectedRoleFilter = roleEnum.code }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (filteredUsers.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surface)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Tidak ditemukan pengguna sesuai pencarian/filter.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                    }
                } else {
                    items(filteredUsers, key = { it.id }) { user ->
                        UserCardItem(
                            user = user,
                            labs = labs,
                            onRoleChange = { newRole ->
                                coroutineScope.launch {
                                    val res = userRepository.updateUserRole(user.id, newRole)
                                    if (res.isSuccess) {
                                        Toast.makeText(context, "Role ${user.name} diperbarui ke $newRole", Toast.LENGTH_SHORT).show()
                                    } else {
                                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onOpenLabAssignment = { userForLabAssignment = user },
                            onEditDetails = { userForEditDetails = user },
                            onDelete = { userForDeleteConfirm = user },
                            onToggleBan = { banned ->
                                coroutineScope.launch {
                                    userRepository.toggleUserBan(user.id, banned)
                                    Toast.makeText(context, if (banned) "Pengguna dinonaktifkan" else "Pengguna diaktifkan", Toast.LENGTH_SHORT).show()
                                }
                            }
                        )
                    }
                }

                item {
                    Spacer(modifier = Modifier.height(60.dp))
                }
            }
        }
    }

    // Modal Tambah Pengguna Baru
    if (showAddUserDialog) {
        AddUserDialog(
            labs = labs,
            onDismiss = { showAddUserDialog = false },
            onSubmit = { email, name, role, assignedLabs, phone, position ->
                coroutineScope.launch {
                    val res = userRepository.createUser(
                        email = email,
                        name = name,
                        role = role,
                        assignedLabIds = assignedLabs,
                        phone = phone,
                        position = position
                    )
                    if (res.isSuccess) {
                        Toast.makeText(context, "Akun $name ($email) berhasil ditambahkan!", Toast.LENGTH_LONG).show()
                        showAddUserDialog = false
                    } else {
                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Modal Edit Details Pengguna
    userForEditDetails?.let { targetUser ->
        EditUserDetailsDialog(
            user = targetUser,
            onDismiss = { userForEditDetails = null },
            onSubmit = { name, phone, position ->
                coroutineScope.launch {
                    val res = userRepository.updateUserDetails(targetUser.id, name, phone, position)
                    if (res.isSuccess) {
                        Toast.makeText(context, "Data ${targetUser.name} diperbarui!", Toast.LENGTH_SHORT).show()
                        userForEditDetails = null
                    } else {
                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    // Modal Hapus Pengguna Confirm
    userForDeleteConfirm?.let { targetUser ->
        AlertDialog(
            onDismissRequest = { userForDeleteConfirm = null },
            title = { Text("Konfirmasi Hapus Pengguna", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Apakah Anda yakin ingin menghapus akun ${targetUser.name} (${targetUser.email})? Tindakan ini akan menghapus akses akun ini ke dalam sistem.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = userRepository.deleteUser(targetUser.id)
                            if (res.isSuccess) {
                                Toast.makeText(context, "Akun ${targetUser.name} telah dihapus", Toast.LENGTH_SHORT).show()
                                userForDeleteConfirm = null
                            } else {
                                Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Hapus Akun")
                }
            },
            dismissButton = {
                TextButton(onClick = { userForDeleteConfirm = null }) {
                    Text("Batal")
                }
            }
        )
    }

    // Modal Penugasan Lab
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
fun RoleFilterChip(
    title: String,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (isSelected) TealDark else MaterialTheme.colorScheme.surface)
            .border(1.dp, if (isSelected) TealDark else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Text(
            text = title,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
            color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun UserCardItem(
    user: UserProfile,
    labs: List<Lab>,
    onRoleChange: (String) -> Unit,
    onOpenLabAssignment: () -> Unit,
    onEditDetails: () -> Unit,
    onDelete: () -> Unit,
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
                            text = user.name.ifBlank { "Pengguna Belum Bernama" },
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
                    if (user.position.isNotBlank() || user.phone.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (user.position.isNotBlank()) {
                                Text(
                                    text = user.position,
                                    color = TealDark,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (user.position.isNotBlank() && user.phone.isNotBlank()) {
                                Text(" • ", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (user.phone.isNotBlank()) {
                                Text(
                                    text = user.phone,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    SimlabStatusBadge(
                        text = if (user.banned) "Nonaktif" else "Aktif",
                        variant = if (user.banned) BadgeVariant.DANGER else BadgeVariant.SUCCESS
                    )
                    IconButton(onClick = onEditDetails, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit User", tint = TealDark, modifier = Modifier.size(16.dp))
                    }
                    if (!user.isSystemOwner) {
                        IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus User", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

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
                            text = user.userRole.shortName,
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
                    val labsText = if (user.assignedLabIds.isEmpty()) {
                        "Semua Lab (Global)"
                    } else {
                        user.assignedLabIds.joinToString(", ") { code ->
                            labs.firstOrNull { it.code == code }?.name ?: code
                        }
                    }
                    Text(
                        text = labsText,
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
fun AddUserDialog(
    labs: List<Lab>,
    onDismiss: () -> Unit,
    onSubmit: (email: String, name: String, role: String, assignedLabs: List<String>, phone: String, position: String) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.STAF_LAB.code) }
    var selectedLabs by remember { mutableStateOf(setOf<String>()) }
    var phone by remember { mutableStateOf("") }
    var position by remember { mutableStateOf("") }
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Akun Pengguna Baru", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Daftarkan akun email Google staf/guru. Pengguna dapat langsung masuk dengan Google menggunakan email ini.",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Lengkap") },
                    placeholder = { Text("mis. Budi Santoso, S.Kom") },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Alamat Email Google") },
                    placeholder = { Text("mis. budi.santoso@gmail.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Role Dropdown
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = UserRole.fromCode(selectedRole).displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Peran / Role") },
                        trailingIcon = {
                            IconButton(onClick = { roleDropdownExpanded = true }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { roleDropdownExpanded = true }
                    )
                    DropdownMenu(
                        expanded = roleDropdownExpanded,
                        onDismissRequest = { roleDropdownExpanded = false }
                    ) {
                        UserRole.entries.forEach { roleEnum ->
                            DropdownMenuItem(
                                text = { Text("${roleEnum.shortName} (${roleEnum.displayName})") },
                                onClick = {
                                    selectedRole = roleEnum.code
                                    roleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = position,
                    onValueChange = { position = it },
                    label = { Text("Jabatan / Unit Tugas (Opsional)") },
                    placeholder = { Text("mis. Teknisi Lab / Guru Produktif") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("No. WhatsApp / Kontak (Opsional)") },
                    placeholder = { Text("mis. 08123456789") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Penugasan Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                labs.forEach { lab ->
                    val isChecked = selectedLabs.contains(lab.code)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                selectedLabs = if (isChecked) selectedLabs - lab.code else selectedLabs + lab.code
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = { checked ->
                                selectedLabs = if (checked) selectedLabs + lab.code else selectedLabs - lab.code
                            },
                            colors = CheckboxDefaults.colors(checkedColor = TealDark)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "${lab.name} (${lab.code})", fontSize = 11.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank() || email.isBlank()) return@Button
                    onSubmit(email, name, selectedRole, selectedLabs.toList(), phone, position)
                },
                enabled = name.isNotBlank() && email.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Akun")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
fun EditUserDetailsDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSubmit: (name: String, phone: String, position: String) -> Unit
) {
    var name by remember { mutableStateOf(user.name) }
    var phone by remember { mutableStateOf(user.phone) }
    var position by remember { mutableStateOf(user.position) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profil: ${user.email}", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = position,
                    onValueChange = { position = it },
                    label = { Text("Jabatan / Unit Tugas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Nomor WhatsApp / Kontak") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(name, phone, position) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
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
