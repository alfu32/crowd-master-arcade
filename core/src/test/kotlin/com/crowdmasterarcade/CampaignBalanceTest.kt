package com.crowdmasterarcade

import com.crowdmasterarcade.model.Age
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.LevelTextParser
import com.crowdmasterarcade.model.UnitClass
import java.io.File
import java.util.concurrent.Executors
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every bundled level parses, names its age and campaign, finds its models and can be won. */
class CampaignBalanceTest {
    private val folder = File("src/main/resources/levels")
    private val names = folder.resolve("index.txt").readLines().filter { it.isNotBlank() }
    private fun level(name: String) = LevelTextParser.parse(folder.resolve(name).readText())

    @Test
    fun everyListedLevelNamesItsAgeAndCampaign() {
        names.forEach { name ->
            val level = level(name)
            assertTrue(level.age != null && level.campaign != null, name)
        }
    }

    @Test
    fun everyModelALevelUsesIsBaked() {
        val missing = names.flatMap { name ->
            val level = level(name)
            val age = level.age ?: Age.ANCIENT
            val units = level.enemyBrigades.mapNotNull { it.unit } + level.bosses.mapNotNull { it.unit } + level.unitModels.values
            units.map(age::modelKey) + level.emplacements.map { age.emplacementKey(it.kind) } +
                level.cards.filter { it.variant != null && it.target.name == "UNIT" }
                    .map { age.unit(UnitClass.valueOf(it.variant!!.uppercase())).key }
        }.distinct().filterNot { File("src/main/resources/assets/models/$it.cmm").exists() }
        assertEquals(emptyList(), missing)
    }

    @Test
    fun everyLevelIsWonByACompetentPlayer() {
        val pool = Executors.newFixedThreadPool(Runtime.getRuntime().availableProcessors())
        val lost = names.map { name ->
            pool.submit<String?> {
                if (autoplay(modelFor(level(name))) == GameState.WON) null else name
            }
        }.mapNotNull { it.get() }
        pool.shutdown()
        assertEquals(emptyList(), lost)
    }
}
