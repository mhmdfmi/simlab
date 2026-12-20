package com.example.ui.components

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.example.data.repository.governance.SystemOperationalPolicy
import com.example.domain.shared.CalendarDayOperationalMode
import com.example.domain.shared.CalendarOverrideEntry
import com.example.ui.components.shared.MaterialCalendarDatePickerModal
import com.example.ui.theme.SimlabTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w420dp-h900dp")
@LooperMode(LooperMode.Mode.PAUSED)
class HolidayAwareCalendarDatePickerModalTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun showsMuhammadiyahSkbAndEstimatedSourceBadgesOnSelectedDate() {
        var pickedResult: Triple<String, Int, Int>? = null

        composeRule.setContent {
            SimlabTheme {
                MaterialCalendarDatePickerModal(
                    initialIsoDate = "2026-03-20",
                    onDismiss = {},
                    policyOverride = SystemOperationalPolicy(),
                    onDateSelected = { iso, year, monthZero, _ ->
                        pickedResult = Triple(iso, year, monthZero)
                    }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("dialog_calendar_date_picker").assertIsDisplayed()
        composeRule.onNodeWithTag("picker_selected_day_panel").assertIsDisplayed()
        // 2026-03-20: Idul Fitri Muhammadiyah
        composeRule.onNodeWithText("Maklumat / KHGT").assertIsDisplayed()
        composeRule.onNodeWithText("Libur").assertIsDisplayed()

        // 2026-03-21: Idul Fitri SKB
        composeRule.onNodeWithTag("picker_day_2026-03-21").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Resmi SKB").assertIsDisplayed()

        // 2026-03-06: Nuzulul Qur'an (Perkiraan, Tetap Masuk)
        composeRule.onNodeWithTag("picker_day_2026-03-06").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Perkiraan").assertIsDisplayed()
        composeRule.onNodeWithText("Tetap Masuk").assertIsDisplayed()

        // 2026-03-08: Regular Sunday
        composeRule.onNodeWithTag("picker_day_2026-03-08").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Hari Minggu — Libur Akhir Pekan.").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_picker_confirm_date").performClick()
        composeRule.waitForIdle()
        assertEquals(Triple("2026-03-08", 2026, 2), pickedResult)
    }

    @Test
    fun manualOverrideUpdatesSelectedDatePanelToOpenWithManualSourceBadge() {
        val policy = SystemOperationalPolicy(
            specialDayOverrides = listOf(
                CalendarOverrideEntry(
                    dateIso = "2026-08-17",
                    mode = CalendarDayOperationalMode.OPEN_WITH_NOTICE,
                    customLabel = "Upacara HUT RI & Piket Lab"
                )
            )
        )

        composeRule.setContent {
            SimlabTheme {
                MaterialCalendarDatePickerModal(
                    initialIsoDate = "2026-08-17",
                    onDismiss = {},
                    policyOverride = policy,
                    onDateSelected = { _, _, _, _ -> }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Diatur Manual").assertIsDisplayed()
        composeRule.onNodeWithText("Tetap Masuk").assertIsDisplayed()
        composeRule.onNodeWithText("Upacara HUT RI & Piket Lab").assertIsDisplayed()
    }
}
