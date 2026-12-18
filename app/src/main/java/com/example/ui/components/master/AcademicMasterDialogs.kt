package com.example.ui.components.master

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolClassLetter
import com.example.data.model.shared.SchoolMajor
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import kotlinx.coroutines.launch
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.encodeSchoolLogoFromUri
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap

@Composable
internal fun AddEditClassDialog(
    initialClass: SchoolClass?,
    majors: List<SchoolMajor>,
    availableLetters: List<String>,
    onDismiss: () -> Unit,
    onSave: (gradeLevel: String, majorId: String, section: String) -> Unit
) {
    val lang = LocalAppLanguage.current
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
        title = {
            Text(
                if (isEdit) SimlabStrings.pick(lang, "Ubah Data Kelas", "Edit Class")
                else SimlabStrings.pick(lang, "Tambah Kelas Baru", "Add New Class"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(SimlabStrings.pick(lang, "Tingkat Kelas (X - XII):", "Grade Level (X - XII):"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SchoolClass.GRADE_LEVELS.forEach { g ->
                        ConditionFilterChip(label = g, isSelected = gradeLevel == g, onClick = { gradeLevel = g; validationError = null })
                    }
                }
                Text(SimlabStrings.pick(lang, "Jurusan Kompetensi Keahlian:", "Major / Vocational Program:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                if (majors.isEmpty()) {
                    Text(
                        SimlabStrings.pick(
                            lang,
                            "Belum ada data Jurusan. Tambahkan jurusan terlebih dahulu di tab Jurusan.",
                            "No majors yet. Add a major first in the Majors tab."
                        ),
                        fontSize = 11.sp,
                        color = Color(0xFFEF4444)
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        majors.forEach { major ->
                            ConditionFilterChip(label = major.code, isSelected = majorId == major.id, onClick = { majorId = major.id; validationError = null })
                        }
                    }
                    selectedMajor?.let { Text(it.name, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Text(SimlabStrings.pick(lang, "Tingkatan Letter / Rombel:", "Section / Letter:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                        Text(SimlabStrings.pick(lang, "Format Nama Kelas Hasil:", "Resulting Class Name:"), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(previewName, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TealDark)
                    }
                }
                validationError?.let { Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (majorId.isBlank() || selectedMajor == null) {
                        validationError = SimlabStrings.pick(lang, "Jurusan wajib dipilih.", "Major must be selected.")
                    } else {
                        onSave(gradeLevel, majorId, section)
                    }
                },
                enabled = majors.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_class")
            ) {
                Text(
                    if (isEdit) SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                    else SimlabStrings.pick(lang, "Simpan Kelas", "Save Class")
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}

@Composable
internal fun AddEditMajorDialog(
    initialMajor: SchoolMajor?,
    onDismiss: () -> Unit,
    onSave: (code: String, name: String, description: String, logoBase64: String) -> Unit
) {
    val context = LocalContext.current
    val lang = LocalAppLanguage.current
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf(initialMajor?.code ?: "") }
    var name by remember { mutableStateOf(initialMajor?.name ?: "") }
    var description by remember { mutableStateOf(initialMajor?.description ?: "") }
    var logoBase64 by remember { mutableStateOf(initialMajor?.logoBase64 ?: "") }
    var isProcessingLogo by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val isEdit = initialMajor != null

    val logoBitmap = rememberAsyncBase64ImageBitmap(logoBase64)
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isProcessingLogo = true
        validationError = null
        scope.launch {
            encodeSchoolLogoFromUri(
                context = context,
                uri = uri,
                maxDimensionPx = 384,
                maxBase64Chars = 200_000
            ).onSuccess { encoded ->
                logoBase64 = encoded
            }.onFailure { err ->
                validationError = SimlabStrings.localizeMessage(
                    err.message,
                    lang,
                    "Gagal memproses logo jurusan.",
                    "Failed to process major logo."
                )
            }
            isProcessingLogo = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isEdit) SimlabStrings.pick(lang, "Ubah Data Jurusan", "Edit Major")
                else SimlabStrings.pick(lang, "Tambah Jurusan Baru", "Add New Major"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase().replace(" ", ""); validationError = null },
                    label = { Text(SimlabStrings.pick(lang, "Kode Jurusan *", "Major Code *")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. TKJ, TKR, TOI, ANIMASI", "e.g., TKJ, TKR, TOI, ANIMATION")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_major_code")
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; validationError = null },
                    label = { Text(SimlabStrings.pick(lang, "Nama Lengkap Jurusan *", "Full Major Name *")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Teknik Kendaraan Ringan", "e.g., Computer & Network Engineering")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_major_name")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Deskripsi (Opsional)", "Description (Optional)")) },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("input_major_desc")
                )

                // Logo Jurusan (Opsional -> muncul di pojok kanan atas kop laporan)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Logo Jurusan (Opsional)",
                            "Major Logo (Optional)"
                        ),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = SimlabStrings.pick(
                            lang,
                            "Ditampilkan di pojok kanan atas kop surat dokumen resmi sejajar dengan logo SMK.",
                            "Displayed at the top-right corner of official report letterheads aligned with the school logo."
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isProcessingLogo -> CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                logoBitmap != null -> Image(
                                    bitmap = logoBitmap,
                                    contentDescription = SimlabStrings.pick(lang, "Pratinjau Logo Jurusan", "Major Logo Preview"),
                                    modifier = Modifier.size(50.dp),
                                    contentScale = ContentScale.Fit
                                )
                                else -> Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                enabled = !isProcessingLogo,
                                onClick = {
                                    logoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_upload_major_logo")
                            ) {
                                Icon(Icons.Default.Upload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (logoBase64.isBlank()) {
                                        SimlabStrings.pick(lang, "Unggah Logo", "Upload Logo")
                                    } else {
                                        SimlabStrings.pick(lang, "Ganti Logo", "Change Logo")
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (logoBase64.isNotBlank()) {
                                TextButton(
                                    enabled = !isProcessingLogo,
                                    onClick = { logoBase64 = "" },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_remove_major_logo")
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = SimlabStrings.pick(lang, "Hapus Logo", "Remove Logo"),
                                        color = Color(0xFFEF4444),
                                        fontSize = 11.5.sp
                                    )
                                }
                            }
                        }
                    }
                }

                validationError?.let { Text(it, color = Color(0xFFEF4444), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
            }
        },
        confirmButton = {
            Button(
                enabled = !isProcessingLogo,
                onClick = {
                    val normCode = code.trim().uppercase()
                    val normName = name.trim()
                    when {
                        normCode.isBlank() -> validationError = SimlabStrings.pick(lang, "Kode jurusan wajib diisi (tanpa spasi).", "Major code is required (no spaces).")
                        normName.isBlank() -> validationError = SimlabStrings.pick(lang, "Nama lengkap jurusan wajib diisi.", "Full major name is required.")
                        else -> onSave(normCode, normName, description.trim(), logoBase64)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_major")
            ) {
                Text(
                    if (isEdit) SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                    else SimlabStrings.pick(lang, "Simpan Jurusan", "Save Major")
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}

@Composable
internal fun AddEditClassLetterDialog(
    initialLetter: SchoolClassLetter?,
    suggestedOrder: Int,
    onDismiss: () -> Unit,
    onSave: (letter: String, order: Int, description: String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val isEdit = initialLetter != null
    var letter by remember { mutableStateOf(initialLetter?.letter ?: "") }
    var orderText by remember { mutableStateOf((initialLetter?.order ?: suggestedOrder).toString()) }
    var description by remember { mutableStateOf(initialLetter?.description ?: "") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isEdit) SimlabStrings.pick(lang, "Ubah Tingkatan Letter '${initialLetter?.letter}'", "Edit Section Letter '${initialLetter?.letter}'")
                else SimlabStrings.pick(lang, "Tambah Tingkatan Letter", "Add Section Letter"),
                fontWeight = FontWeight.Bold
            )
        },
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
                    label = { Text(SimlabStrings.pick(lang, "Kode Tingkatan Letter *", "Section Letter Code *")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. D, E, F", "e.g., D, E, F")) },
                    supportingText = {
                        Text(
                            if (isEdit) {
                                SimlabStrings.pick(lang, "Kode letter tidak dapat diubah agar relasi kelas konsisten.", "Section letter code cannot be changed to preserve class links.")
                            } else {
                                SimlabStrings.pick(lang, "1-5 huruf/angka kapital tanpa spasi.", "1-5 uppercase letters/digits without spaces.")
                            },
                            fontSize = 10.sp
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_letter_code")
                )
                OutlinedTextField(
                    value = orderText,
                    onValueChange = { orderText = it.filter { c -> c.isDigit() }.take(3); validationError = null },
                    label = { Text(SimlabStrings.pick(lang, "Urutan Tampil *", "Display Order *")) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_letter_order")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(SimlabStrings.pick(lang, "Keterangan (Opsional)", "Description (Optional)")) },
                    placeholder = { Text(SimlabStrings.pick(lang, "mis. Paralel / Rombel D", "e.g., Parallel / Section D")) },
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
                        !SchoolClassLetter.LETTER_REGEX.matches(normLetter) ->
                            validationError = SimlabStrings.pick(lang, "Kode tingkatan letter harus 1-5 huruf/angka.", "Section letter code must be 1-5 letters/digits.")
                        orderInt == null || orderInt !in 1..999 ->
                            validationError = SimlabStrings.pick(lang, "Urutan tampil wajib angka 1 sampai 999.", "Display order must be between 1 and 999.")
                        else -> onSave(normLetter, orderInt, description.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark),
                modifier = Modifier.testTag("btn_save_letter")
            ) {
                Text(
                    if (isEdit) SimlabStrings.pick(lang, "Simpan Perubahan", "Save Changes")
                    else SimlabStrings.pick(lang, "Simpan Letter", "Save Section")
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) } }
    )
}
