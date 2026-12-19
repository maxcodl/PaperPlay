package io.max.paperplay.ui.app

import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ChristmasTest {

    private fun ms(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test
    fun monthMatchesJavaTime() {
        var day = LocalDate.of(1969, 1, 1)
        while (day.year < 2101) {
            assertEquals(day.monthValue, monthOf(day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 43_200_000L), "$day")
            day = day.plusDays(1)
        }
        assertEquals(12, monthOf(ms(2026, 12, 31) + 86_399_999L))
        assertEquals(1, monthOf(ms(2027, 1, 1)))
    }

    private fun brightPixels(christmas: Boolean, modern: Boolean): Int {
        val prefs = UiPrefs({ k -> when (k) { "bg_mode" -> "plain"; "christmas" -> "$christmas"; else -> null } }, { _, _ -> })
        val scene = androidx.compose.ui.ImageComposeScene(width = 200, height = 400, density = androidx.compose.ui.unit.Density(1f)) {
            io.max.paperplay.ui.theme.PaperPlayTheme(dark = true, dynamic = false, amoled = true) {
                val scheme = androidx.compose.material3.MaterialTheme.colorScheme
                val tokens = io.max.paperplay.ui.theme.resolveModernTokens(enabled = modern, scheme = scheme, dark = true, amoled = true, reducedTransparency = false)
                androidx.compose.runtime.CompositionLocalProvider(io.max.paperplay.ui.theme.LocalModernTokens provides tokens) {
                    AppBackground(prefs, coverUri = null, base = scheme.background, playing = false)
                }
            }
        }
        try {
            val px = scene.render().toComposeImageBitmap().toPixelMap()
            var n = 0
            for (x in 0 until px.width) for (y in 0 until px.height) if (px[x, y].red > 0.7f && px[x, y].green > 0.7f) n++
            return n
        } finally {
            scene.close()
        }
    }

    @Test
    fun snowFallsOnlyWhileOn() {
        for (modern in listOf(false, true)) {
            assertEquals(0, brightPixels(christmas = false, modern = modern), "no snow when off (modern=$modern)")
            assertTrue(brightPixels(christmas = true, modern = modern) > 50, "snow drawn when on (modern=$modern)")
        }
    }

    @Test
    fun switchChoiceHoldsOverTheDefault() {
        val store = mutableMapOf<String, String>()
        val prefs = UiPrefs({ store[it] }, { k, v -> store[k] = v })
        prefs.putChristmas(false)
        assertFalse(UiPrefs({ store[it] }, { _, _ -> }).christmasOn)
        prefs.putChristmas(true)
        assertTrue(UiPrefs({ store[it] }, { _, _ -> }).christmasOn)
    }
}
