package io.max.paperplay.ui.app

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import io.max.paperplay.player.SinkChainMode
import io.max.paperplay.ui.LocalAppEnv
import kotlinx.coroutines.launch

/** Settings > About > Developer (phone): tests and experimental options, shown after they were unlocked on the About page. */
@Composable
internal fun DeveloperPage(backend: CoreBackend, stack: MutableList<String>) {
    SettingsSection("Developer options") {
        NavRow("Turn off developer options", "Hides this page. Tap the version in About 7 times to bring it back.", Icons.Rounded.Block) {
            backend.lockDevOptions()
            if (stack.isNotEmpty()) stack.removeAt(stack.lastIndex)
        }
    }
    SettingsSection("Look") { DeveloperRows(backend, stack) }
    SettingsSection("USB sound") {
        val chain by backend.sinkChain.collectAsState()
        val mixer by backend.devApi34Mixer.collectAsState()
        val unified by backend.devUseUnifiedBitPerfect.collectAsState()
        NavRow("USB probe", "Hardware descriptor probe and bit-perfect mixer spike", Icons.Rounded.BugReport) { stack.add("usb_probe") }
        RowDivider()
        PlaybackTestRow(backend)
        RowDivider()
        SwitchRow(
            "Unified Bit-perfect engine", unified, backend::setDevUseUnifiedBitPerfect, Icons.Rounded.Tune,
            "Switch between the unified Bit-perfect path (default) and legacy USB sink at runtime without rebuilding.",
        )
        RowDivider()
        SwitchRow(
            "API 34+ bit-perfect mixer", mixer, backend::setDevApi34Mixer, Icons.Rounded.Science,
            "Experimental Android 14+ integer 24/32-bit USB mixer route (5-gate verified). Off by default.",
        )
        RowDivider()
        val mode = SinkChainMode.fromId(chain)
        DropdownRow(
            title = "Sink chain",
            selected = mode,
            options = SinkChainMode.entries,
            label = { it.label },
            onSelect = { backend.setSinkChain(it.id) },
            icon = Icons.Rounded.Build,
            subtitle = when (mode) {
                SinkChainMode.FULL -> "Full: UsbAudioSink + EngineAudioSink (float on) + DefaultAudioSink. Swipe close and reopen app to apply"
                SinkChainMode.NO_DSP_FLOAT_ON -> "No DSP (float on): EngineAudioSink forced inactive, sinkFloat=true. Swipe close and reopen app to apply"
                SinkChainMode.NO_DSP_FLOAT_OFF -> "No DSP (float off): EngineAudioSink forced inactive, sinkFloat=false. Swipe close and reopen app to apply"
                SinkChainMode.PLAIN_FLOAT_OFF -> "Plain (float off): DefaultAudioSink only, sinkFloat=false (UsbAudioSink & EngineAudioSink bypassed). Restart app to apply"
                SinkChainMode.PLAIN_FLOAT_ON -> "Plain (float on): DefaultAudioSink only, sinkFloat=true (UsbAudioSink & EngineAudioSink bypassed). Restart app to apply"
            },
        )
    }
    val env = LocalAppEnv.current
    env?.crashDiagnostics?.let { isOn ->
        SettingsSection("Memory") {
            var diag by remember { mutableStateOf(isOn()) }
            SwitchRow(
                "Crash diagnostics", diag, { diag = it; env.setCrashDiagnostics(it) }, Icons.Rounded.BugReport,
                "Adds memory jumps to the log. After an out of memory crash the log lists what filled the memory; the snapshot behind it (up to about 500 MB) is deleted at the next start.",
            )
        }
    }
}

/** The developer rows both the phone and the PC have. */
@Composable
internal fun DeveloperRows(backend: CoreBackend, stack: MutableList<String>) {
    NavRow("Motion Lab", "Live-tune motion tokens and inspect frame timings", Icons.Rounded.Animation) { stack.add("motion_lab") }
    RowDivider()
    val previewMode by uiPreviewOverride.collectAsState()
    DropdownRow(
        title = "Profile & Stats preview",
        selected = previewMode,
        options = UiPreviewOverride.entries,
        label = { it.label },
        onSelect = { uiPreviewOverride.value = it },
        icon = Icons.Rounded.Visibility,
        subtitle = "In-memory UI state override for Profile & Stats without touching your data",
    )
}

@Composable
private fun PlaybackTestRow(backend: CoreBackend) {
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    SettingsRow(
        title = if (running) "Running playback test..." else "Device playback test",
        icon = Icons.Rounded.PlayCircle,
        subtitle = result ?: "Plays two real audio tracks through ExoPlayer renderer chain with loopback streamer, tests next/prev/seek/pause-next, and validates sink lifecycle",
        onClick = if (running) null else {
            {
                running = true
                scope.launch {
                    result = if (backend.runUsbPlaybackTest().contains("ALL CHECKS PASSED")) {
                        "Test passed! (All checks OK: next/prev/seek/pause-next)"
                    } else {
                        "Test completed with issues. Check USB debug log."
                    }
                    running = false
                }
            }
        },
    )
}

/** Offline mode. On the phone the Profile has the switch; its own page is where the settings search leads. */
@Composable
internal fun OfflineRow(backend: CoreBackend) {
    val offline by backend.offline.collectAsState()
    SwitchRow(
        "Offline mode", offline, { backend.setOffline(it) }, Icons.Rounded.AirplanemodeActive,
        "Shows and plays only songs on this device: your music folders and songs downloaded whole. Telegram stays connected for downloads you already have",
    )
}
