package io.max.paperplay.core.sync

import io.max.paperplay.core.app.LibraryRepository
import io.max.paperplay.core.db.LibraryDatabase
import io.max.paperplay.core.db.libraryDriver
import io.max.paperplay.core.filing.GONE_KEY
import io.max.paperplay.core.library.LibraryRepo
import io.max.paperplay.core.library.Song
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class SyncMemoryTest {
    private fun song(i: Long) = Song(
        1, i, "u$i", "r$i", "Title \"$i\" \u0d2a", "artist", "album", 0, 100, "audio/mpeg", "t$i.mp3", i,
        null, null, null, "genre", 2000, null, false, false, false, 1, "line of lyrics\n".repeat(100), 0, null, false, 0, 0, 0, false, 0, 1, 0,
        null, null, null, null,
    )

    private fun library(songs: Long): LibraryRepository {
        val db = LibraryDatabase(libraryDriver())
        db.transaction { for (i in 1..songs) db.enrichQueries.replaceSong(song(i)) }
        return LibraryRepository(LibraryRepo(db) { 5 }) { 5 }
    }

    private val threads = java.lang.management.ManagementFactory.getThreadMXBean() as com.sun.management.ThreadMXBean
    private fun allocated(block: () -> Unit): Long {
        val id = Thread.currentThread().id
        val before = threads.getThreadAllocatedBytes(id)
        block()
        return threads.getThreadAllocatedBytes(id) - before
    }

    private fun liveHeap(): Long { repeat(3) { System.gc() }; return Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() } }

    @Test fun theBytesWrittenSongBySongAreTheOldOnes() {
        val a = library(20)
        val list = a.repo.createPlaylist("Mix")
        a.repo.db.lanQueries.insertEntryIfMissing(list, 1, 3, 7, null, 0)
        a.setPref(GONE_KEY, """{"x1":${System.currentTimeMillis()}}""")
        val s = SnapshotStore(a).build()
        assertContentEquals(SnapshotCodec.encode(s).toString().encodeToByteArray(), SnapshotCodec.encodeBytes(s))
        val empty = Snapshot(LibraryState(emptyMap(), emptyMap()))
        assertContentEquals(SnapshotCodec.encode(empty).toString().encodeToByteArray(), SnapshotCodec.encodeBytes(empty))
    }

    @Test fun everyKindOfChangeMovesTheFingerprint() {
        val a = library(3)
        val store = SnapshotStore(a)
        var last = store.fingerprint()
        fun moved(what: String, change: () -> Unit) { change(); val now = store.fingerprint(); assertNotEquals(last, now, what); last = now }
        moved("lyrics") { a.repo.db.enrichQueries.replaceSong(song(1).copy(lyrics = "other")) }
        moved("plays") { a.repo.db.enrichQueries.replaceSong(song(2).copy(plays = 9)) }
        moved("cover") { a.repo.db.enrichQueries.replaceSong(song(3).copy(cover_path = "c.jpg")) }
        var list = 0L
        moved("playlist") { list = a.repo.createPlaylist("Mix") }
        moved("entry") { a.repo.db.lanQueries.insertEntryIfMissing(list, 1, 1, 7, null, 0) }
        moved("entry removed") { a.repo.db.lanQueries.updateEntry(7, 8, 0, list, 1, 1) }
        moved("deletion") { a.setPref(GONE_KEY, """{"x1":${System.currentTimeMillis()}}""") }
        moved("lyrics by hand") { a.setPref(LYRICS_META_KEY, """{"u1":[1,5]}""") }
    }

    @Test fun checkingForChangesIsCheapAndRepeatedSyncsKeepNothing() {
        val store = SnapshotStore(library(2_000))
        store.fingerprint(); SnapshotCodec.encode(store.build()).toString()
        val check = allocated { store.fingerprint() }
        val whole = allocated { SnapshotCodec.encode(store.build()).toString().hashCode() }
        assertTrue(check * 2 < whole, "a check allocates $check bytes, building the library $whole")
        repeat(5) { store.fingerprint(); SnapshotCodec.encodeBytes(store.build()) }
        val before = liveHeap()
        repeat(40) { store.fingerprint(); SnapshotCodec.encodeBytes(store.build()) }
        val grown = liveHeap() - before
        assertTrue(grown < 2_000_000, "40 syncs left $grown bytes behind")
    }
}
