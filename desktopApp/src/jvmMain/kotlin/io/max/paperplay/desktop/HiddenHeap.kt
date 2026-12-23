package io.max.paperplay.desktop

import kotlinx.coroutines.delay

/**
 * While the window is hidden the heap grows with every sync and the JVM keeps the space, because nothing presses it to collect. Once a
 * minute this looks at the [committed] heap and runs [collect] when it is [growBytes] over its lowest and has stopped growing (a
 * collection in the middle of the work frees nothing). Only the heap: the working set is not emptied again, so playback is not paged out.
 */
internal suspend fun keepHeapSmall(committed: () -> Long, collect: () -> Unit, growBytes: Long = 64L shl 20, wait: suspend () -> Unit = { delay(60_000) }) {
    var low = committed()
    var last = low
    while (true) {
        wait()
        val now = committed()
        low = minOf(low, now)
        if (now - low >= growBytes && now <= last) { collect(); low = committed() }
        last = committed()
    }
}
