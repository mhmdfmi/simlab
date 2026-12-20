package com.example.ui.components.documents.viewer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.HorizontalRule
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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.documents.DocxEditableBlock
import com.example.domain.documents.DocxEditableDocument
import com.example.domain.documents.DocxTextAlign
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

@Composable
fun DocxViewerEditor(
    document: DocxEditableDocument,
    isEditMode: Boolean,
    onDocumentChange: (DocxEditableDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current

    fun moveBlock(index: Int, delta: Int) {
        val target = index + delta
        if (target !in document.blocks.indices) return
        val next = document.blocks.toMutableList()
        val item = next.removeAt(index)
        next.add(target, item)
        onDocumentChange(document.copy(blocks = next))
    }

    fun replaceBlock(index: Int, block: DocxEditableBlock) {
        val next = document.blocks.toMutableList()
        next[index] = block
        onDocumentChange(document.copy(blocks = next))
    }

    fun deleteBlock(index: Int) {
        val next = document.blocks.toMutableList()
        next.removeAt(index)
        onDocumentChange(document.copy(blocks = next))
    }

    Column(modifier = modifier.fillMaxSize()) {
        if (isEditMode) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            onDocumentChange(
                                document.copy(
                                    blocks = document.blocks + DocxEditableBlock.Paragraph(
                                        text = SimlabStrings.pick(lang, "Paragraf baru...", "New paragraph...")
                                    )
                                )
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_docx_add_paragraph")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(SimlabStrings.pick(lang, "Paragraf", "Paragraph"), fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDocumentChange(
                                document.copy(
                                    blocks = document.blocks + DocxEditableBlock.Paragraph(
                                        text = SimlabStrings.pick(lang, "Judul Bagian", "Section Heading"),
                                        bold = true,
                                        isHeading = true,
                                        fontSizePt = 13.5f
                                    )
                                )
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_docx_add_heading")
                    ) {
                        Icon(Icons.Default.Title, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(SimlabStrings.pick(lang, "Judul", "Heading"), fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDocumentChange(
                                document.copy(
                                    blocks = document.blocks + DocxEditableBlock.Table(
                                        rows = listOf(
                                            listOf("Kolom 1", "Kolom 2", "Kolom 3"),
                                            listOf("", "", "")
                                        ),
                                        hasHeaderRow = true
                                    )
                                )
                            )
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("btn_docx_add_table")
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(SimlabStrings.pick(lang, "Tabel", "Table"), fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onDocumentChange(
                                document.copy(blocks = document.blocks + DocxEditableBlock.PageBreak())
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.HorizontalRule, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(SimlabStrings.pick(lang, "Halaman Baru", "Page Break"), fontSize = 11.5.sp)
                    }
                }
            }
        }

        if (!isEditMode) {
            TwoFingerZoomContainer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "docx_paper_card") {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.White,
                            shadowElevation = 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (document.blocks.isEmpty()) {
                                    Text(
                                        text = SimlabStrings.pick(lang, "Dokumen Word kosong.", "Empty Word document."),
                                        color = Color(0xFF64748B),
                                        fontSize = 12.5.sp
                                    )
                                } else {
                                    document.blocks.forEach { block ->
                                        when (block) {
                                            is DocxEditableBlock.PageBreak -> {
                                                HorizontalDivider(
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                    color = Color(0xFF94A3B8)
                                                )
                                            }
                                            is DocxEditableBlock.Paragraph -> {
                                                val textAlign = when (block.align) {
                                                    DocxTextAlign.LEFT -> TextAlign.Start
                                                    DocxTextAlign.CENTER -> TextAlign.Center
                                                    DocxTextAlign.RIGHT -> TextAlign.End
                                                }
                                                Text(
                                                    text = block.text,
                                                    color = if (block.isHeading) Color(0xFF0F766E) else Color(0xFF0F172A),
                                                    fontSize = (if (block.isHeading) maxOf(block.fontSizePt, 13.5f) else block.fontSizePt).sp,
                                                    fontWeight = if (block.bold || block.isHeading) FontWeight.Bold else FontWeight.Normal,
                                                    fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal,
                                                    textAlign = textAlign,
                                                    lineHeight = (block.fontSizePt * 1.45f).sp,
                                                    modifier = Modifier.fillMaxWidth()
                                                )
                                            }
                                            is DocxEditableBlock.Table -> {
                                                DocxTablePreview(block = block)
                                            }
                                        }
                                    }
                                }
                                if (document.footerText.isNotBlank()) {
                                    Spacer(Modifier.height(10.dp))
                                    HorizontalDivider(color = Color(0xFFE2E8F0))
                                    Text(
                                        text = document.footerText,
                                        color = Color(0xFF64748B),
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(top = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(12.dp)
                    .testTag("docx_editor_list"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = document.blocks,
                    key = { _, block -> block.id }
                ) { idx, block ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 1.dp,
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = when (block) {
                                        is DocxEditableBlock.Paragraph -> if (block.isHeading) {
                                            SimlabStrings.pick(lang, "Judul #${idx + 1}", "Heading #${idx + 1}")
                                        } else {
                                            SimlabStrings.pick(lang, "Paragraf #${idx + 1}", "Paragraph #${idx + 1}")
                                        }
                                        is DocxEditableBlock.Table -> SimlabStrings.pick(lang, "Tabel #${idx + 1}", "Table #${idx + 1}")
                                        is DocxEditableBlock.PageBreak -> SimlabStrings.pick(lang, "Pemisah Halaman", "Page Break")
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = { moveBlock(idx, -1) }
                                    ) {
                                        Icon(Icons.Default.ArrowUpward, contentDescription = SimlabStrings.pick(lang, "Naik", "Move up"), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        enabled = idx < document.blocks.lastIndex,
                                        onClick = { moveBlock(idx, 1) }
                                    ) {
                                        Icon(Icons.Default.ArrowDownward, contentDescription = SimlabStrings.pick(lang, "Turun", "Move down"), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { deleteBlock(idx) }) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = SimlabStrings.delete(lang),
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            when (block) {
                                is DocxEditableBlock.PageBreak -> {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                }
                                is DocxEditableBlock.Paragraph -> {
                                    OutlinedTextField(
                                        value = block.text,
                                        onValueChange = { replaceBlock(idx, block.copy(text = it)) },
                                        modifier = Modifier.fillMaxWidth(),
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (block.bold || block.isHeading) FontWeight.Bold else FontWeight.Normal,
                                            fontStyle = if (block.italic) FontStyle.Italic else FontStyle.Normal
                                        )
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        FilterChip(
                                            selected = block.isHeading,
                                            onClick = { replaceBlock(idx, block.copy(isHeading = !block.isHeading, bold = !block.isHeading || block.bold)) },
                                            label = { Text("H", fontWeight = FontWeight.Bold) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        FilterChip(
                                            selected = block.bold,
                                            onClick = { replaceBlock(idx, block.copy(bold = !block.bold)) },
                                            label = { Icon(Icons.Default.FormatBold, contentDescription = "Bold", modifier = Modifier.size(16.dp)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        FilterChip(
                                            selected = block.italic,
                                            onClick = { replaceBlock(idx, block.copy(italic = !block.italic)) },
                                            label = { Icon(Icons.Default.FormatItalic, contentDescription = "Italic", modifier = Modifier.size(16.dp)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        FilterChip(
                                            selected = block.align == DocxTextAlign.LEFT,
                                            onClick = { replaceBlock(idx, block.copy(align = DocxTextAlign.LEFT)) },
                                            label = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = "Left", modifier = Modifier.size(16.dp)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        FilterChip(
                                            selected = block.align == DocxTextAlign.CENTER,
                                            onClick = { replaceBlock(idx, block.copy(align = DocxTextAlign.CENTER)) },
                                            label = { Icon(Icons.Default.FormatAlignCenter, contentDescription = "Center", modifier = Modifier.size(16.dp)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                        FilterChip(
                                            selected = block.align == DocxTextAlign.RIGHT,
                                            onClick = { replaceBlock(idx, block.copy(align = DocxTextAlign.RIGHT)) },
                                            label = { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, contentDescription = "Right", modifier = Modifier.size(16.dp)) },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        )
                                    }
                                }
                                is DocxEditableBlock.Table -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        block.rows.forEachIndexed { rIdx, row ->
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                row.forEachIndexed { cIdx, cellText ->
                                                    OutlinedTextField(
                                                        value = cellText,
                                                        onValueChange = { nextVal ->
                                                            val nextRows = block.rows.toMutableList()
                                                            val nextRow = nextRows[rIdx].toMutableList()
                                                            nextRow[cIdx] = nextVal
                                                            nextRows[rIdx] = nextRow
                                                            replaceBlock(idx, block.copy(rows = nextRows))
                                                        },
                                                        modifier = Modifier.width(140.dp),
                                                        textStyle = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                                if (block.rows.size > 1) {
                                                    IconButton(onClick = {
                                                        val nextRows = block.rows.toMutableList().apply { removeAt(rIdx) }
                                                        replaceBlock(idx, block.copy(rows = nextRows))
                                                    }) {
                                                        Icon(
                                                            Icons.Default.DeleteOutline,
                                                            contentDescription = SimlabStrings.pick(lang, "Hapus baris", "Remove row"),
                                                            tint = MaterialTheme.colorScheme.error,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val cols = block.rows.firstOrNull()?.size ?: 1
                                                replaceBlock(idx, block.copy(rows = block.rows + listOf(List(cols) { "" })))
                                            },
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(SimlabStrings.pick(lang, "Tambah Baris", "Add Row"), fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DocxTablePreview(block: DocxEditableBlock.Table) {
    val colCount = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .clip(RoundedCornerShape(6.dp))
            .border(1.dp, Color(0xFF94A3B8), RoundedCornerShape(6.dp))
    ) {
        block.rows.forEachIndexed { rIdx, row ->
            val isHdr = block.hasHeaderRow && rIdx == 0
            Row(
                modifier = Modifier.background(if (isHdr) Color(0xFFCCFBF1) else Color.White)
            ) {
                for (cIdx in 0 until colCount) {
                    Box(
                        modifier = Modifier
                            .width(120.dp)
                            .border(0.5.dp, Color(0xFFCBD5E1))
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = row.getOrNull(cIdx).orEmpty(),
                            color = Color(0xFF0F172A),
                            fontSize = 11.sp,
                            fontWeight = if (isHdr) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}
