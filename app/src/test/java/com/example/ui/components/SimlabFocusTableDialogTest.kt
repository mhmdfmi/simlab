package com.example.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.example.ui.theme.SimlabTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SimlabFocusTableDialogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun focusDialog_rendersSearchFilterSortAndSwitchesTableCardView() {
        var latestQuery = ""
        var latestTableMode = true

        composeRule.setContent {
            SimlabTheme {
                var query by remember { mutableStateOf("") }
                var selectedFilter by remember { mutableStateOf<String?>(null) }
                var sortOption by remember { mutableStateOf("Terbaru") }
                var isTable by remember { mutableStateOf(true) }

                SimlabFocusTableDialog(
                    title = "Mode Fokus • Uji Tabel",
                    countLabel = "2 Data",
                    isWideMode = true,
                    onToggleWideMode = {},
                    onDismiss = {},
                    searchQuery = query,
                    onSearchQueryChange = {
                        query = it
                        latestQuery = it
                    },
                    searchPlaceholder = "Cari item...",
                    filterContent = {
                        ConditionFilterChip(
                            label = "Semua",
                            count = 2,
                            isSelected = selectedFilter == null,
                            onClick = { selectedFilter = null }
                        )
                        ConditionFilterChip(
                            label = "Baik",
                            count = 1,
                            isSelected = selectedFilter == "GOOD",
                            onClick = { selectedFilter = "GOOD" }
                        )
                    },
                    sortContent = {
                        SimlabSortMenuChip(
                            options = listOf("Terbaru", "Nama A-Z"),
                            selectedOption = sortOption,
                            optionLabel = { it },
                            onSelect = { sortOption = it },
                            testTag = "btn_focus_sort_test"
                        )
                    },
                    isTableView = isTable,
                    onViewModeChange = {
                        isTable = it
                        latestTableMode = it
                    }
                ) {
                    Text(if (isTable) "MODE_TABEL_AKTIF" else "MODE_KARTU_AKTIF")
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_focus_search").assertIsDisplayed().performTextInput("PC-01")
        composeRule.onNodeWithTag("btn_focus_toggle_width").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_focus_sort_test").assertIsDisplayed()
        composeRule.onNodeWithText("Baik (1)").assertIsDisplayed().performClick()
        composeRule.onNodeWithText("MODE_TABEL_AKTIF").assertIsDisplayed()

        composeRule.onNodeWithTag("btn_focus_view_card").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("MODE_KARTU_AKTIF").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_focus_toggle_width").assertDoesNotExist()
        assertEquals("PC-01", latestQuery)
        assertEquals(false, latestTableMode)
    }
}
