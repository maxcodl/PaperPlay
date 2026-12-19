package io.max.paperplay.ui.app

/** The Christmas theme's accent: a festive red that replaces the chosen colours while the theme is on. */
val CHRISTMAS_RED: Int = 0xFFC62828.toInt()

/** The month (1..12, UTC) of a time in epoch milliseconds. Days-to-civil-date arithmetic, so common code needs no date library. */
internal fun monthOf(epochMs: Long): Int {
    val z = epochMs.floorDiv(86_400_000L) + 719_468L
    val era = z.floorDiv(146_097L)
    val doe = z - era * 146_097L
    val yoe = (doe - doe / 1460 + doe / 36_524 - doe / 146_096) / 365
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    return (if (mp < 10) mp + 3 else mp - 9).toInt()
}
