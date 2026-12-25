package com.example.ui.components.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.LabDocument
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.labelFor
import com.example.util.DocumentFileTypeFilter
import com.example.util.RecordSortUtils

/**
 * Baris berkas ringkas bergaya file explorer (min 72.dp):
 * ikon tipe berkas, judul maks 2 baris, meta singkat (lab • kategori • ukuran),
 * opsional path folder kecil saat hasil pencarian/filter datar,
 * badge hanya untuk status perlu ditinjau / terproteksi, dan menu aksi (:).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DocumentItemCard(
    doc: LabDocument,
    canManage: Boolean,
    isDownloading: Boolean = false,
    isCompact: Boolean = false,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    folderLabel: String = doc.folderName,
    showFolderPath: Boolean = false,
    allowExport: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
    onPreview: (() -> Unit)? = null,
    onMoreClick: (() -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val subfolderAccent = rememberSubfolderAccentColor()
    val isReviewOverdue = doc.isReviewOverdue(nowMs)

    val (fileIcon, fileIconTint) = when {
        RecordSortUtils.matchesDocumentFileType(doc, DocumentFileTypeFilter.PDF) ->
            Icons.Default.PictureAsPdf to MaterialTheme.colorScheme.error
        RecordSortUtils.matchesDocumentFileType(doc, DocumentFileTypeFilter.IMAGE) ->
            Icons.Default.Image to (if (isDark) Color(0xFF38BDF8) else Color(0xFF0284C7))
        RecordSortUtils.matchesDocumentFileType(doc, DocumentFileTypeFilter.OFFICE) ->
            Icons.Default.Description to primary
        else ->
            Icons.AutoMirrored.Filled.InsertDriveFile to MaterialTheme.colorScheme.onSurfaceVariant
    }

    val titleSize = if (isCompact) 12.5.sp else 13.5.sp
    val metaSize = if (isCompact) 10.sp else 11.sp
    val iconContainerSize = if (isCompact) 36.dp else 40.dp
    val labText = if (doc.labId == "ALL") {
        SimlabStrings.allLabRooms(lang)
    } else {
        doc.labId.ifBlank { null }
    }
    val metaLine = listOfNotNull(
        labText,
        doc.documentCategory.shortLabelFor(lang),
        doc.fileSize.ifBlank { null }
    ).joinToString(" • ")

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clickable(
                onClickLabel = SimlabStrings.pick(lang, "Pratinjau ${doc.title}", "Preview ${doc.title}"),
                onClick = { onPreview?.invoke() ?: onClick() }
            )
            .testTag("btn_preview_doc_${doc.id}")
            .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(iconContainerSize)
                    .clip(RoundedCornerShape(10.dp))
                    .background(fileIconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = fileIcon,
                    contentDescription = null,
                    tint = fileIconTint,
                    modifier = Modifier.size(if (isCompact) 18.dp else 20.dp)
                )
            }

            Spacer(modifier = Modifier.width(if (isCompact) 10.dp else 12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = doc.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = titleSize,
                    lineHeight = (titleSize.value + 3).sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = metaLine,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = metaSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (showFolderPath && folderLabel.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = null,
                            tint = subfolderAccent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = folderLabel,
                            color = subfolderAccent,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (isReviewOverdue || !allowExport) {
                    Spacer(modifier = Modifier.height(1.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (isReviewOverdue) {
                            SimlabStatusBadge(
                                text = SimlabStrings.pick(lang, "Perlu ditinjau", "Review due"),
                                variant = BadgeVariant.WARNING
                            )
                        }
                        if (!allowExport) {
                            SimlabStatusBadge(
                                text = SimlabStrings.pick(lang, "Terproteksi", "Protected"),
                                variant = BadgeVariant.NEUTRAL
                            )
                        }
                    }
                }
            }

            if (isDownloading) {
                Box(
                    modifier = Modifier.size(48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = primary
                    )
                }
            } else {
                IconButton(
                    onClick = { onMoreClick?.invoke() ?: onClick() },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("btn_more_doc_${doc.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = SimlabStrings.pick(lang, "Aksi Berkas ${doc.title}", "Actions for File ${doc.title}"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DocumentDetailDialog(
    doc: LabDocument,
    onDismiss: () -> Unit,
    onDownload: (LabDocument) -> Unit,
    allowExport: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
    onPreview: ((LabDocument) -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(doc.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow(SimlabStrings.labRoom(lang), if (doc.labId == "ALL") SimlabStrings.allLabRooms(lang) else doc.labId)
                if (doc.majorCode.isNotBlank()) {
                    DetailRow(SimlabStrings.pick(lang, "Jurusan / Cakupan", "Major / Scope"), doc.majorCode)
                }
                DetailRow(SimlabStrings.pick(lang, "Folder", "Folder"), doc.folderName.ifBlank { SimlabStrings.pick(lang, "Umum (Tanpa Folder)", "General (No Folder)") })
                DetailRow(SimlabStrings.pick(lang, "Kategori", "Category"), doc.documentCategory.labelFor(lang))
                DetailRow(SimlabStrings.pick(lang, "Nama Berkas", "File Name"), if (doc.fileName.isNotBlank()) doc.fileName else SimlabStrings.pick(lang, "Belum terlampir", "Not attached"))
                DetailRow(SimlabStrings.pick(lang, "Ukuran Berkas", "File Size"), doc.fileSize)
                DetailRow(SimlabStrings.pick(lang, "Tipe MIME", "MIME Type"), if (doc.mimeType.isNotBlank()) doc.mimeType else "application/pdf")
                DetailRow(SimlabStrings.pick(lang, "Pengunggah", "Uploaded By"), doc.uploadedByName.ifBlank { SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager") })
                if (doc.reviewDueAtMs > 0L) {
                    val statusLabel = if (doc.isReviewOverdue(nowMs)) {
                        SimlabStrings.pick(lang, "Perlu ditinjau ulang", "Review overdue")
                    } else {
                        SimlabStrings.pick(lang, "Terjadwal peninjauan", "Review scheduled")
                    }
                    DetailRow(SimlabStrings.pick(lang, "Status Tinjau", "Review Status"), statusLabel)
                }
                if (!allowExport) {
                    DetailRow(
                        SimlabStrings.pick(lang, "Kebijakan Ekspor", "Export Policy"),
                        SimlabStrings.pick(lang, "Hanya pratinjau internal", "In-app preview only")
                    )
                }
                DetailRow(SimlabStrings.pick(lang, "Deskripsi", "Description"), doc.description)
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onPreview != null) {
                    OutlinedButton(onClick = { onPreview(doc) }) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(SimlabStrings.pick(lang, "Pratinjau", "Preview"))
                    }
                }
                if (allowExport) {
                    Button(
                        onClick = { onDownload(doc) },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(SimlabStrings.pick(lang, "Unduh Berkas", "Download File"))
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(SimlabStrings.close(lang))
            }
        }
    )
}
