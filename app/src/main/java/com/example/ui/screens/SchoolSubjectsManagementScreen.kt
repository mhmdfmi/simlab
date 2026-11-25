package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.data.model.SchoolPersonnel
import com.example.data.model.SchoolSubject
import com.example.data.model.SchoolSubjectCode
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.SchoolAcademicRepository
import com.example.data.repository.SchoolPersonnelRepository
import com.example.ui.components.AccessRestrictedCreatorBox
import com.example.ui.components.AddEditSubjectCodeDialog
import com.example.ui.components.AddEditSubjectDialog
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatMiniCard
import com.example.ui.components.SubjectCodeItemCard
import com.example.ui.components.SubjectItemCard
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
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

    val teachersBySubjectId = remember(personnelList) {
        buildMap<String, MutableList<SchoolPersonnel>> {
            personnelList.forEach { person ->
                if (person.isTeacher) {
                    person.subjectIds.forEach { sid ->
                        getOrPut(sid) { mutableListOf() }.add(person)
                    }
                }
            }
        }
    }

    val linkedCountByCodeId = remember(subjects) {
        subjects.filter { it.subjectCodeId.isNotBlank() }.groupingBy { it.subjectCodeId }.eachCount()
    }
    val linkedCountByRawCode = remember(subjects) {
        subjects.filter { it.subjectCodeId.isBlank() && it.code.isNotBlank() }
            .groupingBy { it.code.uppercase() }
            .eachCount()
    }

    val usedSubjectCount = remember(subjects, teachersBySubjectId) {
        subjects.count { it.id in teachersBySubjectId }
    }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { if (activeTab == 0) showAddSubjectDialog = true else showAddCodeDialog = true },
                containerColor = primary,
                contentColor = onPrimary,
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
            SimlabPageHeader(
                title = "Management Mata Pelajaran",
                leadingIcon = Icons.AutoMirrored.Filled.MenuBook
            )

            Spacer(modifier = Modifier.height(12.dp))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactStats = maxWidth < 400.dp
                val spacing = if (isCompactStats) 6.dp else 10.dp
                SimlabEqualHeightRow(horizontalSpacing = spacing) {
                    SimlabStatMiniCard(
                        title = "MAPEL",
                        value = "${subjects.size}",
                        subtitle = "Aktif",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        accentColor = primary,
                        isCompact = isCompactStats,
                        modifier = Modifier.weight(1f)
                    )
                    SimlabStatMiniCard(
                        title = "KODE",
                        value = "${subjectCodes.size}",
                        subtitle = "Master",
                        icon = Icons.AutoMirrored.Filled.Label,
                        accentColor = Color(0xFF7C3AED),
                        isCompact = isCompactStats,
                        modifier = Modifier.weight(1f)
                    )
                    SimlabStatMiniCard(
                        title = "DIAMPU",
                        value = "$usedSubjectCount",
                        subtitle = "Guru",
                        icon = Icons.Default.Lock,
                        accentColor = Color(0xFF0284C7),
                        isCompact = isCompactStats,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Daftar Mapel (${subjects.size})" to "tab_subjects", "Kode Mapel (${subjectCodes.size})" to "tab_subject_codes")
                    .forEachIndexed { idx, (label, tag) ->
                        val selected = activeTab == idx
                        val tabBg by animateColorAsState(
                            targetValue = if (selected) primary else Color.Transparent,
                            animationSpec = tween(durationMillis = 180),
                            label = "subject_tab_bg"
                        )
                        val tabFg by animateColorAsState(
                            targetValue = if (selected) onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(durationMillis = 180),
                            label = "subject_tab_fg"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tabBg)
                                .clickable { activeTab = idx }
                                .padding(vertical = 9.dp)
                                .testTag(tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tabFg)
                        }
                    }
            }

            Spacer(modifier = Modifier.height(10.dp))
            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = if (activeTab == 0) "Cari kode atau nama mapel..." else "Cari kode mapel..."
            )
            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(
                targetState = activeTab,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    val forward = targetState >= initialState
                    (slideInHorizontally(tween(220)) { width -> if (forward) width / 8 else -width / 8 } + fadeIn(tween(200)))
                        .togetherWith(
                            slideOutHorizontally(tween(180)) { width -> if (forward) -width / 10 else width / 10 } + fadeOut(tween(150))
                        )
                },
                label = "subjects_tab_content"
            ) { tabIndex ->
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val minW = if (tabIndex == 0) 300.dp else 280.dp
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = minW, maxColumns = 2)
                    val isCompactCard = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

                    if (tabIndex == 0) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (filteredSubjects.isEmpty()) {
                                item(key = "subjects_empty") {
                                    SimlabEmptyState(
                                        icon = Icons.AutoMirrored.Filled.MenuBook,
                                        title = if (subjects.isEmpty()) "Belum Ada Mata Pelajaran" else "Mapel Tidak Ditemukan",
                                        subtitle = if (subjects.isEmpty()) {
                                            "Ketuk + untuk menambah mata pelajaran."
                                        } else {
                                            "Tidak ada mata pelajaran yang cocok."
                                        },
                                        actionLabel = if (subjectCodes.isEmpty()) {
                                            "Tambah Kode Mapel Dulu"
                                        } else if (searchQuery.isNotBlank()) {
                                            "Reset Pencarian"
                                        } else {
                                            null
                                        },
                                        onActionClick = {
                                            if (subjectCodes.isEmpty()) {
                                                activeTab = 1
                                                showAddCodeDialog = true
                                            } else {
                                                searchQuery = ""
                                            }
                                        }
                                    )
                                }
                            } else {
                                simlabAdaptiveGridRows(
                                    items = filteredSubjects,
                                    columns = columns,
                                    isCompact = isCompactCard,
                                    keyPrefix = "subj",
                                    keySelector = { it.id.ifBlank { "${it.code}_${it.normalizedScopeKey()}" } },
                                    contentType = "subject_card"
                                ) { subject, compact ->
                                    val teachersForSubject = teachersBySubjectId[subject.id].orEmpty()
                                    SubjectItemCard(
                                        subject = subject,
                                        teachers = teachersForSubject,
                                        onEdit = { subjectToEdit = subject },
                                        onDelete = { subjectToDelete = subject },
                                        isCompact = compact,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            item(key = "subjects_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (filteredCodes.isEmpty()) {
                                item(key = "subject_codes_empty") {
                                    SimlabEmptyState(
                                        icon = Icons.AutoMirrored.Filled.Label,
                                        title = if (subjectCodes.isEmpty()) "Belum Ada Kode Mapel" else "Kode Mapel Tidak Ditemukan",
                                        subtitle = if (subjectCodes.isEmpty()) {
                                            "Ketuk + untuk menambah kode mapel."
                                        } else {
                                            "Tidak ada kode mapel yang cocok."
                                        },
                                        actionLabel = if (subjectCodes.isEmpty()) "Tambah Kode Mapel" else if (searchQuery.isNotBlank()) "Reset Pencarian" else null,
                                        onActionClick = {
                                            if (subjectCodes.isEmpty()) showAddCodeDialog = true
                                            else searchQuery = ""
                                        }
                                    )
                                }
                            } else {
                                simlabAdaptiveGridRows(
                                    items = filteredCodes,
                                    columns = columns,
                                    isCompact = isCompactCard,
                                    keyPrefix = "subj_code",
                                    keySelector = { it.id.ifBlank { it.code } },
                                    contentType = "subject_code_card"
                                ) { codeItem, compact ->
                                    val linkedCount = (linkedCountByCodeId[codeItem.id] ?: 0) +
                                        (linkedCountByRawCode[codeItem.code.uppercase()] ?: 0)
                                    SubjectCodeItemCard(
                                        subjectCode = codeItem,
                                        linkedSubjectCount = linkedCount,
                                        onEdit = { codeToEdit = codeItem },
                                        onDelete = { codeToDelete = codeItem },
                                        isCompact = compact,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            item(key = "subject_codes_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }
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
