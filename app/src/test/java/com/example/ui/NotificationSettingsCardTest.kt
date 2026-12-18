package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.repository.governance.PushDispatcherConfig
import com.example.data.repository.notification.ReminderPreferences
import com.example.ui.components.notification.NotificationSettingsCard
import com.example.ui.theme.SimlabTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w410dp-h900dp")
class NotificationSettingsCardTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun notificationSettingsCard_displaysVercelPushStatusAndBatterySettingsButton() {
        composeRule.setContent {
            SimlabTheme {
                Column(
                    modifier = Modifier
                        .width(380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    val testEndpoint = PushDispatcherConfig.resolveWithBuildDefault("https://simlab-push.vercel.app")
                    NotificationSettingsCard(
                        preferences = ReminderPreferences(remindersEnabled = true),
                        hasNotificationPermission = true,
                        pushConfig = PushDispatcherConfig(
                            endpointUrl = testEndpoint,
                            enabled = true
                        ),
                        onRequestNotificationPermission = {},
                        onToggleMaster = {},
                        onToggleTeamActivity = {},
                        onToggleSound = {},
                        onToggleVibration = {},
                        onSelectCustomSound = { _, _ -> },
                        onToggleLoan = {},
                        onToggleKbm = {},
                        onSelectLeadMinutes = {},
                        onTestSoundNotification = {},
                        onTestReminderNow = {},
                        onSyncFcmNow = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Server Push Vercel: Aktif").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("btn_open_battery_settings").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pengaturan Baterai").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun notificationSettingsCard_displaysUnconfiguredBadgeWhenVercelUrlBlank() {
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(380.dp)) {
                    NotificationSettingsCard(
                        preferences = ReminderPreferences(remindersEnabled = true),
                        hasNotificationPermission = true,
                        pushConfig = PushDispatcherConfig(endpointUrl = "", enabled = true),
                        onRequestNotificationPermission = {},
                        onToggleMaster = {},
                        onToggleTeamActivity = {},
                        onToggleSound = {},
                        onToggleVibration = {},
                        onSelectCustomSound = { _, _ -> },
                        onToggleLoan = {},
                        onToggleKbm = {},
                        onSelectLeadMinutes = {},
                        onTestSoundNotification = {},
                        onTestReminderNow = {},
                        onSyncFcmNow = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Server Push Vercel: Belum Diatur").assertIsDisplayed()
    }
}
