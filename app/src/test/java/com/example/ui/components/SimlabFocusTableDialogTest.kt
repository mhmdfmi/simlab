package com.example.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SimlabTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import com.example.ui.components.shared.ConditionFilterChip
import com.example.ui.components.shared.SimlabFocusTableButton
import com.example.ui.components.shared.SimlabFocusTableDialog
import com.example.ui.components.shared.SimlabSortMenuChip
import com.example.ui.components.shared.SimlabSpeedDialAction
import com.example.ui.components.shared.SimlabSpeedDialFabColumn
import com.example.ui.components.shared.SimlabTableToolbarHeader
import com.example.ui.components.shared.SimlabToolbarActionChip
import com.example.ui.components.shared.SimlabViewModeToggle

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

    @Test
    fun toolbarHeader_rendersExportFocusAndViewToggleOnSingleRowAt360dp() {
        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(360.dp)) {
                    var isTable by remember { mutableStateOf(true) }
                    SimlabTableToolbarHeader(
                        countText = "15 Aset • 243/244 Unit",
                        sortContent = {
                            SimlabSortMenuChip(
                                options = listOf("Terbaru", "Nama A-Z"),
                                selectedOption = "Terbaru",
                                optionLabel = { it },
                                onSelect = {},
                                testTag = "btn_test_sort"
                            )
                        },
                        exportAction = { compact ->
                            SimlabToolbarActionChip(
                                label = "Ekspor",
                                icon = Icons.Default.Share,
                                accentColor = Color(0xFF10B981),
                                compact = compact,
                                onClick = {},
                                modifier = Modifier.testTag("btn_test_export")
                            )
                        },
                        focusButton = { compact ->
                            SimlabFocusTableButton(
                                onClick = {},
                                testTag = "btn_test_focus",
                                compact = compact
                            )
                        },
                        viewToggle = { compact ->
                            SimlabViewModeToggle(
                                isTableMode = isTable,
                                onModeChange = { isTable = it },
                                compact = compact
                            )
                        }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        val exportBounds = composeRule.onNodeWithTag("btn_test_export").assertIsDisplayed().getBoundsInRoot()
        val focusBounds = composeRule.onNodeWithTag("btn_test_focus").assertIsDisplayed().getBoundsInRoot()
        val tableBounds = composeRule.onNodeWithTag("btn_view_table").assertIsDisplayed().getBoundsInRoot()
        val cardBounds = composeRule.onNodeWithTag("btn_view_card").assertIsDisplayed().getBoundsInRoot()

        assertTrue(
            "All toolbar actions should sit on one horizontal row",
            abs(exportBounds.top.value - focusBounds.top.value) <= 6f &&
                abs(focusBounds.top.value - tableBounds.top.value) <= 6f
        )
        assertTrue(
            "Buttons must not overlap horizontally",
            exportBounds.right.value <= focusBounds.left.value &&
                focusBounds.right.value <= tableBounds.left.value
        )
        assertTrue("Toggle must stay inside 360dp width", cardBounds.right.value <= 360.5f)
    }

    @Test
    fun speedDialFabColumn_expandsUpwardAndRemainsVisibleWithoutMainFab() {
        var clickedQr = 0

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(360.dp).height(420.dp)) {
                    var expanded by remember { mutableStateOf(false) }
                    SimlabSpeedDialFabColumn(
                        actions = listOf(
                            SimlabSpeedDialAction(
                                label = "Pindai QR",
                                icon = Icons.Default.QrCodeScanner,
                                accentColor = Color(0xFF0F766E),
                                testTag = "btn_sd_qr",
                                onClick = { clickedQr++ }
                            ),
                            SimlabSpeedDialAction(
                                label = "Label QR",
                                icon = Icons.Default.Print,
                                accentColor = Color(0xFF0284C7),
                                testTag = "btn_sd_labels",
                                onClick = {}
                            )
                        ),
                        expanded = expanded,
                        onExpandedChange = { expanded = it },
                        toggleTestTag = "fab_sd_toggle",
                        mainFab = null,
                        modifier = Modifier.align(Alignment.BottomEnd)
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("btn_sd_qr").assertDoesNotExist()
        val toggleBounds = composeRule.onNodeWithTag("fab_sd_toggle").assertIsDisplayed().getBoundsInRoot()

        composeRule.onNodeWithTag("fab_sd_toggle").performClick()
        composeRule.waitForIdle()

        val qrBounds = composeRule.onNodeWithTag("btn_sd_qr").assertIsDisplayed().getBoundsInRoot()
        composeRule.onNodeWithText("Pindai QR").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_sd_labels").assertIsDisplayed()
        assertTrue(
            "Speed-dial action should expand upward above toggle",
            qrBounds.bottom.value < toggleBounds.top.value
        )

        composeRule.onNodeWithTag("btn_sd_qr").performClick()
        composeRule.waitForIdle()
        assertEquals(1, clickedQr)
        composeRule.onNodeWithTag("btn_sd_qr").assertDoesNotExist()
    }
}
