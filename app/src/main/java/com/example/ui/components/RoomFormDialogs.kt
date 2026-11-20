package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.data.model.Lab
import com.example.data.model.SchoolMajor
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight

@Composable
fun AddLabDialog(
    majors: List<SchoolMajor>,
    onDismiss: () -> Unit,
    onSubmit: (Lab) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var capacityStr by remember { mutableStateOf("36") }
    var location by remember { mutableStateOf("Gedung A Lt. 2") }
    var picName by remember { mutableStateOf("Staf Lab") }
    var isSharedRoom by remember { mutableStateOf(majors.isEmpty()) }
    var selectedMajorId by remember(majors) { mutableStateOf(majors.firstOrNull()?.id.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val selectedMajor = majors.firstOrNull { it.id == selectedMajorId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Ruangan Lab Baru", fontWeight = FontWeight.Bold) },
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
                    label = { Text("Kode Lab (contoh: TKR1, RPL2, TIK)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text("Nama Laboratorium") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ruang Bersama (Lintas Jurusan)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isSharedRoom) "Dapat diakses oleh semua jurusan" else "Terbatas untuk 1 jurusan utama",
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
                    Text("Jurusan Pemilik Ruang:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (majors.isEmpty()) {
                        Text(
                            text = "Belum ada data jurusan aktif. Aktifkan Ruang Bersama atau tambahkan jurusan terlebih dahulu.",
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
                    label = { Text("Kapasitas Siswa (Kursi)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Lokasi Gedung / Lantai") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = picName,
                    onValueChange = { picName = it },
                    label = { Text("Nama Penanggung Jawab (PIC)") },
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
                        errorMsg = "Kode lab wajib diisi."
                        return@Button
                    }
                    if (cleanName.isBlank()) {
                        errorMsg = "Nama laboratorium wajib diisi."
                        return@Button
                    }
                    if (!isSharedRoom && selectedMajor == null) {
                        errorMsg = "Pilih jurusan pemilik ruang atau tandai sebagai Ruang Bersama."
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
                        location = location.ifBlank { "Gedung Sekolah" },
                        isActive = true,
                        picName = picName.ifBlank { "Pengelola" }
                    )
                    onSubmit(newLab)
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Lab")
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
fun EditLabDialog(
    lab: Lab,
    majors: List<SchoolMajor>,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        capacity: Int,
        location: String,
        picName: String,
        isActive: Boolean,
        majorId: String,
        majorCode: String,
        isSharedRoom: Boolean
    ) -> Unit
) {
    var name by remember { mutableStateOf(lab.name) }
    var capacityStr by remember { mutableStateOf(lab.capacity.toString()) }
    var location by remember { mutableStateOf(lab.location) }
    var picName by remember { mutableStateOf(lab.picName) }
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Fasilitas ${lab.code}", fontWeight = FontWeight.Bold) },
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
                    label = { Text("Nama Laboratorium") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ruang Bersama (Lintas Jurusan)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (isSharedRoom) "UMUM (Dapat diakses semua jurusan)" else "Khusus 1 Jurusan",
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
                    Text("Jurusan Pemilik Ruang:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    label = { Text("Kapasitas Siswa (Kursi)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Lokasi Gedung / Lantai") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = picName,
                    onValueChange = { picName = it },
                    label = { Text("Nama Penanggung Jawab (PIC)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Status Operasional Lab:", fontSize = 12.sp, fontWeight = FontWeight.Medium)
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
                        errorMsg = "Nama laboratorium wajib diisi."
                        return@Button
                    }
                    if (!isSharedRoom && selectedMajor == null) {
                        errorMsg = "Pilih jurusan pemilik ruang atau aktifkan Ruang Bersama."
                        return@Button
                    }
                    val cap = (capacityStr.toIntOrNull() ?: lab.capacity).coerceAtLeast(1)
                    val targetMajorId = if (isSharedRoom) Lab.SHARED_MAJOR_ID else selectedMajor!!.id
                    val targetMajorCode = if (isSharedRoom) Lab.SHARED_MAJOR_CODE else selectedMajor!!.code
                    onSubmit(name, cap, location, picName, isActive, targetMajorId, targetMajorCode, isSharedRoom)
                },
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
