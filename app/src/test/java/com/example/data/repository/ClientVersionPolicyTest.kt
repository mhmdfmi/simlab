package com.example.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.data.repository.governance.ClientVersionPolicy

class ClientVersionPolicyTest {

    @Test
    fun isUpdateRequired_checksAgainstMinSupportedVersionCode() {
        val policy = ClientVersionPolicy(
            minSupportedVersionCode = 16,
            latestVersionCode = 17,
            message = "Harap perbarui ke v3.4.2",
            updateUrl = "https://github.com/example/simlab/releases"
        )

        assertTrue(policy.isUpdateRequired(currentVersionCode = 15))
        assertFalse(policy.isUpdateRequired(currentVersionCode = 16))
        assertFalse(policy.isUpdateRequired(currentVersionCode = 17))
    }

    @Test
    fun isValidHttpsUpdateUrl_enforcesHttpsAndBlocksLocalHosts() {
        assertTrue(ClientVersionPolicy.isValidHttpsUpdateUrl("https://github.com/fahmi/simlab/releases"))
        assertTrue(ClientVersionPolicy.isValidHttpsUpdateUrl("https://releases.example.sch.id:8443/app.apk"))

        assertFalse(ClientVersionPolicy.isValidHttpsUpdateUrl(""))
        assertFalse(ClientVersionPolicy.isValidHttpsUpdateUrl("http://github.com/fahmi/simlab/releases"))
        assertFalse(ClientVersionPolicy.isValidHttpsUpdateUrl("https://localhost/releases"))
        assertFalse(ClientVersionPolicy.isValidHttpsUpdateUrl("https://simlab.local/apk"))
        assertFalse(ClientVersionPolicy.isValidHttpsUpdateUrl("https://db.internal/apk"))
    }
}
