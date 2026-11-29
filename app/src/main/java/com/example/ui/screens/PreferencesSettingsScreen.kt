package com.example.ui.screens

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.repository.AppColorPalette
import com.example.data.repository.AppLanguage
import com.example.data.repository.AppPreferences
import com.example.data.repository.AppPreferencesRepository
import com.example.data.repository.AppThemeMode
import com.example.data.repository.UiDisplayStyle
import com.example.ui.components.BadgeVariant
import com.example.ui.components.SimlabPageHeader
import com.example.ui.components.SimlabStatusBadge
import com.example.ui.theme.localizedText
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreferencesSettingsScreen(
    appPreferences: AppPreferences,
    appPreferencesRepository: AppPreferencesRepository
) {
    val coroutineScope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SimlabPageHeader(
            title = localizedText("Preferensi Tampilan", "Display Preferences"),
            subtitle = localizedText(
                "Tema aplikasi, tema warna UI, gaya tampilan, & bahasa",
                "App theme, color palette, UI density, & language"
            ),
            leadingIcon = Icons.Default.Palette
        )

        // Live Preview Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(primary.copy(alpha = 0.08f))
                .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = localizedText("Pratinjau Tampilan Langsung", "Live UI Preview"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = primary
                )
                SimlabStatusBadge(
                    text = appPreferences.colorPalette.let {
                        if (appPreferences.language == AppLanguage.ENGLISH) it.labelEn else it.labelId
                    },
                    variant = BadgeVariant.INFO
                )
            }
            Text(
                text = localizedText(
                    "Warna tombol, ikon, dan skala teks langsung menyesuaikan preferensi Anda.",
                    "Buttons, highlights, and text scaling update immediately to match your preferences."
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Button(
                onClick = {},
                colors = ButtonDefaults.buttonColors(containerColor = primary, contentColor = onPrimary),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.heightIn(min = 42.dp)
            ) {
                Text(
                    text = localizedText("Contoh Tombol Utama", "Primary Action Preview"),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        // Section 1: App Theme Mode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Brightness6, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Tema Aplikasi", "App Theme"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppThemeMode.entries.forEach { mode ->
                    val selected = appPreferences.themeMode == mode
                    val label = if (appPreferences.language == AppLanguage.ENGLISH) mode.labelEn else mode.labelId
                    FilterChip(
                        selected = selected,
                        onClick = { coroutineScope.launch { appPreferencesRepository.setThemeMode(mode) } },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary,
                            selectedLabelColor = onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("pref_theme_${mode.code.lowercase()}")
                    )
                }
            }
        }

        // Section 2: UI Color Palette
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.ColorLens, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Pengubah Warna UI / Tema Warna", "UI Color Palette"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppColorPalette.entries.forEach { palette ->
                    val selected = appPreferences.colorPalette == palette
                    val swatchColor = Color(palette.primaryHex)
                    val label = if (appPreferences.language == AppLanguage.ENGLISH) palette.labelEn else palette.labelId
                    Row(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) swatchColor.copy(alpha = 0.14f) else MaterialTheme.colorScheme.background)
                            .border(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) swatchColor else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                coroutineScope.launch { appPreferencesRepository.setColorPalette(palette) }
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .testTag("pref_palette_${palette.code.lowercase()}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(swatchColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = label,
                                    tint = Color.White,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Section 3: UI Display Style / Density & Scale
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.FormatSize, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Jenis Tampilan UI", "UI Display Style"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            UiDisplayStyle.entries.forEach { style ->
                val selected = appPreferences.uiDisplayStyle == style
                val title = if (appPreferences.language == AppLanguage.ENGLISH) style.labelEn else style.labelId
                val desc = if (appPreferences.language == AppLanguage.ENGLISH) style.descriptionEn else style.descriptionId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) primary.copy(alpha = 0.10f) else MaterialTheme.colorScheme.background)
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            shape = RoundedCornerShape(12.dp)
                        )
                        .clickable {
                            coroutineScope.launch { appPreferencesRepository.setUiDisplayStyle(style) }
                        }
                        .padding(12.dp)
                        .testTag("pref_style_${style.code.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = title,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (selected) primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = desc,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = localizedText("Aktif", "Active"),
                            tint = primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }

        // Section 4: App Language
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Language, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Bahasa Aplikasi", "App Language"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppLanguage.entries.forEach { lang ->
                    val selected = appPreferences.language == lang
                    FilterChip(
                        selected = selected,
                        onClick = { coroutineScope.launch { appPreferencesRepository.setLanguage(lang) } },
                        label = { Text(lang.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary,
                            selectedLabelColor = onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("pref_lang_${lang.code}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
