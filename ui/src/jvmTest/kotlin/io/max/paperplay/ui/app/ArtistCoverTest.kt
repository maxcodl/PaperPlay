package io.max.paperplay.ui.app

import kotlin.test.Test
import kotlin.test.assertEquals

class ArtistCoverTest {
    @Test
    fun guestsNamedOnlyInTheTitleAreArtistsOfTheSong() {
        val names = creditArtists("Plain White T's", "Hey There Delilah (feat. LØLØ)")
        assertEquals(listOf("Plain White T's", "LØLØ"), names)
        assertEquals(listOf("Charlie Puth", "Selena Gomez"), creditArtists("Charlie Puth, Selena Gomez", "We Don't Talk Anymore (feat. Selena Gomez)"))
        assertEquals(listOf("Zedd"), creditArtists("Zedd", "Clarity (Live) [Remastered]"))
    }

    @Test
    fun aGuestSpotIsTheLastChoiceForAnArtistsPicture() {
        val credits = listOf("Charlie Puth, Selena Gomez", "Selena Gomez, Marshmello", "Selena Gomez")
        assertEquals(listOf(2, 1, 0), credits.map { coverRank("selena gomez", creditArtists(it)) })
    }
}
