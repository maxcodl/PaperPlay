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
}
