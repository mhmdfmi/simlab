package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabMiniStatItem
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.components.SimlabUniformStatGrid
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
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
    val lang = LocalAppLanguage.current
    val coroutineScope = rememberCoroutineScope()
    var showAddDialog by remember { mutableStateOf(false) }
    var labToEdit by remember { mutableStateOf<Lab?>(null) }
    var labToDelete by remember { mutableStateOf<Lab?>(null) }
    var selectedMajorFilter by remember { mutableStateOf("ALL") }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val allLabs by labRepository.observeAllLabs().collectAsState(initial = labs)
    val isCreator = currentUserProfile?.canManageRooms == true

    val filteredLabs = remember(allLabs, selectedMajorFilter) {
        when (selectedMajorFilter) {
            "ALL" -> allLabs
            Lab.SHARED_MAJOR_ID -> allLabs.filter { it.isSharedRoom || it.majorId == Lab.SHARED_MAJOR_ID }
            else -> allLabs.filter { it.majorId == selectedMajorFilter && !it.isSharedRoom }
        }
    }

    val totalCapacity = remember(filteredLabs) { filteredLabs.sumOf { it.capacity } }
    val activeCount = remember(filteredLabs) { filteredLabs.count { it.isActive } }
    val sharedLabCount = remember(allLabs) {
        allLabs.count { it.isSharedRoom || it.majorId == Lab.SHARED_MAJOR_ID }
    }
    val majorLabCounts = remember(allLabs) {
        allLabs.filter { !it.isSharedRoom }.groupingBy { it.majorId }.eachCount()
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            if (isCreator) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = primary,
                    contentColor = onPrimary,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.testTag("fab_add_room")
                ) {
                    Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Tambah Ruang Lab", "Add Lab Room"))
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

            SimlabPageHeader(
                title = SimlabStrings.pick(lang, "Kelola Ruang Lab", "Manage Lab Rooms"),
                leadingIcon = Icons.Default.MeetingRoom
            )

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
                        text = SimlabStrings.pick(
                            lang,
                            "Menu ini khusus Creator Web Permanen.",
                            "This menu is restricted to Permanent Web Creator."
                        ),
                        color = Color(0xFFEF4444),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 280.dp, maxColumns = 2)
                    val isCompact = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item(key = "rooms_stats") {
                            val stats = remember(filteredLabs.size, activeCount, totalCapacity, primary, lang) {
                                listOf(
                                    SimlabMiniStatItem(
                                        title = SimlabStrings.pick(lang, "RUANG LAB", "LAB ROOMS"),
                                        value = "${filteredLabs.size}",
                                        subtitle = SimlabStrings.pick(lang, "$activeCount Aktif", "$activeCount Active"),
                                        icon = Icons.Default.MeetingRoom,
                                        accentColor = primary
                                    ),
                                    SimlabMiniStatItem(
                                        title = SimlabStrings.pick(lang, "KAPASITAS", "CAPACITY"),
                                        value = "$totalCapacity",
                                        subtitle = SimlabStrings.pick(lang, "Kursi", "Seats"),
                                        icon = Icons.Default.People,
                                        accentColor = Color(0xFF0284C7)
                                    )
                                )
                            }
                            SimlabUniformStatGrid(stats = stats)
                        }

                        item(key = "rooms_filters") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ConditionFilterChip(
                                    label = SimlabStrings.all(lang),
                                    count = allLabs.size,
                                    isSelected = selectedMajorFilter == "ALL",
                                    onClick = { selectedMajorFilter = "ALL" }
                                )
                                ConditionFilterChip(
                                    label = SimlabStrings.pick(lang, "Ruang Bersama", "Shared Rooms"),
                                    count = sharedLabCount,
                                    isSelected = selectedMajorFilter == Lab.SHARED_MAJOR_ID,
                                    onClick = { selectedMajorFilter = Lab.SHARED_MAJOR_ID }
                                )
                                majors.forEach { major ->
                                    ConditionFilterChip(
                                        label = major.code,
                                        count = majorLabCounts[major.id] ?: 0,
                                        isSelected = selectedMajorFilter == major.id,
                                        onClick = { selectedMajorFilter = major.id }
                                    )
                                }
                            }
                        }

                        if (filteredLabs.isEmpty()) {
                            item(key = "rooms_empty") {
                                SimlabEmptyState(
                                    icon = Icons.Default.MeetingRoom,
                                    title = SimlabStrings.pick(lang, "Belum Ada Ruang Lab", "No Lab Rooms Yet"),
                                    subtitle = SimlabStrings.pick(
                                        lang,
                                        "Tidak ada ruang lab pada filter ini.",
                                        "No lab rooms match this filter."
                                    ),
                                    actionLabel = if (selectedMajorFilter != "ALL") {
                                        SimlabStrings.pick(lang, "Tampilkan Semua", "Show All")
                                    } else null,
                                    onActionClick = { selectedMajorFilter = "ALL" }
                                )
                            }
                        } else {
                            simlabAdaptiveGridRows(
                                items = filteredLabs,
                                columns = columns,
                                isCompact = isCompact,
                                keyPrefix = "rooms",
                                keySelector = { it.code },
                                contentType = "lab_room_card"
                            ) { lab, cardCompact ->
                                LabRoomCard(
                                    lab = lab,
                                    canEdit = isCreator,
                                    isCompact = cardCompact,
                                    onEdit = { labToEdit = lab },
                                    onDelete = { labToDelete = lab }
                                )
                            }
                        }

                        item(key = "rooms_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                    }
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
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Ruang lab ${newLab.name} berhasil ditambahkan!", "Lab room ${newLab.name} added!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        showAddDialog = false
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Gagal menambahkan: ${res.exceptionOrNull()?.message}",
                                "Failed to add: ${SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)}"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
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
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(lang, "Data ${currentLab.code} berhasil diperbarui!", "${currentLab.code} updated!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        labToEdit = null
                    } else {
                        Toast.makeText(
                            context,
                            SimlabStrings.pick(
                                lang,
                                "Gagal memperbarui: ${res.exceptionOrNull()?.message}",
                                "Failed to update: ${SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)}"
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    labToDelete?.let { currentLab ->
        AlertDialog(
            onDismissRequest = { labToDelete = null },
            title = {
                Text(
                    SimlabStrings.pick(lang, "Hapus Ruang Lab?", "Delete Lab Room?"),
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    SimlabStrings.pick(
                        lang,
                        "Apakah Anda yakin ingin menghapus data ruang lab ${currentLab.name} (${currentLab.code})? Tindakan ini tidak dapat dibatalkan.",
                        "Are you sure you want to delete lab room ${currentLab.name} (${currentLab.code})? This action cannot be undone."
                    )
                )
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
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(lang, "Ruang lab ${currentLab.code} berhasil dihapus", "Lab room ${currentLab.code} deleted"),
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    SimlabStrings.pick(
                                        lang,
                                        "Gagal menghapus: ${res.exceptionOrNull()?.message}",
                                        "Failed to delete: ${SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang)}"
                                    ),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                            labToDelete = null
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text(SimlabStrings.pick(lang, "Hapus Ruang Lab", "Delete Lab Room"))
                }
            },
            dismissButton = {
                TextButton(onClick = { labToDelete = null }) { Text(SimlabStrings.cancel(lang)) }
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
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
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
                        .background(primary.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = lab.code,
                        color = primary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (canEdit) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = SimlabStrings.pick(lang, "Ubah Ruang Lab", "Edit Lab Room"),
                                tint = primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp)) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = SimlabStrings.pick(lang, "Hapus Ruang Lab", "Delete Lab Room"),
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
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
                    text = if (lab.isActive) SimlabStrings.pick(lang, "Aktif", "Active") else SimlabStrings.pick(lang, "Nonaktif", "Inactive"),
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
                    text = SimlabStrings.pick(lang, "${lab.location} • ${lab.capacity} Kursi", "${lab.location} • ${lab.capacity} Seats"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Person, contentDescription = null, tint = primary, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = SimlabStrings.pick(lang, "PIC: ${lab.picName.ifBlank { "-" }}", "PIC: ${lab.picName.ifBlank { "-" }}"),
                    color = primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
