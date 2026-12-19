package com.example.domain

import com.example.data.model.documents.LabNotification
import com.example.data.repository.shared.AppLanguage
import com.example.ui.theme.audienceBadgeLabelFor
import com.example.ui.theme.audienceBadgeLabelFromCode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProcurementNotificationAudienceTest {

    @Test
    fun `audienceBadgeLabelFromCode maps all role audiences in Indonesian and English`() {
        assertEquals("Approval", audienceBadgeLabelFromCode(LabNotification.AUDIENCE_APPROVAL, AppLanguage.INDONESIAN))
        assertEquals("Approval", audienceBadgeLabelFromCode(LabNotification.AUDIENCE_APPROVAL, AppLanguage.ENGLISH))
        assertEquals(
            "Approval (Opsional)",
            audienceBadgeLabelFromCode(LabNotification.AUDIENCE_APPROVAL_OPTIONAL, AppLanguage.INDONESIAN)
        )
        assertEquals(
            "Approval (Optional)",
            audienceBadgeLabelFromCode(LabNotification.AUDIENCE_APPROVAL_OPTIONAL, AppLanguage.ENGLISH)
        )
        assertEquals("Filter", audienceBadgeLabelFromCode(LabNotification.AUDIENCE_FILTER, AppLanguage.INDONESIAN))
        assertEquals("Filter", audienceBadgeLabelFromCode(LabNotification.AUDIENCE_FILTER, AppLanguage.ENGLISH))
        assertEquals("Info", audienceBadgeLabelFromCode(LabNotification.AUDIENCE_INFO, AppLanguage.INDONESIAN))
        assertEquals("Info", audienceBadgeLabelFromCode(LabNotification.AUDIENCE_INFO, AppLanguage.ENGLISH))
        assertNull(audienceBadgeLabelFromCode("", AppLanguage.INDONESIAN))
        assertNull(audienceBadgeLabelFromCode("UNKNOWN", AppLanguage.ENGLISH))
    }

    @Test
    fun `LabNotification audienceBadgeLabelFor preserves legacy docs without audienceRole`() {
        val legacyNotif = LabNotification(
            entityType = "PROCUREMENT_REQUEST",
            action = LabNotification.ACTION_CREATE
        )
        assertNull(legacyNotif.audienceBadgeLabelFor(AppLanguage.INDONESIAN))

        val filterNotif = LabNotification(
            entityType = "PROCUREMENT_REQUEST",
            action = LabNotification.ACTION_CREATE,
            audienceRole = LabNotification.AUDIENCE_FILTER,
            procurementEvent = "SUBMIT",
            procurementEventKey = "req1_sub_0"
        )
        assertEquals("Filter", filterNotif.audienceBadgeLabelFor(AppLanguage.INDONESIAN))
    }
}
