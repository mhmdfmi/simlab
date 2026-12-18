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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentCategory
import com.example.data.model.documents.LabDocument
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight
import com.example.ui.theme.labelFor
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.DetailRow
import com.example.ui.components.shared.JurusanBadge
import com.example.ui.components.shared.SimlabStatusBadge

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
    allowExport: Boolean = true,
    nowMs: Long = System.currentTimeMillis(),
    onPreview: (() -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val badgeVariant = when (doc.documentCategory) {
        DocumentCategory.SOP -> BadgeVariant.SUCCESS
        DocumentCategory.BERITA_ACARA -> BadgeVariant.PURPLE
        DocumentCategory.PANDUAN -> BadgeVariant.INFO
        DocumentCategory.TATA_TERTIB -> BadgeVariant.WARNING
    }
    val isReviewOverdue = doc.isReviewOverdue(nowMs)

    val titleSize = if (isCompact) 12.5.sp else 13.5.sp
    val descSize = if (isCompact) 10.5.sp else 11.5.sp
    val metaSize = if (isCompact) 9.5.sp else 10.5.sp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(if (isCompact) 12.dp else 14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isCompact) 38.dp else 44.dp)
                        .background(Color(0x200F766E), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Default.Description,
                        contentDescription = null,
                        tint = TealDark,
                        modifier = Modifier.size(if (isCompact) 20.dp else 24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val labBadge = if (doc.labId == "ALL") SimlabStrings.allLabRooms(lang) else doc.labId.ifBlank { "ALL" }
                        SimlabStatusBadge(text = labBadge, variant = BadgeVariant.INFO)
                        if (doc.majorCode.isNotBlank() && doc.majorCode != "UMUM") {
                            JurusanBadge(majorCode = doc.majorCode)
                        }
                        if (folderLabel.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .background(Color(0x187C3AED), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(10.dp))
                                Text(
                                    text = folderLabel,
                                    color = Color(0xFF7C3AED),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        SimlabStatusBadge(
                            text = doc.documentCategory.labelFor(lang),
                            variant = badgeVariant
                        )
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

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = doc.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = titleSize,
                        lineHeight = (titleSize.value + 3).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (doc.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = doc.description,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = descSize,
                            lineHeight = (descSize.value + 3).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = SimlabStrings.pick(lang, "Ukuran: ${doc.fileSize} • ", "Size: ${doc.fileSize} • ") +
                        doc.uploadedByName.ifBlank { SimlabStrings.pick(lang, "Pengelola Lab", "Lab Manager") },
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    fontSize = metaSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (onPreview != null) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x150284C7))
                                .clickable { onPreview() }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                                .testTag("btn_preview_doc_${doc.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = SimlabStrings.pick(lang, "Pratinjau", "Preview"), tint = Color(0xFF0284C7), modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = SimlabStrings.pick(lang, "Pratinjau", "Preview"),
                                color = Color(0xFF0284C7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (allowExport) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0x150F766E))
                                .clickable(enabled = !isDownloading) { onDownload() }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(12.dp),
                                    strokeWidth = 1.8.dp,
                                    color = TealDark
                                )
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null, tint = TealDark, modifier = Modifier.size(13.dp))
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isDownloading) SimlabStrings.pick(lang, "Mengunduh...", "Downloading...") else SimlabStrings.pick(lang, "Unduh", "Download"),
                                color = TealDark,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else if (onPreview == null) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = SimlabStrings.pick(lang, "Ekspor dinonaktifkan", "Export disabled"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    if (canManage) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Edit Dokumen", "Edit Document"), tint = TealLight, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Dokumen", "Delete Document"), tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                        }
                    }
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
                        colors = ButtonDefaults.buttonColors(containerColor = TealDark)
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

