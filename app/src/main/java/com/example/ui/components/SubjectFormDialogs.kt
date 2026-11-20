package com.example.ui.components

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
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolSubject
import com.example.data.model.SchoolSubjectCode
import com.example.ui.theme.TealDark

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
        title = { Text(if (isEdit) "Ubah Mata Pelajaran" else "Tambah Mata Pelajaran", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Kode Mata Pelajaran *:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (subjectCodes.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(Color(0x16EF4444)).border(1.dp, Color(0xFFEF4444).copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                            .padding(10.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Belum ada data Kode Mapel. Buat Kode Mapel dulu untuk pengelompokan kategori mapel.", fontSize = 11.sp, color = Color(0xFFDC2626))
                            OutlinedButton(onClick = onGoToSubjectCodes, shape = RoundedCornerShape(8.dp)) {
                                Text("Buka Tab Kode Mapel", fontSize = 11.sp, color = TealDark, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedCodeObj?.let { if (it.description.isNotBlank()) "${it.code} — ${it.description}" else it.code } ?: "",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Pilih Kode Kategori Mapel *") },
                            placeholder = { Text("Pilih dari master Kode Mapel...") },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = "Pilih Kode Mata Pelajaran") },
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
                                        selectedCodeId = codeOpt.id
                                        codeDropdownExpanded = false
                                        validationError = null
                                    }
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = subjectName,
                        onValueChange = { subjectName = it; validationError = null },
                        label = { Text("Nama Mata Pelajaran (Unik) *") },
                        placeholder = { Text("mis. Pemrograman Web / Praktikum Produktif") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_subject_name_entry")
                    )
                    OutlinedTextField(
                        value = subjectDescription,
                        onValueChange = { subjectDescription = it },
                        label = { Text("Deskripsi Mapel (Opsional)") },
                        placeholder = { Text("Keterangan materi atau fokus praktikum") },
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("input_subject_desc_entry")
                    )
                }

                Text("Relasi & Cakupan Kelas *:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionFilterChip(label = "Kelas Tertentu", isSelected = !isGeneralSubject, onClick = { isGeneralSubject = false; validationError = null })
                    ConditionFilterChip(label = "Mapel Umum (Romawi)", isSelected = isGeneralSubject, onClick = { isGeneralSubject = true; validationError = null })
                }

                if (isGeneralSubject) {
                    Column(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp)).padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Centang tingkat kelas Romawi (berlaku untuk seluruh jurusan):", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val allGradesChecked = SchoolClass.GRADE_LEVELS.all { it in selectedGrades }
                        Row(
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (allGradesChecked) TealDark.copy(alpha = 0.1f) else Color.Transparent)
                                .clickable { selectedGrades = if (allGradesChecked) emptySet() else SchoolClass.GRADE_LEVELS.toSet(); validationError = null }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = allGradesChecked, onCheckedChange = { c -> selectedGrades = if (c) SchoolClass.GRADE_LEVELS.toSet() else emptySet(); validationError = null }, colors = CheckboxDefaults.colors(checkedColor = TealDark))
                            Text("Semua Tingkat (X - XII)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                    Text("Belum ada daftar kelas. Tambahkan kelas di Management Kelas & Jurusan atau pilih Mapel Umum.", fontSize = 11.sp, color = Color(0xFFEF4444))
                } else {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ConditionFilterChip(label = "Semua", isSelected = majorFilterId == "ALL", onClick = { majorFilterId = "ALL" })
                        schoolMajors.forEach { major ->
                            ConditionFilterChip(label = major.code, isSelected = majorFilterId == major.id, onClick = { majorFilterId = major.id })
                        }
                    }
                    val filteredIds = filteredClassChecklist.map { it.id }.toSet()
                    val allFilteredSelected = filteredIds.isNotEmpty() && filteredIds.all { it in selectedClassIds }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (allFilteredSelected) "Batal Pilih Filter" else "Pilih Semua Filter",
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
                    Text("Terpilih: ${selectedClassIds.size} kelas", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = TealDark)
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
                        selectedCodeId.isBlank() || selectedCodeObj == null -> validationError = "Kode mata pelajaran wajib dipilih."
                        trimmedName.isBlank() -> validationError = "Nama mata pelajaran wajib diisi dan unik."
                        isGeneralSubject && selectedGrades.isEmpty() -> validationError = "Centang minimal 1 tingkat kelas."
                        !isGeneralSubject && selectedClassIds.isEmpty() -> validationError = "Centang minimal 1 kelas target atau pilih Mapel Umum."
                        else -> onSave(selectedCodeId, trimmedName, subjectDescription.trim(), isGeneralSubject, selectedGrades.toList(), selectedClassIds.toList())
                    }
                },
                enabled = subjectCodes.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_subject")
            ) {
                Text(if (isEdit) "Simpan Perubahan" else "Simpan Mapel")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
internal fun AddEditSubjectCodeDialog(
    initialCode: SchoolSubjectCode?,
    onDismiss: () -> Unit,
    onSave: (code: String, description: String) -> Unit
) {
    var code by remember { mutableStateOf(initialCode?.code ?: "") }
    var description by remember { mutableStateOf(initialCode?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }
    val isEdit = initialCode != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Ubah Kode Mata Pelajaran" else "Tambah Kode Mata Pelajaran", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().replace(" ", ""); validationError = null },
                    label = { Text("Kode Mapel *") },
                    placeholder = { Text("mis. PROD-IT, MAT, BIN, KEJURUAN") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_subject_code")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi / Keterangan") },
                    placeholder = { Text("mis. Kategori mata pelajaran produktif jurusan") },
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
                        validationError = "Kode mata pelajaran wajib diisi."
                        return@Button
                    }
                    onSave(normCode, description.trim())
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_subject_code")
            ) {
                Text(if (isEdit) "Simpan Perubahan" else "Simpan Kode")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
