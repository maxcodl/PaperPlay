package io.max.paperplay.desktop

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

class HiddenHeapTest {
    /** The heap is [start], then each of [sizes] at one look a minute; returns the looks (from 1) where a collection ran. */
    private fun collections(start: Long, vararg sizes: Long, after: Long = 100): List<Int> {
        val at = ArrayList<Int>()
        var heap = start
        var look = 0
        runBlocking {
            try {
                keepHeapSmall({ heap }, { at += look; heap = after }, growBytes = 64) {
                    if (look == sizes.size) throw CancellationException("end")
                    heap = sizes[look++]
                }
            } catch (e: CancellationException) { }
        }
        return at
    }

    @Test fun aHeapThatGrewIsCollectedOnceItStopsGrowing() = assertEquals(listOf(3), collections(100, 200, 300, 300, 100, 110))

    /** Playing in the tray: a few MB more every minute, never still. It used to run up to 235 MB without one collection. */
    @Test fun aSlowCreepIsCollectedToo() = assertEquals(listOf(5), collections(100, 114, 128, 142, 156, 170))

    /** Measured on 23 Dec from 16:57 while playing: 18 to 26 MB more every minute. It ran on to 220 MB before the first collection. */
    @Test fun fastGrowthWhilePlayingIsCollectedToo() = assertEquals(listOf(4), collections(129, 135, 153, 176, 194, after = 120))

    @Test fun aQuietHeapIsLeftAlone() = assertEquals(emptyList(), collections(100, 120, 120, 150, 150, 163, 163))

    @Test fun everyLaterBurstIsCollectedToo() = assertEquals(listOf(2, 4), collections(100, 250, 250, 260, 260))

    @Test fun dataThatIsReallyInUseIsNotCollectedAgainAndAgain() = assertEquals(listOf(2), collections(100, 250, 250, 250, 250, 250, after = 250))
}
