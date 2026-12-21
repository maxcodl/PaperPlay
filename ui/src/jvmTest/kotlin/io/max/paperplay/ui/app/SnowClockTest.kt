package io.max.paperplay.ui.app

import androidx.compose.runtime.BroadcastFrameClock
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class SnowClockTest {
    /** All pieces of snow on a PC move in the same steps, evenly, without asking for a frame: asking drew the window twice a step. */
    @Test
    fun pcSnowSharesItsStepsAndOutlivesTheLoopThatSleeps() = runBlocking {
        val clock = BroadcastFrameClock()
        val seen = List(4) { mutableListOf<Long>() }
        withContext(clock) {
            val loops = seen.map { out -> launch { while (true) out += pcSnowStep() } }
            repeat(20) { delay(30); assertFalse(clock.hasAwaiters, "snow asked for a frame") }
            assertTrue(seen[0].size in 10..32, "${seen[0].size} steps in at least 600 ms")
            val shared = seen.minOf { it.size }
            seen.forEach { assertEquals(seen[0].take(shared), it.take(shared)) }
            assertTrue(seen[0].zipWithNext().count { (a, b) -> b - a == 33_333_333L } >= seen[0].size / 2, "uneven steps")
            loops[0].cancelAndJoin()
            val before = seen[1].size
            delay(300)
            assertTrue(seen[1].size > before + 2, "snow stopped with the loop that slept")
            loops.forEach { it.cancelAndJoin() }
        }
    }
}
