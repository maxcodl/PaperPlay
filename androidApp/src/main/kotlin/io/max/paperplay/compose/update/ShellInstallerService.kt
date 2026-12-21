package io.max.paperplay.compose.update

import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import kotlin.system.exitProcess

/** Runs inside Shizuku's process as the shell user, which may install packages without the confirmation screen. */
class ShellInstallerService : IShellInstaller.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    override fun install(apk: ParcelFileDescriptor, size: Long): String {
        val process = Runtime.getRuntime().exec(arrayOf("pm", "install", "-r", "-S", size.toString()))
        FileInputStream(apk.fileDescriptor).use { input -> process.outputStream.use { input.copyTo(it) } }
        apk.close()
        val text = process.inputStream.bufferedReader().readText() + process.errorStream.bufferedReader().readText()
        return if (process.waitFor() == 0 && text.contains("Success")) "" else text.trim().ifEmpty { "The install failed" }
    }

    /** The hidden call Android makes itself for a cable. The sound chip starts again only when every part of the DAC, its microphone too, was gone. */
    override fun reconnectDac(types: IntArray, address: String, name: String): String = runCatching {
        val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java).invoke(null, "audio")
        val audio = Class.forName("android.media.IAudioService\$Stub").getMethod("asInterface", android.os.IBinder::class.java).invoke(null, binder)
        val attributes = Class.forName("android.media.AudioDeviceAttributes")
        val parts = types.map { attributes.getConstructor(Int::class.java, String::class.java, String::class.java).newInstance(it, address, name) }
        val set = Class.forName("android.media.IAudioService")
            .getMethod("setWiredDeviceConnectionState", attributes, Int::class.java, String::class.java)
        parts.forEach { set.invoke(audio, it, 0, "com.android.shell") }
        val devices = android.media.AudioManager::class.java.getMethod("getDevicesStatic", Int::class.java)
        val until = android.os.SystemClock.uptimeMillis() + GONE_MS
        while (android.os.SystemClock.uptimeMillis() < until) {
            val left = devices.invoke(null, android.media.AudioManager.GET_DEVICES_ALL) as Array<*>
            if (left.none { (it as android.media.AudioDeviceInfo).address == address }) break
            Thread.sleep(20)
        }
        parts.forEach { set.invoke(audio, it, 1, "com.android.shell") }
        ""
    }.getOrElse { (it.cause ?: it).toString() }

    private companion object {
        /** The longest wait for Android to let go of the DAC: at once when nothing plays, a second when a song does, so that players can pause. */
        const val GONE_MS = 1_500L
    }
}
