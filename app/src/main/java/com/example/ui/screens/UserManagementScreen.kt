package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.application.MultiMajorUserAssignmentService
import com.example.data.model.Lab
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.data.repository.AuditRepository
import com.example.data.repository.UserRepository
import com.example.ui.components.AddUserDialog
import com.example.ui.components.AssignMajorAndLabsDialog
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.EditUserDetailsDialog
import com.example.ui.components.SimlabAdaptiveCardGrid
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.UserCardItem
import com.example.ui.theme.TealDark
import kotlinx.coroutines.launch

@Composable
fun UserManagementScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    userRepository: UserRepository,
    auditRepository: AuditRepository,
    majors: List<SchoolMajor> = emptyList()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val allUsers by userRepository.observeAllUsers().collectAsState(initial = emptyList())
    val assignmentService = remember(userRepository, auditRepository) {
        MultiMajorUserAssignmentService(userRepository, auditRepository)
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedRoleFilter by remember { mutableStateOf("ALL") }

    var showAddUserDialog by remember { mutableStateOf(false) }
    var userForLabAssignment by remember { mutableStateOf<UserProfile?>(null) }
    var userForEditDetails by remember { mutableStateOf<UserProfile?>(null) }
    var userForDeleteConfirm by remember { mutableStateOf<UserProfile?>(null) }
    var pendingRoleChange by remember { mutableStateOf<Pair<UserProfile, String>?>(null) }
    var pendingBanAction by remember { mutableStateOf<Pair<UserProfile, Boolean>?>(null) }

    val isCreator = currentUserProfile?.canManageUsers == true

    val filteredUsers = remember(allUsers, searchQuery, selectedRoleFilter) {
        allUsers.filter { user ->
            val matchesQuery = searchQuery.isBlank() ||
                user.name.contains(searchQuery, ignoreCase = true) ||
                user.email.contains(searchQuery, ignoreCase = true) ||
                user.assignedMajorCode.contains(searchQuery, ignoreCase = true) ||
                user.position.contains(searchQuery, ignoreCase = true) ||
                user.nipNim.contains(searchQuery, ignoreCase = true) ||
                user.username.contains(searchQuery, ignoreCase = true)
            val matchesRole = selectedRoleFilter == "ALL" || user.role.equals(selectedRoleFilter, ignoreCase = true)
            matchesQuery && matchesRole
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(14.dp))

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
                        text = "Kelola akun pengelola, role, jurusan utama & penugasan lab",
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
                    text = "Akses Terbatas: Menu Manajemen Pengguna hanya dapat diakses oleh akun Creator Web Permanen.",
                    color = Color(0xFFEF4444),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Cari nama, email, jurusan, NIP...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ConditionFilterChip(
                    label = "Semua (${allUsers.size})",
                    isSelected = selectedRoleFilter == "ALL",
                    onClick = { selectedRoleFilter = "ALL" }
                )
                UserRole.entries.forEach { roleEnum ->
                    val count = allUsers.count { it.role.equals(roleEnum.code, ignoreCase = true) }
                    ConditionFilterChip(
                        label = "${roleEnum.shortName} ($count)",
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
                    item {
                        SimlabAdaptiveCardGrid(
                            items = filteredUsers,
                            minCardWidth = 300.dp,
                            maxColumns = 2,
                            keySelector = { it.id }
                        ) { user, isCompact ->
                            UserCardItem(
                                user = user,
                                currentUser = currentUserProfile,
                                labs = labs,
                                isCompact = isCompact,
                                onRoleChange = { newRole ->
                                    if (!newRole.equals(user.role, ignoreCase = true)) {
                                        pendingRoleChange = user to newRole
                                    }
                                },
                                onOpenLabAssignment = { userForLabAssignment = user },
                                onEditDetails = { userForEditDetails = user },
                                onDelete = { userForDeleteConfirm = user },
                                onToggleBan = { banned -> pendingBanAction = user to banned }
                            )
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(60.dp)) }
            }
        }
    }

    if (showAddUserDialog) {
        AddUserDialog(
            labs = labs,
            majors = majors,
            currentIsPermanentCreator = currentUserProfile?.isPermanentCreatorWeb == true,
            onDismiss = { showAddUserDialog = false },
            onSubmit = { email, name, role, majorId, majorCode, assignedLabs, phone, position, nipNim, username, address ->
                coroutineScope.launch {
                    val res = userRepository.createUser(
                        email = email,
                        name = name,
                        role = role,
                        assignedLabIds = assignedLabs,
                        phone = phone,
                        position = position,
                        nipNim = nipNim,
                        username = username,
                        address = address,
                        operatorUserId = currentUserProfile?.id ?: "",
                        assignedMajorId = majorId,
                        assignedMajorCode = majorCode
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "CREATE_USER",
                            entityType = "USER",
                            entityId = email.trim().lowercase(),
                            labId = "GLOBAL",
                            majorId = majorId,
                            majorCode = majorCode,
                            details = "Menambahkan akun '$name' (${email.trim().lowercase()}) sebagai $role • Jurusan $majorCode"
                        )
                        Toast.makeText(context, "Akun $name ($majorCode) berhasil ditambahkan!", Toast.LENGTH_LONG).show()
                        showAddUserDialog = false
                    } else {
                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    userForEditDetails?.let { targetUser ->
        EditUserDetailsDialog(
            user = targetUser,
            onDismiss = { userForEditDetails = null },
            onSubmit = { name, phone, position, nipNim, username, address ->
                coroutineScope.launch {
                    val res = userRepository.updateUserDetails(
                        operatorUserId = currentUserProfile?.id ?: "",
                        targetUser = targetUser,
                        name = name,
                        phone = phone,
                        position = position,
                        nipNim = nipNim,
                        username = username,
                        address = address
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "UPDATE_USER_DETAILS",
                            entityType = "USER",
                            entityId = targetUser.id,
                            labId = "GLOBAL",
                            details = "Memperbarui detail pengguna '$name' (${targetUser.email})"
                        )
                        Toast.makeText(context, "Data ${targetUser.name} diperbarui!", Toast.LENGTH_SHORT).show()
                        userForEditDetails = null
                    } else {
                        Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    userForDeleteConfirm?.let { targetUser ->
        AlertDialog(
            onDismissRequest = { userForDeleteConfirm = null },
            title = { Text("Konfirmasi Hapus Pengguna", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    text = "Apakah Anda yakin ingin menghapus akun ${targetUser.name} (${targetUser.email})?",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = userRepository.deleteUser(currentUserProfile?.id ?: "", targetUser)
                            if (res.isSuccess) {
                                auditRepository.logActivity(
                                    actorId = currentUserProfile?.id ?: "",
                                    actorName = currentUserProfile?.name ?: "Creator Web",
                                    actorRole = currentUserProfile?.role ?: "creator_web",
                                    action = "DELETE_USER",
                                    entityType = "USER",
                                    entityId = targetUser.id,
                                    labId = "GLOBAL",
                                    details = "Menghapus akun '${targetUser.name}' (${targetUser.email})"
                                )
                                Toast.makeText(context, "Akun ${targetUser.name} telah dihapus", Toast.LENGTH_SHORT).show()
                                userForDeleteConfirm = null
                            } else {
                                Toast.makeText(context, "Gagal: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) { Text("Hapus Akun") }
            },
            dismissButton = { TextButton(onClick = { userForDeleteConfirm = null }) { Text("Batal") } }
        )
    }

    userForLabAssignment?.let { targetUser ->
        AssignMajorAndLabsDialog(
            user = targetUser,
            labs = labs,
            majors = majors,
            onDismiss = { userForLabAssignment = null },
            onSubmit = { selectedMajor, updatedAssignedLabs ->
                val operator = currentUserProfile ?: return@AssignMajorAndLabsDialog
                coroutineScope.launch {
                    val res = assignmentService.updateMajorAndLabs(
                        operator = operator,
                        targetUser = targetUser,
                        selectedMajor = selectedMajor,
                        requestedLabCodes = updatedAssignedLabs,
                        allLabs = labs
                    )
                    if (res.isSuccess) {
                        Toast.makeText(context, "Jurusan & lab ${targetUser.name} disimpan!", Toast.LENGTH_SHORT).show()
                        userForLabAssignment = null
                    } else {
                        Toast.makeText(context, "Gagal update: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    pendingRoleChange?.let { (targetUser, newRole) ->
        val nextRoleEnum = UserRole.fromCode(newRole)
        SimlabConfirmDialog(
            title = "Konfirmasi Ubah Role",
            message = "Ubah role '${targetUser.name}' (${targetUser.email}) menjadi ${nextRoleEnum.shortName}?",
            confirmText = "Ya, Ubah Role",
            accentColor = TealDark,
            confirmButtonTag = "btn_confirm_role_change",
            onConfirm = {
                pendingRoleChange = null
                coroutineScope.launch {
                    val defaultLabs = com.example.domain.MultiMajorScopePolicy.defaultLabCodesForRole(
                        role = newRole,
                        majorId = targetUser.assignedMajorId,
                        allLabs = labs
                    )
                    val res = userRepository.updateUserRole(
                        operatorUserId = currentUserProfile?.id ?: "",
                        targetUser = targetUser,
                        newRole = newRole,
                        defaultAssignedLabs = defaultLabs
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "UPDATE_USER_ROLE",
                            entityType = "USER",
                            entityId = targetUser.id,
                            labId = "GLOBAL",
                            details = "Mengubah role '${targetUser.name}' menjadi $newRole"
                        )
                        Toast.makeText(context, "Role diperbarui ke ${nextRoleEnum.shortName}", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal ubah role", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { pendingRoleChange = null }
        )
    }

    pendingBanAction?.let { (targetUser, banned) ->
        SimlabConfirmDialog(
            title = if (banned) "Nonaktifkan Akun Pengguna?" else "Aktifkan Kembali Akun?",
            message = if (banned) {
                "Nonaktifkan akun '${targetUser.name}' (${targetUser.email})?"
            } else {
                "Aktifkan kembali akun '${targetUser.name}' (${targetUser.email})?"
            },
            confirmText = if (banned) "Ya, Nonaktifkan" else "Ya, Aktifkan",
            icon = if (banned) Icons.Default.Block else Icons.Default.CheckCircle,
            accentColor = if (banned) Color(0xFFDC2626) else Color(0xFF10B981),
            confirmButtonTag = "btn_confirm_ban_toggle",
            onConfirm = {
                pendingBanAction = null
                coroutineScope.launch {
                    val res = userRepository.toggleUserBan(currentUserProfile?.id ?: "", targetUser, banned)
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "TOGGLE_USER_BAN",
                            entityType = "USER",
                            entityId = targetUser.id,
                            labId = "GLOBAL",
                            details = "${if (banned) "Menonaktifkan" else "Mengaktifkan"} '${targetUser.name}'"
                        )
                        Toast.makeText(context, if (banned) "Pengguna dinonaktifkan" else "Pengguna diaktifkan", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal", Toast.LENGTH_LONG).show()
                    }
                }
            },
            onDismiss = { pendingBanAction = null }
        )
    }
}
