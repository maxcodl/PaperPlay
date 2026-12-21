package io.max.paperplay.compose

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import io.max.paperplay.compose.update.ShizukuInstaller
import io.max.paperplay.player.PlayLog
import io.max.paperplay.player.usb.SystemDacRestart
import kotlinx.coroutines.delay

/** Gives the DAC back to the phone's own sound through Shizuku, for phones that stay silent after Bit-perfect used it. */
class DacRestart(context: Context) : SystemDacRestart {
    private val shizuku = ShizukuInstaller(context)
    private val audio = context.getSystemService(AudioManager::class.java)

    override val ready: Boolean get() = Build.VERSION.SDK_INT >= 33 && shizuku.allowed

    override suspend fun run(): Boolean {
        delay(SETTLE_MS)
        val parts = audio.getDevices(AudioManager.GET_DEVICES_ALL).filter { systemType(it) != null }
        val out = parts.firstOrNull { it.isSink } ?: return false
        val types = parts.filter { it.address == out.address }.mapNotNull(::systemType).distinct().toIntArray()
        val error = shizuku.reconnectDac(types, out.address, out.productName.toString())
        if (error.isNotEmpty()) {
            PlayLog.log("usb", "DAC reconnect: $error")
            return false
        }
        repeat(100) {
            if (audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { systemType(it) != null }) return true
            delay(20)
        }
        return false
    }

    /** Android's internal numbers (system/audio.h), which the hidden call takes. */
    private fun systemType(d: AudioDeviceInfo): Int? = when (d.type) {
        AudioDeviceInfo.TYPE_USB_HEADSET -> if (d.isSink) 0x4000000 else 0x82000000.toInt()
        AudioDeviceInfo.TYPE_USB_DEVICE -> if (d.isSink) 0x4000 else 0x80001000.toInt()
        else -> null
    }

    private companion object {
        /** The system's USB driver needs a moment to take the DAC back. */
        const val SETTLE_MS = 100L
    }
}
