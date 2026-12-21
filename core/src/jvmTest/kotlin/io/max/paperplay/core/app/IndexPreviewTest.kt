package io.max.paperplay.core.app

import io.max.paperplay.core.account.ChatPost
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IndexPreviewTest {
    private val scope = CoroutineScope(Dispatchers.IO)
    private val dir = Files.createTempDirectory("pp-preview").toFile()
    private val picture = ByteArray(700_000) { (it * 31).toByte() }

    @AfterTest
    fun stop() {
        scope.cancel()
        dir.deleteRecursively()
    }

    private fun preview(now: Long = System.currentTimeMillis(), used: (String) -> Boolean = { false }) =
        IndexPreview(dir.path, { false }, { null }, { false }, { false }, {}, used, scope, { now })

    private fun post() = ChatPost(1, 2, "AgAD-song", "Title", "Artist", 180, 4_000_000, "audio/flac", "a.flac", 0, thumb = ByteArray(800) { 1 })

    /** A FLAC file: an empty stream info block, then the cover as the last block, then sound. */
    private fun flac(): ByteArray {
        val body = ByteArrayOutputStream()
        DataOutputStream(body).apply {
            writeInt(3); writeInt(10); writeBytes("image/jpeg"); writeInt(0)
            repeat(4) { writeInt(0) }
            writeInt(picture.size); write(picture)
        }
        val out = ByteArrayOutputStream()
        DataOutputStream(out).apply {
            writeBytes("fLaC"); writeInt(34); write(ByteArray(34))
            writeInt((0x86 shl 24) or body.size()); write(body.toByteArray())
            write(ByteArray(3_000_000))
        }
        return out.toByteArray()
    }

    @Test
    fun theFullCoverShowsLongBeforeTheSongIsDown() {
        val p = preview()
        val song = p.song(post())
        val file = flac()
        val read = { off: Long, n: Int -> file.copyOfRange(off.toInt(), minOf(file.size, off.toInt() + n)) }
        fun news(have: Int) = file.copyOf(have).let { part -> p.onFile(song.unique_id, "x", have.toLong(), false) { off, n -> part.copyOfRange(minOf(off.toInt(), have), minOf(have, off.toInt() + n)) } }
        assertNull(news(100_000), "too early to look")
        assertNull(news(600_000), "only part of the cover is there")
        assertNull(news(900_000), "looked at 600 KB, so next at 1.2 MB")
        val now = assertNotNull(news(1_300_000))
        assertContentEquals(picture, File(now.cover_path!!).readBytes())
        assertNull(p.onFile(song.unique_id, "x", file.size.toLong(), true, read), "done once")
    }

    @Test
    fun aFinishedFileIsReadEvenRightAfterATry() {
        val p = preview()
        val song = p.song(post())
        val file = flac()
        assertNull(p.onFile(song.unique_id, "x", 600_000, false) { _, _ -> ByteArray(0) })
        assertNotNull(p.onFile(song.unique_id, "x", file.size.toLong(), true) { off, n -> file.copyOfRange(off.toInt(), minOf(file.size, off.toInt() + n)) })
    }

    @Test
    fun picturesOfAnEarlierRunGoAfterADay() {
        val day = 24 * 60 * 60_000L
        val now = System.currentTimeMillis()
        fun pic(name: String, age: Long) = File(dir, name).apply { writeBytes(ByteArray(9)); setLastModified(now - age) }
        val old = pic("old.jpg", 2 * day)
        val kept = pic("kept.jpg", 2 * day)
        val fresh = pic("fresh.jpg", day / 2)
        preview(now) { it.endsWith("kept.jpg") }.removeLeftovers()
        assertFalse(old.exists())
        assertTrue(kept.exists() && fresh.exists())
        assertEquals(2, dir.list()!!.size)
    }
}
