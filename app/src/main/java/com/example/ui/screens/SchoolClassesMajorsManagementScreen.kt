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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.School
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolClassLetter
import com.example.data.model.SchoolMajor
import com.example.data.model.UserProfile
import com.example.data.repository.AuditRepository
import com.example.data.repository.SchoolAcademicRepository
import com.example.data.repository.SchoolPersonnelRepository
import com.example.ui.components.AccessRestrictedCreatorBox
import com.example.ui.components.AddEditClassDialog
import com.example.ui.components.AddEditClassLetterDialog
import com.example.ui.components.AddEditMajorDialog
import com.example.ui.components.ClassItemCard
import com.example.ui.components.ClassLetterItemCard
import com.example.ui.components.ConditionFilterChip
import com.example.ui.components.MajorItemCard
import com.example.ui.components.SimlabConfirmDialog
import com.example.ui.components.SimlabEmptyState
import com.example.ui.components.SimlabEqualHeightRow
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabSearchFilterBar
import com.example.ui.components.SimlabStatMiniCard
import com.example.ui.components.computeAdaptiveColumns
import com.example.ui.components.simlabAdaptiveGridRows
import kotlinx.coroutines.launch

@Composable
fun SchoolClassesMajorsManagementScreen(
    currentUserProfile: UserProfile?,
    academicRepository: SchoolAcademicRepository,
    personnelRepository: SchoolPersonnelRepository,
    auditRepository: AuditRepository
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val majors by academicRepository.observeMajors().collectAsState(initial = emptyList())
    val classes by academicRepository.observeClasses().collectAsState(initial = emptyList())
    val classLetters by academicRepository.observeClassLetters().collectAsState(initial = emptyList())
    val personnelList by personnelRepository.observePersonnel().collectAsState(initial = emptyList())
    val isCreator = currentUserProfile?.canManageAcademicMaster == true

    val activeLetters = remember(classLetters) {
        classLetters.map { SchoolClassLetter.normalize(it.letter) }.filter { it.isNotBlank() }.ifEmpty { SchoolClass.DEFAULT_SECTIONS }
    }
    val letterRangeSummary = remember(activeLetters) {
        if (activeLetters.size <= 1) activeLetters.firstOrNull() ?: "A" else "${activeLetters.first()}-${activeLetters.last()}"
    }

    var activeTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedMajorFilterId by remember { mutableStateOf("ALL") }
    var showAddClassDialog by remember { mutableStateOf(false) }
    var classToEdit by remember { mutableStateOf<SchoolClass?>(null) }
    var classToDelete by remember { mutableStateOf<SchoolClass?>(null) }
    var showAddMajorDialog by remember { mutableStateOf(false) }
    var majorToEdit by remember { mutableStateOf<SchoolMajor?>(null) }
    var majorToDelete by remember { mutableStateOf<SchoolMajor?>(null) }
    var showAddLetterDialog by remember { mutableStateOf(false) }
    var letterToEdit by remember { mutableStateOf<SchoolClassLetter?>(null) }
    var letterToDelete by remember { mutableStateOf<SchoolClassLetter?>(null) }

    if (!isCreator) {
        AccessRestrictedCreatorBox("Menu Management Kelas & Jurusan hanya dapat diakses oleh Creator Web Permanen.")
        return
    }

    val majorById = remember(majors) { majors.associateBy { it.id } }
    val classesByMajorId = remember(classes) { classes.groupBy { it.majorId } }
    val homeroomByClassId = remember(personnelList) {
        personnelList.filter { it.isTeacher && it.homeroomClassId.isNotBlank() }.associateBy { it.homeroomClassId }
    }
    val usedCountByLetter = remember(classes) {
        classes.groupingBy { it.section.uppercase() }.eachCount()
    }

    val filteredClasses = remember(classes, searchQuery, selectedMajorFilterId) {
        classes.filter { cls ->
            val matchesMajor = selectedMajorFilterId == "ALL" || cls.majorId == selectedMajorFilterId
            val matchesQuery = searchQuery.isBlank() || cls.name.contains(searchQuery, ignoreCase = true) ||
                cls.majorCode.contains(searchQuery, ignoreCase = true) || cls.gradeLevel.contains(searchQuery, ignoreCase = true)
            matchesMajor && matchesQuery
        }
    }
    val filteredMajors = remember(majors, searchQuery) {
        if (searchQuery.isBlank()) majors else majors.filter {
            it.code.contains(searchQuery, ignoreCase = true) || it.name.contains(searchQuery, ignoreCase = true) || it.description.contains(searchQuery, ignoreCase = true)
        }
    }
    val filteredLetters = remember(classLetters, searchQuery) {
        if (searchQuery.isBlank()) classLetters else classLetters.filter {
            it.letter.contains(searchQuery, ignoreCase = true) || it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    when (activeTab) {
                        0 -> showAddClassDialog = true
                        1 -> showAddMajorDialog = true
                        else -> showAddLetterDialog = true
                    }
                },
                containerColor = primary,
                contentColor = onPrimary,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.testTag(when (activeTab) { 0 -> "fab_add_class"; 1 -> "fab_add_major"; else -> "fab_add_letter" })
            ) {
                Icon(Icons.Default.Add, contentDescription = when (activeTab) { 0 -> "Tambah Kelas"; 1 -> "Tambah Jurusan"; else -> "Tambah Letter" })
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(innerPadding).padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(14.dp))
            SimlabPageHeader(
                title = "Management Kelas & Jurusan",
                leadingIcon = Icons.Default.Class
            )

            Spacer(modifier = Modifier.height(12.dp))
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isCompactStats = maxWidth < 400.dp
                val spacing = if (isCompactStats) 6.dp else 10.dp
                SimlabEqualHeightRow(horizontalSpacing = spacing) {
                    SimlabStatMiniCard(
                        title = "KELAS",
                        value = "${classes.size}",
                        subtitle = "X-XII $letterRangeSummary",
                        icon = Icons.Default.Class,
                        accentColor = primary,
                        isCompact = isCompactStats,
                        modifier = Modifier.weight(1f)
                    )
                    SimlabStatMiniCard(
                        title = "JURUSAN",
                        value = "${majors.size}",
                        subtitle = "Keahlian",
                        icon = Icons.Default.School,
                        accentColor = Color(0xFF0284C7),
                        isCompact = isCompactStats,
                        modifier = Modifier.weight(1f)
                    )
                    SimlabStatMiniCard(
                        title = "LETTER",
                        value = "${activeLetters.size}",
                        subtitle = letterRangeSummary,
                        icon = Icons.Default.FormatListNumbered,
                        accentColor = Color(0xFF7C3AED),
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
                listOf("Kelas (${classes.size})" to "tab_classes", "Jurusan (${majors.size})" to "tab_majors", "Letter (${classLetters.size})" to "tab_letters")
                    .forEachIndexed { idx, (label, tag) ->
                        val selected = activeTab == idx
                        val tabBg by animateColorAsState(
                            targetValue = if (selected) primary else Color.Transparent,
                            animationSpec = tween(durationMillis = 180),
                            label = "academic_tab_bg"
                        )
                        val tabFg by animateColorAsState(
                            targetValue = if (selected) onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            animationSpec = tween(durationMillis = 180),
                            label = "academic_tab_fg"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(tabBg)
                                .clickable { activeTab = idx }
                                .padding(vertical = 9.dp, horizontal = 4.dp)
                                .testTag(tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = tabFg)
                        }
                    }
            }

            Spacer(modifier = Modifier.height(10.dp))
            SimlabSearchFilterBar(
                query = searchQuery,
                onQueryChanged = { searchQuery = it },
                placeholder = when (activeTab) {
                    0 -> "Cari kelas..."
                    1 -> "Cari jurusan..."
                    else -> "Cari letter..."
                }
            )

            if (activeTab == 0) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ConditionFilterChip(label = "Semua Jurusan", count = classes.size, isSelected = selectedMajorFilterId == "ALL", onClick = { selectedMajorFilterId = "ALL" })
                    majors.forEach { major ->
                        ConditionFilterChip(
                            label = major.code,
                            count = classesByMajorId[major.id]?.size ?: 0,
                            isSelected = selectedMajorFilterId == major.id,
                            onClick = { selectedMajorFilterId = major.id }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))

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
                label = "classes_majors_tab_content"
            ) { tabIndex ->
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val columns = computeAdaptiveColumns(maxWidth, minCardWidth = 290.dp, maxColumns = 2)
                    val isCompactCard = (if (columns > 1) (maxWidth - 10.dp) / columns else maxWidth) < 340.dp

                    when (tabIndex) {
                        0 -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (filteredClasses.isEmpty()) {
                                item(key = "classes_empty") {
                                    SimlabEmptyState(
                                        icon = Icons.Default.Class,
                                        title = if (classes.isEmpty()) "Belum Ada Kelas" else "Kelas Tidak Ditemukan",
                                        subtitle = if (classes.isEmpty()) "Ketuk + untuk menambah kelas." else "Tidak ada kelas yang cocok.",
                                        actionLabel = if (searchQuery.isNotBlank() || selectedMajorFilterId != "ALL") "Reset Filter" else null,
                                        onActionClick = {
                                            searchQuery = ""
                                            selectedMajorFilterId = "ALL"
                                        }
                                    )
                                }
                            } else {
                                simlabAdaptiveGridRows(
                                    items = filteredClasses,
                                    columns = columns,
                                    isCompact = isCompactCard,
                                    keyPrefix = "cls",
                                    keySelector = { it.id.ifBlank { it.name } },
                                    contentType = "class_card"
                                ) { cls, _ ->
                                    val major = majorById[cls.majorId]
                                    val homeroom = homeroomByClassId[cls.id]
                                    ClassItemCard(
                                        schoolClass = cls,
                                        majorName = major?.name ?: cls.majorCode,
                                        homeroomTeacher = homeroom,
                                        onEdit = { classToEdit = cls },
                                        onDelete = { classToDelete = cls },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            item(key = "classes_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }

                        1 -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (filteredMajors.isEmpty()) {
                                item(key = "majors_empty") {
                                    SimlabEmptyState(
                                        icon = Icons.Default.School,
                                        title = "Jurusan Tidak Ditemukan",
                                        subtitle = if (majors.isEmpty()) "Belum ada jurusan." else "Tidak ada jurusan yang cocok."
                                    )
                                }
                            } else {
                                val expectedClassCount = SchoolClass.GRADE_LEVELS.size * activeLetters.size
                                simlabAdaptiveGridRows(
                                    items = filteredMajors,
                                    columns = columns,
                                    isCompact = isCompactCard,
                                    keyPrefix = "mjr",
                                    keySelector = { it.id.ifBlank { it.code } },
                                    contentType = "major_card"
                                ) { major, _ ->
                                    val majorClasses = classesByMajorId[major.id].orEmpty()
                                    val existingKeys = remember(majorClasses) {
                                        majorClasses.map { "${it.gradeLevel.uppercase()}:${it.section.uppercase()}" }.toSet()
                                    }
                                    val missingCount = remember(existingKeys, activeLetters) {
                                        SchoolClass.GRADE_LEVELS.sumOf { grade -> activeLetters.count { sec -> "$grade:$sec" !in existingKeys } }
                                    }
                                    MajorItemCard(
                                        major = major,
                                        classCount = majorClasses.size,
                                        expectedCount = expectedClassCount,
                                        missingCount = missingCount,
                                        letterRangeSummary = letterRangeSummary,
                                        onGenerateClasses = {
                                            coroutineScope.launch {
                                                val res = academicRepository.generateStandardClassesForMajor(major.id)
                                                val added = res.getOrDefault(0)
                                                if (res.isSuccess && added > 0) {
                                                    auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "SEED_MAJOR_CLASSES", "SCHOOL_CLASS", major.id, "GLOBAL", "Membuat $added kelas standar X-XII ${major.code}")
                                                    Toast.makeText(context, "$added kelas baru untuk ${major.code} dibuat", Toast.LENGTH_SHORT).show()
                                                } else {
                                                    Toast.makeText(context, res.exceptionOrNull()?.message ?: "Kelas ${major.code} sudah lengkap", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                        },
                                        onEdit = { majorToEdit = major },
                                        onDelete = { majorToDelete = major },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            item(key = "majors_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }

                        else -> LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (filteredLetters.isEmpty()) {
                                item(key = "letters_empty") {
                                    SimlabEmptyState(
                                        icon = Icons.Default.FormatListNumbered,
                                        title = "Letter Kosong",
                                        subtitle = "Belum ada data letter."
                                    )
                                }
                            } else {
                                simlabAdaptiveGridRows(
                                    items = filteredLetters,
                                    columns = columns,
                                    isCompact = isCompactCard,
                                    keyPrefix = "ltr",
                                    keySelector = { it.id.ifBlank { it.letter } },
                                    contentType = "letter_card"
                                ) { letterItem, _ ->
                                    val usedCount = usedCountByLetter[letterItem.letter.uppercase()] ?: 0
                                    ClassLetterItemCard(
                                        letterItem = letterItem,
                                        usedClassCount = usedCount,
                                        onEdit = { letterToEdit = letterItem },
                                        onDelete = { letterToDelete = letterItem },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            item(key = "letters_bottom_spacer") { Spacer(modifier = Modifier.height(84.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showAddClassDialog) {
        AddEditClassDialog(null, majors, activeLetters, { showAddClassDialog = false }) { grade, majorId, section ->
            coroutineScope.launch {
                val res = academicRepository.addClass(grade, majorId, section)
                Toast.makeText(context, if (res.isSuccess) "Kelas berhasil ditambahkan" else (res.exceptionOrNull()?.message ?: "Gagal"), Toast.LENGTH_LONG).show()
                if (res.isSuccess) {
                    val mCode = majors.firstOrNull { it.id == majorId }?.code.orEmpty()
                    auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "CREATE_CLASS", "SCHOOL_CLASS", res.getOrDefault(""), "GLOBAL", "Menambahkan kelas ${SchoolClass.formatClassName(grade, mCode, section)}")
                    showAddClassDialog = false
                }
            }
        }
    }
    classToEdit?.let { editing ->
        AddEditClassDialog(editing, majors, activeLetters, { classToEdit = null }) { grade, majorId, section ->
            coroutineScope.launch {
                val res = academicRepository.updateClass(editing.id, grade, majorId, section)
                Toast.makeText(context, if (res.isSuccess) "Kelas diperbarui" else (res.exceptionOrNull()?.message ?: "Gagal"), Toast.LENGTH_LONG).show()
                if (res.isSuccess) {
                    auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "UPDATE_CLASS", "SCHOOL_CLASS", editing.id, "GLOBAL", "Memperbarui kelas ${editing.name}")
                    classToEdit = null
                }
            }
        }
    }
    classToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = "Hapus Kelas?",
            message = "Hapus kelas '${deleting.name}'? Ditolak jika masih terhubung dengan Wali Kelas atau mapel.",
            confirmText = "Ya, Hapus",
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_class",
            onDismiss = { classToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = academicRepository.deleteClass(deleting.id)
                    Toast.makeText(context, if (res.isSuccess) "Kelas dihapus" else (res.exceptionOrNull()?.message ?: "Gagal menghapus kelas"), Toast.LENGTH_LONG).show()
                    if (res.isSuccess) auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_CLASS", "SCHOOL_CLASS", deleting.id, "GLOBAL", "Menghapus kelas ${deleting.name}")
                    classToDelete = null
                }
            }
        )
    }

    if (showAddMajorDialog) {
        AddEditMajorDialog(null, { showAddMajorDialog = false }) { code, name, desc ->
            coroutineScope.launch {
                val res = academicRepository.addMajor(code, name, desc)
                Toast.makeText(context, if (res.isSuccess) "Jurusan ditambahkan" else (res.exceptionOrNull()?.message ?: "Gagal"), Toast.LENGTH_LONG).show()
                if (res.isSuccess) {
                    auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "CREATE_MAJOR", "SCHOOL_MAJOR", res.getOrDefault(""), "GLOBAL", "Menambahkan jurusan $code")
                    showAddMajorDialog = false
                }
            }
        }
    }
    majorToEdit?.let { editing ->
        AddEditMajorDialog(editing, { majorToEdit = null }) { code, name, desc ->
            coroutineScope.launch {
                val res = academicRepository.updateMajor(editing.id, code, name, desc)
                Toast.makeText(context, if (res.isSuccess) "Jurusan diperbarui" else (res.exceptionOrNull()?.message ?: "Gagal"), Toast.LENGTH_LONG).show()
                if (res.isSuccess) {
                    auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "UPDATE_MAJOR", "SCHOOL_MAJOR", editing.id, "GLOBAL", "Memperbarui jurusan ${editing.code} -> $code")
                    majorToEdit = null
                }
            }
        }
    }
    majorToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = "Hapus Jurusan?",
            message = "Hapus jurusan '${deleting.code} (${deleting.name})'? Ditolak jika masih ada kelas/lab terkait.",
            confirmText = "Ya, Hapus",
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_major",
            onDismiss = { majorToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = academicRepository.deleteMajor(deleting.id)
                    Toast.makeText(context, if (res.isSuccess) "Jurusan dihapus" else (res.exceptionOrNull()?.message ?: "Gagal menghapus jurusan"), Toast.LENGTH_LONG).show()
                    if (res.isSuccess) auditRepository.logActivity(currentUserProfile?.id.orEmpty(), currentUserProfile?.name ?: "Creator Web", currentUserProfile?.role ?: "creator_web", "DELETE_MAJOR", "SCHOOL_MAJOR", deleting.id, "GLOBAL", "Menghapus jurusan ${deleting.code}")
                    majorToDelete = null
                }
            }
        )
    }

    if (showAddLetterDialog) {
        val nextOrder = (classLetters.maxOfOrNull { it.order } ?: 0) + 1
        AddEditClassLetterDialog(null, nextOrder, { showAddLetterDialog = false }) { letter, order, desc ->
            coroutineScope.launch {
                val res = academicRepository.addClassLetter(letter, order, desc)
                Toast.makeText(context, if (res.isSuccess) "Letter '$letter' ditambahkan" else (res.exceptionOrNull()?.message ?: "Gagal"), Toast.LENGTH_LONG).show()
                if (res.isSuccess) showAddLetterDialog = false
            }
        }
    }
    letterToEdit?.let { editing ->
        AddEditClassLetterDialog(editing, editing.order, { letterToEdit = null }) { _, order, desc ->
            coroutineScope.launch {
                val res = academicRepository.updateClassLetter(editing.id.ifBlank { editing.letter }, order, desc)
                Toast.makeText(context, if (res.isSuccess) "Letter diperbarui" else (res.exceptionOrNull()?.message ?: "Gagal"), Toast.LENGTH_LONG).show()
                if (res.isSuccess) letterToEdit = null
            }
        }
    }
    letterToDelete?.let { deleting ->
        SimlabConfirmDialog(
            title = "Hapus Letter '${deleting.letter}'?",
            message = "Hapus paralel/letter '${deleting.letter}'? Ditolak jika masih dipakai kelas.",
            confirmText = "Ya, Hapus",
            icon = Icons.Default.Delete,
            accentColor = Color(0xFFEF4444),
            confirmButtonTag = "btn_confirm_delete_letter",
            onDismiss = { letterToDelete = null },
            onConfirm = {
                coroutineScope.launch {
                    val res = academicRepository.deleteClassLetter(deleting.id.ifBlank { deleting.letter })
                    Toast.makeText(context, if (res.isSuccess) "Letter dihapus" else (res.exceptionOrNull()?.message ?: "Gagal"), Toast.LENGTH_LONG).show()
                    letterToDelete = null
                }
            }
        )
    }
}
