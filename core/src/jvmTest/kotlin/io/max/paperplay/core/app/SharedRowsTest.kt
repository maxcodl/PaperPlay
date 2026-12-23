package io.max.paperplay.core.app

import io.max.paperplay.core.db.LibraryDatabase
import io.max.paperplay.core.db.libraryDriver
import io.max.paperplay.core.library.LibraryRepo
import io.max.paperplay.core.library.Song
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertSame

/** Refreshing the library must reuse the rows in memory, or every open list and the queue keep their own copy of it. */
class SharedRowsTest {
    private fun song(n: Long) = Song(
        1, n, "u$n", "r$n", "Song $n", "A", "", 200, 100, "audio/flac", "f$n", 0, null, null, null,
        null, null, null, false, false, false, 0, "words $n", 0, null, false, 0, 0, 0, false, 0, 0, 0, null, null, null, null,
    )

    private fun library() = LibraryRepository(LibraryRepo(LibraryDatabase(libraryDriver())) { 5 }) { 5 }
        .also { it.replaceSongs(listOf(song(1), song(2))) }

    @Test fun aRefreshReusesTheRowsThatDidNotChange() = runBlocking {
        val lib = library()
        val before = lib.allSongs().first().associateBy { it.unique_id }
        lib.replaceSongs(listOf(song(2).copy(plays = 3)))
        val after = lib.allSongs().first { l -> l.any { it.plays == 3L } }.associateBy { it.unique_id }
        assertSame(before["u1"], after["u1"])
        assertNotSame(before["u2"], after["u2"])
        assertEquals(3, after["u2"]!!.plays)
        lib.close()
    }

    @Test fun theRestoredQueueAndTheLibraryShareRows() = runBlocking {
        val lib = library()
        val queued = lib.songByUniqueId("u1")!!
        assertSame(queued, lib.allSongs().first().first { it.unique_id == "u1" })
        assertSame(queued, lib.songByUniqueId("u1"))
        assertSame(queued, lib.artist("A").first().first { it.unique_id == "u1" })
        lib.close()
    }

    @Test fun aSingleReadNeverGivesAnOldRow() {
        val lib = library()
        lib.songByUniqueId("u1")
        lib.replaceSongs(listOf(song(1).copy(lyrics = "new words")))
        assertEquals("new words", lib.songByUniqueId("u1")!!.lyrics)
        lib.close()
    }
}
