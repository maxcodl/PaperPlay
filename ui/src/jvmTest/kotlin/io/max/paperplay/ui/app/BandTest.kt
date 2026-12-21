package io.max.paperplay.ui.app

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

/** The PC draws snow and waves as triangles; they have to look like the filled path the phone draws. */
class BandTest {
    /** The same picture drawn twice must be one picture to the graphics chip, or every flake is uploaded again on each frame. */
    @Test
    fun aFinishedPictureIsNotCopiedWhenDrawn() {
        assertTrue(ImageBitmap(8, 8).finished().asSkiaBitmap().isImmutable)
    }

    private val w = 300
    private val h = 80

    private fun alphas(draw: DrawScope.() -> Unit): FloatArray {
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat()), draw)
        val px = image.toPixelMap()
        return FloatArray(w * h) { px[it % w, it / w].alpha }
    }

    private fun assertAlike(what: String, a: FloatArray, b: FloatArray) {
        assertTrue(b.sum() > 20f, "$what: the path drew something")
        val off = a.indices.sumOf { abs(a[it] - b[it]).toDouble() } / b.sum()
        assertTrue(off < 0.12, "$what differs by $off of its area")
        // Nothing where the path and its neighbours have nothing: no stray blocks or lines.
        for (i in a.indices) {
            val x = i % w; val y = i / w
            if (a[i] < 0.3f) continue
            val near = (-2..2).any { dy -> (-2..2).any { dx -> x + dx in 0 until w && y + dy in 0 until h && b[(y + dy) * w + x + dx] > 0.05f } }
            assertTrue(near, "$what: stray colour at $x,$y")
        }
    }

    @Test
    fun lyingSnowLooksLikeTheFilledPath() {
        val l = SnowLedge(264f, 16f, 1f, seed = 4)
        repeat(1800) { l.advance(0.1f) }
        val band = l.snowBand()
        assertAlike("snow", alphas { translate(10f, 30f) { drawBand(band, Color.White) } }, alphas { translate(10f, 30f) { drawPath(band.path(), Color.White) } })
    }

    @Test
    fun aWaveFadesAtBothEndsLikeTheGradient() {
        val band = Band()
        for (i in 0..140) band.add(10f + i * 2, 60f - 40f * sin(i / 140f * 3.14159f), 60f)
        val brush = Brush.horizontalGradient(0f to Color.Transparent, 0.12f to Color.White, 0.88f to Color.White, 1f to Color.Transparent, startX = 10f, endX = 290f)
        assertAlike("wave", alphas { drawBand(band, Color.White, fade = 0.12f) }, alphas { drawPath(band.path(), brush) })
    }

    @Test
    fun aFallingLumpLooksLikeItsBlobs() {
        val f = FallingSnow(100f, 40f, 0f, 0f, 9f, powder = false, spin = 0.7f)
        assertAlike("lump", alphas { drawFallingSnow(listOf(f), Color.White) }, alphas { drawPath(Path().also { f.blobs(it) }, Color.White) })
    }
}
