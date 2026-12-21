package com.crowdmasterarcade.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.crowdmasterarcade.Capture
import com.crowdmasterarcade.CrowdDefenseGame
import com.crowdmasterarcade.model.ResourceHome
import java.io.File
import java.io.PrintWriter

fun main() {
    try {
        // -Dcma.capture=<folder> [-Dcma.level=<name>] [-Dcma.frames=a,b] takes store screenshots.
        val capture = System.getProperty("cma.capture")?.let { directory ->
            Capture(
                directory,
                System.getProperty("cma.name") ?: "shot",
                System.getProperty("cma.level"),
                (System.getProperty("cma.frames") ?: "300").split(",").map { it.trim().toInt() }.toSet()
            )
        }
        val config = Lwjgl3ApplicationConfiguration().apply {
            setTitle("Crowd Master Arcade")
            // Instanced drawing needs OpenGL 3.3: asked for exactly, since some drivers (Microsoft's
            // OpenGL-on-DirectX layer, Mesa) give no more than the version requested.
            setOpenGLEmulation(Lwjgl3ApplicationConfiguration.GLEmulation.GL30, 3, 3)
            setBackBufferConfig(8, 8, 8, 8, 24, 0, 4)
            setWindowIcon(*listOf(128, 64, 32).map { "icons/icon-$it.png" }.toTypedArray())
            setWindowedMode(capture?.let { System.getProperty("cma.width")?.toInt() } ?: 1280,
                capture?.let { System.getProperty("cma.height")?.toInt() } ?: 720)
            useVsync(true)
            // Enough voices for a volley, a few explosions and the music at once.
            setAudioConfig(32, 1024, 9)
            setForegroundFPS(60)
        }
        Lwjgl3Application(CrowdDefenseGame(capture), config)
    } catch (throwable: Throwable) {
        writeCrashLog(throwable)
        throw throwable
    }
}

private fun writeCrashLog(throwable: Throwable) {
    val roots = listOfNotNull(
        System.getProperty("crowdmaster.home")?.takeIf { it.isNotBlank() }?.let(::File),
        System.getenv("CROWD_MASTER_ARCADE_HOME")?.takeIf { it.isNotBlank() }?.let(::File),
        System.getProperty("user.home")?.takeIf { it.isNotBlank() }?.let { File(it, ".crowdmaster") },
        File(System.getProperty("java.io.tmpdir"), "crowd-master-arcade")
    )

    roots.forEach { root ->
        runCatching {
            root.mkdirs()
            PrintWriter(root.resolve("last-desktop-crash.log")).use { writer ->
                writer.println("Crowd Master Arcade desktop startup crash")
                writer.println("java.version=${System.getProperty("java.version")}")
                writer.println("os.name=${System.getProperty("os.name")}")
                writer.println("user.home=${System.getProperty("user.home")}")
                writer.println("crowdmaster.home=${System.getProperty("crowdmaster.home")}")
                writer.println("CROWD_MASTER_ARCADE_HOME=${System.getenv("CROWD_MASTER_ARCADE_HOME")}")
                runCatching { writer.println("resolved.resource.home=${ResourceHome.root.file().absolutePath}") }
                throwable.printStackTrace(writer)
            }
            return
        }
    }
}
