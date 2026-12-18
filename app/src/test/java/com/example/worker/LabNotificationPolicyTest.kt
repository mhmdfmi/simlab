package com.example.worker

import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabNotification
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabNotificationPolicyTest {

    @Test
    fun `shared lab notifications resolve to canonical UMUM topic received by all assigned members`() {
        val sharedTikLab = Lab(
            id = "TIK",
            code = "TIK",
            name = "Lab TIK Bersama",
            majorId = Lab.SHARED_MAJOR_ID,
            majorCode = Lab.SHARED_MAJOR_CODE,
            isSharedRoom = true
        )
        val userB = UserProfile(
            id = "uid-user-b",
            email = "user.b@smkm2.sch.id",
            role = UserRole.STAF_LAB.code,
            assignedMajorId = "major_rpl",
            assignedMajorCode = "RPL",
            assignedLabIds = listOf("TIK")
        )

        val (topicKey, targetKeys) = LabNotification.resolveTargetTopicAndKeys(
            labCode = "TIK",
            lab = sharedTikLab,
            actorMajorCode = "TKJ",
            actorMajorId = "major_tkj",
            entityType = "ASSET"
        )
        val userBTopics = LabNotification.buildUserFcmTopics(userB, listOf(sharedTikLab))

        assertEquals("LAB_TIK_UMUM", topicKey)
        assertTrue(topicKey in targetKeys)
        assertTrue(LabNotification.CREATOR_GLOBAL_TOPIC in targetKeys)
        assertTrue("Member of shared lab from another dept must subscribe to LAB_TIK_UMUM", topicKey in userBTopics)
        assertTrue("Personal user topic must also be subscribed", "USER_uid-user-b" in userBTopics)
    }

    @Test
    fun `normalizeMutationAction handles all domain mutations and filters auth noise`() {
        assertEquals(LabNotification.ACTION_UPDATE, LabNotification.normalizeMutationAction("COMPLETE_BOOKING"))
        assertEquals(LabNotification.ACTION_UPDATE, LabNotification.normalizeMutationAction("LOAN_EQUIPMENT"))
        assertEquals(LabNotification.ACTION_UPDATE, LabNotification.normalizeMutationAction("TOGGLE_USER_BAN"))
        assertEquals(LabNotification.ACTION_UPDATE, LabNotification.normalizeMutationAction("UPDATE_USER_MAJOR_LABS"))
        assertEquals(LabNotification.ACTION_CREATE, LabNotification.normalizeMutationAction("CREATE_LOAN"))
        assertEquals(LabNotification.ACTION_DELETE, LabNotification.normalizeMutationAction("DELETE_ASSET"))

        assertNull(LabNotification.normalizeMutationAction("LOGIN"))
        assertNull(LabNotification.normalizeMutationAction("LOGOUT"))
        assertNull(LabNotification.normalizeMutationAction("SYSTEM_INITIALIZED"))
        assertNull(LabNotification.normalizeMutationAction("SEED_MAJOR_CLASSES"))
    }

    @Test
    fun `personal user administration mutations target USER_uid and creator global topic`() {
        val (topicKey, targetKeys) = LabNotification.resolveTargetTopicAndKeys(
            labCode = "GLOBAL",
            lab = null,
            actorMajorCode = "TKJ",
            actorMajorId = "major_tkj",
            entityType = "USER",
            targetUserIds = listOf("targetUid123")
        )

        assertEquals("USER_targetUid123", topicKey)
        assertEquals(listOf("USER_targetUid123", LabNotification.CREATOR_GLOBAL_TOPIC), targetKeys)
    }
}
