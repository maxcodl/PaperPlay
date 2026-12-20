package io.max.paperplay.ui.app

import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.clipPath

/** The Christmas theme's accent: a festive red that replaces the chosen colours while the theme is on. */
val CHRISTMAS_RED: Int = 0xFFC62828.toInt()

/** The Christmas theme's second colour: pine green for secondary and tertiary roles. */
val CHRISTMAS_GREEN: Int = 0xFF2E7D32.toInt()

/** The month (1..12, UTC) of a time in epoch milliseconds. Days-to-civil-date arithmetic, so common code needs no date library. */
internal fun monthOf(epochMs: Long): Int {
    val z = epochMs.floorDiv(86_400_000L) + 719_468L
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097L
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    return (if (mp < 10) mp + 3 else mp - 9).toInt()
}

/** The greeting for a local time: Merry Christmas on 24-26 Dec and Happy New Year on 31 Dec and 1 Jan while [festive], else by hour. */
internal fun greetingFor(month: Int, day: Int, hour: Int, festive: Boolean): String = when {
    festive && month == 12 && day in 24..26 -> "Merry Christmas"
    festive && (month == 12 && day == 31 || month == 1 && day == 1) -> "Happy New Year"
    hour < 12 -> "Good morning"
    hour < 18 -> "Good afternoon"
    else -> "Good evening"
}

/** The greeting for now, festive while the Christmas theme is on. */
@androidx.compose.runtime.Composable
internal fun currentGreeting(): String {
    val m = io.max.paperplay.ui.nowMoment()
    return greetingFor(m.month, m.day, m.hour, LocalUiPrefs.current?.christmasOn == true)
}

/**
 * A still cap of snow along the top edge, inside [shape], drawn over the content when [on].
 * Lumps come from a fixed sequence, so the cap looks the same every frame and needs no animation.
 */
internal fun androidx.compose.ui.Modifier.snowCap(on: Boolean, shape: androidx.compose.ui.graphics.Shape): androidx.compose.ui.Modifier =
    if (!on) this else drawWithCache {
        val outline = shape.createOutline(size, layoutDirection, this)
        val clip = androidx.compose.ui.graphics.Path().apply { addOutline(outline) }
        val cap = snowCapPath(size.width, 2.5f * density, 2.5f * density, 9f * density)
        val shade = androidx.compose.ui.graphics.Path().apply { addPath(cap, androidx.compose.ui.geometry.Offset(0f, 1.2f * density)) }
        onDrawWithContent {
            drawContent()
            clipPath(clip) {
                drawPath(shade, androidx.compose.ui.graphics.Color(0xFF9DB4C8), alpha = 0.35f)
                drawPath(cap, androidx.compose.ui.graphics.Color.White, alpha = 0.95f)
            }
        }
    }

/** The cap's outline: a [base] thick band under the top edge whose lower edge bulges by up to [lump] in drifts [minWidth] to 2.5x wider. */
internal fun snowCapPath(width: Float, base: Float, lump: Float, minWidth: Float): androidx.compose.ui.graphics.Path {
    val p = androidx.compose.ui.graphics.Path()
    p.moveTo(0f, 0f)
    p.lineTo(width, 0f)
    var x = width
    var i = 0
    p.lineTo(x, base)
    while (x > 0f) {
        // A small fixed hash gives each drift its own width and height.
        val r1 = ((i * 7919 + 13) % 101) / 100f
        val r2 = ((i * 104_729 + 57) % 97) / 96f
        val w = minWidth * (1f + 1.5f * r1)
        val next = (x - w).coerceAtLeast(0f)
        p.quadraticTo((x + next) / 2, base + lump * (0.4f + 0.6f * r2) * 2f, next, base)
        x = next
        i++
    }
    p.close()
    return p
}

/** Id of the Christmas card that leads the mixes on Home while the theme is on. */
internal const val CHRISTMAS_MIX_ID = "christmas_songs"

private val christmasWords = Regex(
    "\\b(christmas|xmas|x-mas|noel|noël|jingle|santa|claus|mistletoe|sleigh|reindeer|rudolph|snowman|frosty|silent night|holy night|" +
        "winter wonderland|let it snow|feliz navidad|navidad|weihnacht\\w*|joy to the world|deck the hall\\w*|little drummer boy|" +
        "hark the herald|o come all ye faithful|o tannenbaum|white christmas|carol of the bells|nutcracker)\\b",
    RegexOption.IGNORE_CASE,
)

/** True when a song's title, album or genre names Christmas. */
internal fun isChristmasSong(title: String, album: String, genre: String?): Boolean =
    christmasWords.containsMatchIn(title) || christmasWords.containsMatchIn(album) ||
        genre?.contains("christmas", ignoreCase = true) == true || genre?.contains("holiday", ignoreCase = true) == true

/** The library's Christmas songs as a card, most played first; null when fewer than three are found. */
internal fun christmasMix(songs: List<io.max.paperplay.ui.state.SongUi>): io.max.paperplay.ui.state.CollectionUi? {
    val found = songs.filter { isChristmasSong(it.title, it.album, it.genre) }
        .sortedWith(compareByDescending<io.max.paperplay.ui.state.SongUi> { it.plays }.thenBy { it.title.lowercase() })
    if (found.size < 3) return null
    val covers = found.mapNotNull { it.coverUri }.distinct().take(4)
    return io.max.paperplay.ui.state.CollectionUi(
        CHRISTMAS_MIX_ID, "Christmas", "${found.size} songs", covers.firstOrNull(), found, covers, slotLabel = "Christmas",
    )
}

/** [home] with the Christmas card first among the mixes while [on]; the songs are picked on a background thread. */
@androidx.compose.runtime.Composable
internal fun withChristmasMix(home: io.max.paperplay.ui.state.HomeUi, lib: io.max.paperplay.ui.state.LibraryUi, on: Boolean): io.max.paperplay.ui.state.HomeUi {
    val songs = (lib.songs as? io.max.paperplay.ui.state.Load.Ready)?.value
    val mix by androidx.compose.runtime.produceState<io.max.paperplay.ui.state.CollectionUi?>(null, songs, on) {
        value = if (on && songs != null) kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { christmasMix(songs) } else null
    }
    return androidx.compose.runtime.remember(home, mix) { mix?.let { home.copy(mixes = listOf(it) + home.mixes) } ?: home }
}

/** What a mix card opens: the Christmas card is a plain list, the daily mixes can mark songs as not fitting. */
internal fun mixDetail(m: io.max.paperplay.ui.state.CollectionUi): Detail =
    if (m.id == CHRISTMAS_MIX_ID) Detail.Songs(m.name, m.songs) else Detail.Mix(m.name, m.id, m.songs, m.subtitle, m.slotLabel)
