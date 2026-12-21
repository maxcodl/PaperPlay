package io.max.paperplay.player.usb

import io.max.paperplay.player.PrefKeyValueStore

/**
 * Remembers the volume a DAC had before Bit-perfect took it, until it is given back. When the app is killed in between, the DAC keeps
 * the Bit-perfect volume; read as its own at the next start, it would make all of the phone's sound quiet until a replug.
 */
class DacOwnLevel(private val store: PrefKeyValueStore) {
    /** [levels] by channel, read right after [dac] was taken. Returns the levels to put back first when they are left over from a killed app. */
    fun taken(dac: String, levels: Map<Int, Int>): Map<Int, Int>? {
        val kept = store.get(KEY)?.split('|')?.takeIf { it.size == 2 && it[0] == dac }?.get(1)?.let(::parse)
        if (!kept.isNullOrEmpty()) return kept.takeIf { it != levels }
        if (levels.isNotEmpty()) store.set(KEY, "$dac|" + levels.entries.joinToString(",") { "${it.key}=${it.value}" })
        return null
    }

    fun givenBack() = store.set(KEY, "")

    private fun parse(s: String): Map<Int, Int> = s.split(',').mapNotNull { p ->
        val (channel, level) = p.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
        (channel.toIntOrNull() ?: return@mapNotNull null) to (level.toIntOrNull() ?: return@mapNotNull null)
    }.toMap()

    private companion object {
        const val KEY = "usb_dac_own_level"
    }
}
