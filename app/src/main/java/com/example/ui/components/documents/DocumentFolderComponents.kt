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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SubdirectoryArrowRight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.documents.DocumentFolder
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings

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
    val primary = MaterialTheme.colorScheme.primary
    val navigateUp: () -> Unit = {
        if (breadcrumbs.size <= 1) {
            onNavigateRoot()
        } else {
            onNavigateFolder(breadcrumbs[breadcrumbs.lastIndex - 1])
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(end = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = navigateUp,
            modifier = Modifier
                .size(48.dp)
                .testTag("btn_folder_navigate_up")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = SimlabStrings.pick(lang, "Kembali ke folder sebelumnya", "Back to parent folder"),
                tint = primary,
                modifier = Modifier.size(18.dp)
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = SimlabStrings.pick(lang, "Dokumen", "Documents"),
                fontSize = 12.sp,
                fontWeight = if (breadcrumbs.isEmpty()) FontWeight.Bold else FontWeight.SemiBold,
                color = if (breadcrumbs.isEmpty()) MaterialTheme.colorScheme.onSurface else primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onNavigateRoot)
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )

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
                    fontSize = 12.sp,
                    fontWeight = if (isLast) FontWeight.Bold else FontWeight.Medium,
                    color = if (isLast) MaterialTheme.colorScheme.onSurface else primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !isLast) { onNavigateFolder(folder) }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * Baris folder ringkas bergaya file explorer (min 64.dp):
 * ikon folder/subfolder adaptif, nama folder (maks 2 baris), jumlah isi, serta menu aksi (:).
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
    isCompact: Boolean = false,
    onMoreClick: (() -> Unit)? = null
) {
    val lang = LocalAppLanguage.current
    val primary = MaterialTheme.colorScheme.primary
    val subfolderAccent = rememberSubfolderAccentColor()
    val isSubfolder = folder.parentFolderId.isNotBlank()
    val iconTint = if (isSubfolder) subfolderAccent else primary
    val hasContent = childFolderCount > 0 || docCount > 0
    val titleFontSize = if (isCompact) 12.5.sp else 13.5.sp
    val metaFontSize = if (isCompact) 10.sp else 11.sp
    val iconContainerSize = if (isCompact) 36.dp else 40.dp
    var menuExpanded by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .heightIn(min = 64.dp)
            .testTag("folder_card_${folder.name}")
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = 1.dp,
                color = if (canModify && !isCreatorWeb) {
                    primary.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                },
                shape = RoundedCornerShape(14.dp)
            )
            .clickable(
                onClickLabel = SimlabStrings.pick(lang, "Buka Folder ${folder.name}", "Open Folder ${folder.name}"),
                onClick = onOpen
            )
            .padding(start = 12.dp, end = if (canModify) 4.dp else 10.dp, top = 8.dp, bottom = 8.dp),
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
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isSubfolder) Icons.Default.SubdirectoryArrowRight else Icons.Default.Folder,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(if (isCompact) 18.dp else 20.dp)
                )
            }

            Spacer(modifier = Modifier.width(if (isCompact) 10.dp else 12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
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
                    text = if (hasContent) {
                        SimlabStrings.pick(
                            lang,
                            "$childFolderCount subfolder • $docCount dokumen",
                            "$childFolderCount subfolder(s) • $docCount doc(s)"
                        )
                    } else {
                        SimlabStrings.pick(lang, "Kosong", "Empty")
                    },
                    fontSize = metaFontSize,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (canModify) {
                Box {
                    IconButton(
                        onClick = {
                            if (onMoreClick != null) {
                                onMoreClick()
                            } else {
                                menuExpanded = true
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("btn_more_folder_${folder.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = SimlabStrings.pick(lang, "Aksi Folder ${folder.name}", "Actions for Folder ${folder.name}"),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    if (onMoreClick == null) {
                        DropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text(SimlabStrings.pick(lang, "Edit", "Edit")) },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                onClick = {
                                    menuExpanded = false
                                    onEdit()
                                },
                                modifier = Modifier.testTag("btn_edit_user_folder_${folder.name}")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = SimlabStrings.delete(lang),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    menuExpanded = false
                                    onDelete()
                                },
                                modifier = Modifier.testTag("btn_delete_user_folder_${folder.name}")
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier.size(32.dp),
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
