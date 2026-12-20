package com.crowdmasterarcade.controller

import com.crowdmasterarcade.config.GameConfig
import com.crowdmasterarcade.model.AppModel
import com.crowdmasterarcade.model.Card
import com.crowdmasterarcade.model.CardOperation
import com.crowdmasterarcade.model.CardTarget
import com.crowdmasterarcade.model.EmplacementKind
import com.crowdmasterarcade.model.InputState
import com.crowdmasterarcade.model.Support
import com.crowdmasterarcade.model.UnitClass
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.min

/**
 * A competent player: takes the gate that strengthens the column most and keeps support in hand
 * for the strongpoints. Used to capture store footage and to prove that levels can be won.
 */
object Autopilot {
    fun steer(model: AppModel, input: InputState) {
        val x = model.player.position.x
        val front = model.player.soldiers.maxOfOrNull { it.worldPosition.z } ?: 0f
        // A gate stays in mind until the whole column is past: the flanks can still run into it.
        val rear = model.player.soldiers.minOfOrNull { it.worldPosition.z } ?: 0f
        val ahead = model.cards.filter { it.active && it.position.z > rear - 0.5f && it.position.z < front + 14f }
        val nearest = ahead.minOfOrNull { it.position.z }
        val target = if (nearest != null) {
            bestPath(model, ahead.filter { it.position.z - nearest < 1f })
        } else {
            model.bosses.firstOrNull { it.active && it.alive && it.position.z < 40f }?.position?.x
                ?: model.enemyBrigades.firstOrNull { it.alive && it.position.z > 0f }?.position?.x
                ?: 0f
        }
        input.moveX = ((target - x) * 1.5f).coerceIn(-1f, 1f)
        input.strike = shouldStrike(model)
    }

    /** Where to march so that the gates the column runs into add up to the most. */
    private fun bestPath(model: AppModel, row: List<Card>): Float {
        val road = model.road
        val x = model.player.position.x
        val worths = row.map { it to worth(model, it) }
        val troopers = model.player.soldiers.count { it.unitClass == UnitClass.TROOPER }
        var best = x
        var bestScore = -Float.MAX_VALUE
        var at = road.leftBoundary + 0.5f
        while (at <= road.rightBoundary - 0.5f) {
            // As wide as the soldiers really stand: a small column does not fill its share of the road.
            val spacing = model.player.formationSpacing
            val width = FormationSystem.playerFormationWidth(at, road, spacing)
            val abreast = min(ceil((width - spacing) / spacing).toInt().coerceAtLeast(1), troopers)
            val reach = (abreast - 1).coerceAtLeast(0) * spacing / 2f + GameConfig.GATE_HALF_WIDTH
            val score = worths.sumOf { (card, value) -> if (abs(card.position.x - at) <= reach) value.toDouble() else 0.0 }
                .toFloat() - abs(at - x) * 0.001f
            if (score > bestScore) {
                bestScore = score
                best = at
            }
            at += 0.5f
        }
        return best
    }

    /** How much stronger a gate leaves the column, roughly, as a share of what it is now. */
    fun worth(model: AppModel, card: Card): Float {
        val army = model.player.soldiers.size.coerceAtLeast(1).toFloat()
        val value = card.value
        fun change(old: Float): Float = when (card.operation) {
            CardOperation.PLUS -> value / old
            CardOperation.MINUS -> -value / old
            CardOperation.TIMES -> value - 1f
            CardOperation.DIV -> 1f / value.coerceAtLeast(1f) - 1f
        }
        val sign = if (CardEffectSystem.isGood(card)) 1f else -1f
        return when (card.target) {
            CardTarget.MANPOWER -> change(army) * 1.2f
            CardTarget.FIREPOWER ->
                if (CardEffectSystem.isGood(card) && model.player.fireRate >= model.runtimeConfig.maxFireRate) 0f
                else change(model.player.fireRate) * 0.8f
            CardTarget.BULLET_POWER -> change(model.runtimeConfig.projectileDamage) * 0.8f
            CardTarget.SOLDIER_LIFE -> change(model.player.soldierHealth) * 0.45f
            CardTarget.BULLET_RANGE -> sign * 0.05f
            CardTarget.UNIT -> {
                val unit = CardEffectSystem.unitClassOf(card)
                sign * value * unit.damageFactor * (if (unit == UnitClass.AIR) 2f else 1f) / army
            }
            CardTarget.WEAPON -> sign * 0.3f
            CardTarget.STRIKE -> sign * value * if (model.strikeCharges < needed(model)) 0.9f else 0.15f
            CardTarget.MEDIC -> sign * if (model.support(Support.MEDIC) == 0) 0.35f else 0.15f
            CardTarget.PRIEST -> sign * 0.25f
            CardTarget.SUPPLY -> sign * 0.35f
        }
    }

    /** Charges the strongpoints still ahead will take. */
    private fun needed(model: AppModel): Int =
        model.emplacements.filter { it.alive && it.position.z > 0f && it.position.z < 200f }
            .sumOf { if (it.kind == EmplacementKind.TOWER) 1 else 2 }
            .coerceAtMost(WarfareSystem.MAX_STRIKES)

    private fun shouldStrike(model: AppModel): Boolean {
        if (model.strikeCharges <= 0 || model.strikes.isNotEmpty()) return false
        val posts = model.emplacements.filter { it.alive && it.position.z in 4f..26f }
        if (posts.any { it.kind != EmplacementKind.TOWER }) return true
        // Keep enough back for the next redoubt before spending one on a lone tower.
        val reserve = model.emplacements
            .filter { it.alive && it.kind != EmplacementKind.TOWER && it.position.z in 26f..140f }
            .sumOf { it.health.toInt() }
        if (posts.isNotEmpty() && model.strikeCharges > reserve) return true
        if (model.strikeCharges <= reserve) return false
        if (model.bosses.any { it.alive && it.position.z in 4f..20f && it.health > it.maxHealth * 0.5f }) return true
        val crowd = model.enemyBrigades.filter { it.alive }.sumOf { brigade ->
            brigade.soldiers.count { it.worldPosition.z in 2f..30f }
        }
        return crowd > 160 || model.strikeCharges >= WarfareSystem.MAX_STRIKES && crowd > 60
    }
}
