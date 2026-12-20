plugins {
    kotlin("jvm")
    application
}

import java.security.MessageDigest
import java.time.LocalDate
import org.gradle.api.tasks.bundling.Compression
import org.gradle.jvm.tasks.Jar

val gdxVersion: String by project
val appSlug = "crowd-master-arcade"
val appDisplayName = "Crowd Master Arcade"
val bundleVersion = project.version.toString()
val distDir = rootProject.layout.projectDirectory.dir("dist")
val launcherDir = layout.buildDirectory.dir("generated/launchers")
val jdkCacheDir = layout.buildDirectory.dir("jdk-cache")
val bundleJdkVersion = (findProperty("bundleJdkVersion") ?: "21.0.9+10").toString()
val bundleJdkTag = bundleJdkVersion.replace("+", "%2B")
val bundleJdkSuffix = bundleJdkVersion.replace("+", "_")
val temurinBase = "https://github.com/adoptium/temurin21-binaries/releases/download/jdk-$bundleJdkTag"

dependencies {
    implementation(project(":core"))
    implementation("com.badlogicgames.gdx:gdx-backend-lwjgl3:$gdxVersion")
    implementation("com.badlogicgames.gdx:gdx-platform:$gdxVersion:natives-desktop")
}

application {
    mainClass.set("com.crowdmasterarcade.desktop.DesktopLauncherKt")
}

tasks.named<Jar>("jar") {
    archiveFileName.set("$appSlug-$bundleVersion.jar")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get().map { if (it.isDirectory) it else zipTree(it) }
    })
    exclude("META-INF/INDEX.LIST", "META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    manifest {
        attributes(
            "Main-Class" to application.mainClass.get(),
            "Enable-Native-Access" to "ALL-UNNAMED"
        )
    }
}

tasks.named<JavaExec>("run") {
    System.getProperty("levels.dir")?.let {
        systemProperty("levels.dir", it)
    }
}

fun downloadAndExtractJdk(url: String, targetDir: File) {
    if (targetDir.exists() && targetDir.listFiles()?.isNotEmpty() == true) return
    targetDir.mkdirs()
    val archive = targetDir.resolve(url.substringAfterLast('/'))
    if (!archive.exists()) {
        ant.invokeMethod("get", mapOf("src" to url, "dest" to archive, "skipexisting" to true, "verbose" to true))
    }
    if (archive.name.endsWith(".zip")) {
        ant.invokeMethod("unzip", mapOf("src" to archive, "dest" to targetDir))
    } else {
        ant.invokeMethod("untar", mapOf("src" to archive, "dest" to targetDir, "compression" to "gzip"))
    }
}

fun resolveJdkRoot(cacheDir: File): File {
    val javaBin = cacheDir.walkTopDown().firstOrNull {
        it.isFile && (it.name == "java" || it.name == "java.exe")
    } ?: return cacheDir
    return javaBin.parentFile.parentFile
}

val fetchJdkLinux by tasks.registering {
    val url = "$temurinBase/OpenJDK21U-jre_x64_linux_hotspot_$bundleJdkSuffix.tar.gz"
    val target = jdkCacheDir.map { it.dir("linux-x64") }
    outputs.dir(target)
    doLast { downloadAndExtractJdk(url, target.get().asFile) }
}

val fetchJdkWin by tasks.registering {
    val url = "$temurinBase/OpenJDK21U-jre_x64_windows_hotspot_$bundleJdkSuffix.zip"
    val target = jdkCacheDir.map { it.dir("win-x64") }
    outputs.dir(target)
    doLast { downloadAndExtractJdk(url, target.get().asFile) }
}

val fetchJdkMacArm64 by tasks.registering {
    val url = "$temurinBase/OpenJDK21U-jre_aarch64_mac_hotspot_$bundleJdkSuffix.tar.gz"
    val target = jdkCacheDir.map { it.dir("mac-arm64") }
    outputs.dir(target)
    doLast { downloadAndExtractJdk(url, target.get().asFile) }
}

val generateUnixLauncher by tasks.registering {
    val output = launcherDir.map { it.file(appSlug) }
    outputs.file(output)
    doLast {
        val file = output.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |#!/bin/sh
            |set -eu
            |APP_DIR="$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)"
            |JAVA_BIN="${'$'}APP_DIR/jre/bin/java"
            |if [ ! -x "${'$'}JAVA_BIN" ]; then
            |  JAVA_BIN="java"
            |fi
            |exec "${'$'}JAVA_BIN" -Xms256m -Xmx1g -jar "${'$'}APP_DIR/$appSlug.jar" "${'$'}@"
            |
            """.trimMargin()
        )
        file.setExecutable(true, false)
    }
}

val generateWindowsLauncher by tasks.registering {
    val output = launcherDir.map { it.file("$appSlug.cmd") }
    outputs.file(output)
    doLast {
        val file = output.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |@echo off
            |setlocal
            |set "APP_DIR=%~dp0"
            |set "JAVA_BIN=%APP_DIR%jre\bin\java.exe"
            |if not exist "%JAVA_BIN%" set "JAVA_BIN=java"
            |"%JAVA_BIN%" -Xms256m -Xmx1g -jar "%APP_DIR%$appSlug.jar" %*
            |exit /b %ERRORLEVEL%
            |
            """.trimMargin()
        )
    }
}

fun CopySpec.desktopPayload(jdkCache: Provider<Directory>, includeUnixLauncher: Boolean, includeWindowsLauncher: Boolean) {
    from(tasks.named<Jar>("jar").flatMap { it.archiveFile }) {
        rename { "$appSlug.jar" }
    }
    from(rootProject.layout.projectDirectory.file("README.md")) {
        into(".")
    }
    from(rootProject.layout.projectDirectory.dir("core/src/main/resources")) {
        into("resources")
        exclude("**/*.bak", "**/*.octd")
    }
    from({ resolveJdkRoot(jdkCache.get().asFile) }) {
        into("jre")
        exclude("*.zip", "*.tar.gz", "*.tar")
    }
    if (includeUnixLauncher) {
        from(generateUnixLauncher.flatMap { launcherDir.map { dir -> dir.file(appSlug) } })
    }
    if (includeWindowsLauncher) {
        from(generateWindowsLauncher.flatMap { launcherDir.map { dir -> dir.file("$appSlug.cmd") } })
    }
}

val bundleLinuxDir by tasks.registering(Sync::class) {
    dependsOn("jar", fetchJdkLinux, generateUnixLauncher)
    into(distDir.dir("$appSlug-dist-$bundleVersion-linux"))
    desktopPayload(jdkCacheDir.map { it.dir("linux-x64") }, includeUnixLauncher = true, includeWindowsLauncher = false)
}

val bundleWinDir by tasks.registering(Sync::class) {
    dependsOn("jar", fetchJdkWin, generateWindowsLauncher)
    into(distDir.dir("$appSlug-dist-$bundleVersion-win"))
    desktopPayload(jdkCacheDir.map { it.dir("win-x64") }, includeUnixLauncher = false, includeWindowsLauncher = true)
}

val bundleMacArm64Dir by tasks.registering(Sync::class) {
    dependsOn("jar", fetchJdkMacArm64, generateUnixLauncher)
    into(distDir.dir("$appSlug-dist-$bundleVersion-mac"))
    desktopPayload(jdkCacheDir.map { it.dir("mac-arm64") }, includeUnixLauncher = true, includeWindowsLauncher = false)
}

tasks.register<Tar>("bundleLinuxTar") {
    dependsOn(bundleLinuxDir)
    destinationDirectory.set(distDir)
    archiveFileName.set("$appSlug-dist-$bundleVersion-linux.tar.gz")
    compression = Compression.GZIP
    from(bundleLinuxDir.map { it.destinationDir })
    // Unpacking the runtime archive loses the executable bits.
    eachFile {
        if (path.startsWith("jre/bin/") || path == "jre/lib/jspawnhelper" || path == appSlug) {
            permissions { unix("rwxr-xr-x") }
        }
    }
}

tasks.register<Tar>("bundleMacArm64Tar") {
    dependsOn(bundleMacArm64Dir)
    destinationDirectory.set(distDir)
    archiveFileName.set("$appSlug-dist-$bundleVersion-mac.tar.gz")
    compression = Compression.GZIP
    from(bundleMacArm64Dir.map { it.destinationDir })
}

tasks.register<Zip>("bundleWin") {
    dependsOn(bundleWinDir)
    destinationDirectory.set(distDir)
    archiveFileName.set("$appSlug-dist-$bundleVersion-win.zip")
    from(bundleWinDir.map { it.destinationDir })
}

tasks.register("bundleLinuxAppImage") {
    dependsOn(bundleLinuxDir)
    val artifact = "$appSlug-$bundleVersion-x86_64.AppImage"
    outputs.files(distDir.file(artifact), distDir.file("$artifact.zsync"), distDir.file("$artifact.sha256"))
    doLast {
        val appId = "io.github.alfu32.CrowdMasterArcade"
        // Lets AppImage managers (AppImageUpdate, AppImageLauncher, AppGlider and the like) find updates.
        val updateInfo = (findProperty("appImageUpdateInfo") ?:
            "gh-releases-zsync|alfu32|$appSlug|latest|$appSlug-*-x86_64.AppImage.zsync").toString()
        val appImageTool = System.getenv("APPIMAGETOOL") ?: "appimagetool"
        val bundleDir = distDir.dir("$appSlug-dist-$bundleVersion-linux").asFile
        val appDir = layout.buildDirectory.dir("appimage/$appDisplayName.AppDir").get().asFile
        val outFile = distDir.file(artifact).asFile
        delete(appDir, outFile)
        val payload = appDir.resolve("usr/lib/$appSlug")
        val bin = appDir.resolve("usr/bin")
        val applications = appDir.resolve("usr/share/applications")
        val metainfo = appDir.resolve("usr/share/metainfo")
        val icons = appDir.resolve("usr/share/icons/hicolor")
        listOf(payload, bin, applications, metainfo).forEach { it.mkdirs() }
        // The jar carries every resource; the loose copy of the bundle is not needed here.
        copy { from(bundleDir) { exclude("resources/**", "*.md") }; into(payload) }
        // Unpacking the runtime archive loses the executable bits.
        payload.resolve("jre/bin").listFiles()?.forEach { it.setExecutable(true, false) }
        payload.resolve("jre/lib/jspawnhelper").setExecutable(true, false)
        payload.resolve(appSlug).setExecutable(true, false)

        fun script(file: File, text: String) {
            file.writeText(text)
            file.setExecutable(true, false)
        }
        script(bin.resolve(appSlug), """
            |#!/bin/sh
            |HERE="$(dirname -- "$(readlink -f -- "$0")")"
            |exec "${'$'}HERE/../lib/crowd-master-arcade/crowd-master-arcade" "$@"
            |""".trimMargin())
        script(appDir.resolve("AppRun"), """
            |#!/bin/sh
            |HERE="$(dirname -- "$(readlink -f -- "$0")")"
            |exec "${'$'}HERE/usr/bin/crowd-master-arcade" "$@"
            |""".trimMargin())

        val packaging = rootProject.projectDir.resolve("packaging/appimage")
        fun filled(name: String) = packaging.resolve(name).readText()
            .replace("@VERSION@", bundleVersion)
            .replace("@DATE@", LocalDate.now().toString())
        val desktop = filled("$appId.desktop")
        appDir.resolve("$appId.desktop").writeText(desktop)
        applications.resolve("$appId.desktop").writeText(desktop)
        metainfo.resolve("$appId.appdata.xml").writeText(filled("$appId.appdata.xml"))

        val iconSource = rootProject.projectDir.resolve("assets/icons")
        listOf(16, 24, 32, 48, 64, 128, 256, 512).forEach { size ->
            val target = icons.resolve("${size}x$size/apps/$appSlug.png")
            target.parentFile.mkdirs()
            iconSource.resolve("icon-$size.png").copyTo(target, overwrite = true)
        }
        iconSource.resolve("icon-256.png").copyTo(appDir.resolve("$appSlug.png"), overwrite = true)
        iconSource.resolve("icon-256.png").copyTo(appDir.resolve(".DirIcon"), overwrite = true)

        // appimagetool writes the .zsync file into its working directory.
        // -n: the online metadata check needs the screenshots already published; CI validates offline.
        val process = ProcessBuilder(appImageTool, "-n", "-u", updateInfo, appDir.absolutePath, outFile.absolutePath)
            .directory(distDir.asFile)
            .inheritIO()
        process.environment()["ARCH"] = "x86_64"
        process.environment()["VERSION"] = bundleVersion
        if (appImageTool.endsWith(".AppImage")) {
            process.environment()["APPIMAGE_EXTRACT_AND_RUN"] = "1"
        }
        if (process.start().waitFor() != 0) {
            throw GradleException("appimagetool failed while building ${outFile.name}.")
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(outFile.readBytes())
        distDir.file("$artifact.sha256").asFile
            .writeText(digest.joinToString("") { "%02x".format(it) } + "  $artifact\n")
    }
}

tasks.register("bundleLinuxSnap") {
    outputs.file(distDir.file("$appSlug-dist-$bundleVersion-linux.snap"))
    doLast {
        val process = ProcessBuilder("snapcraft", "--destructive-mode")
            .directory(rootProject.projectDir)
            .inheritIO()
        process.environment()["CROWD_MASTER_ARCADE_SNAP_VERSION"] = bundleVersion
        if (process.start().waitFor() != 0) {
            throw GradleException("snapcraft failed.")
        }
        val built = rootProject.layout.projectDirectory.asFile
            .listFiles()
            ?.filter { it.extension == "snap" }
            ?.maxByOrNull { it.lastModified() }
            ?: error("Snap artifact not found after snapcraft build.")
        copy {
            from(built)
            into(distDir)
            rename { "$appSlug-dist-$bundleVersion-linux.snap" }
        }
    }
}

tasks.register("bundleAll") {
    dependsOn("bundleLinuxTar", "bundleWin", "bundleMacArm64Tar")
}

tasks.register("bundleLocalDir") {
    val osName = System.getProperty("os.name").lowercase()
    dependsOn(
        when {
            osName.contains("win") -> "bundleWinDir"
            osName.contains("mac") -> "bundleMacArm64Dir"
            else -> "bundleLinuxDir"
        }
    )
}

tasks.register("dev") {
    dependsOn("bundleLocalDir")
}
