package com.example.ui.components.master

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.access.UserProfile
import com.example.domain.reporting.ReportSignatoryLinker
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.components.reporting.ReportUserPickerDialog
import com.example.ui.components.shared.ConditionFilterChip

@Composable
fun AddLabDialog(
    majors: List<SchoolMajor>,
    users: List<UserProfile> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (Lab) -> Unit
) {
    val lang = LocalAppLanguage.current
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var capacityStr by remember { mutableStateOf("36") }
    var location by remember { mutableStateOf(SimlabStrings.pick(lang, "Gedung A Lt. 2", "Building A Fl. 2")) }
    var picUserId by remember { mutableStateOf("") }
    var picName by remember { mutableStateOf("") }
    var picNip by remember { mutableStateOf("") }
    var picPosition by remember { mutableStateOf("") }
    var showPickPicDialog by remember { mutableStateOf(false) }
    var isSharedRoom by remember { mutableStateOf(majors.isEmpty()) }
    var selectedMajorId by remember(majors) { mutableStateOf(majors.firstOrNull()?.id.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedMajor = majors.firstOrNull { it.id == selectedMajorId }
    val activeUsers = remember(users) { users.filter { it.isActiveApproved && !it.banned } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(SimlabStrings.pick(lang, "Tambah Ruang Lab Baru", "Add New Lab Room"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().replace(" ", "")
                        errorMsg = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "Kode Ruang Lab (contoh: TKR1, RPL2, TIK)", "Lab Room Code (e.g., TKR1, RPL2, TIK)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "Nama Ruang Lab", "Lab Room Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(SimlabStrings.pick(lang, "Ruang Bersama (Lintas Jurusan)", "Shared Room (Cross-Major)"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isSharedRoom) {
                                SimlabStrings.pick(lang, "Dapat diakses oleh semua jurusan", "Accessible by all majors")
                            } else {
                                SimlabStrings.pick(lang, "Terbatas untuk 1 jurusan utama", "Restricted to 1 primary major")
                            },
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isSharedRoom,
                        onCheckedChange = {
                            isSharedRoom = it
                            errorMsg = null
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = TealLight)
                    )
                }

                if (!isSharedRoom) {
                    Text(SimlabStrings.pick(lang, "Jurusan Pemilik Ruang:", "Owning Major:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (majors.isEmpty()) {
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Belum ada data jurusan aktif. Aktifkan Ruang Bersama atau tambahkan jurusan terlebih dahulu.",
                                "No active majors yet. Enable Shared Room or add a major first."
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
                                        errorMsg = null
                                    }
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = capacityStr,
                    onValueChange = { capacityStr = it },
                    label = { Text(SimlabStrings.pick(lang, "Kapasitas Siswa (Kursi)", "Student Capacity (Seats)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(SimlabStrings.pick(lang, "Lokasi Gedung / Lantai", "Building / Floor Location")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (activeUsers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showPickPicDialog = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                SimlabStrings.pick(lang, "Pilih Pengelola Lab", "Pick Lab Manager"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (picUserId.isNotBlank()) {
                            TextButton(
                                onClick = { picUserId = "" },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(SimlabStrings.pick(lang, "Lepas", "Unlink"), fontSize = 11.sp)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = picName,
                    onValueChange = { picName = it },
                    label = { Text(SimlabStrings.pick(lang, "Nama Pengelola Lab (PIC)", "Lab Manager Name (PIC)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = picNip,
                    onValueChange = { picNip = it.take(50) },
                    label = { Text(SimlabStrings.pick(lang, "NIP / NBM Pengelola", "Manager NIP / NBM")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = picPosition,
                    onValueChange = { picPosition = it.take(80) },
                    label = { Text(SimlabStrings.pick(lang, "Jabatan Tertulis (opsional)", "Written Position (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, fontSize = 11.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanCode = code.trim().uppercase()
                    val cleanName = name.trim()
                    if (cleanCode.isBlank()) {
                        errorMsg = SimlabStrings.pick(lang, "Kode ruang lab wajib diisi.", "Lab room code is required.")
                        return@Button
                    }
                    if (cleanName.isBlank()) {
                        errorMsg = SimlabStrings.pick(lang, "Nama ruang lab wajib diisi.", "Lab room name is required.")
                        return@Button
                    }
                    if (!isSharedRoom && selectedMajor == null) {
                        errorMsg = SimlabStrings.pick(
                            lang,
                            "Pilih jurusan pemilik ruang atau tandai sebagai Ruang Bersama.",
                            "Select an owning major or mark as Shared Room."
                        )
                        return@Button
                    }
                    val cap = (capacityStr.toIntOrNull() ?: 36).coerceAtLeast(1)
                    val newLab = Lab(
                        code = cleanCode,
                        name = cleanName,
                        majorId = if (isSharedRoom) Lab.SHARED_MAJOR_ID else selectedMajor!!.id,
                        majorCode = if (isSharedRoom) Lab.SHARED_MAJOR_CODE else selectedMajor!!.code,
                        isSharedRoom = isSharedRoom,
                        capacity = cap,
                        location = location.ifBlank { SimlabStrings.pick(lang, "Gedung Sekolah", "School Building") },
                        isActive = true,
                        picName = picName.trim(),
                        picUserId = picUserId.trim(),
                        picNip = picNip.trim(),
                        picPosition = picPosition.trim()
                    )
                    onSubmit(newLab)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(SimlabStrings.pick(lang, "Simpan Ruang Lab", "Save Lab Room"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )

    if (showPickPicDialog) {
        val cleanCode = code.trim().uppercase()
        val primaryStaff = remember(activeUsers, cleanCode) {
            ReportSignatoryLinker.staffCandidatesForLab(cleanCode, activeUsers)
        }
        ReportUserPickerDialog(
            title = SimlabStrings.pick(lang, "Pilih Pengelola Lab (Staf Lab)", "Select Lab Manager (Lab Staff)"),
            primaryUsers = primaryStaff,
            strictRoleOnly = true,
            emptyPrimaryHint = SimlabStrings.pick(
                lang,
                "Belum ada akun Staf Lab aktif yang ditugaskan ke lab ini. Atur penugasan lab pada Manajemen Pengguna terlebih dahulu.",
                "No active Lab Staff user assigned to this lab yet. Assign the lab in User Management first."
            ),
            onDismiss = { showPickPicDialog = false },
            onSelect = { user ->
                picUserId = user.id
                if (user.name.isNotBlank()) picName = user.name
                if (user.nipNim.isNotBlank()) picNip = user.nipNim
                if (user.position.isNotBlank()) picPosition = user.position
                showPickPicDialog = false
            }
        )
    }
}

@Composable
fun EditLabDialog(
    lab: Lab,
    majors: List<SchoolMajor>,
    users: List<UserProfile> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        capacity: Int,
        location: String,
        picName: String,
        isActive: Boolean,
        majorId: String,
        majorCode: String,
        isSharedRoom: Boolean,
        picUserId: String,
        picNip: String,
        picPosition: String
    ) -> Unit
) {
    val lang = LocalAppLanguage.current
    var name by remember { mutableStateOf(lab.name) }
    var capacityStr by remember { mutableStateOf(lab.capacity.toString()) }
    var location by remember { mutableStateOf(lab.location) }
    var picUserId by remember { mutableStateOf(lab.picUserId) }
    var picName by remember { mutableStateOf(lab.picName) }
    var picNip by remember { mutableStateOf(lab.picNip) }
    var picPosition by remember { mutableStateOf(lab.picPosition) }
    var showPickPicDialog by remember { mutableStateOf(false) }
    var isActive by remember { mutableStateOf(lab.isActive) }
    var isSharedRoom by remember { mutableStateOf(lab.isSharedRoom || lab.majorId == Lab.SHARED_MAJOR_ID) }
    var selectedMajorId by remember(lab, majors) {
        mutableStateOf(
            lab.majorId.takeIf { it.isNotBlank() && it != Lab.SHARED_MAJOR_ID }
                ?: majors.firstOrNull { it.code.equals(lab.majorCode, ignoreCase = true) }?.id
                ?: majors.firstOrNull()?.id.orEmpty()
        )
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedMajor = majors.firstOrNull { it.id == selectedMajorId }
    val activeUsers = remember(users) { ReportSignatoryLinker.activeApprovedUsers(users) }

    LaunchedEffect(lab.code, activeUsers) {
        if (activeUsers.isNotEmpty() && picUserId.isBlank()) {
            val staff = ReportSignatoryLinker.staffCandidatesForLab(lab.code, activeUsers).firstOrNull()
            if (staff != null) {
                picUserId = staff.id
                if (picName.isBlank() && staff.name.isNotBlank()) picName = staff.name
                if (picNip.isBlank() && staff.nipNim.isNotBlank()) picNip = staff.nipNim
                if (picPosition.isBlank() && staff.position.isNotBlank()) picPosition = staff.position
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(SimlabStrings.pick(lang, "Edit Ruang Lab ${lab.code}", "Edit Lab Room ${lab.code}"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text(SimlabStrings.pick(lang, "Nama Ruang Lab", "Lab Room Name")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(SimlabStrings.pick(lang, "Ruang Bersama (Lintas Jurusan)", "Shared Room (Cross-Major)"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isSharedRoom) {
                                SimlabStrings.pick(lang, "UMUM (Dapat diakses semua jurusan)", "PUBLIC (Accessible by all majors)")
                            } else {
                                SimlabStrings.pick(lang, "Khusus 1 Jurusan", "Dedicated to 1 Major")
                            },
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isSharedRoom,
                        onCheckedChange = { isSharedRoom = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = TealLight)
                    )
                }

                if (!isSharedRoom && majors.isNotEmpty()) {
                    Text(SimlabStrings.pick(lang, "Jurusan Pemilik Ruang:", "Owning Major:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                onClick = { selectedMajorId = major.id }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = capacityStr,
                    onValueChange = { capacityStr = it },
                    label = { Text(SimlabStrings.pick(lang, "Kapasitas Siswa (Kursi)", "Student Capacity (Seats)")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text(SimlabStrings.pick(lang, "Lokasi Gedung / Lantai", "Building / Floor Location")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (activeUsers.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { showPickPicDialog = true },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.PersonSearch, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                SimlabStrings.pick(lang, "Pilih Pengelola Lab", "Pick Lab Manager"),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (picUserId.isNotBlank()) {
                            TextButton(
                                onClick = { picUserId = "" },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(SimlabStrings.pick(lang, "Lepas", "Unlink"), fontSize = 11.sp)
                            }
                        }
                    }
                    if (picUserId.isNotBlank()) {
                        val linkedUser = activeUsers.firstOrNull { it.id == picUserId }
                        Text(
                            text = SimlabStrings.pick(
                                lang,
                                "Akun tertaut: ${linkedUser?.name?.ifBlank { picUserId } ?: picUserId}",
                                "Linked account: ${linkedUser?.name?.ifBlank { picUserId } ?: picUserId}"
                            ),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                OutlinedTextField(
                    value = picName,
                    onValueChange = { picName = it },
                    label = { Text(SimlabStrings.pick(lang, "Nama Pengelola Lab (PIC)", "Lab Manager Name (PIC)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = picNip,
                    onValueChange = { picNip = it.take(50) },
                    label = { Text(SimlabStrings.pick(lang, "NIP / NBM Pengelola", "Manager NIP / NBM")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = picPosition,
                    onValueChange = { picPosition = it.take(80) },
                    label = { Text(SimlabStrings.pick(lang, "Jabatan Tertulis (opsional)", "Written Position (optional)")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(SimlabStrings.pick(lang, "Status Operasional Ruang Lab:", "Lab Room Operational Status:"), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Switch(
                        checked = isActive,
                        onCheckedChange = { isActive = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = TealLight)
                    )
                }
                if (errorMsg != null) {
                    Text(errorMsg!!, fontSize = 11.sp, color = Color(0xFFEF4444), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = SimlabStrings.pick(lang, "Nama ruang lab wajib diisi.", "Lab room name is required.")
                        return@Button
                    }
                    if (!isSharedRoom && selectedMajor == null) {
                        errorMsg = SimlabStrings.pick(
                            lang,
                            "Pilih jurusan pemilik ruang atau aktifkan Ruang Bersama.",
                            "Select an owning major or enable Shared Room."
                        )
                        return@Button
                    }
                    val cap = (capacityStr.toIntOrNull() ?: lab.capacity).coerceAtLeast(1)
                    val targetMajorId = if (isSharedRoom) Lab.SHARED_MAJOR_ID else selectedMajor!!.id
                    val targetMajorCode = if (isSharedRoom) Lab.SHARED_MAJOR_CODE else selectedMajor!!.code
                    onSubmit(
                        name,
                        cap,
                        location,
                        picName,
                        isActive,
                        targetMajorId,
                        targetMajorCode,
                        isSharedRoom,
                        picUserId,
                        picNip,
                        picPosition
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.cancel(lang))
            }
        }
    )

    if (showPickPicDialog) {
        val primaryStaff = remember(activeUsers, lab.code) {
            ReportSignatoryLinker.staffCandidatesForLab(lab.code, activeUsers)
        }
        ReportUserPickerDialog(
            title = SimlabStrings.pick(lang, "Pilih Pengelola ${lab.code} (Staf Lab)", "Select Manager for ${lab.code} (Lab Staff)"),
            primaryUsers = primaryStaff,
            strictRoleOnly = true,
            emptyPrimaryHint = SimlabStrings.pick(
                lang,
                "Belum ada Staf Lab aktif yang ditugaskan ke ${lab.code}. Tugaskan Staf Lab di Manajemen Pengguna.",
                "No active Lab Staff assigned to ${lab.code}. Assign Lab Staff in User Management."
            ),
            onDismiss = { showPickPicDialog = false },
            onSelect = { user ->
                picUserId = user.id
                if (user.name.isNotBlank()) picName = user.name
                if (user.nipNim.isNotBlank()) picNip = user.nipNim
                if (user.position.isNotBlank()) picPosition = user.position
                showPickPicDialog = false
            }
        )
    }
}
