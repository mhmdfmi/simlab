package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.shared.Lab
import com.example.data.model.documents.LabDocument
import com.example.ui.components.documents.DocumentActionSheet
import com.example.ui.components.documents.DocumentDetailDialog
import com.example.ui.components.documents.DocumentItemCard
import com.example.ui.components.documents.DocumentsHeaderSection
import com.example.ui.theme.SimlabTheme
import com.example.util.DocumentFileTypeFilter
import com.example.util.DocumentSortOption
import com.example.util.RecordSortUtils
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w410dp-h900dp")
class DocumentsScreenAndFilterTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun recordSortUtils_filtersFileTypesAndSortsDocuments() {
        val pdfDoc = LabDocument(
            id = "d_pdf",
            title = "Beta SOP PDF",
            fileName = "sop_lab.pdf",
            mimeType = "application/pdf",
            fileSizeBytes = 250_000L,
            createdAt = Timestamp(200L, 0)
        )
        val imgDoc = LabDocument(
            id = "d_img",
            title = "Alpha Topologi",
            fileName = "topologi.png",
            mimeType = "image/png",
            fileSizeBytes = 900_000L,
            createdAt = Timestamp(100L, 0)
        )
        val officeDoc = LabDocument(
            id = "d_xlsx",
            title = "Charlie Rekap",
            fileName = "rekap.xlsx",
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            fileSizeBytes = 400_000L,
            createdAt = Timestamp(300L, 0)
        )
        val otherDoc = LabDocument(
            id = "d_pkt",
            title = "Delta Lab Sim",
            fileName = "routing.pkt",
            mimeType = "application/octet-stream",
            fileSizeBytes = 120_000L,
            createdAt = Timestamp(150L, 0)
        )

        val allDocs = listOf(pdfDoc, imgDoc, officeDoc, otherDoc)

        assertEquals(listOf(pdfDoc), allDocs.filter { RecordSortUtils.matchesDocumentFileType(it, DocumentFileTypeFilter.PDF) })
        assertEquals(listOf(imgDoc), allDocs.filter { RecordSortUtils.matchesDocumentFileType(it, DocumentFileTypeFilter.IMAGE) })
        assertEquals(listOf(officeDoc), allDocs.filter { RecordSortUtils.matchesDocumentFileType(it, DocumentFileTypeFilter.OFFICE) })
        assertEquals(listOf(otherDoc), allDocs.filter { RecordSortUtils.matchesDocumentFileType(it, DocumentFileTypeFilter.OTHER) })
        assertEquals(allDocs, allDocs.filter { RecordSortUtils.matchesDocumentFileType(it, DocumentFileTypeFilter.ALL) })

        assertEquals(
            listOf("d_xlsx", "d_pdf", "d_pkt", "d_img"),
            RecordSortUtils.sortDocuments(allDocs, DocumentSortOption.NEWEST).map { it.id }
        )
        assertEquals(
            listOf("d_img", "d_pkt", "d_pdf", "d_xlsx"),
            RecordSortUtils.sortDocuments(allDocs, DocumentSortOption.OLDEST).map { it.id }
        )
        assertEquals(
            listOf("d_img", "d_pdf", "d_xlsx", "d_pkt"),
            RecordSortUtils.sortDocuments(allDocs, DocumentSortOption.NAME_ASC).map { it.id }
        )
        assertEquals(
            listOf("d_img", "d_xlsx", "d_pdf", "d_pkt"),
            RecordSortUtils.sortDocuments(allDocs, DocumentSortOption.SIZE_DESC).map { it.id }
        )
    }

    @Test
    fun documentsHeaderSection_triggersSortOptionAndFileTypeFilter() {
        var selectedSort = DocumentSortOption.NEWEST
        var selectedFileType = DocumentFileTypeFilter.ALL

        composeRule.setContent {
            SimlabTheme {
                Column(
                    modifier = Modifier
                        .width(380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    DocumentsHeaderSection(
                        isPermanentCreator = false,
                        activeMajorLabel = "TKJ",
                        canCreateContent = true,
                        isCreatorWeb = false,
                        currentOpenFolder = null,
                        searchQuery = "",
                        onSearchQueryChange = {},
                        scopedLabs = listOf(Lab(id = "TKJ1", code = "TKJ1", name = "Lab TKJ 1")),
                        activeLabFilter = "TKJ1",
                        onSelectLabFilter = {},
                        docs = emptyList(),
                        visibleFolders = emptyList(),
                        folderById = emptyMap(),
                        selectedFolderFilter = null,
                        onSelectFolderFilter = {},
                        breadcrumbs = emptyList(),
                        selectedCategoryFilter = null,
                        onSelectCategoryFilter = {},
                        onCreateFolderClick = {},
                        onNavigateToDocumentManagement = {},
                        selectedSortOption = selectedSort,
                        onSelectSortOption = { selectedSort = it },
                        selectedFileTypeFilter = selectedFileType,
                        onSelectFileTypeFilter = { selectedFileType = it }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("input_search_docs").assertIsDisplayed()

        // Filter kini dibuka lewat bottom sheet dan diterapkan saat menekan tombol Tampilkan
        composeRule.onNodeWithTag("btn_filter_documents").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PDF").performClick()
        // Sebelum tombol Tampilkan ditekan, filter masih berupa draft
        assertEquals(DocumentFileTypeFilter.ALL, selectedFileType)
        composeRule.onNodeWithTag("btn_apply_doc_filters").performClick()
        composeRule.waitForIdle()
        assertEquals(DocumentFileTypeFilter.PDF, selectedFileType)

        composeRule.onNodeWithTag("btn_sort_documents").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Nama A–Z").performClick()
        assertEquals(DocumentSortOption.NAME_ASC, selectedSort)
    }

    @Test
    fun documentItemCard_showsOverdueAndProtectedBadgesAndHidesDownloadWhenExportDisabled() {
        val protectedDoc = LabDocument(
            id = "doc_protected_1",
            labId = "TKJ1",
            title = "SOP Rahasia Lab",
            category = DocumentCategory.SOP.code,
            description = "Dokumen internal hanya pratinjau.",
            fileName = "sop_rahasia.pdf",
            fileSize = "1.5 MB",
            uploadedByName = "Kepala Lab",
            reviewDueAtMs = 1_000L
        )
        var previewClicked = false

        var moreClicked = false

        composeRule.setContent {
            SimlabTheme {
                Box(modifier = Modifier.width(380.dp).height(260.dp)) {
                    DocumentItemCard(
                        doc = protectedDoc,
                        canManage = false,
                        onClick = {},
                        onDownload = {},
                        onEdit = {},
                        onDelete = {},
                        folderLabel = "SOP Wajib",
                        showFolderPath = true,
                        allowExport = false,
                        nowMs = 5_000L,
                        onPreview = { previewClicked = true },
                        onMoreClick = { moreClicked = true }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Perlu ditinjau").assertIsDisplayed()
        composeRule.onNodeWithText("Terproteksi").assertIsDisplayed()
        composeRule.onNodeWithText("SOP Wajib").assertIsDisplayed()
        composeRule.onNodeWithTag("btn_preview_doc_doc_protected_1").assertIsDisplayed().performClick()
        assertTrue(previewClicked)
        composeRule.onNodeWithTag("btn_more_doc_doc_protected_1").assertIsDisplayed().performClick()
        assertTrue(moreClicked)
        composeRule.onNodeWithText("Unduh").assertDoesNotExist()
    }

    @Test
    fun documentActionSheet_showsDownloadOnlyWhenExportAllowed() {
        val exportableDoc = LabDocument(
            id = "doc_open_1",
            labId = "TKJ1",
            title = "Modul Praktikum",
            category = DocumentCategory.PANDUAN.code,
            fileName = "modul.pdf",
            fileSize = "800 KB",
            reviewDueAtMs = 0L
        )
        var downloadClicked = false
        var previewClicked = false

        composeRule.setContent {
            SimlabTheme {
                DocumentActionSheet(
                    doc = exportableDoc,
                    allowExport = true,
                    canManage = true,
                    onPreview = { previewClicked = true },
                    onDownload = { downloadClicked = true },
                    onShowDetail = {},
                    onEdit = {},
                    onDelete = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Unduh").assertIsDisplayed().performClick()
        assertTrue(downloadClicked)
        assertFalse(previewClicked)
    }

    @Test
    fun documentDetailDialog_respectsAllowExportAndOverdueReviewStatus() {
        val overdueProtectedDoc = LabDocument(
            id = "doc_detail_1",
            labId = "TKJ1",
            title = "Tata Tertib Lab TKJ",
            category = DocumentCategory.TATA_TERTIB.code,
            description = "Harap dibaca sebelum praktikum.",
            fileName = "tatib.pdf",
            fileSize = "320 KB",
            uploadedByName = "Staf Lab",
            reviewDueAtMs = 2_000L
        )
        var previewTriggered = false

        composeRule.setContent {
            SimlabTheme {
                DocumentDetailDialog(
                    doc = overdueProtectedDoc,
                    onDismiss = {},
                    onDownload = {},
                    allowExport = false,
                    nowMs = 10_000L,
                    onPreview = { previewTriggered = true }
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Perlu ditinjau ulang").assertIsDisplayed()
        composeRule.onNodeWithText("Hanya pratinjau internal").assertIsDisplayed()
        composeRule.onNodeWithText("Pratinjau").assertIsDisplayed().performClick()
        assertTrue(previewTriggered)
        composeRule.onNodeWithText("Unduh Berkas").assertDoesNotExist()
        assertFalse(overdueProtectedDoc.reviewDueAtMs <= 0L)
    }
}
