package io.max.paperplay.ui.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import io.max.paperplay.ui.theme.LocalModernTokens
import io.max.paperplay.ui.theme.PaperPlayTheme
import io.max.paperplay.ui.theme.resolveModernTokens
import kotlin.test.Test
import kotlin.test.assertTrue

class AnimatedBackgroundTest {

    /** Renders the page background and returns a pixel near the bottom (where True Black's scrim is opaque) as ARGB. */
    private fun centrePixel(modern: Boolean): Int {
        val bg = 0xFFC00000.toInt()
        val prefs = UiPrefs({ k ->
            when (k) {
                "bg_mode" -> "animated"
                "bg_anim" -> "aurora"
                "bg_anim_c1", "bg_anim_c2" -> "$bg"
                "bg_anim_density" -> "0"
                "christmas" -> "false"
                else -> null
            }
        }, { _, _ -> })
        val scene = ImageComposeScene(width = 200, height = 400, density = Density(1f)) {
            PaperPlayTheme(dark = true, dynamic = false, amoled = true) {
                val tokens = resolveModernTokens(enabled = modern, scheme = MaterialTheme.colorScheme, dark = true, amoled = true, reducedTransparency = false)
                CompositionLocalProvider(LocalModernTokens provides tokens) {
                    AppBackground(prefs, coverUri = null, base = MaterialTheme.colorScheme.background, playing = false)
                }
            }
        }
        try {
            val img = scene.render()
            return img.toComposeImageBitmap().toPixelMap()[100, 380].toArgb()
        } finally {
            scene.close()
        }
    }

    private fun isMostlyRed(argb: Int): Boolean {
        val c = Color(argb)
        return c.red > 0.5f && c.green < 0.25f && c.blue < 0.25f
    }

    @Test
    fun classicAnimatedShowsItsOwnColour() {
        val px = centrePixel(modern = false)
        assertTrue(isMostlyRed(px), "classic Animated background should show its red backdrop, got ${Integer.toHexString(px)}")
    }

    @Test
    fun modernAnimatedShowsItsOwnColourNotTheCoverOrScrim() {
        val px = centrePixel(modern = true)
        assertTrue(isMostlyRed(px), "modern Animated background should show its red backdrop, got ${Integer.toHexString(px)}")
    }
}
