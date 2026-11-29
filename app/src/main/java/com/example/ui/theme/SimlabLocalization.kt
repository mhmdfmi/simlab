package com.example.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.repository.AppLanguage
import com.example.data.repository.UiDisplayStyle

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.INDONESIAN }
val LocalUiDisplayStyle = staticCompositionLocalOf { UiDisplayStyle.COMFORTABLE }

@Composable
@ReadOnlyComposable
fun localizedText(id: String, en: String): String {
    return if (LocalAppLanguage.current == AppLanguage.ENGLISH) en else id
}

@Composable
@ReadOnlyComposable
fun isEnglishLanguage(): Boolean = LocalAppLanguage.current == AppLanguage.ENGLISH

