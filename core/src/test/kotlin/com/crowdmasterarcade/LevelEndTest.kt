package com.crowdmasterarcade

import com.crowdmasterarcade.controller.CollisionSystem
import com.crowdmasterarcade.controller.LevelSystem
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.model.GameState
import kotlin.test.Test
import kotlin.test.assertEquals

class LevelEndTest {
    private val level = """
        name: End
        starting_soldiers: 10
        enemy_brigades:
          - name: missed, effective: 5, strength: 10, x: 6, z: 30
        bosses:
          - name: Lieutenant, power: 100, x: -6, z: 40, rank: mini
          - name: Commander, power: 100, x: 0, z: 60, rank: ultra
    """.trimIndent()

    @Test
    fun killingTheCommanderWinsThoughOthersWereMissed() {
        val model = modelFor(level)
        // The lieutenant and the troops have gone by untouched.
        model.bosses.first { it.rank == BossRank.MINI }.position.z = -40f
        model.enemyBrigades.forEach { brigade -> brigade.soldiers.forEach { it.worldPosition.z = -40f } }
        val commander = model.bosses.first { it.rank == BossRank.ULTRA }
        CollisionSystem.damageBoss(model, commander, commander.health)

        LevelSystem.updateGameState(model, LevelSystem.ULTRA_FINALE)

        assertEquals(GameState.WON, model.gameState)
    }

    @Test
    fun aCommanderWhoGetsPastIsADefeat() {
        val model = modelFor(level)
        model.bosses.first { it.rank == BossRank.ULTRA }.position.z = -40f

        LevelSystem.updateGameState(model, 0.1f)

        assertEquals(GameState.LOST, model.gameState)
    }
}
