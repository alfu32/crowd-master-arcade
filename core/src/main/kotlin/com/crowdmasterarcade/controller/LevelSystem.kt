package com.crowdmasterarcade.controller

import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.BossRank
import com.crowdmasterarcade.model.GameState
import com.crowdmasterarcade.model.UnitClass

object LevelSystem {
    /** How long the last commander's fall is watched before victory is declared. */
    const val ULTRA_FINALE = 9f
    private const val FINALE = 1.5f

    fun updateGameState(appModel: AppModel, seconds: Float) {
        if (appModel.finale == 0f) {
            val army = appModel.player.soldiers.any { it.unitClass != UnitClass.AIR }
            if (!appModel.player.alive || !army) {
                appModel.player.alive = false
                appModel.gameState = GameState.LOST
                return
            }
            val bossesDown = appModel.bosses.none { it.alive }
            val fieldCleared = appModel.enemyBrigades.none { it.alive } && appModel.cards.none { it.active } &&
                appModel.bosses.none { it.active && it.alive }
            if (!bossesDown && !fieldCleared) return
        }
        appModel.finale += seconds
        val wait = if (appModel.bosses.any { it.rank == BossRank.ULTRA }) ULTRA_FINALE else FINALE
        if (appModel.finale >= wait) appModel.gameState = GameState.WON
    }
}
