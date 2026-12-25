package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import com.example.data.repository.shared.AppColorPalette
import com.example.ui.components.shared.Base64ImageMemoryCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class SimlabThemeAndCachePerfTest {

    private fun contrastRatio(foreground: Color, background: Color): Float {
        val l1 = foreground.luminance()
        val l2 = background.luminance()
        return (max(l1, l2) + 0.05f) / (min(l1, l2) + 0.05f)
    }

    @Test
    fun base64CacheKey_handlesShortStringsVerbatimWithLengthPrefix() {
        val shortA = "abc123=="
        val shortB = "abc124=="
        assertEquals(Base64ImageMemoryCache.keyFor(shortA), Base64ImageMemoryCache.keyFor(shortA))
        assertNotEquals(Base64ImageMemoryCache.keyFor(shortA), Base64ImageMemoryCache.keyFor(shortB))
    }

    @Test
    fun base64CacheKey_differentiatesLargeStringsInPrefixMiddleSuffixAndLength() {
        val base = "A".repeat(200)
        val prefixChanged = "B" + "A".repeat(199)
        val middleChanged = "A".repeat(100) + "B" + "A".repeat(99)
        val suffixChanged = "A".repeat(199) + "B"
        val lengthChanged = "A".repeat(201)

        val baseKey = Base64ImageMemoryCache.keyFor(base)
        assertEquals(baseKey, Base64ImageMemoryCache.keyFor("A".repeat(200)))
        assertNotEquals(baseKey, Base64ImageMemoryCache.keyFor(prefixChanged))
        assertNotEquals(baseKey, Base64ImageMemoryCache.keyFor(middleChanged))
        assertNotEquals(baseKey, Base64ImageMemoryCache.keyFor(suffixChanged))
        assertNotEquals(baseKey, Base64ImageMemoryCache.keyFor(lengthChanged))
    }

    @Test
    fun colorSchemes_meetWcagAaContrastForErrorTokensAcrossAllPalettes() {
        AppColorPalette.entries.forEach { palette ->
            val dark = buildDarkColorScheme(palette)
            val light = buildLightColorScheme(palette)

            assertTrue(
                "Dark error on background contrast < 4.5 for $palette",
                contrastRatio(dark.error, dark.background) >= 4.5f
            )
            assertTrue(
                "Dark error on surface contrast < 4.5 for $palette",
                contrastRatio(dark.error, dark.surface) >= 4.5f
            )
            assertTrue(
                "Dark onError on error contrast < 4.5 for $palette",
                contrastRatio(dark.onError, dark.error) >= 4.5f
            )
            assertTrue(
                "Light error on background contrast < 4.5 for $palette",
                contrastRatio(light.error, light.background) >= 4.5f
            )
            assertTrue(
                "Light error on surface contrast < 4.5 for $palette",
                contrastRatio(light.error, light.surface) >= 4.5f
            )
            assertTrue(
                "Light onError on error contrast < 4.5 for $palette",
                contrastRatio(light.onError, light.error) >= 4.5f
            )
        }
    }

    @Test
    fun typography_usesBundledLocalFontFamiliesAndScalesProportionally() {
        assertNotEquals(FontFamily.Default, DisplayFontFamily)
        assertNotEquals(FontFamily.Default, BodyFontFamily)
        assertEquals(DisplayFontFamily, Typography.titleLarge.fontFamily)
        assertEquals(DisplayFontFamily, Typography.titleMedium.fontFamily)
        assertEquals(BodyFontFamily, Typography.bodyMedium.fontFamily)
        assertEquals(BodyFontFamily, Typography.bodySmall.fontFamily)

        val scaled = buildScaledTypography(1.15f)
        assertEquals(Typography.bodyMedium.fontSize.value * 1.15f, scaled.bodyMedium.fontSize.value, 0.01f)
        assertEquals(Typography.titleMedium.fontSize.value * 1.15f, scaled.titleMedium.fontSize.value, 0.01f)
        assertEquals(DisplayFontFamily, scaled.titleMedium.fontFamily)
        assertEquals(BodyFontFamily, scaled.bodyMedium.fontFamily)
    }
}
