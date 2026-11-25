package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SchoolSubject
import com.example.data.model.SchoolSubjectCode
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.SchoolAcademicRepository
import com.example.data.repository.SchoolPersonnelRepository
import com.example.ui.components.AccessRestrictedCreatorBox
import com.example.ui.components.AddEditSubjectCodeDialog
import com.example.ui.components.AddEditSubjectDialog
import com.example.ui.components.SimlabAdaptiveCardGrid
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatChip
import com.example.ui.components.SubjectCodeItemCard
import com.example.ui.components.SubjectItemCard
import com.example.ui.theme.TealDark
import kotlinx.coroutines.launch

@Composable
fun SchoolSubjectsManagementScreen(
    currentUserProfile: UserProfile?,
    academicRepository: SchoolAcademicRepository,
    personnelRepository: SchoolPersonnelRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val subjects by academicRepository.observeSubjects().collectAsState(initial = emptyList())
    val subjectCodes by academicRepository.observeSubjectCodes().collectAsState(initial = emptyList())
    val schoolClasses by academicRepository.observeClasses().collectAsState(initial = emptyList())
    val schoolMajors by academicRepository.observeMajors().collectAsState(initial = emptyList())
    val personnelList by personnelRepository.observePersonnel().collectAsState(initial = emptyList())
    val isCreator = currentUserProfile?.canManageAcademicMaster == true

    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddSubjectDialog by remember { mutableStateOf(false) }
    var subjectToEdit by remember { mutableStateOf<SchoolSubject?>(null) }
    var subjectToDelete by remember { mutableStateOf<SchoolSubject?>(null) }
    var showAddCodeDialog by remember { mutableStateOf(false) }
    var codeToEdit by remember { mutableStateOf<SchoolSubjectCode?>(null) }
    var codeToDelete by remember { mutableStateOf<SchoolSubjectCode?>(null) }

    if (!isCreator) {
        AccessRestrictedCreatorBox("Menu Management Mata Pelajaran hanya dapat diakses oleh Creator Web Permanen.")
        return
    }

    val filteredSubjects = remember(subjects, searchQuery) {
        if (searchQuery.isBlank()) subjects
        else subjects.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.code.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true) ||
                it.classScopeLabel().contains(searchQuery, ignoreCase = true) ||
                it.targetClassNames.any { c -> c.contains(searchQuery, ignoreCase = true) }
        }
    }

    val filteredCodes = remember(subjectCodes, searchQuery) {
        if (searchQuery.isBlank()) subjectCodes
        else subjectCodes.filter {
            it.code.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    val usedSubjectCount = remember(subjects, personnelList) {
        val usedIds = personnelList.flatMap { it.subjectIds }.toSet()
        subjects.count { it.id in usedIds }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (activeTab == 0) showAddSubjectDialog = true else showAddCodeDialog = true },
                containerColor = TealDark,
                contentColor = Color.White,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag(if (activeTab == 0) "fab_add_subject" else "fab_add_subject_code")
            ) {
                Icon(Icons.Default.Add, contentDescription = if (activeTab == 0) "Tambah Mata Pelajaran" else "Tambah Kode Mapel")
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
                Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = TealDark, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text("Management Mata Pelajaran", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text("Kode mapel sebagai pengelompokan jamak, nama mapel unik, & relasi kelas", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SimlabStatChip(title = "MAPEL", value = "${subjects.size}", subtitle = "Aktif", icon = Icons.AutoMirrored.Filled.MenuBook, iconTint = TealDark, iconBgColor = Color(0x200F766E), modifier = Modifier.weight(1f))
                SimlabStatChip(title = "KODE", value = "${subjectCodes.size}", subtitle = "Master", icon = Icons.AutoMirrored.Filled.Label, iconTint = Color(0xFF7C3AED), iconBgColor = Color(0x207C3AED), modifier = Modifier.weight(1f))
                SimlabStatChip(title = "DIAMPU", value = "$usedSubjectCount", subtitle = "Guru", icon = Icons.Default.Lock, iconTint = Color(0xFF0284C7), iconBgColor = Color(0x200284C7), modifier = Modifier.weight(1f))
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Daftar Mapel (${subjects.size})" to "tab_subjects", "Kode Mapel (${subjectCodes.size})" to "tab_subject_codes")
                    .forEachIndexed { idx, (label, tag) ->
                        val selected = activeTab == idx
                        Box(
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .background(if (selected) TealDark else Color.Transparent)
                                .clickable { activeTab = idx }
                                .padding(vertical = 10.dp)
                                .testTag(tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
            }

            Spacer(modifier = Modifier.height(10.dp))
            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = if (activeTab == 0) "Cari kode, nama mapel, atau kelas target..." else "Cari kode atau deskripsi kode mapel..."
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (activeTab == 0) {
                if (filteredSubjects.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(48.dp))
                            Text(
                                text = if (subjects.isEmpty()) "Belum ada mata pelajaran. Buat Kode Mapel dulu lalu tekan +." else "Tidak ada mata pelajaran yang cocok.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (subjectCodes.isEmpty()) {
                                OutlinedButton(onClick = { activeTab = 1; showAddCodeDialog = true }, shape = RoundedCornerShape(10.dp)) {
                                    Text("Tambah Kode Mapel Dulu", color = TealDark, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else {
                    SimlabAdaptiveCardGrid(
                        items = filteredSubjects,
                        key = { it.id.ifBlank { "${it.code}_${it.normalizedScopeKey()}" } },
                        modifier = Modifier.weight(1f),
                        minCardWidth = 300.dp,
                        bottomPadding = 84.dp
                    ) { subject, isCompact ->
                        val teachersForSubject = remember(personnelList, subject.id) {
                            personnelList.filter { it.isTeacher && subject.id in it.subjectIds }
                        }
                        SubjectItemCard(
                            subject = subject,
                            teachers = teachersForSubject,
                            onEdit = { subjectToEdit = subject },
                            onDelete = { subjectToDelete = subject },
                            isCompact = isCompact,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            } else {
                if (filteredCodes.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.AutoMirrored.Filled.Label, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = if (subjectCodes.isEmpty()) "Belum ada Kode Mapel. Tekan + untuk menambah." else "Tidak ada kode mata pelajaran yang cocok.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    SimlabAdaptiveCardGrid(
                        items = filteredCodes,
                        key = { it.id.ifBlank { it.code } },
                        modifier = Modifier.weight(1f),
                        minCardWidth = 280.dp,
                        bottomPadding = 84.dp
                    ) { codeItem, isCompact ->
                        val linkedCount = subjects.count { it.subjectCodeId == codeItem.id || (it.subjectCodeId.isBlank() && it.code.equals(codeItem.code, ignoreCase = true)) }
                        SubjectCodeItemCard(
                            subjectCode = codeItem,
                            linkedSubjectCount = linkedCount,
                            onEdit = { codeToEdit = codeItem },
                            onDelete = { codeToDelete = codeItem },
                            isCompact = isCompact,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    if (showAddSubjectDialog) {
        AddEditSubjectDialog(
            initialSubject = null, subjectCodes = subjectCodes, schoolClasses = schoolClasses, schoolMajors = schoolMajors,
            onGoToSubjectCodes = { showAddSubjectDialog = false; activeTab = 1; showAddCodeDialog = true },
            onDismiss = { showAddSubjectDialog = false },
            onSave = { codeId, name, desc, isGen, grades, classIds ->
                coroutineScope.launch {
                    val res = academicRepository.addSubject(codeId, name, desc, isGen, grades, classIds)
                    if (res.isSuccess) {
                        val chosen = subjectCodes.firstOrNull { it.id == codeId }?.code.orEmpty()
                        auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "CREATE_SUBJECT", "SCHOOL_SUBJECT", res.getOrDefault(""), "GLOBAL", "Menambahkan mapel: $name ($chosen)")
                        Toast.makeText(context, "Mata pelajaran '$name' berhasil ditambahkan", Toast.LENGTH_SHORT).show()
                        showAddSubjectDialog = false
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menambah mapel", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    subjectToEdit?.let { editing ->
        AddEditSubjectDialog(
            initialSubject = editing, subjectCodes = subjectCodes, schoolClasses = schoolClasses, schoolMajors = schoolMajors,
            onGoToSubjectCodes = { subjectToEdit = null; activeTab = 1; showAddCodeDialog = true },
            onDismiss = { subjectToEdit = null },
            onSave = { codeId, name, desc, isGen, grades, classIds ->
                coroutineScope.launch {
                    val res = academicRepository.updateSubject(editing.id, codeId, name, desc, isGen, grades, classIds)
                    if (res.isSuccess) {
                        val chosen = subjectCodes.firstOrNull { it.id == codeId }?.code ?: editing.code
                        auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "UPDATE_SUBJECT", "SCHOOL_SUBJECT", editing.id, "GLOBAL", "Memperbarui mapel: ${editing.name} -> $name ($chosen)")
                        Toast.makeText(context, "Mata pelajaran '$name' berhasil diperbarui", Toast.LENGTH_SHORT).show()
                        subjectToEdit = null
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal memperbarui mapel", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    subjectToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = "Hapus Mata Pelajaran?",
            message = "Apakah Anda yakin ingin menghapus '${deleting.name} (${deleting.classScopeLabel()})'? Ditolak otomatis jika masih diampu Guru.",
            confirmText = "Ya, Hapus",
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_subject",
            onDismiss = { subjectToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = academicRepository.deleteSubject(deleting.id)
                    Toast.makeText(context, if (res.isSuccess) "Mata pelajaran dihapus" else (res.exceptionOrNull()?.message ?: "Gagal menghapus mapel"), Toast.LENGTH_LONG).show()
                    if (res.isSuccess) auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_SUBJECT", "SCHOOL_SUBJECT", deleting.id, "GLOBAL", "Menghapus mapel: ${deleting.name}")
                    subjectToDelete = null
                }
            }
        )
    }

    if (showAddCodeDialog) {
        AddEditSubjectCodeDialog(
            initialCode = null,
            onDismiss = { showAddCodeDialog = false },
            onSave = { code, desc ->
                coroutineScope.launch {
                    val res = academicRepository.addSubjectCode(code, desc)
                    if (res.isSuccess) {
                        auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "CREATE_SUBJECT_CODE", "SCHOOL_SUBJECT_CODE", res.getOrDefault(""), "GLOBAL", "Menambahkan kode mapel: $code")
                        Toast.makeText(context, "Kode mata pelajaran berhasil ditambahkan", Toast.LENGTH_SHORT).show()
                        showAddCodeDialog = false
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal menambah kode mapel", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    codeToEdit?.let { editing ->
        AddEditSubjectCodeDialog(
            initialCode = editing,
            onDismiss = { codeToEdit = null },
            onSave = { code, desc ->
                coroutineScope.launch {
                    val res = academicRepository.updateSubjectCode(editing.id, code, desc)
                    if (res.isSuccess) {
                        auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "UPDATE_SUBJECT_CODE", "SCHOOL_SUBJECT_CODE", editing.id, "GLOBAL", "Memperbarui kode mapel: ${editing.code} -> $code")
                        Toast.makeText(context, "Kode mapel & data terkait diperbarui", Toast.LENGTH_SHORT).show()
                        codeToEdit = null
                    } else {
                        Toast.makeText(context, res.exceptionOrNull()?.message ?: "Gagal memperbarui kode mapel", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    codeToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = "Hapus Kode Mapel '${deleting.code}'?",
            message = "Apakah Anda yakin ingin menghapus kode '${deleting.code}'? Ditolak jika masih dipakai oleh Mata Pelajaran.",
            confirmText = "Ya, Hapus",
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_subject_code",
            onDismiss = { codeToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = academicRepository.deleteSubjectCode(deleting.id)
                    Toast.makeText(context, if (res.isSuccess) "Kode mata pelajaran dihapus" else (res.exceptionOrNull()?.message ?: "Gagal menghapus kode mapel"), Toast.LENGTH_LONG).show()
                    if (res.isSuccess) auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_SUBJECT_CODE", "SCHOOL_SUBJECT_CODE", deleting.id, "GLOBAL", "Menghapus kode mapel: ${deleting.code}")
                    codeToDelete = null
                }
            }
        )
    }
}
