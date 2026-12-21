package io.max.paperplay.core.app

/** The picture work covers need, which differs by platform (Android bitmaps, Java ImageIO). */
expect object CoverImages {
    /**
     * Scales the image in [bytes] down so its longest side is at most [maxEdge] pixels and returns it as JPEG at [quality] (1 to 100).
     * Null when the picture is already that small or cannot be read: the caller then keeps the original bytes.
     */
    fun shrink(bytes: ByteArray, maxEdge: Int, quality: Int): ByteArray?

    /** The picture's pixels, at a fraction of its size when it is large; null when it cannot be read. */
    fun pixels(bytes: ByteArray): CoverPixels?

    /** The whole file, or null when it cannot be read. */
    fun readFile(path: String): ByteArray?

    /** The files directly in [dir] with their last-changed time in milliseconds; empty when the folder is missing. */
    fun listFiles(dir: String): List<Pair<String, Long>>
}

/** [argb] is [width] x [height]; [longest] is the longest side of the picture itself, before any scaling down. */
class CoverPixels(val width: Int, val height: Int, val argb: IntArray, val longest: Int)

/** The average colour of each field of an 8 x 8 grid over the picture: the same for any size of one picture. */
internal fun coverGrid(p: CoverPixels): IntArray {
    val sums = LongArray(64 * 3)
    val counts = IntArray(64)
    for (y in 0 until p.height) for (x in 0 until p.width) {
        val cell = y * 8 / p.height * 8 + x * 8 / p.width
        val c = p.argb[y * p.width + x]
        sums[cell * 3] += (c shr 16 and 0xff).toLong()
        sums[cell * 3 + 1] += (c shr 8 and 0xff).toLong()
        sums[cell * 3 + 2] += (c and 0xff).toLong()
        counts[cell]++
    }
    return IntArray(64 * 3) { i -> (sums[i] / maxOf(1, counts[i / 3])).toInt() }
}

/**
 * Whether two files show the same picture at different sizes. Measured on 700 covers: a 40 px copy differs by 6 at most, and of
 * 232,000 pairs of different covers 0.02% differ by less than 15.
 */
internal fun samePicture(a: CoverPixels, b: CoverPixels): Boolean {
    val x = coverGrid(a)
    val y = coverGrid(b)
    return x.indices.sumOf { kotlin.math.abs(x[it] - y[it]) } < 15 * x.size
}

/** Longest side of a stored cover. The biggest place a cover is drawn is the full player, which needs about this much on a phone. */
const val COVER_MAX_EDGE = 1000
const val COVER_JPEG_QUALITY = 85

/** A name for these exact bytes (64-bit FNV-1a plus the length), so the same picture is stored once however many songs use it. */
fun coverContentName(bytes: ByteArray): String {
    var h = -0x340d631b7bdddcdbL // FNV offset basis
    for (b in bytes) { h = h xor (b.toLong() and 0xff); h *= 0x100000001b3L }
    return "c_" + h.toULong().toString(16).padStart(16, '0') + "_" + bytes.size.toString(16)
}
