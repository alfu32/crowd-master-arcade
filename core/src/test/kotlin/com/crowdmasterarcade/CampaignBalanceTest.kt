package com.crowdmasterarcade

import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.CampaignLevelContext
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.LevelTextParser
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every bundled level parses, names its age and campaign, and can be won. */
class CampaignBalanceTest {
    private val folder = File("src/main/resources/levels")
    private val names = folder.resolve("index.txt").readLines().filter { it.isNotBlank() }

    @Test
    fun everyListedLevelNamesItsAgeAndCampaign() {
        names.forEach { name ->
            val level = LevelTextParser.parse(folder.resolve(name).readText())
            assertTrue(level.age != null && level.campaign != null, name)
        }
    }

    @Test
    fun campaignLevelsAreWonByTheAutopilot() {
        val lost = names.mapIndexedNotNull { index, name ->
            val level = LevelTextParser.parse(folder.resolve(name).readText())
            val model = AppModelFactory.initAppModel(
                level,
                CampaignLevelContext(index + 1, names.size, CampaignLevelContext.possiblePoints(level), 0f, 0f)
            )
            val state = autoplay(model)
            if (state == GameState.WON) null else "$name $state soldiers=${model.player.soldiers.size}"
        }
        assertEquals(emptyList(), lost)
    }
}
