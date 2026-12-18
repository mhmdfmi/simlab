package com.example.data.repository

import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.data.repository.access.UserRepository

class UserInvitationErrorFormattingTest {

    @Test
    fun formatFirebaseInviteSendError_operationNotAllowed_givesActionableGuidanceAndPreservesFullRawMessage() {
        val raw = "This operation is not allowed. You must enable this service in the console."
        val formatted = UserRepository.formatFirebaseInviteSendError(
            errorCode = "ERROR_OPERATION_NOT_ALLOWED",
            rawMessage = raw,
            fallbackMessage = "Metode Email Link (passwordless sign-in) belum diaktifkan di Firebase Console",
            inviteUrl = "https://simlab-vercel-push-backend.vercel.app/invite?inviteId=inv1"
        )

        assertTrue(formatted.contains("Email link (passwordless sign-in)"))
        assertTrue(formatted.contains("ERROR_OPERATION_NOT_ALLOWED"))
        assertTrue(formatted.contains(raw))
    }

    @Test
    fun formatFirebaseInviteSendError_appNotAuthorized_explainsShaAndVercelFallback_andPreservesRaw() {
        val raw = "This app is not authorized to use Firebase Authentication. Please verify that the correct package name, SHA-1, and SHA-256 are configured in the Firebase Console."
        val formatted = UserRepository.formatFirebaseInviteSendError(
            errorCode = "ERROR_APP_NOT_AUTHORIZED",
            rawMessage = raw,
            fallbackMessage = "HTTP 503",
            inviteUrl = "https://simlab-vercel-push-backend.vercel.app/invite?inviteId=inv1"
        )

        assertTrue(formatted.contains("SHA-1/SHA-256"))
        assertTrue(formatted.contains("HTTP 503"))
        assertTrue(formatted.contains(raw))
    }

    @Test
    fun formatFirebaseInviteSendError_unauthorizedDomain_includesInviteHostAndRawMessage() {
        val raw = "Domain not allowlisted by project"
        val formatted = UserRepository.formatFirebaseInviteSendError(
            errorCode = "ERROR_UNAUTHORIZED_DOMAIN",
            rawMessage = raw,
            inviteUrl = "https://simlab-vercel-push-backend.vercel.app/invite?inviteId=inv1"
        )

        assertTrue(formatted.contains("simlab-vercel-push-backend.vercel.app"))
        assertTrue(formatted.contains("Authorized domains"))
        assertTrue(formatted.contains(raw))
    }
}
