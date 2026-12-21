package com.crowdmasterarcade.store

/**
 * Whether the game runs from an MSIX package. Microsoft Store policy 10.8.2 allows tips there only
 * through the Store's own commerce, so an external payment link must not be offered.
 */
object StorePackage {
    /** Decided once at startup. `-Dcma.store=true|false` forces the answer, for testing. */
    val packaged: Boolean by lazy {
        detect(
            System.getProperty("cma.store"),
            System.getProperty("os.name").orEmpty(),
            listOf(
                ProcessHandle.current().info().command().orElse(""),
                System.getProperty("java.home").orEmpty(),
                System.getProperty("user.dir").orEmpty()
            )
        )
    }

    /** A package installs under `...\WindowsApps\`, which no other kind of install uses. */
    fun detect(override: String?, os: String, paths: List<String>): Boolean {
        override?.let { return it.equals("true", ignoreCase = true) }
        if (!os.startsWith("Windows", ignoreCase = true)) return false
        return paths.any { it.replace('\\', '/').contains("/windowsapps/", ignoreCase = true) }
    }
}
