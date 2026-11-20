package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.EquipmentLoan
import com.example.data.model.Lab
import com.example.data.model.LoanStatus
import com.example.data.model.SchoolClass
import com.example.data.model.SchoolMajor
import com.example.data.model.SchoolPersonnel
import com.example.data.model.UserProfile
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.TealDark
import com.google.firebase.Timestamp
import java.util.Date

@Composable
fun EditLoanDialog(
    loan: EquipmentLoan,
    labs: List<Lab>,
    userProfile: UserProfile? = null,
    schoolPersonnel: List<SchoolPersonnel> = emptyList(),
    schoolClasses: List<SchoolClass> = emptyList(),
    schoolMajors: List<SchoolMajor> = emptyList(),
    onDismiss: () -> Unit,
    onSubmit: (EquipmentLoan) -> Unit
) {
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

    var borrowerName by remember { mutableStateOf(loan.borrowerName) }
    var isOtherBorrowerName by remember { mutableStateOf(resolveInitialOtherMode(loan.borrowerName, personnelOptions)) }
    var borrowerClass by remember { mutableStateOf(loan.borrowerClass) }
    var isOtherBorrowerClass by remember { mutableStateOf(resolveInitialOtherMode(loan.borrowerClass, classMajorOptions)) }
    var notes by remember { mutableStateOf(loan.notes) }
    var selectedStatus by remember { mutableStateOf(loan.status) }
    var borrowTimeMillis by remember { mutableLongStateOf(loan.loanDate?.toDate()?.time ?: System.currentTimeMillis()) }
    var returnTimeMillis by remember {
        mutableLongStateOf(loan.dueDate?.toDate()?.time ?: (System.currentTimeMillis() + 3L * 24L * 3600_000L))
    }
    var proofPhotoBase64 by remember { mutableStateOf(loan.proofPhotoBase64) }
    var proofPhotoCapturedAt by remember { mutableStateOf(loan.proofPhotoCapturedAt) }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Peminjaman Alat", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ProofPhotoPickerCard(
                    proofPhotoBase64 = proofPhotoBase64,
                    proofPhotoCapturedAt = proofPhotoCapturedAt,
                    isRequired = false,
                    isEditMode = true,
                    onPhotoSelected = { b64, ts ->
                        proofPhotoBase64 = b64
                        proofPhotoCapturedAt = ts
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
                    dropdownTestTag = "dropdown_edit_loan_borrower_name",
                    manualTestTag = "input_edit_loan_borrower_name_other"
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
                    dropdownTestTag = "dropdown_edit_loan_borrower_class",
                    manualTestTag = "input_edit_loan_borrower_class_other"
                )

                CalendarDateTimeRow(
                    sectionLabel = "Waktu Mulai Dipinjam",
                    timeInMillis = borrowTimeMillis,
                    onTimeChanged = {
                        borrowTimeMillis = it
                        validationError = null
                    }
                )

                CalendarDateTimeRow(
                    sectionLabel = "Rencana Dikembalikan",
                    timeInMillis = returnTimeMillis,
                    onTimeChanged = {
                        returnTimeMillis = it
                        validationError = null
                    }
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan / Keterangan") },
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Status Peminjaman:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoanStatus.entries.forEach { st ->
                        ConditionFilterChip(
                            label = st.displayName,
                            isSelected = selectedStatus == st.code,
                            onClick = { selectedStatus = st.code }
                        )
                    }
                }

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
                    val trimmedName = borrowerName.trim()
                    if (trimmedName.isBlank()) {
                        validationError = if (isOtherBorrowerName) {
                            "Nama Siswa / Guru wajib diketik manual karena memilih opsi Lainnya."
                        } else {
                            "Nama Siswa / Guru wajib dipilih."
                        }
                        return@Button
                    }
                    val trimmedClass = borrowerClass.trim()
                    if (trimmedClass.isBlank()) {
                        validationError = if (isOtherBorrowerClass) {
                            "Kelas wajib diketik manual karena memilih opsi Lainnya."
                        } else {
                            "Kelas wajib dipilih."
                        }
                        return@Button
                    }
                    if (returnTimeMillis <= borrowTimeMillis) {
                        validationError = "Waktu rencana pengembalian harus lebih akhir dari waktu mulai dipinjam."
                        return@Button
                    }
                    val scopeMeta = MultiMajorScopePolicy.resolveRecordScopeMetadata(loan.labId, labs, userProfile)
                    onSubmit(
                        loan.copy(
                            majorId = loan.majorId.ifBlank { scopeMeta.majorId },
                            majorCode = loan.majorCode.ifBlank { scopeMeta.majorCode },
                            borrowerName = trimmedName,
                            borrowerClass = trimmedClass,
                            loanDate = Timestamp(Date(borrowTimeMillis)),
                            dueDate = Timestamp(Date(returnTimeMillis)),
                            notes = notes.trim(),
                            status = selectedStatus,
                            proofPhotoBase64 = proofPhotoBase64.ifBlank { loan.proofPhotoBase64 },
                            proofPhotoCapturedAt = proofPhotoCapturedAt.ifBlank { loan.proofPhotoCapturedAt }
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
