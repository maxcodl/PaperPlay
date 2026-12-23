package io.max.paperplay.desktop

import kotlinx.coroutines.delay

/**
 * While the window is hidden the heap grows with every sync and the JVM keeps the space, because nothing presses it to collect. Once a
 * minute this looks at the [committed] heap and runs [collect] when it is [growBytes] over its lowest and grew by less than that in
 * the last minute (a collection in the middle of a burst frees nothing; playing alone adds up to 25 MB every minute). Only the heap: the working set is not emptied again, so playback is not paged out.
 */
internal suspend fun keepHeapSmall(committed: () -> Long, collect: () -> Unit, growBytes: Long = 32L shl 20, wait: suspend () -> Unit = { delay(60_000) }) {
    var low = committed()
    var last = low
    while (true) {
        wait()
        val now = committed()
        low = minOf(low, now)
        if (now - low >= growBytes && now - last < growBytes) { collect(); low = committed() }
        last = committed()
    }
}
