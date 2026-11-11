package com.example.ui.components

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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Lab
import com.example.data.model.UserProfile
import com.example.ui.theme.TealLight

@Composable
fun SimlabHeroCard(
    userProfile: UserProfile?,
    labs: List<Lab>,
    selectedLabId: String,
    onLabSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    val gradientBrush = Brush.linearGradient(
        colors = listOf(
            Color(0xFF0F766E),
            Color(0xFF0E7490),
            Color(0xFF155E75)
        )
    )

    val selectedLabName = if (selectedLabId == "ALL" || selectedLabId.isBlank()) {
        "Semua Laboratorium (Global)"
    } else {
        labs.firstOrNull { it.code == selectedLabId }?.name ?: selectedLabId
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(Color(0xFF34D399), shape = CircleShape)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "SMK Muhammadiyah 2 Cileungsi",
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Role badge
                Box(
                    modifier = Modifier
                        .background(Color(0x33000000), shape = RoundedCornerShape(99.dp))
                        .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(99.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = userProfile?.userRole?.displayName ?: "Pengelola Lab",
                        color = TealLight,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = "SIMLAB TKJ",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp
            )

            Text(
                text = "Panel Pengelolaan Inventaris & Peminjaman Lab",
                color = Color(0xFFCCFBF1),
                fontSize = 12.sp
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Lab Filter Selector Dropdown
            Box(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFFFFFFF))
                        .clickable { expanded = true }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Science,
                            contentDescription = "Pilih Lab",
                            tint = Color(0xFF0F766E),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = selectedLabName,
                            color = Color(0xFF0F172A),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Buka menu lab",
                        tint = Color(0xFF64748B)
                    )
                }

                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "Semua Laboratorium (Global)",
                                color = if (selectedLabId == "ALL") Color(0xFF0F766E) else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (selectedLabId == "ALL") FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onLabSelected("ALL")
                            expanded = false
                        }
                    )
                    labs.forEach { lab ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(
                                        "${lab.name} (${lab.code})",
                                        color = if (selectedLabId == lab.code) Color(0xFF0F766E) else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = if (selectedLabId == lab.code) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Text(
                                        "Kapasitas: ${lab.capacity} siswa • ${lab.picName}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
                            onClick = {
                                onLabSelected(lab.code)
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}
