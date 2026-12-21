package io.max.paperplay.ui.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NavKeepTest {
    private fun at(tab: Int, detail: Detail?) = NavSnapshot(tab, null, null, detail, false, emptyList(), false, "home")

    @Test
    fun aScreenBuiltAnewOpensWhereItWas() {
        val home = at(0, null)
        val album = at(2, Detail.Album("Lover", "Taylor Swift"))
        NavKeep.keep(7, album, listOf(home))
        assertEquals(album, NavKeep.of(7))
        assertEquals(listOf(home), NavKeep.historyOf(7))
        assertNull(NavKeep.of(8), "a fresh start opens Home")
        assertEquals(emptyList(), NavKeep.historyOf(8))
    }
}
