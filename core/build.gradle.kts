import org.gradle.language.jvm.tasks.ProcessResources

plugins {
    kotlin("jvm")
}

val gdxVersion: String by project
val packagedAssetsDir = layout.projectDirectory.dir("src/main/resources/assets")

dependencies {
    api("com.badlogicgames.gdx:gdx:$gdxVersion")
    api("com.kotcrab.vis:vis-ui:1.5.3")

    testImplementation(kotlin("test"))
}

val generateAssetIndex by tasks.registering {
    val assetsDir = packagedAssetsDir.asFile
    val indexFile = packagedAssetsDir.file("index.txt").asFile
    inputs.files(fileTree(assetsDir) { exclude("index.txt", "**/*.bak", "**/*.octd") })
    outputs.file(indexFile)
    doLast {
        val entries = assetsDir
            .walkTopDown()
            .filter { it.isFile }
            .map { it.relativeTo(assetsDir).invariantSeparatorsPath }
            .filter { it != "index.txt" && !it.endsWith(".bak", ignoreCase = true) }
            // Model sources are for authoring; the game never reads them.
            .filter { !it.endsWith(".octd", ignoreCase = true) }
            // Baked models are read from the program, so an update replaces them.
            .filter { !it.startsWith("models/") }
            .sorted()
            .toList()
        indexFile.parentFile.mkdirs()
        indexFile.writeText(entries.joinToString(separator = "\n", postfix = "\n"))
    }
}

tasks.named<ProcessResources>("processResources") {
    dependsOn(generateAssetIndex)
    exclude("**/*.bak", "**/*.octd")
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<JavaExec>("balanceLevels") {
    description = "Plays every bundled level headless and scales its hosts to the intended difficulty."
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.crowdmasterarcade.LevelBalancerKt")
    workingDir = projectDir
    args((findProperty("levels") as String?)?.split(",") ?: emptyList<String>())
}
