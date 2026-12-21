package com.example.ui.components.documents.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.documents.DocxEditableBlock
import com.example.domain.documents.DocxEditableDocument
import com.example.domain.documents.DocxTextAlign
import com.example.domain.documents.DocxTextRun
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

private val DocxTextColorSwatches = listOf(
    "0F172A" to "Gelap",
    "0F766E" to "Teal",
    "DC2626" to "Merah",
    "2563EB" to "Biru",
    "B45309" to "Amber"
)

private fun DocxEditableBlock.Paragraph.applyUniformRunChange(
    transform: (DocxTextRun) -> DocxTextRun
): DocxEditableBlock.Paragraph {
    val updatedRuns = effectiveRuns().map(transform)
    return copy(runs = updatedRuns)
}

@Composable
fun DocxViewerEditor(
    document: DocxEditableDocument,
    isEditMode: Boolean,
    onDocumentChange: (DocxEditableDocument) -> Unit,
    modifier: Modifier = Modifier,
    layoutMode: DocumentLayoutMode = DocumentLayoutMode.CONTINUOUS_VERTICAL,
    readingMode: DocumentReadingMode = DocumentReadingMode.NORMAL,
    zoomController: DocumentZoomController = rememberDocumentZoomController(),
    onPageInfoChanged: ((currentPage: Int, totalPages: Int) -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val pages = remember(
        document.blocks,
        document.paperSize,
        document.customWidthTwips,
        document.customHeightTwips,
        document.isLandscape,
        document.margins
    ) { document.paginateIntoPages() }
    val pageCount = pages.size.coerceAtLeast(1)

    val undoStack = remember { mutableStateListOf<DocxEditableDocument>() }
    val redoStack = remember { mutableStateListOf<DocxEditableDocument>() }
    var selectedBlockId by remember(document.blocks.size) {
        mutableStateOf(
            document.blocks.firstOrNull { it is DocxEditableBlock.Paragraph }?.id
                ?: document.blocks.firstOrNull()?.id
        )
    }

    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(initialPage = 0) { pageCount }
    val visibleVerticalPage by remember {
        derivedStateOf { listState.firstVisibleItemIndex.coerceIn(0, (pageCount - 1).coerceAtLeast(0)) }
    }

    LaunchedEffect(layoutMode, visibleVerticalPage, pagerState.currentPage, pageCount) {
        val current = if (layoutMode == DocumentLayoutMode.HORIZONTAL_PAGER) pagerState.currentPage else visibleVerticalPage
        onPageInfoChanged?.invoke(current, pageCount)
    }

    fun pushChange(next: DocxEditableDocument, recordUndo: Boolean = true) {
        if (recordUndo && next != document) {
            undoStack.add(document)
            if (undoStack.size > 30) undoStack.removeAt(0)
            redoStack.clear()
        }
        onDocumentChange(next)
    }

    fun updateBlockById(id: String, recordUndo: Boolean = true, transform: (DocxEditableBlock) -> DocxEditableBlock) {
        val idx = document.blocks.indexOfFirst { it.id == id }
        if (idx < 0) return
        val next = document.blocks.toMutableList()
        next[idx] = transform(next[idx])
        pushChange(document.copy(blocks = next), recordUndo = recordUndo)
    }

    fun moveSelectedBlock(delta: Int) {
        val id = selectedBlockId ?: return
        val idx = document.blocks.indexOfFirst { it.id == id }
        val target = idx + delta
        if (idx < 0 || target !in document.blocks.indices) return
        val next = document.blocks.toMutableList()
        val item = next.removeAt(idx)
        next.add(target, item)
        pushChange(document.copy(blocks = next))
    }

    fun deleteSelectedBlock() {
        val id = selectedBlockId ?: return
        val idx = document.blocks.indexOfFirst { it.id == id }
        if (idx < 0) return
        val next = document.blocks.toMutableList().apply { removeAt(idx) }
        selectedBlockId = next.getOrNull(idx.coerceAtMost(next.lastIndex))?.id
        pushChange(document.copy(blocks = next))
    }

    val selectedParagraph = document.blocks
        .firstOrNull { it.id == selectedBlockId } as? DocxEditableBlock.Paragraph

    // Crisp WPS-style reading desk background behind full-width white paper sheets
    val deskBg = when (readingMode) {
        DocumentReadingMode.DARK -> MaterialTheme.colorScheme.surfaceContainerLowest
        DocumentReadingMode.SEPIA -> MaterialTheme.colorScheme.surfaceContainer
        DocumentReadingMode.NORMAL -> Color(0xFFECEEF2)
    }
    val paperBg = when (readingMode) {
        DocumentReadingMode.NORMAL -> Color.White
        DocumentReadingMode.SEPIA -> Color(0xFFFBF3E4)
        DocumentReadingMode.DARK -> Color(0xFF1F242D)
    }
    val baseInk = when (readingMode) {
        DocumentReadingMode.NORMAL -> Color(0xFF0F172A)
        DocumentReadingMode.SEPIA -> Color(0xFF3E2F1E)
        DocumentReadingMode.DARK -> Color(0xFFE2E8F0)
    }
    val headingInk = when (readingMode) {
        DocumentReadingMode.NORMAL -> Color(0xFF0F172A)
        DocumentReadingMode.SEPIA -> Color(0xFF5C3A14)
        DocumentReadingMode.DARK -> Color(0xFFF1F5F9)
    }
    val mutedInk = when (readingMode) {
        DocumentReadingMode.NORMAL -> Color(0xFF64748B)
        DocumentReadingMode.SEPIA -> Color(0xFF786248)
        DocumentReadingMode.DARK -> Color(0xFF94A3B8)
    }

    val verticalScrollConsumer: ((Float) -> Float)? = if (layoutMode != DocumentLayoutMode.HORIZONTAL_PAGER) {
        remember(listState) {
            { deltaPx -> listState.dispatchRawDelta(deltaPx) }
        }
    } else {
        null
    }

    Column(modifier = modifier.fillMaxSize()) {
        ZoomableDocumentContainer(
            controller = zoomController,
            lockSingleFingerGestures = false,
            allowDoubleTapZoom = !isEditMode,
            verticalScrollConsumer = verticalScrollConsumer,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(deskBg)
        ) { currentScale ->
            val enableScroll = currentScale <= 1.01f
            if (layoutMode == DocumentLayoutMode.HORIZONTAL_PAGER) {
                HorizontalPager(
                    state = pagerState,
                    userScrollEnabled = enableScroll,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    pageSpacing = 10.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("docx_pages_pager")
                ) { pageIdx ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        ProportionalDocxPage(
                            document = document,
                            pageIndex = pageIdx,
                            pageCount = pageCount,
                            blocks = pages[pageIdx],
                            isEditMode = isEditMode,
                            readingMode = readingMode,
                            paperBg = paperBg,
                            baseInk = baseInk,
                            headingInk = headingInk,
                            mutedInk = mutedInk,
                            selectedBlockId = selectedBlockId,
                            onSelectBlock = { selectedBlockId = it },
                            onUpdateBlock = { id, transform -> updateBlockById(id, recordUndo = false, transform = transform) },
                            lang = lang
                        )
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    userScrollEnabled = enableScroll,
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(if (isEditMode) "docx_editor_list" else "docx_pages_list")
                ) {
                    items(count = pageCount, key = { idx -> "docx_print_page_$idx" }) { pageIdx ->
                        ProportionalDocxPage(
                            document = document,
                            pageIndex = pageIdx,
                            pageCount = pageCount,
                            blocks = pages[pageIdx],
                            isEditMode = isEditMode,
                            readingMode = readingMode,
                            paperBg = paperBg,
                            baseInk = baseInk,
                            headingInk = headingInk,
                            mutedInk = mutedInk,
                            selectedBlockId = selectedBlockId,
                            onSelectBlock = { selectedBlockId = it },
                            onUpdateBlock = { id, transform -> updateBlockById(id, recordUndo = false, transform = transform) },
                            lang = lang
                        )
                    }
                }
            }
        }

        // Contextual Bottom Formatting Toolbar (WPS Office style)
        if (isEditMode) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier.testTag("docx_contextual_toolbar")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Row 1: Rich text styling + Undo/Redo + Alignments (including Justify)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            enabled = undoStack.isNotEmpty(),
                            onClick = {
                                val prev = undoStack.removeAt(undoStack.lastIndex)
                                redoStack.add(document)
                                onDocumentChange(prev)
                            },
                            modifier = Modifier.testTag("btn_docx_undo")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = SimlabStrings.pick(lang, "Urungkan", "Undo"))
                        }
                        IconButton(
                            enabled = redoStack.isNotEmpty(),
                            onClick = {
                                val next = redoStack.removeAt(redoStack.lastIndex)
                                undoStack.add(document)
                                onDocumentChange(next)
                            },
                            modifier = Modifier.testTag("btn_docx_redo")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = SimlabStrings.pick(lang, "Ulangi", "Redo"))
                        }
                        if (selectedParagraph != null) {
                            FilterChip(
                                selected = selectedParagraph.bold,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        val target = !p.bold
                                        p.copy(bold = target).applyUniformRunChange { it.copy(bold = target) }
                                    }
                                },
                                label = { Icon(Icons.Default.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_bold")
                            )
                            FilterChip(
                                selected = selectedParagraph.italic,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        val target = !p.italic
                                        p.copy(italic = target).applyUniformRunChange { it.copy(italic = target) }
                                    }
                                },
                                label = { Icon(Icons.Default.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_italic")
                            )
                            FilterChip(
                                selected = selectedParagraph.underline,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        val target = !p.underline
                                        p.copy(underline = target).applyUniformRunChange { it.copy(underline = target) }
                                    }
                                },
                                label = { Icon(Icons.Default.FormatUnderlined, contentDescription = "Underline", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_underline")
                            )
                            FilterChip(
                                selected = selectedParagraph.isHeading,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        val nextH = !p.isHeading
                                        val nextSize = if (nextH) 14f else 11f
                                        p.copy(isHeading = nextH, bold = nextH || p.bold, fontSizePt = nextSize)
                                            .applyUniformRunChange { it.copy(bold = nextH || it.bold, fontSizePt = nextSize) }
                                    }
                                },
                                label = { Text("H", fontWeight = FontWeight.Bold) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = selectedParagraph.isBullet,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        p.copy(isBullet = !p.isBullet)
                                    }
                                },
                                label = {
                                    Icon(
                                        Icons.AutoMirrored.Filled.FormatListBulleted,
                                        contentDescription = SimlabStrings.pick(lang, "Daftar poin", "Bullet list"),
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_bullet")
                            )
                            IconButton(
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        val nextPt = (p.fontSizePt - 1f).coerceAtLeast(8f)
                                        p.copy(fontSizePt = nextPt).applyUniformRunChange { it.copy(fontSizePt = nextPt) }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Remove, contentDescription = SimlabStrings.pick(lang, "Perkecil font", "Decrease font size"))
                            }
                            Text(
                                text = "${selectedParagraph.fontSizePt.toInt()}pt",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        val nextPt = (p.fontSizePt + 1f).coerceAtMost(28f)
                                        p.copy(fontSizePt = nextPt).applyUniformRunChange { it.copy(fontSizePt = nextPt) }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Perbesar font", "Increase font size"))
                            }
                            FilterChip(
                                selected = selectedParagraph.align == DocxTextAlign.LEFT,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { (it as DocxEditableBlock.Paragraph).copy(align = DocxTextAlign.LEFT) }
                                },
                                label = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = "Align left", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = selectedParagraph.align == DocxTextAlign.CENTER,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { (it as DocxEditableBlock.Paragraph).copy(align = DocxTextAlign.CENTER) }
                                },
                                label = { Icon(Icons.Default.FormatAlignCenter, contentDescription = "Align center", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = selectedParagraph.align == DocxTextAlign.RIGHT,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { (it as DocxEditableBlock.Paragraph).copy(align = DocxTextAlign.RIGHT) }
                                },
                                label = { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, contentDescription = "Align right", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = selectedParagraph.align == DocxTextAlign.JUSTIFY,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { (it as DocxEditableBlock.Paragraph).copy(align = DocxTextAlign.JUSTIFY) }
                                },
                                label = { Icon(Icons.Default.FormatAlignJustify, contentDescription = "Justify", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_justify")
                            )
                        }
                    }

                    // Row 2: Text colors + Insert/Reorder/Delete block controls
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedParagraph != null) {
                            DocxTextColorSwatches.forEach { (hex, label) ->
                                val isSel = selectedParagraph.colorHex.equals(hex, true)
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(parseDocxHexColor(hex) ?: baseInk)
                                        .border(
                                            width = if (isSel) 2.5.dp else 1.dp,
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .semantics { contentDescription = SimlabStrings.pick(lang, "Warna teks $label", "Text color $label") }
                                        .clickable {
                                            updateBlockById(selectedParagraph.id) { b ->
                                                (b as DocxEditableBlock.Paragraph)
                                                    .copy(colorHex = hex)
                                                    .applyUniformRunChange { it.copy(colorHex = hex) }
                                            }
                                        }
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        OutlinedButton(
                            onClick = {
                                val added = DocxEditableBlock.Paragraph(
                                    text = SimlabStrings.pick(lang, "Paragraf baru...", "New paragraph...")
                                )
                                selectedBlockId = added.id
                                pushChange(document.copy(blocks = document.blocks + added))
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_add_paragraph")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(SimlabStrings.pick(lang, "Paragraf", "Paragraph"), fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val added = DocxEditableBlock.Paragraph(
                                    text = SimlabStrings.pick(lang, "Judul Bagian", "Section Heading"),
                                    bold = true,
                                    isHeading = true,
                                    fontSizePt = 14f
                                )
                                selectedBlockId = added.id
                                pushChange(document.copy(blocks = document.blocks + added))
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_add_heading")
                        ) {
                            Icon(Icons.Default.Title, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(SimlabStrings.pick(lang, "Judul", "Heading"), fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val added = DocxEditableBlock.Table(
                                    rows = listOf(listOf("Kolom 1", "Kolom 2", "Kolom 3"), listOf("", "", "")),
                                    hasHeaderRow = true
                                )
                                selectedBlockId = added.id
                                pushChange(document.copy(blocks = document.blocks + added))
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("btn_docx_add_table")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(SimlabStrings.pick(lang, "Tabel", "Table"), fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                pushChange(document.copy(blocks = document.blocks + DocxEditableBlock.PageBreak()))
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.HorizontalRule, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(SimlabStrings.pick(lang, "Hal Baru", "Break"), fontSize = 11.sp)
                        }
                        if (selectedBlockId != null) {
                            IconButton(onClick = { moveSelectedBlock(-1) }) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = SimlabStrings.pick(lang, "Naikkan blok", "Move block up"), modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { moveSelectedBlock(1) }) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = SimlabStrings.pick(lang, "Turunkan blok", "Move block down"), modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { deleteSelectedBlock() }) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = SimlabStrings.pick(lang, "Hapus blok terpilih", "Delete selected block"),
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
