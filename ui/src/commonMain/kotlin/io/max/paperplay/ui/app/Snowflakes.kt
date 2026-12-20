package io.max.paperplay.ui.app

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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import io.max.paperplay.ui.res.Res
import io.max.paperplay.ui.res.snow_flake_01
import io.max.paperplay.ui.res.snow_flake_02
import io.max.paperplay.ui.res.snow_flake_03
import io.max.paperplay.ui.res.snow_flake_04
import io.max.paperplay.ui.res.snow_flake_05
import io.max.paperplay.ui.res.snow_flake_06
import io.max.paperplay.ui.res.snow_flake_07
import io.max.paperplay.ui.res.snow_flake_08
import io.max.paperplay.ui.res.snow_flake_09
import io.max.paperplay.ui.res.snow_flake_10
import io.max.paperplay.ui.res.snow_flake_11
import io.max.paperplay.ui.res.snow_flake_12
import io.max.paperplay.ui.res.snow_flake_13
import io.max.paperplay.ui.res.snow_flake_14
import io.max.paperplay.ui.res.snow_flake_15
import io.max.paperplay.ui.res.snow_flake_16
import io.max.paperplay.ui.res.snow_flake_17
import io.max.paperplay.ui.res.snow_flake_18
import io.max.paperplay.ui.res.snow_sparkle_1
import io.max.paperplay.ui.res.snow_sparkle_2
import org.jetbrains.compose.resources.vectorResource
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The shapes in composeResources/drawable/snow_*.xml were cut out of stock vector sheets the owner chose: rawpixel ltd. snowflake sets 62697
 * (flakes 01..16 and both sparkles; its 9-flake companion set 64331 holds only the same designs) and a two-flake set (flakes 17, 18).
 * Each is centred in a 100 x 100 box and filled white, so any colour can tint it.
 */
private val flakeShapes = listOf(
    Res.drawable.snow_flake_01, Res.drawable.snow_flake_02, Res.drawable.snow_flake_03, Res.drawable.snow_flake_04, Res.drawable.snow_flake_05,
    Res.drawable.snow_flake_06, Res.drawable.snow_flake_07, Res.drawable.snow_flake_08, Res.drawable.snow_flake_09, Res.drawable.snow_flake_10,
    Res.drawable.snow_flake_11, Res.drawable.snow_flake_12, Res.drawable.snow_flake_13, Res.drawable.snow_flake_14, Res.drawable.snow_flake_15,
    Res.drawable.snow_flake_16, Res.drawable.snow_flake_17, Res.drawable.snow_flake_18,
)
private val sparkleShapes = listOf(Res.drawable.snow_sparkle_1, Res.drawable.snow_sparkle_2)

/** Pixel size every shape is drawn at once; a near flake is at most 36 dp, about 108 px on a phone, so 128 never scales up much. */
private const val SPRITE_PX = 128

/** Every flake and sparkle drawn once into a bitmap, so falling snow copies small images each frame instead of filling detailed paths. */
internal class SnowSprites(val flakes: List<ImageBitmap>, val sparkles: List<ImageBitmap>)

@Composable
internal fun rememberSnowSprites(): SnowSprites {
    val flakes = flakeShapes.map { rememberVectorPainter(vectorResource(it)) }
    val sparkles = sparkleShapes.map { rememberVectorPainter(vectorResource(it)) }
    val density = LocalDensity.current
    return remember(flakes, sparkles, density) { SnowSprites(flakes.map { it.toSprite(density) }, sparkles.map { it.toSprite(density) }) }
}

private fun Painter.toSprite(density: Density): ImageBitmap {
    val bitmap = ImageBitmap(SPRITE_PX, SPRITE_PX)
    val size = Size(SPRITE_PX.toFloat(), SPRITE_PX.toFloat())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), size) { with(this@toSprite) { draw(size) } }
    return bitmap
}

/** Particle indices from far to near (by the depth seed), so near flakes are drawn over far ones. */
internal fun depthOrder(seeds: FloatArray): IntArray = (0 until seeds.size / 4).sortedBy { seeds[it * 4 + 2] }.toIntArray()

/**
 * Falling snowflakes with depth. Each flake's depth (seed 2: 0 far, 1 near) sets its size (6 to 36 dp, most of them small), opacity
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
        val px = if (sparkle) (5f + 30f * z) * d else (6f + 30f * z * z) * d
        val speed = (12f + 50f * z) * d
        val span = h + 2f * px
        val y = (s[b + 1] * span + t * speed) % span - px
        val x = s[b] * w + sin(t * (0.3f + 0.4f * phase) + phase * TAU) * (6f + 18f * z) * d
        val alpha = (0.3f + 0.65f * z).let { if (sparkle) it * (0.45f + 0.55f * (0.5f + 0.5f * sin(t * 2.2f + phase * TAU))) else it }
        val angle = if (i % 5 < 2) phase * 360f + t * (if (i % 2 == 0) 1f else -1f) * (15f + 45f * phase) else phase * 60f
        val image = if (sparkle) sprites.sparkles[i % sprites.sparkles.size] else sprites.flakes[i % sprites.flakes.size]
        val side = px.roundToInt().coerceAtLeast(1)
        rotate(angle, Offset(x, y)) {
            drawImage(
                image = image,
                dstOffset = IntOffset((x - px / 2f).roundToInt(), (y - px / 2f).roundToInt()),
                dstSize = IntSize(side, side),
                alpha = alpha,
                colorFilter = tint,
                filterQuality = FilterQuality.Low,
            )
        }
    }
}
