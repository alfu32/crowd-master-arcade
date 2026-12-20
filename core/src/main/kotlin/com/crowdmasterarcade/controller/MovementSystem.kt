package com.crowdmasterarcade.controller

import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.RegularSoldier

object MovementSystem {
    fun update(appModel: AppModel, inputState: InputState, deltaTime: Float) {
        val player = appModel.player
        player.position.x += inputState.moveX.coerceIn(-1f, 1f) * player.lateralSpeed * deltaTime
        player.position.x += inputState.dragDeltaX * 0.025f
        player.position.x = FormationSystem.clampPlayerCenterX(player, appModel.road)

        val scrollDistance = GameConfig.WORLD_SCROLL_SPEED * deltaTime
        val dz = -scrollDistance
        appModel.travelled += scrollDistance
        if (appModel.introRoadPosition < 0f) {
            appModel.introRoadPosition = (appModel.introRoadPosition + scrollDistance).coerceAtMost(0f)
        }
        appModel.cards.filter { it.active }.forEach { it.position.z += dz }
        appModel.decorations.filter { it.active }.forEach { it.position.z += dz }
        appModel.enemyBrigades.filter { it.alive }.forEach { enemy ->
            enemy.position.z += dz
            enemy.soldiers.filter { it.alive }.forEach { it.worldPosition.z += dz }
        }
        appModel.enemyBrigades.forEach { enemy ->
            enemy.soldiers.forEach { react(it, deltaTime) }
        }
        player.soldiers.forEach { react(it, deltaTime) }
        appModel.bosses.filter { it.active && it.alive }.forEach { boss ->
            boss.hitFlash = (boss.hitFlash - deltaTime).coerceAtLeast(0f)
            boss.position.z += dz
        }
    }

    /** Knockback from blasts dies away quickly; hit flashes fade. */
    private fun react(soldier: RegularSoldier, deltaTime: Float) {
        soldier.hitFlash = (soldier.hitFlash - deltaTime).coerceAtLeast(0f)
        if (soldier.knockX != 0f || soldier.knockZ != 0f) {
            soldier.worldPosition.x += soldier.knockX * deltaTime
            soldier.worldPosition.z += soldier.knockZ * deltaTime
            val decay = (1f - deltaTime * 8f).coerceAtLeast(0f)
            soldier.knockX *= decay
            soldier.knockZ *= decay
            if (kotlin.math.abs(soldier.knockX) + kotlin.math.abs(soldier.knockZ) < 0.05f) {
                soldier.knockX = 0f
                soldier.knockZ = 0f
            }
        }
    }
}
