package com.example.ui.components.access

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
import androidx.compose.foundation.layout.heightIn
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
import com.example.data.model.access.AccessRequest
import com.example.data.model.access.AddressDetail
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import com.example.data.repository.shared.AppLanguage
import com.example.domain.access.ProfileValidation
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.shortLabelFor
import com.example.ui.components.shared.ConditionFilterChip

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
    val lang = LocalAppLanguage.current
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
        title = { Text(SimlabStrings.pick(lang, "Tambah Akun Pengguna Baru", "Add New User Account"), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = SimlabStrings.pick(
                        lang,
                        "Setiap pengguna non-permanen hanya tergabung pada 1 jurusan utama dan Ruang Lab yang sesuai jurusannya atau Ruang Bersama.",
                        "Each non-permanent user belongs to 1 primary major and matching Lab Rooms or Shared Rooms."
                    ),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(SimlabStrings.pick(lang, "Nama Lengkap", "Full Name")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Budi Santoso, S.Kom", "e.g. Budi Santoso, S.Kom")) },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(SimlabStrings.pick(lang, "Alamat Email Google", "Google Email Address")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. budi.santoso@gmail.com", "e.g. budi.santoso@gmail.com")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(SimlabStrings.pick(lang, "Username", "Username")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. budi_lab", "e.g. budi_lab")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = nipNim,
                    onValueChange = { nipNim = it },
                    label = { Text(SimlabStrings.pick(lang, "NIP / NIM / NBM", "Employee / Student ID")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = UserRole.fromCode(selectedRole).labelFor(lang),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(SimlabStrings.pick(lang, "Peran / Role", "Role")) },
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
                                text = { Text("${roleEnum.shortLabelFor(lang)} (${roleEnum.labelFor(lang)})") },
                                onClick = {
                                    roleDropdownExpanded = false
                                    selectedRole = roleEnum.code
                                    if (roleEnum == UserRole.KAPROG && selectedLabs.isEmpty()) {
                                        selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                            role = roleEnum.code,
                                            majorId = selectedMajorId,
                                            allLabs = labs
                                        ).toSet()
                                    }
                                }
                            )
                        }
                    }
                }

                Text(
                    SimlabStrings.pick(lang, "Jurusan Utama Pengguna (Wajib 1 Jurusan):", "User Primary Major (1 Required):"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (majors.isEmpty()) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Belum ada data jurusan. Tambahkan jurusan terlebih dahulu di Pengaturan Sistem.",
                            "No major data available. Add a major first in System Settings."
                        ),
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
                    label = { Text(SimlabStrings.pick(lang, "Jabatan / Unit Tugas (Opsional)", "Position / Unit (Optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(SimlabStrings.pick(lang, "No. WhatsApp / Kontak (Opsional)", "WhatsApp / Contact (Optional)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(SimlabStrings.pick(lang, "Alamat (Opsional)", "Address (Optional)")) },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    SimlabStrings.pick(
                        lang,
                        "Penugasan Ruang Lab (${selectedMajor?.code ?: "-"} & Ruang Bersama):",
                        "Lab Room Assignment (${selectedMajor?.code ?: "-"} & Shared):"
                    ),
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
                        label = { Text(SimlabStrings.pick(lang, "Gunakan Default Jurusan", "Use Major Default"), fontSize = 11.sp) },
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
                Text(SimlabStrings.pick(lang, "Simpan Akun", "Save Account"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}

@Composable
fun EditUserDetailsDialog(
    user: UserProfile,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        phone: String,
        position: String,
        nipNim: String,
        username: String,
        addressDetail: AddressDetail
    ) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEnglish = lang == AppLanguage.ENGLISH
    var name by remember { mutableStateOf(user.name) }
    var phone by remember { mutableStateOf(user.phone) }
    var position by remember { mutableStateOf(com.example.domain.access.UserPosition.normalizeOrBlank(user.position)) }
    var nipNim by remember { mutableStateOf(user.nipNim) }
    var username by remember { mutableStateOf(user.username) }
    var addressDetail by remember { mutableStateOf(user.addressDetail ?: AddressDetail()) }

    var nameError by remember { mutableStateOf<String?>(null) }
    var phoneError by remember { mutableStateOf<String?>(null) }
    var nipError by remember { mutableStateOf<String?>(null) }
    var addressErrors by remember { mutableStateOf(ProfileValidation.AddressFieldErrors()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(SimlabStrings.pick(lang, "Edit Profil: ${user.email}", "Edit Profile: ${user.email}"), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        nameError = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "Nama Lengkap *", "Full Name *")) },
                    isError = nameError != null,
                    supportingText = nameError?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_admin_edit_name")
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_admin_edit_username")
                )
                OutlinedTextField(
                    value = nipNim,
                    onValueChange = {
                        nipNim = it
                        nipError = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "NIP / NBM *", "NIP / NBM *")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. 1234 atau 19850110 201101 1 002", "e.g. 1234 or 19850110 201101 1 002")) },
                    isError = nipError != null,
                    supportingText = {
                        Text(
                            text = nipError ?: SimlabStrings.pick(
                                lang,
                                "Minimal 4 digit angka (hanya angka, spasi, titik, atau strip).",
                                "At least 4 digits (numbers, spaces, dots, or hyphens)."
                            ),
                            color = if (nipError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_admin_edit_nip")
                )
                UserPositionDropdown(
                    value = position,
                    onValueChange = { position = it },
                    enabled = true,
                    label = SimlabStrings.pick(lang, "Jabatan", "Position"),
                    testTag = "input_admin_edit_position"
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = {
                        phone = it
                        phoneError = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "Nomor WhatsApp / Kontak *", "WhatsApp / Contact Number *")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    isError = phoneError != null,
                    supportingText = phoneError?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error, fontSize = 11.sp) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_admin_edit_phone")
                )
                StructuredAddressForm(
                    value = addressDetail,
                    onValueChange = {
                        addressDetail = it
                        addressErrors = ProfileValidation.AddressFieldErrors()
                    },
                    errors = addressErrors,
                    legacyAddressReference = if (user.addressDetail == null) user.address else ""
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    when (val result = ProfileValidation.validateProfile(
                        name = name,
                        phone = phone,
                        nipNim = nipNim,
                        position = position,
                        addressDetail = addressDetail,
                        isEnglish = isEnglish
                    )) {
                        is ProfileValidation.ValidationResult.Valid -> {
                            val clean = result.profile
                            onSubmit(clean.name, clean.phone, clean.position, clean.nipNim, username, clean.addressDetail)
                        }
                        is ProfileValidation.ValidationResult.Invalid -> {
                            nameError = result.nameError
                            phoneError = result.phoneError
                            nipError = result.nipNimError
                            addressErrors = result.addressFieldErrors
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_admin_save_user_details")
            ) {
                Text(SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes"))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(SimlabStrings.cancel(lang))
            }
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
    val lang = LocalAppLanguage.current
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
        title = {
            Text(
                SimlabStrings.pick(lang, "Jurusan & Ruang Lab: ${user.name}", "Major & Lab Rooms: ${user.name}"),
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(SimlabStrings.pick(lang, "Pilih 1 Jurusan Utama:", "Select 1 Primary Major:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (majors.isEmpty()) {
                    Text(SimlabStrings.pick(lang, "Belum ada data jurusan.", "No major data yet."), fontSize = 11.sp, color = Color(0xFFEF4444))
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
                        text = SimlabStrings.pick(
                            lang,
                            "Ruang Lab dari jurusan sebelumnya otomatis dihapus agar isolasi jurusan tetap terjaga.",
                            "Lab Rooms from the previous major were automatically removed to keep major isolation."
                        ),
                        fontSize = 10.5.sp,
                        color = Color(0xFFD97706),
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    SimlabStrings.pick(
                        lang,
                        "Pilih Ruang Lab (${selectedMajor?.code ?: "-"} & Ruang Bersama):",
                        "Select Lab Rooms (${selectedMajor?.code ?: "-"} & Shared):"
                    ),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                if (user.userRole == UserRole.KAPROG && compatibleLabs.isNotEmpty()) {
                    AssistChip(
                        onClick = {
                            selectedLabs = MultiMajorScopePolicy.defaultLabCodesForRole(
                                role = UserRole.KAPROG.code,
                                majorId = selectedMajorId,
                                allLabs = labs
                            ).toSet()
                        },
                        label = { Text(SimlabStrings.pick(lang, "Gunakan Default Jurusan", "Use Major Default"), fontSize = 11.sp) },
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
                                text = SimlabStrings.pick(lang, "Kode: ${lab.code} • ${lab.effectiveMajorCode()}", "Code: ${lab.code} • ${lab.effectiveMajorCode()}"),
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
                Text(SimlabStrings.pick(lang, "Simpan Penugasan", "Save Assignment"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}


