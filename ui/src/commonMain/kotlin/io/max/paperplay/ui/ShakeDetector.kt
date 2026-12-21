package io.max.paperplay.ui

/** Tells a shake from walking or putting the phone down: [JOLTS] hard jolts within [WITHIN_MS]. */
internal class ShakeDetector {
    private val jolts = ArrayDeque<Long>()
    private var quietUntil = 0L

    /** One reading in m/s2, gravity included. True once for each shake. */
    fun onReading(x: Float, y: Float, z: Float, atMs: Long): Boolean {
        if (atMs < quietUntil || x * x + y * y + z * z < HARD * HARD) return false
        // One jolt lasts several readings.
        if (jolts.isNotEmpty() && atMs - jolts.last() < APART_MS) return false
        jolts.addLast(atMs)
        while (atMs - jolts.first() > WITHIN_MS) jolts.removeFirst()
        if (jolts.size < JOLTS) return false
        jolts.clear()
        quietUntil = atMs + QUIET_MS
        return true
    }

    private companion object {
        const val HARD = 18f
        const val JOLTS = 3
        const val APART_MS = 100L
        const val WITHIN_MS = 1_000L
        const val QUIET_MS = 1_500L
    }
}
