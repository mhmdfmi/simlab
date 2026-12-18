package com.example.ui.components.master

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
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
import com.example.data.model.shared.SchoolPersonnel
import com.example.data.model.shared.SchoolSubject
import com.example.data.model.shared.SchoolSubjectCode
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.classScopeLabelFor
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabStatusBadge

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubjectItemCard(
    subject: SchoolSubject,
    teachers: List<SchoolPersonnel>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false
) {
    val lang = LocalAppLanguage.current
    val badgeFont = if (isCompact) 10.sp else 10.5.sp
    val badgePad = if (isCompact) 6.dp else 8.dp
    val titleFont = if (isCompact) 13.5.sp else 14.5.sp
    val bodyFont = if (isCompact) 11.sp else 11.5.sp
    val metaFont = if (isCompact) 10.5.sp else 11.sp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 132.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Title row + 48dp action buttons (full width below left for badges so they never squeeze vertically)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = subject.name,
                        fontSize = titleFont,
                        lineHeight = (titleFont.value + 4).sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(end = 4.dp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(48.dp).testTag("btn_edit_subject_${subject.id}")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Ubah Mata Pelajaran", "Edit Subject"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.size(48.dp).testTag("btn_delete_subject_${subject.id}")
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Mata Pelajaran", "Delete Subject"), tint = Color(0xFFEF4444), modifier = Modifier.size(19.dp))
                        }
                    }
                }

                // Full-width badge FlowRow so badges like "1 Guru" never wrap character-by-character
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (subject.code.isNotBlank()) {
                        SimlabStatusBadge(
                            text = subject.code,
                            variant = BadgeVariant.INFO,
                            fontSize = badgeFont,
                            horizontalPadding = badgePad
                        )
                    }
                    SimlabStatusBadge(
                        text = subject.classScopeLabelFor(lang),
                        variant = if (subject.isGeneralSubject) BadgeVariant.PURPLE else BadgeVariant.WARNING,
                        fontSize = badgeFont,
                        horizontalPadding = badgePad
                    )
                    SimlabStatusBadge(
                        text = if (teachers.isEmpty()) {
                            SimlabStrings.pick(lang, "0 Guru", "0 Teachers")
                        } else {
                            SimlabStrings.pick(
                                lang,
                                "${teachers.size} Guru",
                                if (teachers.size == 1) "1 Teacher" else "${teachers.size} Teachers"
                            )
                        },
                        variant = if (teachers.isEmpty()) BadgeVariant.NEUTRAL else BadgeVariant.SUCCESS,
                        fontSize = badgeFont,
                        horizontalPadding = badgePad
                    )
                }

                if (!subject.isGeneralSubject && subject.targetClassNames.size > 3) {
                    Text(
                        text = SimlabStrings.pick(lang, "Kelas: ${subject.targetClassNames.joinToString(", ")}", "Classes: ${subject.targetClassNames.joinToString(", ")}"),
                        fontSize = metaFont,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (subject.description.isNotBlank()) {
                    Text(
                        text = subject.description,
                        fontSize = bodyFont,
                        lineHeight = (bodyFont.value + 3).sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = if (teachers.isEmpty()) {
                    SimlabStrings.pick(lang, "Pengampu: Belum ditetapkan", "Assigned: Unassigned")
                } else {
                    SimlabStrings.pick(lang, "Pengampu: ${teachers.joinToString(", ") { it.name }}", "Assigned: ${teachers.joinToString(", ") { it.name }}")
                },
                fontSize = metaFont,
                color = if (teachers.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SubjectCodeItemCard(
    subjectCode: SchoolSubjectCode,
    linkedSubjectCount: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    isCompact: Boolean = false
) {
    val lang = LocalAppLanguage.current
    val badgeFont = if (isCompact) 10.sp else 10.5.sp
    val badgePad = if (isCompact) 6.dp else 8.dp
    val bodyFont = if (isCompact) 11.sp else 12.sp

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 104.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FlowRow(
                    modifier = Modifier.weight(1f).padding(end = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SimlabStatusBadge(text = subjectCode.code, variant = BadgeVariant.INFO, fontSize = badgeFont, horizontalPadding = badgePad)
                    SimlabStatusBadge(
                        text = if (linkedSubjectCount > 0) {
                            SimlabStrings.pick(
                                lang,
                                "Dipakai $linkedSubjectCount Mapel",
                                if (linkedSubjectCount == 1) "Used by 1 Subject" else "Used by $linkedSubjectCount Subjects"
                            )
                        } else {
                            SimlabStrings.pick(lang, "Belum Dipakai", "Unused")
                        },
                        variant = if (linkedSubjectCount > 0) BadgeVariant.SUCCESS else BadgeVariant.NEUTRAL,
                        fontSize = badgeFont,
                        horizontalPadding = badgePad
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp).testTag("btn_edit_subject_code_${subjectCode.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Ubah Kode Mapel", "Edit Subject Code"), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp).testTag("btn_delete_subject_code_${subjectCode.id}")) {
                        Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Kode Mapel", "Delete Subject Code"), tint = Color(0xFFEF4444), modifier = Modifier.size(19.dp))
                    }
                }
            }

            if (subjectCode.description.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = subjectCode.description,
                    fontSize = bodyFont,
                    lineHeight = (bodyFont.value + 3).sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun AccessRestrictedCreatorBox(message: String) {
    val lang = LocalAppLanguage.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(imageVector = Icons.Default.Lock, contentDescription = SimlabStrings.pick(lang, "Akses Dibatasi", "Access Restricted"), tint = Color(0xFFEF4444), modifier = Modifier.size(48.dp))
            Text(
                SimlabStrings.pick(lang, "Akses Khusus Creator Web", "Web Creator Access Only"),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(message, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
