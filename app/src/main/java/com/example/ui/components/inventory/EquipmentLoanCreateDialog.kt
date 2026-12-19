package com.example.ui.components.inventory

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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.inventory.Asset
import com.example.data.model.booking.BorrowerType
import com.example.data.model.inventory.EquipmentLoan
import com.example.data.model.shared.Lab
import com.example.data.model.inventory.LoanItem
import com.example.data.model.inventory.LoanStatus
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.access.UserProfile
import com.example.domain.inventory.AssetStockPolicy
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.domain.shared.SchoolCalendarResolver
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizeConditionString
import com.example.ui.theme.localizedText
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import com.example.ui.components.shared.CalendarDateTimeRow
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.MasterDropdownWithOther
import com.example.ui.components.shared.ProofPhotoPickerCard
import com.example.ui.components.shared.ProofPhotoViewerCard
import com.example.ui.components.shared.buildClassMajorDropdownOptions
import com.example.ui.components.shared.buildPersonnelDropdownOptions

@Composable
fun LoanDetailDialog(
    loan: EquipmentLoan,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    val locale = if (lang == AppLanguage.ENGLISH) Locale.US else Locale.forLanguageTag("id-ID")
    val fullDateFormat = remember(lang) { SimpleDateFormat("EEEE, dd MMMM yyyy • HH:mm 'WIB'", locale) }

    val loanDateStr = loan.loanDate?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val dueDateStr = loan.dueDate?.toDate()?.let { fullDateFormat.format(it) } ?: "-"
    val retDateStr = loan.returnedAt?.toDate()?.let { fullDateFormat.format(it) }
        ?: localizedText("Belum dikembalikan", "Not yet returned")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = TealLight)
                Text(localizedText("Detail Peminjaman Alat", "Equipment Loan Details"), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DetailRow(label = localizedText("ID Peminjaman", "Loan ID"), value = loan.id)
                DetailRow(label = SimlabStrings.labRoom(lang), value = loan.labName.ifBlank { loan.labId })
                DetailRow(
                    label = localizedText("Peminjam", "Borrower"),
                    value = "${loan.borrowerName} (${loan.borrowerTypeEnum.labelFor(lang)})"
                )
                DetailRow(label = localizedText("Kelas / Jurusan", "Class / Major"), value = loan.borrowerClass)
                DetailRow(label = localizedText("Tanggal Pinjam", "Loan Date"), value = loanDateStr)
                DetailRow(label = localizedText("Rencana Kembali", "Due Date"), value = dueDateStr)
                DetailRow(label = localizedText("Waktu Kembali", "Returned At"), value = retDateStr)
                DetailRow(label = "Status", value = loan.loanStatus.labelFor(lang))
                DetailRow(label = localizedText("Petugas Pengesah", "Approved By"), value = loan.approvedByName.ifBlank { "-" })

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    localizedText("Daftar Aset & Kondisi:", "Asset & Condition List:"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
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
                            Text(
                                text = localizedText(
                                    "Jumlah: ${SimlabStrings.unitCount(item.quantity, lang)}",
                                    "Quantity: ${SimlabStrings.unitCount(item.quantity, lang)}"
                                ),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = localizedText(
                                    "Kondisi Keluar: ${localizeConditionString(item.conditionOut, lang)} • Kembali: ${localizeConditionString(item.conditionIn, lang)}",
                                    "Condition Out: ${localizeConditionString(item.conditionOut, lang)} • In: ${localizeConditionString(item.conditionIn, lang)}"
                                ),
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                if (loan.notes.isNotBlank()) {
                    DetailRow(label = localizedText("Catatan", "Notes"), value = loan.notes)
                }

                ProofPhotoViewerCard(
                    proofPhotoBase64 = loan.proofPhotoBase64,
                    proofPhotoCapturedAt = loan.proofPhotoCapturedAt
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.close(lang)) }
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
    initialAsset: Asset? = null,
    operationalPolicy: SystemOperationalPolicy = SystemOperationalPolicy(),
    onDismiss: () -> Unit,
    onSubmit: (EquipmentLoan) -> Unit
) {
    val lang = LocalAppLanguage.current
    val labCodes = remember(labs) { labs.map { it.code }.distinct() }
    var selectedLabCode by rememberSaveable(initialAsset?.labId, defaultLabId, labCodes) {
        val preferredLab = initialAsset?.labId?.takeIf { it in labCodes }
            ?: defaultLabId.takeIf { it.isNotBlank() && it in labCodes }
            ?: labCodes.firstOrNull().orEmpty()
        mutableStateOf(preferredLab)
    }
    val labAssets = remember(availableAssets, selectedLabCode) {
        availableAssets.filter {
            it.labId.equals(selectedLabCode, ignoreCase = true) &&
                AssetStockPolicy.isActuallyAvailable(it)
        }
    }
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

    var borrowerName by rememberSaveable { mutableStateOf("") }
    var isOtherBorrowerName by rememberSaveable { mutableStateOf(false) }
    var borrowerClass by rememberSaveable { mutableStateOf("") }
    var isOtherBorrowerClass by rememberSaveable { mutableStateOf(false) }
    var selectedAsset by remember(selectedLabCode, labAssets, initialAsset) {
        val preselected = initialAsset?.let { target ->
            labAssets.firstOrNull { it.id == target.id || it.code == target.code }
        }
        mutableStateOf(preselected ?: labAssets.firstOrNull())
    }
    var quantityStr by rememberSaveable { mutableStateOf("1") }
    var notes by rememberSaveable { mutableStateOf("") }
    val initialBorrowMillis = rememberSaveable { System.currentTimeMillis() }
    val defaultDays = remember(operationalPolicy.maxLoanDurationDays) {
        operationalPolicy.maxLoanDurationDays.coerceIn(1, 3)
    }
    val initialReturnMillis = rememberSaveable(defaultDays, initialBorrowMillis) {
        Calendar.getInstance().apply {
            timeInMillis = initialBorrowMillis
            add(Calendar.DAY_OF_YEAR, defaultDays)
        }.timeInMillis
    }
    var borrowTimeMillis by rememberSaveable { mutableLongStateOf(initialBorrowMillis) }
    var returnTimeMillis by rememberSaveable { mutableLongStateOf(initialReturnMillis) }
    var proofPhotoBase64 by remember { mutableStateOf("") }
    var proofPhotoCapturedAt by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedText("Catat Peminjaman Alat", "Record Equipment Loan"), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("${SimlabStrings.labRoom(lang)}:", fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
                                selectedAsset = availableAssets.firstOrNull {
                                    it.labId.equals(lCode, ignoreCase = true) &&
                                        AssetStockPolicy.isActuallyAvailable(it)
                                }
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
                    emptyListHint = localizedText(
                        "Daftar Guru/Staf kosong — pilih Lainnya untuk input nama siswa",
                        "Teacher/Staff list is empty — choose Other to enter student name"
                    ),
                    dropdownTestTag = "dropdown_loan_borrower_name",
                    manualTestTag = "input_loan_borrower_name_other"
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
                    emptyListHint = localizedText(
                        "Daftar Kelas/Jurusan kosong — pilih Lainnya untuk input manual",
                        "Class/Major list is empty — choose Other for manual input"
                    ),
                    dropdownTestTag = "dropdown_loan_borrower_class",
                    manualTestTag = "input_loan_borrower_class_other"
                )

                if (labAssets.isNotEmpty()) {
                    Text(
                        text = localizedText("Pilih Aset yang Tersedia:", "Select Available Asset:"),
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
                            val avail = AssetStockPolicy.effectiveAvailableStock(a)
                            ConditionFilterChip(
                                label = "${a.name} ($avail)",
                                isSelected = selectedAsset?.id == a.id,
                                onClick = { selectedAsset = a }
                            )
                        }
                    }
                } else {
                    Text(
                        localizedText(
                            "Peringatan: Tidak ada aset dengan stok tersedia di ruang lab ini.",
                            "Warning: No assets with available stock in this lab room."
                        ),
                        color = Color(0xFFEF4444),
                        fontSize = 11.sp
                    )
                }

                OutlinedTextField(
                    value = quantityStr,
                    onValueChange = { quantityStr = it },
                    label = { Text(localizedText("Jumlah Unit", "Unit Quantity")) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                CalendarDateTimeRow(
                    sectionLabel = localizedText("Waktu Mulai Dipinjam", "Loan Start Date & Time"),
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
                    sectionLabel = localizedText("Rencana Dikembalikan", "Planned Return Date & Time"),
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
                        localizedText("+3 Jam", "+3 Hours") to (3L * 3600_000L),
                        localizedText("+1 Hari", "+1 Day") to (24L * 3600_000L),
                        localizedText("+3 Hari", "+3 Days") to (3L * 24L * 3600_000L),
                        localizedText("+7 Hari", "+7 Days") to (7L * 24L * 3600_000L)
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
                    label = { Text(localizedText("Keperluan / Keterangan", "Purpose / Notes")) },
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
                        validationError = SimlabStrings.pick(
                            lang,
                            "Foto bukti orang yang meminjam wajib diambil/diunggah sebelum menyimpan.",
                            "Borrower proof photo must be captured or uploaded before saving."
                        )
                        return@Button
                    }
                    val trimmedBorrowerName = borrowerName.trim()
                    if (trimmedBorrowerName.isBlank()) {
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
                    val trimmedBorrowerClass = borrowerClass.trim()
                    if (trimmedBorrowerClass.isBlank()) {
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
                    val maxAvail = AssetStockPolicy.effectiveAvailableStock(asset)
                    val qty = quantityStr.toIntOrNull()
                    if (qty == null || qty < 1 || qty > maxAvail) {
                        validationError = SimlabStrings.pick(
                            lang,
                            "Jumlah unit harus di antara 1 s.d. $maxAvail unit.",
                            "Unit quantity must be between 1 and $maxAvail units."
                        )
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
                    val maxDays = operationalPolicy.maxLoanDurationDays.coerceIn(1, 30)
                    val durationMs = returnTimeMillis - borrowTimeMillis
                    if (durationMs > maxDays.toLong() * 86_400_000L) {
                        validationError = SimlabStrings.pick(
                            lang,
                            "Durasi peminjaman melebihi batas kebijakan sistem ($maxDays hari).",
                            "Loan duration exceeds system policy limit ($maxDays days)."
                        )
                        return@Button
                    }
                    val isoFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
                    val borrowIso = isoFmt.format(Date(borrowTimeMillis))
                    val returnIso = isoFmt.format(Date(returnTimeMillis))
                    val borrowResolved = SchoolCalendarResolver.resolveDay(
                        isoDate = borrowIso,
                        policy = operationalPolicy,
                        labId = selectedLabCode
                    )
                    val returnResolved = SchoolCalendarResolver.resolveDay(
                        isoDate = returnIso,
                        policy = operationalPolicy,
                        labId = selectedLabCode
                    )
                    val blockedDay = when {
                        borrowResolved.blocksOperations -> borrowResolved
                        returnResolved.blocksOperations -> returnResolved
                        else -> null
                    }
                    if (blockedDay != null) {
                        val holidayName = blockedDay.primaryTitle(lang).ifBlank { blockedDay.isoDate }
                        validationError = SimlabStrings.pick(
                            lang,
                            "Tanggal peminjaman atau kembali jatuh pada Hari Libur Penuh ($holidayName • ${blockedDay.isoDate}).",
                            "Loan or return date falls on a Full Holiday ($holidayName • ${blockedDay.isoDate})."
                        )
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
                Text(localizedText("Simpan Peminjaman", "Save Loan"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
