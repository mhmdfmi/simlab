package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AccessRequest
import com.example.data.model.Lab
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.model.UserRole
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.TealDark

@Composable
fun AddUserDialog(
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    currentIsPermanentCreator: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (
        email: String,
        name: String,
        role: String,
        assignedMajorId: String,
        assignedMajorCode: String,
        assignedLabs: List<String>,
        phone: String,
        position: String,
        nipNim: String,
        username: String,
        address: String
    ) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var nipNim by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.STAF_LAB.code) }
    var selectedMajorId by remember(majors) { mutableStateOf(majors.firstOrNull()?.id.orEmpty()) }
    var selectedLabs by remember { mutableStateOf(setOf<String>()) }
    var phone by remember { mutableStateOf("") }
    var position by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    val selectedMajor = majors.firstOrNull { it.id == selectedMajorId }
    val compatibleLabs = remember(labs, selectedMajorId) {
        MultiMajorScopePolicy.assignableLabsForMajor(labs, selectedMajorId)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Akun Pengguna Baru", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Setiap pengguna non-permanen hanya tergabung pada 1 jurusan utama dan lab yang sesuai jurusannya atau Ruang Bersama.",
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
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    placeholder = { Text("mis. budi_lab") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nipNim,
                    onValueChange = { nipNim = it },
                    label = { Text("NIP / NIM / NBM") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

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
                                    if (roleEnum == UserRole.KAPROG && selectedLabs.isEmpty()) {
                                        selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                            role = roleEnum.code,
                                            majorId = selectedMajorId,
                                            allLabs = labs
                                        ).toSet()
                                    }
                                    roleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Jurusan Utama Pengguna (Wajib 1 Jurusan):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (majors.isEmpty()) {
                    Text(
                        text = "Belum ada data jurusan. Tambahkan jurusan terlebih dahulu di Pengaturan Sistem.",
                        fontSize = 11.sp,
                        color = Color(0xFFEF4444)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        majors.forEach { major ->
                            ConditionFilterChip(
                                label = "${major.code} • ${major.name}",
                                isSelected = selectedMajorId == major.id,
                                onClick = {
                                    selectedMajorId = major.id
                                    val filtered = MultiMajorScopePolicy.filterOutOfMajorLabCodes(
                                        selectedLabs.toList(),
                                        labs,
                                        major.id
                                    ).toSet()
                                    selectedLabs = if (selectedRole == UserRole.KAPROG.code && filtered.isEmpty()) {
                                        MultiMajorScopePolicy.defaultLabCodesForRole(
                                            role = selectedRole,
                                            majorId = major.id,
                                            allLabs = labs
                                        ).toSet()
                                    } else {
                                        filtered
                                    }
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = position,
                    onValueChange = { position = it },
                    label = { Text("Jabatan / Unit Tugas (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("No. WhatsApp / Kontak (Opsional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Alamat (Opsional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Penugasan Laboratorium (${selectedMajor?.code ?: "-"} & Ruang Bersama):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (selectedRole == UserRole.KAPROG.code && compatibleLabs.isNotEmpty()) {
                    AssistChip(
                        onClick = {
                            selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                role = UserRole.KAPROG.code,
                                majorId = selectedMajorId,
                                allLabs = labs
                            ).toSet()
                        },
                        label = { Text("Gunakan Default Jurusan", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        modifier = Modifier.testTag("btn_add_kaprog_default_labs")
                    )
                }
                compatibleLabs.forEach { lab ->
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
                        Text(
                            text = "${lab.name} (${lab.code}) • ${lab.effectiveMajorCode()}",
                            fontSize = 11.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = selectedMajor ?: return@Button
                    val safeLabs = MultiMajorScopePolicy.filterOutOfMajorLabCodes(selectedLabs.toList(), labs, m.id)
                    onSubmit(email, name, selectedRole, m.id, m.code, safeLabs, phone, position, nipNim, username, address)
                },
                enabled = name.isNotBlank() && email.isNotBlank() && selectedMajor != null,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Akun")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun EditUserDetailsDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSubmit: (name: String, phone: String, position: String, nipNim: String, username: String, address: String) -> Unit
) {
    var name by remember { mutableStateOf(user.name) }
    var phone by remember { mutableStateOf(user.phone) }
    var position by remember { mutableStateOf(user.position) }
    var nipNim by remember { mutableStateOf(user.nipNim) }
    var username by remember { mutableStateOf(user.username) }
    var address by remember { mutableStateOf(user.address) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Profil: ${user.email}", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Lengkap") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = nipNim, onValueChange = { nipNim = it }, label = { Text("NIP / NIM") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = position, onValueChange = { position = it }, label = { Text("Jabatan / Unit Tugas") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Nomor WhatsApp / Kontak") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Alamat") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(name, phone, position, nipNim, username, address) },
                enabled = name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun AssignMajorAndLabsDialog(
    user: UserProfile,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    onDismiss: () -> Unit,
    onSubmit: (selectedMajor: SchoolMajor, selectedLabCodes: List<String>) -> Unit
) {
    val initialMajorId = remember(user, majors) {
        user.assignedMajorId.takeIf { id -> majors.any { it.id == id } }
            ?: majors.firstOrNull { it.code.equals(user.assignedMajorCode, ignoreCase = true) }?.id
            ?: majors.firstOrNull()?.id.orEmpty()
    }
    var selectedMajorId by remember(user, majors) { mutableStateOf(initialMajorId) }
    var selectedLabs by remember(user, labs, initialMajorId) {
        val initial = if (user.assignedLabIds.isEmpty() && user.userRole == UserRole.KAPROG) {
            MultiMajorScopePolicy.defaultLabCodesForRole(UserRole.KAPROG.code, initialMajorId, labs)
        } else {
            user.assignedLabIds
        }
        mutableStateOf(initial.toSet())
    }
    var strippedNotice by remember { mutableStateOf(false) }

    val selectedMajor = majors.firstOrNull { it.id == selectedMajorId }
    val compatibleLabs = remember(labs, selectedMajorId) {
        MultiMajorScopePolicy.assignableLabsForMajor(labs, selectedMajorId)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Jurusan & Lab: ${user.name}", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Pilih 1 Jurusan Utama:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (majors.isEmpty()) {
                    Text("Belum ada data jurusan.", fontSize = 11.sp, color = Color(0xFFEF4444))
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        majors.forEach { major ->
                            ConditionFilterChip(
                                label = major.code,
                                isSelected = selectedMajorId == major.id,
                                onClick = {
                                    val filtered = MultiMajorScopePolicy.filterOutOfMajorLabCodes(
                                        selectedLabs.toList(),
                                        labs,
                                        major.id
                                    ).toSet()
                                    strippedNotice = filtered.size < selectedLabs.size
                                    selectedMajorId = major.id
                                    selectedLabs = filtered
                                }
                            )
                        }
                    }
                }

                if (strippedNotice) {
                    Text(
                        text = "Lab dari jurusan sebelumnya otomatis dihapus agar isolasi jurusan tetap terjaga.",
                        fontSize = 10.5.sp,
                        color = Color(0xFFD97706),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text("Pilih Ruangan (${selectedMajor?.code ?: "-"} & Ruang Bersama):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (user.userRole == UserRole.KAPROG && compatibleLabs.isNotEmpty()) {
                    AssistChip(
                        onClick = {
                            selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                role = UserRole.KAPROG.code,
                                majorId = selectedMajorId,
                                allLabs = labs
                            ).toSet()
                        },
                        label = { Text("Gunakan Default Jurusan", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        modifier = Modifier.testTag("btn_assign_kaprog_default_labs")
                    )
                }
                compatibleLabs.forEach { lab ->
                    val isChecked = selectedLabs.contains(lab.code)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable {
                                selectedLabs = if (isChecked) selectedLabs - lab.code else selectedLabs + lab.code
                            }
                            .padding(vertical = 4.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isChecked,
                            onCheckedChange = {
                                selectedLabs = if (it) selectedLabs + lab.code else selectedLabs - lab.code
                            },
                            colors = CheckboxDefaults.colors(checkedColor = TealDark)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(text = lab.name, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                            Text(
                                text = "Kode: ${lab.code} • ${lab.effectiveMajorCode()}",
                                fontSize = 10.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = selectedMajor ?: return@Button
                    val safe = MultiMajorScopePolicy.filterOutOfMajorLabCodes(selectedLabs.toList(), labs, m.id)
                    onSubmit(m, safe)
                },
                enabled = selectedMajor != null,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Penugasan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
fun InviteUserDialog(
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    vercelBaseUrl: String,
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSubmit: (
        email: String,
        role: String,
        assignedMajorId: String,
        assignedMajorCode: String,
        assignedLabs: List<String>,
        positionHint: String
    ) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var selectedRole by remember { mutableStateOf(UserRole.STAF_LAB.code) }
    var selectedMajorId by remember(majors) { mutableStateOf(majors.firstOrNull()?.id.orEmpty()) }
    var selectedLabs by remember { mutableStateOf(setOf<String>()) }
    var positionHint by remember { mutableStateOf("") }
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    val selectedMajor = majors.firstOrNull { it.id == selectedMajorId }
    val compatibleLabs = remember(labs, selectedMajorId) {
        MultiMajorScopePolicy.assignableLabsForMajor(labs, selectedMajorId)
    }
    val hasValidVercelUrl = vercelBaseUrl.trim().startsWith("https://", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Undang Pengguna Baru", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (hasValidVercelUrl) TealDark.copy(alpha = 0.14f) else Color(0x26EF4444)
                        )
                        .padding(10.dp)
                ) {
                    Text(
                        text = if (hasValidVercelUrl) {
                            "Tautan undangan dikirim via Firebase Auth ke halaman setup profil Vercel, lalu pengguna diarahkan mengunduh APK SIMLAB."
                        } else {
                            "URL server Vercel belum dikonfigurasi. Isi URL server di Pengaturan Sistem terlebih dahulu."
                        },
                        fontSize = 11.sp,
                        color = if (hasValidVercelUrl) MaterialTheme.colorScheme.primary else Color(0xFFEF4444)
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0x1FEF4444))
                            .border(1.dp, Color(0x66EF4444), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = "Kesalahan pengiriman undangan",
                            tint = Color(0xFFDC2626),
                            modifier = Modifier
                                .padding(top = 1.dp)
                                .size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        SelectionContainer {
                            Text(
                                text = errorMessage,
                                fontSize = 11.5.sp,
                                lineHeight = 16.sp,
                                color = Color(0xFFB91C1C),
                                modifier = Modifier.testTag("invite_error_banner")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text("Alamat Email Google Tujuan") },
                    placeholder = { Text("mis. staf.tkj@gmail.com") },
                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_invite_email")
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = UserRole.fromCode(selectedRole).displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Peran / Role") },
                        trailingIcon = {
                            IconButton(onClick = { roleDropdownExpanded = true }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih Peran")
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
                                    if (roleEnum == UserRole.KAPROG && selectedLabs.isEmpty()) {
                                        selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                            role = roleEnum.code,
                                            majorId = selectedMajorId,
                                            allLabs = labs
                                        ).toSet()
                                    }
                                    roleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Jurusan Utama (Wajib 1 Jurusan):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                if (majors.isEmpty()) {
                    Text(
                        text = "Belum ada data jurusan.",
                        fontSize = 11.sp,
                        color = Color(0xFFEF4444)
                    )
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        majors.forEach { major ->
                            ConditionFilterChip(
                                label = "${major.code} • ${major.name}",
                                isSelected = selectedMajorId == major.id,
                                onClick = {
                                    selectedMajorId = major.id
                                    val filtered = MultiMajorScopePolicy.filterOutOfMajorLabCodes(
                                        selectedLabs.toList(),
                                        labs,
                                        major.id
                                    ).toSet()
                                    selectedLabs = if (selectedRole == UserRole.KAPROG.code && filtered.isEmpty()) {
                                        MultiMajorScopePolicy.defaultLabCodesForRole(
                                            role = selectedRole,
                                            majorId = major.id,
                                            allLabs = labs
                                        ).toSet()
                                    } else {
                                        filtered
                                    }
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = positionHint,
                    onValueChange = { positionHint = it },
                    label = { Text("Jabatan / Unit Tugas (Opsional)") },
                    placeholder = { Text("mis. Teknisi Lab TKJ") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Penugasan Lab (${selectedMajor?.code ?: "-"} & Ruang Bersama):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (selectedRole == UserRole.KAPROG.code && compatibleLabs.isNotEmpty()) {
                    AssistChip(
                        onClick = {
                            selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                role = UserRole.KAPROG.code,
                                majorId = selectedMajorId,
                                allLabs = labs
                            ).toSet()
                        },
                        label = { Text("Gunakan Default Jurusan", fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        modifier = Modifier.testTag("btn_invite_kaprog_default_labs")
                    )
                }
                compatibleLabs.forEach { lab ->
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
                        Text(
                            text = "${lab.name} (${lab.code}) • ${lab.effectiveMajorCode()}",
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = selectedMajor ?: return@Button
                    val safeLabs = MultiMajorScopePolicy.filterOutOfMajorLabCodes(selectedLabs.toList(), labs, m.id)
                    onSubmit(email, selectedRole, m.id, m.code, safeLabs, positionHint)
                },
                enabled = !isSubmitting &&
                    hasValidVercelUrl &&
                    email.trim().contains("@") &&
                    selectedMajor != null,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_submit_invite")
            ) {
                Text(if (isSubmitting) "Mengirim..." else "Kirim Undangan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Batal") }
        }
    )
}

@Composable
fun ApproveAccessRequestDialog(
    request: AccessRequest,
    labs: List<Lab>,
    majors: List<SchoolMajor>,
    isSubmitting: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: (
        role: String,
        assignedMajorId: String,
        assignedMajorCode: String,
        assignedLabIds: List<String>
    ) -> Unit
) {
    var selectedRole by remember { mutableStateOf(UserRole.STAF_LAB.code) }
    var selectedMajorId by remember(majors) { mutableStateOf(majors.firstOrNull()?.id.orEmpty()) }
    var selectedLabs by remember { mutableStateOf(setOf<String>()) }
    var roleDropdownExpanded by remember { mutableStateOf(false) }

    val selectedMajor = majors.firstOrNull { it.id == selectedMajorId }
    val compatibleLabs = remember(labs, selectedMajorId) {
        MultiMajorScopePolicy.assignableLabsForMajor(labs, selectedMajorId)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Setujui Permintaan Akses", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = request.displayName.ifBlank { "Pemohon Akses" },
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = request.email,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = UserRole.fromCode(selectedRole).displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Tetapkan Peran / Role") },
                        trailingIcon = {
                            IconButton(onClick = { roleDropdownExpanded = true }) {
                                Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih Peran")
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
                                    if (roleEnum == UserRole.KAPROG && selectedLabs.isEmpty()) {
                                        selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                            role = roleEnum.code,
                                            majorId = selectedMajorId,
                                            allLabs = labs
                                        ).toSet()
                                    }
                                    roleDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Text("Pilih 1 Jurusan Utama:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    majors.forEach { major ->
                        ConditionFilterChip(
                            label = major.code,
                            isSelected = selectedMajorId == major.id,
                            onClick = {
                                selectedMajorId = major.id
                                val filtered = MultiMajorScopePolicy.filterOutOfMajorLabCodes(
                                    selectedLabs.toList(),
                                    labs,
                                    major.id
                                ).toSet()
                                selectedLabs = if (selectedRole == UserRole.KAPROG.code && filtered.isEmpty()) {
                                    MultiMajorScopePolicy.defaultLabCodesForRole(
                                        role = selectedRole,
                                        majorId = major.id,
                                        allLabs = labs
                                    ).toSet()
                                } else {
                                    filtered
                                }
                            }
                        )
                    }
                }

                Text(
                    text = "Pilih Laboratorium (${selectedMajor?.code ?: "-"} & Ruang Bersama):",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                compatibleLabs.forEach { lab ->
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
                        Text(
                            text = "${lab.name} (${lab.code}) • ${lab.effectiveMajorCode()}",
                            fontSize = 11.5.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val m = selectedMajor ?: return@Button
                    val safeLabs = MultiMajorScopePolicy.filterOutOfMajorLabCodes(selectedLabs.toList(), labs, m.id)
                    onConfirm(selectedRole, m.id, m.code, safeLabs)
                },
                enabled = !isSubmitting && selectedMajor != null,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_confirm_approve_request")
            ) {
                Text(if (isSubmitting) "Menyimpan..." else "Setujui Akses")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSubmitting) { Text("Batal") }
        }
    )
}

