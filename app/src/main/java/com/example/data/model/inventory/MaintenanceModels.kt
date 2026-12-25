package com.example.data.model.inventory

import androidx.annotation.Keep
import androidx.compose.runtime.Immutable
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.concurrent.TimeUnit
import com.example.data.model.shared.Lab

enum class MaintenanceScope(val code: String, val displayName: String, val shortName: String) {
    ALL_UNITS("ALL_UNITS", "Semua Unit Aset", "Semua Unit"),
    SPECIFIC_UNITS("SPECIFIC_UNITS", "Unit / PC Tertentu", "Per Unit/PC"),
    LAB_WIDE("LAB_WIDE", "Seluruh Ruang Lab", "Seluruh Lab");

    companion object {
        fun fromCode(code: String): MaintenanceScope =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ALL_UNITS
    }
}

enum class MaintenanceStatus(val code: String, val displayName: String) {
    SCHEDULED("SCHEDULED", "Terjadwal"),
    OVERDUE("OVERDUE", "Lewat Jadwal"),
    COMPLETED("COMPLETED", "Selesai"),
    CANCELLED("CANCELLED", "Dibatalkan");

    companion object {
        fun fromCode(code: String): MaintenanceStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: SCHEDULED
    }
}

enum class MaintenanceType(val code: String, val displayName: String) {
    PREVENTIVE("PREVENTIVE", "Perawatan Rutin"),
    CALIBRATION("CALIBRATION", "Kalibrasi Alat"),
    CLEANING("CLEANING", "Pembersihan & Debu"),
    REPAIR_CHECK("REPAIR_CHECK", "Cek Ulang Kerusakan");

    companion object {
        fun fromCode(code: String): MaintenanceType =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: PREVENTIVE
    }
}

enum class MaintenanceInterval(val days: Int, val label: String) {
    ONE_TIME(0, "Sekali Saja"),
    MONTHLY(30, "Setiap 30 Hari"),
    QUARTERLY(90, "Setiap 90 Hari"),
    SEMESTER(180, "Setiap 180 Hari");

    companion object {
        fun fromDays(days: Int): MaintenanceInterval =
            entries.firstOrNull { it.days == days } ?: ONE_TIME
    }
}

@Keep
@Immutable
@IgnoreExtraProperties
data class MaintenanceTask(
    @DocumentId val id: String = "",
    val labId: String = "",
    val labName: String = "",
    val majorId: String = "",
    val majorCode: String = "",
    val assetId: String = "",
    val assetCode: String = "",
    val assetName: String = "",
    val scopeType: String = MaintenanceScope.ALL_UNITS.code,
    val targetUnitLabels: List<String> = emptyList(),
    val title: String = "",
    val taskType: String = MaintenanceType.PREVENTIVE.code,
    val intervalDays: Int = 0,
    val recurring: Boolean = false,
    val scheduledAtMs: Long = 0L,
    val completedAtMs: Long = 0L,
    val status: String = MaintenanceStatus.SCHEDULED.code,
    val technicianNotes: String = "",
    val applyConditionToAsset: Boolean = false,
    val createdBy: String = "",
    val createdByName: String = "",
    val completedBy: String = "",
    val completedByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val scope: MaintenanceScope
        get() = MaintenanceScope.fromCode(scopeType)

    val typeEnum: MaintenanceType
        get() = MaintenanceType.fromCode(taskType)

    val intervalEnum: MaintenanceInterval
        get() = MaintenanceInterval.fromDays(intervalDays)

    fun effectiveStatus(nowMillis: Long = System.currentTimeMillis()): MaintenanceStatus {
        val base = MaintenanceStatus.fromCode(status)
        if (base == MaintenanceStatus.SCHEDULED && scheduledAtMs > 0L && scheduledAtMs < nowMillis) {
            return MaintenanceStatus.OVERDUE
        }
        return base
    }

    fun daysUntilScheduled(nowMillis: Long = System.currentTimeMillis()): Long {
        if (scheduledAtMs <= 0L) return Long.MAX_VALUE
        val diff = scheduledAtMs - nowMillis
        return if (diff >= 0L) TimeUnit.MILLISECONDS.toDays(diff)
        else -TimeUnit.MILLISECONDS.toDays(-diff).coerceAtLeast(1L)
    }

    fun scopeSummary(): String = when (scope) {
        MaintenanceScope.LAB_WIDE -> "Seluruh ${labName.ifBlank { labId }}"
        MaintenanceScope.SPECIFIC_UNITS -> {
            val unitsLabel = if (targetUnitLabels.size <= 3) {
                targetUnitLabels.joinToString(", ")
            } else {
                "${targetUnitLabels.take(3).joinToString(", ")} +${targetUnitLabels.size - 3}"
            }
            "${assetName.ifBlank { "Unit" }} ($unitsLabel)"
        }
        MaintenanceScope.ALL_UNITS -> "${assetName.ifBlank { "Aset" }} (Semua Unit)"
    }
}
