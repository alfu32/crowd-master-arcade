package com.crowdmasterarcade

import com.badlogic.gdx.Gdx
import com.crowdmasterarcade.model.ResourceHome

/** The game draws crowds with instanced meshes, which need OpenGL 3.3. */
object GraphicsCheck {
    fun supportsInstancing(major: Int, minor: Int): Boolean = major > 3 || (major == 3 && minor >= 3)

    /** Writes what the graphics driver offers beside the game's other files, and says so if it is too old. */
    fun passes(): Boolean {
        val gl = Gdx.graphics.glVersion
        val report = "OpenGL ${gl.majorVersion}.${gl.minorVersion}\n${gl.debugVersionString}\nvendor: ${gl.vendorString}\nrenderer: ${gl.rendererString}\n"
        runCatching { ResourceHome.root.child("graphics.log").writeString(report, false) }
        if (supportsInstancing(gl.majorVersion, gl.minorVersion)) return true
        val message = "Crowd Master Arcade needs OpenGL 3.3, and this graphics driver offers ${gl.majorVersion}.${gl.minorVersion} " +
            "(${gl.rendererString}). Please update the graphics driver."
        Gdx.app.error("graphics", message)
        if (System.getProperty("os.name").orEmpty().startsWith("Windows")) {
            runCatching {
                ProcessBuilder(
                    "powershell", "-NoProfile", "-Command",
                    "Add-Type -AssemblyName PresentationFramework; " +
                        "[System.Windows.MessageBox]::Show('${message.replace("'", "''")}', 'Crowd Master Arcade')"
                ).start().waitFor()
            }
        }
        return false
    }
}
