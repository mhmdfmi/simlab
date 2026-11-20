package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Lab
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.LabRepository
import com.example.ui.components.AddLabDialog
import com.example.ui.components.BadgeVariant
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.EditLabDialog
import com.example.ui.components.JurusanBadge
import com.example.ui.components.SimlabAdaptiveCardGrid
import com.example.ui.components.SimlabStatMiniCard
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import kotlinx.coroutines.launch

@Composable
fun RoomsManagementScreen(
    currentUserProfile: UserProfile?,
    labs: List<Lab>,
    labRepository: LabRepository,
    auditRepository: AuditRepository,
    majors: List<SchoolMajor> = emptyList()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }
    var labToEdit by remember { mutableStateOf<Lab?>(null) }
    var labToDelete by remember { mutableStateOf<Lab?>(null) }
    var selectedMajorFilter by remember { mutableStateOf("ALL") }

    val allLabs by labRepository.observeAllLabs().collectAsState(initial = labs)
    val isCreator = currentUserProfile?.canManageRooms == true

    val filteredLabs = remember(allLabs, selectedMajorFilter) {
        when (selectedMajorFilter) {
            "ALL" -> allLabs
            Lab.SHARED_MAJOR_ID -> allLabs.filter { it.isSharedRoom || it.majorId == Lab.SHARED_MAJOR_ID }
            else -> allLabs.filter { it.majorId == selectedMajorFilter && !it.isSharedRoom }
        }
    }

    val totalCapacity = filteredLabs.sumOf { it.capacity }
    val activeCount = filteredLabs.count { it.isActive }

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
                        text = "Pengelompokan lab per jurusan & ruang bersama sekolah",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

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
                        text = "Akses Terbatas: Menu Kelola Ruangan hanya dapat dimodifikasi oleh Creator Web Permanen.",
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
                        val stats = listOf(
                            Triple("TOTAL RUANG LAB", "${filteredLabs.size} Ruang", "$activeCount Aktif"),
                            Triple("TOTAL KAPASITAS", "$totalCapacity Kursi", "Praktikum Siswa")
                        )
                        SimlabAdaptiveCardGrid(items = stats, minCardWidth = 150.dp, maxColumns = 2) { (title, value, sub), isCompact ->
                            SimlabStatMiniCard(
                                title = title,
                                value = value,
                                subtitle = sub,
                                icon = if (title.contains("RUANG")) Icons.Default.MeetingRoom else Icons.Default.People,
                                accentColor = if (title.contains("RUANG")) TealDark else Color(0xFF0284C7),
                                isCompact = isCompact
                            )
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ConditionFilterChip(
                                label = "Semua (${allLabs.size})",
                                isSelected = selectedMajorFilter == "ALL",
                                onClick = { selectedMajorFilter = "ALL" }
                            )
                            ConditionFilterChip(
                                label = "Ruang Bersama (${allLabs.count { it.isSharedRoom || it.majorId == Lab.SHARED_MAJOR_ID }})",
                                isSelected = selectedMajorFilter == Lab.SHARED_MAJOR_ID,
                                onClick = { selectedMajorFilter = Lab.SHARED_MAJOR_ID }
                            )
                            majors.forEach { major ->
                                val count = allLabs.count { it.majorId == major.id && !it.isSharedRoom }
                                ConditionFilterChip(
                                    label = "${major.code} ($count)",
                                    isSelected = selectedMajorFilter == major.id,
                                    onClick = { selectedMajorFilter = major.id }
                                )
                            }
                        }
                    }

                    item {
                        SimlabAdaptiveCardGrid(
                            items = filteredLabs,
                            minCardWidth = 280.dp,
                            maxColumns = 2,
                            keySelector = { it.code }
                        ) { lab, isCompact ->
                            LabRoomCard(
                                lab = lab,
                                canEdit = isCreator,
                                isCompact = isCompact,
                                onEdit = { labToEdit = lab },
                                onDelete = { labToDelete = lab }
                            )
                        }
                    }

                    item { Spacer(modifier = Modifier.height(84.dp)) }
                }
            }
        }
    }

    if (showAddDialog) {
        AddLabDialog(
            majors = majors,
            onDismiss = { showAddDialog = false },
            onSubmit = { newLab ->
                coroutineScope.launch {
                    val res = labRepository.addLab(newLab)
                    if (res.isSuccess) {
                        val normalizedCode = newLab.code.trim().uppercase()
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "CREATE_LAB",
                            entityType = "LAB",
                            entityId = normalizedCode,
                            labId = normalizedCode,
                            majorId = newLab.majorId,
                            majorCode = newLab.majorCode,
                            details = "Menambahkan ruang lab '${newLab.name}' ($normalizedCode, ${newLab.effectiveMajorCode()})"
                        )
                        Toast.makeText(context, "Ruangan ${newLab.name} berhasil ditambahkan!", Toast.LENGTH_SHORT).show()
                        showAddDialog = false
                    } else {
                        Toast.makeText(context, "Gagal menambahkan: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    labToEdit?.let { currentLab ->
        EditLabDialog(
            lab = currentLab,
            majors = majors,
            onDismiss = { labToEdit = null },
            onSubmit = { updatedName, capacity, location, picName, isActive, majorId, majorCode, isSharedRoom ->
                coroutineScope.launch {
                    val res = labRepository.updateLab(
                        code = currentLab.code,
                        name = updatedName,
                        capacity = capacity,
                        location = location,
                        picName = picName,
                        isActive = isActive,
                        majorId = majorId,
                        majorCode = majorCode,
                        isSharedRoom = isSharedRoom
                    )
                    if (res.isSuccess) {
                        auditRepository.logActivity(
                            actorId = currentUserProfile?.id ?: "",
                            actorName = currentUserProfile?.name ?: "Creator Web",
                            actorRole = currentUserProfile?.role ?: "creator_web",
                            action = "UPDATE_LAB",
                            entityType = "LAB",
                            entityId = currentLab.code,
                            labId = currentLab.code,
                            majorId = majorId,
                            majorCode = majorCode,
                            details = "Memperbarui ruang lab '$updatedName' (${currentLab.code}, $majorCode)"
                        )
                        Toast.makeText(context, "Data ${currentLab.code} berhasil diperbarui!", Toast.LENGTH_SHORT).show()
                        labToEdit = null
                    } else {
                        Toast.makeText(context, "Gagal update: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    labToDelete?.let { currentLab ->
        AlertDialog(
            onDismissRequest = { labToDelete = null },
            title = { Text("Hapus Ruang Laboratorium?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Apakah Anda yakin ingin menghapus data ruangan ${currentLab.name} (${currentLab.code})? Tindakan ini tidak dapat dibatalkan.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        coroutineScope.launch {
                            val res = labRepository.deleteLab(currentLab.code)
                            if (res.isSuccess) {
                                auditRepository.logActivity(
                                    actorId = currentUserProfile?.id ?: "",
                                    actorName = currentUserProfile?.name ?: "Creator Web",
                                    actorRole = currentUserProfile?.role ?: "creator_web",
                                    action = "DELETE_LAB",
                                    entityType = "LAB",
                                    entityId = currentLab.code,
                                    labId = currentLab.code,
                                    majorId = currentLab.majorId,
                                    majorCode = currentLab.majorCode,
                                    details = "Menghapus ruang lab '${currentLab.name}' (${currentLab.code})"
                                )
                                Toast.makeText(context, "Ruang lab ${currentLab.code} berhasil dihapus", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Gagal menghapus: ${res.exceptionOrNull()?.message}", Toast.LENGTH_LONG).show()
                            }
                            labToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Hapus Ruangan")
                }
            },
            dismissButton = {
                TextButton(onClick = { labToDelete = null }) { Text("Batal") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LabRoomCard(
    lab: Lab,
    canEdit: Boolean,
    isCompact: Boolean = false,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(if (isCompact) 12.dp else 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

                if (canEdit) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Lab", tint = TealLight, modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus Lab", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            Text(
                text = lab.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = if (isCompact) 14.sp else 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                JurusanBadge(majorCode = lab.effectiveMajorCode(), isSharedRoom = lab.isSharedRoom)
                SimlabStatusBadge(
                    text = if (lab.isActive) "Aktif" else "Nonaktif",
                    variant = if (lab.isActive) BadgeVariant.SUCCESS else BadgeVariant.NEUTRAL
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "${lab.location} • ${lab.capacity} Kursi",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Person, contentDescription = null, tint = TealDark, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "PIC: ${lab.picName.ifBlank { "-" }}",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
