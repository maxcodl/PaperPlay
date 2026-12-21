package io.max.paperplay.ui.app

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

internal actual fun DrawScope.drawBand(band: Band, color: Color, fade: Float) {
    if (band.count < 2) return
    if (fade <= 0f) { drawPath(band.path(), color); return }
    drawPath(band.path(), Brush.horizontalGradient(0f to Color.Transparent, fade to color, 1f - fade to color, 1f to Color.Transparent,
        startX = band.x[0], endX = band.x[band.count - 1]))
}

internal actual fun DrawScope.drawFallingSnow(pieces: List<FallingSnow>, color: Color) {
    for (f in pieces) {
        val p = Path()
        f.blobs(p)
        drawPath(p, color, alpha = f.alpha)
    }
}

internal actual fun androidx.compose.ui.graphics.ImageBitmap.finished() = this
