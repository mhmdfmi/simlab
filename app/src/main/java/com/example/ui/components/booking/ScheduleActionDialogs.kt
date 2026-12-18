package com.example.ui.components.booking

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.booking.LabBooking
import com.example.data.model.shared.SchoolClass
import com.example.data.model.access.UserProfile
import com.example.domain.shared.MultiMajorScopePolicy
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.labelFor
import com.example.ui.theme.localizeDayName
import com.example.ui.theme.localizedText
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.DropdownOptionItem
import com.example.ui.components.shared.MasterDropdownWithOther
import com.example.ui.components.shared.resolveInitialOtherMode

@Composable
fun ScheduleDetailDialog(
    booking: LabBooking,
    onDismiss: () -> Unit
) {
    val lang = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(localizedText("Rincian Jadwal Ruang Lab", "Lab Room Schedule Details"), fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val labLabel = when {
                    booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE ->
                        localizedText("Semua Ruang Lab Jurusan ${booking.majorCode}", "All ${booking.majorCode} Lab Rooms")
                    booking.labId == "ALL" || booking.applyToAllLabs -> SimlabStrings.allLabRooms(lang)
                    else -> booking.labName.ifBlank { booking.labId }
                }
                DetailRow(label = SimlabStrings.labRoom(lang), value = labLabel)
                DetailRow(
                    label = localizedText("Tipe Jadwal", "Schedule Type"),
                    value = when {
                        booking.isKbmSchedule() -> localizedText("KBM Tetap Mingguan", "Weekly Regular Class")
                        booking.isFullDay -> localizedText("Kegiatan Sehari Penuh (Timpa KBM)", "Full-Day Activity (Overrides Class)")
                        booking.overrideKbm -> localizedText("Kegiatan Khusus (Kurangi KBM Tetap)", "Special Activity (Reduces Regular Class)")
                        else -> localizedText("Peminjaman Lab / Praktikum Harian", "Daily Lab Booking / Practicum")
                    }
                )
                if (booking.dateString.isNotBlank()) {
                    DetailRow(label = localizedText("Tanggal", "Date"), value = "${booking.dateString} (${localizeDayName(booking.dayOfWeek, lang)})")
                } else {
                    DetailRow(label = localizedText("Hari", "Day"), value = booking.dayOfWeek.ifBlank { "-" }.let { localizeDayName(it, lang) })
                }
                DetailRow(label = localizedText("Jam / Sesi", "Time / Session"), value = booking.lessonHour.ifBlank { "-" })
                if (booking.transitionMinutes > 0) {
                    DetailRow(
                        label = localizedText("Jeda Transisi", "Transition Buffer"),
                        value = localizedText("${booking.transitionMinutes} Menit pasca kegiatan", "${booking.transitionMinutes} Minutes after activity")
                    )
                }
                DetailRow(label = localizedText("Mata Pelajaran / Kegiatan", "Subject / Activity"), value = booking.subjectName.ifBlank { booking.purpose })
                DetailRow(label = localizedText("Guru / Penanggung Jawab", "Teacher / Person in Charge"), value = booking.teacherName.ifBlank { booking.borrowerName })
                DetailRow(label = localizedText("Kelas / Peserta", "Class / Participants"), value = booking.borrowerClass.ifBlank { "-" })
                DetailRow(label = localizedText("Materi / Tujuan", "Topic / Purpose"), value = booking.purpose)
                DetailRow(label = "Status", value = booking.bookingStatus.labelFor(lang))
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = TealDark)) {
                Text(SimlabStrings.close(lang))
            }
        }
    )
}

@Composable
fun CompactClassSwapChip(
    className: String,
    canSwap: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (canSwap) Color(0x160284C7) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .then(
                if (canSwap) {
                    Modifier
                        .border(1.dp, Color(0xFF0284C7).copy(alpha = 0.35f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onClick)
                } else Modifier
            )
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = className,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (canSwap) Color(0xFF0284C7) else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
        if (canSwap) {
            Icon(Icons.Default.SwapHoriz, contentDescription = localizedText("Ganti Kelas", "Switch Class"), tint = Color(0xFF0284C7), modifier = Modifier.size(12.dp))
        }
    }
}

@Composable
fun QuickSwapClassDialog(
    booking: LabBooking,
    schoolClasses: List<SchoolClass> = emptyList(),
    userProfile: UserProfile? = null,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    val lang = LocalAppLanguage.current
    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val classOptions = remember(scopedClasses, lang) {
        scopedClasses.map { cls ->
            DropdownOptionItem(value = cls.name, label = cls.name, subtitle = SimlabStrings.pick(lang, "Jurusan ${cls.majorCode}", "Major ${cls.majorCode}"))
        }
    }
    var classInput by remember(booking.id) { mutableStateOf(booking.borrowerClass) }
    var isOtherClass by remember(booking.id, classOptions) {
        mutableStateOf(resolveInitialOtherMode(booking.borrowerClass, classOptions))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = TealDark)
                Text(localizedText("Ganti Kelas Jadwal", "Switch Schedule Class"), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${booking.subjectName.ifBlank { booking.purpose }} (${booking.labName.ifBlank { booking.labId }} • ${booking.lessonHour})",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                MasterDropdownWithOther(
                    label = localizedText("Pilih Kelas Baru *", "Select New Class *"),
                    options = classOptions,
                    selectedValue = classInput,
                    isOtherMode = isOtherClass,
                    onSelectOption = { opt ->
                        classInput = opt.value
                        isOtherClass = false
                        errorMsg = null
                    },
                    onSelectOther = {
                        isOtherClass = true
                        classInput = ""
                        errorMsg = null
                    },
                    onManualValueChange = {
                        classInput = it
                        errorMsg = null
                    },
                    manualInputLabel = localizedText("Ketik Kelas / Peserta Manual *", "Enter Class / Participants Manually *"),
                    manualInputPlaceholder = localizedText("mis. Tim LKS / X A", "e.g. Robotics Team / Grade 10 A"),
                    dropdownTestTag = "dropdown_swap_class",
                    manualTestTag = "input_swap_class_other"
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = Color(0xFFEF4444), fontSize = 11.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = classInput.trim()
                    if (trimmed.isBlank()) {
                        errorMsg = if (isOtherClass) {
                            SimlabStrings.pick(lang, "Nama kelas wajib diketik manual karena memilih opsi Lainnya.", "Class name must be entered manually when Other is selected.")
                        } else {
                            SimlabStrings.pick(lang, "Nama kelas wajib dipilih atau diisi.", "Class name is required.")
                        }
                    } else {
                        onConfirm(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text(localizedText("Simpan Kelas", "Save Class"))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(SimlabStrings.cancel(lang)) }
        }
    )
}
