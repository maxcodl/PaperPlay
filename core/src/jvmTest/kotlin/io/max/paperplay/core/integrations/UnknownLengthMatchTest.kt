package io.max.paperplay.core.integrations

import io.max.paperplay.core.account.ChatPost
import io.max.paperplay.core.account.asSong
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Songs posted to Telegram as plain files have no length. */
class UnknownLengthMatchTest {
    private fun song(title: String, artist: String, length: Int = 0) = ChatPost(-5, 1, "u1", title, artist, length, 10, "audio/flac", "a.flac", 1).asSong()

    @Test
    fun `the same full title and artist is enough when the song has no length`() {
        assertEquals(MatchKind.Sure, matchKind(song("blame's on me", "Alexander Stewart"), "blame's on me", "Alexander Stewart", 138))
        assertEquals(MatchKind.Sure, matchKind(song("SO TIRED", "NUEKI, TOLCHONOV"), "SO TIRED", "NUEKI, TOLCHONOV", 173))
    }

    @Test
    fun `another version or a wrong length still needs the owner`() {
        assertEquals(MatchKind.Maybe, matchKind(song("Love Me (Remastered 2011)", "Harrykahanhai"), "Love Me", "Harrykahanhai", 138))
        assertEquals(MatchKind.Maybe, matchKind(song("Love Me", "Harrykahanhai", 300), "Love Me", "Harrykahanhai", 138))
        assertNull(matchKind(song("Love Me", "Somebody Else"), "Love Me", "Harrykahanhai", 138))
    }
}
