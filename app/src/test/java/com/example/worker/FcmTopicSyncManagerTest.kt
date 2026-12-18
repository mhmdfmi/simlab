package com.example.worker

import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabNotification
import com.example.data.model.access.UserProfile
import com.example.data.model.access.UserRole
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FcmTopicSyncManagerTest {

    @Test
    fun `partial topic subscription failure preserves retryable pending state`() = runTest {
        val user = UserProfile(
            id = "uid-staf-1",
            email = "staf@smkm2.sch.id",
            role = UserRole.STAF_LAB.code,
            assignedMajorId = "major_tkj",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1", "TIK")
        )
        val labs = listOf(
            Lab(id = "TKJ1", code = "TKJ1", majorId = "major_tkj", majorCode = "TKJ", isSharedRoom = false),
            Lab(id = "TIK", code = "TIK", majorId = Lab.SHARED_MAJOR_ID, majorCode = Lab.SHARED_MAJOR_CODE, isSharedRoom = true)
        )

        val gateway = object : FcmGateway {
            override suspend fun subscribeToTopic(topic: String): Result<Unit> {
                return if (topic == "LAB_TIK_UMUM") {
                    Result.failure(RuntimeException("NETWORK_ERROR"))
                } else {
                    Result.success(Unit)
                }
            }

            override suspend fun unsubscribeFromTopic(topic: String): Result<Unit> = Result.success(Unit)

            override suspend fun getToken(): Result<String> = Result.success("token_valid_abcdefghijklmnopqrstuvwxyz_123456")

            override suspend fun registerToken(
                userId: String,
                token: String,
                subscribedTopics: Set<String>
            ): Boolean = true
        }

        val outcome = FcmTopicSyncManager.performTopicAndTokenSync(
            currentSubscribed = emptySet(),
            pendingToken = "",
            user = user,
            labs = labs,
            gateway = gateway
        )

        assertFalse("Sync must NOT report complete when a topic failed", outcome.fullySynced)
        assertFalse(outcome.allTopicsSynced)
        assertTrue("Failed topic must remain absent from activeTopics for next retry", "LAB_TIK_UMUM" !in outcome.activeTopics)
        assertTrue("Succeeded topic must be persisted", "LAB_TKJ1_TKJ" in outcome.activeTopics)
    }

    @Test
    fun `pendingToken fallback registers token when Messaging getToken temporarily fails`() = runTest {
        val user = UserProfile(
            id = "uid-staf-2",
            email = "staf2@smkm2.sch.id",
            role = UserRole.STAF_LAB.code,
            assignedMajorId = "major_tkj",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val labs = listOf(
            Lab(id = "TKJ1", code = "TKJ1", majorId = "major_tkj", majorCode = "TKJ")
        )

        var capturedToken = ""
        val gateway = object : FcmGateway {
            override suspend fun subscribeToTopic(topic: String): Result<Unit> = Result.success(Unit)
            override suspend fun unsubscribeFromTopic(topic: String): Result<Unit> = Result.success(Unit)
            override suspend fun getToken(): Result<String> = Result.failure(IllegalStateException("Play services busy"))
            override suspend fun registerToken(
                userId: String,
                token: String,
                subscribedTopics: Set<String>
            ): Boolean {
                capturedToken = token
                return true
            }
        }

        val fallbackToken = "pending_fcm_token_abcdefghijklmnopqrstuvwxyz"
        val outcome = FcmTopicSyncManager.performTopicAndTokenSync(
            currentSubscribed = emptySet(),
            pendingToken = fallbackToken,
            user = user,
            labs = labs,
            gateway = gateway
        )

        assertTrue(outcome.fullySynced)
        assertEquals(fallbackToken, capturedToken)
    }

    @Test
    fun `token rotation forces resubscription even when topic cache already lists desired topics`() = runTest {
        val user = UserProfile(
            id = "uid-staf-3",
            email = "staf3@smkm2.sch.id",
            role = UserRole.STAF_LAB.code,
            assignedMajorId = "major_tkj",
            assignedMajorCode = "TKJ",
            assignedLabIds = listOf("TKJ1")
        )
        val labs = listOf(
            Lab(id = "TKJ1", code = "TKJ1", majorId = "major_tkj", majorCode = "TKJ")
        )
        val desired = LabNotification.buildUserFcmTopics(user, labs)
        val subscribedCalls = mutableListOf<String>()

        val gateway = object : FcmGateway {
            override suspend fun subscribeToTopic(topic: String): Result<Unit> {
                subscribedCalls += topic
                return Result.success(Unit)
            }
            override suspend fun unsubscribeFromTopic(topic: String): Result<Unit> = Result.success(Unit)
            override suspend fun getToken(): Result<String> =
                Result.success("new_rotated_fcm_token_abcdefghijklmnopqrstuvwxyz")
            override suspend fun registerToken(
                userId: String,
                token: String,
                subscribedTopics: Set<String>
            ): Boolean = true
        }

        val outcome = FcmTopicSyncManager.performTopicAndTokenSync(
            currentSubscribed = desired,
            pendingToken = "",
            lastSubscribedToken = "old_fcm_token_abcdefghijklmnopqrstuvwxyz",
            user = user,
            labs = labs,
            gateway = gateway
        )

        assertTrue(outcome.fullySynced)
        assertEquals(desired, subscribedCalls.toSet())
    }
}
