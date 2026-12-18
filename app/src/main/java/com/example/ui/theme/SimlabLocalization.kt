package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.UiDisplayStyle

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.INDONESIAN }
val LocalUiDisplayStyle = staticCompositionLocalOf { UiDisplayStyle.COMFORTABLE }
val LocalReduceMotion = staticCompositionLocalOf { false }
val LocalAppHapticsEnabled = staticCompositionLocalOf { true }

@Composable
@ReadOnlyComposable
fun localizedText(id: String, en: String): String {
    return if (LocalAppLanguage.current == AppLanguage.ENGLISH) en else id
}

@Composable
@ReadOnlyComposable
fun isEnglishLanguage(): Boolean = LocalAppLanguage.current == AppLanguage.ENGLISH

@Composable
fun rememberAppHaptic(): (HapticFeedbackType) -> Unit {
    val haptic = LocalHapticFeedback.current
    val enabled = LocalAppHapticsEnabled.current
    return remember(haptic, enabled) {
        { type ->
            if (enabled) {
                runCatching { haptic.performHapticFeedback(type) }
            }
        }
    }
}

