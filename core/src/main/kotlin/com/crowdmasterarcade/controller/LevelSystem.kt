package com.crowdmasterarcade.controller

import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.UnitClass

object LevelSystem {
    /** How long the last commander's fall is watched before victory is declared. */
    const val ULTRA_FINALE = 9f
    private const val FINALE = 1.5f
    /** This far behind the column, whatever was missed is out of the battle for good. */
    private const val LEFT_BEHIND = -20f

    fun updateGameState(appModel: AppModel, seconds: Float) {
        if (appModel.finale == 0f) {
            val army = appModel.player.soldiers.any { it.unitClass != UnitClass.AIR }
            if (!appModel.player.alive || !army) {
                appModel.player.alive = false
                appModel.gameState = GameState.LOST
                return
            }
            // Missed foes march on out of sight and no longer hold up the victory.
            appModel.enemyBrigades.filter { brigade -> brigade.alive && brigade.soldiers.all { it.worldPosition.z < LEFT_BEHIND } }
                .forEach { it.alive = false }
            val escaped = appModel.bosses.filter { it.alive && it.position.z < LEFT_BEHIND }
            // The last commander may not simply be walked around.
            if (escaped.any { it.rank == BossRank.ULTRA }) {
                appModel.gameState = GameState.LOST
                return
            }
            escaped.forEach { it.alive = false }
            val commanders = appModel.bosses.filter { it.rank == BossRank.ULTRA }
            val bossesDown = appModel.bosses.none { it.alive }
            // The commander's fall wins the day, whoever else is still standing.
            val commandersDown = commanders.isNotEmpty() && commanders.none { it.alive }
            val fieldCleared = appModel.enemyBrigades.none { it.alive } && appModel.cards.none { it.active && it.position.z > LEFT_BEHIND } &&
                appModel.bosses.none { it.active && it.alive }
            if (!bossesDown && !commandersDown && !fieldCleared) return
        }
        appModel.finale += seconds
        val wait = if (appModel.bosses.any { it.rank == BossRank.ULTRA }) ULTRA_FINALE else FINALE
        if (appModel.finale >= wait) appModel.gameState = GameState.WON
    }
}
