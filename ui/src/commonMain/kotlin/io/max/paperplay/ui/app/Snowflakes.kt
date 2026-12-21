package io.max.paperplay.ui.app

import kotlinx.coroutines.delay
import kotlinx.coroutines.CompletableDeferred
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.max.paperplay.ui.res.Res
import io.max.paperplay.ui.res.snow_simple_plain
import io.max.paperplay.ui.res.snow_simple_v_tips
import io.max.paperplay.ui.res.snow_simple_two_v
import io.max.paperplay.ui.res.snow_simple_ring
import io.max.paperplay.ui.res.snow_simple_crossbar
import io.max.paperplay.ui.res.snow_simple_dots
import io.max.paperplay.ui.res.snow_simple_star8
import io.max.paperplay.ui.res.snow_simple_fern
import io.max.paperplay.ui.res.snow_sparkle_1
import io.max.paperplay.ui.res.snow_sparkle_2
import org.jetbrains.compose.resources.vectorResource
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Simple six-armed flakes drawn for the app (composeResources/drawable/snow_simple_*.xml, lines with round ends on a 100 x 100 grid), and two
 * sparkles cut from a rawpixel ltd. stock sheet (62697) the owner chose. All white, so any colour can tint them.
 */
private val flakeShapes = listOf(
    Res.drawable.snow_simple_plain,
    Res.drawable.snow_simple_v_tips,
    Res.drawable.snow_simple_two_v,
    Res.drawable.snow_simple_ring,
    Res.drawable.snow_simple_crossbar,
    Res.drawable.snow_simple_dots,
    Res.drawable.snow_simple_star8,
    Res.drawable.snow_simple_fern,
)
private val sparkleShapes = listOf(Res.drawable.snow_sparkle_1, Res.drawable.snow_sparkle_2)

/** Pixel size every shape is drawn at once; a near flake is at most 20 dp, about 60 px on a phone, so 64 never scales up. */
private const val SPRITE_PX = 64

/** Every flake and sparkle drawn once into a bitmap, so falling snow copies small images each frame instead of filling detailed paths. */
internal class SnowSprites(val flakes: List<ImageBitmap>, val sparkles: List<ImageBitmap>)

@Composable
internal fun rememberSnowSprites(): SnowSprites {
    // Always the same white pictures at the same pixel size, so the page and every bar share one set.
    sharedSprites?.let { return it }
    val flakes = flakeShapes.map { rememberVectorPainter(vectorResource(it)) }
    val sparkles = sparkleShapes.map { rememberVectorPainter(vectorResource(it)) }
    val density = LocalDensity.current
    return remember(flakes, sparkles, density) { SnowSprites(flakes.map { it.toSprite(density) }, sparkles.map { it.toSprite(density) }).also { sharedSprites = it } }
}

private var sharedSprites: SnowSprites? = null

private var lastSnowFrame = 0L

/** Time between two snow steps on a PC: 30 a second. */
private const val PC_STEP_NANOS = 33_333_333L

private var lastPcStep = 0L

/** The PC's next snow step, while one of the snow loops waits for it; the others wait for the same one. */
private var nextStep: CompletableDeferred<Long>? = null

private const val SNOW_GAP_NANOS = 12_000_000L

/**
 * Waits for the next frame snow moves in, and gives its time. Snow is slow, so it moves 60 times a second on a 120 Hz phone. On a PC every
 * step draws the whole window again, so there it moves 30 times a second; everything else keeps the full rate. All snow moves in the same frames, or the frames in between would be drawn after all.
 */
internal suspend fun snowFrame(): Long = if (io.max.paperplay.ui.isPhone) nextSnowFrame() else pcSnowStep()

private suspend fun nextSnowFrame(): Long {
    while (true) {
        val now = androidx.compose.runtime.withFrameNanos { it }
        if (now == lastSnowFrame) return now
        if (now - lastSnowFrame !in 0L..SNOW_GAP_NANOS) { lastSnowFrame = now; return now }
    }
}

/**
 * The PC sleeps to the next step and never asks for a frame: asking draws the whole window, and the snow that then moves draws it again, which
 * made 60 draws a second of 30 steps. One loop sleeps and the others wait for its answer, so all snow moves in one draw. The time given
 * is the planned one, not when Windows woke the loop, so flakes move evenly.
 */
internal suspend fun pcSnowStep(): Long {
    while (true) {
        val waiting = nextStep ?: break
        val now = waiting.await()
        if (now != NO_STEP) return now // else the loop that asked was stopped, so ask here
    }
    val mine = CompletableDeferred<Long>()
    nextStep = mine
    try {
        val left = lastPcStep + PC_STEP_NANOS - System.nanoTime()
        delay((left / 1_000_000).coerceAtLeast(1)) // always a wait, so the other loops can join this step
        // More than a step late (the first one, or after a pause): start again from here.
        val now = if (left < -PC_STEP_NANOS) System.nanoTime() else lastPcStep + PC_STEP_NANOS
        lastPcStep = now
        nextStep = null
        mine.complete(now)
        return now
    } finally {
        if (nextStep === mine) nextStep = null
        mine.complete(NO_STEP)
    }
}

private const val NO_STEP = -1L

private fun Painter.toSprite(density: Density): ImageBitmap {
    val bitmap = ImageBitmap(SPRITE_PX, SPRITE_PX)
    val size = Size(SPRITE_PX.toFloat(), SPRITE_PX.toFloat())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), size) { with(this@toSprite) { draw(size) } }
    return bitmap.finished()
}

/** Particle indices from far to near (by the depth seed), so near flakes are drawn over far ones. */
internal fun depthOrder(seeds: FloatArray): IntArray = (0 until seeds.size / 4).sortedBy { seeds[it * 4 + 2] }.toIntArray()

/**
 * Falling snowflakes with depth. Each flake's depth (seed 2: 0 far, 1 near) sets its size (4 to 20 dp, most of them small), opacity
 * (0.3 to 0.95), fall speed and sway, so far flakes look small, faint and slow and near ones large, clear and quicker. About two in five
 * flakes turn slowly, either way round; the rest keep a tilt. The farthest few are sparkles that twinkle. [t] is in seconds.
 */
internal fun DrawScope.drawSnowflakes(sprites: SnowSprites, s: FloatArray, order: IntArray, count: Int, t: Float, tint: ColorFilter?) {
    val w = size.width; val h = size.height; val d = density
    for (i in order) {
        if (i >= count) continue
        val b = i * 4
        val z = s[b + 2]
        val phase = s[b + 3]
        val sparkle = z < 0.12f
        val px = if (sparkle) (4f + 20f * z) * d else (4f + 16f * z * z) * d
        val speed = (12f + 50f * z) * d
        val span = h + 2f * px
        val y = (s[b + 1] * span + t * speed) % span - px
        val x = s[b] * w + sin(t * (0.3f + 0.4f * phase) + phase * TAU) * (6f + 18f * z) * d
        val alpha = (0.3f + 0.65f * z).let { if (sparkle) it * (0.45f + 0.55f * (0.5f + 0.5f * sin(t * 2.2f + phase * TAU))) else it }
        val angle = if (i % 5 < 2) phase * 360f + t * (if (i % 2 == 0) 1f else -1f) * (15f + 45f * phase) else phase * 60f
        val image = if (sparkle) sprites.sparkles[i % sprites.sparkles.size] else sprites.flakes[i % sprites.flakes.size]
        val side = px.roundToInt().coerceAtLeast(1)
        // Moved by the canvas, not by dstOffset: that takes whole pixels only, and a slow flake then steps 1, 0, 1 pixels and looks jittery.
        withTransform({ translate(x, y); rotate(angle, Offset.Zero) }) {
            drawImage(
                image = image,
                dstOffset = IntOffset(-side / 2, -side / 2),
                dstSize = IntSize(side, side),
                alpha = alpha,
                colorFilter = tint,
                filterQuality = FilterQuality.Low,
            )
        }
    }
}
