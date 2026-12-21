package io.max.paperplay.core.app

import io.max.paperplay.core.account.ChatPost
import io.max.paperplay.core.account.asSong
import io.max.paperplay.core.backup.Fs
import io.max.paperplay.core.library.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays a song of the chat index without adding it to the library. The account streams it; the tiny cover Telegram keeps in the
 * post is written to a temporary file until the start of the file is down, then the file's own tags and cover replace it ([onFile]).
 * When nothing is playing and [ttlMs] (a day) has passed, previewed songs that did not reach the library lose their cover files
 * and the account's downloaded audio is cleared, so replaying within the day needs no download.
 */
class IndexPreview(
    private val dir: String,
    private val inLibrary: (String) -> Boolean,
    private val playingId: () -> String?,
    /** A song is being streamed through the account right now; clearing its downloads would take it away. */
    private val streaming: () -> Boolean,
    private val busy: () -> Boolean,
    private val clearDownloads: suspend () -> Unit,
    /** A library song uses this cover file. */
    private val coverUsed: (String) -> Boolean,
    scope: CoroutineScope,
    private val clock: () -> Long,
    private val ttlMs: Long = 24 * 60 * 60_000L,
) {
    private val seen = HashMap<String, Long>()

    init {
        scope.launch {
            runCatching { removeLeftovers() }
            while (true) {
                delay(60_000)
                sweep()
            }
        }
    }

    /** The post as a song the player can queue: streamed by the account, cover from the post's own thumbnail. */
    fun song(post: ChatPost): Song {
        val cover = post.thumb?.takeIf { it.isNotEmpty() }?.let { bytes ->
            val path = "$dir/${post.uniqueId.filter { it.isLetterOrDigit() }}.jpg"
            runCatching { Fs.mkdirs(dir); if (!Fs.exists(path)) Fs.write(path, bytes); path }.getOrNull()
        }
        synchronized(seen) { seen[post.uniqueId] = clock() }
        return (synchronized(seen) { fromFile[post.uniqueId] } ?: post.asSong().copy(remote_id = ACCOUNT_REMOTE, cover_path = cover))
            .also { synchronized(seen) { songs[it.unique_id] = it } }
    }

    private val songs = HashMap<String, Song>()
    private val fromFile = HashMap<String, Song>()
    private val triedAt = HashMap<String, Long>()

    /**
     * News about the file of [uniqueId]: its first [have] bytes are at [path]. The cover sits at the start of most files, so it is
     * looked for at 512 KB, at every doubling after that, and once more when the file is [complete]. Returns the song when it changed.
     */
    fun onFile(uniqueId: String, path: String, have: Long, complete: Boolean, read: (Long, Int) -> ByteArray): Song? {
        synchronized(seen) {
            if (uniqueId !in seen || uniqueId in fromFile) return null
            if (!complete && have < (triedAt[uniqueId]?.times(2) ?: FIRST_TRY_BYTES)) return null
            triedAt[uniqueId] = have
        }
        return fromFile(uniqueId, path, have, needCover = !complete, read)
    }

    /** The cover read from the file of a previewed song, for the song when it is added to the library. */
    fun coverInFile(uniqueId: String): ByteArray? = CoverImages.readFile(filePicture(uniqueId))

    private fun filePicture(uniqueId: String) = "$dir/${uniqueId.filter { it.isLetterOrDigit() }}_file.jpg"

    /** Pictures of an earlier run: [seen] is empty after a restart, so [sweep] does not know them. */
    internal fun removeLeftovers() {
        for ((path, modified) in CoverImages.listFiles(dir)) {
            if (clock() - modified > ttlMs && !coverUsed(path)) runCatching { Fs.deleteRecursively(path) }
        }
    }

    /**
     * The previewed song with the title, artist, album, year, genre and cover read from its downloaded file at [path] (the post's
     * own names stay where the file has none). Null when [uniqueId] is not a preview, the file has no tags, or [needCover] and no whole cover is in the first [length] bytes.
     */
    private fun fromFile(uniqueId: String, path: String, length: Long, needCover: Boolean, read: (Long, Int) -> ByteArray): Song? {
        if (!isPreview(uniqueId)) return null
        val song = synchronized(seen) { songs[uniqueId] } ?: return null
        val tags = runCatching { io.max.paperplay.core.metadata.readEmbeddedTags(io.max.paperplay.core.metadata.TagSource(length, read)) }.getOrNull() ?: return null
        if (needCover && tags.cover == null) return null
        val cover = tags.cover?.let { bytes ->
            val p = filePicture(uniqueId)
            runCatching { Fs.mkdirs(dir); Fs.write(p, bytes); p }.getOrNull()
        }
        val out = song.copy(
            title = tags.title ?: song.title, artist = tags.artist ?: tags.albumArtist ?: song.artist, album = tags.album ?: song.album,
            year = tags.year?.toLong() ?: song.year, genre = tags.genre ?: song.genre, cover_path = cover ?: song.cover_path,
        )
        synchronized(seen) { fromFile[uniqueId] = out; songs[uniqueId] = out }
        return out
    }

    fun isPreview(uniqueId: String): Boolean = synchronized(seen) { uniqueId in seen } && !inLibrary(uniqueId)

    private suspend fun sweep() {
        val now = clock()
        val playing = playingId()
        val old = synchronized(seen) {
            if (playing != null && playing in seen) seen[playing] = now
            seen.filterValues { now - it > ttlMs }.keys.toList()
        }
        if (old.isEmpty() || busy() || streaming()) return
        // chisle: the account's downloads are cleared whole; TDLib cannot name one preview's file after a restart.
        if (old.any { !inLibrary(it) }) runCatching { clearDownloads() }
        old.forEach { id ->
            if (!inLibrary(id)) runCatching {
                Fs.deleteRecursively("$dir/${id.filter { it.isLetterOrDigit() }}.jpg")
                Fs.deleteRecursively(filePicture(id))
            }
            synchronized(seen) { seen.remove(id); songs.remove(id); fromFile.remove(id); triedAt.remove(id) }
        }
    }

    private companion object {
        const val FIRST_TRY_BYTES = 512L * 1024
    }
}
