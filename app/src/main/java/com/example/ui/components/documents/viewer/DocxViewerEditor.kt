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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.HorizontalRule
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.documents.DocxEditableBlock
import com.example.domain.documents.DocxEditableDocument
import com.example.domain.documents.DocxTextAlign
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

private val DocxTextColorSwatches = listOf(
    "0F172A" to "Gelap",
    "0F766E" to "Teal",
    "DC2626" to "Merah",
    "2563EB" to "Biru",
    "B45309" to "Amber"
)

private fun parseHexOrNull(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    if (clean.length != 6) return null
    return runCatching { Color(android.graphics.Color.parseColor("#$clean")) }.getOrNull()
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
    val pages = remember(document.blocks) { document.paginateIntoPages() }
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

    val deskBg = when (readingMode) {
        DocumentReadingMode.DARK -> MaterialTheme.colorScheme.surfaceContainerLowest
        DocumentReadingMode.SEPIA -> MaterialTheme.colorScheme.surfaceContainer
        DocumentReadingMode.NORMAL -> MaterialTheme.colorScheme.surfaceContainerHighest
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
        DocumentReadingMode.NORMAL -> Color(0xFF0F766E)
        DocumentReadingMode.SEPIA -> Color(0xFF7C4D1E)
        DocumentReadingMode.DARK -> Color(0xFF5EEAD4)
    }
    val mutedInk = when (readingMode) {
        DocumentReadingMode.NORMAL -> Color(0xFF64748B)
        DocumentReadingMode.SEPIA -> Color(0xFF786248)
        DocumentReadingMode.DARK -> Color(0xFF94A3B8)
    }

    Column(modifier = modifier.fillMaxSize()) {
        ZoomableDocumentContainer(
            controller = zoomController,
            lockSingleFingerGestures = isEditMode,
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    pageSpacing = 12.dp,
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("docx_pages_pager")
                ) { pageIdx ->
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        DocxA4PaperCard(
                            pageIndex = pageIdx,
                            pageCount = pageCount,
                            blocks = pages[pageIdx],
                            footerText = document.footerText,
                            isEditMode = isEditMode,
                            isLandscape = document.isLandscape,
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
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(if (isEditMode) "docx_editor_list" else "docx_pages_list")
                ) {
                    items(count = pageCount, key = { idx -> "docx_a4_page_$idx" }) { pageIdx ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            DocxA4PaperCard(
                                pageIndex = pageIdx,
                                pageCount = pageCount,
                                blocks = pages[pageIdx],
                                footerText = document.footerText,
                                isEditMode = isEditMode,
                                isLandscape = document.isLandscape,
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
                    // Row 1: Rich text styling + Undo/Redo + block ops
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
                                        (b as DocxEditableBlock.Paragraph).copy(bold = !b.bold)
                                    }
                                },
                                label = { Icon(Icons.Default.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_docx_bold")
                            )
                            FilterChip(
                                selected = selectedParagraph.italic,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        (b as DocxEditableBlock.Paragraph).copy(italic = !b.italic)
                                    }
                                },
                                label = { Icon(Icons.Default.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_docx_italic")
                            )
                            FilterChip(
                                selected = selectedParagraph.underline,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        (b as DocxEditableBlock.Paragraph).copy(underline = !b.underline)
                                    }
                                },
                                label = { Icon(Icons.Default.FormatUnderlined, contentDescription = "Underline", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_docx_underline")
                            )
                            FilterChip(
                                selected = selectedParagraph.isHeading,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        p.copy(
                                            isHeading = !p.isHeading,
                                            bold = !p.isHeading || p.bold,
                                            fontSizePt = if (!p.isHeading) 14f else 11f
                                        )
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
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_docx_bullet")
                            )
                            IconButton(
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        val p = b as DocxEditableBlock.Paragraph
                                        p.copy(fontSizePt = (p.fontSizePt - 1f).coerceAtLeast(8f))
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
                                        p.copy(fontSizePt = (p.fontSizePt + 1f).coerceAtMost(28f))
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = SimlabStrings.pick(lang, "Perbesar font", "Increase font size"))
                            }
                            FilterChip(
                                selected = selectedParagraph.align == DocxTextAlign.LEFT,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        (b as DocxEditableBlock.Paragraph).copy(align = DocxTextAlign.LEFT)
                                    }
                                },
                                label = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = "Align left", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = selectedParagraph.align == DocxTextAlign.CENTER,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        (b as DocxEditableBlock.Paragraph).copy(align = DocxTextAlign.CENTER)
                                    }
                                },
                                label = { Icon(Icons.Default.FormatAlignCenter, contentDescription = "Align center", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            )
                            FilterChip(
                                selected = selectedParagraph.align == DocxTextAlign.RIGHT,
                                onClick = {
                                    updateBlockById(selectedParagraph.id) { b ->
                                        (b as DocxEditableBlock.Paragraph).copy(align = DocxTextAlign.RIGHT)
                                    }
                                },
                                label = { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, contentDescription = "Align right", modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.heightIn(min = 48.dp)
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
                                        .background(parseHexOrNull(hex) ?: baseInk)
                                        .border(
                                            width = if (isSel) 2.5.dp else 1.dp,
                                            color = if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = CircleShape
                                        )
                                        .semantics { contentDescription = SimlabStrings.pick(lang, "Warna teks $label", "Text color $label") }
                                        .clickable {
                                            updateBlockById(selectedParagraph.id) { b ->
                                                (b as DocxEditableBlock.Paragraph).copy(colorHex = hex)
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
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_docx_add_paragraph")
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
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_docx_add_heading")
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
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("btn_docx_add_table")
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

@Composable
private fun DocxA4PaperCard(
    pageIndex: Int,
    pageCount: Int,
    blocks: List<DocxEditableBlock>,
    footerText: String,
    isEditMode: Boolean,
    isLandscape: Boolean,
    paperBg: Color,
    baseInk: Color,
    headingInk: Color,
    mutedInk: Color,
    selectedBlockId: String?,
    onSelectBlock: (String) -> Unit,
    onUpdateBlock: (String, (DocxEditableBlock) -> DocxEditableBlock) -> Unit,
    lang: com.example.data.repository.shared.AppLanguage
) {
    val maxPaperW = if (isLandscape) 860.dp else 640.dp
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = paperBg,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = maxPaperW)
            .shadow(4.dp, RoundedCornerShape(4.dp))
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp))
            .heightIn(min = 420.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (blocks.isEmpty()) {
                Text(
                    text = SimlabStrings.pick(lang, "Halaman kosong. Tambah paragraf dari toolbar bawah.", "Empty page. Add a paragraph from the bottom toolbar."),
                    color = mutedInk,
                    fontSize = 12.sp
                )
            } else {
                blocks.forEach { block ->
                    val isSelected = isEditMode && block.id == selectedBlockId
                    when (block) {
                        is DocxEditableBlock.PageBreak -> {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp),
                                color = mutedInk.copy(alpha = 0.45f)
                            )
                        }
                        is DocxEditableBlock.Paragraph -> {
                            val resolvedAlign = when (block.align) {
                                DocxTextAlign.LEFT -> TextAlign.Start
                                DocxTextAlign.CENTER -> TextAlign.Center
                                DocxTextAlign.RIGHT -> TextAlign.End
                            }
                            val resolvedSize = (if (block.isHeading) maxOf(block.fontSizePt, 13.5f) else block.fontSizePt).sp
                            val customColor = parseHexOrNull(block.colorHex)
                            val resolvedColor = when {
                                customColor != null -> customColor
                                block.isHeading -> headingInk
                                else -> baseInk
                            }
                            val resolvedDecoration = if (block.underline) TextDecoration.Underline else TextDecoration.None
                            val textStyle = TextStyle(
                                color = resolvedColor,
                                fontSize = resolvedSize,
                                fontWeight = if (block.bold || block.isHeading) FontWeight.Bold else FontWeight.Normal,
                                fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal,
                                textDecoration = resolvedDecoration,
                                textAlign = resolvedAlign,
                                lineHeight = (block.fontSizePt * 1.45f).sp
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(4.dp))
                                    .then(
                                        if (isSelected) {
                                            Modifier
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f))
                                                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                                        } else Modifier
                                    )
                                    .padding(horizontal = if (isEditMode) 4.dp else 0.dp, vertical = if (isEditMode) 3.dp else 0.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (block.isBullet) {
                                    Text(
                                        text = "• ",
                                        style = textStyle,
                                        modifier = Modifier.padding(end = 2.dp)
                                    )
                                }
                                if (isEditMode) {
                                    BasicTextField(
                                        value = block.text,
                                        onValueChange = { nextText ->
                                            onUpdateBlock(block.id) { b ->
                                                (b as DocxEditableBlock.Paragraph).copy(text = nextText)
                                            }
                                        },
                                        textStyle = textStyle,
                                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                        modifier = Modifier
                                            .weight(1f)
                                            .onFocusChanged { fs ->
                                                if (fs.isFocused) onSelectBlock(block.id)
                                            }
                                            .clickable { onSelectBlock(block.id) }
                                    )
                                } else {
                                    Text(
                                        text = block.text,
                                        style = textStyle,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                        is DocxEditableBlock.Table -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(6.dp))
                                        } else Modifier
                                    )
                                    .clickable(enabled = isEditMode) { onSelectBlock(block.id) }
                            ) {
                                if (isEditMode) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                            .padding(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        block.rows.forEachIndexed { rIdx, row ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                row.forEachIndexed { cIdx, cellText ->
                                                    OutlinedTextField(
                                                        value = cellText,
                                                        onValueChange = { nextVal ->
                                                            onSelectBlock(block.id)
                                                            onUpdateBlock(block.id) { b ->
                                                                val tbl = b as DocxEditableBlock.Table
                                                                val nextRows = tbl.rows.toMutableList()
                                                                val nextRow = nextRows[rIdx].toMutableList()
                                                                nextRow[cIdx] = nextVal
                                                                nextRows[rIdx] = nextRow
                                                                tbl.copy(rows = nextRows)
                                                            }
                                                        },
                                                        modifier = Modifier.width(128.dp),
                                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = baseInk)
                                                    )
                                                }
                                                if (block.rows.size > 1) {
                                                    IconButton(onClick = {
                                                        onUpdateBlock(block.id) { b ->
                                                            val tbl = b as DocxEditableBlock.Table
                                                            tbl.copy(rows = tbl.rows.toMutableList().apply { removeAt(rIdx) })
                                                        }
                                                    }) {
                                                        Icon(
                                                            Icons.Default.DeleteOutline,
                                                            contentDescription = SimlabStrings.pick(lang, "Hapus baris tabel", "Remove table row"),
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                onUpdateBlock(block.id) { b ->
                                                    val tbl = b as DocxEditableBlock.Table
                                                    val cols = tbl.rows.firstOrNull()?.size ?: 1
                                                    tbl.copy(rows = tbl.rows + listOf(List(cols) { "" }))
                                                }
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(SimlabStrings.pick(lang, "Tambah Baris", "Add Row"), fontSize = 11.sp)
                                        }
                                    }
                                } else {
                                    DocxTablePreview(block = block, baseInk = baseInk, mutedInk = mutedInk)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f, fill = true))
            HorizontalDivider(color = mutedInk.copy(alpha = 0.25f))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = footerText,
                    color = mutedInk,
                    fontSize = 9.5.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${pageIndex + 1} / $pageCount",
                    color = mutedInk,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun DocxTablePreview(
    block: DocxEditableBlock.Table,
    baseInk: Color,
    mutedInk: Color
) {
    val colCount = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, mutedInk.copy(alpha = 0.55f), RoundedCornerShape(4.dp))
    ) {
        block.rows.forEachIndexed { rIdx, row ->
            val isHdr = block.hasHeaderRow && rIdx == 0
            Row(
                modifier = Modifier.background(
                    if (isHdr) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    else Color.Transparent
                )
            ) {
                for (cIdx in 0 until colCount) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .border(0.5.dp, mutedInk.copy(alpha = 0.35f))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = row.getOrNull(cIdx).orEmpty(),
                            color = baseInk,
                            fontSize = 11.sp,
                            fontWeight = if (isHdr) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}
