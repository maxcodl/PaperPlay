package io.max.paperplay.core.sync

import io.max.paperplay.core.app.MESSAGE_ID_STEP
import io.max.paperplay.core.telegram.FakeTdNative
import io.max.paperplay.core.telegram.TdClient
import io.max.paperplay.core.telegram.TdConfig
import io.max.paperplay.core.telegram.TdRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.put
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class BotSyncTransportTest {
    /** A channel as getMessages sees it: server ids to file names (null: a message without a file). */
    private class Channel(vararg posts: Pair<Int, String?>) {
        val posts = posts.toMap(HashMap())
        var calls = 0
        suspend fun fetch(ids: List<Long>): List<ProbedMessage> {
            calls++
            return ids.mapNotNull { id ->
                val server = (id / MESSAGE_ID_STEP).toInt()
                if (server !in posts) null else ProbedMessage(id, posts[server]?.let { SyncDoc(id, it, 1) })
            }
        }
    }

    private fun id(server: Int) = server * MESSAGE_ID_STEP

    @Test
    fun findsKnownFilesAndNewOnesAbove() = runBlocking {
        val ch = Channel(1 to null, 5 to "paperplay-sync-a-1.pps", 9 to "paperplay-sync-b-2.pps", 12 to "paperplay-sync-c-3.pps")
        val (docs, high) = probeSyncDocs(known = listOf(id(5)), high = id(9), window = 5, fetch = ch::fetch)
        // 9 is below the old high and not known: the other device replaced its file in place, so it is known on later runs.
        assertEquals(listOf("paperplay-sync-c-3.pps", "paperplay-sync-a-1.pps"), docs.map { it.fileName })
        assertEquals(id(12), high)
    }

    /** 22 Dec: two requests back to back at every start, and Telegram refused the second ("Too Many Requests", wait 13 s). */
    @Test
    fun nothingNewIsOneRequest() = runBlocking {
        val ch = Channel(5 to "paperplay-sync-a-1.pps", 9 to "paperplay-sync-b-2.pps")
        val (docs, high) = probeSyncDocs(known = listOf(id(5), id(9)), high = id(9), window = 5, fetch = ch::fetch)
        assertEquals(listOf("paperplay-sync-b-2.pps", "paperplay-sync-a-1.pps"), docs.map { it.fileName })
        assertEquals(id(9), high)
        assertEquals(1, ch.calls)
    }

    @Test
    fun stopsAtTheFirstEmptyWindow() = runBlocking {
        val ch = Channel(3 to "paperplay-sync-a-1.pps", 20 to "paperplay-sync-b-1.pps")
        val (docs, high) = probeSyncDocs(known = emptyList(), high = id(3), window = 5, fetch = ch::fetch)
        assertEquals(emptyList(), docs)
        assertEquals(id(3), high)
        assertEquals(1, ch.calls)
    }

    @Test
    fun aGapSmallerThanTheWindowIsCrossed() = runBlocking {
        val ch = Channel(3 to null, 7 to null, 11 to "paperplay-sync-b-4.pps")
        val (docs, high) = probeSyncDocs(known = emptyList(), high = id(3), window = 5, fetch = ch::fetch)
        assertEquals(listOf("paperplay-sync-b-4.pps"), docs.map { it.fileName })
        assertEquals(id(11), high)
    }

    /** A new post was not found again (22 Dec): the app took it for deleted and posted another copy every hour. */
    @Test
    fun aFileJustPostedIsFoundByTheNextListing() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val name = "paperplay-chats-a-7.pps"
        val fake = FakeTdNative { _, req ->
            val extra = req["@extra"]!!
            fun message(id: Long) = buildJsonObject {
                put("@type", "message"); put("id", id)
                put("content", buildJsonObject { put("@type", "messageDocument"); put("document", buildJsonObject { put("file_name", name) }) })
            }
            when (req["@type"]!!.jsonPrimitive.content) {
                "sendMessage" -> listOf(
                    JsonObject(message(-1) + ("@extra" to extra)),
                    buildJsonObject { put("@type", "updateMessageSendSucceeded"); put("old_message_id", -1L); put("message", message(id(12))) },
                )
                "getMessages" -> listOf(buildJsonObject {
                    put("@type", "messages"); put("@extra", extra)
                    put("messages", JsonArray(req["message_ids"]!!.jsonArray.map { if (it.jsonPrimitive.long == id(12)) message(id(12)) else JsonNull }))
                })
                else -> listOf(buildJsonObject { put("@type", "ok"); put("@extra", extra) })
            }
        }
        try {
            val client = TdClient(TdRuntime(fake, scope, Dispatchers.IO), TdConfig(1, "hash", "123:fake-token", "/db", "/files", "key")).also { it.start() }
            val settings = MapSettings().also { it.put(TgSyncKeys.BOT_HIGH, id(9).toString()) }
            val transport = BotSyncTransport({ client }, { -1001L }, Files.createTempDirectory("pp-botsync").toString(), settings)
            transport.list()
            assertEquals(id(12), transport.send(name, byteArrayOf(1)))
            assertEquals(listOf(name), transport.list().map { it.fileName })
        } finally { scope.cancel() }
    }

    @Test
    fun channelInput() {
        assertEquals(-1001234567890L, BotSyncTransport.parseChannel("-1001234567890"))
        assertEquals(-1001234567890L, BotSyncTransport.parseChannel(" 1234567890 "))
        assertEquals(-1001234567890L, BotSyncTransport.parseChannel("https://t.me/c/1234567890/2"))
        assertNull(BotSyncTransport.parseChannel("my channel"))
    }
}
