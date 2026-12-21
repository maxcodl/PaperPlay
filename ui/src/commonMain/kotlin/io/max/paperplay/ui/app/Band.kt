package io.max.paperplay.ui.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope

/** A filled strip that runs left to right: at each x a top and a foot. Snow and the music waves are made of it. */
internal class Band {
    var count = 0
        private set
    var x = FloatArray(64)
        private set
    var top = FloatArray(64)
        private set
    var foot = FloatArray(64)
        private set
    private val shape = Path()
    private var shapeOld = true

    fun clear() { count = 0; shapeOld = true }

    fun add(x: Float, top: Float, foot: Float) {
        if (count == this.x.size) {
            this.x = this.x.copyOf(count * 2); this.top = this.top.copyOf(count * 2); this.foot = this.foot.copyOf(count * 2)
        }
        this.x[count] = x; this.top[count] = top; this.foot[count] = foot
        count++
        shapeOld = true
    }

    /** The strip as one closed path, along the tops and back along the feet. */
    fun path(): Path {
        if (!shapeOld) return shape
        shape.rewind()
        for (i in 0 until count) if (i == 0) shape.moveTo(x[0], top[0]) else shape.lineTo(x[i], top[i])
        for (i in count - 1 downTo 0) shape.lineTo(x[i], foot[i])
        shape.close()
        shapeOld = false
        return shape
    }
}

/**
 * Fills [band] with [color], fading in over the first [fade] share of its width and out over the last.
 * On PC it is drawn as triangles: Direct3D sometimes leaves blocks of 32 x 8 px next to a filled path that changes every
 * frame (seen on Intel Iris Xe). The phone fills the path.
 */
internal expect fun DrawScope.drawBand(band: Band, color: Color, fade: Float = 0f)

/** Draws every falling piece of snow, each as one solid shape; see [drawBand] for why the PC has its own way. */
internal expect fun DrawScope.drawFallingSnow(pieces: List<FallingSnow>, color: Color)

/** Marks a picture as done being drawn into. On a PC an unfinished one is copied and sent to the graphics chip again every time it is drawn. */
internal expect fun androidx.compose.ui.graphics.ImageBitmap.finished(): androidx.compose.ui.graphics.ImageBitmap
