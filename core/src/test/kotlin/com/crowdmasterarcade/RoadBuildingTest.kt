package com.crowdmasterarcade

import com.crowdmasterarcade.controller.CollisionSystem
import com.crowdmasterarcade.controller.WarfareSystem
import com.crowdmasterarcade.model.Age
import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.DefaultLevels
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.LevelTextParser
import com.crowdmasterarcade.model.LevelTextWriter
import com.crowdmasterarcade.model.Structure
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoadBuildingTest {
    private val level = LevelTextParser.parse(
        DefaultLevels.ravenBendText.substringBefore("bosses:") +
            "bosses:\n  - power: 500, x: 0, z: 30, rank: big, structure: fort\n"
    )

    @Test
    fun aFortShootsAtTheColumnUntilItIsShotDown() {
        val model = AppModelFactory.initAppModel(level)
        val fort = model.bosses.single()
        assertEquals("Fort", fort.name)
        assertEquals(Structure.FORT, fort.structure)
        fort.position.z = 20f

        WarfareSystem.update(model, InputState(), 0.1f)
        assertTrue(model.incoming.isNotEmpty())

        CollisionSystem.damageBoss(model, fort, fort.health)
        assertFalse(fort.alive)
        model.incoming.clear()
        WarfareSystem.update(model, InputState(), 5f)
        assertTrue(model.incoming.isEmpty())
    }

    @Test
    fun buildingsSurviveWritingAndReading() {
        assertEquals(level.bosses, LevelTextParser.parse(LevelTextWriter.write(level)).bosses)
    }

    @Test
    fun everyAgeHasAModelForEveryBuilding() {
        Age.entries.forEach { age ->
            Structure.entries.forEach { structure ->
                val key = age.structureKey(structure)
                assertTrue(File("src/main/resources/assets/models/$key.cmm").isFile, "$age $structure $key")
            }
        }
    }
}
