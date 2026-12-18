package com.example.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import com.example.data.repository.governance.QrLabelPreset
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.data.repository.governance.SystemPoliciesRepository
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.shared.CloudSyncState
import com.example.data.repository.shared.CloudSyncStatus
import com.example.data.repository.shared.DefaultListViewMode

class SystemPoliciesModelTest {

    @Test
    fun `QrLabelPreset resolves valid codes and defaults safely`() {
        assertEquals(QrLabelPreset.A4_3X8, QrLabelPreset.fromCode("A4_3X8"))
        assertEquals(24, QrLabelPreset.A4_3X8.labelsPerPage)
        assertEquals(QrLabelPreset.A4_2X3, QrLabelPreset.fromCode("a4_2x3"))
        assertEquals(6, QrLabelPreset.A4_2X3.labelsPerPage)
        assertEquals(QrLabelPreset.A4_2X5, QrLabelPreset.fromCode("UNKNOWN"))
        assertEquals(QrLabelPreset.A4_2X5, QrLabelPreset.fromCode(null))
        assertEquals(10, QrLabelPreset.A4_2X5.labelsPerPage)
    }

    @Test
    fun `SystemPoliciesRepository sanitizePrefix cleans and bounds prefixes`() {
        assertEquals("ASTLAB", SystemPoliciesRepository.sanitizePrefix(" ast-lab ", "AST"))
        assertEquals("VERYLO", SystemPoliciesRepository.sanitizePrefix("verylongprefix", "AST"))
        assertEquals("PNJ", SystemPoliciesRepository.sanitizePrefix("", "PNJ"))
        assertEquals("BKG", SystemPoliciesRepository.sanitizePrefix("---", "BKG"))
    }

    @Test
    fun `AppPreferences provides expected safe defaults`() {
        val prefs = AppPreferences()
        assertEquals(0, prefs.pinTimeoutSeconds)
        assertFalse(prefs.biometricUnlockEnabled)
        assertEquals("DASHBOARD", prefs.defaultStartDestination)
        assertEquals("ALL", prefs.defaultLabId)
        assertEquals(DefaultListViewMode.TABLE, prefs.defaultViewMode)
        assertFalse(prefs.reduceMotionEnabled)
        assertEquals(true, prefs.hapticFeedbackEnabled)
    }

    @Test
    fun `CloudSyncStatus computes accurate real-time and offline states`() {
        val offlineStatus = CloudSyncStatus(
            isNetworkOnline = false,
            isServingFromCache = true,
            hasPendingWrites = true
        )
        assertEquals(CloudSyncState.OFFLINE_CACHE, offlineStatus.state)

        val serverErrorStatus = CloudSyncStatus(
            isNetworkOnline = true,
            lastError = "PERMISSION_DENIED"
        )
        assertEquals(CloudSyncState.SERVER_ERROR, serverErrorStatus.state)

        val pendingUploadStatus = CloudSyncStatus(
            isNetworkOnline = true,
            hasPendingWrites = true,
            pendingWriteCountEstimate = 2
        )
        assertEquals(CloudSyncState.SYNCING_PENDING_WRITES, pendingUploadStatus.state)

        val cacheOnlyBeforeHandshake = CloudSyncStatus(
            isNetworkOnline = true,
            isServingFromCache = true,
            lastServerSyncAtMs = 0L
        )
        assertEquals(CloudSyncState.OFFLINE_CACHE, cacheOnlyBeforeHandshake.state)

        val syncedOnline = CloudSyncStatus(
            isNetworkOnline = true,
            isServingFromCache = false,
            hasPendingWrites = false,
            lastServerSyncAtMs = 1_700_000_000_000L
        )
        assertEquals(CloudSyncState.ONLINE_SYNCED, syncedOnline.state)
    }

    @Test
    fun `SystemOperationalPolicy resolves per-major procurement approval modes with legacy fallback`() {
        val policy = SystemOperationalPolicy(
            procurementApprovalModesByMajor = mapOf(
                "MAJOR_TKJ" to com.example.data.model.procurement.ProcurementApprovalMode.EITHER_ONE,
                "TKR" to com.example.data.model.procurement.ProcurementApprovalMode.NONE
            ),
            requireProcurementKepalaLabApproval = true,
            requireProcurementKaprogApproval = false
        )
        assertEquals(
            com.example.data.model.procurement.ProcurementApprovalMode.EITHER_ONE,
            policy.resolveProcurementApprovalMode(majorId = "major_tkj", majorCode = "TKJ")
        )
        assertEquals(
            com.example.data.model.procurement.ProcurementApprovalMode.NONE,
            policy.resolveProcurementApprovalMode(majorId = "MAJOR_TKR", majorCode = "tkr")
        )
        assertEquals(
            com.example.data.model.procurement.ProcurementApprovalMode.EITHER_ONE,
            policy.resolveProcurementApprovalMode(majorId = "MAJOR_RPL", majorCode = "RPL")
        )

        val noneLegacy = SystemOperationalPolicy(
            requireProcurementKepalaLabApproval = false,
            requireProcurementKaprogApproval = false
        )
        assertEquals(
            com.example.data.model.procurement.ProcurementApprovalMode.NONE,
            noneLegacy.resolveProcurementApprovalMode(majorId = "MAJOR_RPL", majorCode = "RPL")
        )
    }
}
