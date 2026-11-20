package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolClassLetter
import com.example.data.model.SchoolMajor
import com.example.ui.theme.TealDark

@Composable
internal fun AddEditClassDialog(
    initialClass: SchoolClass?,
    majors: List<SchoolMajor>,
    availableLetters: List<String>,
    onDismiss: () -> Unit,
    onSave: (gradeLevel: String, majorId: String, section: String) -> Unit
) {
    val sectionOptions = remember(availableLetters, initialClass?.section) {
        val base = availableLetters.ifEmpty { SchoolClass.DEFAULT_SECTIONS }
        val initSec = initialClass?.section?.trim()?.uppercase().orEmpty()
        if (initSec.isNotBlank() && initSec !in base) base + initSec else base
    }
    var gradeLevel by remember { mutableStateOf(initialClass?.gradeLevel ?: "X") }
    var majorId by remember { mutableStateOf(initialClass?.majorId ?: (majors.firstOrNull()?.id ?: "")) }
    var section by remember { mutableStateOf(initialClass?.section ?: (sectionOptions.firstOrNull() ?: "A")) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val selectedMajor = majors.firstOrNull { it.id == majorId }
    val previewName = if (selectedMajor != null) SchoolClass.formatClassName(gradeLevel, selectedMajor.code, section) else "-"
    val isEdit = initialClass != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Ubah Data Kelas" else "Tambah Kelas Baru", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Tingkat Kelas (X - XII):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SchoolClass.GRADE_LEVELS.forEach { g ->
                        ConditionFilterChip(label = g, isSelected = gradeLevel == g, onClick = { gradeLevel = g; validationError = null })
                    }
                }
                Text("Jurusan Kompetensi Keahlian:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (majors.isEmpty()) {
                    Text("Belum ada data Jurusan. Tambahkan jurusan terlebih dahulu di tab Jurusan.", fontSize = 11.sp, color = Color(0xFFEF4444))
                } else {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        majors.forEach { major ->
                            ConditionFilterChip(label = major.code, isSelected = majorId == major.id, onClick = { majorId = major.id; validationError = null })
                        }
                    }
                    selectedMajor?.let { Text(it.name, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Text("Tingkatan Letter / Rombel:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    sectionOptions.forEach { sec ->
                        ConditionFilterChip(label = sec, isSelected = section.equals(sec, ignoreCase = true), onClick = { section = sec; validationError = null })
                    }
                }
                Box(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(TealDark.copy(alpha = 0.1f)).border(1.dp, TealDark.copy(alpha = 0.3f), RoundedCornerShape(10.dp)).padding(10.dp)
                ) {
                    Column {
                        Text("Format Nama Kelas Hasil:", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(previewName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TealDark)
                    }
                }
                validationError?.let { Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (majorId.isBlank() || selectedMajor == null) validationError = "Jurusan wajib dipilih."
                    else onSave(gradeLevel, majorId, section)
                },
                enabled = majors.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_class")
            ) {
                Text(if (isEdit) "Simpan Perubahan" else "Simpan Kelas")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
internal fun AddEditMajorDialog(
    initialMajor: SchoolMajor?,
    onDismiss: () -> Unit,
    onSave: (code: String, name: String, description: String) -> Unit
) {
    var code by remember { mutableStateOf(initialMajor?.code ?: "") }
    var name by remember { mutableStateOf(initialMajor?.name ?: "") }
    var description by remember { mutableStateOf(initialMajor?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }
    val isEdit = initialMajor != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Ubah Data Jurusan" else "Tambah Jurusan Baru", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().replace(" ", ""); validationError = null },
                    label = { Text("Kode Jurusan *") },
                    placeholder = { Text("mis. TKJ, TKR, TOI, ANIMASI") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_major_code")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text("Nama Lengkap Jurusan *") },
                    placeholder = { Text("mis. Teknik Kendaraan Ringan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_major_name")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Deskripsi (Opsional)") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("input_major_desc")
                )
                validationError?.let { Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normCode = code.trim().uppercase()
                    val normName = name.trim()
                    when {
                        normCode.isBlank() -> validationError = "Kode jurusan wajib diisi (tanpa spasi)."
                        normName.isBlank() -> validationError = "Nama lengkap jurusan wajib diisi."
                        else -> onSave(normCode, normName, description.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_major")
            ) {
                Text(if (isEdit) "Simpan Perubahan" else "Simpan Jurusan")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}

@Composable
internal fun AddEditClassLetterDialog(
    initialLetter: SchoolClassLetter?,
    suggestedOrder: Int,
    onDismiss: () -> Unit,
    onSave: (letter: String, order: Int, description: String) -> Unit
) {
    val isEdit = initialLetter != null
    var letter by remember { mutableStateOf(initialLetter?.letter ?: "") }
    var orderText by remember { mutableStateOf((initialLetter?.order ?: suggestedOrder).toString()) }
    var description by remember { mutableStateOf(initialLetter?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEdit) "Ubah Tingkatan Letter '${initialLetter?.letter}'" else "Tambah Tingkatan Letter", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = letter,
                    onValueChange = { raw ->
                        if (!isEdit) {
                            val norm = SchoolClassLetter.normalize(raw).take(5)
                            letter = norm
                            if (norm.isNotBlank()) orderText = SchoolClassLetter.defaultOrderFor(norm).toString()
                            validationError = null
                        }
                    },
                    readOnly = isEdit,
                    enabled = !isEdit,
                    label = { Text("Kode Tingkatan Letter *") },
                    placeholder = { Text("mis. D, E, F") },
                    supportingText = {
                        Text(if (isEdit) "Kode letter tidak dapat diubah agar relasi kelas konsisten." else "1-5 huruf/angka kapital tanpa spasi.", fontSize = 10.sp)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_letter_code")
                )
                OutlinedTextField(
                    value = orderText,
                    onValueChange = { orderText = it.filter { c -> c.isDigit() }.take(3); validationError = null },
                    label = { Text("Urutan Tampil *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_letter_order")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Keterangan (Opsional)") },
                    placeholder = { Text("mis. Paralel / Rombel D") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_letter_desc")
                )
                validationError?.let { Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normLetter = SchoolClassLetter.normalize(letter)
                    val orderInt = orderText.toIntOrNull()
                    when {
                        !SchoolClassLetter.LETTER_REGEX.matches(normLetter) -> validationError = "Kode tingkatan letter harus 1-5 huruf/angka."
                        orderInt == null || orderInt !in 1..999 -> validationError = "Urutan tampil wajib angka 1 sampai 999."
                        else -> onSave(normLetter, orderInt, description.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_letter")
            ) {
                Text(if (isEdit) "Simpan Perubahan" else "Simpan Letter")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
