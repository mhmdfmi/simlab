package com.example.ui.screens.master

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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.shared.SchoolSubjectCode
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.AuditRepository
import com.example.data.repository.academic.SchoolAcademicRepository
import com.example.data.repository.academic.SchoolPersonnelRepository
import com.example.ui.components.master.AccessRestrictedCreatorBox
import com.example.ui.components.master.AddEditSubjectCodeDialog
import com.example.ui.components.master.AddEditSubjectDialog
import com.example.ui.components.shared.SimlabConfirmDialog
import com.example.ui.components.shared.SimlabEmptyState
import com.example.ui.components.shared.SimlabEqualHeightRow
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabSearchFilterBar
import com.example.ui.components.shared.SimlabStatMiniCard
import com.example.ui.components.master.SubjectCodeItemCard
import com.example.ui.components.master.SubjectItemCard
import com.example.ui.components.shared.computeAdaptiveColumns
import com.example.ui.components.shared.simlabAdaptiveGridRows
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.classScopeLabelFor
import kotlinx.coroutines.launch

@Composable
fun SchoolSubjectsManagementScreen(
    currentUserProfile: UserProfile?,
    academicRepository: SchoolAcademicRepository,
    personnelRepository: SchoolPersonnelRepository,
    auditRepository: AuditRepository
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val subjects by academicRepository.observeSubjects().collectAsStateWithLifecycle(initialValue = emptyList())
    val subjectCodes by academicRepository.observeSubjectCodes().collectAsStateWithLifecycle(initialValue = emptyList())
    val schoolClasses by academicRepository.observeClasses().collectAsStateWithLifecycle(initialValue = emptyList())
    val schoolMajors by academicRepository.observeMajors().collectAsStateWithLifecycle(initialValue = emptyList())
    val personnelList by personnelRepository.observePersonnel().collectAsStateWithLifecycle(initialValue = emptyList())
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
        AccessRestrictedCreatorBox(
            SimlabStrings.pick(
                lang,
                "Menu Manajemen Mata Pelajaran hanya dapat diakses oleh Creator Web Permanen.",
                "Subjects Management is restricted to Permanent Web Creator."
            )
        )
        return
    }

    val filteredSubjects = remember(subjects, searchQuery, lang) {
        if (searchQuery.isBlank()) subjects
        else subjects.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.code.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true) ||
                it.classScopeLabel().contains(searchQuery, ignoreCase = true) ||
                it.classScopeLabelFor(lang).contains(searchQuery, ignoreCase = true) ||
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
                Icon(
                    Icons.Default.Add,
                    contentDescription = if (activeTab == 0) SimlabStrings.pick(lang, "Tambah Mata Pelajaran", "Add Subject")
                    else SimlabStrings.pick(lang, "Tambah Kode Mapel", "Add Subject Code")
                )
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
                title = SimlabStrings.pick(lang, "Manajemen Mata Pelajaran", "Subjects Management"),
                leadingIcon = Icons.AutoMirrored.Filled.MenuBook
            )

            Spacer(modifier = Modifier.height(12.dp))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactStats = maxWidth < 400.dp
                val spacing = if (isCompactStats) 6.dp else 10.dp
                SimlabEqualHeightRow(horizontalSpacing = spacing) {
                    SimlabStatMiniCard(
                        title = SimlabStrings.pick(lang, "MAPEL", "SUBJECTS"),
                        value = "${subjects.size}",
                        subtitle = SimlabStrings.pick(lang, "Aktif", "Active"),
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        accentColor = primary,
                        isCompact = isCompactStats,
                        modifier = Modifier.weight(1f)
                    )
                    SimlabStatMiniCard(
                        title = SimlabStrings.pick(lang, "KODE", "CODES"),
                        value = "${subjectCodes.size}",
                        subtitle = SimlabStrings.pick(lang, "Master", "Master"),
                        icon = Icons.AutoMirrored.Filled.Label,
                        accentColor = Color(0xFF7C3AED),
                        isCompact = isCompactStats,
                        modifier = Modifier.weight(1f)
                    )
                    SimlabStatMiniCard(
                        title = SimlabStrings.pick(lang, "DIAMPU", "ASSIGNED"),
                        value = "$usedSubjectCount",
                        subtitle = SimlabStrings.pick(lang, "Guru", "Teachers"),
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
                listOf(
                    SimlabStrings.pick(lang, "Daftar Mapel (${subjects.size})", "Subjects (${subjects.size})") to "tab_subjects",
                    SimlabStrings.pick(lang, "Kode Mapel (${subjectCodes.size})", "Subject Codes (${subjectCodes.size})") to "tab_subject_codes"
                )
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
                placeholder = if (activeTab == 0) {
                    SimlabStrings.pick(lang, "Cari kode atau nama mapel...", "Search subject code or name...")
                } else {
                    SimlabStrings.pick(lang, "Cari kode mapel...", "Search subject code...")
                }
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
                                        title = if (subjects.isEmpty()) SimlabStrings.pick(lang, "Belum Ada Mata Pelajaran", "No Subjects Yet") else SimlabStrings.pick(lang, "Mapel Tidak Ditemukan", "Subject Not Found"),
                                        subtitle = if (subjects.isEmpty()) {
                                            SimlabStrings.pick(lang, "Ketuk + untuk menambah mata pelajaran.", "Tap + to add a subject.")
                                        } else {
                                            SimlabStrings.pick(lang, "Tidak ada mata pelajaran yang cocok.", "No matching subjects found.")
                                        },
                                        actionLabel = if (subjectCodes.isEmpty()) {
                                            SimlabStrings.pick(lang, "Tambah Kode Mapel Dulu", "Add Subject Code First")
                                        } else if (searchQuery.isNotBlank()) {
                                            SimlabStrings.pick(lang, "Reset Pencarian", "Reset Search")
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
                                        title = if (subjectCodes.isEmpty()) SimlabStrings.pick(lang, "Belum Ada Kode Mapel", "No Subject Codes Yet") else SimlabStrings.pick(lang, "Kode Mapel Tidak Ditemukan", "Subject Code Not Found"),
                                        subtitle = if (subjectCodes.isEmpty()) {
                                            SimlabStrings.pick(lang, "Ketuk + untuk menambah kode mapel.", "Tap + to add a subject code.")
                                        } else {
                                            SimlabStrings.pick(lang, "Tidak ada kode mapel yang cocok.", "No matching subject codes found.")
                                        },
                                        actionLabel = if (subjectCodes.isEmpty()) {
                                            SimlabStrings.pick(lang, "Tambah Kode Mapel", "Add Subject Code")
                                        } else if (searchQuery.isNotBlank()) {
                                            SimlabStrings.pick(lang, "Reset Pencarian", "Reset Search")
                                        } else null,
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
                        Toast.makeText(context, SimlabStrings.pick(lang, "Mata pelajaran '$name' berhasil ditambahkan", "Subject '$name' added"), Toast.LENGTH_SHORT).show()
                        showAddSubjectDialog = false
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menambah mapel", "Failed to add subject"), Toast.LENGTH_LONG).show()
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
                        Toast.makeText(context, SimlabStrings.pick(lang, "Mata pelajaran '$name' berhasil diperbarui", "Subject '$name' updated"), Toast.LENGTH_SHORT).show()
                        subjectToEdit = null
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal memperbarui mapel", "Failed to update subject"), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    subjectToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Mata Pelajaran?", "Delete Subject?"),
            message = SimlabStrings.pick(
                lang,
                "Apakah Anda yakin ingin menghapus '${deleting.name} (${deleting.classScopeLabelFor(lang)})'? Ditolak otomatis jika masih diampu Guru.",
                "Are you sure you want to delete '${deleting.name} (${deleting.classScopeLabelFor(lang)})'? Automatically rejected if still assigned to a teacher."
            ),
            confirmText = SimlabStrings.pick(lang, "Ya, Hapus", "Yes, Delete"),
            dismissText = SimlabStrings.cancel(lang),
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_subject",
            onDismiss = { subjectToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = academicRepository.deleteSubject(deleting.id)
                    val msg = if (res.isSuccess) {
                        SimlabStrings.pick(lang, "Mata pelajaran dihapus", "Subject deleted")
                    } else {
                        SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menghapus mapel", "Failed to delete subject")
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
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
                        Toast.makeText(context, SimlabStrings.pick(lang, "Kode mata pelajaran berhasil ditambahkan", "Subject code added"), Toast.LENGTH_SHORT).show()
                        showAddCodeDialog = false
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menambah kode mapel", "Failed to add subject code"), Toast.LENGTH_LONG).show()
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
                        Toast.makeText(context, SimlabStrings.pick(lang, "Kode mapel & data terkait diperbarui", "Subject code & linked data updated"), Toast.LENGTH_SHORT).show()
                        codeToEdit = null
                    } else {
                        Toast.makeText(context, SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal memperbarui kode mapel", "Failed to update subject code"), Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    codeToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = SimlabStrings.pick(lang, "Hapus Kode Mapel '${deleting.code}'?", "Delete Subject Code '${deleting.code}'?"),
            message = SimlabStrings.pick(
                lang,
                "Apakah Anda yakin ingin menghapus kode '${deleting.code}'? Ditolak jika masih dipakai oleh Mata Pelajaran.",
                "Are you sure you want to delete code '${deleting.code}'? Rejected if still used by any Subject."
            ),
            confirmText = SimlabStrings.pick(lang, "Ya, Hapus", "Yes, Delete"),
            dismissText = SimlabStrings.cancel(lang),
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_subject_code",
            onDismiss = { codeToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = academicRepository.deleteSubjectCode(deleting.id)
                    val msg = if (res.isSuccess) {
                        SimlabStrings.pick(lang, "Kode mata pelajaran dihapus", "Subject code deleted")
                    } else {
                        SimlabStrings.localizeMessage(res.exceptionOrNull()?.message, lang, "Gagal menghapus kode mapel", "Failed to delete subject code")
                    }
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (res.isSuccess) auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_SUBJECT_CODE", "SCHOOL_SUBJECT_CODE", deleting.id, "GLOBAL", "Menghapus kode mapel: ${deleting.code}")
                    codeToDelete = null
                }
            }
        )
    }
}
