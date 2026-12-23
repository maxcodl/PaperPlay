package io.max.paperplay.desktop

import io.max.paperplay.desktop.host.windows.MemoryTrim
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertTrue

class MemoryTrimTest {
    @Test fun windowsAcceptsTheRequestToReleaseFreedMemory() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        assertTrue(MemoryTrim.releaseNative())
    }

    @Test fun theNativeHeapNumbersFollowAnAllocation() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows"))
        val before = MemoryTrim.nativeHeap()!!
        val blocks = List(100) { com.sun.jna.Memory(100_000) }
        val after = MemoryTrim.nativeHeap()!!
        assertTrue(before.first in 1..before.second)
        assertTrue(after.first - before.first >= 8_000_000, "$before then $after")
        blocks.forEach { it.close() }
    }
}
