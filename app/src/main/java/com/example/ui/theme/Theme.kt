package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.data.repository.shared.AppColorPalette
import com.example.data.repository.shared.AppLanguage
import com.example.data.repository.shared.AppThemeMode
import com.example.data.repository.shared.UiDisplayStyle

internal fun buildDarkColorScheme(palette: AppColorPalette): ColorScheme {
    val primary = Color(palette.primaryLightHex)
    val primaryContainer = Color(palette.primaryHex)
    val secondary = Color(palette.secondaryHex)
    return darkColorScheme(
        primary = primary,
        onPrimary = DarkBg,
        primaryContainer = primaryContainer,
        onPrimaryContainer = Color.White,
        secondary = secondary,
        onSecondary = Color.White,
        background = DarkBg,
        onBackground = DarkTextPrimary,
        surface = DarkCard,
        onSurface = DarkTextPrimary,
        surfaceVariant = DarkCardElevated,
        onSurfaceVariant = DarkTextSecondary,
        surfaceContainerLowest = DarkBg,
        surfaceContainerLow = DarkSurfaceContainerLow,
        surfaceContainer = DarkCard,
        surfaceContainerHigh = DarkCardElevated,
        surfaceContainerHighest = DarkSurfaceContainerHigh,
        outline = DarkBorder,
        outlineVariant = DarkOutlineVariant,
        error = ErrorDark,
        onError = DarkBg,
        errorContainer = ErrorContainerDark,
        onErrorContainer = OnErrorContainerDark
    )
}

internal fun buildLightColorScheme(palette: AppColorPalette): ColorScheme {
    val primary = Color(palette.primaryHex)
    val primaryContainer = Color(palette.primaryLightHex)
    val secondary = Color(palette.secondaryHex)
    return lightColorScheme(
        primary = primary,
        onPrimary = Color.White,
        primaryContainer = primaryContainer,
        onPrimaryContainer = DarkBg,
        secondary = secondary,
        onSecondary = Color.White,
        background = LightBg,
        onBackground = LightTextPrimary,
        surface = LightCard,
        onSurface = LightTextPrimary,
        surfaceVariant = LightCardElevated,
        onSurfaceVariant = LightTextSecondary,
        surfaceContainerLowest = LightCard,
        surfaceContainerLow = LightSurfaceContainerLow,
        surfaceContainer = LightCardElevated,
        surfaceContainerHigh = LightSurfaceContainerHigh,
        surfaceContainerHighest = LightBorder,
        outline = LightBorder,
        outlineVariant = LightOutlineVariant,
        error = ErrorLight,
        onError = Color.White,
        errorContainer = ErrorContainerLight,
        onErrorContainer = OnErrorContainerLight
    )
}

internal fun buildScaledTypography(scale: Float): Typography {
    if (scale == 1.0f) return Typography
    return Typography(
        displaySmall = Typography.displaySmall.copy(
            fontSize = Typography.displaySmall.fontSize * scale,
            lineHeight = Typography.displaySmall.lineHeight * scale
        ),
        headlineMedium = Typography.headlineMedium.copy(
            fontSize = Typography.headlineMedium.fontSize * scale,
            lineHeight = Typography.headlineMedium.lineHeight * scale
        ),
        headlineSmall = Typography.headlineSmall.copy(
            fontSize = Typography.headlineSmall.fontSize * scale,
            lineHeight = Typography.headlineSmall.lineHeight * scale
        ),
        titleLarge = Typography.titleLarge.copy(
            fontSize = Typography.titleLarge.fontSize * scale,
            lineHeight = Typography.titleLarge.lineHeight * scale
        ),
        titleMedium = Typography.titleMedium.copy(
            fontSize = Typography.titleMedium.fontSize * scale,
            lineHeight = Typography.titleMedium.lineHeight * scale
        ),
        titleSmall = Typography.titleSmall.copy(
            fontSize = Typography.titleSmall.fontSize * scale,
            lineHeight = Typography.titleSmall.lineHeight * scale
        ),
        bodyLarge = Typography.bodyLarge.copy(
            fontSize = Typography.bodyLarge.fontSize * scale,
            lineHeight = Typography.bodyLarge.lineHeight * scale
        ),
        bodyMedium = Typography.bodyMedium.copy(
            fontSize = Typography.bodyMedium.fontSize * scale,
            lineHeight = Typography.bodyMedium.lineHeight * scale
        ),
        bodySmall = Typography.bodySmall.copy(
            fontSize = Typography.bodySmall.fontSize * scale,
            lineHeight = Typography.bodySmall.lineHeight * scale
        ),
        labelLarge = Typography.labelLarge.copy(
            fontSize = Typography.labelLarge.fontSize * scale,
            lineHeight = Typography.labelLarge.lineHeight * scale
        ),
        labelMedium = Typography.labelMedium.copy(
            fontSize = Typography.labelMedium.fontSize * scale,
            lineHeight = Typography.labelMedium.lineHeight * scale
        ),
        labelSmall = Typography.labelSmall.copy(
            fontSize = Typography.labelSmall.fontSize * scale,
            lineHeight = Typography.labelSmall.lineHeight * scale
        )
    )
}

val SimlabShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun SimlabTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    colorPalette: AppColorPalette = AppColorPalette.TEAL,
    uiDisplayStyle: UiDisplayStyle = UiDisplayStyle.COMFORTABLE,
    language: AppLanguage = AppLanguage.INDONESIAN,
    reduceMotionEnabled: Boolean = false,
    hapticFeedbackEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> if (darkTheme != systemDark) darkTheme else systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val colorScheme = remember(useDark, colorPalette) {
        if (useDark) buildDarkColorScheme(colorPalette) else buildLightColorScheme(colorPalette)
    }
    val scaledTypography = remember(uiDisplayStyle) {
        buildScaledTypography(uiDisplayStyle.fontScale)
    }
    val shapes = remember(uiDisplayStyle) {
        when (uiDisplayStyle) {
            UiDisplayStyle.COMPACT -> Shapes(
                extraSmall = RoundedCornerShape(6.dp),
                small = RoundedCornerShape(8.dp),
                medium = RoundedCornerShape(11.dp),
                large = RoundedCornerShape(14.dp),
                extraLarge = RoundedCornerShape(18.dp)
            )
            UiDisplayStyle.LARGE -> Shapes(
                extraSmall = RoundedCornerShape(10.dp),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(16.dp),
                large = RoundedCornerShape(22.dp),
                extraLarge = RoundedCornerShape(28.dp)
            )
            UiDisplayStyle.COMFORTABLE -> SimlabShapes
        }
    }

    CompositionLocalProvider(
        LocalAppLanguage provides language,
        LocalUiDisplayStyle provides uiDisplayStyle,
        LocalReduceMotion provides reduceMotionEnabled,
        LocalAppHapticsEnabled provides hapticFeedbackEnabled
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = scaledTypography,
            shapes = shapes,
            content = content
        )
    }
}
