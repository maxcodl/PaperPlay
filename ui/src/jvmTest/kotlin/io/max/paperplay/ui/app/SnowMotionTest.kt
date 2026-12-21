package io.max.paperplay.ui.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals

class SnowMotionTest {
    private fun paint(px: Int, block: DrawScope.() -> Unit): ImageBitmap = ImageBitmap(px, px).also {
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(it), Size(px.toFloat(), px.toFloat()), block)
    }

    private fun ImageBitmap.middleY(): Float {
        val map = toPixelMap()
        var sum = 0f; var weight = 0f
        for (y in 0 until height) for (x in 0 until width) { val a = map[x, y].alpha; sum += a * (y + 0.5f); weight += a }
        return sum / weight
    }

    /** A near flake, since a five pixel one is too coarse to measure, in steps of a quarter pixel. A slow flake moves less than a pixel a frame. On whole pixels it stood still, then jumped, which looked jittery. */
    @Test
    fun aSlowFlakeMovesEvenlyBetweenPixels() {
        val dot = paint(64) { drawCircle(Color.White) }
        val sprites = SnowSprites(listOf(dot), listOf(dot))
        val seeds = FloatArray(12).also { it[8] = 0.5f; it[9] = 0.4f; it[10] = 0.9f; it[11] = 0f } // flake 2 only keeps its tilt
        val at = (0..20).map { frame -> paint(100) { drawSnowflakes(sprites, seeds, intArrayOf(2), 3, frame / 240f, null) }.middleY() }
        val perFrame = (12f + 50f * 0.9f) / 240f
        at.zipWithNext().forEachIndexed { i, (a, b) -> assertEquals(perFrame, b - a, 0.12f, "frame $i moved ${abs(b - a)} px") }
    }
}
