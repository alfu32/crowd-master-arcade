package com.crowdmasterarcade.controller

import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.EnemyBrigade
import com.crowdmasterarcade.model.Road
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.RegularSoldier

object MovementSystem {
    private const val HOMING_SPEED = 0.9f

    fun update(appModel: AppModel, inputState: InputState, deltaTime: Float) {
        val player = appModel.player
        player.position.x += inputState.moveX.coerceIn(-1f, 1f) * player.lateralSpeed * deltaTime
        player.position.x += inputState.dragDeltaX * 0.025f
        player.position.x = FormationSystem.clampPlayerCenterX(player, appModel.road)

        // The march halts to watch the last commander fall.
        val scrollDistance = if (appModel.finale > 0f) 0f else GameConfig.WORLD_SCROLL_SPEED * deltaTime
        val dz = -scrollDistance
        appModel.travelled += scrollDistance
        if (appModel.introRoadPosition < 0f) {
            appModel.introRoadPosition = (appModel.introRoadPosition + scrollDistance).coerceAtMost(0f)
        }
        appModel.cards.filter { it.active }.forEach { it.position.z += dz }
        appModel.emplacements.forEach { it.position.z += dz }
        appModel.decorations.filter { it.active }.forEach { it.position.z += dz }
        appModel.enemyBrigades.filter { it.alive }.forEach { enemy ->
            // A charge starts once the foe is in sight.
            val advance = dz - if (enemy.position.z < 34f && appModel.finale == 0f) enemy.charge * deltaTime else 0f
            // And it closes in on the column, so a wave cannot simply be walked around.
            val drift = if (enemy.position.z in 0f..22f && appModel.finale == 0f) {
                onRoad(enemy, appModel.road, (player.position.x - enemy.position.x).coerceIn(-1f, 1f) * HOMING_SPEED * deltaTime)
            } else {
                0f
            }
            enemy.position.z += advance
            enemy.position.x += drift
            enemy.soldiers.filter { it.alive }.forEach {
                it.worldPosition.z += advance
                it.worldPosition.x += drift
            }
        }
        appModel.enemyBrigades.forEach { enemy ->
            enemy.soldiers.forEach {
                react(it, deltaTime)
                // A blast does not throw anyone off the road.
                it.worldPosition.x = it.worldPosition.x.coerceIn(appModel.road.leftBoundary, appModel.road.rightBoundary)
            }
        }
        player.soldiers.forEach { react(it, deltaTime) }
        appModel.bosses.filter { it.active && it.alive }.forEach { boss ->
            boss.hitFlash = (boss.hitFlash - deltaTime).coerceAtLeast(0f)
            boss.position.z += dz
        }
    }

    /** As much of a sideways step as the brigade can take without anyone leaving the road. */
    private fun onRoad(enemy: EnemyBrigade, road: Road, step: Float): Float {
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        enemy.soldiers.forEach {
            if (it.alive) {
                left = minOf(left, it.worldPosition.x)
                right = maxOf(right, it.worldPosition.x)
            }
        }
        if (left > right) return step
        val margin = enemy.formationSpacing / 2f
        return step.coerceIn(
            minOf(0f, road.leftBoundary + margin - left),
            maxOf(0f, road.rightBoundary - margin - right)
        )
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
