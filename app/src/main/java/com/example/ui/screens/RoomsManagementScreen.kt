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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.data.repository.LabRepository
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabStatChip
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch

@Composable
fun RoomsManagementScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    labRepository: LabRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }
    var labToEdit by remember { mutableStateOf<Lab?>(null) }

    val allLabs by labRepository.observeAllLabs().collectAsState(initial = labs)
    val isCreator = currentUserProfile?.canManageRooms == true

    val totalCapacity = allLabs.sumOf { it.capacity }
    val activeCount = allLabs.count { it.isActive }

    Scaffold(
        floatingActionButton = {
            if (isCreator) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = TealDark,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_room")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Tambah Ruangan")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Kelola Ruangan Laboratorium",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Pengelolaan fasilitas lab, kapasitas, dan penanggung jawab (PRD F07)",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Stat Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SimlabStatChip(
                    title = "TOTAL RUANG LAB",
                    value = "${allLabs.size} Ruangan",
                    subtitle = "$activeCount Ruangan Aktif",
                    icon = Icons.Default.MeetingRoom,
                    iconTint = Color(0xFF0F766E),
                    iconBgColor = Color(0x2614B8A6),
                    modifier = Modifier.weight(1f)
                )
                SimlabStatChip(
                    title = "TOTAL KAPASITAS",
                    value = "$totalCapacity Kursi",
                    subtitle = "Siswa SMK Muhammadiyah 2",
                    icon = Icons.Default.People,
                    iconTint = Color(0xFF0284C7),
                    iconBgColor = Color(0x260284C7),
                    modifier = Modifier.weight(1f)
                )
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
                        text = "Akses Terbatas: Menu Kelola Ruangan hanya dapat dimodifikasi oleh Creator Web (Super Admin).",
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
                            text = "Daftar Laboratorium Resmi Sekolah (${allLabs.size})",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    items(allLabs, key = { it.code }) { lab ->
                        LabRoomCard(
                            lab = lab,
                            canEdit = isCreator,
                            onEdit = { labToEdit = lab }
                        )
                    }
                    item {
                        Spacer(modifier = Modifier.height(60.dp))
                    }
                }
            }
        }
    }

    // Add Lab Modal
    if (showAddDialog) {
        AddLabDialog(
            onDismiss = { showAddDialog = false },
            onSubmit = { newLab ->
                coroutineScope.launch {
                    val res = labRepository.addLab(newLab)
                    if (res.isSuccess) {
                        Toast.makeText(context, "Ruangan ${newLab.name} berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
                        showAddDialog = false
                    } else {
                        Toast.makeText(context, "Gagal menambahkan: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    // Edit Lab Modal
    labToEdit?.let { currentLab ->
        EditLabDialog(
            lab = currentLab,
            onDismiss = { labToEdit = null },
            onSubmit = { updatedName, capacity, location, picName, isActive ->
                coroutineScope.launch {
                    val res = labRepository.updateLab(
                        code = currentLab.code,
                        name = updatedName,
                        capacity = capacity,
                        location = location,
                        picName = picName,
                        isActive = isActive
                    )
                    if (res.isSuccess) {
                        Toast.makeText(context, "Data ${currentLab.code} berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                        labToEdit = null
                    } else {
                        Toast.makeText(context, "Gagal update: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }
}

@Composable
fun LabRoomCard(
    lab: Lab,
    canEdit: Boolean,
    onEdit: () -> Unit
) {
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
                Box(
                    modifier = Modifier
                        .background(Color(0x200F766E), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = lab.code,
                        color = TealLight,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    SimlabStatusBadge(
                        text = if (lab.isActive) "Aktif Digunakan" else "Nonaktif",
                        variant = if (lab.isActive) BadgeVariant.SUCCESS else BadgeVariant.NEUTRAL
                    )

                    if (canEdit) {
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Lab", tint = TealLight, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = lab.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${lab.location} • Kapasitas: ${lab.capacity} Kursi Siswa",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Person, contentDescription = null, tint = TealDark, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Penanggung Jawab: ${lab.picName}",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
fun AddLabDialog(
    onDismiss: () -> Unit,
    onSubmit: (Lab) -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var capacityStr by remember { mutableStateOf("36") }
    var location by remember { mutableStateOf("Gedung A Lt. 2") }
    var picName by remember { mutableStateOf("Staf Lab") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Ruangan Lab Baru", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Kode Lab (contoh: TKJ4, IOT)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Laboratorium") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cap = capacityStr.toIntOrNull() ?: 36
                    val newLab = Lab(
                        code = code.ifBlank { "LAB_NEW" },
                        name = name.ifBlank { "Laboratorium Baru" },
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
    onDismiss: () -> Unit,
    onSubmit: (String, Int, String, String, Boolean) -> Unit
) {
    var name by remember { mutableStateOf(lab.name) }
    var capacityStr by remember { mutableStateOf(lab.capacity.toString()) }
    var location by remember { mutableStateOf(lab.location) }
    var picName by remember { mutableStateOf(lab.picName) }
    var isActive by remember { mutableStateOf(lab.isActive) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Fasilitas ${lab.code}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Laboratorium") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cap = capacityStr.toIntOrNull() ?: lab.capacity
                    onSubmit(name, cap, location, picName, isActive)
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
