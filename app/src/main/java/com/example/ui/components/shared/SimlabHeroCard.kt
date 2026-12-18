package com.example.ui.components.shared

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Science
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.repository.governance.SystemGeneralInfo
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.SimlabStrings
import com.example.ui.theme.TealLight
import com.example.ui.theme.effectiveMajorLabelFor
import com.example.ui.theme.localizedText
import com.example.ui.theme.shortLabelFor

@Composable
fun SimlabHeroCard(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    onLabSelected: (String) -> Unit,
    schoolLogoBase64: String = "",
    schoolName: String = SystemGeneralInfo.DEFAULT_SCHOOL_NAME,
    appTitle: String = SystemGeneralInfo.DEFAULT_APP_TITLE,
    modifier: Modifier = Modifier
) {
    val lang = LocalAppLanguage.current
    var expanded by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        onDispose { expanded = false }
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(durationMillis = 200),
        label = "lab_dropdown_chevron"
    )

    val gradientBrush = remember {
        Brush.linearGradient(
            colors = listOf(
                Color(0xFF0F766E),
                Color(0xFF0E7490),
                Color(0xFF155E75)
            )
        )
    }

    val hasGlobalAccess = userProfile?.hasGlobalLabAccess == true
    val scopedLabs = remember(labs, userProfile) {
        if (hasGlobalAccess) labs else labs.filter { userProfile?.hasLabScope(it) == true }
    }

    val selectedLabName = remember(selectedLabId, scopedLabs, labs, hasGlobalAccess, lang) {
        when {
            !hasGlobalAccess && scopedLabs.isEmpty() ->
                SimlabStrings.pick(lang, "Belum ada ruang lab ditugaskan", "No lab room assigned")
            selectedLabId == "ALL" || selectedLabId.isBlank() -> {
                if (hasGlobalAccess) SimlabStrings.allLabRooms(lang)
                else scopedLabs.firstOrNull()?.let { "${it.name} (${it.code})" }
                    ?: SimlabStrings.pick(lang, "Belum ada ruang lab ditugaskan", "No lab room assigned")
            }
            else -> scopedLabs.firstOrNull { it.code == selectedLabId }?.name
                ?: labs.firstOrNull { it.code == selectedLabId }?.name
                ?: selectedLabId
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 8.dp, shape = RoundedCornerShape(20.dp), ambientColor = Color(0xFF0E7490))
            .background(brush = gradientBrush, shape = RoundedCornerShape(20.dp))
            .border(width = 1.dp, color = Color(0x33FFFFFF), shape = RoundedCornerShape(20.dp))
            .padding(18.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(Color(0xFF34D399), shape = CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = schoolName.ifBlank { SystemGeneralInfo.DEFAULT_SCHOOL_NAME },
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .background(Color(0x33000000), shape = RoundedCornerShape(99.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(99.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = userProfile?.effectiveMajorLabelFor(lang) ?: localizedText("Jurusan", "Major"),
                            color = Color(0xFFA7F3D0),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                    Box(
                        modifier = Modifier
                            .background(Color(0x33000000), shape = RoundedCornerShape(99.dp))
                            .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(99.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = userProfile?.userRole?.shortLabelFor(lang) ?: localizedText("Pengelola Lab", "Lab Manager"),
                            color = TealLight,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x26FFFFFF))
                        .border(1.dp, Color(0x44FFFFFF), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    SchoolLogoImage(
                        logoBase64 = schoolLogoBase64,
                        contentDescription = localizedText("Logo Sekolah", "School Logo"),
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                }
                Column {
                    Text(
                        text = appTitle.ifBlank { SystemGeneralInfo.DEFAULT_APP_TITLE },
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Lab Filter Selector Dropdown
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFFFFFF))
                        .clickable { expanded = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = localizedText("Pilih Ruang Lab", "Select Lab Room"),
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = selectedLabName,
                            color = Color(0xFF0F172A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = localizedText("Buka menu ruang lab", "Open lab room menu"),
                        tint = Color(0xFF64748B),
                        modifier = Modifier.rotate(chevronRotation)
                    )
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    if (hasGlobalAccess) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    SimlabStrings.allLabRooms(lang),
                                    color = if (selectedLabId == "ALL") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selectedLabId == "ALL") FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                expanded = false
                                onLabSelected("ALL")
                            }
                        )
                    }
                    if (scopedLabs.isEmpty()) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    localizedText("Belum ada ruang lab yang ditugaskan", "No lab room assigned yet"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            },
                            onClick = { expanded = false }
                        )
                    }
                    scopedLabs.forEach { lab ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        "${lab.name} (${lab.code}) • ${lab.effectiveMajorCode()}",
                                        color = if (selectedLabId == lab.code) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (selectedLabId == lab.code) FontWeight.Bold else FontWeight.Normal
                                    )
                                    val picPart = if (lab.picName.isNotBlank()) " • ${lab.picName}" else ""
                                    Text(
                                        "${lab.capacity} ${localizedText("kursi", "seats")}$picPart",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                expanded = false
                                onLabSelected(lab.code)
                            }
                        )
                    }
                }
            }
        }
    }
}
