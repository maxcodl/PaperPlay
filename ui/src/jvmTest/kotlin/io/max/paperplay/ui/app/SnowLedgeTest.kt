package io.max.paperplay.ui.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SnowLedgeTest {
    private val d = 3f
    private fun ledge() = SnowLedge(380f * d, 34f * d, d, seed = 1)
    private fun SnowLedge.total() = depth.sum()

    @Test
    fun snowBuildsUpFromLandingFlakes() {
        val l = ledge()
        l.advance(0.1f)
        val start = l.total()
        repeat(200) { l.advance(0.1f) }
        assertTrue(l.total() > start + 100f * d, "snow after 20 s: ${l.total()} from $start")
    }

    @Test
    fun slopesStayWithinWhatSnowHolds() {
        val l = ledge()
        repeat(600) {
            l.advance(0.1f)
            for (i in 0 until l.columns - 1) {
                // The drop where a rounded end stops holding snow is an edge, not a slope.
                if (l.holds[i] < 0.5f || l.holds[i + 1] < 0.5f) continue
                val step = abs(l.depth[i] - l.depth[i + 1])
                // One fresh landing can add a little on top of the slope the sweep leaves.
                assertTrue(step <= 0.5f * l.step + 0.3f * d, "step ${step / d} dp at column $i")
            }
        }
    }

    @Test
    fun roundedEndsShedTheirSnow() {
        val l = ledge()
        repeat(600) {
            l.advance(0.1f)
            // At most about 2.5 dp gathers on a steep end before it slides off; one step's sliding can add a little.
            for (i in 0 until l.columns) if (l.holds[i] < 0.5f) assertTrue(l.depth[i] < 3.2f * d, "snow on the steep end at column $i: ${l.depth[i] / d} dp")
        }
    }

    @Test
    fun deepSnowBreaksOffAndFallsAway() {
        val l = ledge()
        var broke = false
        var deepest = 0f
        repeat(3000) {
            val before = l.total()
            val lumps = l.falling.count { f -> !f.powder }
            l.advance(0.1f)
            deepest = maxOf(deepest, l.depth.max())
            if (l.falling.count { f -> !f.powder } > lumps && l.total() < before) broke = true
        }
        assertTrue(broke, "a piece broke off")
        assertTrue(deepest <= 10.5f * d, "deepest snow ${deepest / d} dp")
        // A falling piece moves down, fades, and is gone within its life.
        val f = l.falling.firstOrNull() ?: run { while (l.falling.isEmpty()) l.advance(0.1f); l.falling.first() }
        val y = f.y
        val a = f.alpha
        l.advance(0.05f)
        assertTrue(f.y > y && f.alpha < a)
        val tracked = f
        repeat(30) { l.advance(0.05f) }
        assertTrue(tracked !in l.falling)
    }

    @Test
    fun movesEveryFrameOnlyPartOfTheTime() {
        val l = ledge()
        var falling = 0
        val steps = 6000
        repeat(steps) { l.advance(0.1f); if (l.falling.isNotEmpty()) falling++ }
        assertTrue(falling < steps * 0.3f, "every-frame steps ${falling * 100 / steps} %")
        println("snow falling ${falling * 100 / steps} % of the time")
    }

    private fun abs(v: Float) = kotlin.math.abs(v)

    @Test
    fun snowKeepsItsShapeWhenTheEdgeResizes() {
        val ledge = SnowLedge(400f, 20f, 1f, 7).apply { repeat(300) { advance(0.1f) } }
        val wide = ledge.resized(600f, 20f, 7)
        val mid = ledge.depth[ledge.columns / 2]
        assertTrue(mid > 1f, "snow lay: $mid")
        assertEquals(mid, wide.depth[wide.columns / 2], 0.5f)
        val back = wide.resized(400f, 20f, 7)
        for (i in 0 until ledge.columns) assertEquals(ledge.depth[i], back.depth[i], 1f)
    }
}
