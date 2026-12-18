package io.max.paperplay.ui

/** The sound outputs the app can play through (id to name): desktop outputs on PC, none on the phone. */
expect fun listOutputDevices(): List<Pair<String, String>>

expect fun defaultOutputLabel(): String
expect fun bitPerfectHardwareUnavailable(): String?
expect fun isLinuxDesktopPlatform(): Boolean
expect fun supportsTaskbarButtons(): Boolean
/** The engine switch's subtitle on PC; [selected] is "mpv" or "vlc". Empty on the phone. */
expect fun mpvEngineSubtitle(selected: String): String
