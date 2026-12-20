package io.max.paperplay.ui.app

/** The Christmas theme's accent: a festive red that replaces the chosen colours while the theme is on. */
val CHRISTMAS_RED: Int = 0xFFC62828.toInt()

/** The Christmas theme's second colour: pine green for secondary and tertiary roles. */
val CHRISTMAS_GREEN: Int = 0xFF2E7D32.toInt()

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

/** The greeting for a local time: Merry Christmas on 24-26 Dec and Happy New Year on 31 Dec and 1 Jan while [festive], else by hour. */
internal fun greetingFor(month: Int, day: Int, hour: Int, festive: Boolean): String = when {
    festive && month == 12 && day in 24..26 -> "Merry Christmas"
    festive && (month == 12 && day == 31 || month == 1 && day == 1) -> "Happy New Year"
    hour < 12 -> "Good morning"
    hour < 18 -> "Good afternoon"
    else -> "Good evening"
}

/** The greeting for now, festive while the Christmas theme is on. */
@androidx.compose.runtime.Composable
internal fun currentGreeting(): String {
    val m = io.max.paperplay.ui.nowMoment()
    return greetingFor(m.month, m.day, m.hour, LocalUiPrefs.current?.christmasOn == true)
}
