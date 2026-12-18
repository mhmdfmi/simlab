package com.example.ui.components.master

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.shared.SchoolSubjectCode
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.components.shared.ConditionFilterChip

@Composable
internal fun AddEditSubjectDialog(
    initialSubject: SchoolSubject?,
    subjectCodes: List<SchoolSubjectCode>,
    schoolClasses: List<SchoolClass>,
    schoolMajors: List<SchoolMajor>,
    onGoToSubjectCodes: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        subjectCodeId: String,
        name: String,
        description: String,
        isGeneralSubject: Boolean,
        targetGradeLevels: List<String>,
        targetClassIds: List<String>
    ) -> Unit
) {
    val lang = LocalAppLanguage.current
    val initialCodeId = remember(initialSubject, subjectCodes) {
        when {
            initialSubject == null -> subjectCodes.firstOrNull()?.id ?: ""
            initialSubject.subjectCodeId.isNotBlank() -> initialSubject.subjectCodeId
            else -> subjectCodes.firstOrNull { it.code.equals(initialSubject.code, ignoreCase = true) }?.id ?: ""
        }
    }
    var selectedCodeId by remember { mutableStateOf(initialCodeId) }
    var codeDropdownExpanded by remember { mutableStateOf(false) }
    var subjectName by remember { mutableStateOf(initialSubject?.name ?: "") }
    var subjectDescription by remember { mutableStateOf(initialSubject?.description ?: "") }
    var isGeneralSubject by remember { mutableStateOf(initialSubject?.isGeneralSubject ?: false) }
    var selectedGrades by remember {
        mutableStateOf(initialSubject?.targetGradeLevels?.map { it.uppercase() }?.toSet() ?: SchoolClass.GRADE_LEVELS.toSet())
    }
    var selectedClassIds by remember { mutableStateOf(initialSubject?.targetClassIds?.toSet() ?: emptySet()) }
    var majorFilterId by remember { mutableStateOf("ALL") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedCodeObj = subjectCodes.firstOrNull { it.id == selectedCodeId }
    val filteredClassChecklist = remember(schoolClasses, majorFilterId) {
        if (majorFilterId == "ALL") schoolClasses else schoolClasses.filter { it.majorId == majorFilterId }
    }
    val isEdit = initialSubject != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isEdit) SimlabStrings.pick(lang, "Ubah Mata Pelajaran", "Edit Subject")
                else SimlabStrings.pick(lang, "Tambah Mata Pelajaran", "Add Subject"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(SimlabStrings.pick(lang, "Kode Mata Pelajaran *:", "Subject Code *:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (subjectCodes.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(Color(0x16EF4444)).border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                SimlabStrings.pick(
                                    lang,
                                    "Belum ada data Kode Mapel. Buat Kode Mapel dulu untuk pengelompokan kategori mapel.",
                                    "No Subject Codes yet. Create a Subject Code first to group subject categories."
                                ),
                                fontSize = 11.sp,
                                color = Color(0xFFDC2626)
                            )
                            OutlinedButton(onClick = onGoToSubjectCodes, shape = RoundedCornerShape(8.dp)) {
                                Text(SimlabStrings.pick(lang, "Buka Tab Kode Mapel", "Open Subject Codes Tab"), fontSize = 11.sp, color = TealDark, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedCodeObj?.let { if (it.description.isNotBlank()) "${it.code} — ${it.description}" else it.code } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(SimlabStrings.pick(lang, "Pilih Kode Kategori Mapel *", "Select Subject Category Code *")) },
                            placeholder = { Text(SimlabStrings.pick(lang, "Pilih dari master Kode Mapel...", "Select from Subject Code master...")) },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = SimlabStrings.pick(lang, "Pilih Kode Mata Pelajaran", "Select Subject Code")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("dropdown_subject_code")
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { codeDropdownExpanded = true })
                        DropdownMenu(
                            expanded = codeDropdownExpanded,
                            onDismissRequest = { codeDropdownExpanded = false },
                            modifier = Modifier.widthIn(min = 250.dp, max = 350.dp).heightIn(max = 300.dp)
                        ) {
                            subjectCodes.forEach { codeOpt ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(codeOpt.code, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (codeOpt.id == selectedCodeId) TealDark else MaterialTheme.colorScheme.onSurface)
                                            if (codeOpt.description.isNotBlank()) {
                                                Text(codeOpt.description, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    },
                                    onClick = {
                                        codeDropdownExpanded = false
                                        selectedCodeId = codeOpt.id
                                        validationError = null
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it; validationError = null },
                        label = { Text(SimlabStrings.pick(lang, "Nama Mata Pelajaran (Unik) *", "Subject Name (Unique) *")) },
                        placeholder = { Text(SimlabStrings.pick(lang, "mis. Pemrograman Web / Praktikum Produktif", "e.g. Web Programming / Lab Practicum")) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_subject_name_entry")
                    )
                    OutlinedTextField(
                        value = subjectDescription,
                        onValueChange = { subjectDescription = it },
                        label = { Text(SimlabStrings.pick(lang, "Deskripsi Mapel (Opsional)", "Subject Description (Optional)")) },
                        placeholder = { Text(SimlabStrings.pick(lang, "Keterangan materi atau fokus praktikum", "Course material notes or lab focus")) },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("input_subject_desc_entry")
                    )
                }

                Text(SimlabStrings.pick(lang, "Relasi & Cakupan Kelas *:", "Class Scope & Mapping *:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionFilterChip(label = SimlabStrings.pick(lang, "Kelas Tertentu", "Specific Classes"), isSelected = !isGeneralSubject, onClick = { isGeneralSubject = false; validationError = null })
                    ConditionFilterChip(label = SimlabStrings.pick(lang, "Mapel Umum (Romawi)", "General Subject (Grade)"), isSelected = isGeneralSubject, onClick = { isGeneralSubject = true; validationError = null })
                }

                if (isGeneralSubject) {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp)).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            SimlabStrings.pick(lang, "Centang tingkat kelas Romawi (berlaku untuk seluruh jurusan):", "Select grade levels (applies across all majors):"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val allGradesChecked = SchoolClass.GRADE_LEVELS.all { it in selectedGrades }
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (allGradesChecked) TealDark.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable { selectedGrades = if (allGradesChecked) emptySet() else SchoolClass.GRADE_LEVELS.toSet(); validationError = null }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = allGradesChecked, onCheckedChange = { c -> selectedGrades = if (c) SchoolClass.GRADE_LEVELS.toSet() else emptySet(); validationError = null }, colors = CheckboxDefaults.colors(checkedColor = TealDark))
                            Text(SimlabStrings.pick(lang, "Semua Tingkat (X - XII)", "All Grade Levels (X - XII)"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            SchoolClass.GRADE_LEVELS.forEach { grade ->
                                val checked = grade in selectedGrades
                                Row(
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        selectedGrades = if (checked) selectedGrades - grade else selectedGrades + grade; validationError = null
                                    }.padding(end = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = checked, onCheckedChange = { c -> selectedGrades = if (c) selectedGrades + grade else selectedGrades - grade; validationError = null }, colors = CheckboxDefaults.colors(checkedColor = TealDark))
                                    Text(grade, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                } else if (schoolClasses.isEmpty()) {
                    Text(
                        SimlabStrings.pick(
                            lang,
                            "Belum ada daftar kelas. Tambahkan kelas di Manajemen Kelas & Jurusan atau pilih Mapel Umum.",
                            "No classes available yet. Add classes in Classes & Majors Management or choose General Subject."
                        ),
                        fontSize = 11.sp,
                        color = Color(0xFFEF4444)
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ConditionFilterChip(label = SimlabStrings.all(lang), isSelected = majorFilterId == "ALL", onClick = { majorFilterId = "ALL" })
                        schoolMajors.forEach { major ->
                            ConditionFilterChip(label = major.code, isSelected = majorFilterId == major.id, onClick = { majorFilterId = major.id })
                        }
                    }
                    val filteredIds = filteredClassChecklist.map { it.id }.toSet()
                    val allFilteredSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedClassIds }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (allFilteredSelected) SimlabStrings.pick(lang, "Batal Pilih Filter", "Deselect Filtered") else SimlabStrings.pick(lang, "Pilih Semua Filter", "Select All Filtered"),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = TealDark,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(TealDark.copy(alpha = 0.1f)).clickable {
                                selectedClassIds = if (allFilteredSelected) selectedClassIds - filteredIds else selectedClassIds + filteredIds
                                validationError = null
                            }.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .verticalScroll(rememberScrollState()).padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        filteredClassChecklist.forEach { cls ->
                            val isChecked = cls.id in selectedClassIds
                            Row(
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    .background(if (isChecked) TealDark.copy(alpha = 0.1f) else Color.Transparent)
                                    .clickable { selectedClassIds = if (isChecked) selectedClassIds - cls.id else selectedClassIds + cls.id; validationError = null }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = isChecked, onCheckedChange = { c -> selectedClassIds = if (c) selectedClassIds + cls.id else selectedClassIds - cls.id; validationError = null }, colors = CheckboxDefaults.colors(checkedColor = TealDark))
                                Text(cls.name, fontSize = 12.sp, fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                    Text(
                        SimlabStrings.pick(lang, "Terpilih: ${selectedClassIds.size} kelas", "Selected: ${selectedClassIds.size} classes"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = TealDark
                    )
                }

                validationError?.let {
                    Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = subjectName.trim()
                    when {
                        selectedCodeId.isBlank() || selectedCodeObj == null -> validationError = SimlabStrings.pick(lang, "Kode mata pelajaran wajib dipilih.", "Subject code must be selected.")
                        trimmedName.isBlank() -> validationError = SimlabStrings.pick(lang, "Nama mata pelajaran wajib diisi dan unik.", "Subject name is required and must be unique.")
                        isGeneralSubject && selectedGrades.isEmpty() -> validationError = SimlabStrings.pick(lang, "Centang minimal 1 tingkat kelas.", "Select at least 1 grade level.")
                        !isGeneralSubject && selectedClassIds.isEmpty() -> validationError = SimlabStrings.pick(lang, "Centang minimal 1 kelas target atau pilih Mapel Umum.", "Select at least 1 target class or choose General Subject.")
                        else -> onSave(selectedCodeId, trimmedName, subjectDescription.trim(), isGeneralSubject, selectedGrades.toList(), selectedClassIds.toList())
                    }
                },
                enabled = subjectCodes.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_subject")
            ) {
                Text(
                    if (isEdit) SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                    else SimlabStrings.pick(lang, "Simpan Mapel", "Save Subject")
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}

@Composable
internal fun AddEditSubjectCodeDialog(
    initialCode: SchoolSubjectCode?,
    onDismiss: () -> Unit,
    onSave: (code: String, description: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    var code by remember { mutableStateOf(initialCode?.code ?: "") }
    var description by remember { mutableStateOf(initialCode?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }
    val isEdit = initialCode != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isEdit) SimlabStrings.pick(lang, "Ubah Kode Mata Pelajaran", "Edit Subject Code")
                else SimlabStrings.pick(lang, "Tambah Kode Mata Pelajaran", "Add Subject Code"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().replace(" ", ""); validationError = null },
                    label = { Text(SimlabStrings.pick(lang, "Kode Mapel *", "Subject Code *")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. PROD-IT, MAT, BIN, KEJURUAN", "e.g. PROD-IT, MATH, ENG, VOCATIONAL")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_subject_code")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Deskripsi / Keterangan", "Description / Notes")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Kategori mata pelajaran produktif jurusan", "e.g. Major vocational subject category")) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("input_subject_desc")
                )
                validationError?.let {
                    Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normCode = code.trim().uppercase().replace(" ", "")
                    if (normCode.isBlank()) {
                        validationError = SimlabStrings.pick(lang, "Kode mata pelajaran wajib diisi.", "Subject code is required.")
                        return@Button
                    }
                    onSave(normCode, description.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_subject_code")
            ) {
                Text(
                    if (isEdit) SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                    else SimlabStrings.pick(lang, "Simpan Kode", "Save Code")
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}
