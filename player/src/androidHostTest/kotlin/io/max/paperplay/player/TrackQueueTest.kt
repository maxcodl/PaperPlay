package io.max.paperplay.player

import kotlin.test.Test
import kotlin.test.assertEquals

class TrackQueueTest {
    @Test
    fun shortOnScreenAndWholeInTheBackground() {
        assertEquals(26_460, trackQueueFrames(44_100, 176_400, onScreen = true))
        assertEquals(176_400, trackQueueFrames(44_100, 176_400, onScreen = false))
        assertEquals(12_000, trackQueueFrames(48_000, 12_000, onScreen = true))
    }
}
