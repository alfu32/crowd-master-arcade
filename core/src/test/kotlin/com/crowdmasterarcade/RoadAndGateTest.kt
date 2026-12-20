package com.crowdmasterarcade

import com.badlogic.gdx.math.Vector3
import com.crowdmasterarcade.controller.CollisionSystem
import com.crowdmasterarcade.controller.MovementSystem
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.AppModelFactory
import com.crowdmasterarcade.model.Card
import com.crowdmasterarcade.model.CardOperation
import com.crowdmasterarcade.model.CardTarget
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.LevelTextParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RoadAndGateTest {
    private fun model(): AppModel = AppModelFactory.initAppModel().also {
        it.cards.clear()
        it.enemyBrigades.clear()
    }

    private fun gate(x: Float, z: Float) =
        Card(9100L + x.toLong(), CardOperation.PLUS, CardTarget.MANPOWER, 5f, "", Vector3(x, 0.7f, z), 0f, true, null)

    @Test
    fun aGateIsTakenByTheFirstSoldierToReachIt() {
        val model = model()
        val front = model.player.soldiers.maxOf { it.worldPosition.z }
        val card = gate(model.player.position.x, front + 1f)
        model.cards += card
        CollisionSystem.update(model)
        assertTrue(card.active)

        card.position.z = front
        CollisionSystem.update(model)
        assertFalse(card.active)
    }

    @Test
    fun gatesTheColumnMissesStayOnTheRoad() {
        val model = model()
        val front = model.player.soldiers.maxOf { it.worldPosition.z }
        val hit = gate(model.player.position.x, front)
        val missed = gate(model.player.position.x + 7f, front)
        model.cards += listOf(hit, missed)
        val before = model.player.soldiers.size

        CollisionSystem.update(model)

        assertFalse(hit.active)
        assertTrue(missed.active)
        assertEquals(before + 5, model.player.soldiers.size)
    }

    @Test
    fun noEnemyFormationLeavesTheRoad() {
        val folder = java.io.File("src/main/resources/levels")
        folder.resolve("index.txt").readLines().filter { it.isNotBlank() }.forEach { name ->
            val definition = LevelTextParser.parse(folder.resolve(name).readText())
            val model = AppModelFactory.initAppModel(definition)
            // Brought into the range where they close in, with the column hard against one side.
            model.enemyBrigades.forEach { brigade ->
                val dz = 10f - brigade.position.z
                brigade.position.z += dz
                brigade.soldiers.forEach { it.worldPosition.z += dz }
            }
            model.player.position.x = model.road.rightBoundary
            repeat(60) { MovementSystem.update(model, InputState(), 0.1f) }
            model.enemyBrigades.forEach { brigade ->
                brigade.soldiers.forEach {
                    assertTrue(
                        it.worldPosition.x in model.road.leftBoundary..model.road.rightBoundary,
                        "${definition.name}: ${brigade.name} at ${it.worldPosition.x}"
                    )
                }
            }
        }
    }
}
