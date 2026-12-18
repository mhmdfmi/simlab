package com.example.ui.screens.master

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.shared.PersonnelType
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.academic.SchoolAcademicRepository
import com.example.data.repository.academic.SchoolPersonnelRepository
import com.example.ui.components.master.AccessRestrictedCreatorBox
import com.example.ui.components.master.AddEditPersonnelDialog
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabEqualHeightRow
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.SimlabStatMiniCard
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.classScopeLabelFor
import com.example.ui.theme.labelFor
import kotlinx.coroutines.launch

@Composable
fun SchoolPersonnelManagementScreen(
    currentUserProfile: UserProfile?,
    personnelRepository: SchoolPersonnelRepository,
    academicRepository: SchoolAcademicRepository,
    auditRepository: AuditRepository
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val personnelList by personnelRepository.observePersonnel().collectAsStateWithLifecycle(initialValue = emptyList())
    val subjects by academicRepository.observeSubjects().collectAsStateWithLifecycle(initialValue = emptyList())
    val classes by academicRepository.observeClasses().collectAsStateWithLifecycle(initialValue = emptyList())
    val isCreator = currentUserProfile?.canManageAcademicMaster == true

    var searchQuery by remember { mutableStateOf("") }
    var typeFilter by remember { mutableStateOf("ALL") }
    var showAddDialog by remember { mutableStateOf(false) }
    var personnelToEdit by remember { mutableStateOf<SchoolPersonnel?>(null) }
    var personnelToDelete by remember { mutableStateOf<SchoolPersonnel?>(null) }

    if (!isCreator) {
        AccessRestrictedCreatorBox(
            SimlabStrings.pick(
                lang,
                "Menu Manajemen Guru & Staf hanya dapat diakses oleh Creator Web Permanen.",
                "Teachers & Staff Management is restricted to Permanent Web Creator."
            )
        )
        return
    }

    val guruCount = remember(personnelList) { personnelList.count { it.isTeacher } }
    val staffCount = remember(personnelList) { personnelList.count { it.isStaff } }

    val filteredPersonnel = remember(personnelList, searchQuery, typeFilter) {
        personnelList.filter { p ->
            val matchesType = when (typeFilter) {
                PersonnelType.GURU.code -> p.isTeacher
                PersonnelType.STAFF.code -> p.isStaff
                else -> true
            }
            val matchesQuery = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.nip.contains(searchQuery, ignoreCase = true) ||
                p.homeroomClassName.contains(searchQuery, ignoreCase = true) ||
                p.subjectNames.any { it.contains(searchQuery, ignoreCase = true) }
            matchesType && matchesQuery
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = primary,
                contentColor = onPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag("fab_add_personnel")
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = SimlabStrings.pick(lang, "Tambah Guru atau Staf", "Add Teacher or Staff")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(innerPadding).padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))
            SimlabPageHeader(
                title = SimlabStrings.pick(lang, "Manajemen Guru & Staf", "Teachers & Staff Management"),
                leadingIcon = Icons.Default.Group
            )

            Spacer(modifier = Modifier.height(12.dp))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactStats = maxWidth < 400.dp
                val spacing = if (isCompactStats) 6.dp else 10.dp
                SimlabEqualHeightRow(horizontalSpacing = spacing) {
                    SimlabStatMiniCard(
                        title = SimlabStrings.pick(lang, "TOTAL", "TOTAL"),
                        value = "${personnelList.size}",
                        subtitle = SimlabStrings.pick(lang, "Personil", "Personnel"),
                        icon = Icons.Default.Group,
                        accentColor = primary,
                        isCompact = isCompactStats,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_card_personnel_total")
                    )
                    SimlabStatMiniCard(
                        title = SimlabStrings.pick(lang, "GURU", "TEACHERS"),
                        value = "$guruCount",
                        subtitle = SimlabStrings.pick(lang, "Pengajar", "Instructors"),
                        icon = Icons.Default.School,
                        accentColor = Color(0xFF0284C7),
                        isCompact = isCompactStats,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_card_personnel_guru")
                    )
                    SimlabStatMiniCard(
                        title = SimlabStrings.pick(lang, "STAF", "STAFF"),
                        value = "$staffCount",
                        subtitle = SimlabStrings.pick(lang, "Non-Guru", "Non-Teaching"),
                        icon = Icons.Default.Badge,
                        accentColor = Color(0xFF7C3AED),
                        isCompact = isCompactStats,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_card_personnel_staff")
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = SimlabStrings.pick(lang, "Cari nama, NIP, atau mapel...", "Search name, ID, or subject...")
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ConditionFilterChip(label = SimlabStrings.all(lang), count = personnelList.size, isSelected = typeFilter == "ALL", onClick = { typeFilter = "ALL" })
                ConditionFilterChip(label = PersonnelType.GURU.labelFor(lang), count = guruCount, isSelected = typeFilter == PersonnelType.GURU.code, onClick = { typeFilter = PersonnelType.GURU.code })
                ConditionFilterChip(label = PersonnelType.STAFF.labelFor(lang), count = staffCount, isSelected = typeFilter == PersonnelType.STAFF.code, onClick = { typeFilter = PersonnelType.STAFF.code })
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (filteredPersonnel.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    SimlabEmptyState(
                        icon = Icons.Default.Group,
                        title = if (personnelList.isEmpty()) {
                            SimlabStrings.pick(lang, "Belum Ada Guru / Staf", "No Teachers / Staff Yet")
                        } else {
                            SimlabStrings.pick(lang, "Data Tidak Ditemukan", "No Data Found")
                        },
                        subtitle = if (personnelList.isEmpty()) {
                            SimlabStrings.pick(lang, "Ketuk + untuk menambah personil.", "Tap + to add personnel.")
                        } else {
                            SimlabStrings.pick(lang, "Tidak ada data yang cocok.", "No matching records found.")
                        },
                        actionLabel = if (searchQuery.isNotBlank() || typeFilter != "ALL") SimlabStrings.pick(lang, "Reset Filter", "Reset Filter") else null,
                        onActionClick = {
                            searchQuery = ""
                            typeFilter = "ALL"
                        }
                    )
                }
            } else {
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 290.dp, maxColumns = 2)
                    val isCompactCard = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        simlabAdaptiveGridRows(
                            items = filteredPersonnel,
                            columns = columns,
                            isCompact = isCompactCard,
                            keyPrefix = "personnel",
                            keySelector = { it.id.ifBlank { it.name } },
                            contentType = "personnel_card"
                        ) { person, compact ->
                            PersonnelItemCard(
                                person = person,
                                subjects = subjects,
                                classes = classes,
                                isCompact = compact,
                                onEdit = { personnelToEdit = person },
                                onDelete = { personnelToDelete = person },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        item(key = "personnel_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddEditPersonnelDialog(null, subjects, classes, personnelList, { showAddDialog = false }) { type, name, nip, sIds, hId ->
            coroutineScope.launch {
                val res = personnelRepository.addPersonnel(type, name, nip, sIds, hId)
                val msg = if (res.isSuccess) {
                    SimlabStrings.pick(lang, "${type.labelFor(lang)} ditambahkan", "${type.labelFor(lang)} added")
                } else {
                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal", "Failed")
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                if (res.isSuccess) {
                    auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "CREATE_PERSONNEL", "SCHOOL_PERSONNEL", res.getOrDefault(""), "GLOBAL", "Menambahkan ${type.displayName}: $name")
                    showAddDialog = false
                }
            }
        }
    }

    personnelToEdit?.let { editing ->
        AddEditPersonnelDialog(editing, subjects, classes, personnelList, { personnelToEdit = null }) { type, name, nip, sIds, hId ->
            coroutineScope.launch {
                val res = personnelRepository.updatePersonnel(editing.id, type, name, nip, sIds, hId)
                val msg = if (res.isSuccess) {
                    SimlabStrings.pick(lang, "Data diperbarui", "Data updated")
                } else {
                    SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal", "Failed")
                }
                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                if (res.isSuccess) {
                    auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "UPDATE_PERSONNEL", "SCHOOL_PERSONNEL", editing.id, "GLOBAL", "Memperbarui ${type.displayName}: $name")
                    personnelToEdit = null
                }
            }
        }
    }

    personnelToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Data ${deleting.personnelType.labelFor(lang)}?", "Delete ${deleting.personnelType.labelFor(lang)}?"),
            message = SimlabStrings.pick(
                lang,
                "Apakah Anda yakin ingin menghapus '${deleting.name}' dari master Guru & Staf?",
                "Are you sure you want to delete '${deleting.name}' from Teachers & Staff master?"
            ),
            confirmText = SimlabStrings.pick(lang, "Ya, Hapus", "Yes, Delete"),
            dismissText = SimlabStrings.cancel(lang),
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_personnel",
            onDismiss = { personnelToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = personnelRepository.deletePersonnel(deleting.id)
                    val msg = if (res.isSuccess) {
                        SimlabStrings.pick(lang, "Data personil dihapus", "Personnel deleted")
                    } else {
                        SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal", "Failed")
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (res.isSuccess) auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_PERSONNEL", "SCHOOL_PERSONNEL", deleting.id, "GLOBAL", "Menghapus ${deleting.name}")
                    personnelToDelete = null
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonnelItemCard(
    person: SchoolPersonnel,
    subjects: List<SchoolSubject>,
    classes: List<SchoolClass>,
    isCompact: Boolean = false,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    val resolvedSubjectNames = remember(person.subjectIds, person.subjectNames, subjects, lang) {
        if (person.subjectIds.isNotEmpty()) {
            person.subjectIds.mapNotNull { sid -> subjects.firstOrNull { it.id == sid }?.let { s -> "${s.name} (${s.classScopeLabelFor(lang)})" } }.ifEmpty { person.subjectNames }
        } else person.subjectNames
    }
    val resolvedHomeroomName = remember(person.homeroomClassId, person.homeroomClassName, classes) {
        if (person.homeroomClassId.isBlank()) "" else classes.firstOrNull { it.id == person.homeroomClassId }?.name ?: person.homeroomClassName
    }

    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier = modifier.fillMaxWidth().heightIn(min = 122.dp).clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface).border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(if (isCompact) 12.dp else 14.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(person.name, fontSize = if (isCompact) 14.sp else 15.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(48.dp).testTag("btn_edit_personnel_${person.id}")) {
                            Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Ubah Personil", "Edit Personnel"), tint = primary)
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp).testTag("btn_delete_personnel_${person.id}")) {
                            Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Personil", "Delete Personnel"), tint = Color(0xFFEF4444))
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SimlabStatusBadge(text = person.personnelType.labelFor(lang), variant = if (person.isTeacher) BadgeVariant.INFO else BadgeVariant.PURPLE)
                    if (person.nip.isNotBlank()) SimlabStatusBadge(text = SimlabStrings.pick(lang, "NIP ${person.nip}", "ID ${person.nip}"), variant = BadgeVariant.NEUTRAL)
                    if (person.isTeacher && resolvedHomeroomName.isNotBlank()) SimlabStatusBadge(text = SimlabStrings.pick(lang, "Wali: $resolvedHomeroomName", "Homeroom: $resolvedHomeroomName"), variant = BadgeVariant.SUCCESS)
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            if (person.isTeacher) {
                Text(
                    text = if (resolvedSubjectNames.isNotEmpty()) {
                        SimlabStrings.pick(
                            lang,
                            "Mapel (${resolvedSubjectNames.size}): ${resolvedSubjectNames.joinToString(", ")}",
                            "Subjects (${resolvedSubjectNames.size}): ${resolvedSubjectNames.joinToString(", ")}"
                        )
                    } else {
                        SimlabStrings.pick(lang, "Mapel: -", "Subjects: -")
                    },
                    fontSize = 11.sp, color = primary, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            } else {
                Text(PersonnelType.STAFF.labelFor(lang), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}
