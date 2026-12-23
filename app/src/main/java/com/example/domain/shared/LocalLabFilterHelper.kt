package com.example.domain.shared

import com.example.data.model.shared.Lab

object LocalLabFilterHelper {
    fun shouldShowMultiLabFilter(
        scopedLabs: List<Lab>,
        globalSelectedLabId: String
    ): Boolean {
        return scopedLabs.size > 1 &&
            (globalSelectedLabId.isBlank() || globalSelectedLabId.equals("ALL", ignoreCase = true))
    }

    fun normalizeSelection(
        currentSelection: String?,
        showMultiLabControls: Boolean,
        scopedLabs: List<Lab>
    ): String? {
        if (!showMultiLabControls || currentSelection.isNullOrBlank()) return null
        return currentSelection.takeIf { sel ->
            scopedLabs.any { it.code.equals(sel, ignoreCase = true) }
        }
    }

    fun matchesLab(
        recordLabId: String,
        selectedLocalLab: String?
    ): Boolean {
        if (selectedLocalLab.isNullOrBlank()) return true
        return recordLabId.trim().equals(selectedLocalLab.trim(), ignoreCase = true)
    }

    fun matchesProcurementLabOrMajor(
        recordLabId: String,
        recordMajorId: String,
        recordMajorCode: String,
        selectedLocalLab: String?,
        scopedLabs: List<Lab>
    ): Boolean {
        if (selectedLocalLab.isNullOrBlank()) return true
        val targetCode = selectedLocalLab.trim()
        if (recordLabId.trim().equals(targetCode, ignoreCase = true)) return true
        if (recordLabId.isNotBlank() && !recordLabId.equals("ALL", ignoreCase = true)) return false
        val targetLab = scopedLabs.firstOrNull { it.code.equals(targetCode, ignoreCase = true) } ?: return false
        val targetMajorId = targetLab.effectiveMajorId().trim()
        val targetMajorCode = targetLab.effectiveMajorCode().trim()
        return (targetMajorId.isNotBlank() && recordMajorId.trim().equals(targetMajorId, ignoreCase = true)) ||
            (targetMajorCode.isNotBlank() && recordMajorCode.trim().equals(targetMajorCode, ignoreCase = true))
    }

    fun effectiveExportLabFilter(
        globalSelectedLabId: String,
        selectedLocalLab: String?
    ): String {
        return selectedLocalLab?.takeIf { it.isNotBlank() }
            ?: globalSelectedLabId.ifBlank { "ALL" }
    }
}
