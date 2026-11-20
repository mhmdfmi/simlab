package com.example.ui.components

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
import com.example.data.model.Lab
import com.example.data.model.LabBooking
import com.example.data.model.SchoolClass
import com.example.data.model.UserProfile
import com.example.domain.MultiMajorScopePolicy
import com.example.ui.theme.TealDark

@Composable
fun ScheduleDetailDialog(
    booking: LabBooking,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rincian Jadwal Lab", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val labLabel = when {
                    booking.labId == "ALL" && booking.majorCode.isNotBlank() && booking.majorCode != Lab.SHARED_MAJOR_CODE -> "Semua Lab Jurusan ${booking.majorCode}"
                    booking.labId == "ALL" || booking.applyToAllLabs -> "Semua Laboratorium"
                    else -> booking.labName.ifBlank { booking.labId }
                }
                DetailRow(label = "Laboratorium", value = labLabel)
                DetailRow(
                    label = "Tipe Jadwal",
                    value = when {
                        booking.isKbmSchedule() -> "KBM Tetap Mingguan"
                        booking.isFullDay -> "Kegiatan Sehari Penuh (Override KBM)"
                        booking.overrideKbm -> "Kegiatan Khusus (Kurangi KBM Tetap)"
                        else -> "Peminjaman / Praktikum Harian"
                    }
                )
                if (booking.dateString.isNotBlank()) {
                    DetailRow(label = "Tanggal", value = "${booking.dateString} (${booking.dayOfWeek})")
                } else {
                    DetailRow(label = "Hari", value = booking.dayOfWeek.ifBlank { "-" })
                }
                DetailRow(label = "Jam / Sesi", value = booking.lessonHour.ifBlank { "-" })
                if (booking.transitionMinutes > 0) {
                    DetailRow(label = "Jeda Transisi", value = "${booking.transitionMinutes} Menit pasca kegiatan")
                }
                DetailRow(label = "Mata Pelajaran / Kegiatan", value = booking.subjectName.ifBlank { booking.purpose })
                DetailRow(label = "Guru / Penanggung Jawab", value = booking.teacherName.ifBlank { booking.borrowerName })
                DetailRow(label = "Kelas / Peserta", value = booking.borrowerClass.ifBlank { "-" })
                DetailRow(label = "Materi / Tujuan", value = booking.purpose)
                DetailRow(label = "Status", value = booking.bookingStatus.displayName)
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, colors = ButtonDefaults.buttonColors(containerColor = TealDark)) {
                Text("Tutup")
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
            Icon(Icons.Default.SwapHoriz, contentDescription = "Ganti Kelas", tint = Color(0xFF0284C7), modifier = Modifier.size(12.dp))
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
    val scopedClasses = remember(schoolClasses, userProfile) {
        MultiMajorScopePolicy.filterScopedClassesForUser(schoolClasses, userProfile)
    }
    val classOptions = remember(scopedClasses) {
        scopedClasses.map { cls ->
            DropdownOptionItem(value = cls.name, label = cls.name, subtitle = "Jurusan ${cls.majorCode}")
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
                Text("Ganti Kelas Jadwal", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
                    label = "Pilih Kelas Baru *",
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
                    manualInputLabel = "Ketik Kelas / Peserta Manual *",
                    manualInputPlaceholder = "mis. Tim LKS / X A",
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
                            "Nama kelas wajib diketik manual karena memilih opsi Lainnya."
                        } else {
                            "Nama kelas wajib dipilih atau diisi."
                        }
                    } else {
                        onConfirm(trimmed)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Text("Simpan Kelas")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
