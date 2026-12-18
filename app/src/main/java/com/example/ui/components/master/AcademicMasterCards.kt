package com.example.ui.components.master

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.SchoolClass
import com.example.data.model.shared.SchoolClassLetter
import com.example.data.model.shared.SchoolMajor
import com.example.data.model.shared.SchoolPersonnel
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.JurusanBadge
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.components.shared.rememberAsyncBase64ImageBitmap

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassItemCard(
    schoolClass: SchoolClass,
    majorName: String,
    homeroomTeacher: SchoolPersonnel?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 122.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = schoolClass.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onEdit, modifier = Modifier.size(48.dp).testTag("btn_edit_class_${schoolClass.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Ubah Kelas", "Edit Class"), tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(48.dp).testTag("btn_delete_class_${schoolClass.id}")) {
                        Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Kelas", "Delete Class"), tint = Color(0xFFEF4444))
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                JurusanBadge(majorCode = schoolClass.majorCode)
                SimlabStatusBadge(text = SimlabStrings.pick(lang, "Tingkat ${schoolClass.gradeLevel}", "Grade ${schoolClass.gradeLevel}"), variant = BadgeVariant.PURPLE)
                SimlabStatusBadge(text = SimlabStrings.pick(lang, "Letter ${schoolClass.section}", "Section ${schoolClass.section}"), variant = BadgeVariant.NEUTRAL)
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(majorName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    text = if (homeroomTeacher != null) {
                        SimlabStrings.pick(lang, "Wali: ${homeroomTeacher.name}", "Homeroom: ${homeroomTeacher.name}")
                    } else {
                        SimlabStrings.pick(lang, "Wali: -", "Homeroom: -")
                    },
                    fontSize = 11.sp,
                    color = if (homeroomTeacher != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = if (homeroomTeacher != null) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MajorItemCard(
    major: SchoolMajor,
    classCount: Int,
    expectedCount: Int,
    missingCount: Int,
    letterRangeSummary: String,
    onGenerateClasses: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 126.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val majorLogoBitmap = rememberAsyncBase64ImageBitmap(major.logoBase64)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (majorLogoBitmap != null) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = majorLogoBitmap,
                                contentDescription = "Logo ${major.code}",
                                modifier = Modifier.size(34.dp),
                                contentScale = ContentScale.Fit
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = major.name,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(48.dp).testTag("btn_edit_major_${major.id}")) {
                            Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Ubah Jurusan", "Edit Major"), tint = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(48.dp).testTag("btn_delete_major_${major.id}")) {
                            Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Jurusan", "Delete Major"), tint = Color(0xFFEF4444))
                        }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    JurusanBadge(majorCode = major.code)
                    SimlabStatusBadge(
                        text = SimlabStrings.pick(lang, "$classCount / $expectedCount Kelas", "$classCount / $expectedCount Classes"),
                        variant = if (missingCount == 0 && classCount > 0) BadgeVariant.SUCCESS else BadgeVariant.NEUTRAL
                    )
                }
                if (major.description.isNotBlank()) {
                    Text(major.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            if (missingCount > 0) {
                OutlinedButton(
                    onClick = onGenerateClasses,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp).testTag("btn_generate_classes_${major.code}")
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        SimlabStrings.pick(lang, "Buat Kelas X–XII ${major.code} ($letterRangeSummary)", "Generate Classes X–XII ${major.code} ($letterRangeSummary)"),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ClassLetterItemCard(
    letterItem: SchoolClassLetter,
    usedClassCount: Int,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val primary = MaterialTheme.colorScheme.primary
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(primary.copy(alpha = 0.14f))
                        .border(1.dp, primary.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(letterItem.letter, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = primary)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SimlabStatusBadge(text = SimlabStrings.pick(lang, "Urutan #${letterItem.order}", "Order #${letterItem.order}"), variant = BadgeVariant.PURPLE)
                        SimlabStatusBadge(
                            text = if (usedClassCount > 0) {
                                SimlabStrings.pick(lang, "$usedClassCount Kelas", "$usedClassCount Classes")
                            } else {
                                SimlabStrings.pick(lang, "Belum Dipakai", "Unused")
                            },
                            variant = if (usedClassCount > 0) BadgeVariant.SUCCESS else BadgeVariant.NEUTRAL
                        )
                    }
                    Text(
                        SimlabStrings.pick(lang, "Paralel / Letter ${letterItem.letter}", "Parallel / Section ${letterItem.letter}"),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (letterItem.description.isNotBlank()) {
                        Text(letterItem.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                IconButton(onClick = onEdit, modifier = Modifier.size(48.dp).testTag("btn_edit_letter_${letterItem.letter}")) {
                    Icon(Icons.Default.Edit, contentDescription = SimlabStrings.pick(lang, "Ubah Tingkatan Letter", "Edit Section Letter"), tint = primary)
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(48.dp).testTag("btn_delete_letter_${letterItem.letter}")) {
                    Icon(Icons.Default.Delete, contentDescription = SimlabStrings.pick(lang, "Hapus Tingkatan Letter", "Delete Section Letter"), tint = Color(0xFFEF4444))
                }
            }
        }
    }
}
