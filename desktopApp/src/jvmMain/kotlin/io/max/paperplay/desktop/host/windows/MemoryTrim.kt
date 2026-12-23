package io.max.paperplay.desktop.host.windows

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer

/**
 * Gives idle memory back to Windows. Called when the window has been hidden or minimized for a while: the heap is
 * compacted, then the pages the process is not using are released and come back on demand. Nothing is lost.
 */
object MemoryTrim {
    private interface Kernel32 : Library {
        fun GetCurrentProcess(): Pointer
        fun SetProcessWorkingSetSize(process: Pointer, min: Long, max: Long): Boolean
        fun HeapSetInformation(heap: Pointer?, kind: Int, info: IntArray, size: Long): Boolean
    }

    private val k32: Kernel32? by lazy {
        if (!System.getProperty("os.name").orEmpty().startsWith("Windows")) null
        else runCatching { Native.load("kernel32", Kernel32::class.java) }.getOrNull()
    }

    /**
     * Drops Skia's caches and has every native heap hand its freed blocks back to Windows, which otherwise keeps them for the process.
     * True when Windows accepted it.
     */
    internal fun releaseNative(): Boolean {
        runCatching { org.jetbrains.skia.Graphics.purgeAllCaches() }
        // HeapOptimizeResources, version 1, no flags; a null heap means all of them.
        return runCatching { k32?.HeapSetInformation(null, 3, intArrayOf(1, 0), 8) }.getOrNull() == true
    }

    fun trim() {
        System.gc()
        // The collector frees the pictures' native pixels on its own thread just after.
        Thread.sleep(500)
        releaseNative()
        runCatching { k32?.let { it.SetProcessWorkingSetSize(it.GetCurrentProcess(), -1L, -1L) } }
    }
}
