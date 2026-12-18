package com.example.worker

import com.example.data.repository.notification.PushDispatcherClient
import com.example.data.repository.governance.PushDispatcherConfig
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PushDispatcherConfigAndClientTest {

    @Test
    fun `pushDispatcherConfig normalizes trailing slash and enforces https and enabled flag`() {
        val baseUrl = PushDispatcherConfig.resolveWithBuildDefault("https://simlab-push.vercel.app")
        val active = PushDispatcherConfig(
            endpointUrl = "  $baseUrl/  ",
            enabled = true
        )
        assertEquals(baseUrl, active.normalizedBaseUrl)
        assertTrue(active.isConfigured)

        val disabled = active.copy(enabled = false)
        assertFalse(disabled.isConfigured)

        val insecure = PushDispatcherConfig(
            endpointUrl = "http://simlab-push.vercel.app",
            enabled = true
        )
        assertFalse(insecure.isConfigured)

        val blank = PushDispatcherConfig(endpointUrl = "   ", enabled = true)
        assertFalse(blank.isConfigured)
    }

    @Test
    fun `checkHealth fails fast when base url is not https`() = runTest {
        val blankResult = PushDispatcherClient.checkHealth("")
        assertTrue(blankResult.isFailure)

        val httpResult = PushDispatcherClient.checkHealth("http://simlab-push.vercel.app")
        assertTrue(httpResult.isFailure)
        assertTrue(
            httpResult.exceptionOrNull()?.message?.contains("https://", ignoreCase = true) == true
        )
    }

    @Test
    fun `pushDispatcherConfig strips pasted api endpoint paths cleanly`() {
        val withHealthPath = PushDispatcherConfig(
            endpointUrl = "https://simlab-push.vercel.app/api/health/",
            enabled = true
        )
        assertEquals("https://simlab-push.vercel.app", withHealthPath.normalizedBaseUrl)

        val withDispatchPath = PushDispatcherConfig(
            endpointUrl = "https://simlab-push.vercel.app/api/dispatch-notification",
            enabled = true
        )
        assertEquals("https://simlab-push.vercel.app", withDispatchPath.normalizedBaseUrl)
    }

    @Test
    fun `resolveWithBuildDefault pins host to buildDefault when set and accepts valid domain when buildDefault is blank`() {
        assertEquals(
            "https://custom-relay.vercel.app",
            PushDispatcherConfig.resolveWithBuildDefault(
                configuredUrl = "https://custom-relay.vercel.app/api/health",
                buildDefaultUrl = ""
            )
        )
        assertEquals(
            "https://default-relay.vercel.app",
            PushDispatcherConfig.resolveWithBuildDefault(
                configuredUrl = "https://default-relay.vercel.app/api/health",
                buildDefaultUrl = "https://default-relay.vercel.app/"
            )
        )
        assertEquals(
            "https://default-relay.vercel.app",
            PushDispatcherConfig.resolveWithBuildDefault(
                configuredUrl = "https://attacker-relay.vercel.app/api/health",
                buildDefaultUrl = "https://default-relay.vercel.app/"
            )
        )
        assertEquals(
            "https://default-relay.vercel.app",
            PushDispatcherConfig.resolveWithBuildDefault(
                configuredUrl = "   ",
                buildDefaultUrl = "https://default-relay.vercel.app/"
            )
        )
    }
}
