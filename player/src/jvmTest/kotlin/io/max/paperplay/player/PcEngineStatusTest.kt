package io.max.paperplay.player

import kotlin.test.Test
import kotlin.test.assertEquals

class PcEngineStatusTest {
    @Test
    fun statusSaysWhatPlaysAndWhatARestartChanges() {
        assertEquals("Starts with the first song", PcEngine.status("mpv", null))
        assertEquals("Playing with mpv", PcEngine.status("mpv", "mpv"))
        assertEquals("Playing with VLC", PcEngine.status("vlc", "vlc"))
        assertEquals("Playing with mpv. Restart PaperPlay to switch to VLC", PcEngine.status("vlc", "mpv"))
        assertEquals("Playing with VLC. Restart PaperPlay to switch to mpv", PcEngine.status("mpv", "vlc", mpvFound = true))
        assertEquals("mpv not found, playing with VLC", PcEngine.status("mpv", "vlc", mpvFound = false))
        assertEquals("No audio engine found", PcEngine.status("mpv", "none"))
    }
}
