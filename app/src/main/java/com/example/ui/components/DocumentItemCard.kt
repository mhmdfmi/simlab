package com.example.ui.components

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DocumentCategory
import com.example.data.model.LabDocument
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight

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
    modifier: Modifier = Modifier
) {
    val badgeVariant = when (doc.documentCategory) {
        DocumentCategory.SOP -> BadgeVariant.SUCCESS
        DocumentCategory.BERITA_ACARA -> BadgeVariant.PURPLE
        DocumentCategory.PANDUAN -> BadgeVariant.INFO
        DocumentCategory.TATA_TERTIB -> BadgeVariant.WARNING
    }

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
                        val labBadge = if (doc.labId == "ALL") "Semua Lab" else doc.labId.ifBlank { "ALL" }
                        SimlabStatusBadge(text = labBadge, variant = BadgeVariant.INFO)
                        if (doc.majorCode.isNotBlank() && doc.majorCode != "UMUM") {
                            JurusanBadge(majorCode = doc.majorCode)
                        }
                        if (doc.folderName.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .background(Color(0x187C3AED), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Default.Folder, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(10.dp))
                                Text(
                                    text = doc.folderName,
                                    color = Color(0xFF7C3AED),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        SimlabStatusBadge(
                            text = doc.documentCategory.displayName,
                            variant = badgeVariant
                        )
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
                    text = "Ukuran: ${doc.fileSize} • ${doc.uploadedByName.ifBlank { "Pengelola Lab" }}",
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    fontSize = metaSize,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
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
                            text = if (isDownloading) "Mengunduh..." else "Unduh",
                            color = TealDark,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (canManage) {
                        Spacer(modifier = Modifier.width(2.dp))
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit Dokumen", tint = TealLight, modifier = Modifier.size(16.dp))
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus Dokumen", tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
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
    onDownload: (LabDocument) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(doc.title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DetailRow("Laboratorium", if (doc.labId == "ALL") "Semua Lab" else doc.labId)
                if (doc.majorCode.isNotBlank()) {
                    DetailRow("Jurusan / Cakupan", doc.majorCode)
                }
                DetailRow("Folder", doc.folderName.ifBlank { "Umum (Tanpa Folder)" })
                DetailRow("Kategori", doc.documentCategory.displayName)
                DetailRow("Nama Berkas", if (doc.fileName.isNotBlank()) doc.fileName else "Belum terlampir")
                DetailRow("Ukuran Berkas", doc.fileSize)
                DetailRow("Tipe MIME", if (doc.mimeType.isNotBlank()) doc.mimeType else "application/pdf")
                DetailRow("Pengunggah", doc.uploadedByName.ifBlank { "Pengelola Lab" })
                DetailRow("Deskripsi", doc.description)
            }
        },
        confirmButton = {
            Button(
                onClick = { onDownload(doc) },
                colors = ButtonDefaults.buttonColors(containerColor = TealDark)
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Unduh Berkas")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}
