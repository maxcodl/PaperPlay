package io.max.paperplay.player.usb

import io.max.paperplay.player.PlayLog
import io.max.paperplay.player.PlaybackCore

/** Makes the phone's own sound work through a DAC again after Bit-perfect used it, without a replug. It needs rights only the app module can get. */
interface SystemDacRestart {
    val ready: Boolean
    suspend fun run(): Boolean
}

/** Set once when the app starts. */
@Volatile
var systemDacRestart: SystemDacRestart? = null

/** On the main thread. For a moment the phone has no DAC, and a playing song would come out of the speaker. */
internal suspend fun SystemDacRestart.runWithSongPaused(done: (Boolean) -> Unit) {
    val resume = PlaybackCore.activePlayer?.playWhenReady == true
    if (resume) PlaybackCore.activePlayer?.pause()
    val worked = runCatching { run() }.onFailure { PlayLog.log("usb", "System sound restart failed: $it") }.getOrDefault(false)
    PlayLog.log("usb", "System sound through the DAC restarted: $worked")
    done(worked)
    if (resume && worked) PlaybackCore.activePlayer?.play()
}
