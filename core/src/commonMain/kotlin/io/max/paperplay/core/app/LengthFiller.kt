package io.max.paperplay.core.app

import io.max.paperplay.core.library.Song
import io.max.paperplay.core.metadata.TagSource
import io.max.paperplay.core.metadata.readDurationSeconds
import io.max.paperplay.core.telegram.TdClient
import io.max.paperplay.core.telegram.request
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.put
import kotlin.time.Duration.Companion.seconds

/**
 * Telegram gives no length for a song posted as a plain file, so it shows 0:00 and playlists cannot check it. This fetches the start of
 * each such file, one at a time, and reads the length from its header. Each song is tried once per run of the app.
 */
class LengthFiller(
    private val songs: () -> List<Song>,
    private val clientFor: (Song) -> TdClient?,
    private val isStreaming: (String) -> Boolean,
    private val canRun: () -> Boolean,
    private val save: (uniqueId: String, seconds: Long) -> Unit,
    private val log: (String) -> Unit,
) {
    private val tried = HashSet<String>()

    suspend fun run() {
        if (!canRun()) return
        var filled = 0
        val todo = songs().filter { it.duration_sec <= 0 && it.remote_id.isNotEmpty() && it.unique_id !in tried }
        for (s in todo) {
            if (!canRun()) break
            if (isStreaming(s.unique_id)) continue
            val client = clientFor(s) ?: continue
            tried += s.unique_id
            val seconds = try { lengthOf(client, s) } catch (e: CancellationException) { throw e } catch (e: Exception) { 0 }
            if (seconds > 0) { save(s.unique_id, seconds.toLong()); filled++ }
            delay(1.seconds)
        }
        if (todo.isNotEmpty()) log("Lengths read from files: $filled of ${todo.size}")
    }

    private suspend fun lengthOf(client: TdClient, song: Song): Int {
        val file = client.call(request("getRemoteFile") { put("remote_file_id", song.remote_id) })
        val id = file.long("id") ?: return 0
        val before = file.obj("local")
        val untouched = (before?.long("downloaded_size") ?: 0L) == 0L && (before?.long("downloaded_prefix_size") ?: 0L) == 0L
        try {
            // A big cover comes before the sound in an MP3 file, so a second try reads further.
            for (limit in intArrayOf(SMALL_START, BIG_START)) {
                val got = withTimeoutOrNull(20.seconds) {
                    client.call(request("downloadFile") {
                        put("file_id", id); put("priority", 1); put("offset", 0); put("limit", limit); put("synchronous", true)
                    })
                } ?: return 0
                lengthIn(got, song.size).let { if (it > 0) return it }
            }
            return 0
        } finally {
            // TDLib never cleans up an unfinished file itself. One that had bytes before is playing or cached, and stays.
            if (untouched && !isStreaming(song.unique_id)) withContext(NonCancellable) {
                runCatching { client.call(request("deleteFile") { put("file_id", id) }) }
            }
        }
    }

    private fun lengthIn(file: JsonObject, size: Long): Int {
        val local = file.obj("local") ?: return 0
        val path = local.str("path")?.takeIf { it.isNotEmpty() } ?: return 0
        val have = local.long("downloaded_prefix_size") ?: 0L
        return startLength(size, have) { off, n -> readRange(path, off, n) }
    }

    companion object {
        private const val SMALL_START = 256 * 1024
        private const val BIG_START = 3 * 1024 * 1024
    }
}

/** The length of a file of [size] bytes of which only the first [have] are here: nothing past them is read. */
internal fun startLength(size: Long, have: Long, read: (Long, Int) -> ByteArray): Int =
    readDurationSeconds(TagSource(size) { off, n -> if (off >= have) ByteArray(0) else read(off, minOf(n.toLong(), have - off).toInt()) })
