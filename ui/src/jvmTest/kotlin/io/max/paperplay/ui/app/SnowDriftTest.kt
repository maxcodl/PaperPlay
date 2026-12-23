package io.max.paperplay.ui.app

import androidx.compose.ui.geometry.Offset
import kotlin.test.Test
import kotlin.test.assertTrue

class SnowDriftTest {
    private val d = 2f
    private val edge = 30f * d
    private fun drift(share: Float = 0f) = SnowLedge(380f * d, 0f, d, seed = 1, driftDp = DRIFT_DP, manFromEndDp = 72f).apply { startDrift(share) }
    private fun SnowLedge.run(seconds: Int, each: () -> Unit = {}) = repeat(seconds * 10) { advance(0.1f); each() }

    @Test fun risesByItselfWithNoFlakes() {
        val l = drift().apply { fallDp = 0f }
        l.run(30)
        val c = l.columns / 3
        assertTrue(l.depth[c] in 0.3f * l.goal(c)..0.7f * l.goal(c), "half way after 30 s: ${l.depth[c]} of ${l.goal(c)}")
        l.run(60)
        assertTrue(l.depth[c] > 0.9f * l.goal(c) && l.depth[c] > 15f * d, "full after 90 s: ${l.depth[c] / d} dp")
        assertTrue(l.falling.isEmpty(), "nothing falls when no flake adds to it")
    }

    @Test fun flakesPileHigherAndPiecesFallByThemselves() {
        val l = drift(1f)
        val calm = drift(1f).apply { fallDp = 0f }
        var fell = false; var most = 0f
        calm.run(40); l.run(40)
        assertTrue(l.depth.sum() > calm.depth.sum() + 40f * d, "the flakes added nothing: ${l.depth.sum()} against ${calm.depth.sum()}")
        l.run(900) { fell = fell || l.falling.any { !it.powder }; most = maxOf(most, l.depth.max()) }
        assertTrue(fell, "no piece fell in 15 minutes, deepest ${most / d} dp")
        assertTrue(most <= (DRIFT_DP + 9f) * d, "deepest ${most / d} dp")
    }

    @Test fun thePointerPushesSnowOffAndItGrowsBack() {
        val l = drift(1f).apply { fallDp = 0f }
        val c = l.columns / 3
        val y = edge - l.depth[c] / 2
        l.plough(Offset(l.x(c - 40), y), Offset(l.x(c + 40), y), edge)
        assertTrue(l.depth[c] < 3f * d, "left ${l.depth[c] / d} dp")
        assertTrue(l.falling.isNotEmpty() && l.falling.size <= 41, "${l.falling.size} pieces")
        assertTrue(l.depth[c + 100] > 0.95f * l.goal(c + 100), "snow away from the pointer moved")
        l.run(90)
        assertTrue(l.depth[c] > 0.9f * l.goal(c), "back at ${l.depth[c] / d} dp")
    }

    @Test fun thePointerPushesThinSnowOffTheOtherBarsToo() {
        for (fall in listOf(FLAKE_FROM_DP, 0f)) {
            val l = SnowLedge(380f * d, 16f * d, d, seed = 4).apply { lieDown(); fallDp = fall }
            val c = l.columns / 2
            val before = l.depth.copyOf()
            assertTrue(!l.follow(Offset(l.x(c), 200f * d)) && !l.follow(null) && before.contentEquals(l.depth), "a pointer elsewhere moved snow")
            assertTrue(l.follow(Offset(l.x(c - 40), -2f * d)) && l.follow(Offset(l.x(c + 40), -2f * d)))
            assertTrue(before[c] > 1f * d && l.depth[c] < 0.6f * d, "from $fall: ${before[c] / d} dp to ${l.depth[c] / d} dp")
            assertTrue(l.falling.isNotEmpty())
            val left = l.depth.sum()
            l.follow(null); l.run(240)
            assertTrue(l.depth.sum() > left + 20f * d, "from $fall: it did not grow back")
        }
    }

    @Test fun aPointerAboveTheSnowLeavesIt() {
        val l = drift(0.3f)
        val before = l.depth.copyOf()
        l.plough(Offset(100f, 0f), Offset(300f, 0f), edge)
        assertTrue(before.contentEquals(l.depth) && l.falling.isEmpty())
    }

    @Test fun theSnowmanLooksAtThePointerFromAnywhereAndWavesOnlyWhenItIsClose() {
        val m = Snowman()
        fun look(to: Offset?, frames: Int = 60) = repeat(frames) { m.advance(1 / 60f, to) }
        look(Offset(-1200f, 0f))
        assertTrue(m.look.x < -0.9f && !m.waving && !m.turning, "far left: ${m.look}")
        look(Offset(0f, 700f))
        assertTrue(m.look.y > 0.9f && kotlin.math.abs(m.look.x) < 0.1f && !m.waving, "far up: ${m.look}")
        look(Offset(40f, 0f))
        assertTrue(m.look.x > 0.9f && m.waving && m.lift > 0f, "close: ${m.look}")
        look(Offset(40f, 0f), 120)
        assertTrue(!m.waving, "still waving while the pointer stays")
        look(null)
        assertTrue(m.look.getDistance() < 0.1f)
    }
}
