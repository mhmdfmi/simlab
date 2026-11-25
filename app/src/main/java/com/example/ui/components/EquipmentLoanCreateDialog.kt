package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Asset
import com.example.data.model.BorrowerType
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanItem
import com.example.data.model.LoanStatus
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun LoanDetailDialog(
    loan: EquipmentLoan,
    onDismiss: () -> Unit
) {
    val fullDateFormat = remember { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm 'WIB'", Locale.forLanguageTag("id-ID")) }

    val loanDateStr = loan.loanDate?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val dueDateStr = loan.dueDate?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val retDateStr = loan.returnedAt?.toDate()?.let { fullDateFormat.format(it) } ?: "Belum dikembalikan"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = TealLight)
                Text("Detail Peminjaman Alat", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(label = "ID Peminjaman", value = loan.id)
                DetailRow(label = "Laboratorium", value = loan.labName.ifBlank { loan.labId })
                DetailRow(label = "Peminjam", value = "${loan.borrowerName} (${loan.borrowerTypeEnum.displayName})")
                DetailRow(label = "Kelas / Tingkat", value = loan.borrowerClass)
                DetailRow(label = "Tanggal Pinjam", value = loanDateStr)
                DetailRow(label = "Rencana Kembali", value = dueDateStr)
                DetailRow(label = "Waktu Kembali", value = retDateStr)
                DetailRow(label = "Status", value = loan.loanStatus.displayName)
                DetailRow(label = "Petugas Pengesah", value = loan.approvedByName.ifBlank { "-" })

                Spacer(modifier = Modifier.height(4.dp))
                Text("Daftar Barang & Kondisi:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                loan.items.forEach { item ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                            .padding(8.dp)
                    ) {
                        Column {
                            Text(text = item.assetName, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Text(text = "Jumlah: ${item.quantity} unit", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(text = "Kondisi Keluar: ${item.conditionOut} • Kembali: ${item.conditionIn}", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                if (loan.notes.isNotBlank()) {
                    DetailRow(label = "Catatan", value = loan.notes)
                }

                ProofPhotoViewerCard(
                    proofPhotoBase64 = loan.proofPhotoBase64,
                    proofPhotoCapturedAt = loan.proofPhotoCapturedAt
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
fun CreateLoanDialog(
    labs: List<Lab>,
    defaultLabId: String,
    availableAssets: List<Asset>,
    userProfile: UserProfile?,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (EquipmentLoan) -> Unit
) {
    val labCodes = remember(labs) { labs.map { it.code }.distinct() }
    var selectedLabCode by remember {
        mutableStateOf(
            if (defaultLabId.isNotBlank() && labCodes.contains(defaultLabId)) defaultLabId else labCodes.firstOrNull().orEmpty()
        )
    }
    val labAssets = remember(availableAssets, selectedLabCode) {
        availableAssets.filter { it.labId.equals(selectedLabCode, ignoreCase = true) && it.availableStock > 0 }
    }
    val personnelOptions = remember(schoolPersonnel) { buildPersonnelDropdownOptions(schoolPersonnel) }
    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val scopedMajors = remember(schoolMajors, userProfile) {
        MultiMajorScopePolicy.selectableMajorsForFilter(schoolMajors, userProfile)
    }
    val classMajorOptions = remember(scopedClasses, scopedMajors) {
        buildClassMajorDropdownOptions(scopedClasses, scopedMajors)
    }

    var borrowerName by remember { mutableStateOf("") }
    var isOtherBorrowerName by remember { mutableStateOf(false) }
    var borrowerClass by remember { mutableStateOf("") }
    var isOtherBorrowerClass by remember { mutableStateOf(false) }
    var selectedAsset by remember(selectedLabCode, labAssets) { mutableStateOf(labAssets.firstOrNull()) }
    var quantityStr by remember { mutableStateOf("1") }
    var notes by remember { mutableStateOf("") }
    val initialBorrowMillis = remember { System.currentTimeMillis() }
    val initialReturnMillis = remember {
        Calendar.getInstance().apply {
            timeInMillis = initialBorrowMillis
            add(Calendar.DAY_OF_YEAR, 3)
        }.timeInMillis
    }
    var borrowTimeMillis by remember { mutableLongStateOf(initialBorrowMillis) }
    var returnTimeMillis by remember { mutableLongStateOf(initialReturnMillis) }
    var proofPhotoBase64 by remember { mutableStateOf("") }
    var proofPhotoCapturedAt by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catat Peminjaman Alat", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Laboratorium:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    labCodes.forEach { lCode ->
                        val labTitle = labs.firstOrNull { it.code == lCode }?.name ?: lCode
                        ConditionFilterChip(
                            label = labTitle,
                            isSelected = selectedLabCode == lCode,
                            onClick = {
                                selectedLabCode = lCode
                                selectedAsset = availableAssets.firstOrNull { it.labId.equals(lCode, ignoreCase = true) && it.availableStock > 0 }
                            }
                        )
                    }
                }

                ProofPhotoPickerCard(
                    proofPhotoBase64 = proofPhotoBase64,
                    proofPhotoCapturedAt = proofPhotoCapturedAt,
                    isRequired = true,
                    isEditMode = false,
                    onPhotoSelected = { b64, ts ->
                        proofPhotoBase64 = b64
                        proofPhotoCapturedAt = ts
                        validationError = null
                    }
                )

                MasterDropdownWithOther(
                    label = "Nama Siswa / Guru *",
                    options = personnelOptions,
                    selectedValue = borrowerName,
                    isOtherMode = isOtherBorrowerName,
                    onSelectOption = { opt ->
                        borrowerName = opt.value
                        isOtherBorrowerName = false
                        validationError = null
                    },
                    onSelectOther = {
                        isOtherBorrowerName = true
                        borrowerName = ""
                        validationError = null
                    },
                    onManualValueChange = {
                        borrowerName = it
                        validationError = null
                    },
                    manualInputLabel = "Ketik Nama Siswa / Peminjam Manual *",
                    manualInputPlaceholder = "mis. Ahmad Fauzan (Siswa)",
                    placeholderText = "Pilih Guru/Staff atau Lainnya untuk Siswa...",
                    emptyListHint = "Daftar Guru/Staff kosong — pilih Lainnya untuk input nama siswa",
                    dropdownTestTag = "dropdown_loan_borrower_name",
                    manualTestTag = "input_loan_borrower_name_other"
                )
                MasterDropdownWithOther(
                    label = "Kelas *",
                    options = classMajorOptions,
                    selectedValue = borrowerClass,
                    isOtherMode = isOtherBorrowerClass,
                    onSelectOption = { opt ->
                        borrowerClass = opt.value
                        isOtherBorrowerClass = false
                        validationError = null
                    },
                    onSelectOther = {
                        isOtherBorrowerClass = true
                        borrowerClass = ""
                        validationError = null
                    },
                    onManualValueChange = {
                        borrowerClass = it
                        validationError = null
                    },
                    manualInputLabel = "Ketik Kelas Manual *",
                    manualInputPlaceholder = "mis. XII A / Ruang Guru",
                    placeholderText = "Pilih Kelas / Jurusan...",
                    emptyListHint = "Daftar Kelas/Jurusan kosong — pilih Lainnya untuk input manual",
                    dropdownTestTag = "dropdown_loan_borrower_class",
                    manualTestTag = "input_loan_borrower_class_other"
                )

                if (labAssets.isNotEmpty()) {
                    Text(
                        text = "Pilih Alat yang Tersedia:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        labAssets.forEach { a ->
                            ConditionFilterChip(
                                label = "${a.name} (${a.availableStock})",
                                isSelected = selectedAsset?.id == a.id,
                                onClick = { selectedAsset = a }
                            )
                        }
                    }
                } else {
                    Text("Peringatan: Tidak ada alat dengan stok tersedia di laboratorium ini.", color = Color(0xFFEF4444), fontSize = 11.sp)
                }

                OutlinedTextField(
                    value = quantityStr,
                    onValueChange = { quantityStr = it },
                    label = { Text("Jumlah Unit") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                CalendarDateTimeRow(
                    sectionLabel = "Waktu Mulai Dipinjam",
                    timeInMillis = borrowTimeMillis,
                    onTimeChanged = { newBorrow ->
                        borrowTimeMillis = newBorrow
                        if (returnTimeMillis <= newBorrow) {
                            returnTimeMillis = newBorrow + (3L * 60L * 60L * 1000L)
                        }
                        validationError = null
                    }
                )

                CalendarDateTimeRow(
                    sectionLabel = "Rencana Dikembalikan",
                    timeInMillis = returnTimeMillis,
                    onTimeChanged = { newReturn ->
                        returnTimeMillis = newReturn
                        validationError = null
                    }
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(
                        "+3 Jam" to (3L * 3600_000L),
                        "+1 Hari" to (24L * 3600_000L),
                        "+3 Hari" to (3L * 24L * 3600_000L),
                        "+7 Hari" to (7L * 24L * 3600_000L)
                    ).forEach { (label, offsetMs) ->
                        ConditionFilterChip(
                            label = label,
                            isSelected = (returnTimeMillis - borrowTimeMillis) in (offsetMs - 60_000L)..(offsetMs + 60_000L),
                            onClick = {
                                returnTimeMillis = borrowTimeMillis + offsetMs
                                validationError = null
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Keperluan / Keterangan") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(
                        text = validationError!!,
                        color = Color(0xFFEF4444),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val asset = selectedAsset ?: return@Button
                    if (proofPhotoBase64.isBlank()) {
                        validationError = "Foto bukti orang yang meminjam wajib diambil/diunggah sebelum menyimpan."
                        return@Button
                    }
                    val trimmedBorrowerName = borrowerName.trim()
                    if (trimmedBorrowerName.isBlank()) {
                        validationError = if (isOtherBorrowerName) {
                            "Nama Siswa / Guru wajib diketik manual karena memilih opsi Lainnya."
                        } else {
                            "Nama Siswa / Guru wajib dipilih."
                        }
                        return@Button
                    }
                    val trimmedBorrowerClass = borrowerClass.trim()
                    if (trimmedBorrowerClass.isBlank()) {
                        validationError = if (isOtherBorrowerClass) {
                            "Kelas wajib diketik manual karena memilih opsi Lainnya."
                        } else {
                            "Kelas wajib dipilih."
                        }
                        return@Button
                    }
                    val qty = quantityStr.toIntOrNull()
                    if (qty == null || qty < 1 || qty > asset.availableStock) {
                        validationError = "Jumlah unit harus di antara 1 s.d. ${asset.availableStock} unit."
                        return@Button
                    }
                    if (returnTimeMillis <= borrowTimeMillis) {
                        validationError = "Waktu rencana pengembalian harus lebih akhir dari waktu mulai dipinjam."
                        return@Button
                    }

                    val labName = labs.firstOrNull { it.code == selectedLabCode }?.name ?: selectedLabCode
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(selectedLabCode, labs, userProfile)
                    val matchedTeacher = schoolPersonnel.any {
                        it.isTeacher && it.name.equals(trimmedBorrowerName, ignoreCase = true)
                    }

                    onSubmit(
                        EquipmentLoan(
                            labId = selectedLabCode,
                            labName = labName,
                            majorId = scopeMeta.majorId,
                            majorCode = scopeMeta.majorCode,
                            borrowerType = if (matchedTeacher) BorrowerType.TEACHER.code else BorrowerType.STUDENT.code,
                            borrowerName = trimmedBorrowerName,
                            borrowerClass = trimmedBorrowerClass,
                            loanDate = Timestamp(Date(borrowTimeMillis)),
                            dueDate = Timestamp(Date(returnTimeMillis)),
                            status = LoanStatus.BORROWED.code,
                            items = listOf(
                                LoanItem(
                                    assetId = asset.id,
                                    assetName = asset.name,
                                    quantity = qty,
                                    conditionOut = "Baik",
                                    conditionIn = "Baik"
                                )
                            ),
                            notes = notes.trim(),
                            proofPhotoBase64 = proofPhotoBase64,
                            proofPhotoCapturedAt = proofPhotoCapturedAt,
                            createdBy = userProfile?.id.orEmpty(),
                            createdByName = userProfile?.name ?: "Pengelola Lab",
                            approvedBy = userProfile?.id.orEmpty(),
                            approvedByName = userProfile?.name ?: "Pengelola Lab"
                        )
                    )
                },
                enabled = labCodes.isNotEmpty() && selectedAsset != null,
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Peminjaman")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
