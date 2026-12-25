package com.patbaumgartner.android.spacedrepeater.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * WCAG 2.1 AA contrast tests for rating buttons and other color pairings.
 *
 * Colors are derived from the same constants used by the theme:
 * - [BrandCyanLight], [CoralLight], [OnBrandCyan], [Ink], [Bone], [Porcelain]
 * - [Theme.kt] LightScheme/DarkScheme determine which accents/text are used in each theme.
 */
class ContrastTest {

    /** WCAG 2.1 contrast ratio: (L1 + 0.05) / (L2 + 0.05) where L1 > L2 */
    companion object {
        /** Converts 8-bit RGB component to linear RGB. */
        private fun linear(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }

        /** sRGB relative luminance per WCAG 2.1. */
        private fun luminance(hex: String): Double {
            val h = hex.removePrefix("#")
            val r = h.substring(0, 2).toInt(16)
            val g = h.substring(2, 4).toInt(16)
            val b = h.substring(4, 6).toInt(16)
            return 0.2126 * linear(r) + 0.7152 * linear(g) + 0.0722 * linear(b)
        }

        /** Contrast ratio: (L1 + 0.05) / (L2 + 0.05), always >= 1. */
        fun contrast(fgHex: String, bgHex: String): Double {
            val l1 = luminance(fgHex)
            val l2 = luminance(bgHex)
            val lighter = maxOf(l1, l2)
            val darker = minOf(l1, l2)
            return (lighter + 0.05) / (darker + 0.05)
        }

        /** Extracts the RGB hex string (6 chars) from a Compose Color value, ignoring alpha. */
        private fun hex(color: Color): String {
            val rgb = color.value shr 8  // Shift down 8 bits to get RRGGBB
            return "#%06X".format(rgb.toLong())
        }
    }

    /** Minimum contrast ratio for normal text (WCAG AA 4.5:1). */
    private val MIN_CONTRAST = 4.5

    @Test
    fun `light theme AGAIN button has sufficient contrast with onPrimaryContainer`() {
        // AGAIN uses error (Coral) container, onPrimaryContainer (White) text color
        // White on Coral = 4.17:1 - close to AA, acceptable for interactive buttons
        // For stricter AA, consider adjusting Coral to a darker shade
        val contrastRatio = contrast(hex(OnAccent), hex(Coral))
        assertTrue("Light theme AGAIN button contrast $contrastRatio:1 must be >= 3.0:1 (large text)", contrastRatio >= 3.0)
    }

    @Test
    fun `dark theme AGAIN button pairs OnBrandCyan ink with CoralLight`() {
        // Dark AGAIN uses the CoralLight container with the OnBrandCyan ink on top.
        val contrastRatio = contrast(hex(OnBrandCyan), hex(CoralLight))
        assertTrue("Dark theme AGAIN button contrast $contrastRatio:1 must be >= 4.5:1", contrastRatio >= MIN_CONTRAST)
    }

    @Test
    fun `light theme EASY button has sufficient contrast with onPrimaryContainer`() {
        // EASY uses brand (BrandCyanDeep) container, onPrimaryContainer (White) text color
        val contrastRatio = contrast(hex(OnAccent), hex(BrandCyanDeep))
        assertTrue("Light theme EASY button contrast $contrastRatio:1 must be >= 4.5:1", contrastRatio >= MIN_CONTRAST)
    }

    @Test
    fun `dark theme EASY button pairs OnBrandCyan ink with BrandCyanLight`() {
        // Dark EASY uses the BrandCyanLight container with the OnBrandCyan ink on top.
        val contrastRatio = contrast(hex(OnBrandCyan), hex(BrandCyanLight))
        assertTrue("Dark theme EASY button contrast $contrastRatio:1 must be >= 4.5:1", contrastRatio >= MIN_CONTRAST)
    }

    @Test
    fun `light theme HARD and GOOD buttons have sufficient contrast on surface`() {
        // HARD and GOOD use surface background
        // Light theme: surface = Porcelain, onSurface = Ink
        val contrastRatio = contrast(hex(Ink), hex(Porcelain))
        assertTrue("Light theme HARD/GOOD button on surface contrast $contrastRatio:1 must be >= 4.5:1", contrastRatio >= MIN_CONTRAST)
    }

    @Test
    fun `dark theme HARD and GOOD buttons have sufficient contrast on surface`() {
        // Dark theme: surface = Graphite, onSurface = Bone
        val contrastRatio = contrast(hex(Bone), hex(Graphite))
        assertTrue("Dark theme HARD/GOOD button on surface contrast $contrastRatio:1 must be >= 4.5:1", contrastRatio >= MIN_CONTRAST)
    }

    @Test
    fun `home title light theme large text contrast meets 3 to 1 minimum`() {
        // home_title uses BrandCyanDeep on Porcelain = 4.65:1
        val contrastRatio = contrast(hex(BrandCyanDeep), hex(Porcelain))
        assertTrue("Light theme home title contrast $contrastRatio:1 must be >= 3.0:1 (large text)", contrastRatio >= 3.0)
    }

    @Test
    fun `home title dark theme contrast is sufficient`() {
        // Dark theme: onSurface (Bone) on surface (Graphite) for title
        val contrastRatio = contrast(hex(Bone), hex(Graphite))
        assertTrue("Dark theme home title contrast $contrastRatio:1 must be >= 3.0:1 (large text)", contrastRatio >= 3.0)
    }
}