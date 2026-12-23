package io.max.paperplay.desktop

import io.max.paperplay.desktop.host.DesktopHosts
import io.max.paperplay.platform.linux.LinuxLocale
import io.max.paperplay.platform.linux.LinuxPaths
import io.max.paperplay.player.OutputBackends
import io.max.paperplay.player.PcEngine
import java.io.File
import java.nio.file.Files

/**
 * Headless startup self-test (`--selftest` / `-Dpaperplay.selftest=true`).
 * Initialises the desktop host, output backend, platform services (SQLite + secrets/settings),
 * and audio engine selection without opening any window, then exits 0 on success or 1 on failure.
 */
internal object DesktopSelfTest {
    data class Result(val exitCode: Int, val summary: String)

    fun execute(): Result {
        val dir = Files.createTempDirectory("paperplay-selftest").toFile()
        return try {
            val host = DesktopHosts.current
            val output = OutputBackends.current
            val isolatedStore = io.max.paperplay.core.backup.FileSecretStore(File(dir, "secrets"), { it }, { it })
            val platform = DesktopPlatform(dir, secretStoreOverride = isolatedStore)
            platform.settings.put("selftest_probe", "1")
            check(platform.settings.get("selftest_probe") == "1") { "settings round-trip failed" }
            platform.secrets.put("selftest_secret", "ok")
            check(platform.secrets.get("selftest_secret") == "ok") { "secrets round-trip failed" }
            // Trial: the real secret store (Windows encryption) in the temporary folder.
            val sealed = io.max.paperplay.core.backup.desktopSecretStore(File(dir, "sealed"))
            sealed.put("k", byteArrayOf(1, 2, 3))
            check(sealed.get("k")?.toList() == listOf<Byte>(1, 2, 3)) { "Windows-encrypted secrets round-trip failed" }
            // Trial: Telegram's library and the equalizer's maths answer a call that needs no account.
            findTdlibDir()?.let { System.setProperty("jna.library.path", it) }
            val td = io.max.paperplay.core.telegram.TdJsonNative.execute("""{"@type":"getTextEntities","text":"@telegram"}""")
            check(td != null && "textEntityTypeMention" in td) { "Telegram library answered: $td" }
            check(io.max.paperplay.player.NativeEqMath.nativeAvailable) { "equalizer library did not load" }
            val dbPath = File(dir, "selftest.sqlite").absolutePath
            platform.openDriver(dbPath).close()

            val osName = System.getProperty("os.name").orEmpty()
            val dirs = DesktopDirs.resolve(osName = osName)
            val localeBefore = LinuxLocale.currentNumericLocale()
            platform.createPlayer().release()
            val engineKind = PcEngine.selfTestSilent()
            val localeAfter = LinuxLocale.currentNumericLocale()
            val msg = buildString {
                append("SELFTEST OK: os=").append(osName)
                append(" host=").append(host.name)
                append(" output=").append(output.name)
                append(" engine=").append(engineKind)
                if (LinuxPaths.isLinux(osName)) {
                    append(" dataDir=").append(dirs.dataDir.path)
                    append(" configDir=").append(dirs.configDir.path)
                    append(" cacheDir=").append(dirs.cacheDir.path)
                    append(" stateDir=").append(dirs.stateDir.path)
                    append(" runtimeDir=").append(dirs.runtimeDir.path)
                }
                if (localeBefore != null || localeAfter != null) {
                    append(" lc_numeric_before=").append(localeBefore)
                    append(" lc_numeric_after=").append(localeAfter)
                }
            }
            println(msg)
            Result(0, msg)
        } catch (t: Throwable) {
            val msg = "SELFTEST FAILED: ${t::class.simpleName}: ${t.message}"
            System.err.println(msg)
            t.printStackTrace(System.err)
            Result(1, msg)
        } finally {
            runCatching { dir.deleteRecursively() }
        }
    }
}
