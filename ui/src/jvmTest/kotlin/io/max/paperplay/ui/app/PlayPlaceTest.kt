package io.max.paperplay.ui.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import io.max.paperplay.core.sync.LanDevice
import io.max.paperplay.core.sync.LanSync
import io.max.paperplay.core.sync.RemoteNow
import io.max.paperplay.ui.OutputDevice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals

class PlayPlaceTest {
    private val pc = LanDevice("pc", "DELL", desktop = true, host = "h", port = 1, paired = true, connectedAt = 0)

    /** Only the two flows the player reads; any other call fails the test. */
    private fun lan(devices: List<LanDevice>, now: Map<String, RemoteNow>): LanSync {
        val connected = MutableStateFlow(devices)
        val remoteNow = MutableStateFlow(now)
        return java.lang.reflect.Proxy.newProxyInstance(LanSync::class.java.classLoader, arrayOf(LanSync::class.java)) { _, m, _ ->
            when (m.name) { "getConnected" -> connected; "getRemoteNow" -> remoteNow; else -> error(m.name) }
        } as LanSync
    }

    private fun placeFor(active: String?, devices: List<LanDevice> = listOf(pc)): String {
        var line = ""
        val scene = ImageComposeScene(10, 10, Density(1f)) {
            CompositionLocalProvider(
                LocalLanSync provides lan(devices, mapOf("pc" to RemoteNow(null, null, null, true, outName = "Headphones (Realtek(R) Audio)"))),
                LocalOutputSwitch provides OutputSwitch(MutableStateFlow(active), {}, {}),
                LocalOutputDevice provides OutputDevice("A015", false),
            ) { line = rememberPlayPlace().line }
        }
        try { scene.render() } finally { scene.close() }
        return line
    }

    @Test fun theOtherDeviceIsNamedWhileItPlays() = assertEquals("Playing on DELL · Headphones", placeFor("pc"))

    @Test fun thisDevicesOutputIsNamedWhenItPlaysHere() = assertEquals("A015", placeFor(null))

    @Test fun aDeviceThatLeftIsNotNamed() = assertEquals("A015", placeFor("pc", emptyList()))
}
