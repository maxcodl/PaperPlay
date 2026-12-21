package io.max.paperplay.ui.app

import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import java.time.LocalDate
import java.time.ZoneOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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
        // Only while the season is on (paperplay.christmas); seasonOverTurnsEverythingOff covers the rest of the year.
        if (!CHRISTMAS_SEASON) return
        for (modern in listOf(false, true)) {
            assertEquals(0, brightPixels(christmas = false, modern = modern), "no snow when off (modern=$modern)")
            assertTrue(brightPixels(christmas = true, modern = modern) > 50, "snow drawn when on (modern=$modern)")
        }
    }

    /** The snow at two moments one second apart, with no song playing; true when the two frames differ. */
    private fun snowMoves(visible: Boolean): Boolean {
        val prefs = UiPrefs({ k -> when (k) { "bg_mode" -> "plain"; "christmas" -> "true"; else -> null } }, { _, _ -> })
        val scene = androidx.compose.ui.ImageComposeScene(width = 200, height = 400, density = androidx.compose.ui.unit.Density(1f)) {
            io.max.paperplay.ui.theme.PaperPlayTheme(dark = true, dynamic = false, amoled = true) {
                AppBackground(prefs, coverUri = null, base = androidx.compose.material3.MaterialTheme.colorScheme.background, playing = false, visible = visible)
            }
        }
        try {
            for (ms in 0L..1000L step 16) scene.render(ms * 1_000_000L)
            val a = scene.render(1_000_000_000L).toComposeImageBitmap().toPixelMap()
            for (ms in 1000L..2000L step 16) scene.render(ms * 1_000_000L)
            val b = scene.render(2_000_000_000L).toComposeImageBitmap().toPixelMap()
            for (x in 0 until a.width) for (y in 0 until a.height) if (a[x, y] != b[x, y]) return true
            return false
        } finally {
            scene.close()
        }
    }

    @Test
    fun snowFallsWhileNoSongPlaysAndStopsWhenHidden() {
        // Only while the season is on (paperplay.christmas); seasonOverTurnsEverythingOff covers the rest of the year.
        if (!CHRISTMAS_SEASON) return
        assertTrue(snowMoves(visible = true), "snow should move with the song stopped")
        assertFalse(snowMoves(visible = false), "snow should stand still while the full player covers the page")
    }

    @Test
    fun snowSecondsKeepFrameSteps() {
        val oneHourIn = 3_599_000_000_000L
        assertEquals(1f / 120f, snowSeconds(oneHourIn + 8_333_333L) - snowSeconds(oneHourIn), 0.001f)
    }

    @Test
    fun seasonOverTurnsEverythingOff() {
        if (CHRISTMAS_SEASON) return
        val prefs = UiPrefs({ k -> if (k == "christmas") "true" else null }, { _, _ -> })
        assertFalse(prefs.christmasOn)
        assertTrue(white(bars(true)) == white(bars(false)))
    }

    @Test
    fun switchChoiceHoldsOverTheDefault() {
        // Only while the season is on (paperplay.christmas); seasonOverTurnsEverythingOff covers the rest of the year.
        if (!CHRISTMAS_SEASON) return
        val store = mutableMapOf<String, String>()
        val prefs = UiPrefs({ store[it] }, { k, v -> store[k] = v })
        prefs.putChristmas(false)
        assertFalse(UiPrefs({ store[it] }, { _, _ -> }).christmasOn)
        prefs.putChristmas(true)
        assertTrue(UiPrefs({ store[it] }, { _, _ -> }).christmasOn)
    }

    @Test
    fun holidayGreetingsOnlyOnTheirDaysAndWhileOn() {
        assertEquals("Good evening", greetingFor(12, 23, 20, festive = true))
        for (d in 24..26) assertEquals("Merry Christmas", greetingFor(12, d, 9, festive = true))
        assertEquals("Good morning", greetingFor(12, 27, 9, festive = true))
        assertEquals("Happy New Year", greetingFor(12, 31, 15, festive = true))
        assertEquals("Happy New Year", greetingFor(1, 1, 0, festive = true))
        assertEquals("Good morning", greetingFor(1, 2, 0, festive = true))
        assertEquals("Good afternoon", greetingFor(12, 25, 15, festive = false))
        assertEquals("Good afternoon", greetingFor(1, 1, 15, festive = false))
    }

    @Test
    fun christmasSchemeIsRedWithPineGreen() {
        for (dark in listOf(true, false)) {
            val plain = io.max.paperplay.ui.theme.schemeFromSeed(CHRISTMAS_RED, dark)
            val festive = io.max.paperplay.ui.theme.schemeFromSeed(CHRISTMAS_RED, dark, CHRISTMAS_GREEN)
            assertEquals(plain.primary, festive.primary)
            assertEquals(plain.surface, festive.surface)
            for (c in listOf(festive.secondary, festive.secondaryContainer, festive.tertiary, festive.tertiaryContainer)) {
                val (h, s) = io.max.paperplay.ui.theme.hueSat(c.toArgbInt())
                assertTrue(h in 100f..150f && s > 0.25f, "dark=$dark hue $h sat $s")
            }
        }
    }

    private fun white(px: androidx.compose.ui.graphics.PixelMap): Int {
        var n = 0
        for (x in 0 until px.width) for (y in 0 until px.height) { val c = px[x, y]; if (c.red > 0.9f && c.green > 0.9f && c.blue > 0.9f) n++ }
        return n
    }

    /** The mini player and the bottom bar, drawn with the Christmas theme [christmas]; saved to SHOT when set. */
    private fun bars(christmas: Boolean, floating: Boolean = false): androidx.compose.ui.graphics.PixelMap {
        val prefs = UiPrefs({ k -> when (k) { "christmas" -> "$christmas"; "floating_nav" -> "$floating"; else -> null } }, { _, _ -> })
        val song = io.max.paperplay.ui.state.SongUi(id = "1", title = "Last Christmas", artist = "Wham!", durationSec = 240)
        val scene = androidx.compose.ui.ImageComposeScene(width = 820, height = 330, density = androidx.compose.ui.unit.Density(2f)) {
            io.max.paperplay.ui.theme.PaperPlayTheme(dark = true, seed = CHRISTMAS_RED, dynamic = false, amoled = false, second = CHRISTMAS_GREEN) {
                androidx.compose.runtime.CompositionLocalProvider(LocalUiPrefs provides prefs) {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background).padding(top = 8.dp)) {
                        MiniPlayer(io.max.paperplay.ui.state.PlaybackUiState(current = song, playing = true, durationMs = 240_000), {}, {}, {}, {}, progress = { 0.3f }, modifier = androidx.compose.ui.Modifier.padding(horizontal = 8.dp))
                        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(12.dp))
                        NavBar(0, com.kyant.backdrop.backdrops.rememberLayerBackdrop(), prefs, 0.dp, {})
                    }
                }
            }
        }
        try {
            // The snow is laid once the bar has a size, so it shows from the second frame.
            scene.render()
            val img = scene.render()
            System.getenv("SHOT")?.let { java.io.File("$it-$christmas-$floating.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(org.jetbrains.skia.Bitmap.makeFromImage(img)).encodeToData()!!.bytes) }
            return img.toComposeImageBitmap().toPixelMap()
        } finally {
            scene.close()
        }
    }

    @Test
    fun snowLiesOnTheBarsOnlyWhileOn() {
        // Only while the season is on (paperplay.christmas); seasonOverTurnsEverythingOff covers the rest of the year.
        if (!CHRISTMAS_SEASON) return
        val off = white(bars(false))
        val on = white(bars(true))
        bars(true, floating = true)
        assertTrue(on > off + 1000, "white pixels: on $on, off $off")
    }

    /** The PC sidebar, page panel and player bar with the theme [christmas]; saved to SHOT when set. */
    private fun desk(christmas: Boolean): androidx.compose.ui.graphics.PixelMap {
        val prefs = UiPrefs({ k -> if (k == "christmas") "$christmas" else null }, { _, _ -> })
        val song = io.max.paperplay.ui.state.SongUi(id = "1", title = "Last Christmas", artist = "Wham!", durationSec = 240)
        val scene = androidx.compose.ui.ImageComposeScene(width = 1100, height = 520, density = androidx.compose.ui.unit.Density(1f)) {
            io.max.paperplay.ui.theme.PaperPlayTheme(dark = true, seed = CHRISTMAS_RED, dynamic = false, amoled = false, second = CHRISTMAS_GREEN) {
                androidx.compose.runtime.CompositionLocalProvider(LocalUiPrefs provides prefs) {
                    androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                        androidx.compose.foundation.layout.Row(androidx.compose.ui.Modifier.weight(1f).padding(8.dp)) {
                            Sidebar("home", null, emptyList(), true, {}, {}, {}, {}, androidx.compose.ui.Modifier.width(220.dp).fillMaxHeight())
                            androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.width(8.dp))
                            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.weight(1f).fillMaxHeight().snowCap(christmas, appShape(16.dp, CornerArea.Panels), seed = 5).deskCard())
                        }
                        PlayerBar(io.max.paperplay.ui.state.PlaybackUiState(current = song, playing = true, durationMs = 240_000), 0.8f, io.max.paperplay.ui.FakePlayerControls(), io.max.paperplay.ui.previewActions(), {})
                    }
                }
            }
        }
        try {
            scene.render()
            val img = scene.render()
            System.getenv("SHOT")?.let { java.io.File("$it-desk-$christmas.png").writeBytes(org.jetbrains.skia.Image.makeFromBitmap(org.jetbrains.skia.Bitmap.makeFromImage(img)).encodeToData()!!.bytes) }
            return img.toComposeImageBitmap().toPixelMap()
        } finally {
            scene.close()
        }
    }

    @Test
    fun snowLiesOnThePcPanelsOnlyWhileOn() {
        val off = white(desk(false))
        val on = white(desk(true))
        assertTrue(on > off + 1000, "white pixels: on $on, off $off")
    }

    @Test
    fun christmasSongsFoundByTitleAlbumOrGenre() {
        assertTrue(isChristmasSong("Last Christmas", "Music from the Edge of Heaven", null))
        assertTrue(isChristmasSong("Jingle Bell Rock", "", null))
        assertTrue(isChristmasSong("Snow", "A Very Special Xmas", null))
        assertTrue(isChristmasSong("Song", "Album", "Holiday"))
        assertTrue(isChristmasSong("Stille Nacht", "Weihnachtslieder", null))
        assertFalse(isChristmasSong("Oye Como Va", "Abraxas", "Rock"))
        assertFalse(isChristmasSong("Santana Medley", "Supernatural", null))
        assertFalse(isChristmasSong("Wonderwall", "Morning Glory", "Britpop"))
    }

    @Test
    fun christmasMixNeedsThreeSongsMostPlayedFirst() {
        fun song(id: String, title: String, plays: Int) = io.max.paperplay.ui.state.SongUi(id = id, title = title, artist = "A", plays = plays)
        assertEquals(null, christmasMix(listOf(song("1", "Last Christmas", 1), song("2", "Santa Baby", 2), song("3", "Yellow", 9))))
        val mix = christmasMix(listOf(song("1", "Last Christmas", 1), song("2", "Santa Baby", 5), song("3", "Yellow", 9), song("4", "Feliz Navidad", 3)))!!
        assertEquals(listOf("2", "4", "1"), mix.songs.map { it.id })
        assertTrue(mixDetail(mix) is Detail.Songs)
    }
}
