package io.max.paperplay.ui.app

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import org.jetbrains.skia.BlendMode
import org.jetbrains.skia.Paint
import org.jetbrains.skia.VertexMode
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Half the width of the soft edge, px: triangles have no smoothing of their own, so the colour fades out over one pixel. */
private const val SOFT = 0.5f

private val vertexPaint = Paint()

private fun Int.withAlpha(share: Float): Int = (((this ushr 24) * share.coerceIn(0f, 1f) + 0.5f).toInt() shl 24) or (this and 0xFFFFFF)

/** Four points per column (soft top, top, foot, soft foot) and the triangles between neighbouring columns. */
internal actual fun DrawScope.drawBand(band: Band, color: Color, fade: Float) {
    val n = band.count
    if (n < 2) return
    val argb = color.toArgb()
    val left = band.x[0]
    val width = (band.x[n - 1] - left).coerceAtLeast(1f)
    val points = FloatArray(n * 8)
    val colors = IntArray(n * 4)
    for (i in 0 until n) {
        val top = band.top[i]
        val foot = band.foot[i].coerceAtLeast(top)
        val inner = minOf(SOFT, (foot - top) / 2)
        val u = (band.x[i] - left) / width
        // A strip thinner than a pixel shows as faint as it is thin; none at all shows nothing.
        val share = (foot - top).coerceAtMost(1f) * if (fade > 0f) minOf(u / fade, (1f - u) / fade, 1f) else 1f
        for (r in 0 until 4) points[(i * 4 + r) * 2] = band.x[i]
        points[i * 8 + 1] = top - SOFT
        points[i * 8 + 3] = top + inner
        points[i * 8 + 5] = foot - inner
        points[i * 8 + 7] = foot + SOFT
        colors[i * 4] = argb.withAlpha(0f)
        colors[i * 4 + 1] = argb.withAlpha(share)
        colors[i * 4 + 2] = colors[i * 4 + 1]
        colors[i * 4 + 3] = colors[i * 4]
    }
    val indices = ShortArray((n - 1) * 18)
    var o = 0
    for (i in 0 until n - 1) for (r in 0 until 3) {
        val a = i * 4 + r
        indices[o++] = a.toShort(); indices[o++] = (a + 1).toShort(); indices[o++] = (a + 4).toShort()
        indices[o++] = (a + 1).toShort(); indices[o++] = (a + 4).toShort(); indices[o++] = (a + 5).toShort()
    }
    drawContext.canvas.nativeCanvas.drawVertices(VertexMode.TRIANGLES, points, colors, null, indices, BlendMode.DST, vertexPaint)
}

/** Points around each piece. */
private const val AROUND = 20

/** Every piece in one go: a middle point, its outline and a soft edge just outside. */
internal actual fun DrawScope.drawFallingSnow(pieces: List<FallingSnow>, color: Color) {
    if (pieces.isEmpty()) return
    val argb = color.toArgb()
    val per = 1 + AROUND * 2
    val points = FloatArray(pieces.size * per * 2)
    val colors = IntArray(pieces.size * per)
    val indices = ShortArray(pieces.size * AROUND * 9)
    var o = 0
    pieces.forEachIndexed { k, f ->
        val c = k * per
        val solid = argb.withAlpha(f.alpha)
        points[c * 2] = f.x; points[c * 2 + 1] = f.y; colors[c] = solid
        for (j in 0 until AROUND) {
            val angle = j * 2f * PI.toFloat() / AROUND
            val reach = f.reach(angle)
            val rim = c + 1 + j
            val soft = rim + AROUND
            val inner = (reach - SOFT).coerceAtLeast(0f)
            points[rim * 2] = f.x + inner * cos(angle); points[rim * 2 + 1] = f.y + inner * sin(angle); colors[rim] = solid
            points[soft * 2] = f.x + (reach + SOFT) * cos(angle); points[soft * 2 + 1] = f.y + (reach + SOFT) * sin(angle)
            colors[soft] = argb.withAlpha(0f)
            val rim2 = c + 1 + (j + 1) % AROUND
            val soft2 = rim2 + AROUND
            for (v in intArrayOf(c, rim, rim2, rim, soft, rim2, soft, rim2, soft2)) indices[o++] = v.toShort()
        }
    }
    drawContext.canvas.nativeCanvas.drawVertices(VertexMode.TRIANGLES, points, colors, null, indices, BlendMode.DST, vertexPaint)
}

internal actual fun androidx.compose.ui.graphics.ImageBitmap.finished() = also { it.asSkiaBitmap().setImmutable() }
