package io.max.paperplay.ui.app

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ColorPickerTest {

    @Test
    fun hexRoundTrips() {
        val c = Color(0xFFC62828.toInt())
        assertEquals("#C62828", c.toHex())
        assertEquals(c.toArgbInt(), parseHexColor("#C62828")!!.toArgbInt())
        assertEquals(c.toArgbInt(), parseHexColor(" c62828 ")!!.toArgbInt())
    }

    @Test
    fun badHexIsRejected() {
        assertNull(parseHexColor("#C6282"))
        assertNull(parseHexColor("#GG2828"))
        assertNull(parseHexColor(""))
    }

    @Test
    fun customAccentIsTheSeed() {
        val store = mutableMapOf<String, String>()
        val prefs = UiPrefs({ store[it] }, { k, v -> store[k] = v })
        prefs.putCustomAccent(0xFF123456.toInt())
        assertEquals("custom", prefs.accent)
        assertEquals(0xFF123456.toInt(), prefs.seed)
        assertEquals(0xFF123456.toInt(), UiPrefs({ store[it] }, { _, _ -> }).seed, "kept after a restart")
    }
}
