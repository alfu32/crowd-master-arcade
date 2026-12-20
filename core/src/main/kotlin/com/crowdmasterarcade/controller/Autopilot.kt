package com.crowdmasterarcade.controller

import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.InputState

/**
 * Steers towards the next good gate and away from bad ones. Used to capture store footage and
 * to check that levels can be won.
 */
object Autopilot {
    fun steer(model: AppModel, input: InputState) {
        val x = model.player.position.x
        val ahead = model.cards.filter { it.active && it.position.z > -0.5f && it.position.z < 14f }
        val good = ahead.filter(CardEffectSystem::isGood).minByOrNull { it.position.z }
        val bad = ahead.filterNot(CardEffectSystem::isGood).minByOrNull { it.position.z }
        val target = when {
            good != null -> good.position.x
            bad != null -> if (bad.position.x > 0f) bad.position.x - 5f else bad.position.x + 5f
            else -> model.bosses.firstOrNull { it.active && it.alive && it.position.z < 40f }?.position?.x
                ?: model.enemyBrigades.firstOrNull { it.alive && it.position.z > 0f }?.position?.x
                ?: 0f
        }
        input.moveX = ((target - x) * 1.5f).coerceIn(-1f, 1f)
    }
}
