package com.example.ui.screens.settings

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
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.shared.Lab
import com.example.data.model.access.UserProfile
import com.example.data.repository.shared.AppColorPalette
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.AppPreferences
import com.example.data.repository.shared.AppPreferencesRepository
import com.example.data.repository.shared.AppThemeMode
import com.example.data.repository.shared.DefaultListViewMode
import com.example.data.repository.shared.UiDisplayStyle
import com.example.domain.shared.AccessPolicy
import com.example.ui.components.shared.BadgeVariant
import com.example.ui.components.shared.SimlabPageHeader
import com.example.ui.components.shared.SimlabStatusBadge
import com.example.ui.navigation.SimlabNavDestination
import com.example.ui.theme.LocalAppLanguage
import com.example.ui.theme.localizedText
import com.example.ui.theme.rememberAppHaptic
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PreferencesSettingsScreen(
    appPreferences: AppPreferences,
    appPreferencesRepository: AppPreferencesRepository,
    userProfile: UserProfile? = null,
    scopedLabs: List<Lab> = emptyList()
) {
    val coroutineScope = rememberCoroutineScope()
    val lang = LocalAppLanguage.current
    val haptic = rememberAppHaptic()
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary

    val allowedStartDestinations = remember(userProfile) {
        SimlabNavDestination.entries.filter { dest ->
            dest.inDrawer &&
                dest != SimlabNavDestination.SETTINGS &&
                (userProfile == null || AccessPolicy.canSee(dest, userProfile))
        }
    }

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

        // Section 5: Start Page, Default Lab & Default List View Mode
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Home, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Halaman Awal & Lab Default", "Startup Screen & Default Lab"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Text(
                text = localizedText("Menu Pembuka Saat Aplikasi Dibuka:", "Initial Screen on App Launch:"),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                allowedStartDestinations.forEach { dest ->
                    val selected = appPreferences.defaultStartDestination.equals(dest.name, ignoreCase = true)
                    val label = if (dest == SimlabNavDestination.AUDIT && AccessPolicy.isPersonalAuditOnly(userProfile)) {
                        com.example.ui.theme.SimlabStrings.pick(lang, "Aktivitas Saya", "My Activity")
                    } else {
                        dest.localizedShortTitle(lang)
                    }
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch { appPreferencesRepository.setDefaultStartDestination(dest.name) }
                        },
                        label = { Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary,
                            selectedLabelColor = onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("pref_start_dest_${dest.route}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Text(
                text = localizedText("Filter Ruang Lab Default:", "Default Lab Room Filter:"),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (userProfile?.hasGlobalLabAccess == true || scopedLabs.isEmpty()) {
                    val isAllSelected = appPreferences.defaultLabId.equals("ALL", ignoreCase = true)
                    FilterChip(
                        selected = isAllSelected,
                        onClick = {
                            haptic(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch { appPreferencesRepository.setDefaultLabId("ALL") }
                        },
                        label = { Text(localizedText("Semua Lab", "All Labs"), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary,
                            selectedLabelColor = onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("pref_default_lab_all")
                    )
                }
                scopedLabs.forEach { lab ->
                    val selected = appPreferences.defaultLabId.equals(lab.code, ignoreCase = true)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch { appPreferencesRepository.setDefaultLabId(lab.code) }
                        },
                        label = { Text(lab.name.ifBlank { lab.code }, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary,
                            selectedLabelColor = onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("pref_default_lab_${lab.code}")
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.TableRows, contentDescription = null, tint = primary, modifier = Modifier.size(18.dp))
                Text(
                    text = localizedText("Mode Tampilan Daftar Default:", "Default List View Mode:"),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                DefaultListViewMode.entries.forEach { viewMode ->
                    val selected = appPreferences.defaultViewMode == viewMode
                    val label = if (appPreferences.language == AppLanguage.ENGLISH) viewMode.labelEn else viewMode.labelId
                    FilterChip(
                        selected = selected,
                        onClick = {
                            haptic(HapticFeedbackType.TextHandleMove)
                            coroutineScope.launch { appPreferencesRepository.setDefaultViewMode(viewMode) }
                        },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = primary,
                            selectedLabelColor = onPrimary
                        ),
                        modifier = Modifier
                            .heightIn(min = 40.dp)
                            .testTag("pref_view_mode_${viewMode.code.lowercase()}")
                    )
                }
            }
        }

        // Section 6: Accessibility & Tactile Feedback
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AccessibilityNew, contentDescription = null, tint = primary, modifier = Modifier.size(20.dp))
                Text(
                    text = localizedText("Aksesibilitas & Umpan Balik", "Accessibility & Feedback"),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Kurangi Animasi (Reduce Motion)", "Reduce Motion"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Meminimalisir efek transisi layar dan animasi bilah navigasi untuk kenyamanan mata & respons lebih instan",
                            "Minimizes screen transition motion and navigation animations for visual comfort and instant switching"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = appPreferences.reduceMotionEnabled,
                    onCheckedChange = { enabled ->
                        haptic(HapticFeedbackType.TextHandleMove)
                        coroutineScope.launch { appPreferencesRepository.setReduceMotionEnabled(enabled) }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_pref_reduce_motion")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = localizedText("Getar Umpan Balik (Haptic Feedback)", "Haptic Feedback"),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = localizedText(
                            "Berikan getaran sentuh halus saat menekan tombol penting, pemindai QR, atau konfirmasi PIN",
                            "Provides subtle tactile vibration on key actions, QR scans, and PIN feedback"
                        ),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = appPreferences.hapticFeedbackEnabled,
                    onCheckedChange = { enabled ->
                        coroutineScope.launch { appPreferencesRepository.setHapticFeedbackEnabled(enabled) }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = onPrimary, checkedTrackColor = primary),
                    modifier = Modifier.testTag("switch_pref_haptic_feedback")
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}
