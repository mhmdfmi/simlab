package com.example.ui.components.master

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.example.data.model.shared.PersonnelType
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.classScopeLabelFor
import com.example.ui.theme.labelFor
import com.example.ui.components.shared.ConditionFilterChip

@Composable
internal fun AddEditPersonnelDialog(
    initialPersonnel: SchoolPersonnel?,
    subjects: List<SchoolSubject>,
    classes: List<SchoolClass>,
    allPersonnel: List<SchoolPersonnel>,
    onDismiss: () -> Unit,
    onSave: (
        type: PersonnelType,
        name: String,
        nip: String,
        subjectIds: List<String>,
        homeroomClassId: String?
    ) -> Unit
) {
    val lang = LocalAppLanguage.current
    var personnelType by remember { mutableStateOf(initialPersonnel?.personnelType ?: PersonnelType.GURU) }
    var name by remember { mutableStateOf(initialPersonnel?.name ?: "") }
    var nip by remember { mutableStateOf(initialPersonnel?.nip ?: "") }
    var selectedSubjectIds by remember {
        mutableStateOf(if (initialPersonnel?.isStaff == true) emptySet() else initialPersonnel?.subjectIds?.toSet() ?: emptySet())
    }
    var selectedHomeroomClassId by remember {
        mutableStateOf(if (initialPersonnel?.isStaff == true) "" else initialPersonnel?.homeroomClassId ?: "")
    }
    var homeroomDropdownExpanded by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val isEdit = initialPersonnel != null
    val selectedClassObj = classes.firstOrNull { it.id == selectedHomeroomClassId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isEdit) SimlabStrings.pick(lang, "Ubah Data Guru & Staf", "Edit Teacher & Staff")
                else SimlabStrings.pick(lang, "Tambah Guru / Staf", "Add Teacher / Staff"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(SimlabStrings.pick(lang, "Kategori Personil *:", "Personnel Category *:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ConditionFilterChip(label = PersonnelType.GURU.labelFor(lang), isSelected = personnelType == PersonnelType.GURU, onClick = { personnelType = PersonnelType.GURU; validationError = null })
                    ConditionFilterChip(
                        label = PersonnelType.STAFF.labelFor(lang),
                        isSelected = personnelType == PersonnelType.STAFF,
                        onClick = {
                            personnelType = PersonnelType.STAFF
                            selectedSubjectIds = emptySet()
                            selectedHomeroomClassId = ""
                            validationError = null
                        }
                    )
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text(SimlabStrings.pick(lang, "Nama Lengkap & Gelar *", "Full Name & Title *")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Ahmad Fauzi, S.Pd", "e.g. Ahmad Fauzi, B.Ed")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_personnel_name")
                )

                OutlinedTextField(
                    value = nip,
                    onValueChange = { nip = it; validationError = null },
                    label = { Text(SimlabStrings.pick(lang, "NIP / NUPTK (Opsional)", "Employee ID (Optional)")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. 198805122020121001", "e.g. 198805122020121001")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_personnel_nip")
                )

                if (personnelType == PersonnelType.STAFF) {
                    Box(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .background(Color(0x167C3AED)).border(1.dp, Color(0xFF7C3AED).copy(alpha = 0.35f), RoundedCornerShape(10.dp)).padding(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(18.dp))
                            Text(
                                SimlabStrings.pick(
                                    lang,
                                    "Kategori Staf otomatis mengosongkan data Mata Pelajaran dan Wali Kelas.",
                                    "Staff category automatically clears Subjects and Homeroom Class data."
                                ),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                } else {
                    Text(
                        SimlabStrings.pick(lang, "Mata Pelajaran yang Diampu * (boleh lebih dari satu):", "Assigned Subjects * (multiple allowed):"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (subjects.isEmpty()) {
                        Text(
                            SimlabStrings.pick(
                                lang,
                                "Belum ada Mata Pelajaran. Silakan tambahkan dulu di Manajemen Mata Pelajaran.",
                                "No subjects yet. Please add one in Subjects Management first."
                            ),
                            fontSize = 11.sp,
                            color = Color(0xFFEF4444)
                        )
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(max = 190.dp).clip(RoundedCornerShape(10.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                .verticalScroll(rememberScrollState()).padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            subjects.forEach { subj ->
                                val isChecked = subj.id in selectedSubjectIds
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                        .background(if (isChecked) TealDark.copy(alpha = 0.1f) else Color.Transparent)
                                        .clickable { selectedSubjectIds = if (isChecked) selectedSubjectIds - subj.id else selectedSubjectIds + subj.id; validationError = null }
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = isChecked, onCheckedChange = { c -> selectedSubjectIds = if (c) selectedSubjectIds + subj.id else selectedSubjectIds - subj.id; validationError = null }, colors = CheckboxDefaults.colors(checkedColor = TealDark))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(subj.name, fontSize = 12.sp, fontWeight = if (isChecked) FontWeight.Bold else FontWeight.Medium)
                                        val codePart = if (subj.code.isNotBlank()) "${SimlabStrings.pick(lang, "Kode", "Code")}: ${subj.code} • " else ""
                                        Text("$codePart${subj.classScopeLabelFor(lang)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }

                    Text(SimlabStrings.pick(lang, "Wali Kelas (Opsional - Boleh Kosong):", "Homeroom Class (Optional):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = selectedClassObj?.name ?: SimlabStrings.pick(lang, "Tidak Menjadi Wali Kelas", "No Homeroom Class"),
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(SimlabStrings.pick(lang, "Wali Kelas", "Homeroom Class")) },
                            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = SimlabStrings.pick(lang, "Pilih Wali Kelas", "Select Homeroom Class")) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("dropdown_homeroom_class")
                        )
                        Box(modifier = Modifier.matchParentSize().clickable { homeroomDropdownExpanded = true })
                        DropdownMenu(
                            expanded = homeroomDropdownExpanded,
                            onDismissRequest = { homeroomDropdownExpanded = false },
                            modifier = Modifier.widthIn(min = 240.dp, max = 340.dp).heightIn(max = 280.dp)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        SimlabStrings.pick(lang, "Tidak Menjadi Wali Kelas (Kosongkan)", "No Homeroom Class (Clear)"),
                                        fontWeight = if (selectedHomeroomClassId.isBlank()) FontWeight.Bold else FontWeight.Normal,
                                        color = TealDark
                                    )
                                },
                                onClick = {
                                    homeroomDropdownExpanded = false
                                    selectedHomeroomClassId = ""
                                    validationError = null
                                }
                            )
                            classes.forEach { cls ->
                                val occupant = allPersonnel.firstOrNull { it.id != initialPersonnel?.id && it.homeroomClassId == cls.id }
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text(cls.name, fontSize = 13.sp, fontWeight = if (selectedHomeroomClassId == cls.id) FontWeight.Bold else FontWeight.Medium)
                                            if (occupant != null) Text(SimlabStrings.pick(lang, "Sudah diampu: ${occupant.name}", "Assigned to: ${occupant.name}"), fontSize = 10.sp, color = Color(0xFFD97706))
                                        }
                                    },
                                    onClick = {
                                        homeroomDropdownExpanded = false
                                        selectedHomeroomClassId = cls.id
                                        validationError = null
                                    }
                                )
                            }
                        }
                    }
                }

                validationError?.let { Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmedName = name.trim()
                    when {
                        trimmedName.isBlank() -> validationError = SimlabStrings.pick(lang, "Nama lengkap wajib diisi.", "Full name is required.")
                        personnelType == PersonnelType.GURU && selectedSubjectIds.isEmpty() -> validationError = SimlabStrings.pick(lang, "Guru wajib mengampu minimal 1 Mata Pelajaran.", "Teacher must teach at least 1 subject.")
                        personnelType == PersonnelType.GURU -> onSave(PersonnelType.GURU, trimmedName, nip.trim(), selectedSubjectIds.toList(), selectedHomeroomClassId.ifBlank { null })
                        else -> onSave(PersonnelType.STAFF, trimmedName, nip.trim(), emptyList(), null)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_personnel")
            ) {
                Text(
                    if (isEdit) SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                    else SimlabStrings.pick(lang, "Simpan Data", "Save Data")
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}
