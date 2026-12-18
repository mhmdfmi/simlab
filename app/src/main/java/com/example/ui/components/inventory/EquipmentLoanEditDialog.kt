package com.example.ui.components.inventory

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
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.access.UserProfile
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizedText
import com.google.firebase.Timestamp
import java.util.Date
import com.example.ui.components.shared.CalendarDateTimeRow
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.MasterDropdownWithOther
import com.example.ui.components.shared.ProofPhotoPickerCard
import com.example.ui.components.shared.buildClassMajorDropdownOptions
import com.example.ui.components.shared.buildPersonnelDropdownOptions
import com.example.ui.components.shared.resolveInitialOtherMode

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
    val lang = LocalAppLanguage.current
    val personnelOptions = remember(schoolPersonnel, lang) { buildPersonnelDropdownOptions(schoolPersonnel, lang) }
    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val scopedMajors = remember(schoolMajors, userProfile) {
        MultiMajorScopePolicy.selectableMajorsForFilter(schoolMajors, userProfile)
    }
    val classMajorOptions = remember(scopedClasses, scopedMajors, lang) {
        buildClassMajorDropdownOptions(scopedClasses, scopedMajors, lang)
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
        title = { Text(localizedText("Edit Peminjaman Alat", "Edit Equipment Loan"), fontWeight = FontWeight.Bold) },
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
                    label = localizedText("Nama Siswa / Guru *", "Student / Teacher Name *"),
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
                    manualInputLabel = localizedText("Ketik Nama Siswa / Peminjam Manual *", "Enter Student / Borrower Name Manually *"),
                    manualInputPlaceholder = localizedText("mis. Ahmad Fauzan (Siswa)", "e.g. Ahmad Fauzan (Student)"),
                    placeholderText = localizedText("Pilih Guru/Staf atau Lainnya untuk Siswa...", "Select Teacher/Staff or Other for Student..."),
                    dropdownTestTag = "dropdown_edit_loan_borrower_name",
                    manualTestTag = "input_edit_loan_borrower_name_other"
                )
                MasterDropdownWithOther(
                    label = localizedText("Kelas / Jurusan *", "Class / Major *"),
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
                    manualInputLabel = localizedText("Ketik Kelas / Jurusan Manual *", "Enter Class / Major Manually *"),
                    manualInputPlaceholder = localizedText("mis. XII A / Ruang Guru", "e.g. XII A / Teachers Room"),
                    placeholderText = localizedText("Pilih Kelas / Jurusan...", "Select Class / Major..."),
                    dropdownTestTag = "dropdown_edit_loan_borrower_class",
                    manualTestTag = "input_edit_loan_borrower_class_other"
                )

                CalendarDateTimeRow(
                    sectionLabel = localizedText("Waktu Mulai Dipinjam", "Loan Start Date & Time"),
                    timeInMillis = borrowTimeMillis,
                    onTimeChanged = {
                        borrowTimeMillis = it
                        validationError = null
                    }
                )

                CalendarDateTimeRow(
                    sectionLabel = localizedText("Rencana Dikembalikan", "Planned Return Date & Time"),
                    timeInMillis = returnTimeMillis,
                    onTimeChanged = {
                        returnTimeMillis = it
                        validationError = null
                    }
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(localizedText("Catatan / Keterangan", "Notes / Remarks")) },
                    modifier = Modifier.fillMaxWidth()
                )

                Text(localizedText("Status Peminjaman:", "Loan Status:"), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LoanStatus.entries.forEach { st ->
                        ConditionFilterChip(
                            label = st.labelFor(lang),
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
                            SimlabStrings.pick(
                                lang,
                                "Nama Siswa / Guru wajib diketik manual karena memilih opsi Lainnya.",
                                "Student / Teacher Name must be entered manually when Other is selected."
                            )
                        } else {
                            SimlabStrings.pick(lang, "Nama Siswa / Guru wajib dipilih.", "Student / Teacher Name must be selected.")
                        }
                        return@Button
                    }
                    val trimmedClass = borrowerClass.trim()
                    if (trimmedClass.isBlank()) {
                        validationError = if (isOtherBorrowerClass) {
                            SimlabStrings.pick(
                                lang,
                                "Kelas / Jurusan wajib diketik manual karena memilih opsi Lainnya.",
                                "Class / Major must be entered manually when Other is selected."
                            )
                        } else {
                            SimlabStrings.pick(lang, "Kelas / Jurusan wajib dipilih.", "Class / Major must be selected.")
                        }
                        return@Button
                    }
                    if (returnTimeMillis <= borrowTimeMillis) {
                        validationError = SimlabStrings.pick(
                            lang,
                            "Waktu rencana pengembalian harus lebih akhir dari waktu mulai dipinjam.",
                            "Planned return time must be later than loan start time."
                        )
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
                Text(localizedText("Simpan Perubahan", "Save Changes"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
