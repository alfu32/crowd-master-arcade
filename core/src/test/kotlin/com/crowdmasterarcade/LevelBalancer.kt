package com.crowdmasterarcade

import com.crowdmasterarcade.model.GameState
import java.io.File
import java.util.concurrent.Executors
import kotlin.math.roundToInt

/**
 * `./gradlew :core:balanceLevels` scales every bundled level's hosts until a competent player
 * wins with only as much to spare as its place in the campaign allows.
 */
private val folder = File("src/main/resources/levels")

private fun scaled(text: String, factor: Float): String {
    var section = ""
    return text.lineSequence().joinToString("\n") { line ->
        if (line.endsWith(":") && !line.startsWith(" ")) section = line.dropLast(1)
        fun scale(key: String, by: Float, min: Int, max: Int, source: String) =
            Regex("($key: )(\\d+(\\.\\d+)?)").replace(source) {
                it.groupValues[1] + (it.groupValues[2].toFloat() * by).roundToInt().coerceIn(min, max)
            }
        when (section) {
            "enemy_brigades" -> scale("effective", factor, 4, 260, line)
            "bosses" -> scale("power", factor, 100, 900_000, line)
            "emplacements" -> scale("power", factor.coerceIn(0.75f, 1.4f), 5, 60, line)
            else -> line
        }
    }
}

private fun wins(text: String): Boolean = autoplay(modelFor(text)) == GameState.WON

fun main(args: Array<String>) {
    val names = folder.resolve("index.txt").readLines().filter { it.isNotBlank() }
        .filter { name -> args.isEmpty() || args.any { it in name } }
    val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())
    val jobs = names.map { name ->
        pool.submit<String> {
            val file = folder.resolve(name)
            val original = file.readText()
            val number = name.substringBefore('-').toInt()
            // How close to the most a good player can take the level is set.
            val difficulty = when {
                number in 101..199 -> (number - 101) / 83f
                number in 201..299 -> (number - 201) % 4 * 0.22f + 0.1f
                else -> (number - 901) / 47f
            }
            var low = 0.1f
            // The Gauntlet starts from hosts far too small or large for the new fire.
            var high = if (number > 900) 14f else 6f
            repeat(if (number > 900) 6 else 5) {
                val middle = kotlin.math.sqrt(low * high)
                if (wins(scaled(original, middle))) low = middle else high = middle
            }
            var factor = low * (0.34f + 0.56f * difficulty)
            var tries = 0
            while (!wins(scaled(original, factor)) && tries++ < 8) factor *= 0.85f
            val result = scaled(original, factor)
            file.writeText(result)
            val won = wins(result)
            val careless = (1..3).count { autoplay(modelFor(result), careless = it) == GameState.WON }
            "$name most=${"%.2f".format(low)} used=${"%.2f".format(factor)} won=$won careless=$careless/3"
        }
    }
    jobs.forEach { println(it.get()) }
    pool.shutdown()
}
