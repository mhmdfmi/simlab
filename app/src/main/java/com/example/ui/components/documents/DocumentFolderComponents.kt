package com.example.ui.components.documents

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.example.data.model.documents.DocumentFolder
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealLight

fun getFolderBreadcrumbs(
    folderId: String,
    folderById: Map<String, DocumentFolder>
): List<DocumentFolder> {
    if (folderId.isBlank()) return emptyList()
    val trail = mutableListOf<DocumentFolder>()
    val visited = mutableSetOf<String>()
    var cursorId = folderId
    while (cursorId.isNotBlank() && visited.add(cursorId)) {
        val folder = folderById[cursorId] ?: break
        trail.add(folder)
        cursorId = folder.parentFolderId.trim()
    }
    return trail.reversed()
}

fun buildFolderPathLabel(
    folder: DocumentFolder,
    folderById: Map<String, DocumentFolder>
): String {
    val breadcrumbs = getFolderBreadcrumbs(folder.id, folderById)
    return if (breadcrumbs.isNotEmpty()) {
        breadcrumbs.joinToString(" / ") { it.name }
    } else {
        folder.name
    }
}

@Composable
fun FolderBreadcrumbBar(
    breadcrumbs: List<DocumentFolder>,
    onNavigateRoot: () -> Unit,
    onNavigateFolder: (DocumentFolder) -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .clickable { onNavigateRoot() }
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.FolderOpen,
                contentDescription = SimlabStrings.pick(lang, "Semua Folder", "All Folders"),
                tint = TealDark,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = SimlabStrings.pick(lang, "Semua Folder", "All Folders"),
                fontSize = 11.sp,
                fontWeight = if (breadcrumbs.isEmpty()) FontWeight.Bold else FontWeight.SemiBold,
                color = TealDark
            )
        }

        breadcrumbs.forEachIndexed { idx, folder ->
            val isLast = idx == breadcrumbs.lastIndex
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = folder.name,
                fontSize = 11.sp,
                fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                color = if (isLast) MaterialTheme.colorScheme.onSurface else TealDark,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !isLast) { onNavigateFolder(folder) }
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/**
 * Kartu folder/subfolder dokumen yang ringkas, simetris, dan setara tinggi per baris:
 * menampilkan nama folder, deskripsi, dan status/jumlah isi tanpa mencantumkan badge lab atau kategori.
 */
@Composable
fun AccessibleFolderCard(
    folder: DocumentFolder,
    childFolderCount: Int,
    docCount: Int,
    canModify: Boolean,
    isCreatorWeb: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false
) {
    val lang = LocalAppLanguage.current
    val titleFontSize = if (isCompact) 12.5.sp else 13.5.sp
    val descFontSize = if (isCompact) 10.5.sp else 11.5.sp
    val metaFontSize = if (isCompact) 10.sp else 11.sp
    val iconContainerSize = if (isCompact) 36.dp else 40.dp
    val hasContent = childFolderCount > 0 || docCount > 0
    val isSubfolder = folder.parentFolderId.isNotBlank()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 96.dp)
            .testTag("folder_card_${folder.name}")
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                if (canModify && !isCreatorWeb) TealDark.copy(alpha = 0.45f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                RoundedCornerShape(14.dp)
            )
            .clickable(onClickLabel = SimlabStrings.pick(lang, "Buka Folder ${folder.name}", "Open Folder ${folder.name}"), onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(iconContainerSize)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (isSubfolder) Color(0x187C3AED) else Color(0x200F766E)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSubfolder) Icons.Default.SubdirectoryArrowRight else Icons.Default.Folder,
                    contentDescription = null,
                    tint = if (isSubfolder) Color(0xFF7C3AED) else TealDark,
                    modifier = Modifier.size(if (isCompact) 18.dp else 20.dp)
                )
            }

            Spacer(modifier = Modifier.width(if (isCompact) 10.dp else 12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = folder.name,
                    fontSize = titleFontSize,
                    lineHeight = (titleFontSize.value + 3).sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = folder.description.ifBlank { SimlabStrings.pick(lang, "Tidak ada deskripsi folder", "No folder description") },
                    fontSize = descFontSize,
                    lineHeight = (descFontSize.value + 3).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Text(
                    text = if (hasContent) {
                        SimlabStrings.pick(
                            lang,
                            "$childFolderCount subfolder • $docCount dokumen",
                            "$childFolderCount subfolder(s) • $docCount doc(s)"
                        )
                    } else {
                        SimlabStrings.pick(
                            lang,
                            "Kosong • 0 subfolder • 0 dokumen",
                            "Empty • 0 subfolders • 0 docs"
                        )
                    },
                    fontSize = metaFontSize,
                    fontWeight = FontWeight.SemiBold,
                    color = if (hasContent) TealLight else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canModify) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_edit_user_folder_${folder.name}")
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = SimlabStrings.pick(lang, "Edit Folder", "Edit Folder"),
                            tint = TealLight,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_delete_user_folder_${folder.name}")
                    ) {
                        Icon(
                            Icons.Default.Delete,
                            contentDescription = SimlabStrings.pick(lang, "Hapus Folder", "Delete Folder"),
                            tint = Color(0xFFEF4444),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier.size(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.ChevronRight,
                        contentDescription = SimlabStrings.pick(lang, "Buka Folder", "Open Folder"),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
