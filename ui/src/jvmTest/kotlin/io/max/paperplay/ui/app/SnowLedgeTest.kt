package io.max.paperplay.ui.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
        repeat(600) { l.advance(0.1f) }
        assertTrue(l.total() > start + 100f * d, "snow after a minute: ${l.total()} from $start")
    }

    /** Snow grows only where and when a flake seen in front of the page lands. */
    @Test
    fun snowGrowsExactlyWhereAFlakeLands() {
        val l = ledge()
        var landed = 0
        repeat(1200) {
            val before = l.depth.copyOf()
            val flying = l.flakes.toList()
            l.advance(0.1f)
            val gone = flying - l.flakes.toSet()
            if (gone.isEmpty()) assertTrue(l.total() <= before.sum() + 0.01f * d, "snow from nowhere")
            for (f in gone) {
                landed++
                val c = (f.x / l.step).toInt()
                assertTrue(l.depth[c] > before[c], "no snow under the flake at column $c")
            }
        }
        assertTrue(landed > 10, "$landed flakes landed in two minutes")
    }

    @Test
    fun aShakeTakesAllSnowAndItBuildsUpAgain() {
        for (from in listOf(FLAKE_FROM_DP, 0f)) { // in the open, and under another bar
            val l = ledge().apply { lieDown(); fallDp = from }
            val before = l.total()
            l.shakeOff(seen = true)
            assertTrue(l.total() == 0f && l.falling.size in 10..120, "$from: ${l.falling.size} pieces")
            repeat(20) { l.advance(0.1f) }
            assertTrue(l.falling.isEmpty(), "$from: pieces left")
            repeat(3000) { l.advance(0.1f) }
            assertTrue(l.total() > before * 0.4f, "$from: ${l.total()} of $before came back")
            if (from == 0f) assertTrue(l.resting, "sheltered snow never comes to rest again")
        }
        val hidden = ledge().apply { lieDown(); shakeOff(seen = false) }
        assertTrue(hidden.total() == 0f && hidden.falling.isEmpty())
    }

    @Test
    fun onlyARealShakeCounts() {
        val d = io.max.paperplay.ui.ShakeDetector()
        // Walking, then one knock on the table.
        for (t in 0L..5_000L step 40L) assertFalse(d.onReading(0f, 9.8f + 4f * kotlin.math.sin(t / 80f), 0f, t))
        assertFalse(d.onReading(0f, 0f, 30f, 5_040L)); assertFalse(d.onReading(0f, 0f, 25f, 5_080L))
        // Shaken from side to side four times a second.
        val hits = (7_000L..8_400L step 40L).count { t -> d.onReading(28f * kotlin.math.sin(t * 0.0251f), 9.8f, 0f, t) }
        assertTrue(hits == 1, "$hits")
    }

    /** The mini player catches the flakes, so none pass its snow on the way to the bar below. */
    @Test
    fun snowUnderAnotherBarLiesStill() {
        val l = ledge().apply { lieDown(); fallDp = 0f }
        val before = l.depth.copyOf()
        repeat(600) { l.advance(0.1f) }
        assertTrue(l.flakes.isEmpty() && l.resting && before.contentEquals(l.depth))
    }

    @Test
    fun onlyAFewFlakesFallAtOnce() {
        for (width in listOf(380f * d, 1900f * d)) {
            val l = SnowLedge(width, 0f, d, seed = 1)
            var most = 0
            repeat(3000) { l.advance(0.1f); most = maxOf(most, l.flakes.size) }
            assertTrue(most in 1..14, "$most flakes at once on ${width / d} dp")
        }
    }

    @Test
    fun snowAlreadyLiesWhenTheEdgeIsFirstSeen() {
        for (width in listOf(104f * d, 380f * d, 1300f * d)) {
            val l = SnowLedge(width, 24f * d, d, seed = 1).apply { lieDown() }
            val mean = l.depth.average() / d
            println("lying on ${width / d} dp: mean $mean dp, deepest ${l.depth.max() / d}")
            assertTrue(mean in 2.0..8.0 && l.falling.isEmpty(), "mean depth $mean dp")
        }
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
        val l = ledge().apply { lieDown() }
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
        val ledge = SnowLedge(400f, 20f, 1f, 7).apply { lieDown() }
        val wide = ledge.resized(600f, 20f, 7)
        val mid = ledge.depth[ledge.columns / 2]
        assertTrue(mid > 1f, "snow lay: $mid")
        assertEquals(mid, wide.depth[wide.columns / 2], 0.5f)
        val back = wide.resized(400f, 20f, 7)
        for (i in 0 until ledge.columns) assertEquals(ledge.depth[i], back.depth[i], 1f)
    }
}
